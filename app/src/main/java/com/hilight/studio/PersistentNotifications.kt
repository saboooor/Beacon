package com.hilight.studio

/** The round-robin order is independent of any finite alert or preview covering it. */
internal class PersistentNotifications {
    private val alerts = linkedMapOf<String, Store.ActiveNotificationAlert>()
    private var index = 0

    fun isNotEmpty() = alerts.isNotEmpty()

    fun isCurrent(key: String) = key in alerts && alerts.keys.elementAt(index) == key

    fun post(alert: Store.ActiveNotificationAlert, takeTurn: Boolean = true) {
        alerts[alert.notifKey] = alert
        if (takeTurn) index = alerts.keys.indexOf(alert.notifKey)
    }

    fun remove(key: String, unlessRuleId: String? = null): Boolean {
        val alert = alerts[key] ?: return false
        return alert.rule.id != unlessRuleId && removeMatching { it.notifKey == key }
    }

    fun dismissUnlocked() = removeMatching { it.rule.stopWhenUnlocked }

    fun removeRules(ids: Set<String>) = removeMatching { it.rule.id in ids }

    private fun removeMatching(matches: (Store.ActiveNotificationAlert) -> Boolean): Boolean {
        val earlier = alerts.keys.take(index)
        if (!alerts.values.removeAll(matches)) return false
        // If the current key went away, its successor now follows the surviving earlier keys.
        index = if (alerts.isEmpty()) 0 else earlier.count { it in alerts } % alerts.size
        return true
    }

    fun clear() {
        alerts.clear()
        index = 0
    }

    /** Skip blocked rules without giving them a blank turn or replaying their previous look. */
    fun select(guards: GuardState, dndBlocked: Boolean, advance: Boolean): Store.ActiveNotificationAlert? {
        if (alerts.isEmpty() || dndBlocked || guards.alertSuppression() != null) return null
        val entries = alerts.values.toList()
        val start = if (advance) index + 1 else index
        for (offset in entries.indices) {
            val candidate = (start + offset) % entries.size
            val rule = entries[candidate].rule
            if (rule.onlyWhenScreenOff && guards.screenOn) continue
            if (rule.onlyWhenFaceDown && !guards.faceDown) continue
            index = candidate
            return entries[candidate]
        }
        return null
    }
}
