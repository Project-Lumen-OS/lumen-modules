# Lumen OS modules

The source of the free add-ons of [Lumen OS](https://github.com/Project-Lumen-OS/lumen-os), the firmware for XGIMI
projectors: every module the Lumen Store offers for free, the module SDK they are built with, and the documentation of
Lumen Core, the part of Lumen OS a module talks to.

A module is a plain Android app. It never touches the projector's hardware itself: it asks **Lumen Core** (inside every
Lumen OS image) through a small, versioned API, and Core owns the hardware access, the safety limits and the kill
switch (when a module stops or dies, Core puts everything back). One APK serves every model; a module adds its own rows
to the projector menu next to the stock rows they extend.

## Modules

| folder | what it does |
|---|---|
| [`apps/modules/black-frame`](apps/modules/black-frame) | Full frame to black: turns the light off on black frames |
| [`apps/modules/dynamic-light`](apps/modules/dynamic-light) | Dynamic laser: light that follows the picture |
| [`apps/modules/clipguard`](apps/modules/clipguard) | ClipGuard by FenceMan: DBLE off when highlights would clip (GPL-3.0) |
| [`apps/modules/mcpcm`](apps/modules/mcpcm) | Multichannel audio from HDMI: 5.1 / 7.1 PCM for an eARC receiver |
| [`apps/modules/modes3d`](apps/modules/modes3d) | 3D on models whose stock menu hides it |
| [`apps/modules/auto3d`](apps/modules/auto3d) | Auto 3D: the 3D mode from the HDMI signal |
| [`apps/modules/lumen-hdr`](apps/modules/lumen-hdr) | Lumen HDR: Lumen's HDR10 tone curve (its kernel module: GPL-2.0) |
| [`apps/modules/netapi`](apps/modules/netapi) | Network control: the projector's local control API |
| [`apps/modules/core-check`](apps/modules/core-check) | Core check: a developer screen with what Core tells a module |

Each folder has the module's code, its recipe (`app.layers`), its menu rows (`assets/lumen_module/rows.tsv`), its
Store picture (`store/`) and its tests (`test/`).

## What else is here

- `apps/core/lumen-module-api`: the module SDK, the protocol and client of Lumen Core and the menu row format.
- The shared libraries a module recipe may take (`apps/core/lumen-ui`, `lumen-icons`, `lumen-common-strings`, ...),
  and Core's own classes that the module tests run against. These are copied from Lumen OS (list: `MIRROR.tsv`).
- `docs/architecture/LUMEN_CORE_API.md` and `LUMEN_CORE_API_REF.md`: what Core offers, level by level.
- `docs/architecture/LUMEN_STORE.md`: how the Store, its signed catalog and its module rows work.
- `template/module`: a minimal module to start from.

## Build

You need JDK 21 and an Android SDK with `platforms;android-34` and `build-tools;36.0.0` (`ANDROID_HOME` set).

```sh
./gradlew assemble                    # every module, unsigned APKs in build/apks/
./gradlew check                       # every module's host test (test/run.sh)
./gradlew mutants                     # every module's mutation check (test/mutate.sh)
./gradlew :clipguard:assemble :clipguard:hostTest   # one module
```

The APKs built here are unsigned: they show that a module builds, they do not install. A projector installs only
modules from the Lumen Store, signed with the Lumen module key. The owner builds and signs each release himself, off
line; the key is never in this repository or in CI.

## Contributing

Pull requests are welcome: a fix, a new rule, a new module. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. Security
problems: [SECURITY.md](SECURITY.md).

## License

<!-- licence:begin -->
The Lumen OS module repository is the work of Kamal Muradov. Its own code is under the [PolyForm Noncommercial License 1.0.0](LICENSE). In plain words:

- You may use it for free at home, for study, as a hobby and in non-profit organisations such as schools and
  charities.
- You may read the source code and learn from it.
- You may share the official builds unchanged, together with the licence and the [NOTICE](NOTICE).
- You may not use it for anything commercial: no selling it, no paid installation, no use in a business, no paid
  add-ons or services built on it.

This licence covers the whole repository, its earlier versions included. Copies obtained under the Apache License
2.0 before 26 November 2026 keep the rights that licence gave.

Parts written by other people keep their own licences (GPL 3.0 for ClipGuard, GPL 2.0 for the Lumen HDR kernel module, Apache 2.0, OFL): [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The name and the logo: [TRADEMARKS.md](TRADEMARKS.md).

This is a short summary. The licence text in [LICENSE](LICENSE) is what counts.
<!-- licence:end -->
