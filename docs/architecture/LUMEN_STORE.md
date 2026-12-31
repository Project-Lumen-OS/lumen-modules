# Lumen Store, for the author of a module

An image of Lumen OS is the system of the projector with Lumen Core and Lumen Store. Everything that Lumen adds beyond that is a module, and the Store installs, renews and removes it. So a module has its own versions, and a new one needs no new image. Lumen Core renews itself in the same way.

## Who does what

| part | where its code is | what it does |
|---|---|---|
| Lumen Core | `apps/core/lumen-core` in the projector app of every image | answers the modules through the provider `org.lumen.core`, owns the hardware, keeps the limits, puts back what a module has changed. See [LUMEN_CORE_API.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/architecture/LUMEN_CORE_API.md) |
| the menu | `apps/core/lumen-menu` in lumen-os | shows the rows of the installed modules among its own, on the quick menu and on keys of the remote |
| Lumen Store | `apps/store` in lumen-os | reads the signed catalog, shows what fits this projector, checks and installs it |
| a module | `apps/modules/<id>` here | a plain Android app: its rows, its rule, perhaps a screen |

## The rows of a module

The menu has no row of an add-on. A module brings its own in `assets/lumen_module/rows.tsv` (the grammar is in `ModuleRows` of lumen-module-api):

- `row SECTION ID KIND TITLE ...` puts a row at the end of a section (`picture`, `sound`, `general`, `developer`). The kind is `toggle`, `choice` with `TOKEN=LABEL`, `slider` with `MIN MAX [STEP]`, or `screen` with the activity that it opens. Titles and labels are names of texts of the module.
- `summary ID TEXT` is the line below the row, `default ID VALUE` its value at first (without it off, the first token or MIN).
- `pin ID quick keys` allows the user to put the row on the quick menu or on a key of the remote.
- `run ID` lets the module run while this row is on. Core binds its service for `org.lumen.module.action.RUN`, which `org.lumen.permission.MODULE_HOST` guards, while the row is on and Android is awake.

`assets/lumen_module/places.tsv` says where a row stands instead of the end of its section: `beside ID ANCHOR [ANCHOR ...]`. An anchor is the key of a row of the projector, such as `picture.dynamic_black`. The first one that this model shows counts. If it shows none, the row is at the end of its section. A mistake in this file costs only the place. [checks/places.txt](../../checks/places.txt) has the place of each row on each model.

Core keeps the values of the rows. A module reads them with `rows.value` and hears of a change with the event `feature`. When a module is replaced, its values stay. When it is removed, its rows, its values, its places on the quick menu and its keys are gone.

## Trust

- A module is a package that is signed with the Lumen module key. SHA-256 of its certificate: `69314f6e631a3746f160b9c38f9dd975e640e0396571b0e9616f78ef2370cecc`. Core gives its permission to this key and asks for it again at every call.
- The network control (`netapi`) steers the projector as the remote does. Core allows that only to an app with the key of the image, so it has one build for each such key.
- The catalog is signed with the module key as well. The Store takes nothing that is not in it, and nothing from a USB stick or another address.
- The keys are on a computer that is only for signing. They are not in a repository, not in the checks of GitHub and not on a server.

## The catalog

`https://api.lumen-os.net/store/v4/catalog.json` with its signature `catalog.json.sig`. It has a `serial` that only grows, and one entry for each module. Older Stores read `store/v3`, which has the same modules. Nobody writes an entry by hand: `./gradlew storeDraft` makes both catalogs out of the live ones and the folders of the modules.

| in the catalog | where it comes from |
|---|---|
| `id`, `package`, `version_code`, `version_name` | the folder of the module and its manifest |
| `name`, `summary`, `category`, `icon`, `level`, `developer` | `store/entry.json`. `level` is `optional` for a module that everybody sees, `tester` or `developer` for one that only named projectors see |
| `models` | `store/entry.json`: codes, or the name of a Lumen Core recipe for all of its models |
| `min_core`, the oldest level of Lumen Core | the finished classes. Each operation that they ask for has its level in `apps/core/lumen-module-api/levels.tsv` of lumen-os. Only a repair in Core that the calls do not show is written down, with its reason: `core` in `store/entry.json`. An operation that the module gets along without on an older Core asks for no level: `without` there names it, and what the module does then |
| `min_os`, the oldest Lumen OS | the releases. It is the first image of the model whose own Core has that level, or that gets such a Core from the Store. `./gradlew :release:storeImages` of lumen-os makes the table of the images out of the release tags, and says of Core itself which image can take it |
| `changes` | the table `## What the Store says about VERSION` in `CHANGELOG.md` |
| `rows`, `sha256`, `size`, `signer` | the package |
| `art` | `store/art.png` |

