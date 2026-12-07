plugins {
    base
    `maven-publish`
}

group = "dev.aika"
version = providers.gradleProperty("releaseVersion").getOrElse("0.1.0-SNAPSHOT")

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "maven-publish")

    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(17))
        withJavadocJar()
        withSourcesJar()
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

    extensions.configure<PublishingExtension> {
        publications {
            create<MavenPublication>("mavenJava") {
                from(components["java"])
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
}
