package org.medleakcheck.record.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskLevelTest {
    @Test fun scoreBoundariesMatchDesignThresholds() {
        assertEquals(RiskLevel.LOW, RiskLevel.fromScore(0))
        assertEquals(RiskLevel.LOW, RiskLevel.fromScore(24))
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromScore(25))
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromScore(49))
        assertEquals(RiskLevel.HIGH, RiskLevel.fromScore(50))
        assertEquals(RiskLevel.HIGH, RiskLevel.fromScore(74))
        assertEquals(RiskLevel.CRITICAL, RiskLevel.fromScore(75))
        assertEquals(RiskLevel.CRITICAL, RiskLevel.fromScore(100))
    }

    @Test fun apiIdsMapToLevels() {
        assertEquals(RiskLevel.LOW, RiskLevel.fromApi("low"))
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromApi("moderate"))
        assertEquals(RiskLevel.MODERATE, RiskLevel.fromApi("medium"))
        assertEquals(RiskLevel.HIGH, RiskLevel.fromApi("HIGH"))
        assertEquals(RiskLevel.CRITICAL, RiskLevel.fromApi("critical"))
        assertEquals(RiskLevel.LOW, RiskLevel.fromApi(null))
        assertEquals(RiskLevel.LOW, RiskLevel.fromApi("something-new"))
        RiskLevel.entries.forEach { assertEquals(it, RiskLevel.fromApi(it.apiId)) }
    }

    @Test fun strongConfirmationOnlyForHighAndVeryHigh() {
        assertFalse(RiskLevel.LOW.needsStrongConfirmation)
        assertFalse(RiskLevel.MODERATE.needsStrongConfirmation)
        assertTrue(RiskLevel.HIGH.needsStrongConfirmation)
        assertTrue(RiskLevel.CRITICAL.needsStrongConfirmation)
    }

    @Test fun sensitivityBands() {
        assertEquals(Sensitivity.LOW, Sensitivity.of(1))
        assertEquals(Sensitivity.LOW, Sensitivity.of(2))
        assertEquals(Sensitivity.MEDIUM, Sensitivity.of(3))
        assertEquals(Sensitivity.HIGH, Sensitivity.of(6))
        assertEquals(Sensitivity.VERY_HIGH, Sensitivity.of(10))
    }

    @Test fun trendFromApi() {
        assertEquals(RiskTrend.UP, RiskTrend.fromApi("up"))
        assertEquals(RiskTrend.DOWN, RiskTrend.fromApi("down"))
        assertEquals(RiskTrend.SAME, RiskTrend.fromApi("same"))
        assertEquals(RiskTrend.SAME, RiskTrend.fromApi(null))
    }
}
