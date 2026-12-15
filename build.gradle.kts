// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
plugins {
    id("lumen.module") apply false
}

subprojects {
    apply(plugin = "lumen.module")
}

tasks.register("mutants") {
    group = "verification"
    description = "the mutation check of every module"
    dependsOn(subprojects.map { "${it.path}:mutants" })
}

layout.buildDirectory = file("build/root")
