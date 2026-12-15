# Lumen Core API

Lumen Core is the system side in every image (inside the one projector app, the only HAL client of its family); a Store
module is a plain APK that asks Core. The algorithm lives in the module, the hardware access and the safety limits live
in Core, so that future add-ons need no system update. This file and the generated reference `LUMEN_CORE_API_REF.md`
are public with the free modules and the module SDK in Project-Lumen-OS/lumen-modules (owner 2026-12-15); the code
itself ships in every image and is public like the rest of the projector app.

## Transport, trust, versions

- Door: one Binder call per operation, `ContentResolver.call("org.lumen.core", op, null, Bundle)` answered by
  `LumenCoreProvider` (apps/core/lumen-core). It is a Binder transaction with a typed Bundle schema (String, Boolean,
  Integer, Long, String[], int[]; one IBinder: the session token). No generated AIDL stub on purpose: the projector app
  of a stable AIDL family keeps exactly one HAL transport (`tools/devices/check_aidl_hal.py`), and a provider call needs
  no bind before the first call. Wire names: `apps/core/lumen-module-api/.../CoreProtocol.java`.
- Permission `org.lumen.permission.CORE`, `signature|knownSigner`, declared by the projector app of every family
  (`apps/LumenProjector/core/AndroidManifest.xml`, `apps/LumenProjector/host/activity/AndroidManifest.xml`) with
  `knownCerts` = the Lumen module key (`res/values/lumen_core_certs.xml`). `CoreGuard` checks the caller's signer again
  on every call (a provider's call() is not checked by Android).
- Levels: `CoreProtocol.API` = 7 (level 3 = `hdmi_audio`, level 4 = module rows: `rows`, level 5 = `control` and a
  running module's live line under its row, level 6 = `stereo` and `rows.set`, level 7 = `kmod`), `API_MIN` = 1 (a level 1 module, ClipGuard 1.0, keeps working). `info` answers both;
  a catalog build names `min_core`; an older Core never sees a module that needs more.
- Core itself updates through the Store (owner 2026-12-13; `LUMEN_STORE.md` "Lumen Core updates"): a new level reaches a
  unit as a Core update, not an image. A module whose `min_core` the unit's Core lacks is shown with "Needs a newer
  Lumen Core" and its page offers that Core update first (Store `Access.coreFirst`). When `LumenCore.start` went through,
  Core writes its health line `sys.lumen.core.health` = "PACKAGE VERSION_CODE" (`org.lumen.core.CoreHealth`); the image's
  watchdog takes back a Store update of Core that does not write it in time or keeps crashing.
- What a Core update can change: everything inside the APK (this API and its levels, capabilities, HAL call tables and
  codes, family rows, limits, menu, strings). What it cannot: the image's privileged permission grants (an update
  requests no permission its image Core does not, `apps/store/core_permissions.tsv`), `persistent`, `sharedUserId`, the
  signer, init services and their verbs (`lumen_edid`, `lumen_hdmirx`, `lumen_kmod`, ...), SELinux, overlays, base
  patches, props. Those need an image.
- The image's generic root verbs for later Core updates: `lumen_kmod` (kernel modules, level 7) and `lumen_nodes`
  (`platform/image/lumen_nodes.rc` / `.sh`, root oneshot on `sys.lumen.nodes.req`, only after the boot completed): Core
  writes `files/lumen_nodes/req` ("req TOKEN", then `write PATH VALUE` / `prop NAME VALUE` lines, at most 32) and sets
  `sys.lumen.nodes.req` = TOKEN; the answer is `sys.lumen.nodes.done` = "TOKEN ok" | "TOKEN refused WHY" | "TOKEN failed
  LINE". Only Lumen Core's own request (packages.list name, platform signer, owner uid), only what the installed Core
  APK declares in `assets/lumen_core/root_nodes.tsv` (apps/core/lumen-core; empty today, a Core update adds a row with
  the code that needs it), and only inside the image's fence: `/sys` and `/proc/sys` nodes except block, storage, bus,
  firmware, debug, DLP, factory, calibration, power-state, driver-binding and panic ones (also after symlinks);
  `persist.lumen.*`, `sys.lumen.*`, `vendor.lumen.*` properties except the watchdog's `*.lumen.core.*`. One refused line
  = nothing done. No capability uses it yet (no API level): the first Core update that needs it adds the client.
- Threads (a field report of the projector app's ANR): a capability's monitor guards its state only and is never held across a
  vendor, bridge or root helper call that can take long (a menu write, a receiver read, an EDID bridge or kernel
  module loader answer); such calls run under a lock of their own, taken only by module calls and workers. The kill
  switch (`clientGone`) returns at once and leaves its vendor calls to a worker; `limits`, a fresh `info` and the
  unit's change listeners never wait for a slow call. Host test: `MainThreadWaits` (lumen-core tests) holds one
  caller inside the slow call and fails when another action waits for it (HdmiAudioCapTest, StereoCapTest,
  KernelModulesTest). Not yet so: `light` (LightGovernor: HAL calls of a few ms under its monitor) and the frame and
  DBLE capture of MT9681 ("Frames" below: the capture's contention with `dble.off` in the same report).

### Signers per family (who may call)

| projector app | families | preinstalled module (image key) | Store module (module key) |
|---|---|---|---|
| `apps/LumenProjector/core` manifest: platform-signed, no sharedUserId (platform_app; priv-app where the family's recipe puts it) | the gmpf, HIDL, Play 6 and JMGO families | `signature`: same platform key | `knownSigner` |
| `apps/LumenProjector/host/activity` manifest: platform-signed, `sharedUserId android.uid.system` (system_app) | MT9681 (X50/TITAN, RS30, MIRA/AURA) | `signature`: same platform key | `knownSigner` |

The permission's owner is the projector package in both cases; Android grants `signature` against its signer and
`knownSigner` against `knownCerts`, independent of the owner's uid or SELinux domain, so one module APK signed by the
module key gets CORE on every family. Preinstalled modules are re-signed with each model's platform key by the image
signing like every image app (`ModuleTrust`: a system `org.lumen.module.*` package with the image key); their Store
updates are per-model builds (kind `app`). A module-key copy preinstalled in images would be a new APK pin: needs the
owner's word.

## Operations and capabilities

Menu operations (every model, the menu engine's own refusals and writes): `info`, `caps`, `features`, `read`, `set`,
`run`, `open`. Everything else is `CAPABILITY.VERB`; `caps` answers which capabilities THIS unit has, their verbs and
limits, so a module adapts instead of guessing by model. Every answer carries `event_seq`.

| capability | where | verbs | what |
|---|---|---|---|
| `session` | Core, every model | open, close | `open` takes a Binder of the module's process; Core links to its death: the kill switch |
| `settings` | Core, every model | get, put, remove, all | a store per module package in the projector app's data; 64 keys, 64-char keys, 4 KB values |
| `events` | Core, every model | poll | `screen` on/off, `source` (about to change), `feature` ID=VALUE (every menu write: menu, network API, module), `picture_mode`, `light_back`, `stereo` (the 3D mode now: a mode token or `off`); newest 64 kept |
| `rows` | Core, every model | value, set | the value of one of the caller's own menu rows (ModuleRows): the user's choice or the row's default; kept in the module's settings store (`row.ID`), each change an event `feature` `PACKAGE/ID=VALUE` (level 4). Level 6: `set ID VALUE` writes one of the caller's own rows (a value the row has; the menu and the module's run follow, an event `feature` as for the user's write). Level 5: a module that runs may write `settings.put note.ID TEXT`; while the row is on the menu shows TEXT under it instead of the row's summary (the network API app: pairing code and address), and removes it when it stops |
| `control` | Core, every model | key, volume, volume_set, awake, standby, picture_off, picture_off_set, inputs, input, input_set, autofocus, notice, lens_memory, lens_busy, lens_motors, lens_step, lens_recall | level 5, only for apps signed with this image's platform key (a module-key caller is denied): the remote's and Lumen Home's requests besides the menu rows, each one method of the menu engine (lumen-menu MenuRemote, no HAL call of its own); the network API app (`apps/modules/netapi`) answers its HTTP clients with these and the menu operations (`NETWORK_API.md`); `info` also answers `name` and `device` |
| `light` | family light + Core limits | info, user, dim, back, off, on, state | LightGovernor (below); MT9681 today |
| `stereo` | Core, every model whose hardware shows 3D (StereoCap, `LumenCore` StereoCaps) | info, set, back, receiver | level 6: the projector's 3D mode for the 3D Store modules (`apps/modules/modes3d`, `apps/modules/auto3d`). `info`: the modes this unit takes (`options`) and the mode now (`value`, read at most once per the unit's limit); `set VALUE`: a mode or `off`, the stock refusals pass through (`refused`, `reason`: `no_video`, `hdr`, `uhd`, `vendor` or the menu's own text), the last module to set holds the mode; `back`: the holder's mode goes off, only while it still shows (a mode the user or the vendor changed is never touched); the holder's stop, death or removal does the same (the kill switch). `receiver` (where `lumen_hdmirx` ships, at most once per `receiver_ms`): the HDMI receiver's active size, interlace and the 3D_Structure the source announces in a whole, checked VS packet (-1 none). The 3D path is data: the menu's stock `picture.3d` row on every family that has one (the menu engine's refusals and read-back, no vendor call of Core), a family's own runtime path where the stock menu hides 3D while the hardware shows it (`LumenCore.stereo`, aidl-gmpf `display/RuntimeStereo`: DisplayManager 22/24, its conditions checked first, the light level given back, the end of the video watched). Limits: `modes`, `read_ms`, `receiver_ms`, `receiver_periodic` |
| `frames` | family capture | info, lit, stats, level, close | MT9681: one capture thread for all modules, numbers only |
| `dble` | family | off, back | vendor dynamic black off, held per module (stored choice untouched), busy while an owner holds it |
| `signal` | every model with a signal panel | info | the family's SignalReader: port, size, refresh, HDR type, VRR/ALLM/game, range, DV mode, chip timing; at most one read a second |
| `sensors` | every model with a sensor card | read | the family's SensorReader: temperatures (system, light, DMD, SoC), ToF; at most one read a second |
| `hdmi_audio` | families whose image ships the EDID bridge (MT9681 today) | info, pcm, back | the HDMI inputs' EDID offers LPCM 5.1 / 7.1 while the sound goes to an eARC receiver (level 3, below) |
| `kmod` | Core, every model; loads only where the image's kprofiles.tsv has a row for the running kernel | info, load, unload, param | level 7: the calling module's own kernel modules into the running stock kernel through the image's root loader `lumen_kmod` (below); limits `profile` (empty: this kernel loads nothing), `hub_api` |

## The light (LightGovernor, apps/core/lumen-core)

The family hands over the calls it already makes and its limits; Core enforces for every module:
- range: `dim` clamped to the family floor and to the user's own light (never brighter than he set it), answered
  `clamped`;
- rate: one dim per `write_ms`, an off at least `off_ms` after the last on, else `limited` and nothing written;
- one holder per kind, off over dim, another module gets `busy`;
- lease: a holder silent past `lease_ms` gets its light back; a good frame of that module renews it;
- kill switch: the module's process dies (session token), Core unbinds it, or the package is removed: what it held
  comes back at once; a sleep parks it for the standby, the wake gives it back;
- RAM marks (`sys.lumen.black_frame.off`, `sys.lumen.dynamic_light.dim`) written before the light goes off or dims: a
  restart of the projector app gives it back, a reboot brings the stored light back by itself; the crash handler gives
  it back first;
- nothing is written while the light is the user's: an `on` or `back` of a module that holds nothing makes no HAL call.

MT9681 (`X50CoreLight`): floor 0, full 1000, write 80 ms, off 40 ms, lease 1500 ms, user light re-read every 2 s; dim =
DisplayManager 116 with bSave 0, back = the same call at the user level, off/on = picture mute (DM 27), pause = HDR, 3D,
game, light off, a vendor DBLE turned on against a module's hold (EBL.md "Safety" for the evidence).

## Frames (MT9681 X50ModuleCaps)

No raw frame ever leaves Core. ONE capture thread (`FrameHub`, thread `LumenFrames`) captures at a fixed pace
(`pace_ms` 40 in the limits, `rate=pace`) while any module holds a frames lease, and reduces each frame in ONE pass
(`FrameStats.scan`) to what its clients asked: `lit` (black, noise_max, allowance) counts its lit pixels (Turn off
light on black frames) and says whether the user's own Turn off screen holds the light; `stats` (bar, subtitle)
answers mean, bright end, picture rows between bars, the 32-bin luma histogram and the scene pixels (Dynamic laser),
plus `peak` (the brightest channel of the brightest 0.05 % of the picture between the bars, subtitles included: what
the vendor's DBLE sees), `white` (pixels whose brightest channel is 250 or more and that are not warm, red minus blue at
most a tenth of red: FenceMan's near-white light, ClipGuard.h 2.49.0) and `area` (the pixels those two count); `level`
= `peak` alone (ClipGuard on a level 1 client). `info`/`caps` give the capture size, the pace and `dble_level`;
per-zone statistics are not offered (`zones=0`).

Per frame (level 2): every capture gets the next frame number. A call answers the first frame newer than `after` (the
module's own last `seq`) or, without it, than the last frame this session got, waiting at most `wait_ms` (300) for it;
a frame already there is read without a lock, and no call waits for a capture in progress or for another module. So a
module calls in a loop and gets each frame once, at the capture's pace, without polling. The answers carry `seq`,
`age_ms` (since the capture) and `capture_ms` (what the vendor's captureOneSync took). The pace: the vendor delivered
about 20 frames a second on a TITAN Noir Max (FS Home Theater, beta24: 600 frames in 30 s); 40 ms caps it at 25. The
one pass costs 0.41 ms per 640x360 frame on the Ryzen build host against 0.44 ms for the two passes it replaces
(`vendors/xgimi/modules/lumen-aipq/test/FrameScanTest.java`, printed by its run): about 1 % of one host core at the
pace. Before (Core of wave 1213) each module call captured under one monitor of the module capabilities with a full
pass per call, ClipGuard polled every 16 ms, and a DBLE switch waited behind a capture (a field report: "Long monitor
contention" on the capabilities' lit "in off() for 105ms").

DBLE: `dble.off` holds the vendor's dynamic black off for this module (renew within 3 s), `dble.back` ends this
module's hold; DBLE comes back only when the LAST holder lets go (`DbleLease`), and Core ends a module's hold by itself
when its session dies, closes or its lease runs out (kill switch, TitanUxTest moduleCaps). `owner=1` on off: the module
drives the laser (Dynamic laser) and owns DBLE while it holds it; the others' off answers `busy` and holds nothing, an
owner arriving takes over from the switchers (ClipGuard), who learn `busy` at their next call; one owner at a time.
Dynamic laser holds DBLE only while its rule acts (`DynamicLightRun.active`): paused for HDR, 3D, game, Full frame to
black or a DBLE turned on, it gives DBLE back at once. On the HAL side a DBLE that is on because nobody holds it is no
pause; only one turned on against a hold is (`DbleSwitch.turnedOn`, no fight). The answers carry `dble_ms` (what
the vendor's last DBLE call took on the HAL thread, outside the capture) and `dble_level`, the user's DBLE strength
(`DbleStrength`): `high`, `low` or empty. DisplayManager 175 getDynamicBlackLevel (3 high, else low) on a firmware with
that row (X50/TITAN 1.3.38 and later), else the vendor's `xgimiconfig/<MODEL>/dlp/dynamicBlack.ini`: `type = 2` with
`force_level = 3` high (RS30 G0169, G0171), `force_level = 1` low (X50/TITAN 1.2.x, G0155, MIRA), anything else (type
3: G0170, the old RS30 line, AURA) empty. The path: provider call, the HAL thread's queue, then off = two vendor calls
(read the DBLE type, write 0), back = one write. What the laser does after the write (at once or
with its own ramp over several frames) is in no trace or note; FenceMan measured DBLE's climb with DBLE on (about
1.3 s to full at High), not the switch. Until a device run measures it, a module must assume the switch may take
several frames.

What this gives ClipGuard's scene rules (FenceMan's HTPC rules, apps/modules/clipguard SceneRules): a bright scene
gate on APL or peak with hysteresis, and a hold at cuts (DBLE off on the first bright frame seen, held N frames of the
signal, at the frame rate ClipGuard reads from `signal.info` every second: 32 frames of a 24p film = 1.33 s). No
look-ahead on HDMI without input lag: the reaction is the capture of the frame after the cut (at most one pace) plus
`dble_ms` plus the laser's own response, that is a frame or two at best; the first bright frame can still clip, the slow
climb after it no longer does. ClipGuard switches DBLE only; it never changes the picture.

## Multichannel PCM from HDMI (hdmi_audio, level 3)

Owner ask 2026-12-11 (a TITAN owner: a Nintendo Switch 2 gives 5.1 PCM only to a sink whose EDID says so, a media
player's 7.1 FLAC as PCM). Every stock input EDID of every XGIMI family says LPCM 2 channels + speakers FL/FR, and the
vendor's own rewrite of the inputs' audio block (xcker CalculateEdidBySadInfo, fed with the eARC capabilities or the
soundbar's CEC answer) never touches LPCM or the speaker allocation.

- `hdmi_audio.pcm channels=6|8`: Core (lumen-core HdmiAudioCap) makes every EDID file of every HDMI input a copy of the
  unit's own stock file with the LPCM descriptor's channel count and the speaker allocation changed (EdidAudio: four
  bytes and the CTA checksum, nothing moved; the gate `onlyAudioChanged` runs on every copy), the image's root bridge
  `lumen_edid` (vendors/xgimi/image/lumen_edid.rc / .sh) binds the copies read-only from a tmpfs over
  `/mnt/vendor/xgimiconfig/<model>/tv/<name>_<port>.bin`, and the input on screen reads its EDID again by the relink's
  flip and write back (HdmiRelink.reloadShown: two HPD pulses, the user's EDID version kept). The vendor HAL reads that
  file whenever it writes the input's EDID index (research/devices/g0111/X50_EDID_STOCK.md), so the other inputs read
  the copy the first time they are on screen (`ports` lists the inputs that did).
- Safety in Core: refused (`refused`, `reason` = no_earc) unless the sound output is HDMI eARC with the link up (plain
  ARC carries two PCM channels); taken back the moment eARC goes; one holder (`busy`); `back`, the session's death, its
  close or the package's removal give the stock files back (each input reloaded when on screen); binds an earlier run
  of the projector app left are taken away at its start; a reboot drops them. While the bridge binds or unbinds (seconds),
  a second `pcm` answers `refused`/`busy` at once instead of waiting, and Core's other callers (info, the kill switch)
  never wait for the bridge (the field report of the projector app's ANR).
- `route` (limits and info) names the path the received PCM takes: `dsp` = the vendor's own sound path. The chip's HDMI
  RX to eARC hardware bypass (mik.ko MI_AOUT attr 0x120D: an AOUT handle of the ARC/eARC path, one byte on/off, then
  MApi_AUDIO_SetCommAudioInfo 0x814c) and the vendor's "customer SAD" EDID mode (MI_EXTIN attr 24: a length byte and
  the SADs, sticky) exist, but mik.ko's user copy (MI_DEV_UserCopyDoSetAttr) sizes every parameter by a table first
  and has no row for either (TITAN / X50 1.3.38: AOUT 0x1207..0x120E and EXTIN 0x18 answer "Unknown eParamType"): no
  user space process, stock or Lumen, root or not, can set them; only kernel code can (both are exported symbols).
  Whether the vendor's own path passes 6 / 8 PCM channels to the receiver is the open live check.
- Families: MT9681 (X50 Ultra, Ultra Max, TITAN, RS30, MIRA, AURA: the X50 and RS30 recipes ship the bridge, X50 App
  installs `EarcPcm`, core feature `earc-pcm`). Z9X and Z9X HB: same files, same relink (GmpfRelinkHost), the HB
  bound RAM EDID copies live for 3D on 2026-11-25; not shipped yet (their images and gate move). Play 6: no ARC/eARC
  output, nothing to carry it.

## Kernel modules (kmod, level 7)

Owner decisions 2026-12-13: a root loader service in the image, asked only by Lumen Core; Store modules bring their
built kernel modules; released without a live probe first, so every check is offline and in Core. Every family
(MT9681, MT5877, MT9660, MT5889) gets the loader; a kernel without a profile row loads nothing (JMGO KD11CN has none:
owner's word first).

- A module declares its kernel modules in `assets/lumen_kmod/kmod.rows` (lumen-core `KmodRows`, fail-closed): `ko NAME
  PROFILE ASSET SHA256 [api=N] [params=KEY,..] [stage=STAGE:PRIORITY,..]`, the built `.ko` files next to it, one per
  kernel profile.
- The image carries `/system/etc/lumen/kprofiles.tsv` (the vendor layer's table, `KernelProfiles`): per profile the arch,
  sizeof(struct module) and the module_layout CRC, per stock kernel build its exact `/proc/version`, per profile the Lumen
  port hub (file, sha256, API major) once it ships. One built `.ko` per profile loads on every kernel of that profile.
- `kmod.load`: Core refuses before root is asked unless the caller is a trusted module, the kernel's banner is a row,
  `kernel.modules_disabled` is 0, the module has a row for that profile and each file passes `KernelModules.check`:
  sha256, ELF class and machine of the profile, `.gnu.linkonce.this_module` = the profile's struct module size,
  module_layout CRC = the profile's, vermagic after the release = that of a stock vendor module of this unit with the
  same module_layout (`/vendor/lib/modules`), `.modinfo` name = the row's, a GPL-compatible licence, `depends=` nothing
  but the hub, `import_ns` nothing but `LUMEN_PORT`, every `lumen_port_*` import of the row's API major and a hub of
  that API in the image (checked the same way). The full CRC check of every import against each stock kernel of the
  profile is offline, before a build is published.
- The root half `platform/image/lumen_kmod.rc` / `.sh` (`u:r:su:s0` oneshot on `sys.lumen.kmod.req`, only after
  `sys.boot_completed`): the request is read only from the data folder of the Lumen Core package
  (`org.lumen.projector` or `org.lumen.<line>.projector`, platform-signed, its uid owns the file), so no other app can
  drive it. It checks the profile again, `modules_disabled`, the sha256 of the copy it stages in `/dev/lumen_kmod`, then
  runs ONE transaction: the hub first, then the module's kernel modules, `pending` in the journal
  (`/data/lumen/kmod/journal`) before each insmod and `ok` after a clean kernel log window; a refused insmod or an Oops
  / BUG / Unknown symbol / disagrees about version / CFI line (also after a 1 s settle) takes everything of the request
  out in reverse order. Loop guard: a `pending` an earlier boot left, or a crash trace in pstore naming a module, blocks
  that build for the automatic load until the module is updated; crashes in two boots keep every module out until
  Core is updated (a newer Core lifts it).
- Core loads a module's kernel modules again after every boot (once the boot completed, `mode auto`) while it wants
  them (it asked `load`, not `unload`), sets its declared parameters again (`kmod.param`: only a key its row declares,
  only `/sys/module/NAME/parameters/KEY`), loads the new build after an update, unloads them when the module asks or
  is removed (the hub too when no other client needs it). A module's process dying changes nothing.
- SELinux: the images run permissive and the loader runs in `u:r:su:s0` like every Lumen root helper; an own
  `lumen_kmod` domain (`module_load` on the staged files, `sys_module`) is a next step, proven on an enforcing emulator
  first.

## Modules that run (ModuleRuns, ModuleService)

Owner decision 2026-12-12: a module declares its own rows (ModuleRows, docs/architecture/LUMEN_STORE.md "Menu rows of
a module"); installed = on. A module with a `run` row and a service for `org.lumen.module.action.RUN` guarded by
`org.lumen.permission.MODULE_HOST` is bound by Core (`ModuleRuns`, every family) while that row is on and Android is
awake: the module's process lives exactly that long, at the projector app's priority, without a notification. Core
keeps the row's value; the family only hands over its light (`LumenCore.light`, `LumenCore.lightThread` for the sleep,
wake and app start restore on its HAL thread) and its source switch (`LumenCore.sourceChange`). `ModuleService`
(lumen-module-api) opens the session, starts the algorithm, delivers events and closes everything on unbind;
`ModuleLink` is the module's line to Core and runs the same against Core itself in host tests.

| module | algorithm in the module | from Core |
|---|---|---|
| `black-frame` (Turn off light on black frames) | BlackFrame + BlackFrameRun | frames.lit, light.off/on, events source |
| `dynamic-light` (Dynamic laser) | DynamicLight + DynamicLightRun | frames.stats, light.user/dim/back/state, rows.value, dble.off owner=1/back (held only while the rule acts, renewed every second), events feature/source |
| `clipguard` (ClipGuard, GPL-3.0, FenceMan) | his DBLE model (High/Low by dble_level, the near-white light), his HTPC scene rules (gate, hold at cuts) | session, frames.level/stats (after, seq, peak, white, area), dble.off/back (dble_ms, dble_level, busy), signal.info every second |
| `modes3d` (3D, a projector whose stock menu hides 3D) | Modes3d + Lumen3dService | rows.value/set, stereo.info/set/back, events feature/stereo |
| `auto3d` (Auto 3D, every model with 3D) | Auto3d + Driver + CoreReads | signal.info, stereo.info/set/back/receiver, caps |

Parity: `apps/modules/{black-frame,dynamic-light}/test` drive the rule on one scripted scene twice (the projector
app's old wiring and the module on Core) and require equal family light calls after every step (golden traces).

## What future add-ons get without a system update

Since the Core update path (owner 2026-12-13) a gap in the last column is a Store update of Core plus the module, no
image, unless it needs one of the image parts listed under "Transport, trust, versions".

| candidate | covered by | gap (needs a Core update first) |
|---|---|---|
| Same contrast and DBLE everywhere | `read`/`set` of the picture rows, `events` feature + picture_mode, `dble` | vendor-made mode changes are not events (only menu writes) |
| 3D options (DBLE, rainbow, original fps off in 3D) | `set` of the rows, `signal.info`, `dble` | no 3D on/off event yet |
| One picture setting on all inputs, copy, undo | `read`/`set`, events source + feature | |
| Lower brightness at F5.5/F7 | `light` with the floor | the per-aperture laser cap (UnitLaserTables) is not a Core limit yet |
| Free picture mode / original fps in game | `set`, `signal.info` game/ALLM | |
| Signal panel, pin, refresh | `signal.info` | the panel UI itself stays in the image |
| Sensors, diagnostics | `sensors.read`, `info` | |
| Remote keys, voice key | | no key hook capability yet (the hook stays in the image) |
| Network API | `info`/`features`/`read`/`set`/`run`/`open` (the network API's own engine) | |
| Dynamic laser, Turn off light on black frames, ClipGuard | done (modules above, their own rows) | |
