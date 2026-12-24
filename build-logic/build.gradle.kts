// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// build-logic: the Gradle plugins of this repository. lumen.module: a module APK from its recipe, unsigned, with the
// Android SDK's own tools (aapt2, javac, d8, zipalign), plus each module's host test and mutation check. lumen.sdk: the
// copy of the module SDK out of Lumen OS.
plugins {
    `kotlin-dsl`
}

dependencies {
    // HiddenApi.kt: the stub methods of build-logic/hidden-api.txt
    implementation("org.ow2.asm:asm:9.8")
}

gradlePlugin {
    plugins {
        create("module") {
            id = "lumen.module"
            implementationClass = "org.lumen.modules.build.ModulePlugin"
        }
        create("sdk") {
            id = "lumen.sdk"
            implementationClass = "org.lumen.modules.build.SdkPlugin"
        }
    }
}
