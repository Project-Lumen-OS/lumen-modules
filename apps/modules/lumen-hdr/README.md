# Lumen HDR (Lumen Store module)

`org.lumen.module.hdr`, app `LumenModuleHdr`, a free module of Lumen Store (level optional, not in any image; a
release build is signed with the Lumen module key and published in the Store's catalog). Its row on the
Picture page (`assets/lumen_module/rows.tsv`) opens its one screen (`MainActivity`).

## How the kernel module gets in (`LoadPath`), and what it never does
The curve is a kernel module, and nothing a normal or system app may do loads one (SELinux denies `module_load` to
app domains, system_app included). Which way it gets in is decided in one place, `LoadPath`, from Lumen Core's answer:

- **Lumen Core with the capability kmod** (Core API 7, an image with the root loader `lumen_kmod`): `KmodLoader`. The
  kernel module is the client of the Lumen kernel hub that the vendor module gives (`assets/lumen_kmod/kmod.rows` and
  its `.ko`): it imports only the kernel and the hub's `lumen_port_v1_*` and registers on the hub's stage `pq.tmo_lut`;
  the image's hub owns the vendor picture path. On: the unit is checked first in this app's own shell against
  `assets/lumen_hdr/support.rows` (model, kernel, the three vendor display drivers; anything else is refused with the
  reason and Core is not asked), then Core gets the level's parameters (`kmod.param`, in the row's order, enable last;
  only those that differ from what the loaded module has, or from what Core got before a load: each is a request of its
  own to the root loader) and, when it is not loaded, loads it (`kmod.load`: Core checks the file against this kernel, the loader loads the hub first, rolls back on
  any fault and blocks a build after a crash), and Core loads it again after every power-on. Off: `kmod.unload` (the
  hub puts the vendor curve back byte for byte). Removing the module: Core unloads it. No debugging setting, no prompt,
  no root of this app.
- **Any older image** (no Core, Core API below 7, no kmod, or kmod without the loader): `LegacyRootLoader`, the old
  self-contained kernel module (`assets/lumen_hdr/lumen_hdr_k5.15.192.ko`) through the unit's own adbd on
  127.0.0.1:5555 (`AdbClient`, `AdbKey`: the same RSA prompt a computer gets, allowed once on the screen), once per
  power-on: it checks the unit before root against the same table, asks adbd for root, copies the kernel module and
  the guard to /dev/lhdr (tmpfs) and checks both hashes, starts the guard (it leaves adbd's process group so the next
  adbd restart does not end it) and asks adbd for non-root. The guard loads the kernel module only on a proven set with
  its hash checked, switches it as the screen asks (`want` / `state` files in the module's own data, `GuardLink`) and
  gives the stock picture back on Off, when the module is removed or its data cleared, and a restart always comes back
  stock. Only on this path the user turns on, once per power-on, USB debugging + Rooted debugging (Android developer
  options) and Network debugging (For developers), and allows the prompt once ("Always allow"); the screen shows those
  steps only there.

Nothing is written to a partition, to /data outside the module's own files and Core's own data, to a persistent
property or a setting.

## The levels
The screen peak that the curve is made for: 150, 200, 225, 250, 275, 300, 340 (340.5, the panel value of the projector's
own HDR.ini) and 400 nits. It is a parameter of the kernel module, so a new level needs no new build of it. Fewer nits give
brighter middle tones. The old path has the two levels that its guard knows, 200 and 340.

## Where it runs
The table, the built kernel modules and the guard come from the vendor module the recipe takes first
(`app.layers`: `module lumen-hdr-mt9681`); the kernel module's GPL-2.0 source is that module's `kernel/` folder. Today:
the X50 line on stock v1.3.38 (the set the kernel module ran live on) and the TITAN on stock v1.3.44 (the same kernel
code and driver modules, so the same row); the catalog offers the module to those models.

## Licence
This folder: the repository's licence (PolyForm Noncommercial 1.0.0). The kernel module: GNU GPL v2, like the kernel
it is loaded into (its folder's LICENSE).

## Tests
`./gradlew :lumen-hdr:check`: the adb wire format, and the key against one made by `adb keygen`; the client against an adbd that the test plays; the grammar of the table; the files of
the guard; the steps of the older way on a unit that the test plays (`LegacyRootLoaderTest`); `LoadPath` on Cores of every kind; `KmodLoader` against Core; and the real table and `kmod.rows` of the vendor
module. `./gradlew :lumen-hdr:mutants` takes the rules of `LoadPath` and `KmodLoader` away one by one (`test/faults.txt`), and a test must see each. The guard, and the kernel modules against every stock
kernel, are tested in [lumen-os](https://github.com/Project-Lumen-OS/lumen-os) (`vendors/xgimi/modules/lumen-hdr-mt9681`).
