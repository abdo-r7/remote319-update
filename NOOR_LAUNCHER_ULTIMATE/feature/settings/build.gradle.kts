plugins {
    alias(libs.plugins.noor.android.feature)
}

dependencies {
    implementation(project(":core:islamic"))
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

android {
    namespace = "com.noor.launcher.feature.settings"
}
