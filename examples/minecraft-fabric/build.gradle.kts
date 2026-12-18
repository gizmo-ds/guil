plugins {
    id("fabric-loom") version "1.10.5"
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

repositories {
    maven("https://maven.terraformersmc.com/releases/") {
        content { includeGroup("dev.emi") }
    }
}

sourceSets.main {
    java.srcDir("../graph/src/main/java")
    java.srcDir("../shared/src/main/java")
    resources.srcDir("../shared/src/main/resources")
}

dependencies {
    minecraft("com.mojang:minecraft:1.20.1")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
    modImplementation(fabricApi.module("fabric-screen-api-v1", "0.92.13+1.20.1"))

    val emi = "dev.emi:emi-fabric:1.1.24+1.20.1"
    modCompileOnly("$emi:api")
    modLocalRuntime(emi)
    modLocalRuntime("net.fabricmc.fabric-api:fabric-api:0.92.13+1.20.1")

    implementation(project(":guil-ui"))
    implementation(project(":guil-graph"))
    include(project(":guil-graph"))
    include(project(":guil-ui"))
    include(project(":guil-layout"))

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

loom {
    accessWidenerPath = file("src/main/resources/guil.accesswidener")
    runs.named("client") {
        runDir("build/run-1.20.1")
    }
}

tasks.test {
    useJUnitPlatform()
    workingDir(layout.buildDirectory)
}
