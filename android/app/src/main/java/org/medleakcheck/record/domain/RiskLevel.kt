package org.medleakcheck.record.domain

import androidx.annotation.StringRes
import org.medleakcheck.record.R

/**
 * The four participation-risk levels of the backend (DESIGN.md 2.3): low 0-24, moderate 25-49, high 50-74,
 * very high (API id "critical") 75-100. Colour is never the only signal: every level has a text label.
 */
enum class RiskLevel(val apiId: String, @StringRes val labelRes: Int, val minScore: Int) {
    LOW("low", R.string.risk_low, 0),
    MODERATE("moderate", R.string.risk_moderate, 25),
    HIGH("high", R.string.risk_high, 50),
    CRITICAL("critical", R.string.risk_critical, 75);

    /** High and very high risks need an additional explicit confirmation before consenting. */
    val needsStrongConfirmation: Boolean get() = this >= HIGH

    companion object {
        fun fromApi(id: String?): RiskLevel = when (id?.lowercase()) {
            "low" -> LOW
            "moderate", "medium" -> MODERATE
            "high" -> HIGH
            "critical", "very_high", "very high" -> CRITICAL
            else -> LOW
        }

        fun fromScore(score: Int): RiskLevel = when {
            score >= CRITICAL.minScore -> CRITICAL
            score >= HIGH.minScore -> HIGH
            score >= MODERATE.minScore -> MODERATE
            else -> LOW
        }
    }
}

/** Sensitivity of a data category (1-10 in the catalogue) mapped to four bands for display. */
enum class Sensitivity(@StringRes val labelRes: Int, val level: RiskLevel) {
    LOW(R.string.sensitivity_low, RiskLevel.LOW),
    MEDIUM(R.string.sensitivity_medium, RiskLevel.MODERATE),
    HIGH(R.string.sensitivity_high, RiskLevel.HIGH),
    VERY_HIGH(R.string.sensitivity_very_high, RiskLevel.CRITICAL);

    companion object {
        fun of(sensitivity: Int): Sensitivity = when {
            sensitivity >= 8 -> VERY_HIGH
            sensitivity >= 5 -> HIGH
            sensitivity >= 3 -> MEDIUM
            else -> LOW
        }
    }
}

/** Direction of a consent's risk since it was given (`risk_change` of the API). */
enum class RiskTrend {
    UP, DOWN, SAME;

    companion object {
        fun fromApi(id: String?): RiskTrend = when (id?.lowercase()) {
            "up" -> UP
            "down" -> DOWN
            else -> SAME
        }
    }
}
