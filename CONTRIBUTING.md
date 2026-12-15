# Contributing to the Lumen OS modules

Thank you for helping. This repository holds the free Lumen Store modules, the module SDK and the Lumen Core API
documentation. Anyone may propose a change by pull request; the owner of Lumen OS reviews it, merges it, and builds and
signs the release that reaches projectors.

## How a change reaches projectors

1. You open a pull request here. CI builds every module (unsigned), runs every module's host test and mutation check.
   A first-time contributor's CI run starts after a maintainer approves it.
2. The owner reviews the change. Changes that touch the light, the picture, HDMI or audio get a look on a real
   projector before they ship.
3. After the merge, Lumen OS takes the module from this repository (its source tree pins a commit of this one) and
   builds the release APK.
4. The owner signs the APK with the Lumen module key on his own computer, off line. The key is never in this
   repository, never in CI and never on a server. Only modules signed with it install from the Lumen Store.
5. The signed APK goes into the Lumen Store catalog (`docs/architecture/LUMEN_STORE.md`, "Catalog"), together with the
   Lumen OS beta that needs it when the module needs a newer Lumen Core.

The module's Store page may name you as its author or co-author.

## Make a module

Start from `template/module` (its README says what to rename). A module is a folder `apps/modules/<id>`:

| path | what |
|---|---|
| `AndroidManifest.xml` | package `org.lumen.module.<id>`, permission `org.lumen.permission.CORE`, a `<queries>` entry for the provider `org.lumen.core`; screens the menu opens are guarded by `org.lumen.permission.MODULE_HOST`; min and target SDK 34 |
| `app.layers` | the recipe: `app LumenModule<Name>`, `top apps/modules/<id>`, the shared modules and files it takes, `skip` lines |
| `assets/lumen_module/rows.tsv` | the module's own menu rows (format: `apps/core/lumen-module-api/src/org/lumen/moduleapi/ModuleRows.java`) |
| `src/org/lumen/module/<id>/` | Java sources (Java 17 language level, Android API 34, no Kotlin, no external libraries) |
| `res/values/`, `res/values-ru/` | the texts, English and Russian at least; string names carry the module's prefix |
| `store/art.png`, `store/art.svg` | the Store picture |
| `test/run.sh` | the host test: the module's rules in plain Java, run without Android |
| `test/mutate.sh` | the mutation check: each rule the test pins, broken once; the test must go red for every mutant |
| `CHANGELOG.md`, `README.md` | optional |
| `LICENSE`, `NOTICE` | only when the module carries code under another licence (ClipGuard: GPL-3.0) |

Rules that keep modules safe and small:

- **Everything goes through Lumen Core.** A module never calls the projector's vendor services, never writes system
  settings, never needs root, never asks for a privileged permission. What Core offers, and since which API level:
  `docs/architecture/LUMEN_CORE_API.md` and `LUMEN_CORE_API_REF.md`. A module that needs something Core does not offer
  says so in its pull request: Core grows in Lumen OS first.
- **Core is the only one who touches the hardware.** Core keeps the safety limits and the kill switch: when your module
  stops, crashes or is removed, Core restores what it changed. Do not build your own fallback around that.
- **Plain Java, public Android SDK only.** `build-logic/hidden-api.txt` lists the few framework calls the shared
  libraries make; a module's own code needs none.
- **Off by default, the stock behaviour first.** A module that changes the picture, the light or the sound starts off
  (its row's default), and its texts say plainly what it changes.
- **No network unless the module is about the network.** Nothing listens on the network unless the user turned it
  on, nothing is sent off the projector that the module page does not mention.
- **One APK for every model.** No model names in code; ask Core what the projector has (`info`, `caps`).
- **Tests.** Every rule has a host test in `test/run.sh` and a mutant in `test/mutate.sh`; CI runs both.

Build and test locally:

```sh
./gradlew :<id>:assemble :<id>:hostTest :<id>:mutants
```

You need JDK 21 and an Android SDK with `platforms;android-34` and `build-tools;36.0.0` (`ANDROID_HOME`). You cannot
install the unsigned APK on a Lumen OS projector; the owner tries the change on his.

## Change an existing module

Keep the pull request to one module and one purpose. Say which models and which Lumen OS version you tried it on, or
that you did not. Translations: change the English and Russian texts; the other languages of a module follow in Lumen
OS.

## The SDK, the shared libraries and the documents

Everything that `MIRROR.tsv` lists (the module API, the shared libraries, Core's classes the tests run against, the
documents under `docs/architecture/`) is a copy of the Lumen OS source tree. Lumen OS owns it: a pull request that
changes those paths is welcome as a proposal, the owner makes the change in Lumen OS and the next copy brings it here.
Only `apps/modules/` and the files of this repository itself (build, CI, these documents, `template/`) change here
directly.

## Licence of contributions

By opening a pull request you agree that your contribution is published under the licence of the folder it changes:
the PolyForm Noncommercial License 1.0.0 of this repository (`LICENSE`), or the folder's own licence where it has one
(`apps/modules/clipguard`: GPL-3.0; the Lumen HDR kernel module: GPL-2.0). Code you take from elsewhere must come with
a licence that allows that, and its author is named in the module's `NOTICE`. New contributors are listed in
`CONTRIBUTORS.md`.

## Commits

English commit messages that say what the user gets ("ClipGuard: DBLE comes back two frames earlier after a cut"), one
topic per commit. No generated code without review, no binaries, no APKs, no keys, no personal data (serial numbers,
IP addresses, logs of someone's projector).
