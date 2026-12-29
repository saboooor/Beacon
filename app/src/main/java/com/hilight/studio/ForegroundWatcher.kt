package com.hilight.studio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.AppOpsManager
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log

/**
 * Keeps active app rules, face-down detection and real-time music lighting running.
 *
 * Uses UsageStatsManager event queries (needs Usage access, which the user grants in Settings)
 * because no non-privileged API reports the foreground package directly.
 */
class ForegroundWatcher : Service() {

    internal enum class SyncResult { STARTING_OR_RUNNING, STOPPED, FAILED }

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private val main = Handler(Looper.getMainLooper())
    private val store by lazy { Store.get(this) }
    private val foreground = ForegroundAppTracker()
    private var queriedThroughMs = Long.MIN_VALUE
    @Volatile private var poll: ForegroundPoll? = null
    @Volatile private var plan = ForegroundWatchPlan(false, false)
    private lateinit var faceDownTracker: FaceDownSensorTracker

    /** Sensor work already in flight must not publish after onDestroy. */
    @Volatile private var stopped = false

    // Each work plan owns one polling loop. A Binder call may return after a plan was
    // replaced, so check ownership both before publishing and before polling again.
    private inner class ForegroundPoll : Runnable {
        private var first = true
        private var lastPkg: String? = null

        override fun run() {
            if (poll !== this) return
            val pkg = try {
                currentForegroundPackage()
            } catch (_: RuntimeException) {
                // Usage access can disappear between the permission check and the query.
                clearHistory()
                null
            }
            if (first || pkg != lastPkg) {
                first = false
                lastPkg = pkg
                main.post {
                    if (poll === this) {
                        val rule = pkg?.let { store.ruleFor(it, Trigger.FOREGROUND) }
                        store.setForegroundOverride(pkg, rule)
                    }
                }
            }
            if (poll === this) handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("fg-watch").also { it.start() }
        handler = Handler(thread.looper)
        faceDownTracker = FaceDownSensorTracker(this, handler) { state, sampleElapsedMs ->
            // Sensor callbacks can already be queued while the service is tearing down. Mirror the
            // foreground-app path's stopped guard so a retired watcher cannot publish late state.
            main.post {
                if (!stopped) store.updateFaceDownSensorState(state, sampleElapsedMs)
            }
        }
    }

    override fun onDestroy() {
        stopped = true
        poll = null
        // The listener is registered on this looper, so unregister it before asking the thread to quit.
        faceDownTracker.stop()
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
        store.setForegroundOverride(null, null)
        store.updateFaceDownSensorState(FaceDownState.INACTIVE, 0L)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val next = intent?.let(::planFromIntent) ?: store.foregroundWatchPlan()
        if (!next.shouldRun) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        applyPlan(next)
        // Live capture belongs to the current playback session. Only saved rules survive
        // process death and need this service to restart on its own.
        return if (next.trackForegroundApps || next.trackFaceDown) START_STICKY else START_NOT_STICKY
    }

    private fun applyPlan(next: ForegroundWatchPlan) {
        val prior = plan
        plan = next
        startForeground(NOTIFICATION_ID, notification(next))

        // syncRunning also calls start when the service already exists. Re-evaluate the same package
        // so enabling or editing its rule cannot be ignored just because the app did not change.
        poll?.let { handler.removeCallbacks(it) }
        poll = if (next.trackForegroundApps) ForegroundPoll() else null
        poll?.let { handler.post(it) }
        if (prior.trackForegroundApps && !next.trackForegroundApps) {
            // Only the worker mutates the history, including resets after an in-flight query.
            handler.post { clearHistory() }
            store.setForegroundOverride(null, null)
        }

        if (prior.trackFaceDown != next.trackFaceDown) {
            handler.post {
                if (stopped) return@post
                if (plan.trackFaceDown) {
                    faceDownTracker.start()
                    // Close the tiny race where teardown began after the check above but while
                    // SensorManager was registering the listener.
                    if (stopped) faceDownTracker.stop()
                } else {
                    faceDownTracker.stop()
                    main.post {
                        if (!stopped) {
                            store.updateFaceDownSensorState(FaceDownState.INACTIVE, 0L)
                        }
                    }
                }
            }
        }
    }

    private fun clearHistory() {
        foreground.clear()
        queriedThroughMs = Long.MIN_VALUE
    }

    private fun currentForegroundPackage(): String? {
        val usm = getSystemService(UsageStatsManager::class.java)
        if (usm == null || !hasUsageAccess(this)) {
            clearHistory()
            return null
        }
        val now = System.currentTimeMillis()
        if (now < queriedThroughMs) clearHistory()
        val bootWallTime = now - SystemClock.elapsedRealtime()
        val begin = if (queriedThroughMs == Long.MIN_VALUE) {
            maxOf(bootWallTime, now - BOOTSTRAP_LOOKBACK_MS)
        } else {
            maxOf(bootWallTime, queriedThroughMs - QUERY_OVERLAP_MS)
        }
        val events = usm.queryEvents(begin, now) ?: run {
            clearHistory()
            return null
        }
        val e = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val lifecycle = when (e.eventType) {
                android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> ForegroundLifecycle.RESUMED
                android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED -> ForegroundLifecycle.PAUSED
                else -> null
            }
            if (lifecycle != null) foreground.accept(e.packageName, e.className, lifecycle)
        }
        queriedThroughMs = now
        return foreground.currentPackage()
    }

