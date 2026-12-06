#!/bin/sh
# Builds (or refreshes) ~/Applications/Forge.app around the modern-UI desktop jar, so Forge
# opens from Spotlight, Launchpad or the Dock like any other Mac app.
#
#   tools/make-mac-app.sh            # use the jar Maven last built
#   tools/make-mac-app.sh path.jar   # use another jar
#   APP=/Applications/Forge.app tools/make-mac-app.sh
#
# Card data (res/) is linked to this checkout, not copied (it is ~500 MB and changes with the code).
# Re-running only swaps the jar; the user's Forge profile is untouched.
set -e
REPO="$(cd "$(dirname "$0")/.." && pwd)"
APP="${APP:-$HOME/Applications/Forge.app}"
JAR="${1:-$(ls "$REPO"/forge-gui-desktop/target/forge-gui-desktop-*-jar-with-dependencies.jar | head -1)}"
VERSION="$(basename "$JAR" | sed -E 's/forge-gui-desktop-(.*)-jar-with-dependencies\.jar/\1/')"
[ -f "$JAR" ] || { echo "no jar found; build with: mvn -pl forge-gui-desktop -am package" >&2; exit 1; }

C="$APP/Contents"
mkdir -p "$C/MacOS" "$C/Resources"

cat > "$C/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleName</key><string>Forge</string>
  <key>CFBundleDisplayName</key><string>Forge</string>
  <key>CFBundleIdentifier</key><string>io.github.clnmr.forge</string>
  <key>CFBundleExecutable</key><string>Forge</string>
  <key>CFBundleIconFile</key><string>Forge</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>$VERSION</string>
  <key>CFBundleVersion</key><string>$VERSION</string>
  <key>CFBundleGetInfoString</key><string>Forge $VERSION (modern UI)</string>
  <key>LSApplicationCategoryType</key><string>public.app-category.card-games</string>
  <key>LSMinimumSystemVersion</key><string>11.0</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSSupportsAutomaticGraphicsSwitching</key><true/>
</dict></plist>
EOF

cat > "$C/MacOS/Forge" <<'EOF'
#!/bin/sh
# Forge's paths are relative to its working folder (res/...), so run from Resources.
HERE="$(cd "$(dirname "$0")/../Resources" && pwd)"
cd "$HERE"
JAVA="$(/usr/libexec/java_home -v 17+ 2>/dev/null)/bin/java"
[ -x "$JAVA" ] || JAVA="$(command -v java)"
if [ ! -x "$JAVA" ]; then
  osascript -e 'display alert "Forge needs Java 17 or newer" message "Install a JDK, for example from adoptium.net, then open Forge again."' >/dev/null
  exit 1
fi
LOG="$HOME/Library/Logs/Forge.log"
exec "$JAVA" -Xmx4096m -Dio.netty.tryReflectionSetAccessible=true -Dfile.encoding=UTF-8 \
  -Xdock:name=Forge -Xdock:icon="$HERE/Forge.icns" -Dapple.awt.application.name=Forge \
  -Dforge.automation.port="${FORGE_AUTOMATION_PORT:-7357}" \
  -jar forge-modern.jar "$@" >>"$LOG" 2>&1
EOF
chmod +x "$C/MacOS/Forge"

cp "$REPO/forge-gui-desktop/src/main/config/Forge.icns" "$C/Resources/Forge.icns"
ln -sfn "$REPO/forge-gui/res" "$C/Resources/res"
# Copy then rename, so a running Forge keeps reading its old jar.
cp "$JAR" "$C/Resources/forge-modern.jar.new"
mv -f "$C/Resources/forge-modern.jar.new" "$C/Resources/forge-modern.jar"

touch "$APP"
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$APP" 2>/dev/null || true
mdimport "$APP" 2>/dev/null || true
echo "Forge $VERSION -> $APP"
