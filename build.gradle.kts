// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
import org.lumen.modules.build.NodeTest

plugins {
    id("lumen.module") apply false
    id("lumen.tests") apply false
    id("lumen.sdk")
    id("lumen.store")
}

subprojects {
    apply(plugin = if (file("app.layers").isFile) "lumen.module" else "lumen.tests")
}

val checkModules = tasks.register("checkModules") {
    group = "verification"
    description = "what the menu and the Store ask of every module: rows, places, texts, manifest, picture, licence header"
    dependsOn(":checks:check")
}

val decoderTest = tasks.register<NodeTest>("decoderTest") {
    group = "verification"
    description = "the web page that decodes an EDID or a CEC log, tools/hosted/lumen-decoder (Node 20 or Docker, else it says that it is left out)"
    root = layout.projectDirectory
    service = "tools/hosted/lumen-decoder"
    // the decoders are those of the pages of two modules
    sources.from("tools/hosted/lumen-decoder", "apps/modules/edid-info/assets/web/js", "apps/modules/cec-tools/assets/web/js")
    needed = providers.environmentVariable("CI").map { it == "true" }.orElse(false)
    report = layout.buildDirectory.file("decoder-test.txt")
}

tasks.register("check") {
    group = "verification"
    description = "the tests of every module, checkModules, checkStore, decoderTest and the tests of the build itself"
    dependsOn(checkModules, "checkStore", decoderTest, gradle.includedBuild("build-logic").task(":test"))
    dependsOn(subprojects.map { "${it.path}:check" })
}

tasks.register("mutants") {
    group = "verification"
    description = "breaks every module on purpose and asks whether its tests see it. -Ponly=WORDS for some of the faults of one module"
    dependsOn(subprojects.map { "${it.path}:mutants" })
}

layout.buildDirectory = file("build/root")
