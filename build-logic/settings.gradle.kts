// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// Maven Central through Google's mirror first (Maven Central answers GitHub's runners with 429 at busy times).
pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "build-logic"
