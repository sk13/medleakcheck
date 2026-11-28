package org.medleakcheck.record.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.model.AlertItem

class AlertsTest {
    private fun alert(id: String, kind: String = "new_leak", read: Boolean = false, incident: String? = "INC-1", consent: String? = null) =
        AlertItem(id, kind, "title $id", "body", "2026-01-01T10:00:00", read, incident, consent)

    @Test fun nothingIsNewBeforeTheFirstLoad() {
        assertTrue(Alerts.newUnread(null, listOf(alert("a"))).isEmpty())
    }

    @Test fun onlyUnreadAlertsWithUnknownIdsAreNew() {
        val before = listOf(alert("a"))
        val after = listOf(alert("c"), alert("b", read = true), alert("a"))
        assertEquals(listOf("c"), Alerts.newUnread(before, after).map { it.id })
    }

    @Test fun unreadCount() {
        assertEquals(0, Alerts.unreadCount(null))
        assertEquals(2, Alerts.unreadCount(listOf(alert("a"), alert("b", read = true), alert("c"))))
        assertEquals(2, Alerts.unreadCount(Samples.alerts))
    }

    @Test fun alertTargets() {
        assertEquals(Alerts.Target.Incident("INC-1"), Alerts.target(alert("a", "new_leak")))
        assertEquals(Alerts.Target.Incident("INC-1"), Alerts.target(alert("a", "leak_update")))
        assertEquals(Alerts.Target.Consents, Alerts.target(alert("a", "consent_risk", consent = "CON-1")))
    }
}
