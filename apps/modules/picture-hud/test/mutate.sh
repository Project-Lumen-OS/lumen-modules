#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Picture HUD, mutation check: every rule of the module (the words of the line, the pace, how long the numbers stay, the
# menu, protected video, the stuck capture, an older Lumen Core, its row) is broken one at a time in a scratch tree;
# test/run.sh must go red for each (killed). A mutant whose text is gone counts as BROKEN.
#   sh apps/modules/picture-hud/test/mutate.sh            (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/hud_mut.XXXXXX") || exit 2
: "${W:?}"
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
copy() {
  rm -rf "$W/g"
  mkdir -p "$W/g/apps/modules" "$W/g/apps/core/lumen-core" "$W/g/apps/core/lumen-module-api" \
    "$W/g/apps/core/lumen-netapi/src/org/lumen/netapi"
  cp -R "$HERE" "$W/g/apps/modules/picture-hud"
  cp -R "$G/apps/core/lumen-core/src" "$W/g/apps/core/lumen-core/src"
  cp -R "$G/apps/core/lumen-module-api/src" "$W/g/apps/core/lumen-module-api/src"
  cp "$G/apps/core/lumen-netapi/src/org/lumen/netapi/Projector.java" "$W/g/apps/core/lumen-netapi/src/org/lumen/netapi/"
}
mut() {
  if [ -n "${MUT_ONLY:-}" ] && ! printf '%s\n' "$1" | grep -Eq "$MUT_ONLY"; then return; fi
  copy
  python3 - "$W/g/apps/modules/picture-hud/$2" "$3" "$4" <<'PY' || { echo "BROKEN mutant $1 (text not found)"; SURVIVED=$((SURVIVED + 1)); return; }
import sys
p, old, new = sys.argv[1:4]
s = open(p, encoding="utf-8").read()
if s.count(old) != 1:
    sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
  if sh "$W/g/apps/modules/picture-hud/test/run.sh" > "$W/log" 2>&1; then
    echo "SURVIVED $1"; SURVIVED=$((SURVIVED + 1))
  else
    echo "killed   $1   $(grep -m1 '^FAIL\|error:' "$W/log" | cut -c1-110)"; KILLED=$((KILLED + 1))
  fi
}
copy
if sh "$W/g/apps/modules/picture-hud/test/run.sh" > "$W/log" 2>&1; then echo "ok       unmutated"; else echo "FAIL unmutated"; tail -5 "$W/log"; exit 1; fi
T=src/org/lumen/module/picturehud/HudLine.java
L=src/org/lumen/module/picturehud/HudLoop.java
R=assets/lumen_module/rows.tsv
# the words
mut unread_level_shown "$T" 'aplPermille < 0 ? null' 'aplPermille < -1 ? null'
mut black_level_left_out "$T" 'aplPermille < 0 ? null' 'aplPermille <= 0 ? null'
mut p995_as_a_code "$T" 'Math.round(p995 * 100.0 / 255)' 'p995'
mut light_off_left_out "$T" 'light >= 0 && full > 0' 'light > 0 && full > 0'
mut light_without_a_scale "$T" 'light >= 0 && full > 0' 'light >= 0'
mut one_number_missing_drops_both "$T" 'if (apl == null) return p;' 'if (apl == null) return null;'
mut dolby_vision_unnamed "$T" 'case 2: return "DV";' ''
mut unread_signal_is_sdr "$T" 'if (hdrType == null) return null;' 'if (hdrType == null) return "SDR";'
# the pace and what is read
mut every_frame_twice "$L" 'a.put(CoreProtocol.KEY_AFTER, seq);' 'a.put(CoreProtocol.KEY_AFTER, seq - 1);'
mut no_wait_for_the_frame "$L" 'a.put(CoreProtocol.KEY_WAIT_MS, CoreProtocol.FEED_WAIT_MS);' 'a.put(CoreProtocol.KEY_WAIT_MS, 0);'
mut planes_asked_for "$L" 'new String[] {CoreProtocol.FEED_STATS}' 'new String[] {CoreProtocol.FEED_STATS, CoreProtocol.FEED_LUMA}'
mut signal_at_every_step "$L" 'if (began - signalAt >= SIGNAL_MS) signal(began);' 'signal(began);'
mut signal_only_once "$L" '        signalAt = now;' '        signalAt = Long.MAX_VALUE / 2;'
mut no_pace "$L" 'return Math.max(0, began + (feed ? PACE_MS : SIGNAL_MS) - now);' 'return 0;'
mut lags_behind_the_frame "$L" 'CoreProtocol.CARD_RATE_MS - 20' 'CoreProtocol.CARD_RATE_MS'
mut fast_without_a_capture "$L" '(feed ? PACE_MS : SIGNAL_MS)' 'PACE_MS'
mut slow_with_a_capture "$L" '(feed ? PACE_MS : SIGNAL_MS)' 'SIGNAL_MS'
mut feed_asked_everywhere "$L" 'feed = has(caps, CoreProtocol.CAP_FRAMES, CoreProtocol.FRAMES_FEED);' 'feed = true;'
mut light_never_taken "$L" 'light = CorePort.i(r, CoreProtocol.KEY_LIGHT, -1);' ''
# how long the numbers stay
mut numbers_gone_with_one_late_frame "$L" 'if (now - feedAt > FRESH_MS) apl = p995 = -1;' 'apl = p995 = -1;'
mut numbers_never_go "$L" 'if (now - feedAt > FRESH_MS) apl = p995 = -1;' ''
mut numbers_gone_after_a_menu "$L" 'if (was) feedAt = aliveAt = now;' 'if (was) aliveAt = now;'
# a menu
mut reads_under_a_menu "$L" 'if (!hidden) {' 'if (true) {'
mut capture_kept_under_a_menu "$L" '        if (hidden) {
            closeFeed();' '        if (hidden) {'
mut never_hears_of_the_menu "$L" 'hidden = !CorePort.b(r, CoreProtocol.KEY_SHOWN);' 'hidden = false;'
mut silent_under_a_menu "$L" 'return HIDDEN_MS;' 'return 60_000;'
mut busy_under_a_menu "$L" 'return HIDDEN_MS;' 'return 0;'
# the capture
mut protected_video_opened_anew "$L" 'if (CoreProtocol.WHY_SECURE.equals(r.get(CoreProtocol.KEY_REFUSED))) aliveAt = now;' ''
mut stuck_capture_kept "$L" 'if (now - aliveAt > STUCK_MS) {' 'if (false) {'
mut stuck_capture_asked_at_once "$L" 'closedAt = aliveAt = now;' 'aliveAt = now;'
mut stuck_again_at_every_step "$L" 'closedAt = aliveAt = now;' 'closedAt = now;'
mut stopped_capture_never_asked_again "$L" 'began - closedAt >= REOPEN_MS' 'closedAt < 0'
# Core
mut line_given_to_an_older_core "$L" 'if (!has(caps, CoreProtocol.CAP_HUD, CoreProtocol.HUD_LINE)) return STOP;' ''
mut gives_up_while_core_starts "$L" 'if (!CorePort.ok(caps)) return RETRY_MS;' 'if (!CorePort.ok(caps)) return STOP;'
mut refusal_ignored "$L" '!CorePort.ok(r) || CorePort.b(r, CoreProtocol.KEY_REFUSED)' '!CorePort.ok(r)'
mut capture_kept_when_refused "$L" 'another module has the line
            closeFeed();' 'another module has the line'
# the row
mut on_by_default "$R" 'default	picture_hud	off' 'default	picture_hud	on'
mut not_for_the_quick_menu "$R" 'pin	picture_hud	quick	keys' 'pin	picture_hud	keys'
mut never_runs "$R" 'run	picture_hud' ''
mut another_row_than_core_hands_over_to "$R" 'row	picture	picture_hud	toggle	picture_hud_row
default	picture_hud	off
pin	picture_hud	quick	keys
run	picture_hud' 'row	picture	hud	toggle	picture_hud_row
default	hud	off
pin	hud	quick	keys
run	hud'
echo "mutate: $KILLED killed, $SURVIVED survived"
[ "$SURVIVED" -eq 0 ]
