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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "ViviGpt"

include(
  ":app",
  ":core:common",
  ":core:model",
  ":core:designsystem",
  ":core:llm",
  ":core:data",
  ":feature:chat:api",
  ":feature:chat:impl",
  ":feature:localmodel:api",
  ":feature:localmodel:impl",
  ":feature:web:api",
  ":feature:web:impl",
  ":feature:settings:api",
  ":feature:settings:impl",
)
