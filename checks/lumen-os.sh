#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# The modules of this repository in the menus of Lumen OS: every row has its section on every model, and stands beside the
# rows that its places.tsv names (places.txt, where a change of a menu or of a module shows). Then the pictures of the
# modules by the rules of the Store itself. Both rules are the code of Lumen OS.
#   sh checks/lumen-os.sh <checkout of lumen-os> [--update]          (./gradlew checkLumenOs)
set -eu
G=$(cd "$(dirname "$0")/.." && pwd)
OS=$(cd "$1" && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}
export JAVA_HOME
OUT=$(mktemp -d "${TMPDIR:-/tmp}/lumen_places.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
MENU=$OS/apps/core/lumen-menu
STORE=$OS/apps/store/src/org/lumen/store
sh "$OS/tools/apps/app" --root "$OS" menu-view "$OUT/tree"          # the finished menu of every model
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT/classes" -sourcepath \
  "$OS/apps/store/src:$OS/apps/core/lumen-control/src:$OS/apps/core/lumen-module-api/src" \
  "$MENU"/src/org/lumen/menu/*.java "$MENU"/src/org/lumen/menu/utils/*.java "$MENU/test/BesideTest.java" \
  "$STORE/Catalog.java" "$G/checks/StoreArtTest.java"
bad=0
"$JAVA_HOME/bin/java" -cp "$OUT/classes" org.lumen.menu.BesideTest "$OUT/tree" "$G/apps/modules" "$G/checks/places.txt" ${2:+"$2"} || bad=1
[ "$bad" = 0 ] || echo "If the new places are right: ./gradlew checkLumenOs -Pupdate, and commit checks/places.txt"
"$JAVA_HOME/bin/java" -cp "$OUT/classes" org.lumen.store.StoreArtTest "$G/apps/modules" || bad=1
exit $bad
