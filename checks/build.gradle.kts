// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
// :checks: what the menu and the Store ask of every module of this repository, without Android and without Lumen OS (./gradlew checkModules).
// test/lumen-os asks the same of the menus and of the Store of a Lumen OS: ./gradlew checkLumenOs. Offers.java is no test but the reader of `storeDraft`.
tasks.withType<Test>().configureEach {
    inputs.files(rootProject.file("apps/modules"), rootProject.file("template")).withPropertyName("modules").withPathSensitivity(PathSensitivity.RELATIVE)
}
