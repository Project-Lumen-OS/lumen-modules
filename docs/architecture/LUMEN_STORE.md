# Lumen Store and Lumen Core

Owner decisions 2026-12-08 and 2026-12-09: the image is stock parity plus Lumen Core plus Lumen Store. What Lumen adds
on top of stock becomes a Store module; our own apps (AirPlay, Files, Miracast, Home) stay in the image and get their
updates from the Store without an OTA. Only Lumen-signed modules from a signed catalog: no sideload, no USB, no public
SDK. Outside developers submit to Lumen; Lumen reviews, signs and publishes (the developer's name may be shown).

## Pieces

| piece | where | what |
|---|---|---|
| Core | `apps/core/lumen-core` (in every projector app) | provider `org.lumen.core` under `org.lumen.permission.CORE` (signature\|knownSigner: the platform key or the Lumen module key, `res/values/lumen_core_certs.xml`); `CoreGuard` checks the caller's signer again on every call; API level 5: the menu engine's operations (info, caps, features, read, set, run, open) plus capabilities `NAME.VERB` (session with a death token = the kill switch, settings, events, rows (level 4: a module's own row values; level 5: a running module's live line under its row, settings key `note.ID`), the light under Core's limits, frames, dble, signal, sensors; level 3: hdmi_audio; level 5: control, the remote's requests for the image's own platform-signed apps: the network API app); internal reference private (`LUMEN_CORE_API.md`, not exported) |
| module trust | `ModuleTrust` | a package is a module when it is signed by the module key, or when it is a preinstalled `org.lumen.module.*` package signed by this image's platform key |
| menu extension | `ModuleScan`, `ModuleMenu`, `ModuleMenuPlan`, `ModuleRowValues`, `ModuleRuns`, lumen-menu `AddOnRows` | the rows a module declares go into the menu through `MenuController.addExtension` (the menu is never edited for a module), the quick menu editor and the favourite keys; values kept by Core; rows, values, places and keys go when the module goes |
| module API | `apps/core/lumen-module-api` | `CoreProtocol` (names), `ModuleRows` (the rows grammar), `Signers`, `CoreClient`, `ModuleLink` / `CorePort` (a module's line to Core), `ModuleService` (a module that runs while its run row is on: Core binds it, `ModuleRuns`) |
| Store | `apps/store` (`org.lumen.store`, priv-app `LumenStore` in every image) | fetches and verifies the catalog, works out the offers per unit, downloads, checks sha256, size, package, version and signer, installs through `PackageInstaller`; daily job and boot receiver; the screen is the showcase (section "The Store screen") |
| modules | `apps/modules/<id>` | one folder per module, built by `./gradlew :modules:<id>:assemble` or by an image's app list |
| catalog tool | `tools/kt` `kt store-catalog` | `check`, `row`, `sign`, `verify` with the Store's own rules (its `Catalog.java` compiled in) |

## The Store screen

Owner pick 2026-12-13, option A "Витрина" (one look on every model, lumen-ui theme roles, light and dark palettes):

- The showcase (`ShowcaseView`): the header (Store mark, the unit's name and Lumen OS from Core `OP_INFO`), the tabs
  (All, Updates with a badge while an update waits, then each category that holds an entry), a grid of cards three by
  three that scrolls by whole rows past nine (`ShelfFocus`), and the passport of the focused card: what the module
  does with its art (below), its menu row with the row's own control (`RowPreview`: the switch at its default, the
  choice's options with the default filled, the slider's track, a screen's chevron) and where the row may be pinned
  ("To the quick menu", "To a remote key", by the row's `pin` line, only when the unit's Core lists the rows capability
  in `OP_INFO`). What each card says is `Shelf` over the offers.
- A module's art: the module's own picture of how it works (black frame: three black frames in a row and the light
  going off; ClipGuard: dark, glint, light), a format 3 build key (section "Catalog"). The Store fetches it on its own
  thread, checks it like an APK (size, sha256, a PNG of at most 2048 x 1024; `Catalog.Art.problem`), keeps it in
  `files/art/<sha256>.png` until the catalog stops naming it, and draws it at the passport's and the page column's
  width (`ArtView`); without art (none named, not fetched yet, refused) the panel keeps the layout without it. The
  source lives with the module: `<module folder>/store/art.svg` and the PNG rendered from it at 1152 x 384
  (`store/art.png`, never packed into the APK), words-free so one picture serves every language (a signal's code like
  3D or HDR is allowed; the words are the summary above it).
- A module's page (`DetailView`): its buttons (`Actions`: Install, Update, Update Lumen Core first, Open, To the quick
  menu, To a remote key, Remove; Back while an operation runs), or its install steps with a bar (`Steps`: download,
  Lumen signature, install, menu row; a failure names the step and why), then what it does, its menu row as the menu
  will show it, and what is new or what happens next with the facts. BACK returns to the same card.
- Open and the two pin places go to the projector app's menu (`org.lumen.projector.action.SHOW_PANEL`, a
  `MenuRequest` place: the row's page, the remote keys row, the quick menu); the Store never writes menu settings.
- D-pad only, right to left in Arabic, every text in `apps/i18n/langs` (store section), cards and tabs carry their
  spoken labels. Host tests: `ShowcaseTest`, `ShelfCatalogTest`, `ArtRowsTest` (`./gradlew :store:test`).

## Menu rows of a module

Owner decision 2026-12-12: a module adds its own menu rows; the image carries no row of an add-on. A module carries
`assets/lumen_module/rows.tsv` (grammar in `ModuleRows`, format 2):

- `row SECTION ID toggle|choice|slider|screen TITLE ...`: a row at the end of a menu section (`picture`, `sound`,
  `general`, `developer` ...); a choice lists `TOKEN=LABEL`, a slider `MIN MAX [STEP]`, a screen its activity. TITLE,
  LABEL and SUMMARY are string resources of the module APK (its own translations, every locale it ships).
- `summary ID RES` (the line under the row), `default ID VALUE` (else off, the first token, MIN), `pin ID quick keys`
  (the user may put the row on the quick menu, on a favourite key of the remote), `run ID` (the module runs while this
  row is on).
- The format of Lumen 1.0.10 (`serves FEATURE`: a row of the model's own profile) is gone; such a file is refused.

Core (`ModuleMenu`, every family) scans at app start and on every package change: the rows show on their page through
`MenuController.addExtension`, their values live in the module's settings store in Core (`ModuleRowValues`, key
`row.ID`; the module reads `rows.value` or `settings.get row.ID` and hears `feature` events `PACKAGE/ID=VALUE`), the
rows a module allows go to the quick menu editor and to the remote's favourite keys (lumen-menu `AddOnRows`, keys
`PACKAGE/ID`, favourite key values `do:mod:PACKAGE/ID`). A module with a `run` row is bound by Core (`ModuleRuns`:
service of `org.lumen.module.action.RUN` guarded by `org.lumen.permission.MODULE_HOST`) while that row is on and Android
is awake; installed = on (the row's default). A module replaced keeps its values; a module removed (also while the app
did not run: Core keeps the list of known modules) loses its rows, its values and every other setting it kept in Core,
its quick menu places and its favourite keys.

## Trust and keys

- Module key: kept off line on the owner's computer (never in a repository, CI or a server), RSA 4096, sha256
  `69314f6e631a3746f160b9c38f9dd975e640e0396571b0e9616f78ef2370cecc`; public certificate
  `tools/sign/release_certs/lumen-module.x509.pem` (pinned in the Store as `assets/lumen_store/module.x509.pem` and in
  Core's knownCerts).
- Kind `module`: an APK signed by the module key. Kind `app`: a preinstalled Lumen app, each build signed by the
  platform key of the models it names (the Store refuses another signer and never installs a new app).
- Preinstalled modules are built and signed like every image app (the test platform key, re-signed on the Mac by
  `tools/sign/sign_tar.py`), so a release image needs no extra signing step; their Store updates are kind `app` builds.
- The catalog is signed with the module key (RSA PKCS#1 v1.5 SHA-256 over the file, `catalog.json.sig`).

## Catalog (format 3; formats 1 and 2 still read)

Format 3 (owner 2026-12-13, at `store/v3/catalog.json`) is format 2 plus the kind `core` (section "Lumen Core updates"
below): Stores that read format 2 refuse an unknown kind, so they keep reading `store/v2` and the v3 serial starts above
the last v2 one.

Format 3 also carries what the Store's showcase shows (section "The Store screen"), all optional: a module's `category`
(`picture` | `sound` | `3d` | `control` | `system` | `other`: the tab it sits under; without one a module goes under
Other, an app or Core under System), its tile's `icon` (a lumen-icons name from `tools/icons/icons.tsv`, such as
`black_frame`; a Store without that glyph shows the category's) and a build's `changes` (texts per language like
`name`, one change per line: "What's new in 1.2"). A build may also carry its `art` (`{"url": https, "sha256", "size"}`
of a PNG of at most 256 KiB served next to the catalog, section "The Store screen") and its `rows` (the APK's own
`assets/lumen_module/rows.tsv` text, read by the menu's grammar `ModuleRows`, so a module not installed yet previews its
row with the real control). Format 2 refuses these keys, so a v2 catalog never carries them.
`kt store-catalog check` reads them with the Store's own rules and prints the tabs a catalog fills; with `--art-dir DIR`
it also checks every art file (the URL's file name in DIR) by the Store's own art check.

`{"format": 2, "serial": N, "modules": [...]}`; a module: `id`, `package`, `kind` (`module` | `app`), `level`,
`preinstalled`, optional `developer`, `name` and `summary` (`en` required, other languages `ru`, `pt-rBR`, ...),
`builds`. A build: `version_code`, `version_name`, `url` (https), `sha256`, `size`, `signer`, `models` (codenames or
`*`), `min_os` (the oldest Lumen OS the build needs, as users read it: `1.0.10-beta40`) with `min_os_code` (its
`ro.lumen.version_code`), optional `max_lumen_code`, `min_core`, `serials` (sha256 of `lumen-store:` + serial). Owner
2026-12-12: every module and app names its oldest Lumen OS; while only betas exist it is the beta that first carries
what the build needs, once stables exist the oldest stable. The Store shows a module whose builds only need a newer
Lumen OS greyed with "Needs Lumen OS x or newer" (`Access.State.NEEDS_OS`) and offers no Install. Format 1 (no
`min_os`, `min_lumen_code` instead) is what the Stores of earlier betas read at `store/v1/catalog.json`; the Store of
this tree reads `store/v2/catalog.json` (format 2). A higher `serial` replaces the cached catalog (v2 starts above the
last v1 serial: one app keeps one serial); one bad entry refuses the whole file.

Levels (Slava's, 2026-12-08):

| level | token | the Store |
|---|---|---|
| 1 | `required` | installs it by itself where a build fits, keeps it updated, the user cannot remove it |
| 2 | `optional` | offered, installed when the user picks it, removable |
| 3 | `additional` | like optional, listed after the optional ones |
| 4 | `tester` | only units named by serial hash |
| 5 | `developer` | only units named by serial hash |

## Lumen Core updates

Owner 2026-12-13: Lumen Core itself updates through the Store, so new Core capabilities and the modules that need them
ship without a beta wave; after the next beta an image is only for what cannot live in an APK (the audit of what Core
takes from the image: `LUMEN_CORE_API.md` "Transport, trust, versions").

- Catalog: one entry of kind `core` per Core package (`org.lumen.projector`; the MT9681 families keep
  the package name of their host app, `org.lumen.NAME.projector`), `preinstalled`, level `required`; one build per platform key (the models a key signs, all
  of ONE Core recipe), signed on the Mac with that key, never the module key. A core build also names `core_api` (the
  `CoreProtocol.API` it answers) and `permissions` (every permission its APK requests; `kt store-catalog row
  --core-api N --permissions @<aapt2 dump permissions>`).
- Permissions: Android grants the update of a system app no privileged permission its image copy did not request, so a
  core build may request nothing the image Core of its models does not. `apps/store/core_permissions.tsv` lists what
  each Core recipe's image requests (`CoreUpdateTest` keeps it equal to the tree's Core manifests: a manifest that asks
  for a new permission is red until its row is added, and the builds that need it name that image as `min_os`);
  `kt store-catalog check` refuses a core build that requests more, names two recipes or a model without an image Core
  (`CoreUpdate.problems`); the Store refuses a download whose permissions differ from its row or exceed the unit's own
  image Core (`Access.checkCore`).
- Install: Core is a persistent app, and Android 14 takes the update of a persistent app only as a staged install
  (`InstallPackageHelper`: "Persistent apps are not updateable"). The Store stages it (`Installer.stage`; the image lists
  `org.lumen.store` as `whitelisted-staged-installer` in `platform/image/etc/sysconfig-nogms.xml`); it takes effect at
  the next restart, and the Store asks the projector app to restart instead of sleeping at the next turn-off where the
  app has that path (`OtaStateReceiver`, the updater's way). The Store shows "Ready, takes effect after the next
  restart" meanwhile. Only an update of the image's own Core (a system app, the build's signer, a higher version), only
  on an image with the watchdog, never a version the watchdog rolled back on that unit.
- Rollback: `platform/image/lumen_core_watch.{rc,sh}` (every image, `tools/build/build.py` CORE_WATCH; root oneshot after
  every boot, needs neither Core nor the Store). When the running Core is a Store update: no health line
  `sys.lumen.core.health` = "PACKAGE VERSION_CODE" (written by `LumenCore.start`) within 180 s, more than 3 restarts of
  its process within 600 s, or a 4th boot before it was confirmed takes the update away (`pm uninstall-system-updates
  PACKAGE`), records the version in `persist.lumen.core.refused` (the Store never offers it on that unit again), the
  reason in `persist.lumen.core.rollback` and `/data/lumen/core/watch.log`, and starts the image's Core again. A whole
  window healthy confirms the update (`persist.lumen.core.good`).
- Core first: a module whose `min_core` the unit's Core lacks, while the catalog offers a Core update that answers it,
  shows "Needs a newer Lumen Core, which updates first" and its page offers "Update Lumen Core" (`Access.coreFirst`,
  `coreFor`). Core updates are automatic anyway (level required), never while something plays.

## Modules today

| id | package | kind, level | where |
|---|---|---|---|
| `core` | `org.lumen.projector` (MT9681: its host app's `org.lumen.NAME.projector`) | core, required, preinstalled | Lumen Core, the projector app of every image; Store updates are staged, applied at the next restart and rolled back by the image's watchdog (section above); one build per platform key |
| `airplay` | `org.lumen.airplay` | app, required | in every image (replaces stock casting); updates per model platform key |
| `netapi` | `org.lumen.module.netapi` | app, required, preinstalled | in every image as `/system/app/LumenModuleNetApi` (owner 2026-12-12: the network API is an app the Store updates, not a system part); its own General row Network control (beta), off by default, `run`: Core binds it while on and awake; it reaches the projector only through Core (menu operations + capability `control`, Core API 5, platform-signed callers only) and writes the live line under its row (pairing code, address); no privileged permission; builds signed per model platform key (one catalog build per key); `apps/core/lumen-netapi` is its source module, `docs/architecture/NETWORK_API.md` |
| `dynamic-light` | `org.lumen.module.dynamiclight` | module, optional (level 2), free | not in any image (owner 2026-12-12); MT9681 models (X50 Ultra, Ultra Max, TITAN, RS30, MIRA 4K, AURA 3 Max); its own Picture row Dynamic laser (beta) (Off / presets, installed = Balanced), pinnable; runs while a preset is chosen: frame stats, the light and the dble hold from Core, the hold only while its rule acts (paused for HDR, 3D, game, Full frame to black or a DBLE turned on, DBLE is back) (Core clamps, limits and gives the light and DBLE back when it stops or dies; docs/architecture/EBL.md); needs Core API 4 |
| `black-frame` | `org.lumen.module.blackframe` | module, optional (level 2), free | not in any image (owner 2026-12-12); MT9681 models (the stock frame capture service); its own Picture row Full frame to black (beta) (installed = on), pinnable; runs while on: lit pixels and the light from Core; removed = no row, no session, the stock light; needs Core API 4 |
| `core-check` | `org.lumen.module.corecheck` | module, developer | not in any image; one Developer screen with what Core tells a module |
| `clipguard` | `org.lumen.module.clipguard` | module, optional (level 2), free, off by default | not in any image; MT9681 models (X50 Ultra, Ultra Max, TITAN, RS30, MIRA, AURA): ClipGuard by FenceMan, his TITAN DBLE model ported (GPL-3.0, LICENSE/NOTICE in `apps/modules/clipguard`, source public in the export, never a paid add-on); a Picture row opens its screen (Off / Turn off DBLE when highlights appear / DBLE only in dark scenes); it links no Lumen library and talks to Core over the provider: `frames.stats` / `frames.level` (each captured frame once: the brightest 0.05 % and the near-white light DBLE counts), `signal.info` (the frame rate, every second) and the `dble.off` / `dble.back` hold of the family (`vendors/xgimi/hal/mt9681-aidl` X50ModuleCaps + DbleLease: runtime DBLE off with its mark, held per module, back with the last holder, the stored choice never changes, busy while Dynamic laser holds it; `dble_level` = the projector's DBLE strength, which picks his High or Low model); it switches DBLE only, never the picture |
| `mcpcm` | `org.lumen.module.mcpcm` | module, optional (level 2), free, off by default | not in any image, not in the catalog until the owner says; needs Core API 3 (`min_core` 3; MT9681 models whose image ships the EDID bridge). "Multichannel audio from HDMI": a Sound row opens its screen (Off / 5.1 PCM / 7.1 PCM); while on and the sound goes to an eARC receiver it holds `hdmi_audio.pcm`, so the HDMI inputs offer that many PCM channels (a Switch 2 sends 5.1 PCM); Off, removed, dead or without eARC = the stock EDID (LUMEN_CORE_API.md "Multichannel PCM from HDMI") |
| `lumen-hdr` | `org.lumen.module.hdr` | module, optional (level 2), free, off until switched on | not in any image; the kernel + display driver sets it was proven on (today the X50 line on stock v1.3.38: X50 Ultra, Ultra Max, TITAN Noir, Noir Pro, Noir Max); Lumen's HDR10 tone curve as a kernel module. A Picture row opens its screen. Root once per power-on only through the unit's own adbd (network + Rooted debugging, the prompt allowed once): it checks the unit against the table, stages the hash-checked kernel module and a guard in /dev/lhdr and gives adbd back without root; Off, a restart or removing it = stock. No Core operation (no app domain may load a kernel module) and no image hook. Its recipe takes the vendor module `vendors/xgimi/modules/lumen-hdr-mt9681` first (table, built kernel module, guard; `kernel/` = the GPL-2.0 source, published; the built file only inside the APK). Source public (owner 2026-12-10) |
| `modes3d` | `org.lumen.module.modes3d` | module, optional (level 2), free | not in any image; in the public catalog from the first beta of each model with Core API 6; needs Core API 6 (`min_core` 6, capability `stereo`); turns 3D on and picks the 3D mode on every model with 3D hardware (the HB through its runtime path); source public (owner 2026-12-13) |
| `auto3d` | `org.lumen.module.auto3d` | module, optional (level 2), free | not in any image; in the public catalog from the first beta of each model with Core API 6; needs Core API 6; switches the 3D mode by the HDMI input's 3D structure (frame packing, side by side, top and bottom) where the model has 3D; source public (owner 2026-12-13) |

## Publishing a module or an update

1. Build the APK: `./gradlew :modules:<id>:assemble`, or the app of a model's image for kind `app`.
2. Sign it on the Mac: the module key for kind `module`, the model's platform key for kind `app`.
3. Row: `tools/kt/kt store-catalog row --apk APK --cert PEM --url URL --version-code N --version-name V --models M`;
   for the v3 catalog add `--format 3 --art <module folder>/store/art.png --art-url URL` (the build's rows come from
   the APK by themselves).
4. Add the row to the catalog, raise `serial`, `kt store-catalog check catalog.json --art-dir <the art folder>`.
5. Sign on the owner's computer: `kt store-catalog sign catalog.json --key <the module key>.pk8`, then `verify`.
6. Upload the APK and the art first, then `catalog.json.sig`, then `catalog.json` (server layout below).

## Server

Static files on the Lumen server, nothing executes: `https://api.lumen-os.net/store/v1/` (format 1, earlier Stores), `store/v2/` (format 2) and `store/v3/` (format 3, the Store of this tree)
(`catalog.json`, `catalog.json.sig`, `apk/<id>/<id>-<version_code>[-<model>].apk`, v3 also `art/<id>-<version_code>.png`), served by an nginx
`location ^~ /store/v1/` of the api vhost like `/ota/` (GET only, no listing). The vhost row and the first upload are
not deployed yet.
