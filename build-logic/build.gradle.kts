// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// build-logic: the Gradle plugins of this repository. lumen.module: a module APK from its recipe, unsigned, with the
// Android SDK's own tools (aapt2, javac, d8, zipalign). lumen.tests: the tests of a module and the faults that they must see
// (docs/TESTING.md), a part of lumen.module. lumen.os: the Lumen OS that they are built with.
plugins {
    `kotlin-dsl`
}

dependencies {
    // HiddenApi.kt: the stub methods of build-logic/hidden-api.txt
    implementation("org.ow2.asm:asm:9.8")
    // StoreEntry.kt: the catalogs of the Store
    implementation(libs.gson) { isTransitive = false }
    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

gradlePlugin {
    plugins {
        create("module") {
            id = "lumen.module"
            implementationClass = "org.lumen.modules.build.ModulePlugin"
        }
        create("tests") {
            id = "lumen.tests"
            implementationClass = "org.lumen.modules.build.TestsPlugin"
        }
        create("store") {
            id = "lumen.store"
            implementationClass = "org.lumen.modules.build.StorePlugin"
        }
        create("os") {
            id = "lumen.os"
            implementationClass = "org.lumen.modules.build.LumenOsPlugin"
        }
    }
}
