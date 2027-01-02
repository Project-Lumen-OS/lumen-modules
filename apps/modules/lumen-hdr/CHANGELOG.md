# Lumen HDR (Store module)

- 1.1: on an image whose Lumen Core loads kernel modules (Core API 7), Lumen Core loads Lumen
  HDR, now a client of the Lumen kernel hub, and loads it again after every power-on until Off: no debugging settings,
  no prompt. Older images keep the 1.0 way (network + Rooted debugging once per power-on). Off or removing the module
  gives the stock picture back.
- 1.0: first Store version, free, off until switched on. Lumen's own HDR10 tone curve
  as a kernel module (source public, GPL-2.0: vendors/<vendor>/modules/lumen-hdr-mt9681/kernel): mid tones a little
  brighter, highlights rolled off up to the film's own peak (MaxCLL). Root once per power-on only through the unit's own
  network + Rooted debugging; Off, a restart or removing the module gives the stock picture back. Runs on the
  projectors and firmware it was proven on (the vendor module's table: today the X50 line on stock v1.3.38).
- 1.2: the row stands beside the projector's own HDR row in the professional settings (with a
  Lumen OS whose Lumen Core reads module places; an older one keeps it at the end of the Picture page).
- 1.3: more levels, 150, 200, 225, 250, 275, 300, 340 and 400 nits, and a much shorter wait. Only what changes is set, so
  another level is there in a second or two, and turning Lumen HDR on again takes one step instead of nine. With each step
  less there is one less that could hang for 20 seconds, which is how "On" could take minutes. The curve starts with the
  first HDR10 frame. Turn off is the first row now. A level chosen before stays. The way of version 1.0, with root over the debugging of the projector, is gone, and so are the key and the files
  that it kept: every image that gets this version loads it through Lumen Core.
- 1.4: with HGiG on in the game menu of the projector Lumen HDR pauses by itself and comes back after it. With HGiG the
  console maps the tones for the screen, and a curve of ours on top of that would map them twice. Game mode alone changes
  nothing. A new row beside Lumen HDR, Pause with HGiG, is on from the start; turned off, Lumen HDR stays on with HGiG too.
  It needs a Lumen Core that knows HGiG (Core API 19). On an older one Lumen HDR works as before, and the row says so.
  A level that is chosen during the pause is there after it.
  The screen scrolls now. Version 1.3 had more rows than fit, so 400 nits and the check of the projector could not be reached,
  and the line that says why Lumen HDR did not start was not on the screen. The reason stands on the left now, in plain words
  with our own word for it in brackets, the level in force has a mark, and so has Off.
  Checked by tests, not yet on a projector.
- 1.5: the kernel module is in the package again. 1.3 and 1.4 were the first versions that the release button built, and it
  did not have that file: Git holds none like it. So both said on every projector that Lumen HDR is damaged, and installing
  them again could not help. Nothing else is different from 1.4. The build brings the file by its SHA-256 now, a package
  without it is not built, and the press for the Store refuses one.

## What the Store says about 1.5

| language | text |
|---|---|
| en | Lumen HDR works again. Versions 1.3 and 1.4 came without a file that the curve needs, so they said that Lumen HDR is damaged, and installing them again could not help. Update to this version and switch Lumen HDR on again. |
| ru | Lumen HDR снова работает. В версиях 1.3 и 1.4 не хватало файла, без которого кривая не работает, поэтому модуль писал, что он повреждён, и переустановка не помогала. Обновитесь до этой версии и снова включите Lumen HDR. |

## What the Store says about 1.4

| language | text |
|---|---|
| en | Lumen HDR now pauses by itself while HGiG is on in the game menu, and comes back after it. Game mode alone does not pause it. A new row, Pause with HGiG, turns that off; it needs a newer Lumen Core. The screen scrolls, so 400 nits can be chosen too. The level in force has a mark, and if Lumen HDR does not start, the reason stands on the left. Checked by tests, not on a projector yet. |
| ru | Lumen HDR теперь сам встаёт на паузу, пока в игровом меню включён HGiG, и потом возвращается. Один игровой режим паузы не вызывает. Отключить это можно новой строкой «Пауза при HGiG»; нужен более новый Lumen Core. Экран прокручивается, поэтому доступны и 400 нит. Действующий уровень отмечен, а если Lumen HDR не запустился, причина видна слева. Проверено тестами, на проекторе ещё нет. |
