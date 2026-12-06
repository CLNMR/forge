#!/bin/sh
# Screenshot every Home sub-screen into DIR (default /tmp/forge-shots).
DIR="${1:-/tmp/forge-shots}"
CTL="$(dirname "$0")/forgectl"
mkdir -p "$DIR"
for doc in $("$CTL" home doc=? ); do
  [ "$doc" = "HOME_ROGUEMAP" ] && continue
  "$CTL" home doc="$doc" >/dev/null
  "$CTL" screenshot out="$DIR/$doc.png" wait=600 >/dev/null
  echo "$doc"
done
