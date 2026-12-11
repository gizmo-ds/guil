@file:Suppress("SpellCheckingInspection")

plugins {
    base
    `maven-publish`
}

group = "dev.aika.guil"
val publicationVersion = providers.gradleProperty("releaseVersion").getOrElse("0.1.0-SNAPSHOT")
version = publicationVersion
val repositoryPath = if (publicationVersion.endsWith("-SNAPSHOT")) "snapshots" else "releases"

subprojects {
    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
    }

    pluginManager.withPlugin("java-library") {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(17))
            withJavadocJar()
            withSourcesJar()
        }
        tasks.named<JavaCompile>("compileJava") {
            options.debugOptions.debugLevel = "lines,source"
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    tasks.withType<Javadoc>().configureEach {
        exclude("**/internal/**")
        options.encoding = "UTF-8"
        (options as StandardJavadocDocletOptions).apply {
            charSet("UTF-8")
            docEncoding("UTF-8")
            addStringOption("Xdoclint:none", "-quiet")
        }
    }

    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications {
                create<MavenPublication>("mavenJava") {
                    from(components["java"])
                }
            }

            repositories {
                maven {
                    // Keep the repository name for existing HTTP header credential properties.
                    name = "aikaReleases"
                    url = uri("https://maven.aika.dev/$repositoryPath")
                    credentials(HttpHeaderCredentials::class)
                    authentication {
                        create<HttpHeaderAuthentication>("header")
                    }
                }
            }
        }
    }
}
