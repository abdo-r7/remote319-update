plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.hilt)
    alias(libs.plugins.noor.android.room)
}

android {
    namespace = "com.noor.launcher.core.database"
}

dependencies {
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
}
