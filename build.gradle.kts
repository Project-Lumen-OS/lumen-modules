// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
plugins {
    id("lumen.module") apply false
    id("lumen.sdk")
}

subprojects {
    apply(plugin = "lumen.module")
}

val checkModules = tasks.register<Exec>("checkModules") {
    group = "verification"
    description = "what the menu and the Store ask of every module: rows, places, texts, manifest, picture, licence header"
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("sh", "checks/run.sh")
}

val decoderTest = tasks.register<Exec>("decoderTest") {
    group = "verification"
    description = "the web page that decodes an EDID or a CEC log, tools/hosted/lumen-decoder (Node 20 or Docker, else it says that it is left out)"
    commandLine("sh", "tools/hosted/lumen-decoder/test/run.sh")
}

tasks.register("check") {
    group = "verification"
    description = "the host test of every module, checkModules and decoderTest"
    dependsOn(checkModules, decoderTest)
    dependsOn(subprojects.map { "${it.path}:check" })
}

tasks.register("mutants") {
    group = "verification"
    description = "the mutation check of every module"
    dependsOn(subprojects.map { "${it.path}:mutants" })
}

layout.buildDirectory = file("build/root")
