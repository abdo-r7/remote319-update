plugins {
    alias(libs.plugins.noor.android.feature)
}

android {
    namespace = "com.noor.launcher.feature.appdrawer"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
