package com.droidnova.notificationhistory.presentation.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** The mark of Premium everywhere in the app: three points with a pearl on each, over a band. */
val CrownIcon: ImageVector by lazy {
    ImageVector.Builder("Crown", 24.dp, 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 8f)
            lineTo(7.6f, 11.6f)
            lineTo(12f, 5.4f)
            lineTo(16.4f, 11.6f)
            lineTo(21f, 8f)
            lineTo(19.4f, 16.8f)
            horizontalLineTo(4.6f)
            close()
            moveTo(4.8f, 18.2f)
            horizontalLineTo(19.2f)
            verticalLineTo(20.4f)
            horizontalLineTo(4.8f)
            close()
            pearl(3f, 7.2f, 1.5f)
            pearl(12f, 4.6f, 1.7f)
            pearl(21f, 7.2f, 1.5f)
        }
    }.build()
}

private fun PathBuilder.pearl(x: Float, y: Float, r: Float) {
    moveTo(x - r, y)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 2 * r, dy1 = 0f)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -2 * r, dy1 = 0f)
    close()
}
