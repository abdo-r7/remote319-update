plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.alarms"
}

dependencies {
    implementation(project(":core:islamic"))
    implementation(project(":core:search"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    testImplementation(project(":core:database"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.room.runtime)
}
