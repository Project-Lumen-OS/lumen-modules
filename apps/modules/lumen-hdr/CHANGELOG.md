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

## What the Store says about 1.3

| language | text |
|---|---|
| en | More levels to choose from: 150, 200, 225, 250, 275, 300, 340 and 400 nits. Turning it on and changing the level is much faster now, a second or two instead of up to minutes. The level that you had stays. |
| ru | Больше уровней на выбор: 150, 200, 225, 250, 275, 300, 340 и 400 нит. Включение и смена уровня теперь намного быстрее: секунда или две вместо ожидания до нескольких минут. Ваш прежний уровень остаётся. |
