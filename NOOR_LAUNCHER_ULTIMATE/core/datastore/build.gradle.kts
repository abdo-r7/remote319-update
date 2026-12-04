plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.hilt)
}

android {
    namespace = "com.noor.launcher.core.datastore"
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.androidx.datastore.preferences)
}
