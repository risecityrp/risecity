#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${JAVA_HOME:?Set JAVA_HOME}"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
SRC=app/src/main/java/com/risecity/mobile
"$JAVA_HOME/bin/javac" -d "$OUT" "$SRC/ArchivePaths.java" "$SRC/TransferEstimate.java" tests/*.java
"$JAVA_HOME/bin/java" -cp "$OUT" com.risecity.mobile.ArchivePathsTest
"$JAVA_HOME/bin/java" -cp "$OUT" com.risecity.mobile.TransferEstimateTest
