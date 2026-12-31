package com.hilight.studio

import android.app.KeyguardManager
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/** Keep just the identity needed to recheck a delayed icon lookup, without the message body. */
internal class PendingIconAlert(post: MessageInfo, private val savedRule: AppRule) {
    val pkg = post.pkg
    private val key = post.notifKey
    private val shortcut = post.shortcutId
    private val seen = ConversationMatch.seenPostOf(post)

    fun accepts(current: MessageInfo, winner: AppRule?): Boolean {
        if (current.pkg != pkg || current.notifKey != key || ConversationMatch.seenPostOf(current) != seen) return false
        if (!shortcut.isNullOrBlank() && !current.shortcutId.isNullOrBlank() && shortcut != current.shortcutId) return false
        if (current.isGroupSummary || current.isOngoing || winner == null) return false
        if (winner == savedRule) return true
        // noteRuleFired can learn this chat's shortcut while the icon is being sampled.
        val learnedKey = shortcut?.takeIf { it.isNotBlank() } ?: current.shortcutId
        return savedRule.isConversationRule && savedRule.conversationKey.isNullOrBlank() &&
            !learnedKey.isNullOrBlank() && savedRule.copy(conversationKey = learnedKey) == winner
    }
}

/**
 * Turns notifications from chosen apps into Beacon alerts.
 *
 * Everything a rule could match on is pulled out of the notification once, by [NotificationPeek], and
 * then handed to [Store]: the chat is remembered so the rule picker can offer it later, the peek is
 * kept for the inspector, and only after that is a rule looked for. The noting deliberately happens
 * before every reason to stop below, because an app with no rule yet is exactly the one the user is
 * about to write a rule for.
 */
class NotificationTrigger : NotificationListenerService() {

