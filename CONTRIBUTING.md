# How to change a module or add one

Anybody can. For a new module or a large change open an issue first, so that nobody works in vain. Questions: [Discord](https://discord.gg/9sTYayZhs4).

## The way into the Store

1. **Pull request.** Fork the repository, make a branch, change it, run the tests (below), send it.
2. **Checks.** GitHub builds all modules and runs their tests. It asks for every row whether it finds its place in the menu of every model, and it plants the faults of the modules that you touched. If this is your first change here, that starts after a maintainer has allowed it.
3. **Review.** The owner of Lumen OS reads every change before it is merged. What touches light, picture, HDMI or sound he tries on a projector.
4. **Release.** He builds the package from the merged commit, signs it with the module key on a computer that is only for signing, and adds the version to the catalog of the Store, which is signed too.
5. **The Store** shows the module or its new version on the projectors that it is for, without a new Lumen OS. A user installs an update himself. If a module needs a newer Lumen Core, the Store offers that first: Core comes through the Store as well.

**Not automatic yet:** step 4 is work by hand. So a merged change is not in the Store at once, and nobody but the owner can publish. No key is in this repository or in its checks.

## What the Store asks of a module

- **Everything goes through Lumen Core.** No interface of the manufacturer, no root, no system setting, no permission that only system apps get. What Core offers, and since which level: [LUMEN_CORE_API.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md). If something is missing, say so in an issue: Core learns it first.
- **Core has the hardware and the way back.** It keeps the limits and restores what a module has changed when that stops, crashes or is removed. Do not build a second way back.
- **One package for all models.** No name of a model in the code. Ask Core what the projector has (`info`, `caps`) and hide what is missing.
- **Off at first**, if it changes picture, light or sound, and its texts say what it changes.
- **No network** if the module is not about it. Nothing listens before the user has turned it on, and nothing leaves the projector that the page of the module does not name.
- **Texts in English and Russian**, short and plain, for a television. More languages are welcome. If you do not know one, leave it out: the English text is shown.
- **Tests**: a JUnit test for each rule of the module, and a planted fault that this test sees. [docs/TESTING.md](docs/TESTING.md) says how.
- **A picture and a text for the Store**, sooner or later: `store/art.png` (1152 x 384, at most 256 KiB) with its drawing `store/art.svg`, without words, and `store/about.json`.
- **It is free**, and you may give it away: your own work, or work of others with a licence that allows it and is named in the module.

## From a clone to a pull request

[docs/NEW_MODULE.md](docs/NEW_MODULE.md) goes the whole way of a new module, step by step. To change one that is there:

```sh
git clone https://github.com/<you>/lumen-modules.git && cd lumen-modules
export ANDROID_HOME=~/Android/Sdk      # platforms;android-34 and build-tools;36.0.0
./gradlew :waveform:check              # while you work
./gradlew :waveform:ready              # before you send it
```

`ready` is all that the pull request is asked. It writes `README.md` and `checks/places.txt`, where each row stands on each model. Look at the difference: it is what users will see.

One module and one purpose for each pull request. Say on which projector you tried it, or that you could not. You cannot install the package on a projector with Lumen OS, because only the key of the Store counts there. The owner does that for you.

## The files of a module

| file | what |
|---|---|
| `AndroidManifest.xml` | package `org.lumen.module.<name>`, the permission `org.lumen.permission.CORE`, a query for the provider `org.lumen.core`. A screen that the menu opens has `org.lumen.permission.MODULE_HOST`. A new release has a higher `versionCode` |
| `app.layers` | the recipe: the name of the app, the shared modules of Lumen OS that it takes, its own folder ([every word of it](build-logic/src/main/kotlin/org/lumen/modules/build/Recipe.kt)) |
| `assets/lumen_module/rows.tsv` | its rows in the menu |
| `assets/lumen_module/places.tsv` | beside which rows of the projector they stand, if not at the end of the page |
| `src`, `res` | Java 17 against the public SDK of Android 14, and the texts. A library of others only through `library` in the recipe, and only if it takes real work off you |
| `store` | `entry.json`, what the catalog says of it, the picture, and the text for the website |
| `test` | its tests ([docs/TESTING.md](docs/TESTING.md)) |
| `CHANGELOG.md` | what is new, in words for users, and below it what the Store says about the version, by language |
| `LICENSE`, `NOTICE` | only if the module has another licence than this repository |

## The SDK

The SDK is [lumen-os](https://github.com/Project-Lumen-OS/lumen-os) itself, at the commit `lumenOsCommit` of `gradle.properties`. The first run fetches it into `build/lumen-os`. Nothing of it has a copy here, so there is one source for what Lumen Core and a module say to each other. A change goes one way:

1. It is merged in lumen-os. To try it before that: `./gradlew assemble check -PlumenOs=<your checkout of lumen-os>`.
2. Here the commit in `gradle.properties` becomes the new one.
3. `./gradlew assemble check checkLumenOs`, and a pull request with that one line.

Mostly nobody has to do that by hand. Every night a run on GitHub does it with the newest lumen-os, and if a shared part is another one and all modules are green with it, it opens the pull request. When it is red, something in lumen-os would break a module that is published, and one of the two has to change. In lumen-os `./gradlew storeModules` asks before a change is merged there: it builds and tests the modules, and asks the menus and the Store rules, when something that they read has changed.

**If the modules have to follow a change of lumen-os**, it is made in both repositories, in this order:

1. A branch with the same name in both. The check `store-modules` of lumen-os takes the branch of that name from this repository itself, not from a fork. Until lumen-os is merged, `lumenOsCommit` here names a commit of its branch that is on GitHub.
2. The pull request of lumen-os is merged first, with a merge commit and never squashed: so every commit that was named here stays in its `main`.
3. Here `lumenOsCommit` becomes the commit that `main` of lumen-os has now, and the checks run with it.
4. Then this repository is merged. Its `main` goes on with the earlier commit until then, so it never waits for lumen-os.

What several modules do alike belongs into the SDK (`apps/core/lumen-module-api` of lumen-os) or into Lumen Core, never into a second module. The SDK has these for you:

| class | what |
|---|---|
| `ModuleService` | the service of a module that runs: the session with Core, its loop, the events, the fields of the Picture HUD, the end |
| `CorePort` | a question to Lumen Core, your rows and settings, and how an answer is read |
| `RowNote` | the line under a row: said again until Core has it, gone with the module |
| `ModuleScreen`, `CoreClient.ask` | a plain screen, and its question to Core beside the main thread |
| `CoreProtocol` | every name that Core and a module say to each other |

## Commits and licence

Write plain English: one line that says what changes for the user, and why, if that is not clear by itself. No built files, keys, serial numbers, addresses or logs of somebody's projector.

Your contribution is published under the licence of the folder that it changes: the [PolyForm Noncommercial License 1.0.0](LICENSE), or the one that the folder has (`clipguard`: GPL-3.0). [CONTRIBUTORS.md](CONTRIBUTORS.md) names you, and the page in the Store can name you as the author.
