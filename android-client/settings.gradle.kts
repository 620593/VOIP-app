pluginManagement {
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
        // For Agora SDK and WebRTC
        maven { url = java.net.URI("https://jitpack.io") }
    }
}

rootProject.name = "ZeroCostVoIP"
include(":app")
