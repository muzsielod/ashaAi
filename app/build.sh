#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
TOOLS_DIR="$ROOT_DIR/.build-tools"
LIB_DIR="$TOOLS_DIR/lib"
PROGUARD_DIR="$TOOLS_DIR/proguard-7.8.2"
BUILD_DIR="$ROOT_DIR/build"
CLASSES_DIR="$BUILD_DIR/classes"
PREVERIFY_DIR="$BUILD_DIR/preverified"
JSR135_STUB_CLASSES="$BUILD_DIR/jsr135-api-classes"
JSR135_STUB_JAR="$BUILD_DIR/jsr135-api-stubs.jar"
VOICE_BUILD_DIR="$BUILD_DIR/generated-voice"
DIST_DIR="$ROOT_DIR/dist"

ECJ_VERSION="3.38.0"
ECJ_JAR="$TOOLS_DIR/ecj-$ECJ_VERSION.jar"
CLDC_JAR="$LIB_DIR/cldcapi11-2.0.4.jar"
MIDP_JAR="$LIB_DIR/midpapi20-2.0.4.jar"
PROGUARD_ZIP="$TOOLS_DIR/proguard-7.8.2.zip"
PROGUARD_SCRIPT="$PROGUARD_DIR/bin/proguard.sh"
MAVEN="https://repo.maven.apache.org/maven2"
PROGUARD_URL="https://github.com/Guardsquare/proguard/releases/download/v7.8.2/proguard-7.8.2.zip"
JSR135_SOURCES_DIR="$ROOT_DIR/../test-app/build-support/jsr135"
VOICE_PHRASES="$ROOT_DIR/resources/audio/phrases.txt"

mkdir -p "$TOOLS_DIR" "$LIB_DIR" "$DIST_DIR"

download() {
    local url="$1"
    local destination="$2"
    if [ ! -s "$destination" ]; then
        echo "Downloading $(basename "$destination")"
        curl --fail --location --retry 6 --retry-all-errors --retry-delay 3 --retry-max-time 120 --silent --show-error "$url" -o "$destination.tmp"
        mv "$destination.tmp" "$destination"
    fi
}

echo "== AshaAI Mini offline build =="
printf 'Java: '
java -version 2>&1 | head -n 1

if ! command -v espeak >/dev/null 2>&1; then
    echo "Missing espeak. Install it to generate the offline Hungarian voice clips." >&2
    exit 1
fi
if ! command -v ffmpeg >/dev/null 2>&1; then
    echo "Missing ffmpeg. Install it to encode the offline Hungarian voice clips." >&2
    exit 1
fi
test -s "$VOICE_PHRASES" || { echo "Missing voice phrase source: $VOICE_PHRASES" >&2; exit 1; }

download "$MAVEN/org/eclipse/jdt/ecj/$ECJ_VERSION/ecj-$ECJ_VERSION.jar" "$ECJ_JAR"
download "$MAVEN/org/microemu/cldcapi11/2.0.4/cldcapi11-2.0.4.jar" "$CLDC_JAR"
download "$MAVEN/org/microemu/midpapi20/2.0.4/midpapi20-2.0.4.jar" "$MIDP_JAR"
download "$PROGUARD_URL" "$PROGUARD_ZIP"

if [ ! -x "$PROGUARD_SCRIPT" ]; then
    unzip -q -o "$PROGUARD_ZIP" -d "$TOOLS_DIR"
fi

for file in "$ECJ_JAR" "$CLDC_JAR" "$MIDP_JAR"; do
    test -s "$file" || { echo "Missing or empty dependency: $file" >&2; exit 1; }
done
test -x "$PROGUARD_SCRIPT" || { echo "ProGuard executable not found: $PROGUARD_SCRIPT" >&2; exit 1; }

rm -rf "$BUILD_DIR"
mkdir -p "$CLASSES_DIR" "$PREVERIFY_DIR" "$JSR135_STUB_CLASSES" "$VOICE_BUILD_DIR/audio/hu"

echo "== Generate bundled Hungarian speech clips =="
while IFS='|' read -r name phrase; do
    [ -n "$name" ] || continue
    case "$name" in \#*) continue ;; esac
    wav_file="$VOICE_BUILD_DIR/$name.wav"
    mp3_file="$VOICE_BUILD_DIR/audio/hu/$name.mp3"
    espeak -v hu -s 148 -p 48 -a 170 -w "$wav_file" "$phrase"
    ffmpeg -hide_banner -loglevel error -y -i "$wav_file" -ar 16000 -ac 1 -b:a 24k -codec:a libmp3lame -write_xing 0 -id3v2_version 0 -write_id3v1 0 "$mp3_file"
    rm -f "$wav_file"
done < "$VOICE_PHRASES"

