plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.hilt)
}

android {
    namespace = "com.noor.launcher.core.common"
}

dependencies {
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}
