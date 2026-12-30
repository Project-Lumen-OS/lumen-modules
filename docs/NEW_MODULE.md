# Write a module

From an empty folder to the review, for somebody who sees this project for the first time. A module is a small Android app. It has no launcher icon and no window over the picture: its rows stand in the menu of the projector, and everything that it wants from the projector it asks **Lumen Core**, the part of Lumen OS that owns the hardware. The firmware does not know the names of the modules, so a new one needs no new firmware.

## 1. What you need

Linux or macOS, Git, JDK 21 and an Android SDK with two parts: `sdkmanager "platforms;android-34" "build-tools;36.0.0"`. The first run fetches the shared parts of Lumen OS into `build/lumen-os`, so you need no clone of it. No projector: a module builds and is tested without one.

```sh
git clone https://github.com/<you>/lumen-modules.git && cd lumen-modules      # your fork
export ANDROID_HOME=~/Android/Sdk
./gradlew :template:assemble :template:check                                   # does it work here?
```

## 2. Make it

```sh
git switch -c scene-light
./gradlew newModule -Pid=scene-light "-Pname=Scene light"
./gradlew :scene-light:assemble :scene-light:check
```

The first command makes `apps/modules/scene-light` out of `template/module`, with every name in it set. The second one builds and tests it, and `build/apks/scene-light.apk` is the package. From here on you change what is there:

| file | what it is now | what you make of it |
|---|---|---|
| `assets/lumen_module/rows.tsv` | two rows in the section Developer: one opens a screen, one is a switch | your rows. Take the ones out that you do not need, with their texts |
| `SceneLightService` | runs while the switch is on, a step every second | the pace of your module |
| `SignalLine` | the rule: asks Core for the signal and says it under the row | your rule, in plain Java without Android |
| `SceneLightActivity`, `Info` | a screen with what Core says of itself. `ModuleScreen` has the look | your screen, or nothing |
| `res/values`, `res/values-ru` | the texts, English and Russian | yours, short and plain, for a television |
| `test/` | the tests of the rule and of the rows | a test for each rule of yours |
| `store/entry.json`, `CHANGELOG.md` | what the Store says about it | see step 6 |

A module that does something in the background has a service, and nothing else has to be written for that: Lumen Core starts it with the row and ends it with the row, for the sleep, and when the module is removed. `ModuleService` has the rest. In `begin` you make your rule and say what is to become of it:

```java
public final class SceneLightService extends ModuleService {
    @Override protected void begin() {
        SceneLight rule = new SceneLight(link);      // link is the line to Lumen Core
        onEvent(rule::event);                        // what happens on the projector: another input, a choice of the user
        onEnd(rule::end);                            // when the row goes off, before the line to Core closes
        work(() -> {                                 // on a thread of its own, until the service ends
            rule.step();
            return 1_000;                            // ms until the next step, DONE when there is nothing to do any more
        });
    }
}
```

Only `begin` has to be there. `hud` gives the Picture HUD a word about you, `notice` shows a short text, `text` and `table` read the texts and the files of the package.

## 3. Ask Lumen Core

```java
Map<String, Object> signal = core.call("signal.info");                          // CoreProtocol has the names
int width = CorePort.i(signal, "width", 0);                                     // b, s, texts and numbers read the others
boolean dimmed = CorePort.done(core.call("light.dim", "permille", 600));        // Core has done it, and not refused
String level = core.row("scene_light_level");                                   // what the user chose on your row
core.setting("last", "7");                                                      // your own store, it stays over updates
RowNote note = new RowNote(core, "scene_light");
note.say("HDMI 2");                                                             // a line under your row, null takes it away
```

