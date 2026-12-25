#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Picture HUD module host test (apps/modules/picture-hud): the module's loop against Lumen Core's own capability hud on a
# projector that the test plays (what the line says, that the numbers stay, how often Core is asked, a menu, protected
# video, a capture that got stuck, an older Lumen Core), that off takes the line away at once, also after a new start of
# Core or of the module, its row and its texts (test/PictureHudTest.java).
#   sh apps/modules/picture-hud/test/run.sh
set -eu
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/hud.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
C=$G/apps/core/lumen-core/src/org/lumen/core
M=$G/apps/core/lumen-module-api/src/org/lumen/moduleapi
S=$HERE/src/org/lumen/module/picturehud
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT" "$C/CoreCalls.java" "$C/CoreEvents.java" \
  "$C/HudCap.java" "$C/HudHandover.java" "$C/ModuleSettings.java" "$C/CoreSessions.java" "$C/ModuleRowValues.java" \
  "$C/ModuleMenuPlan.java" "$G/apps/core/lumen-netapi/src/org/lumen/netapi/Projector.java" \
  "$M/CoreProtocol.java" "$M/CorePort.java" "$M/ModuleRows.java" "$S/HudLine.java" "$S/HudLoop.java" "$HERE/test/PictureHudTest.java"
"$JAVA_HOME/bin/java" -cp "$OUT" org.lumen.module.picturehud.PictureHudTest "$HERE"
