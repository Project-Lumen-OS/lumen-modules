#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# EDID info, mutation check: the page never writes, no method but GET reaches Core. Each rule is broken once in a copy of the module, and
# test/run.sh must go red (killed). A mutant whose text is gone counts as survived.
#   sh apps/modules/edid-info/test/mutate.sh            (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
GSI=$(cd "$HERE/../../.." && pwd)
export GSI
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/edid_info_mut.XXXXXX") || exit 2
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
mut edid_put_reaches_core src/org/lumen/module/edidinfo/EdidApi.java "        if (!\"GET\".equals(r.method)) {" "        if (\"PATCH\".equals(r.method)) {"
mut edid_page_saves assets/web/js/lumen-edid.js "    if (method !== 'GET') {" "    if (method === 'X') {"
echo "edid-info mutants: $KILLED killed, $SURVIVED survived"
[ "$SURVIVED" -eq 0 ]
