package com.noor.launcher.core.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.launcher.core.data.apps.IconShapes
import com.noor.launcher.core.model.IconShape
import kotlin.math.min

/**
 * The mask NOOR draws app icons with, as a Compose shape: a preview of an icon shape is the exact
 * geometry the icons get (the same [IconShapes] path, not a look-alike). Like the icons, the mask
 * is absolute and does not mirror in right-to-left.
 *
 * [IconShape.SYSTEM_DEFAULT] means the phone's own mask, which NOOR cannot know in advance; it is
 * previewed as a neutral rounded square.
 */
data class IconMaskShape(val shape: IconShape) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = min(size.width, size.height)
        val path = IconShapes.path(shape, side)
            ?: return Outline.Rounded(RoundRect(0f, 0f, side, side, CornerRadius(side * SYSTEM_PREVIEW_RADIUS)))
        return Outline.Generic(path.asComposePath())
    }

    private companion object {
        /** Corner radius of the stand-in for the phone's own mask, as a fraction of the side. */
        const val SYSTEM_PREVIEW_RADIUS = 0.18f
    }
}
