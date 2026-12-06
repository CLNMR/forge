#!/bin/sh
# Run the dev build with the automation server on FORGE_AUTOMATION_PORT (default 7357).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEPS="${DEPS:-$HOME/Developer/forge-devdata/deps.jar}"
PORT="${FORGE_AUTOMATION_PORT:-7357}"
# Run from a separate folder with its own forge.profile.properties, so dev sessions keep their
# user data apart from a real install and the source tree stays clean (tests check for that).
RUNDIR="${FORGE_DEV_RUNDIR:-$HOME/Developer/forge-devdata/run}"
mkdir -p "$RUNDIR"
[ -e "$RUNDIR/res" ] || ln -s "$ROOT/forge-gui/res" "$RUNDIR/res"
[ -f "$RUNDIR/forge.profile.properties" ] || printf 'userDir=%s\n' "$(dirname "$RUNDIR")/user/" > "$RUNDIR/forge.profile.properties"
cd "$RUNDIR"
OPENS=$(unzip -p "$DEPS" META-INF/MANIFEST.MF | python3 -c 'import sys
ls=[]
for l in sys.stdin.read().splitlines():
    (ls.__setitem__(-1, ls[-1]+l[1:]) if l.startswith(" ") and ls else ls.append(l))
d=dict(l.split(": ",1) for l in ls if ": " in l)
print(" ".join("--add-opens="+o+"=ALL-UNNAMED" for o in d.get("Add-Opens","").split()))')
# shellcheck disable=SC2086
exec java $OPENS $FORGE_JAVA_OPTS -Xmx4096m -Dio.netty.tryReflectionSetAccessible=true -Dfile.encoding=UTF-8 \
  -Dforge.automation.port="$PORT" -Dapple.awt.application.name=Forge \
  -cp "$ROOT/forge-gui-desktop/target/dev-classes:$DEPS" forge.view.Main "$@"
