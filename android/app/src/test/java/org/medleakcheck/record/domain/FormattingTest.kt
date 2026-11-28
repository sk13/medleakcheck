package org.medleakcheck.record.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.medleakcheck.record.R

class FormattingTest {
    @Test fun datesAreLocalised() {
        assertEquals("Sep 28, 2026", formatDate("2026-09-28", Locale.US))
        assertEquals("Feb 21, 2025", formatDate("2025-02-21T08:30:00", Locale.US))
        assertEquals("Feb 21, 2025", formatDate("2025-02-21T08:30:00.123456", Locale.US))
        assertEquals("28.09.2026", formatDate("2026-09-28", Locale.GERMANY))
    }

    @Test fun unparseableDatesFallBackToTheRawText() {
        assertEquals("not a date", formatDate("not a date"))
        assertEquals("", formatDate(null))
        assertEquals("", formatDate(""))
    }

    @Test fun crowdSentenceIsSingularForOnePerson() {
        assertEquals(R.string.crowd_one, crowdSentenceRes(1))
        assertEquals(R.string.crowd_one, crowdSentenceRes(0))
        assertEquals(R.string.crowd_many, crowdSentenceRes(2))
        assertEquals(R.string.crowd_many, crowdSentenceRes(812_275))
        assertEquals("812,275", formatCount(812_275, Locale.US))
    }

    @Test fun gaugeFractionIsClamped() {
        assertEquals(0f, gaugeFraction(-5), 0f)
        assertEquals(0.26f, gaugeFraction(26), 0.0001f)
        assertEquals(1f, gaugeFraction(100), 0f)
        assertEquals(1f, gaugeFraction(180), 0f)
    }

    @Test fun durationAndBits() {
        assertEquals(true to 10, durationParts(120))
        assertEquals(false to 18, durationParts(18))
        assertEquals(false to 6, durationParts(6))
        assertEquals("26.3", formatBits(26.3, Locale.US))
        assertEquals("6,7", formatBits(6.7, Locale.GERMANY))
    }
}
