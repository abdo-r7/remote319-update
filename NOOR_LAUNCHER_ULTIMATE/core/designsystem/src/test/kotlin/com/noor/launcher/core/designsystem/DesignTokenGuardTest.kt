package com.noor.launcher.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * NOOR's look lives in core/designsystem. Colours, type, shapes and motion are tokens there, so a
 * change to the identity is one change, contrast (ContrastTest) holds on every screen, and Reduce
 * Motion and Battery Saver reach every animation.
 *
 * This test reads the Kotlin sources of every other module (main and debug, not tests: test
 * fixtures may paint a fake photo wallpaper) and fails on a value that bypasses the tokens. A real
 * exception goes in [allowed] with its reason; an exception that no longer matches anything fails
 * too, so the list cannot rot.
 */
class DesignTokenGuardTest {

    private enum class Rule(val fix: String) {
        ColourLiteral("use a Noor.colors token"),
        PaletteRead("read the semantic Noor.colors, never NoorPalette"),
        MaterialThemeRead("use Noor.colors, Noor.type and NoorShapes, not MaterialTheme"),
        TextSize("use a Noor.type style"),
        Font("use a Noor.type style (IBM Plex Sans Arabic)"),
        Shape("use a NoorShapes token"),
        AnimationSpec("use a Noor.motion spec"),
        DefaultMotion("pass a Noor.motion spec: the library default ignores Reduce Motion and Battery Saver"),
    }

    private val patterns = mapOf(
        Rule.ColourLiteral to Regex(
            """\bColor\(\s*(0x|\d|red\s*=)|\bColor\.(White|Black|Red|Green|Blue|Yellow|Cyan|Magenta|Gray|DarkGray|LightGray)\b""" +
                """|\bColor\.(rgb|argb|parseColor|valueOf)\(|\bcolorResource\(""",
        ),
        Rule.PaletteRead to Regex("""\bNoorPalette\."""),
        Rule.MaterialThemeRead to Regex("""\bMaterialTheme\.(colorScheme|typography|shapes)\b"""),
        Rule.TextSize to Regex("""\b\d+(\.\d+)?\.(sp|em)\b|\bTextUnit\("""),
        Rule.Font to Regex("""\bFontFamily\(|\bFont\(\s*R\.font|\bTypeface\."""),
        Rule.Shape to Regex(
            """\b(RoundedCornerShape|CutCornerShape|AbsoluteRoundedCornerShape|AbsoluteCutCornerShape|ContinuousRoundedShape)\(|\bCircleShape\b""",
        ),
        Rule.AnimationSpec to Regex("""\b(tween|spring|keyframes|repeatable|infiniteRepeatable|snap)\s*[(<{]"""),
    )

    /**
     * Calls that animate with a library default unless given a spec. Their arguments must name a
     * NOOR motion spec: `Noor.motion.standard()`, or a value named for it (`pageTurnMotion`).
     */
    private val animationCalls = Regex(
        """\b(animate\w*AsState|animate(Float|Color|Dp|Value|IntOffset|Offset|Int)|animateTo|animateScrollTo\w*|animateContentSize""" +
            """|animateItem|AnimatedVisibility|AnimatedContent|Crossfade|fadeIn|fadeOut|slideIn\w*|slideOut\w*|scaleIn|scaleOut""" +
            """|expandIn|expandVertically|expandHorizontally|shrinkOut|shrinkVertically|shrinkHorizontally)\s*\(""",
    )

    private data class Allowed(val path: String, val rule: Rule, val why: String)

    /** Justified exceptions, by path (relative to the project root). None are needed today. */
    private val allowed: List<Allowed> = emptyList()

    private data class Finding(val rule: Rule, val line: Int, val code: String)

