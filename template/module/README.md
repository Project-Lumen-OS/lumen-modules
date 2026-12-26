# Example module (template)

What `./gradlew newModule -Pid=scene-light "-Pname=Scene light"` makes a new module of. [docs/NEW_MODULE.md](../../docs/NEW_MODULE.md) goes on from there.

It is a working module with both kinds of rows, in the section Developer of the menu: a screen with what Lumen Core says of itself (`ExampleActivity`, `Info`), and a switch whose service says under its row which signal the projector shows (`ExampleService`, `SignalLine`). It builds and is tested with all the others, so it is always right:

```sh
./gradlew :template:assemble :template:check :template:mutants
```

Every name in it that has `example` gets the name of the new module. So the word stands here only where it is one.
