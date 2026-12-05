plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.privacy"
}

dependencies {
    implementation(project(":core:ai"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
