pluginManagement {
  repositories {
    maven {
      name = "AlibabaGoogleMirror"
      url = uri("https://maven.aliyun.com/repository/google")
    }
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
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "com.google.devtools.ksp") {
        useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:${requested.version}")
      }
    }
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    maven {
      name = "AlibabaGoogleMirror"
      url = uri("https://maven.aliyun.com/repository/google")
    }
    google()
    mavenCentral()
  }
}

rootProject.name = "TradePause"

include(":app")
