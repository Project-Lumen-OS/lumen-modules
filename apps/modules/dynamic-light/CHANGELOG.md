# Dynamic laser for Lumen OS (Store module)

- 2.0 (Lumen OS core-api-1211): runs as a Lumen Store module on Lumen Core: the laser follows the picture under Core's
  limits, the projector's own DBLE is off while it runs.
- 2.1 (Lumen OS dble-1213): the projector's own DBLE is off only while Dynamic laser really works. When it pauses (HDR,
  3D, game mode, Full frame to black, or you turn DBLE on yourself) DBLE comes back at once and works as usual; it goes
  off again when Dynamic laser resumes. Before, simply having the module installed could keep DBLE off. While it runs,
  ClipGuard leaves DBLE alone instead of fighting over it.
- 2.2 (Lumen OS modules-fix-1215): a visible effect. The scene's average brightness now leads and small bright lights
  count less, so a dark scene really gets darker blacks (a night scene with a few lights: about half the light on
  Balanced, before about 70 %, close to what the stock DBLE already does); bright scenes keep the full light. Presets:
  Subtle 45 %, Balanced 20 %, Aggressive 8 %, Deep black 0 (the projector's lowest calibrated step). With Lumen OS
  images after modules-fix-1215 it also keeps working after a signal or picture mode change (the projector turned its
  own DBLE back on and Dynamic laser stopped until DBLE was turned off by hand).
