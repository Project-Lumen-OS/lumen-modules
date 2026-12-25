#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Dynamic laser, mutation check: every rule of the module's own side (a change that waits for its turn, the reason why the
# light stays, how long one has to hold, its line under the row) is broken one at a time in a scratch tree; test/run.sh must
# go red for each (killed). A mutant whose text is gone counts as BROKEN.
#   sh apps/modules/dynamic-light/test/mutate.sh          (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/dl_mut.XXXXXX") || exit 2
: "${W:?}"
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
copy() {
  rm -rf "$W/g"
  mkdir -p "$W/g/apps/modules" "$W/g/apps/core"
  cp -R "$HERE" "$W/g/apps/modules/dynamic-light"
  for m in lumen-core lumen-light-rules lumen-module-api lumen-netapi; do cp -R "$G/apps/core/$m" "$W/g/apps/core/$m"; done
}
mut() {
  if [ -n "${MUT_ONLY:-}" ] && ! printf '%s\n' "$1" | grep -Eq "$MUT_ONLY"; then return; fi
  copy
  python3 - "$W/g/apps/modules/dynamic-light/src/org/lumen/module/dynamiclight/$2" "$3" "$4" <<'PY' || { echo "BROKEN mutant $1 (text not found)"; SURVIVED=$((SURVIVED + 1)); return; }
import sys
p, old, new = sys.argv[1:4]
s = open(p, encoding="utf-8").read()
if s.count(old) != 1:
    sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
  if sh "$W/g/apps/modules/dynamic-light/test/run.sh" > "$W/log" 2>&1; then
    echo "SURVIVED $1"; SURVIVED=$((SURVIVED + 1))
  else
    echo "killed   $1   $(grep -m1 '^FAIL\|error:' "$W/log" | cut -c1-110)"; KILLED=$((KILLED + 1))
  fi
}
copy
if sh "$W/g/apps/modules/dynamic-light/test/run.sh" > "$W/log" 2>&1; then echo "ok       unmutated"; else echo "FAIL unmutated"; tail -5 "$W/log"; exit 1; fi
C=CoreDynamicLight.java
S=Status.java
mut too_soon_is_a_failure "$C" 'k < TURNS' 'k < 0'
mut busy_not_told "$C" 'busy ? Status.Why.BUSY' 'busy ? Status.Why.WORKS'
mut refusal_not_told "$C" ': Status.Why.REFUSED);' ': Status.Why.WORKS);'
mut pause_not_told "$C" 'status.paused(paused);' ''
mut frames_not_told "$C" 'status.frame(came);' ''
mut user_light_not_told "$C" 'status.user(user);' ''
mut line_never_taken_away "$C" '(text == null ? ".remove" : ".put")' '".put"'
mut a_moment_counts "$S" 'HOLD_MS = 3000L' 'HOLD_MS = 0L'
mut works_again_waits_too "$S" 'if (seen == Why.WORKS || ms - seenAt >= HOLD_MS)' 'if (ms - seenAt >= HOLD_MS)'
mut asked_in_every_look "$S" 'if (ms - askedAt >= ASK_MS) {' 'if (true) {'
mut asked_once_for_good "$S" 'askedAt = Long.MIN_VALUE / 2;                          // the next' 'askedAt = Long.MAX_VALUE / 2;                          // the next'
mut only_hdr10_is_hdr "$S" 'KEY_HDR_TYPE, 0) > 0' 'KEY_HDR_TYPE, 0) == 1'
mut game_is_dble "$S" 'if (CorePort.b(s, CoreProtocol.KEY_GAME)) return Why.GAME;' ''
mut stereo_is_dble "$S" '? Why.STEREO : Why.DBLE' '? Why.DBLE : Why.DBLE'
mut lowest_not_told "$S" 'user == 0 ? Why.LOWEST : Why.WORKS' 'Why.WORKS'
mut no_light_not_told "$S" 'names.contains(CoreProtocol.CAP_LIGHT) && ' ''
mut no_frames_cap_not_told "$S" ' && names.contains(CoreProtocol.CAP_FRAMES)' ''
echo "mutate: $KILLED killed, $SURVIVED survived"
[ "$SURVIVED" -eq 0 ]
