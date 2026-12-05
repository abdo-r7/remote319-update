import com.android.build.api.artifact.SingleArtifact
import noor.buildlogic.ApkSecretsCheck
import java.util.Properties

plugins {
    alias(libs.plugins.noor.android.application)
    alias(libs.plugins.noor.android.compose)
    alias(libs.plugins.noor.android.hilt)
    alias(libs.plugins.roborazzi)
}

/**
 * Release signing is read from `keystore.properties` (git-ignored) or from environment
 * variables, never from source. Without them `assembleRelease` produces an *unsigned* APK.
 * See docs/BUILD_GUIDE.md.
 */
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun signingValue(key: String, env: String): String? =
    keystoreProperties.getProperty(key) ?: providers.environmentVariable(env).orNull

val releaseStoreFile: String? = signingValue("storeFile", "NOOR_KEYSTORE_FILE")

/** Must never be inside the APK: ApkSecretsCheck looks for them (and never prints them). */
val signingSecrets: List<String> = listOfNotNull(
    signingValue("storePassword", "NOOR_KEYSTORE_PASSWORD"),
    signingValue("keyPassword", "NOOR_KEY_PASSWORD"),
)

android {
    namespace = "com.noor.launcher"

    defaultConfig {
        applicationId = "com.noor.launcher"
        versionCode = 10_012
        versionName = "1.0.0-alpha12"
        vectorDrawables.useSupportLibrary = false
    }

    androidResources {
        // Arabic is the default (values/), English is values-en/.
        localeFilters += setOf("ar", "en")
        generateLocaleConfig = true
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "NOOR_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "NOOR_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "NOOR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

// PermissionsGuardTest reads the manifest that ships: the release one, with every library's
// additions merged in, so a permission cannot slip in unnoticed. It also reads the document that
// explains each permission, so an edit there alone runs the test again.
// And no release APK is built without the check that it carries no secret (ApkSecretsCheck).
val permissionsDoc = rootProject.file("docs/PERMISSIONS.md")
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        tasks.withType<Test>().configureEach {
            inputs.file(manifest).withPropertyName("releaseManifest").withPathSensitivity(PathSensitivity.NONE)
            inputs.file(permissionsDoc).withPropertyName("permissionsDoc").withPathSensitivity(PathSensitivity.NONE)
            jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dnoor.releaseManifest=${manifest.get().asFile.absolutePath}") })
        }
        val secretsCheck = tasks.register<ApkSecretsCheck>("checkReleaseApkSecrets") {
            apkFolder.set(variant.artifacts.get(SingleArtifact.APK))
            forbidden.set(signingSecrets)
            report.set(layout.buildDirectory.file("reports/apk-secrets/release.txt"))
        }
        tasks.matching { it.name == "assembleRelease" }.configureEach { dependsOn(secretsCheck) }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:islamic"))
    implementation(project(":core:ai"))
    implementation(project(":feature:home"))
    implementation(project(":feature:appdrawer"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:islamic"))
    implementation(project(":feature:widgets"))
    implementation(project(":feature:ai"))
    implementation(project(":feature:alarms"))
    implementation(project(":feature:controlcenter"))
    implementation(project(":feature:privacy"))
    implementation(project(":feature:spaces"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.profileinstaller)

    testImplementation(project(":core:testing"))
    testImplementation(project(":core:search"))
    testImplementation(project(":core:database"))
    testImplementation(libs.room.runtime)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
}
