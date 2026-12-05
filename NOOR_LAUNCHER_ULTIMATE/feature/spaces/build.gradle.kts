plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.spaces"
}

dependencies {
    implementation(project(":core:search"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)

    testImplementation(project(":core:islamic"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
