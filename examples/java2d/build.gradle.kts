plugins {
    application
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

dependencies {
    implementation(project(":guil-ui"))
}

application {
    mainClass.set("dev.aika.guil.examples.java2d.Java2dDemo")
}
