import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.noor.launcher.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "noor.android.application"
            implementationClass = "noor.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "noor.android.library"
            implementationClass = "noor.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "noor.android.compose"
            implementationClass = "noor.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "noor.android.feature"
            implementationClass = "noor.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("androidHilt") {
            id = "noor.android.hilt"
            implementationClass = "noor.buildlogic.AndroidHiltConventionPlugin"
        }
        register("androidRoom") {
            id = "noor.android.room"
            implementationClass = "noor.buildlogic.AndroidRoomConventionPlugin"
        }
        register("jvmLibrary") {
            id = "noor.jvm.library"
            implementationClass = "noor.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}
