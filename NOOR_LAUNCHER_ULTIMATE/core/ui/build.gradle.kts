plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.compose)
}

android {
    namespace = "com.noor.launcher.core.ui"
}

dependencies {
    api(project(":core:designsystem"))
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:islamic"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // android.icu (place names) and the sheets' touch tests need the Android runtime.
    testImplementation(libs.robolectric)
    testImplementation(project(":core:testing"))
}
