#!/bin/sh
# Start a puzzle by (part of) its name and dismiss its intro dialog.
CTL="$(dirname "$0")/forgectl"
"$CTL" home doc=HOME_PUZZLE_SOLVE >/dev/null
NAME="$1"
[ -z "$NAME" ] && NAME="a Trap"
"$CTL" select text="$NAME" >/dev/null
"$CTL" click text=Start >/dev/null
sleep 4
"$CTL" click text=OK window=1 >/dev/null
sleep 3
"$CTL" windows