A version of before stays in the catalog for the images whose own Core is too old for the new one, so nobody loses what he can have. The same holds for Lumen Core itself: an image that cannot take the new one keeps the one before.

The Store reads the catalog strictly: one unknown key or one wrong value, and it keeps the one that it has. So `storeDraft` gives both files to the classes of the Store itself, and writes down what each image would show (`build/store/OFFERS.tsv`).

## The page of a module

- `store/art.png` is a picture of what the module does, 1152 x 384 and at most 256 KiB, made from `store/art.svg`. It has no words, so that it serves every language. The code of a signal, such as 3D or HDR, is allowed. It is not in the package, the Store fetches it by the catalog.
- `store/about.json` is for the card on [lumen-os.net](https://lumen-os.net/en/store/): a `tagline` and two to six `features`, in English and Russian, plain text.
- The Store shows the version, what is new and the SHA-256 of the package before the user presses Install or Update. Nothing installs by itself. Once a day the Store looks whether there is something new.

## A module that needs a newer Lumen Core

Its build names the level in `min_core`. If the Core of a projector is older and the catalog has a newer one, the page of the module says so and offers the update of Core first. It takes effect with the next restart. If the new Core does not start well, the system takes the one of the image back by itself.

If there is no such Core yet, the module waits: first Core gets the new level in lumen-os, then the Store brings that Core, and then the module can ask for it. A module that is as good as before without the new operation does not wait: it names it in `without`, asks for it, and takes the answer `unknown_op` for a no. A Core never loses a name that a published module uses: `apps/core/lumen-module-api/published.tsv` of lumen-os has the words of every published package, and the tests of Core ask for each.

## From a merged change to the projectors

The owner presses one button, `release` of lumen-os with the kind `store` ([CI.md](https://github.com/Project-Lumen-OS/lumen-os/blob/main/docs/CI.md#the-store)): which entries go out, and to which projectors. That is his approval, and nobody signs or uploads anything by hand.

1. The merged commit of this repository stands in `tools/release/store.toml` of lumen-os, with the name of the module. The button takes nothing else.
2. A computer of the project builds the packages here, and `./gradlew :<id>:assemble storeDraft` makes the next catalogs out of the live ones. `-Pmodels` names the projectors of the button: every other one keeps its rows as they are, and it stops if one of them could not have the module now. `-Pcore` brings a new Lumen Core for them, which comes only into `store/v4`. `CHANGES.md` says what is different, `OFFERS.tsv` what each image is offered.
3. The computer with the keys signs the packages, and then the catalogs with their sums. It reads the catalogs that are live by itself, and refuses one that has lost an entry or has changed one that nobody has named.
4. The packages and the signed catalogs go on the release `store` of lumen-os. The server of the Store looks there every few minutes, checks the signature, the serial and each package, and takes the catalogs last.
5. The rows for `apps/core/lumen-module-api/published.tsv` come into lumen-os with the pull request that the button prepares. From then on no change of Core there can take away what these packages ask for.

**The way back** is the same button with the version `back`: the entries are for these projectors as they were before their present version, in catalogs with a higher serial. Whoever has installed the module or Core keeps it, because Android takes no older one.

To see the next catalogs without the button: `./gradlew :release:storeImages -Pto=/tmp/images.tsv` in lumen-os (it needs the release tags, `git fetch --tags`), and here `./gradlew assemble storeDraft -Pimages=/tmp/images.tsv -PlumenOs=<that checkout>`. Nothing is signed and nothing is sent.

No key is in this repository or on GitHub.
