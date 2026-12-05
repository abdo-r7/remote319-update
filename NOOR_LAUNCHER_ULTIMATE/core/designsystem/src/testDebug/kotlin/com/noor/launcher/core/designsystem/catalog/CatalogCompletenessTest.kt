package com.noor.launcher.core.designsystem.catalog

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorMotion
import com.noor.launcher.core.designsystem.theme.NoorPalette
import com.noor.launcher.core.designsystem.theme.NoorRadius
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.theme.NoorTypography
import com.noor.launcher.core.designsystem.theme.noorDarkColors
import com.noor.launcher.core.designsystem.theme.noorLightColors
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import org.junit.Test

/**
 * The catalog is only useful if it shows everything. These tests read the design system's own
 * declarations and fail when a token or an icon is missing from the catalog, or shown under the
 * wrong name.
 */
class CatalogCompletenessTest {

    /** The properties a Kotlin class or object declares, by name (compiler-made fields left out). */
    private fun declared(type: Class<*>, vararg skip: String): Map<String, Field> =
        type.declaredFields
            .filterNot { it.isSynthetic || it.name == "INSTANCE" || it.name.startsWith("$") }
            .associateBy { it.name.removeSuffix("\$delegate") }
            .filterKeys { it !in skip }
            .onEach { it.value.isAccessible = true }

    private fun <T> names(tokens: List<Pair<String, T>>) = tokens.map { it.first }

    @Test
    fun `every semantic colour is shown under its own name`() {
        val fields = declared(NoorColors::class.java, "isDark")
        for (colors in listOf(noorDarkColors(), noorLightColors())) {
            val tokens = colorTokens(colors)
            assertThat(names(tokens)).containsExactlyElementsIn(fields.keys)
            tokens.forEach { (name, color) ->
                assertWithMessage(name).that(fields.getValue(name).getLong(colors)).isEqualTo(color.value.toLong())
            }
        }
    }

    @Test
    fun `every palette colour is shown under its own name`() {
        val fields = declared(NoorPalette::class.java)
        val tokens = paletteTokens()
        assertThat(names(tokens)).containsExactlyElementsIn(fields.keys)
        tokens.forEach { (name, color) ->
            assertWithMessage(name).that(fields.getValue(name).getLong(null)).isEqualTo(color.value.toLong())
        }
    }

    @Test
    fun `every type style is shown under its own name`() {
        val type = NoorTypography()
        val fields = declared(NoorTypography::class.java)
        val tokens = typeTokens(type)
        assertThat(names(tokens)).containsExactlyElementsIn(fields.keys)
        tokens.forEach { (name, style) -> assertWithMessage(name).that(fields.getValue(name).get(type)).isEqualTo(style) }
    }

    @Test
    fun `every spacing, radius and size is shown under its own name`() {
        listOf(
            NoorSpacing::class.java to spacingTokens(),
            NoorRadius::class.java to radiusTokens(),
            NoorSizes::class.java to sizeTokens(),
        ).forEach { (type, tokens) ->
            val fields = declared(type)
            assertWithMessage(type.simpleName).that(names(tokens)).containsExactlyElementsIn(fields.keys)
            tokens.forEach { (name, dp) -> assertWithMessage(name).that(fields.getValue(name).getFloat(null)).isEqualTo(dp.value) }
        }
    }

    @Test
    fun `every shape is shown under its own name`() {
        // `material` is the same shapes handed to Material 3, not a token of its own.
        val fields = declared(NoorShapes::class.java, "material")
        val tokens = shapeTokens()
        assertThat(names(tokens)).containsExactlyElementsIn(fields.keys)
        tokens.forEach { (name, shape) -> assertWithMessage(name).that(fields.getValue(name).get(null)).isSameInstanceAs(shape) }
    }

    @Test
    fun `every icon is shown under its own name`() {
        val fields = declared(NoorIcons::class.java)
        val tokens = iconTokens()
        assertThat(names(tokens)).containsExactlyElementsIn(fields.keys)
        tokens.forEach { (name, icon) ->
            val lazy = fields.getValue(name).get(null) as Lazy<*>
            assertWithMessage(name).that(lazy.value).isSameInstanceAs(icon)
        }
    }

    @Test
    fun `every motion spec is shown under its own name`() {
        val specs = NoorMotion::class.java.declaredMethods.filter {
            Modifier.isPublic(it.modifiers) &&
                (FiniteAnimationSpec::class.java.isAssignableFrom(it.returnType) || InfiniteRepeatableSpec::class.java.isAssignableFrom(it.returnType))
        }.associateBy { it.name }
        for (motion in listOf(NoorMotion(reduced = false), NoorMotion(reduced = true))) {
            // A looping spec would be counted too, and fail: NOOR keeps none (nothing moves for decoration).
            val tokens = motionCurves(motion)
            assertThat(names(tokens)).containsExactlyElementsIn(specs.keys)
            tokens.forEach { (name, spec) -> assertWithMessage(name).that(specs.getValue(name).invoke(motion)).isEqualTo(spec) }
        }
    }
}
