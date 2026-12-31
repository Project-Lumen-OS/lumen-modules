# Lumen HDR (Lumen Store module)

`org.lumen.module.hdr`, app `LumenModuleHdr`, a free module of Lumen Store (level optional, not in any image; a
release build is signed with the Lumen module key and published in the Store's catalog). Its row on the
Picture page (`assets/lumen_module/rows.tsv`) opens its one screen (`MainActivity`). The guide on its left says the state and, when
Lumen HDR did not start, why: a text about what to do (`Trouble`, `Support.Verdict`), and behind it the word of Core or of the root loader.

## How the kernel module gets in, and what it never does
The curve is a kernel module, and nothing a normal or system app may do loads one (SELinux denies `module_load` to
app domains, system_app included). Lumen Core does it (capability kmod, Core API 7, `KmodLoader`), on an image with the root loader
`lumen_kmod`. The kernel module is the client of the Lumen kernel hub that the vendor module gives (`assets/lumen_kmod/kmod.rows` and
its `.ko`): it imports only the kernel and the hub's `lumen_port_v1_*` and registers on the hub's stage `pq.tmo_lut`;
the image's hub owns the vendor picture path. On: the unit is checked first in this app's own shell against
`assets/lumen_hdr/support.rows` (model, kernel, the three vendor display drivers; anything else is refused with the
reason and Core is not asked), then Core gets the level's parameters (`kmod.param`, in the row's order, enable last;
only those that differ from what the loaded module has, or from what Core got before a load, all in one
request to the root loader) and, when it is not loaded, loads it (`kmod.load`: Core checks the file against this kernel, the loader loads the hub first, rolls back on
any fault and blocks a build after a crash), and Core loads it again after every power-on. Off: `kmod.unload` (the
hub puts the vendor curve back byte for byte). Removing the module: Core unloads it. No debugging setting, no prompt,
no root of this app.

## The pause with HGiG
The row Pause with HGiG (`hgig_pause`, on by default) has a service, `LumenHdrService`, and its rule is `HgigPause`: while HDR10 plays it
asks Core every four seconds whether HGiG is on (`signal.info` with `want` = `hgig`, Core API 19: one call of the vendor and nothing else). A change needs a
second look two seconds later. Then the parameter `enable` of the kernel module goes to 0 or back to 1, so the projector's own picture is there without an unload.
A pause begins only with HDR10 and lasts until HGiG is off, also through the SDR menu of a console between two games. Core keeps a parameter for the next load. So the service sets
it back to 1 when it ends, which is also the row turned off, and at its start when a power cut has left a 0 behind. A level that is chosen during the pause does not end it (`HgigPause.due`). An older Core
does not know the word: nothing pauses, and the row says why.

The Store gives this version only to images with that loader (`min_core` 7 and more). For older ones it keeps version 1.0, which loaded its kernel module with root over the
debugging of the projector.

Nothing is written to a partition, to /data outside Core's own data, to a persistent
property or a setting.

## The levels
The screen peak that the curve is made for: 150, 200, 225, 250, 275, 300, 340 (340.5, the panel value of the projector's
own HDR.ini) and 400 nits. It is a parameter of the kernel module, so a new level needs no new build of it. Fewer nits give
brighter middle tones.

## Where it runs
The table and the built kernel module come from the vendor module the recipe takes first
(`app.layers`: `module lumen-hdr-mt9681`); the kernel module's GPL-2.0 source is that module's `kernel/` folder. Today:
the X50 line on stock v1.3.38 (the set the kernel module ran live on) and the TITAN on stock v1.3.44 (the same kernel
code and driver modules, so the same row); the catalog offers the module to those models.

## Licence
This folder: the repository's licence (PolyForm Noncommercial 1.0.0). The kernel module: GNU GPL v2, like the kernel
it is loaded into (its folder's LICENSE).

## Tests
`./gradlew :lumen-hdr:check`: the grammar of the table and what it answers a unit, `KmodLoader` and `HgigPause` against Core, the screen and the service on Android 14, and the real
table and `kmod.rows` of the vendor module. `./gradlew :lumen-hdr:mutants` breaks the rules one by one (`test/faults.txt`), and a test must see each. The kernel module against every stock
kernel is tested in [lumen-os](https://github.com/Project-Lumen-OS/lumen-os) (`vendors/xgimi/modules/lumen-hdr-mt9681`).
