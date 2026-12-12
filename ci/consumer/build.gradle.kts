plugins {
    java
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

repositories {
    mavenLocal()
    mavenCentral()
}

val libraryVersion = providers.gradleProperty("releaseVersion").getOrElse("0.1.0-SNAPSHOT")

dependencies {
    implementation("dev.aika.guil:guil-layout:$libraryVersion")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Compile the portable demo with just the published graph dependency, independently of the layout suite.
val graphTest = testing.suites.register("graphTest", JvmTestSuite::class.java) {
    useJUnitJupiter("5.13.4")
    sources.java.srcDir("../../examples/graph/src/main/java")
    dependencies {
        implementation("dev.aika.guil:guil-graph:$libraryVersion")
    }
}

tasks.check { dependsOn(graphTest) }