    private val store by lazy { Store.get(this) }
    private val main = Handler(Looper.getMainLooper())
    private val reminders = PendingNotificationReminders()
    private val incomingCalls = linkedSetOf<String>()
    private var connected = false
    private var observationScope: CoroutineScope? = null
    private var signalOwner: String? = null
    private var reminderOwner: String? = null
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                reminders.clear()
                reminderOwner?.let(store::cancelOwnedAlert)
                reminderOwner = null
                store.dismissUnlockedNotifications()
                // Keep call state, but a user who unlocked should not see an immediate replay.
                main.removeCallbacks(tick)
                scheduleTick()
            } else if (intent?.action == Intent.ACTION_SCREEN_ON ||
                intent?.action == PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED) {
                // Handler delays count awake time. Reconcile the elapsed-time deadline when Android
                // wakes us instead of waiting out the old awake-time delay. Never replay missed slots.
                reconcileSignals()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        })
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Android reconnects an approved notification listener after boot. Touching Store here
        // restores persisted While open rules without requiring the user to open Beacon or
        // wait for an unrelated notification first.
        store.syncForegroundWatcher()
        store.mediaTracker.startListening()
        connected = true
        seedNotifications()
        store.deviceSignals.onInterruptionFilterChanged(currentInterruptionFilter)
        observationScope?.cancel()
        observationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            scope.launch { store.deviceSignals.settings.collect { reconcileSignals() } }
            scope.launch { store.rules.collect { reconcileSignals(rulesChanged = true) } }
            scope.launch {
                store.enabled.collect { enabled ->
                    if (!enabled) clearSignals() else reconcileSignals()
                }
            }
        }
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        store.deviceSignals.onInterruptionFilterChanged(interruptionFilter)
        store.refreshPersistentNotifications()
        reconcileSignals()
    }

    /**
     * The newest message stamp already acted on, per notification key.
     *
     * Messaging apps re-post the same notification for anything that changes the chat — a read
     * receipt, a typing indicator, another message in a different chat inside the same bundle — and
     * every re-post arrives here as a fresh callback. Without this the same sentence flashes the array
     * several times over.
     *
     * Keys for notifications the user dismisses are removed in [onNotificationRemoved]; [trimHandled]
     * is there for the ones that went away without the listener seeing it. Access-ordered, so what it
     * drops first are the chats that have been quiet the longest.
     */
    private val handled = LinkedHashMap<String, ConversationMatch.SeenPost>(64, 0.75f, true)

    /**
     * Past [MAX_TRACKED] entries, forgets notifications that are no longer shown. One still in the
     * shade is kept however many came after it, or its next update would flash again.
     */
    private fun trimHandled(justPosted: String) {
        if (handled.size <= MAX_TRACKED) return
        val shown = runCatching { activeNotifications?.mapTo(HashSet()) { it.key } }.getOrNull()
        if (shown != null) handled.keys.retainAll { it == justPosted || it in shown }
        else handled.keys.iterator().run { next(); remove() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!connected) return
        // This is a system callback, and a listener that throws is a listener the framework may stop
        // trusting — which would take every rule with it. One catch around the whole path is worth
        // more than hoping each step in it behaves.
        runCatching { handlePosted(sbn) }
            .onFailure { Log.w(TAG, "could not handle notification", it) }
    }

    private fun handlePosted(sbn: StatusBarNotification) {
        Log.d(TAG, "posted by ${sbn.packageName}")
        // HiLight's own foreground-watcher notification, which would otherwise light the array through
        // the catch-all rule every time the watcher restarted.
        if (isOwnStatusNotification(sbn)) return

        store.mediaTracker.onNotificationPosted(sbn)
        if (updateIncomingCall(sbn)) return
        val info = readMessage(sbn)
        // Music, a timer or a call service repeats its ongoing notification many times a minute and
        // never lights, so it stays out of the inspector: there it pushed the real arrivals off the list.
        val peek = if (info.isOngoing) 0L else store.notePeek(info)
        store.noteConversation(info)

        // The app's own "3 new messages" wrapper, and media/progress notifications that repeat a lot.
        if (info.isGroupSummary || info.isOngoing) {
            store.dismissNotificationAlert(info.notifKey)
            if (info.isGroupSummary) store.notePeekOutcome(peek, PeekOutcome(PeekVerdict.GROUP_SUMMARY))
            removeReminder(sbn.key)
            return
        }
        val matched = store.ruleForMessage(info)
        handleMessage(sbn, info, matched, peek)
        // A silent or blocked update may have changed the winner. Retire its predecessor after
        // the decision so a replacement that can play now takes over without an intervening stop.
        store.dismissNotificationAlert(info.notifKey, unlessRuleId = matched?.id)
    }

    private fun handleMessage(sbn: StatusBarNotification, info: MessageInfo, matched: AppRule?, peek: Long) {
        fun decided(verdict: PeekVerdict, rule: AppRule? = null) =
            store.notePeekOutcome(peek, PeekOutcome(verdict, rule?.let { RuleKind.of(it) }))

        if (!isNewMessage(info, matched)) {
            decided(PeekVerdict.UPDATE)
            updateReminder(sbn.key, matched)
            // The stamps go in the line because they are the only way to tell a genuine duplicate
            // (identical stamp) from a message that arrived carrying an older one — a resend, or a
            // sender whose clock runs behind, both of which look like a re-post from here.
            Log.i(
                TAG,
                if (info.isOnlyAlertOnce) "update from ${info.pkg} marked only-alert-once; skipped"
                else "re-post from ${info.pkg}: stamp=${ConversationMatch.stampOf(info)} " +
                    "not newer than ${lastStampFor(info.notifKey)}, or nothing new in it",
            )
            return
        }

        val rule = matched ?: run {
            runCatching { missOutcome(store.rules.value, info)?.let { store.notePeekOutcome(peek, it) } }
            removeReminder(sbn.key)
            return
        }
        if (rule.stopWhenUnlocked && !locked()) {
            decided(PeekVerdict.UNLOCKED, rule)
            removeReminder(sbn.key)
            store.dismissNotificationAlert(info.notifKey)
            Log.i(TAG, "matched ${info.pkg} but suppressed because phone is unlocked")
            store.noteRuleFired(rule, info)
            return
        }

        if (rule.repeatWhilePending && !rule.stayUntilDismissed && store.enabled.value && locked()) {
            reminders.posted(sbn.key, rule.id, sbn.postTime, SystemClock.elapsedRealtime(), rule.safeRepeatIntervalMs)
            scheduleTick()
        } else removeReminder(sbn.key)

        // These two guards silence the flash, but the rule did match, and the rules screen shows
        // exactly that: "last matched". Returning before recording it would leave a working rule
        // reading "not matched yet" for anyone who keeps Do Not Disturb on or asked for screen-off
        // flashes only — indistinguishable from a rule that has never matched anything. The guards
        // inside fireAlert record the match for the same reason.
        if (rule.onlyWhenScreenOff && screenOn()) {
            Log.i(TAG, "matched ${info.pkg} but the rule only flashes with the screen off")
            decided(PeekVerdict.SCREEN_ON, rule)
            store.noteRuleFired(rule, info)
            return
        }
        if (rule.onlyWhenFaceDown && !store.isFaceDownNow()) {
            Log.i(TAG, "matched ${info.pkg} but the rule only flashes while face down")
            decided(PeekVerdict.NOT_FACE_DOWN, rule)
            store.noteRuleFired(rule, info)
            return
        }
        if (store.respectDnd.value && inDoNotDisturb()) {
            Log.i(TAG, "matched ${info.pkg} but suppressed by Do Not Disturb")
            decided(PeekVerdict.DO_NOT_DISTURB, rule)
            store.noteRuleFired(rule, info)
            return
        }

        // How it matched, never what the message said and never who sent it. A conversation rule's
        // label is a contact's name, and CONTRIBUTING asks users to scrub personal data out of logs
        // they share — so the line says whether a chat rule or an app rule won, which is enough to
        // answer "why did that one fire and not my other one" without naming anybody.
        val how = ConversationMatch.strength(rule, info)
            ?: if (rule.isCatchAll) MatchStrength.CATCH_ALL else MatchStrength.APP
        val scope = if (rule.isConversationRule) "chat" else "app"
        Log.i(TAG, "alert for ${info.pkg} rule=$scope match=$how pattern=${rule.pattern.key}")
        fireRule(rule, info, sbn.key, "notification:${sbn.key}", peek = peek)
        store.noteRuleFired(rule, info)
    }

    /**
     * Forgets a dismissed notification's stamp and clears its active alert if any.
     *
     * The key is derived exactly the way it was on the way in, so the two sides cannot drift apart if
     * the peek ever stops using the framework's own key. Without this a chat that is dismissed and
     * then says the same thing again — a resend, which carries the original message's older stamp —
     * would be taken for a re-post and ignored.
     */
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatching {
            store.mediaTracker.onNotificationRemoved(sbn)
            val key = NotificationPeek.read(sbn).notifKey.ifEmpty { sbn.key }
            if (key.isNotEmpty()) synchronized(handled) { handled.remove(key) }
            reminders.remove(sbn.key)
            store.dismissNotificationAlert(key)
            incomingCalls.remove(sbn.key)
            store.cancelOwnedAlert("call:${sbn.key}")
            reconcileSignals()
        }.onFailure { Log.w(TAG, "could not handle removal", it) }
    }

    /** Pause the timers. An unlock can still clear the pending keys before the next connection. */
    override fun onListenerDisconnected() {
        connected = false
        store.mediaTracker.stopListening()
        store.clearActiveNotifications()
        if (!hasNotificationAccess(this)) store.forgetPeeks()
        observationScope?.cancel()
        observationScope = null
        stopSignals()
        store.deviceSignals.onInterruptionFilterChanged(INTERRUPTION_FILTER_UNKNOWN)
    }

    override fun onDestroy() {
        onListenerDisconnected()
        unregisterReceiver(unlockReceiver)
        super.onDestroy()
    }

    private fun readMessage(sbn: StatusBarNotification): MessageInfo {
        val ranking = Ranking()
        val ranked = currentRanking.getRanking(sbn.key, ranking)
        val channel = if (ranked) ranking.channel else null
        val silent = if (ranked) {
            isSilentNotification(ranking.importance, channel == null || channel.sound != null, channel?.shouldVibrate() == true)
        } else false
        return NotificationPeek.read(sbn).copy(isSilent = silent)
    }

    /** Only the newest reminder owns the timer. Restore its predecessor's deadline, even if overdue. */
    private fun removeReminder(key: String) {
        if (reminders[key] == null) return
        val wasLatest = reminders.latest()?.key == key
        reminders.remove(key)
        if (wasLatest) scheduleTick(retryMs = 0L)
    }

    /** An update that does not flash can still match another rule, whose reminder times then count. */
    private fun updateReminder(key: String, winner: AppRule?) {
        if (winner == null || !winner.repeatWhilePending || winner.stayUntilDismissed) {
            removeReminder(key)
            return
        }
        val waiting = reminders[key] ?: return
        if (waiting.matches(winner)) return
        reminders.defer(key, SystemClock.elapsedRealtime(), winner.safeRepeatIntervalMs, winner.id)
        if (reminders.latest()?.key == key) scheduleTick()
    }

    /**
     * Reconcile both lists against the same snapshot. A known post without a pending reminder
     * may already have been acknowledged on unlock. Only a new message can start its timer again.
     * Existing reminders resume in arrival order, each with a full interval before its next pulse.
     */
    private fun seedNotifications() {
        val active = runCatching { activeNotifications?.sortedBy { it.postTime } }.getOrNull()
        val canRemind = store.enabled.value && locked()
        synchronized(handled) {
            if (active == null) {
                handled.clear()
                reminders.clear()
                return
            }
            val keys = active.mapTo(HashSet()) { it.key }
            handled.keys.retainAll(keys)
            if (canRemind) reminders.retain(keys) else reminders.clear()
            val now = System.currentTimeMillis()
            for (sbn in active) runCatching {
                if (isOwnStatusNotification(sbn)) return@runCatching
                val info = readMessage(sbn)
                if (info.notifKey.isEmpty() || info.isGroupSummary || info.isOngoing) {
                    reminders.remove(sbn.key)
                    return@runCatching
                }
                val previous = handled[info.notifKey]
                val rule = store.ruleForMessage(info)
                if (canRemind && rule != null && rule.repeatWhilePending && !rule.stayUntilDismissed) {
                    val elapsed = SystemClock.elapsedRealtime()
                    if (ConversationMatch.nextSeen(info, previous, rule) != null) {
                        reminders.posted(sbn.key, rule.id, sbn.postTime, elapsed, rule.safeRepeatIntervalMs)
                    } else {
                        // defer only updates an existing entry, without moving it to the front.
                        reminders.defer(sbn.key, elapsed, rule.safeRepeatIntervalMs, rule.id)
                    }
                } else reminders.remove(sbn.key)
                // A fresh post may still be on its way to onNotificationPosted.
                if (now - sbn.postTime !in 0 until JUST_POSTED_MS) {
                    handled[info.notifKey] = ConversationMatch.alreadyShown(info, previous, rule)
                }
            }
        }
    }

    private fun incoming(sbn: StatusBarNotification): Boolean = runCatching {
        sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
            isIncomingCallType(sbn.notification.extras.getInt(Notification.EXTRA_CALL_TYPE, 0))
    }.getOrDefault(false)

    private fun isOwnStatusNotification(sbn: StatusBarNotification): Boolean =
        sbn.packageName == packageName && sbn.notification.channelId in
            setOf("fg_watch", SHIZUKU_RECOVERY_CHANNEL)

    private fun updateIncomingCall(sbn: StatusBarNotification): Boolean {
        val isCall = store.deviceSignals.settings.value.callsEnabled && incoming(sbn)
        if (isCall) {
            incomingCalls.add(sbn.key)
        } else if (incomingCalls.remove(sbn.key)) store.cancelOwnedAlert("call:${sbn.key}")
        if (incomingCalls.isNotEmpty()) scheduleTick(retryMs = 0L)
        return isCall
    }

    private val tick = Runnable { reconcileSignals() }

    private fun scheduleTick(retryMs: Long = 2_000L) {
        main.removeCallbacks(tick)
        if (!connected || !store.enabled.value) return
        val delay = if (incomingCalls.isNotEmpty()) retryMs else {
            val next = reminders.latest() ?: return
            // The polling delay is only for an overdue pulse waiting behind another light.
            // An unrelated dismissal or guard change must not postpone a future deadline.
            val remaining = next.dueAtMs - SystemClock.elapsedRealtime()
            if (remaining > 0) remaining else retryMs
        }
        main.postDelayed(tick, delay)
    }

    private fun clearSignals() {
        reminders.clear()
        stopSignals()
    }

    private fun stopSignals() {
        main.removeCallbacks(tick)
        incomingCalls.clear()
        signalOwner?.let(store::cancelOwnedAlert)
        reminderOwner?.let(store::cancelOwnedAlert)
        signalOwner = null
        reminderOwner = null
    }

    private fun reconcileSignals(rulesChanged: Boolean = false) {
        runCatching { reconcileSignalState(rulesChanged) }.onFailure {
            clearSignals()
            Log.w(TAG, "could not refresh notification signals", it)
        }
    }

    private fun reconcileSignalState(rulesChanged: Boolean) {
        if (!connected) return
        if (!store.enabled.value) { clearSignals(); return }
        val active = runCatching { activeNotifications?.toList() }.getOrNull()
        if (active == null) { clearSignals(); return }
        val byKey = active.associateBy { it.key }
        reminders.retain(byKey.keys)
        val settings = store.deviceSignals.settings.value
        val calls = if (settings.callsEnabled) active.filter(::incoming) else emptyList()
        incomingCalls.clear()
        calls.forEach {
            // A dialler can reuse a message key, or the user can enable call signals mid-ring.
            // Retire the message first so it cannot block the call or return as a reminder.
            incomingCalls.add(it.key)
            reminders.remove(it.key)
            store.dismissNotificationAlert(it.key)
        }
        val newestCall = calls.maxByOrNull { it.postTime }
        val owner = newestCall?.let { "call:${it.key}" }
        if (signalOwner != owner) signalOwner?.let(store::cancelOwnedAlert)
        signalOwner = owner
        if (owner != null) {
            store.showDeviceSignal(owner, callSignalLook(settings), DeviceSignals.CALL_DURATION_MS)
        }

        if (!locked()) {
            reminders.clear()
            reminderOwner?.let(store::cancelOwnedAlert)
            reminderOwner = null
        } else reconcileReminders(byKey, rulesChanged)
        scheduleTick()
    }

    /** On a rule edit, update even the timers covered by a newer notification. Only one can fire. */
    private fun reconcileReminders(byKey: Map<String, StatusBarNotification>, rulesChanged: Boolean) {
        var newest = true
        for (next in reminders.newestFirst()) {
            val sbn = byKey[next.key]
            val info = sbn?.let { runCatching { readMessage(it) }.getOrNull() }
            val rule = info?.takeUnless { it.isGroupSummary || it.isOngoing }?.let(store::ruleForMessage)
            if (rule == null || !rule.repeatWhilePending || rule.stayUntilDismissed) {
                reminders.remove(next.key)
                store.cancelOwnedAlert("reminder:${next.key}")
                continue
            }
            val now = SystemClock.elapsedRealtime()
            if (!next.matches(rule)) {
                if (rule.id != next.ruleId) store.cancelOwnedAlert("reminder:${next.key}")
                reminders.defer(next.key, now, rule.safeRepeatIntervalMs, rule.id)
            } else if (newest && now >= next.dueAtMs && !store.hasActiveAlert()) {
                reminderOwner = "reminder:${next.key}"
                fireRule(
                    rule.copy(pattern = Pattern.PULSE, durationMs = rule.safeRepeatPulseMs, speedMs = 1000),
                    info, next.key, reminderOwner!!, rule,
                )
                reminders.defer(next.key, SystemClock.elapsedRealtime(), rule.safeRepeatIntervalMs)
            }
            if (!rulesChanged) break
            newest = false
        }
    }

    /** Counts alerts handed over, so one that waited for its colour can tell a newer one came. */
    private val alertTurn = AtomicLong()

    /** [peek]: the inspector's entry for the arrival this alert answers; a reminder has none. */
    private fun fireRule(
        rule: AppRule,
        post: MessageInfo,
        notificationKey: String,
        owner: String,
        savedRule: AppRule = rule,
        peek: Long = 0L,
    ) {
        val turn = alertTurn.incrementAndGet()
        val key = post.notifKey.ifEmpty { notificationKey }
        if (!rule.useAppColor || rule.randomColor) {
            store.fireAlert(rule, notifKey = key, owner = owner, peek = peek)
            return
        }
        val pending = PendingIconAlert(post, savedRule)
        observationScope?.launch {
            fun gone() = store.notePeekOutcome(peek, PeekOutcome(PeekVerdict.GONE, RuleKind.of(savedRule)))
            val coloured = AppColor.applyTo(rule, this@NotificationTrigger, pending.pkg)
            val newest = alertTurn.get() == turn
            // A slow lookup may join rotation. It must never displace the newest alert.
            if (!newest && !rule.stayUntilDismissed) return@launch gone()
            if (owner.startsWith("reminder:") &&
                (!locked() || store.hasActiveAlert() || reminders.latest()?.key != notificationKey)
            ) return@launch
            // Only query this post. A failed query gives no evidence that it was dismissed.
            val active = runCatching { getActiveNotifications(arrayOf(notificationKey)) }.getOrNull() ?: return@launch
            val notification = active.singleOrNull() ?: return@launch gone()
            if (store.deviceSignals.settings.value.callsEnabled && incoming(notification)) return@launch gone()
            val current = runCatching { readMessage(notification) }.getOrNull() ?: return@launch
            if (!pending.accepts(current, store.ruleForMessage(current))) return@launch gone()
            store.fireAlert(coloured, notifKey = key, owner = owner, peek = peek, takeTurn = newest)
        }
    }

    private fun locked(): Boolean = !screenOn() || getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /**
     * True when [info] carries a message this listener has not already acted on, recording it if so.
     *
     * Recorded here rather than once a rule has agreed to fire, because the question this map answers
     * is "have I seen this message?" — which has nothing to do with whether a rule wanted it.
     *
     * Synchronized because a notification callback is not promised to arrive on any one thread, and an
     * access-ordered map reorders itself even on a plain read.
     */
    /** The stamp last acted on for [notifKey], for the log line that explains a discarded re-post. */
    private fun lastStampFor(notifKey: String): Long? =
        synchronized(handled) { handled[notifKey]?.stampMs }

    private fun isNewMessage(info: MessageInfo, rule: AppRule?): Boolean {
        // No key means nothing to remember it by. Letting it through beats having every keyless
        // notification share one slot and silence each other.
        if (info.notifKey.isEmpty()) return true
        synchronized(handled) {
            handled[info.notifKey] =
                ConversationMatch.nextSeen(info, handled[info.notifKey], rule) ?: return false
            trimHandled(info.notifKey)
            return true
        }
    }

    /**
     * The listener sees the current interruption filter without needing policy access, which a plain
     * app would.
     */
    private fun inDoNotDisturb(): Boolean =
        currentInterruptionFilter.let {
            it == INTERRUPTION_FILTER_PRIORITY ||
                it == INTERRUPTION_FILTER_ALARMS ||
                it == INTERRUPTION_FILTER_NONE
        }

    private fun screenOn(): Boolean =
        getSystemService(PowerManager::class.java)?.isInteractive ?: true

    private companion object {
        const val TAG = "HiLightNotif"

        /**
         * How many notification keys are tracked before the ones no longer shown are dropped. Well
         * past what a phone usually holds in the shade.
         */
        const val MAX_TRACKED = 200

        /** Longer than the time between a post and its callback, even while the app is starting. */
        const val JUST_POSTED_MS = 5_000L
    }
}


