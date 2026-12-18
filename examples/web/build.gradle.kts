import org.teavm.gradle.api.OptimizationLevel
import org.teavm.gradle.api.TeaVMExtension

plugins {
    java
    id("org.teavm") version "0.17.1"
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

sourceSets {
    main {
        java.srcDir("../shared/src/main/java")
    }
}

val teavm = extensions.getByType<TeaVMExtension>()

dependencies {
    implementation(project(":guil-ui"))
    implementation(teavm.libs.jsoApis)
}

teavm.wasmGC {
    mainClass.set("dev.aika.guil.examples.web.WebDemo")
    outputDir.set(layout.buildDirectory.dir("generated/teavm"))
    relativePathInOutputDir.set("wasm-gc")
    targetFileName.set("demo.wasm")
    modularRuntime.set(true)
    copyRuntime.set(true)
    obfuscated.set(false)
    debugInformation.set(false)
    optimization.set(OptimizationLevel.BALANCED)
}

val webSite by tasks.registering(Sync::class) {
    group = "distribution"
    description = "Packages the TeaVM WebAssembly demo as a standalone static site."

    dependsOn(tasks.named("buildWasmGC"))

    into(layout.buildDirectory.dir("site"))
    from("src/main/web")
    from("../shared/src/main/resources")
    from(layout.buildDirectory.dir("generated/teavm/wasm-gc")) {
        into("wasm-gc")
    }
}

tasks.named("assemble") {
    dependsOn(webSite)
}
