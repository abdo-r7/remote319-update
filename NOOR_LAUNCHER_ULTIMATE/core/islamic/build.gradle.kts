plugins {
    alias(libs.plugins.noor.jvm.library)
}

dependencies {
    api(project(":core:model"))
    implementation(libs.adhan)
}
