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
rootProject.name = "nga-forum-lite"

include(":app")
include(":core:common")
include(":core:model")
include(":core:network")
include(":core:bbcode")
include(":core:session")
include(":core:database")
include(":feature:auth")
include(":feature:board")
include(":feature:topic")
include(":feature:post")
include(":feature:message")
include(":feature:user")
include(":feature:search")
include(":feature:settings")
