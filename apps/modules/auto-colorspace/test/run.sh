#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Auto colour space module host test (apps/modules/auto-colorspace): the decision table of every label and HDR type,
# the per-slot memory (manual, Auto, Native for an external 3D LUT, a fixed value), the timing (nothing before the
# vendor's reload, a stale HDR type, one write per event, no loop), the driver end to end over a fake vendor, a played
# signal through Lumen Core on the colour space row of every family that has one, that the user's values come back, Core's
# colorspace capability and the module's rows and texts in every language (test/AutoColorSpaceTest.java).
#   sh apps/modules/auto-colorspace/test/run.sh
set -eu
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/autocs.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
C=$G/apps/core/lumen-core/src/org/lumen/core
M=$G/apps/core/lumen-module-api/src/org/lumen/moduleapi
S=$HERE/src/org/lumen/module/autocolorspace
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT" "$C/CoreCalls.java" "$C/CoreEvents.java" \
  "$C/ColorSpaceCap.java" "$C/ModuleRowValues.java" "$C/ModuleSettings.java" "$G/apps/core/lumen-netapi/src/org/lumen/netapi/Projector.java" "$M/CoreProtocol.java" \
  "$M/CorePort.java" "$M/ModuleLink.java" "$M/ModuleRows.java" "$S/Memory.java" "$S/AutoColorSpace.java" \
  "$S/Driver.java" "$S/CoreReads.java" "$HERE/test/AutoColorSpaceTest.java"
"$JAVA_HOME/bin/java" -cp "$OUT" org.lumen.module.autocolorspace.AutoColorSpaceTest "$HERE/assets/lumen_module/rows.tsv" \
  "$HERE/assets/lumen_module/places.tsv" "$HERE/res"
