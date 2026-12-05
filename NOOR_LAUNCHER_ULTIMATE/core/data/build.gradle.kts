plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.hilt)
}

android {
    namespace = "com.noor.launcher.core.data"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:islamic"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.process)

    testImplementation(project(":core:testing"))
    testImplementation(libs.room.runtime)
    // The backup test restores settings into a real settings file.
    testImplementation(libs.androidx.datastore.preferences)
}
