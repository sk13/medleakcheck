package org.medleakcheck.record.domain

import org.medleakcheck.record.data.model.AlertItem

object Alerts {
    /** Unread alerts that are in [updated] but were not in [previous] (null = nothing loaded yet -> no news). */
    fun newUnread(previous: List<AlertItem>?, updated: List<AlertItem>): List<AlertItem> {
        if (previous == null) return emptyList()
        val known = previous.mapTo(HashSet()) { it.id }
        return updated.filter { it.id !in known && !it.read }
    }

    fun unreadCount(alerts: List<AlertItem>?): Int = alerts?.count { !it.read } ?: 0

    /** Where tapping an alert leads. */
    sealed interface Target {
        /** The Privacy tab, scrolled to this incident. */
        data class Incident(val incidentId: String?) : Target

        /** The "My consents" tab. */
        data object Consents : Target
    }

    fun target(alert: AlertItem): Target = when (alert.kind) {
        "consent_risk" -> Target.Consents
        else -> Target.Incident(alert.incidentId) // new_leak, leak_update and anything unknown
    }
}
