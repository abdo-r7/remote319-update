plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.controlcenter"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)

    testImplementation(project(":core:islamic"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
