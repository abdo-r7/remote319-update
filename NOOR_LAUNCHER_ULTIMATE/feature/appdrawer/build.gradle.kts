plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.appdrawer"
}

dependencies {
    implementation(project(":core:search"))
    implementation(libs.androidx.activity.compose)
}
