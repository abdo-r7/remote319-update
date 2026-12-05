pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NoorLauncherUltimate"

include(":app")

// Core layers (no feature depends on another feature)
include(":core:common")
include(":core:model")
include(":core:designsystem")
include(":core:ui")
include(":core:database")
include(":core:datastore")
include(":core:data")
include(":core:islamic")
include(":core:search")
include(":core:ai")
include(":core:testing")

// Features
include(":feature:home")
include(":feature:appdrawer")
include(":feature:settings")
include(":feature:islamic")
include(":feature:widgets")
include(":feature:ai")
include(":feature:alarms")
include(":feature:controlcenter")
include(":feature:privacy")
include(":feature:spaces")
