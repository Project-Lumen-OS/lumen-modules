## What this changes

<!-- One or two sentences: which module, what the user sees or what the rule does now. -->

## Module and models

- Module folder: `apps/modules/...`
- Models / families it was tried on (or "not tried on a projector"):
- Lumen Core API level it needs (`min_core`):

## Checklist

- [ ] `./gradlew :<id>:assemble :<id>:check :<id>:mutants checkModules` is green on my machine
- [ ] if `rows.tsv` or `places.tsv` changed: `checks/places.txt` is renewed (`./gradlew checkLumenOs -Pupdate`)
- [ ] new behaviour has a test, and every rule it adds has a planted fault in `test/faults.txt` (`docs/TESTING.md`)
- [ ] the change stays inside the module folder (the SDK paths listed in `MIRROR.tsv` change in lumen-os first)
- [ ] user texts in English and Russian (`res/values`, `res/values-ru`), no new permission without a reason below
- [ ] no keys, tokens, serial numbers, IP addresses or personal data in the diff
- [ ] I agree that my contribution is published under the licence of the module folder (LICENSE, NOTICE)

## Notes for the reviewer

<!-- Anything risky: light, picture or HDMI changes, timing, new Core calls. -->
