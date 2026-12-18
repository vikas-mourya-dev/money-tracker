pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "MoneyTracker"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":core:designsystem")
include(":core:datastore")
include(":core:model")
include(":core:database")
include(":core:data")
include(":core:network")
include(":feature:home")
include(":feature:dashboard")
include(":feature:reports")
include(":feature:more")
include(":feature:transactions")
include(":feature:sources")
include(":feature:categories")
include(":feature:onboarding")
include(":feature:auth")
include(":feature:settings")
include(":feature:support")
include(":feature:planning")
include(":feature:debts")
