// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// The Gradle build of the Lumen OS modules: one project per module folder of apps/modules (and the template), each
// built from its recipe app.layers into an unsigned APK (build/apks/<id>.apk), with its host test and mutation check.
//   ./gradlew assemble        every module APK, unsigned
//   ./gradlew check           every module's host test (test/run.sh) and what the menu and the Store ask of all of them
//   ./gradlew mutants         every module's mutation check (test/mutate.sh or test/mutate.py)
//   ./gradlew :clipguard:assemble :clipguard:hostTest   one module
//   ./gradlew syncSdk checkSdk checkLumenOs             the copy of the SDK and the menus of Lumen OS (Sdk.kt)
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

rootProject.name = "lumen-modules"

require(JavaVersion.current() == JavaVersion.VERSION_21) { "The modules are built with JDK 21, and Gradle runs on ${JavaVersion.current()}. Set JAVA_HOME to a JDK 21." }

val modules = (file("apps/modules").listFiles() ?: emptyArray()).filter { File(it, "app.layers").isFile }.sortedBy { it.name } +
    listOf(file("template/module")).filter { File(it, "app.layers").isFile }
for (m in modules) {
    val id = if (m.path.endsWith("template/module")) "template" else m.name
    include(":$id")
    project(":$id").projectDir = m
}