    private fun notification(plan: ForegroundWatchPlan): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        // A Service has no composition, so getString rather than stringResource. CHANNEL is the id
        // the notification is registered under and is never read by a person; the name beside it is
        // the label shown in the system notification settings, so that one is translated.
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.service_watcher_channel_name),
                NotificationManager.IMPORTANCE_MIN,
            )
        )
        val both = plan.trackForegroundApps && plan.trackFaceDown
        val title = getString(
            when {
                plan.visualizeMusic -> R.string.music_visualizer
                both -> R.string.service_watcher_title_both
                plan.trackFaceDown -> R.string.service_watcher_title_face_down
                else -> R.string.service_watcher_title
            }
        )
        val text = getString(
            when {
                both -> R.string.service_watcher_text_both
                plan.trackFaceDown -> R.string.service_watcher_text_face_down
                plan.trackForegroundApps -> R.string.service_watcher_text
                else -> R.string.service_watcher_text_music
            }
        )
        val open = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                if (!plan.visualizeMusic) action = OPEN_SETUP_ACTION
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setContentIntent(open)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.beacon_logo)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "fg_watch"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_FOREGROUND = "trackForegroundApps"
        private const val EXTRA_FACE_DOWN = "trackFaceDown"
        private const val EXTRA_MUSIC = "visualizeMusic"
        private const val POLL_MS = 1000L
        private const val QUERY_OVERLAP_MS = 2_000L
        private const val BOOTSTRAP_LOOKBACK_MS = 24 * 60 * 60_000L

        /** Starts or stops the watcher to match one authoritative work plan. */
        internal fun syncRunning(ctx: Context, plan: ForegroundWatchPlan): SyncResult {
            val intent = Intent(ctx, ForegroundWatcher::class.java)
                .putExtra(EXTRA_FOREGROUND, plan.trackForegroundApps)
                .putExtra(EXTRA_FACE_DOWN, plan.trackFaceDown)
                .putExtra(EXTRA_MUSIC, plan.visualizeMusic)
            return runCatching {
                if (plan.shouldRun) {
                    ctx.startForegroundService(intent)
                    SyncResult.STARTING_OR_RUNNING
                } else {
                    ctx.stopService(intent)
                    SyncResult.STOPPED
                }
            }.onFailure {
                Log.w("HiLightForeground", "could not update foreground watcher", it)
            }.getOrDefault(SyncResult.FAILED)
        }

        private fun planFromIntent(intent: Intent): ForegroundWatchPlan = ForegroundWatchPlan(
            trackForegroundApps = intent.getBooleanExtra(EXTRA_FOREGROUND, false),
            trackFaceDown = intent.getBooleanExtra(EXTRA_FACE_DOWN, false),
            visualizeMusic = intent.getBooleanExtra(EXTRA_MUSIC, false),
        )

        fun hasFaceDownSensor(ctx: Context): Boolean = FaceDownSensorTracker.hasSensor(ctx)

        fun hasUsageAccess(ctx: Context): Boolean {
            val appOps = ctx.getSystemService(AppOpsManager::class.java) ?: return false
            return appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.packageName,
            ) == AppOpsManager.MODE_ALLOWED
        }
    }
}
