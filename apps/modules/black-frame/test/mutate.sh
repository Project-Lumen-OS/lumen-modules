#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Turn off light on black frames, mutation check: every rule of what the user can choose (how black a frame has to be, the
# speed, the defaults, that a choice reaches the running module) is broken one at a time in a scratch tree; test/run.sh must
# go red for each (killed). A mutant whose text is gone counts as BROKEN.
#   sh apps/modules/black-frame/test/mutate.sh          (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/bf_mut.XXXXXX") || exit 2
: "${W:?}"
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
copy() {
  rm -rf "$W/g"
  mkdir -p "$W/g/apps/modules" "$W/g/apps/core"
  cp -R "$HERE" "$W/g/apps/modules/black-frame"
  for m in lumen-core lumen-light-rules lumen-module-api lumen-netapi; do cp -R "$G/apps/core/$m" "$W/g/apps/core/$m"; done
}
mut() {
  if [ -n "${MUT_ONLY:-}" ] && ! printf '%s\n' "$1" | grep -Eq "$MUT_ONLY"; then return; fi
  copy
  python3 - "$W/g/apps/modules/black-frame/$2" "$3" "$4" <<'PY' || { echo "BROKEN mutant $1 (text not found)"; SURVIVED=$((SURVIVED + 1)); return; }
import sys
p, old, new = sys.argv[1:4]
s = open(p, encoding="utf-8").read()
if s.count(old) != 1:
    sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
  if sh "$W/g/apps/modules/black-frame/test/run.sh" > "$W/log" 2>&1; then
    echo "SURVIVED $1"; SURVIVED=$((SURVIVED + 1))
  else
    echo "killed   $1   $(grep -m1 '^FAIL\|error:' "$W/log" | cut -c1-110)"; KILLED=$((KILLED + 1))
  fi
}
copy
if sh "$W/g/apps/modules/black-frame/test/run.sh" > "$W/log" 2>&1; then echo "ok       unmutated"; else echo "FAIL unmutated"; tail -5 "$W/log"; exit 1; fi
C=src/org/lumen/module/blackframe/Choice.java
B=src/org/lumen/module/blackframe/CoreBlackFrame.java
R=assets/lumen_module/rows.tsv
mut dark_room_is_black "$C" 'level true_black 4 12 2000' 'level true_black 7 12 2000'
mut dim_lamp_is_black "$C" 'level true_black 4 12 2000' 'level true_black 4 25 12000'
mut faint_logo_is_black "$C" 'level true_black 4 12 2000' 'level true_black 4 15 4000'
mut grain_is_a_picture "$C" 'level true_black 4 12 2000' 'level true_black 4 12 500'
mut one_bright_noise_pixel_is_a_picture "$C" 'level true_black 4 12 2000' 'level true_black 4 8 2000'
mut true_black_not_chosen "$C" ', "preset true_black"' ''
mut near_as_dark "$C" 'level near_black 8 32 2000' 'level near_black 16 64 2000'
mut near_as_black "$C" 'level near_black 8 32 2000' 'level near_black 4 32 2000'
mut near_without_noise "$C" 'level near_black 8 32 2000' 'level near_black 8 10 2000'
mut dark_as_near "$C" '"preset video_black"' '"preset balanced"'
mut unknown_is_eager "$C" 'LEVELS.get("black")' 'LEVELS.get("dark")'
mut instant_waits "$C" '"frames 2", ' ''
mut instant_at_one_frame "$C" '"frames 2", ' '"frames 1", '
mut instant_fades_out "$C" ', "fade_out_ms 0"' ''
mut level_not_heard "$C" 'value.startsWith(ModuleRows.Row.key(pkg, LEVEL) + "=")' 'false'
mut speed_not_heard "$C" 'value.startsWith(ModuleRows.Row.key(pkg, SPEED) + "=")' 'false'
mut every_event_heard "$C" 'CoreProtocol.EV_FEATURE.equals(name) && ' 'true && '
mut row_never_read "$B" 'return v instanceof String ? (String) v : null;' 'return null;'
mut eager_by_default "$R" 'default	black_frame_level	black' 'default	black_frame_level	dark'
mut instant_by_default "$R" 'default	black_frame_speed	fade' 'default	black_frame_speed	instant'
echo "mutate: $KILLED killed, $SURVIVED survived"
[ "$SURVIVED" -eq 0 ]
