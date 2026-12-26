// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
plugins {
    id("lumen.module") apply false
    id("lumen.tests") apply false
    id("lumen.sdk")
}

subprojects {
    apply(plugin = if (file("app.layers").isFile) "lumen.module" else "lumen.tests")
}

val checkModules = tasks.register("checkModules") {
    group = "verification"
    description = "what the menu and the Store ask of every module: rows, places, texts, manifest, picture, licence header"
    dependsOn(":checks:check")
}

val decoderTest = tasks.register<Exec>("decoderTest") {
    group = "verification"
    description = "the web page that decodes an EDID or a CEC log, tools/hosted/lumen-decoder (Node 20 or Docker, else it says that it is left out)"
    commandLine("sh", "tools/hosted/lumen-decoder/test/run.sh")
}

tasks.register("check") {
    group = "verification"
    description = "the tests of every module, checkModules, decoderTest and the tests of the build itself"
    dependsOn(checkModules, decoderTest, gradle.includedBuild("build-logic").task(":test"))
    dependsOn(subprojects.map { "${it.path}:check" })
}

tasks.register("mutants") {
    group = "verification"
    description = "breaks every module on purpose and asks whether its tests see it. -Ponly=WORDS for some of the faults of one module"
    dependsOn(subprojects.map { "${it.path}:mutants" })
}

layout.buildDirectory = file("build/root")
