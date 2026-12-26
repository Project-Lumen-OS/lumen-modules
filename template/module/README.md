# Example module (template)

The smallest Lumen Store module: one screen row in the Developer section of the projector menu that shows what Lumen
Core answers to `info`. It builds and tests like every module here:

```sh
./gradlew :template:assemble :template:check :template:mutants
```

## Make your own module from it

1. Copy this folder to `apps/modules/<id>` (`<id>`: lower case words with `-`, e.g. `scene-light`).
2. In `app.layers`: `app LumenModule<Name>` and `top apps/modules/<id>`.
3. In `AndroidManifest.xml`: `package="org.lumen.module.<id without dashes>"`, keep the `org.lumen.permission.CORE`
   permission and the `org.lumen.core` provider query; every activity the menu opens keeps
   `android:permission="org.lumen.permission.MODULE_HOST"`.
4. Move the Java sources to `src/org/lumen/module/<id without dashes>/` and change their `package` line.
5. Rename the strings (`example_*`) to your own prefix in `res/values` and `res/values-ru`, and in
   `assets/lumen_module/rows.tsv`.
6. Put the module's logic in plain Java classes like `Info.java` and test them in `test/java` (JUnit 5). What needs Android,
   a screen or a service, is tested in `test/robolectric`, with the texts and the manifest of the finished package and a Lumen
   Core that the test plays. Give every rule a line in `test/faults.txt`, which breaks it and asks whether a test sees it.
7. `./gradlew checkModules` names what the menu or the Store would refuse. `./gradlew checkLumenOs -Pupdate` writes into
   `checks/places.txt` where your rows stand on every model.
8. Add `store/art.png` with its drawing `store/art.svg` (the picture in the Store) and `store/about.json` (its text on the
   website) when the module is ready for the Store.

What a module may ask Core for, level by level: `docs/architecture/LUMEN_CORE_API.md`. The row format:
`apps/core/lumen-module-api/src/org/lumen/moduleapi/ModuleRows.java`. The whole flow: `CONTRIBUTING.md`.
