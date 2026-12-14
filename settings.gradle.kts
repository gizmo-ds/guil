pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") {
            content {
                includeGroup("fabric-loom")
                includeGroupByRegex("net\\.fabricmc(\\..+)?")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "guil"

include(
    ":guil-layout",
    ":guil-ui",
    ":guil-graph",
    ":guil-markdown",
    ":examples:java2d",
    ":examples:web",
    ":examples:minecraft-fabric",
)
