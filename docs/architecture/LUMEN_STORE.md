# Lumen Store, for the author of a module

An image of Lumen OS is the system of the projector with Lumen Core and Lumen Store. Everything that Lumen adds beyond that is a module, and the Store installs, renews and removes it. So a module has its own versions, and a new one needs no new image. Lumen Core renews itself in the same way.

## Who does what

| part | where its code is | what it does |
|---|---|---|
| Lumen Core | `apps/core/lumen-core` in the projector app of every image | answers the modules through the provider `org.lumen.core`, owns the hardware, keeps the limits, puts back what a module has changed. See [LUMEN_CORE_API.md](LUMEN_CORE_API.md) |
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

`https://api.lumen-os.net/store/v4/catalog.json` with its signature `catalog.json.sig`. It has a `serial` that only grows, and one entry for each module:

| key | what |
|---|---|
| `id`, `package`, `name`, `summary`, `developer` | who it is, in English at least. You can be the developer |
| `category`, `icon` | the tab of the Store (`picture`, `sound`, `3d`, `control`, `system`, `other`) and the sign on the tile |
| `level` | `optional` for a module that everybody sees, `tester` or `developer` for one that only named projectors see |
| `builds` | the versions, each with `version_code`, `version_name`, `url`, `sha256`, `size` and `signer` |

A build also says for whom it is: `models`, the oldest Lumen OS (`min_os`) and the oldest level of Lumen Core (`min_core`). `changes` is what is new in it, `rows` a copy of the module's `rows.tsv`, so that the Store shows the row before the module is there, and `art` its picture.

The Store reads the catalog strictly: one unknown key or one wrong value, and it keeps the one that it has.

## The page of a module

- `store/art.png` is a picture of what the module does, 1152 x 384 and at most 256 KiB, made from `store/art.svg`. It has no words, so that it serves every language. The code of a signal, such as 3D or HDR, is allowed. It is not in the package, the Store fetches it by the catalog.
- `store/about.json` is for the card on [lumen-os.net](https://lumen-os.net/en/store/): a `tagline` and two to six `features`, in English and Russian, plain text.
- The Store shows the version, what is new and the SHA-256 of the package before the user presses Install or Update. Nothing installs by itself. Once a day the Store looks whether there is something new.

## A module that needs a newer Lumen Core

Its build names the level in `min_core`. If the Core of a projector is older and the catalog has a newer one, the page of the module says so and offers the update of Core first. It takes effect with the next restart. If the new Core does not start well, the system takes the one of the image back by itself.

If there is no such Core yet, the module waits: first Core gets the new level in lumen-os, then the Store brings that Core, and then the module can ask for it. A Core never loses a name that a published module uses.

## From a merged change to the projectors

1. Build the package from the merged commit: `./gradlew :<id>:assemble`. The same commit gives the same bytes, so the result can be compared with the package of the check on GitHub.
2. Sign it with the module key, on the computer for signing.
3. Add the version to the catalog with its models, `min_os`, `min_core` and what is new, and raise `serial`.
4. Sign the catalog and put both on the server of the Store.

The owner does this by hand today. A step that starts it by itself after a merge does not exist yet.
