plugins {
    `java-library`
    `maven-publish`
}

group = "dev.aika"
version = providers.gradleProperty("releaseVersion").getOrElse("1.0.0-SNAPSHOT")

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
    withJavadocJar()
    withSourcesJar()
}

val generator = sourceSets.create("generator") {
    java.srcDir("src/generator/java")
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}

val jmh = sourceSets.create("jmh") {
    java.srcDir("src/jmh/java")
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}

dependencies {
    implementation("it.unimi.dsi:fastutil:8.5.18")
    implementation("com.google.guava:guava:33.5.0-jre")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.13.2")

    "generatorImplementation"("com.google.code.gson:gson:2.13.2")
    "generatorImplementation"("com.google.guava:guava:33.5.0-jre")

    "jmhImplementation"("org.openjdk.jmh:jmh-core:1.37")
    "jmhAnnotationProcessor"("org.openjdk.jmh:jmh-generator-annprocess:1.37")
    "jmhImplementation"("it.unimi.dsi:fastutil:8.5.18")
    "jmhImplementation"("com.google.guava:guava:33.5.0-jre")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.javadoc {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).apply {
        charSet("UTF-8")
        docEncoding("UTF-8")
        addStringOption("Xdoclint:none", "-quiet")
    }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "1g"
}

tasks.register<JavaExec>("generateLayoutTests") {
    group = "verification"
    description = "Generates GUIL layout test datasets from an external Taffy reference checkout."
    classpath = generator.runtimeClasspath
    mainClass.set("dev.aika.guil.generator.LayoutTestGenerator")
    val taffyRef = providers.gradleProperty("taffyReferenceDir")
    doFirst {
        if (!taffyRef.isPresent) {
            throw GradleException("Missing -PtaffyReferenceDir=/path/to/taffy")
        }
        args(taffyRef.get(), project.file("src/test/resources/dev/aika/guil/generated").absolutePath)
    }
}

tasks.register<JavaExec>("jmh") {
    group = "benchmark"
    description = "Runs JMH benchmarks for GUIL layout."
    classpath = jmh.runtimeClasspath
    mainClass.set("org.openjdk.jmh.Main")
    args("-wi", "3", "-i", "5", "-f", "1", "-prof", "gc")
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "guil"
        }
    }

    repositories {
        maven {
            name = "aikaReleases"
            url = uri("https://maven.aika.dev/releases")
            credentials(HttpHeaderCredentials::class)
            authentication {
                create<HttpHeaderAuthentication>("header")
            }
        }
    }
}
