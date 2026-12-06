#!/bin/sh
# Fast dev loop for the desktop UI: compile forge-gui-desktop sources with javac against a
# previously built jar-with-dependencies (DEPS), copy resources, done. Seconds instead of minutes.
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEPS="${DEPS:-$HOME/Developer/forge-devdata/deps.jar}"
OUT="$ROOT/forge-gui-desktop/target/dev-classes"
mkdir -p "$OUT"
find "$ROOT/forge-gui-desktop/src/main/java" -name '*.java' > "$OUT/../dev-sources.txt"
# forge-gui files changed since the deps jar was built shadow their jar copies (dev-classes comes first)
find "$ROOT/forge-gui/src/main/java" -name '*.java' -newer "$DEPS" >> "$OUT/../dev-sources.txt"
if ! javac -nowarn -encoding UTF-8 --release 17 -proc:none -cp "$DEPS" -d "$OUT" @"$OUT/../dev-sources.txt" > "$OUT/../javac.log" 2>&1; then
  grep -v '^Note:' "$OUT/../javac.log"
  echo "BUILD FAILED"
  exit 1
fi
cp -R "$ROOT/forge-gui-desktop/src/main/resources/." "$OUT/"
# resources produced by the normal build (version filters etc.) come from the deps jar
echo "built $OUT"
