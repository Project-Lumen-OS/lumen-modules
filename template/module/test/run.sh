#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Host test of the example module (template/module): its rule without Android, and its row and manifest.
#   sh template/module/test/run.sh
set -eu
HERE=$(cd "$(dirname "$0")/.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/example.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
S=$HERE/src/org/lumen/module/example
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT" "$S/Info.java" "$HERE/test/InfoTest.java"
"$JAVA_HOME/bin/java" -cp "$OUT" org.lumen.module.example.InfoTest
# the Developer row opens the module's screen, and only the projector app may open it
bad=0
grep -qx "$(printf 'row\tdeveloper\texample\tscreen\texample_title\t.ExampleActivity')" "$HERE/assets/lumen_module/rows.tsv" \
  || { echo "FAIL rows.tsv: the Developer row does not open .ExampleActivity"; bad=1; }
grep -q 'android:permission="org.lumen.permission.MODULE_HOST"' "$HERE/AndroidManifest.xml" \
  || { echo "FAIL AndroidManifest.xml: the screen is not guarded by MODULE_HOST"; bad=1; }
[ $bad = 0 ] && echo "ok   example row and manifest"
exit $bad
