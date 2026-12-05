package noor.buildlogic

import com.android.build.api.dsl.Lint
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Pure Kotlin/JVM module (no Android): fast to build and unit-test. Android Lint checks it too,
 * through the app's lint (which checks every module it depends on), with the same rules.
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        pluginManager.apply("com.android.lint")
        extensions.configure<Lint> {
            abortOnError = true
            warningsAsErrors = false
            disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
        }
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = NoorSdk.JAVA
            targetCompatibility = NoorSdk.JAVA
        }
        configureKotlinCompilation()
        dependencies {
            add("testImplementation", libs.lib("junit"))
            add("testImplementation", libs.lib("truth"))
        }
    }
}
