#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Multichannel audio from HDMI module host test (apps/modules/mcpcm): its rule (Pcm) without Android, and its row.
#   sh apps/modules/mcpcm/test/run.sh
set -eu
HERE=$(cd "$(dirname "$0")/.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/mcpcm.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
S=$HERE/src/org/lumen/module/mcpcm
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT" "$S/Pcm.java" "$HERE/test/PcmTest.java"
"$JAVA_HOME/bin/java" -cp "$OUT" org.lumen.module.mcpcm.PcmTest
# the Sound row opens the module's screen, and the screen is guarded by MODULE_HOST
grep -qx "$(printf 'row\tsound\tmcpcm\tscreen\tmcpcm_name\t.SettingsActivity')" "$HERE/assets/lumen_module/rows.tsv"
grep -q 'android:permission="org.lumen.permission.MODULE_HOST"' "$HERE/AndroidManifest.xml"
echo "mcpcm row and manifest: ok"
