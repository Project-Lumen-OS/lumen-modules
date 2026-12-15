# Lumen Core API reference (generated)

Generated from `apps/core/lumen-module-api/src/org/lumen/moduleapi/CoreProtocol.java` and the `caps` answer of
Core's own capabilities by `apps/core/lumen-core/test/java/org/lumen/core/CoreApiTest.java`; do not edit by
hand. The design and the family capabilities: `docs/architecture/LUMEN_CORE_API.md`.

API level 7, oldest level answered 1.

## Operations

| constant | value |
|---|---|
| `OP_CAPS` | `caps` |
| `OP_FEATURES` | `features` |
| `OP_INFO` | `info` |
| `OP_OPEN` | `open` |
| `OP_READ` | `read` |
| `OP_RUN` | `run` |
| `OP_SET` | `set` |

## Capabilities

| constant | value |
|---|---|
| `CAP_CONTROL` | `control` |
| `CAP_DBLE` | `dble` |
| `CAP_EVENTS` | `events` |
| `CAP_FRAMES` | `frames` |
| `CAP_HDMI_AUDIO` | `hdmi_audio` |
| `CAP_KMOD` | `kmod` |
| `CAP_LIGHT` | `light` |
| `CAP_ROWS` | `rows` |
| `CAP_SENSORS` | `sensors` |
| `CAP_SESSION` | `session` |
| `CAP_SETTINGS` | `settings` |
| `CAP_SIGNAL` | `signal` |
| `CAP_STEREO` | `stereo` |

## Events

| constant | value |
|---|---|
| `EV_FEATURE` | `feature` |
| `EV_LIGHT_BACK` | `light_back` |
| `EV_PICTURE_MODE` | `picture_mode` |
| `EV_SCREEN` | `screen` |
| `EV_SIGNAL` | `signal` |
| `EV_SOURCE` | `source` |
| `EV_STEREO` | `stereo` |

## Keys

| constant | value |
|---|---|
| `KEY_AFTER` | `after` |
| `KEY_ALLOWANCE` | `allowance` |
| `KEY_API_MIN` | `api_min` |
| `KEY_API` | `api` |
| `KEY_AREA` | `area` |
| `KEY_BAR` | `bar` |
| `KEY_BLACK` | `black` |
| `KEY_BOTTOM` | `bottom` |
| `KEY_BUSY` | `busy` |
| `KEY_CAPABILITIES` | `capabilities` |
| `KEY_CHANNELS` | `channels` |
| `KEY_CLAMPED` | `clamped` |
| `KEY_CURRENT` | `current` |
| `KEY_DBLE_LEVEL` | `dble_level` |
| `KEY_DEVICE` | `device` |
| `KEY_EARC` | `earc` |
| `KEY_ERROR` | `error` |
| `KEY_EVENT_SEQ` | `event_seq` |
| `KEY_FRAME_SEQ` | `seq` |
| `KEY_HEIGHT` | `height` |
| `KEY_HELD` | `held` |
| `KEY_HIGH` | `high` |
| `KEY_HIST` | `hist` |
| `KEY_HUB_API` | `hub_api` |
| `KEY_IDS` | `ids` |
| `KEY_ID` | `id` |
| `KEY_INTERLACED` | `interlaced` |
| `KEY_KEYS` | `keys` |
| `KEY_KEY` | `key` |
| `KEY_KINDS` | `kinds` |
| `KEY_LEVEL` | `level` |
| `KEY_LIMITED` | `limited` |
| `KEY_LIMITS` | `limits` |
| `KEY_LIT` | `lit` |
| `KEY_LUMEN_CODE` | `lumen_code` |
| `KEY_LUMEN` | `lumen` |
| `KEY_MAX` | `max` |
| `KEY_MEAN` | `mean` |
| `KEY_MIN` | `min` |
| `KEY_MODEL` | `model` |
| `KEY_MOVING` | `moving` |
| `KEY_NAMES` | `names` |
| `KEY_NAME` | `name` |
| `KEY_NOISE_MAX` | `noise_max` |
| `KEY_OK` | `ok` |
| `KEY_ON` | `on` |
| `KEY_OPTIONS` | `options` |
| `KEY_OWNER` | `owner` |
| `KEY_PAUSED` | `paused` |
| `KEY_PEAK` | `peak` |
| `KEY_PERMILLE` | `permille` |
| `KEY_PIXELS` | `pixels` |
| `KEY_PORTS` | `ports` |
| `KEY_PORT` | `port` |
| `KEY_PROFILE` | `profile` |
| `KEY_REASONS` | `reasons` |
| `KEY_REASON` | `reason` |
| `KEY_REFUSED` | `refused` |
| `KEY_ROUTE` | `route` |
| `KEY_SEQS` | `seqs` |
| `KEY_SEQ` | `seq` |
| `KEY_SERIAL_SHA256` | `serial_sha256` |
| `KEY_SINCE` | `since` |
| `KEY_SLOTS` | `slots` |
| `KEY_SLOT` | `slot` |
| `KEY_STATES` | `states` |
| `KEY_STEPS` | `steps` |
| `KEY_STRUCTURE` | `structure` |
| `KEY_SUBTITLE` | `subtitle` |
| `KEY_TOKEN` | `token` |
| `KEY_TOP` | `top` |
| `KEY_USER_OFF` | `user_off` |
| `KEY_USER` | `user` |
| `KEY_VALUES` | `values` |
| `KEY_VALUE` | `value` |
| `KEY_VERBS` | `verbs` |
| `KEY_WHITE` | `white` |
| `KEY_WIDTH` | `width` |

## Errors

| constant | value |
|---|---|
| `ERR_BAD_ARGS` | `bad_args` |
| `ERR_DENIED` | `denied` |
| `ERR_FAILED` | `failed` |
| `ERR_LIMIT` | `limit` |
| `ERR_NOT_READY` | `not_ready` |
| `ERR_REFUSED` | `refused` |
| `ERR_TIMEOUT` | `timeout` |
| `ERR_UNKNOWN_OP` | `unknown_op` |

## Module side

| constant | value |
|---|---|
| `ACTION_RUN` | `org.lumen.module.action.RUN` |
| `AUTHORITY` | `org.lumen.core` |
| `HOST_PERMISSION` | `org.lumen.permission.MODULE_HOST` |
| `PERMISSION` | `org.lumen.permission.CORE` |
| `ROWS_ASSET` | `lumen_module/rows.tsv` |

## Core's own capabilities (every model)

| capability | verbs | limits |
|---|---|---|
| `control` | `key, volume, volume_set, awake, standby, picture_off, picture_off_set, inputs, input, input_set, autofocus, notice, lens_memory, lens_busy, lens_motors, lens_step, lens_recall` | `-` |
| `events` | `poll` | `keep=64;names=screen,source,feature,picture_mode,signal,light_back,stereo` |
| `light` | `info, user, dim, back, off, on, state` | `ceiling=user;floor=0;full=1000;lease_ms=1500;off_ms=40;write_ms=80` |
| `rows` | `value, set` | `-` |
| `session` | `open, close` | `per_module=1;token=binder` |
| `settings` | `get, put, remove, all` | `max_key=64;max_keys=64;max_value=4096` |
