package org.medleakcheck.record.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** The few icons that are not in material-icons-core. */
object AppIcons {
    /** App logo: shield with a cross cut out. */
    val Shield: ImageVector by lazy {
        ImageVector.Builder("Shield", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black), pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd) {
                moveTo(12f, 2f); lineTo(20f, 5f); lineTo(20f, 11.5f)
                curveTo(20f, 16.5f, 16.5f, 20.5f, 12f, 22f)
                curveTo(7.5f, 20.5f, 4f, 16.5f, 4f, 11.5f)
                lineTo(4f, 5f); close()
                moveTo(10.5f, 7f); lineTo(13.5f, 7f); lineTo(13.5f, 10.5f); lineTo(17f, 10.5f); lineTo(17f, 13.5f)
                lineTo(13.5f, 13.5f); lineTo(13.5f, 17f); lineTo(10.5f, 17f); lineTo(10.5f, 13.5f); lineTo(7f, 13.5f)
                lineTo(7f, 10.5f); lineTo(10.5f, 10.5f); close()
            }
        }.build()
    }

    val ArrowUp: ImageVector by lazy {
        ImageVector.Builder("ArrowUp", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 20f); lineTo(11f, 7.8f); lineTo(5.5f, 13.3f); lineTo(4f, 12f); lineTo(12f, 4f)
                lineTo(20f, 12f); lineTo(18.5f, 13.3f); lineTo(13f, 7.8f); lineTo(13f, 20f); close()
            }
        }.build()
    }

    val ArrowDown: ImageVector by lazy {
        ImageVector.Builder("ArrowDown", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 4f); lineTo(11f, 16.2f); lineTo(5.5f, 10.7f); lineTo(4f, 12f); lineTo(12f, 20f)
                lineTo(20f, 12f); lineTo(18.5f, 10.7f); lineTo(13f, 16.2f); lineTo(13f, 4f); close()
            }
        }.build()
    }

    val Equals: ImageVector by lazy {
        ImageVector.Builder("Equals", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(5f, 8f); lineTo(19f, 8f); lineTo(19f, 10.5f); lineTo(5f, 10.5f); close()
                moveTo(5f, 13.5f); lineTo(19f, 13.5f); lineTo(19f, 16f); lineTo(5f, 16f); close()
            }
        }.build()
    }
}
