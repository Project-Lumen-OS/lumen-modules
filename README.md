# Lumen OS modules

The modules of Lumen Store, the add-ons for [Lumen OS](https://github.com/Project-Lumen-OS/lumen-os), the firmware for XGIMI projectors. This is their only home: all of them are here, with their tests, and all of them are free. You can change one or add your own.

An image of Lumen OS has Lumen Store and Lumen Core and no module. The Store installs and renews the modules, on the image that a projector already has. A module never touches the hardware: it asks **Lumen Core**, which owns the access, keeps the limits and puts everything back when a module stops. So one package serves every model, and its rows stand in the menu of the projector beside the rows that they belong to.

## Modules

The last column is the oldest level of Lumen Core that has what the module asks for, worked out by the build (`./gradlew :<id>:ready` writes it). The Store can bring a newer Core as well.

| module | what it does | Core API |
|---|---|---|
| [`auto-colorspace`](apps/modules/auto-colorspace) | Auto color space: BT.2020 or BT.709 as the HDMI source labels it, with a choice for each input | 12 |
| [`auto3d`](apps/modules/auto3d) | Auto 3D: the 3D mode follows what the HDMI source says about its signal | 6 |
| [`black-frame`](apps/modules/black-frame) | Turn off light on black frames: the light goes off while the picture is black | 13 |
| [`cec-tools`](apps/modules/cec-tools) | CEC tools: HDMI-CEC Inspector by Avalones on a page of the projector, for testers | 8 |
| [`clipguard`](apps/modules/clipguard) | ClipGuard by FenceMan: the projector's dynamic black (DBLE) is off in bright scenes, so highlights clip less. GPL-3.0 | 18 |
| [`core-check`](apps/modules/core-check) | Core check: a screen for developers with what Lumen Core tells a module | 4 |
| [`dv-input`](apps/modules/dv-input) | Dolby Vision on or off for each HDMI input, and its black level (level 11) | 11 |
| [`dynamic-light`](apps/modules/dynamic-light) | Dynamic laser: the light follows the picture | 18 |
| [`edid-info`](apps/modules/edid-info) | EDID info: HDMI Edid Center by Avalones on a page of the projector, read only, for testers | 8 |
| [`fan`](apps/modules/fan) | Cooling fan: Auto or a step from 1 to 10 for the fans of the X50 and the TITAN Noir, as the hidden page of their stock settings has it | 17 |
| [`lumen-hdr`](apps/modules/lumen-hdr) | Lumen HDR: a tone curve of our own for HDR10. Its kernel module is GPL-2.0 | 15 |
| [`mcpcm`](apps/modules/mcpcm) | Multichannel audio from HDMI: 5.1 or 7.1 PCM for an eARC receiver | 4 |
| [`modes3d`](apps/modules/modes3d) | 3D: the 3D modes of a projector whose own menu hides them | 6 |
| [`netapi`](apps/modules/netapi) | Network control: the projector's control API on the local network | 5 |
| [`picture-brightness`](apps/modules/picture-brightness) | Brightness meter: the light of the picture as a histogram in nits | 9 |
| [`picture-hud`](apps/modules/picture-hud) | Picture HUD: one thin line with the signal, the average picture level and the light | 15 |
| [`rf-glasses`](apps/modules/rf-glasses) | Bluetooth 3D glasses: 3D glasses with Bluetooth beside DLP-Link ones, told by the projector's own Bluetooth chip | 20 |
| [`soundinfo`](apps/modules/soundinfo) | Sound info: format, channels and Atmos objects of a film that Kodi plays | 9 |
| [`system-monitor`](apps/modules/system-monitor) | System monitor: a card over the picture with what the projector is short of, its processor, memory, temperature and network, and the apps that take the most | 19 |
| [`vectorscope`](apps/modules/vectorscope) | Vectorscope: the colors of the picture as a scope | 9 |
| [`waveform`](apps/modules/waveform) | Waveform: the brightness of the picture as a scope, or an RGB parade | 9 |

## Build and test

You need Linux or macOS, JDK 21 and an Android SDK with `platforms;android-34` and `build-tools;36.0.0` (`ANDROID_HOME`). Nothing else has to be cloned: the first run fetches the shared parts of Lumen OS (25 MB, once).

```sh
git clone https://github.com/Project-Lumen-OS/lumen-modules.git && cd lumen-modules
./gradlew :waveform:assemble          # one module: build/apks/waveform.apk
./gradlew assemble check              # all of them, with their tests
./gradlew :clipguard:ready            # all that a pull request with it is asked
```

The packages are not signed, so a projector does not install them. The same sources give the same bytes on every computer with Linux and these tools.

## What else is here

| folder | what is in it |
|---|---|
| `docs/NEW_MODULE.md`, `template/module` | how to write a module, and the small one that a new one is made of: `./gradlew newModule` |
| `gradle.properties` | `lumenOsCommit`, the [Lumen OS](https://github.com/Project-Lumen-OS/lumen-os) that the modules are built with. The way to Lumen Core, the shared libraries and [what Core offers](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md) are there, and nothing of it has a copy here |
| `checks` | what the menu and the Store ask of every module |
| `docs/TESTING.md`, `tools/testkit` | how a module is tested |
| `docs/architecture/LUMEN_STORE.md` | how the Store, its catalog and the rows of a module work |
| `tools/hosted/lumen-decoder` | a web page that reads an EDID or a CEC log with the decoders of `edid-info` and `cec-tools` |

[CONTRIBUTING.md](CONTRIBUTING.md) says how a module gets from your computer into the Store. Security problems: [SECURITY.md](SECURITY.md).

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

Parts written by other people keep their own licences (GPL 3.0 for ClipGuard, GPL 2.0 for the Lumen HDR kernel module, MIT, Apache 2.0, OFL): [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The name and the logo: [TRADEMARKS.md](TRADEMARKS.md).

This is a short summary. The licence text in [LICENSE](LICENSE) is what counts.
<!-- licence:end -->
