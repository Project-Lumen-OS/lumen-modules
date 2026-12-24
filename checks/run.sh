#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# What the menu and the Store ask of every module of this repository (ModulesTest.java), without Android and without Lumen OS.
#   sh checks/run.sh          (./gradlew checkModules)
set -eu
G=$(cd "$(dirname "$0")/.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21)}
OUT=$(mktemp -d "${TMPDIR:-/tmp}/lumen_modules.XXXXXX") || exit 2
trap 'rm -rf "$OUT"' EXIT
M=$G/apps/core/lumen-module-api/src/org/lumen/moduleapi
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none -d "$OUT" "$M/CoreProtocol.java" "$M/ModuleRows.java" \
  "$G/apps/core/lumen-control/src/org/lumen/control/vcontrol/Json.java" "$G/checks/ModulesTest.java"
"$JAVA_HOME/bin/java" -cp "$OUT" ModulesTest "$G"
