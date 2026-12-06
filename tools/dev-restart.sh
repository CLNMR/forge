#!/bin/sh
# Rebuild the desktop UI, restart the dev app and wait until its main window is up.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOG="${FORGE_DEV_LOG:-/tmp/forge-dev.log}"
pkill -f 'forge.view.Main' 2>/dev/null
"$ROOT/tools/dev-build.sh" || exit 1
for i in 1 2 3 4 5 6 7 8 9 10; do pgrep -f 'forge.view.Main' >/dev/null || break; sleep 0.5; done
("$ROOT/tools/dev-run.sh" > "$LOG" 2>&1 &)
for i in $(seq 1 90); do
  "$ROOT/tools/forgectl" windows 2>/dev/null | grep -q 'FFrame' && break
  sleep 1
done
sleep 2
"$ROOT/tools/forgectl" size w="${W:-1600}" h="${H:-1000}"
"$ROOT/tools/forgectl" windows
grep -m3 -A3 'Exception' "$LOG" | head -12
