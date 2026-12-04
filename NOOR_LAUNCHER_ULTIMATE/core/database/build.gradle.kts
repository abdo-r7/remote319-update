plugins {
    alias(libs.plugins.noor.android.library)
    alias(libs.plugins.noor.android.hilt)
    alias(libs.plugins.noor.android.room)
}

android {
    namespace = "com.noor.launcher.core.database"
    // The committed schemas, for MigrationTestHelper in the JVM tests.
    sourceSets["test"].assets.directories.add("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
}
