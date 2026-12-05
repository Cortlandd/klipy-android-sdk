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
        maven { url = uri("https://jitpack.io") }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Klipy"
include(":app")
include(":klipy")
include(":klipy-ui")
include(":demo")

// Develop the renderer with this SDK without publishing an intermediate Maven version.
val localAdSource = providers.gradleProperty("klipyAdsSource").orNull
    ?: file("ads-local.properties").takeIf { it.isFile }?.inputStream()?.use { stream ->
        java.util.Properties().apply { load(stream) }.getProperty("klipyAdsSource")
    }
localAdSource?.takeIf { it.isNotBlank() }?.let { source ->
    includeBuild(source) {
        dependencySubstitution {
            substitute(module("com.gitlab.kikliko:ads-android")).using(project(":ads-android"))
        }
    }
}
