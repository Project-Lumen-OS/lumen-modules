// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// The Gradle build of the Lumen OS modules: one project per module folder of apps/modules (and the template), each
// built from its recipe app.layers into an unsigned APK (build/apks/<id>.apk), with its tests (docs/TESTING.md).
//   ./gradlew assemble        every module APK, unsigned
//   ./gradlew check           the tests of every module, and what the menu and the Store ask of all of them (:checks)
//   ./gradlew mutants         breaks every module on purpose and asks whether its tests see it
//   ./gradlew :clipguard:assemble :clipguard:check   one module
//   ./gradlew checkLumenOs    the menus of all models and the Store of Lumen OS, asked about the modules
// Needs JDK 21 and an Android SDK with platforms;android-34 and build-tools;36.0.0 (ANDROID_HOME).
// Maven Central is read through Google's mirror first: Maven Central answers GitHub's runners with 429 at busy times.
pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        gradlePluginPortal()
        mavenCentral()
    }
}

// Lumen OS at the commit of gradle.properties (LumenOs.kt): the SDK of the modules is there and has no copy here
plugins { id("lumen.os") }

dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
        // the androidx.test parts of Robolectric
        google { content { includeGroupByRegex("androidx\\..*|com\\.android\\..*|com\\.google\\.android\\..*") } }
    }
}

rootProject.name = "lumen-modules"

require(JavaVersion.current() == JavaVersion.VERSION_21) { "The modules are built with JDK 21, and Gradle runs on ${JavaVersion.current()}. Set JAVA_HOME to a JDK 21." }

val modules = (file("apps/modules").listFiles() ?: emptyArray()).filter { File(it, "app.layers").isFile }.sortedBy { it.name } +
    listOf(file("template/module")).filter { File(it, "app.layers").isFile }
for (m in modules) {
    val id = if (m.path.endsWith("template/module")) "template" else m.name
    include(":$id")
    project(":$id").projectDir = m
}
// what the menu and the Store ask of all modules
include(":checks")
