#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Mutation check of the example module (template/module): every rule its host test pins is broken one at a time in a
# scratch copy; test/run.sh must go red for each (killed). A mutant whose text is gone counts as survived (BROKEN).
#   sh template/module/test/mutate.sh            (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/example_mut.XXXXXX") || exit 2
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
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
    echo "killed   $1   $(grep -m1 '^FAIL' "$W/log" | cut -c1-100)"; KILLED=$((KILLED + 1))
  fi
}
S=src/org/lumen/module/example/Info.java
mut min_core_ignored "$S" "if (api < MIN_CORE)" "if (false)"
mut unknown_model_empty "$S" 'model == null || model.isEmpty() ? "?" : model' 'model'
mut api_line_lost "$S" '"Lumen Core API: " + api,' ''
mut row_target "assets/lumen_module/rows.tsv" ".ExampleActivity" ".OtherActivity"
mut screen_unguarded "AndroidManifest.xml" 'android:permission="org.lumen.permission.MODULE_HOST" ' ''
echo "example mutants: $KILLED killed, $SURVIVED not"
[ "$SURVIVED" = 0 ]
