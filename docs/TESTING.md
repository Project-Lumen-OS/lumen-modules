# Tests

Every module is tested on a computer, without a projector. The tests are ordinary JUnit tests, and Gradle runs them. A module needs no build script for that: the folder in which a test lies says what it is.

| folder of the module | what | task |
|---|---|---|
| `test/java` | JUnit 5 for plain classes, and for the JavaScript of a page | `test` |
| `test/robolectric` | JUnit 4 with Robolectric for a service or a screen: Android 14 on the computer, with the manifest, the texts and the pictures of the finished package | `robolectricTest` |
| `test/lumen-os`, only in `checks` | JUnit 5 over the finished menus and the Store of Lumen OS | `lumenOsTest`, by `./gradlew checkLumenOs` |
| `test/faults.txt` | what is broken on purpose, to ask whether the tests see it | `mutants` |

```sh
./gradlew :clipguard:check                             # the tests of one module
./gradlew :clipguard:test --tests '*TextsTest'         # one class of test/java
./gradlew :clipguard:robolectricTest --tests '*GuardServiceTest'     # one class of test/robolectric
./gradlew :clipguard:mutants                           # its planted faults, -Ponly=WORDS for some of them
./gradlew check                                        # all of this repository, but for the planted faults
./gradlew :clipguard:ready                             # all that a pull request with it is asked
```

The first run fetches the test libraries. The packages take nothing from them. `gradle/verification-metadata.xml` has the sum of each library, the same as in Lumen OS, and Gradle takes no other one. After a new version in `gradle/libs.versions.toml`: `./gradlew --write-verification-metadata sha256 check :template:mutants`, and look at what is new in the file. What failed stands in the output, and the whole report in `build/modules/<module>/reports/tests`.

## What to test

A test is there for a fault that a user would meet: a value of his that is lost, a light that stays off, a switch that does nothing. It runs the code of the module and plays what is outside of it.

- **The rules** belong into plain classes without Android, such as `Guard` of ClipGuard or `Driver` of Auto colour space. Their tests give them the time, so nothing waits.
- **Lumen Core is the real one.** Its classes are in `apps/core/lumen-core` of Lumen OS. A test makes a `CoreCalls` with the capabilities that the module uses, over a small class that plays the projector (`BlackFrameOnCoreTest`, `DvInputsTest`).
  So a change of Core that breaks a module is seen here.
- **The end of the module** is a case of its own: the row goes off, the process dies (`core.clientGone`), Core refuses or is not there. What the module has changed must come back.
- **A service or a screen** is tested with Robolectric (`GuardServiceTest`, `SettingsActivityTest`, `CecToolsTest`). `FakeCore` answers for the provider of Lumen Core.
- **A text** is read only where nothing else can say it: a row, a promise to the user, a licence.

`:checks` asks every module what the menu and the Store ask (`checks/test`, also as `./gradlew checkModules`): rows, places, texts, manifest, picture, licence. A module does not repeat that.

The service `tools/hosted/lumen-decoder` runs on Node and is tested there: `./gradlew decoderTest`.

## How a test finds things

**Classes.** A test names a class and has it. The compiler looks in the sources that the recipe `app.layers` puts together, then in the shared modules of Lumen OS (`apps/core` there).

**Files.** `ModuleFiles` (`tools/testkit`) opens them. With anything else a planted fault in a file would not reach the test.

| call | file |
|---|---|
| `ModuleFiles.text("assets/lumen_module/rows.tsv")` | of the module |
| `ModuleFiles.strings("res/values-ru/strings.xml")` | its texts by their names |
| `ModuleFiles.inPackage("assets/web/js/lumen-pair.js")` | of the finished package, also one that a shared module gives |
| `ModuleFiles.tree("apps/core/lumen-common-strings/res")` | of this repository or of Lumen OS |

**Android.** The stand-ins of `apps/core/lumen-testkit` are those of Lumen OS. A thread with a looper (`HandlerThread`) stands still until the test lets it work (`AppProcess.settle()`), a plain `Thread` runs by itself.
A test that opens a screen needs `@Config(shadows = NoVirtualDevices.class)`. Wait for what you ask about, never for a time: `Beside.texts(screen, line)` and `Beside.until(...)` (`tools/testkit`) wait for what comes from another thread, and only a hang reaches their limit.

## Planted faults

A test that is always green proves nothing. So every rule of a module has a fault in `test/faults.txt`:

```
== src/org/lumen/module/clipguard/Guard.java

# busy (Dynamic laser owns DBLE): not off, asked again after a second, not every frame
busy asked every frame
-busyUntil = off ? Long.MIN_VALUE : now + RENEW_MS;
+busyUntil = Long.MIN_VALUE;
```

`==` names a file of the module or, from the root, of this repository or of Lumen OS, so a rule of Lumen Core that the module relies on can be broken too. Then come a few words that say what is wrong, the text that goes (`-`) and the one that comes in its place
(`+`, nothing if it is only taken away). The text that goes stands in the file exactly once. It may be a part of a line, or several lines.

Each fault is planted alone, in a copy, and the tests of the module run. The task fails with

- `UNSEEN`: all tests were green. The rule has no test;
- `STALE`: the text is not there any more, or stands there twice. Name the line as it is now;
- `BROKEN`: the changed class does not compile, so no test was asked.

A tool that changes every line by itself (PIT) is not used here. The rules of a module also lie in its rows, its texts, its screens and in Lumen Core, where such a tool does not reach, and a named fault says what a user would lose.

## Lumen OS

`./gradlew checkLumenOs` asks the menus of all models and the Store of the Lumen OS that `gradle.properties` names about the modules ([CONTRIBUTING.md](../CONTRIBUTING.md#the-sdk)). `-PlumenOs=<checkout>` takes your own checkout.
