#!/usr/bin/env bash
set -euo pipefail

ROOT="${GITHUB_WORKSPACE:-$(pwd)}"
WTK_HOME="${WTK_HOME:-/opt/j2me/wtk}"
BUILD="$ROOT/j2me/build"
DIST="$ROOT/j2me/dist"
TMP="$BUILD/tmpclasses"
PRE="$BUILD/preverified"

rm -rf "$BUILD" "$DIST"
mkdir -p "$TMP" "$PRE" "$DIST"

CLDC="$WTK_HOME/lib/cldcapi11.jar"
MIDP="$WTK_HOME/lib/midpapi20.jar"
if [[ ! -f "$CLDC" ]]; then CLDC="$WTK_HOME/lib/cldcapi10.jar"; fi
if [[ ! -f "$MIDP" ]]; then
  echo "MIDP 2.0 API jar not found under $WTK_HOME/lib" >&2
  exit 1
fi
if [[ ! -f "$CLDC" ]]; then
  echo "CLDC API jar not found under $WTK_HOME/lib" >&2
  exit 1
fi

JSR82="$(find "$WTK_HOME" -type f \( -iname 'jsr082.jar' -o -iname '*bluetooth*.jar' \) -print -quit || true)"
if [[ -z "$JSR82" ]]; then
  mkdir -p "$BUILD/deps"
  JSR82="$BUILD/deps/microemu-jsr-82-2.0.4.jar"
  wget -q https://repo.maven.apache.org/maven2/org/microemu/microemu-jsr-82/2.0.4/microemu-jsr-82-2.0.4.jar -O "$JSR82"
fi

API_CP="$CLDC:$MIDP:$JSR82"
find "$ROOT/j2me/src" -name '*.java' -print > "$BUILD/sources.txt"
if [[ ! -s "$BUILD/sources.txt" ]]; then
  echo "No J2ME Java sources found" >&2
  exit 1
fi

javac -source 1.3 -target 1.1 -bootclasspath "$API_CP" -encoding UTF-8 -d "$TMP" @"$BUILD/sources.txt"
preverify -classpath "$API_CP" -d "$PRE" "$TMP"

cp "$ROOT/j2me/MANIFEST.MF" "$BUILD/MANIFEST.MF"
jar cfm "$DIST/ControllerTester.jar" "$BUILD/MANIFEST.MF" -C "$PRE" .

JAR_SIZE=$(wc -c < "$DIST/ControllerTester.jar" | tr -d ' ')
cat > "$DIST/ControllerTester.jad" <<JAD
MIDlet-Name: J2ME Controller Tester
MIDlet-Version: 1.0.0
MIDlet-Vendor: PavleP1
MIDlet-1: Controller Tester, , com.pavlep1.j2mecontroller.ControllerTester
MicroEdition-Profile: MIDP-2.0
MicroEdition-Configuration: CLDC-1.1
MIDlet-Jar-URL: ControllerTester.jar
MIDlet-Jar-Size: $JAR_SIZE
MIDlet-Permissions: javax.microedition.io.Connector.bluetooth.client
JAD

echo "J2ME build complete:"
ls -lh "$DIST/ControllerTester.jar" "$DIST/ControllerTester.jad"
