package com.hilight.studio

internal class PendingNotificationReminders {
    data class Entry(
        val key: String,
        val ruleId: String,
        val postedAtMs: Long,
        val dueAtMs: Long,
        val intervalMs: Int,
    ) {
        fun matches(rule: AppRule) = ruleId == rule.id && intervalMs == rule.safeRepeatIntervalMs
    }

    private val entries = LinkedHashMap<String, Entry>()

    fun posted(key: String, ruleId: String, postedAtMs: Long, nowMs: Long, intervalMs: Int) {
        if (key.isEmpty()) return
        entries.remove(key)
        val interval = intervalMs.coerceIn(5_000, 60_000)
        entries[key] = Entry(key, ruleId, postedAtMs, nowMs + interval, interval)
        while (entries.size > 200) entries.remove(entries.keys.first())
    }

    fun latest(): Entry? = entries.values.lastOrNull()
    fun newestFirst() = entries.values.toList().asReversed()
    operator fun get(key: String): Entry? = entries[key]
    fun remove(key: String) { entries.remove(key) }
    fun retain(keys: Set<String>) { entries.keys.retainAll(keys) }
    fun clear() { entries.clear() }

    /** Changing the winner or the interval does not make this a new arrival. Keep its place. */
    fun defer(key: String, nowMs: Long, intervalMs: Int, ruleId: String? = null) {
        val entry = entries[key] ?: return
        val interval = intervalMs.coerceIn(5_000, 60_000)
        entries[key] = entry.copy(ruleId = ruleId ?: entry.ruleId, dueAtMs = nowMs + interval, intervalMs = interval)
    }
}

internal fun isIncomingCallType(callType: Int): Boolean = callType == 1

internal fun isSilentNotification(importance: Int?, channelHasSound: Boolean, channelVibrates: Boolean): Boolean =
    importance != null && importance >= 0 && (importance < 3 || (!channelHasSound && !channelVibrates))
