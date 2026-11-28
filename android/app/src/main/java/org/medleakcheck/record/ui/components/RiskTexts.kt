package org.medleakcheck.record.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.medleakcheck.record.domain.crowdSentenceRes
import org.medleakcheck.record.domain.formatCount

/** "Only about 1 person would fit this profile" / "About 812,275 people would fit this profile". */
@Composable
fun crowdText(crowd: Long): String {
    val res = crowdSentenceRes(crowd)
    return if (crowd <= 1L) stringResource(res) else stringResource(res, formatCount(crowd))
}
