#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# CEC tools, mutation check: only a valid frame, sent on purpose, reaches Core. Each rule is broken once in a copy of the module, and
# test/run.sh must go red (killed). A mutant whose text is gone counts as survived.
#   sh apps/modules/cec-tools/test/mutate.sh            (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
GSI=$(cd "$HERE/../../.." && pwd)
export GSI
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/cec_tools_mut.XXXXXX") || exit 2
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
# mut NAME FILE OLD NEW
mut() {
  if [ -n "${MUT_ONLY:-}" ] && ! printf '%s\n' "$1" | grep -Eq "$MUT_ONLY"; then return; fi
  rm -rf "$W/m" && cp -R "$HERE" "$W/m"
  python3 - "$W/m/$2" "$3" "$4" <<'PY' || { echo "BROKEN mutant $1 (text not found)"; SURVIVED=$((SURVIVED + 1)); return; }
import sys
p, old, new = sys.argv[1:4]
s = open(p, encoding="utf-8").read()
if old not in s:
    sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
  if sh "$W/m/test/run.sh" > "$W/log" 2>&1; then
    echo "SURVIVED $1"; SURVIVED=$((SURVIVED + 1))
  else
    echo "killed   $1   $(grep -m1 '^FAIL' "$W/log" | cut -c1-110)"; KILLED=$((KILLED + 1))
  fi
}
rm -rf "$W/m" && cp -R "$HERE" "$W/m"
if sh "$W/m/test/run.sh" > "$W/log" 2>&1; then echo "ok       unmutated"; else echo "FAIL unmutated"; tail -5 "$W/log"; exit 1; fi
mut cec_byte_256 src/org/lumen/module/cectools/CecApi.java "            if (b > 255) return null;" ""
mut cec_frame_17 src/org/lumen/module/cectools/CecApi.java "if (l.isEmpty() || l.size() > 16) return null;" "if (l.isEmpty()) return null;"
mut cec_string_bytes src/org/lumen/module/cectools/CecApi.java "            if (!(v instanceof Json.Num)) return null;" "            if (v == null) return null;"
mut cec_send_by_get src/org/lumen/module/cectools/CecApi.java "                if (!\"POST\".equals(r.method)) return WebAccess.error(405, \"method_not_allowed\", \"POST {" "                if (false) return WebAccess.error(405, \"method_not_allowed\", \"POST {"
echo "cec-tools mutants: $KILLED killed, $SURVIVED survived"
[ "$SURVIVED" -eq 0 ]
