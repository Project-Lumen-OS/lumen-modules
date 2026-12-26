// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// build-logic: the Gradle plugins of this repository. lumen.module: a module APK from its recipe, unsigned, with the
// Android SDK's own tools (aapt2, javac, d8, zipalign). lumen.tests: the tests of a module and the faults that they must see
// (docs/TESTING.md), a part of lumen.module. lumen.sdk: the copy of the module SDK out of Lumen OS.
plugins {
    `kotlin-dsl`
}

dependencies {
    // HiddenApi.kt: the stub methods of build-logic/hidden-api.txt
    implementation("org.ow2.asm:asm:9.8")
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
        create("sdk") {
            id = "lumen.sdk"
            implementationClass = "org.lumen.modules.build.SdkPlugin"
        }
    }
}
