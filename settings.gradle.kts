pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "guil"

include(":guil-layout", ":guil-ui", ":examples:java2d", ":examples:web")
