plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.noor.launcher.core.designsystem"
}

// The component catalog (src/debug) is pictured in src/test/screenshots, next to its tests.
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.animation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
