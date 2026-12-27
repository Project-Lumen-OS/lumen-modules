# Third-party notices

The Lumen OS module repository is the work of Kamal Muradov, licensed under the PolyForm Noncommercial License 1.0.0 (LICENSE), except the parts below.
They were written by other people and keep their own licences: nothing here relicenses them. A file that
mixes upstream code with our changes stays under the upstream licence. Each of these files names its licence
in its first lines, or its folder has the text.

## Material Symbols (google/material-design-icons)

- Licence: Apache-2.0 (LICENSES/Apache-2.0.txt)
- Copyright: Copyright Google LLC
- Source: https://github.com/google/material-design-icons
- What: the Lumen icon set, vector drawables
- Files: `apps/core/lumen-icons/` of lumen-os, in the packages that take it

## Gson

- Licence: Apache-2.0 (LICENSES/Apache-2.0.txt)
- Copyright: Copyright 2008 Google LLC
- Source: https://github.com/google/gson
- What: reads and writes JSON, unchanged from Maven Central
- Files: none here. It is inside the packages whose recipe has `library gson`, or a shared module that needs it (cec-tools, edid-info, netapi, soundinfo)

## QR Code generator library

- Licence: MIT (https://github.com/Project-Lumen-OS/lumen-os/blob/main/LICENSES/MIT-qrcodegen.txt)
- Copyright: Copyright Project Nayuki
- Source: https://www.nayuki.io/page/qr-code-generator-library
- What: makes the QR code of a text, unchanged from Maven Central
- Files: none here. It comes with `lumen-qr` of lumen-os into the packages that show a QR code

## Inter typeface

- Licence: OFL-1.1 (https://github.com/Project-Lumen-OS/lumen-os/blob/main/apps/core/lumen-ui/assets/fonts/OFL-Inter.txt, in each such package as well)
- Copyright: Copyright (c) 2016 The Inter Project Authors
- Source: https://github.com/rsms/inter
- What: the font of the shared menu
- Files: `apps/core/lumen-ui/assets/fonts/` of lumen-os, in the packages that take it

## ClipGuard for Lumen OS (Store module)

- Licence: GPL-3.0-only (apps/modules/clipguard/LICENSE, apps/modules/clipguard/NOTICE)
- Copyright: ClipGuard by FenceMan (AVS Forum); ported to Lumen OS with his permission
- Source: https://github.com/peterbiancardi-fenceman/ClipGuard-Media-Player
- What: the module ports the DBLE model of ClipGuard, so all of it stays under the GPL
- Files: `apps/modules/clipguard/`

## Lumen HDR kernel module

- Licence: GPL-2.0-only (vendors/xgimi/modules/lumen-hdr-mt9681/kernel/LICENSE of lumen-os)
- Copyright: Copyright (c) 2026 Kamal Muradov
- Source: https://github.com/Project-Lumen-OS/lumen-os/tree/main/vendors/xgimi/modules/lumen-hdr-mt9681/kernel
- What: Lumen's own HDR10 tone curve as a Linux kernel module (the Lumen HDR Store module loads it): GPL-2.0 like the kernel it is loaded into; the rest of Lumen HDR is under the Lumen licence
- Files: none here, only in the package of `lumen-hdr`

## edid-decode (v4l-utils), ported to JavaScript

- Licence: MIT (apps/modules/edid-info/assets/licenses/edid-decode.txt)
- Copyright: Copyright 2006-2012 Red Hat, Inc.; Copyright 2018-2024 Cisco Systems, Inc. and/or its affiliates; JavaScript port by Avalones (HDMI Edid Center)
- Source: https://git.linuxtv.org/v4l-utils.git/tree/utils/edid-decode
- What: the EDID decoder of EDID info and of the web page in tools/hosted/lumen-decoder. Its tables and its report are ported from edid-decode, so these files keep the MIT licence
- Files: `edid.js`, `edid-text.js`, `data-tables.js`, `edid-tables-gen.js` in `apps/modules/edid-info/assets/web/js/`

## truehd crate (truehdd), ported to Java

- Licence: Apache-2.0 (apps/modules/soundinfo/assets/licenses/Apache-2.0.txt)
- Copyright: Copyright 2025-2026 Rainbaby
- Source: https://github.com/truehdd/truehdd
- What: the readers of Dolby TrueHD access units, Evolution frames and object audio metadata in Sound info, ported from the truehd crate 0.7.3
- Files: `Oamd.java` in `apps/modules/soundinfo/src/org/lumen/module/soundinfo/`, and with Skrin (below) `Emdf.java` and `TrueHd.java`

## Skrin, ported to Java

- Licence: MIT (apps/modules/soundinfo/assets/licenses/NOTICE)
- Copyright: Copyright (c) 2026 Basswaves
- Source: https://github.com/basswaves/skrin
- What: the drawing of the room, the window of a track that is read ahead and the walk through an E-AC-3 stream in Sound info
- Files: `Room.java`, `Window.java`, `Eac3.java` in `apps/modules/soundinfo/src/org/lumen/module/soundinfo/`. `Emdf.java` and `TrueHd.java` are derived from Skrin and the truehd crate (MIT AND Apache-2.0)

## Gradle wrapper

- Licence: Apache-2.0 (LICENSES/Apache-2.0.txt)
- Copyright: Copyright the original authors (Gradle, https://gradle.org)
- Source: https://github.com/gradle/gradle
- What: the wrapper scripts and jar that download and start the build's Gradle version
- Files: `./`, `gradle/wrapper/`

## Not in this repository, shipped with the module APKs

- The Lumen HDR kernel module, built from vendors/xgimi/modules/lumen-hdr-mt9681/kernel of lumen-os (GPL-2.0) and placed only inside the signed Lumen HDR APK.
- Not shipped at all: XGIMI and MediaTek files, signing keys.