- [LUMEN_CORE_API.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md) says what there is, [LUMEN_CORE_API_REF.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API_REF.md) has every name, and since which level.
- Never ask for a model. Ask what this projector has (`caps`, `CorePort.has`), and do without what is missing: the screen says so, or the row does nothing.
- Every call waits for an answer. Never on the main thread: a service has `work`, and a screen has `CoreClient.ask`, as in `SceneLightActivity`.
- An answer has `ok`. It can also be `refused` with a `reason`, `busy` because another module has the same thing, or `limited` because you asked too often. None of it is a fault: ask again later. [Who gets what when two modules want the same](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md#when-two-modules-want-the-same) is decided in Core.
- What you change is put back by Core when your service ends, dies or is removed. Do not build a second way back, and do not hold more than you need.

The shared libraries (the look of a screen, the icons, a page for the browser) are modules of Lumen OS. A line in `app.layers` takes one: `module lumen-ui`, or only some of its files: `take lumen-netapi src/org/lumen/netapi/Http.java`. What such a file names has to come along: the texts of `take lumen-menu res/values*/lumen_strings_3d.xml` need `module lumen-common-strings`. `library gson` puts a library of others into the package, by its name in `gradle/libs.versions.toml`.

If Core cannot do what you need, open an issue. Core learns it first, in lumen-os, and then the module can ask for it.

## 4. The rows

`build/lumen-os/apps/core/lumen-module-api/src/org/lumen/moduleapi/ModuleRows.java` has the whole grammar. The usual ones:

```
row	picture	scene_light	toggle	scene_light_title            section, id, kind, title. Between them stand tabs
summary	scene_light	scene_light_about
default	scene_light	off                                      off at first, if it changes picture, light or sound
run	scene_light                                              the service runs while this row is on
pin	scene_light	quick	keys                                 the user may put it on the quick menu and on a key
row	picture	scene_light_level	choice	scene_light_level	low=scene_light_low	high=scene_light_high
```

A row stands at the end of its section. If it belongs beside a row of the projector, `assets/lumen_module/places.tsv` says so: `beside scene_light picture.dynamic_black`.

On the quick menu a row has the icon of its page. A drawable `row_scene_light` in `res/drawable` gives the row `scene_light` one of its own: one colour, white, the menu tints it. A Lumen OS from before 31 December 2026 goes on showing the icon of the page.

## 5. Test it

The rule is plain Java over `CorePort`, so a test gives it a Core of its own and asks what it does. [TESTING.md](TESTING.md) shows how, also for a screen, and how to break a rule on purpose to see whether the test finds it.

```sh
./gradlew :scene-light:check               # while you work: its tests
./gradlew :scene-light:ready               # before you send it: all that the pull request is asked
```

`ready` builds the module, runs its tests and plants its faults, asks what the menu and the Store would refuse, and looks up your rows in the menus of all models. It also writes the two files that repeat
what the module says, so commit them with it: its line in [README.md](../README.md), with the Lumen Core that it needs, and `checks/places.txt`, where each row stands on each model.

You cannot install the package on a projector with Lumen OS, because only the key of the Store counts there. The owner does that for you in the review.

## 6. What the Store says about it

- `store/entry.json`: the tab (`category`), the sign on the tile (`icon`, a name of `build/lumen-os/apps/core/lumen-icons/res/drawable` without `lumen_ic_`), the projectors that it is for (`models`), the name and two or three sentences about it. A text has at most 400 characters. Without this file a module is not in the Store.
- `models` has the codes of the projectors. `host` stands for all models with the MT9681 (X50, TITAN, RS30, MIRA, AURA), `core` for the RS 20 line and the T10.
- `CHANGELOG.md`: what is new, and below it the table `## What the Store says about 1.0` with one line for each language.
- `store/art.png` (1152 x 384, at most 256 KiB) with its drawing `store/art.svg`, without words, and `store/about.json` for the website. They may come later.
- Which Lumen Core the module needs is worked out by the build, from what its classes call. Nobody types that number, and the catalog gets the same one.

## 7. Send it

```sh
git add -A && git commit -m "Add Scene light: the lamp of the room follows the picture" && git push -u origin scene-light
```

Open a pull request and fill in its form. GitHub then builds all modules, runs their tests, and looks up your rows in the menus of all models. What happens next, and what is asked of every module, is in [CONTRIBUTING.md](../CONTRIBUTING.md). How a merged module gets to the projectors: [LUMEN_STORE.md](architecture/LUMEN_STORE.md#from-a-merged-change-to-the-projectors).

## When something is red

| it says | then |
|---|---|
| `fetching lumen-os` and then `git failed` | the network, or the commit in `gradle.properties` is not in lumen-os. `-PlumenOs=<checkout>` takes a clone that you have |
| `set ANDROID_HOME to an Android SDK`, `missing .../android.jar` | step 1: the SDK or one of its two parts is not there |
| `The modules are built with JDK 21` | `JAVA_HOME` names another one |
| `rows.tsv or places.tsv: ...` | the row that it names breaks the grammar. Mostly a space stands where a tab belongs |
| `README.md, the table of the modules: ...` | `./gradlew :<id>:ready`, and commit the file |
| `store/entry.json asks for Core 13 ... and the module needs 15 already` | take `core` out of the file, it is not needed any more |
| `no Russian text ...` | the row names a text that `res/values-ru` lacks |
| `the places are not those of places.txt` | `./gradlew :<id>:ready`, look at the difference, and commit the file if it is right |
