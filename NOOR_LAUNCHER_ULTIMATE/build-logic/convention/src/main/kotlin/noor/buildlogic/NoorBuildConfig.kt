package noor.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

/**
 * SDK levels for NOOR OS ULTIMATE.
 *
 * - [TARGET] = 35: the only target device (Infinix Hot 60 Pro, X6885) runs Android 15 / XOS 15,
 *   so runtime behaviour is pinned to and validated against API 35.
 * - [COMPILE] 37.2: required by the current stable AndroidX/Compose releases; compileSdk only
 *   controls which APIs are visible at build time and never changes runtime behaviour.
 * - [MIN] = 29: RoleManager (ROLE_HOME), Settings panels and gesture-navigation insets.
 */
internal object NoorSdk {
    const val COMPILE = 37
    const val COMPILE_MINOR = 2
    const val TARGET = 35
    const val MIN = 29
    val JAVA = JavaVersion.VERSION_17
}

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalStateException("Missing library alias '$alias' in libs.versions.toml") }

internal fun Project.configureKotlinCompilation() {
    // Modules whose tests are still to come only carry AGP's generated Robolectric config as
    // "test sources"; that must not fail the build.
    tasks.withType<Test>().configureEach {
        failOnNoDiscoveredTests.set(false)
    }
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-Xjsr305=strict",
                "-Xannotation-default-target=param-property",
            )
        }
    }
}
