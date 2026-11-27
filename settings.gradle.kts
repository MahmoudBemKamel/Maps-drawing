pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "TactPlan"

include(":app")
include(":core:model")
include(":modules:database")
include(":modules:map")
include(":modules:drawing")
include(":modules:layer")
include(":modules:symbol")
include(":modules:project")
include(":modules:measurement")
include(":modules:export")
include(":modules:drive")
include(":modules:ui")
