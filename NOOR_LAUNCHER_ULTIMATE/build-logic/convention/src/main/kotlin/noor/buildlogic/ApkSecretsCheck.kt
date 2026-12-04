package noor.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.util.zip.ZipFile

/**
 * The release APK carries no secret. NOOR has no API key of its own (the user brings theirs, and it
 * is stored on their phone only), so any key in the APK is a mistake: an Anthropic, OpenAI, Google,
 * GitHub, AWS or Slack key, a private key, a keystore file, or the release signing passwords.
 *
 * Every entry is read uncompressed, as bytes (dex and UTF-8 strings) and as UTF-16 (strings in
 * resources). A match fails the build, naming the kind and the entry but never the value.
 * Before reading the APK the check proves it would catch each kind, so it cannot pass by being
 * broken.
 */
abstract class ApkSecretsCheck : DefaultTask() {

    /** The folder AGP writes the variant's APK to. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apkFolder: DirectoryProperty

    /** Exact strings that must not appear, such as the signing passwords. Never printed. */
    @get:Internal
    abstract val forbidden: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val forbidden = forbidden.get().filter { it.length >= SecretScanner.MIN_FORBIDDEN_LENGTH }
        SecretScanner.selfTest(forbidden)
        val apks = apkFolder.get().asFile.listFiles { file -> file.extension == "apk" }.orEmpty().sortedBy(File::getName)
        if (apks.isEmpty()) throw GradleException("No APK in ${apkFolder.get().asFile}")
        val lines = apks.map { apk ->
            val findings = SecretScanner.scanApk(apk, forbidden)
            if (findings.isNotEmpty()) {
                throw GradleException(
                    "${apk.name} must carry no secret, but contains:\n" + findings.joinToString("\n") { "  - $it" } +
                        "\nRemove it from the source. NOOR ships no key: the user adds their own on the phone.",
                )
            }
            "${apk.name}: no secrets (${SecretScanner.PATTERNS.size} key formats, ${forbidden.size} signing values, file names)"
        }
        report.get().asFile.writeText(lines.joinToString("\n", postfix = "\n"))
    }
}

/** Finds secrets in bytes. Reports what kind and where, never the secret itself. */
object SecretScanner {
    const val MIN_FORBIDDEN_LENGTH = 6

    val PATTERNS: List<Pair<String, Regex>> = listOf(
        "an Anthropic API key" to Regex("sk-ant-[A-Za-z0-9_-]{20,}"),
        "an OpenAI-style API key" to Regex("sk-(?:proj-)?[A-Za-z0-9_]{32,}"),
        "a Google API key" to Regex("AIza[0-9A-Za-z_-]{35}"),
        "a GitHub token" to Regex("gh[pousr]_[A-Za-z0-9]{36,}"),
        "an AWS access key" to Regex("(?:AKIA|ASIA)[0-9A-Z]{16}"),
        "a Slack token" to Regex("xox[abprs]-[A-Za-z0-9-]{10,}"),
        "a private key" to Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    )

    private val SECRET_FILES = listOf(".jks", ".keystore", ".p12", ".pfx", "keystore.properties", "local.properties")

    fun scanApk(apk: File, forbidden: List<String>): List<String> = ZipFile(apk).use { zip ->
        zip.entries().asSequence().filterNot { it.isDirectory }.flatMap { entry ->
            val name = entry.name
            val byName = listOfNotNull("a keystore or local configuration file".takeIf { SECRET_FILES.any { name.endsWith(it, ignoreCase = true) } })
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            (byName + find(bytes, forbidden)).distinct().map { "$it in $name" }
        }.toList()
    }

    /** The kinds of secret in [bytes]; [forbidden] matches are reported without saying which. */
    fun find(bytes: ByteArray, forbidden: List<String>): List<String> {
        val texts = listOf(
            String(bytes, Charsets.ISO_8859_1),
            String(bytes, Charsets.UTF_16LE),
            if (bytes.size > 1) String(bytes, 1, bytes.size - 1, Charsets.UTF_16LE) else "",
        )
        val kinds = PATTERNS.filter { (_, pattern) -> texts.any { pattern.containsMatchIn(it) } }.map { it.first }
        val signing = forbidden.any { secret ->
            val asBytes = String(secret.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)
            texts[0].contains(asBytes) || texts[1].contains(secret) || texts[2].contains(secret)
        }
        return kinds + listOfNotNull("a release signing value".takeIf { signing })
    }

    /**
     * Plants one secret of each kind (built at run time, so none is written in the source), in
     * UTF-8 and in UTF-16 at both byte offsets, and fails unless each one is found.
     */
    fun selfTest(forbidden: List<String>) {
        val filler = "Zx9Qw7Er5Ty3Ui1Op8As6Df4Gh2Jk0Lm".repeat(2)
        val samples = listOf(
            "an Anthropic API key" to "sk-" + "ant-" + "api03-" + filler,
            "an OpenAI-style API key" to "sk-" + filler,
            "a Google API key" to "AI" + "za" + filler.take(35),
            "a GitHub token" to "gh" + "p_" + filler.take(36),
            "an AWS access key" to "AK" + "IA" + "Q7W3E5R1T9Y2U4I6",
            "a Slack token" to "xo" + "xb-" + filler.take(24),
            "a private key" to "-----BEGIN " + "RSA PRIVATE" + " KEY-----",
        ) + forbidden.map { "a release signing value" to it }
        check(samples.map { it.first }.containsAll(PATTERNS.map { it.first })) { "Every key format needs a sample" }
        for ((kind, secret) in samples) {
            val encodings = listOf(
                "padding " + secret + " padding",
            ).flatMap { text ->
                listOf(
                    text.toByteArray(Charsets.UTF_8),
                    text.toByteArray(Charsets.UTF_16LE),
                    byteArrayOf(0) + text.toByteArray(Charsets.UTF_16LE),
                )
            }
            for (bytes in encodings) {
                if (kind !in find(bytes, forbidden)) throw GradleException("The APK secrets check could not find $kind in its own sample")
            }
        }
        val clean = "NOOR OS ULTIMATE · نور · sk-ant- · AKIA".toByteArray(Charsets.UTF_8)
        val falseAlarm = find(clean, emptyList())
        if (falseAlarm.isNotEmpty()) throw GradleException("The APK secrets check saw ${falseAlarm.first()} in clean text")
    }
}