    /** Comments are blanked (newlines kept, so line numbers stay true). */
    private fun stripComments(source: String): String =
        source
            .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)) { m -> m.value.replace(Regex("[^\n]"), " ") }
            .replace(Regex("""//[^\n]*"""), "")

    /** The text from [open] (a parenthesis) to its matching close. */
    private fun argumentsAt(text: String, open: Int): String {
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return text.substring(open, i + 1)
            }
        }
        return text.substring(open)
    }

    private fun scan(source: String): List<Finding> {
        val text = stripComments(source)
        fun lineOf(index: Int) = text.substring(0, index).count { it == '\n' } + 1
        fun codeAt(line: Int) = text.lines()[line - 1].trim()
        val findings = mutableListOf<Finding>()
        patterns.forEach { (rule, regex) ->
            regex.findAll(text).forEach { m -> lineOf(m.range.first).let { findings += Finding(rule, it, codeAt(it)) } }
        }
        animationCalls.findAll(text).forEach { m ->
            val args = argumentsAt(text, m.range.last)
            if (!args.contains("motion", ignoreCase = true)) lineOf(m.range.first).let { findings += Finding(Rule.DefaultMotion, it, codeAt(it)) }
        }
        return findings
    }

    private val root: File by lazy {
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    }

    /** Kotlin sources outside the design system that ship in an APK (main and debug). */
    private val sources: List<File> by lazy {
        root.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".gradle" && it.name != "build-logic" }
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val path = file.relativeTo(root).invariantSeparatorsPath
                ("/src/main/" in path || "/src/debug/" in path) && !path.startsWith("core/designsystem/")
            }
            .toList()
    }

    @Test
    fun `the guard reads the screens`() {
        val paths = sources.map { it.relativeTo(root).invariantSeparatorsPath }
        assertThat(paths.size).isAtLeast(40)
        assertThat(paths).containsAtLeast(
            "feature/home/src/main/kotlin/com/noor/launcher/feature/home/HomeScreen.kt",
            "feature/settings/src/main/kotlin/com/noor/launcher/feature/settings/SettingsScreen.kt",
            "core/ui/src/main/kotlin/com/noor/launcher/core/ui/AppIcon.kt",
            "app/src/main/kotlin/com/noor/launcher/HomeActivity.kt",
        )
    }

    @Test
    fun `screens use the design tokens`() {
        val unused = allowed.toMutableSet()
        val report = sources.flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            scan(file.readText()).filterNot { finding ->
                allowed.firstOrNull { it.path == path && it.rule == finding.rule }?.also(unused::remove) != null
            }.map { "$path:${it.line}  ${it.rule}: ${it.rule.fix}\n    ${it.code}" }
        }
        assertWithMessage("Raw design values outside core/designsystem:\n" + report.joinToString("\n")).that(report).isEmpty()
        assertWithMessage("Exceptions that no longer match anything: remove them").that(unused).isEmpty()
    }

    // The guard's own patterns, so it neither misses nor cries wolf ------------------------------

    private fun rulesIn(code: String) = scan(code).map { it.rule }.toSet()

    @Test
    fun `finds raw values`() {
        assertThat(rulesIn("val c = Color(0xFF071426)")).containsExactly(Rule.ColourLiteral)
        assertThat(rulesIn("tint = Color.White")).containsExactly(Rule.ColourLiteral)
        assertThat(rulesIn("val c = NoorPalette.ElectricBlue")).containsExactly(Rule.PaletteRead)
        assertThat(rulesIn("color = MaterialTheme.colorScheme.primary")).containsExactly(Rule.MaterialThemeRead)
        assertThat(rulesIn("style = Noor.type.body.copy(fontSize = 15.sp)")).containsExactly(Rule.TextSize)
        assertThat(rulesIn("Modifier.clip(RoundedCornerShape(12.dp))")).containsExactly(Rule.Shape)
        assertThat(rulesIn("Modifier.clip(CircleShape)")).containsExactly(Rule.Shape)
        assertThat(rulesIn("animateFloatAsState(1f, tween(300))")).containsExactly(Rule.AnimationSpec, Rule.DefaultMotion)
        assertThat(rulesIn("val a by animateFloatAsState(if (on) 1f else 0f, label = \"a\")")).containsExactly(Rule.DefaultMotion)
        assertThat(rulesIn("AnimatedVisibility(visible) { Text(\"\") }")).containsExactly(Rule.DefaultMotion)
        assertThat(rulesIn("pagerState.animateScrollToPage(0)")).containsExactly(Rule.DefaultMotion)
    }

    @Test
    fun `accepts token use`() {
        assertThat(rulesIn("Modifier.background(Color.Transparent).clip(NoorShapes.medium)")).isEmpty()
        assertThat(rulesIn("Text(label, style = Noor.type.label, color = Noor.colors.textPrimary)")).isEmpty()
        assertThat(rulesIn("val a by animateFloatAsState(\n    target,\n    Noor.motion.settle(),\n    label = \"cell\",\n)")).isEmpty()
        assertThat(rulesIn("enter = slideInVertically(motion.emphasized()) { it / 8 } + fadeIn(motion.standard())")).isEmpty()
        assertThat(rulesIn("pagerState.animateScrollToPage(0, animationSpec = pageTurnMotion)")).isEmpty()
        assertThat(rulesIn("snapshotFlow { state.value }.collect { }")).isEmpty()
        assertThat(rulesIn("// Color(0xFF000000) in a comment\n/* tween(300) */ val x = 1")).isEmpty()
        assertThat(rulesIn("Modifier.size(12.dp).padding(NoorSpacing.md)")).isEmpty()
    }
}