VOICE_COUNT="$(find "$VOICE_BUILD_DIR/audio/hu" -type f -name '*.mp3' | wc -l | tr -d '[:space:]')"
if [ "$VOICE_COUNT" -lt 10 ]; then
    echo "Only $VOICE_COUNT voice clips were generated; expected at least 10." >&2
    exit 1
fi

find "$JSR135_SOURCES_DIR" -name '*.java' -type f -print0 | sort -z | \
    xargs -0 java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$CLDC_JAR" \
    -classpath "$CLDC_JAR" \
    -d "$JSR135_STUB_CLASSES"
jar cf "$JSR135_STUB_JAR" -C "$JSR135_STUB_CLASSES" . 

API_CP="$CLDC_JAR:$JSR135_STUB_JAR:$MIDP_JAR"
SOURCE_COUNT="$(find "$ROOT_DIR/src" -name '*.java' -type f | wc -l | tr -d '[:space:]')"
if [ "$SOURCE_COUNT" -eq 0 ]; then
    echo "No Java sources found." >&2
    exit 1
fi

echo "== Compile for CLDC 1.1 / MIDP 2.0 =="
find "$ROOT_DIR/src" -name '*.java' -type f -print0 | sort -z | \
    xargs -0 java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$API_CP" \
    -classpath "$API_CP" \
    -d "$CLASSES_DIR"

echo "== CLDC preverification =="
jar cf "$BUILD_DIR/unverified.jar" -C "$CLASSES_DIR" .
"$PROGUARD_SCRIPT" \
    -injars "$BUILD_DIR/unverified.jar" \
    -outjars "$BUILD_DIR/preverified.jar" \
    -libraryjars "$CLDC_JAR" \
    -libraryjars "$MIDP_JAR(!javax/microedition/media/**)" \
    -libraryjars "$JSR135_STUB_JAR" \
    -microedition \
    -dontshrink \
    -dontoptimize \
    -dontobfuscate \
    -dontwarn \
    -keep 'class hu.ashaai.app.** { *; }'

(
    cd "$PREVERIFY_DIR"
    jar xf "$BUILD_DIR/preverified.jar"
)
rm -f "$PREVERIFY_DIR/META-INF/MANIFEST.MF"
rmdir "$PREVERIFY_DIR/META-INF" 2>/dev/null || true

mkdir -p "$PREVERIFY_DIR/audio/hu"
cp "$VOICE_BUILD_DIR/audio/hu/"*.mp3 "$PREVERIFY_DIR/audio/hu/"

APP_JAR="$DIST_DIR/AshaAI.jar"
APP_JAD="$DIST_DIR/AshaAI.jad"
jar cfm "$APP_JAR" "$ROOT_DIR/MANIFEST.MF" -C "$PREVERIFY_DIR" .
JAR_SIZE="$(wc -c < "$APP_JAR" | tr -d '[:space:]')"
sed "s/@@JAR_SIZE@@/$JAR_SIZE/g" "$ROOT_DIR/application.jad" > "$APP_JAD"

echo "== Validate package =="
unzip -tqq "$APP_JAR"
grep -q "^MIDlet-Jar-Size: $JAR_SIZE$" "$APP_JAD"
grep -q '^MIDlet-Jar-URL: AshaAI.jar$' "$APP_JAD"
if jar tf "$APP_JAR" | grep -q '^javax/microedition/media/'; then
    echo "Unexpected JSR-135 API stubs packaged in the MIDlet." >&2
    exit 1
fi
jar tf "$APP_JAR" | grep -q '^audio/hu/greeting.mp3$'
jar tf "$APP_JAR" | grep -q '^audio/hu/fallback.mp3$'

for class in hu.ashaai.app.AshaAIMidlet hu.ashaai.app.OfflineBrain; do
    CLASS_INFO="$(javap -verbose -classpath "$APP_JAR" "$class")"
    MAJOR="$(awk '/major version:/ { print $3 }' <<<"$CLASS_INFO")"
    MINOR="$(awk '/minor version:/ { print $3 }' <<<"$CLASS_INFO")"
    if [ "$MAJOR" != "45" ] || [ "$MINOR" != "3" ]; then
        echo "Unexpected Java class version for $class: $MAJOR.$MINOR; expected 45.3." >&2
        exit 1
    fi
done

(
    cd "$DIST_DIR"
    sha256sum AshaAI.jar AshaAI.jad > SHA256SUMS
)

echo
echo "Build succeeded:"
ls -lh "$APP_JAR" "$APP_JAD" "$DIST_DIR/SHA256SUMS"
du -sh "$PREVERIFY_DIR/audio/hu"
echo "MIDlet class version: 45.3"
echo "JAR size in JAD: $JAR_SIZE bytes"
