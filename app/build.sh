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
VOICE_WAV_DIR="$VOICE_BUILD_DIR/wav"
VOICE_MODEL_DIR="$TOOLS_DIR/piper"
DIST_DIR="$ROOT_DIR/dist"
ECJ_VERSION="3.38.0"
ECJ_JAR="$TOOLS_DIR/ecj-$ECJ_VERSION.jar"
CLDC_JAR="$LIB_DIR/cldcapi11-2.0.4.jar"
MIDP_JAR="$LIB_DIR/midpapi20-2.0.4.jar"
PROGUARD_ZIP="$TOOLS_DIR/proguard-7.8.2.zip"
PROGUARD_SCRIPT="$PROGUARD_DIR/bin/proguard.sh"
MAVEN="https://repo.maven.apache.org/maven2"
PROGUARD_URL="https://github.com/Guardsquare/proguard/releases/download/v7.8.2/proguard-7.8.2.zip"
PIPER_MODEL="hu_HU-anna-medium"
PIPER_MODEL_FILE="$VOICE_MODEL_DIR/$PIPER_MODEL.onnx"
PIPER_CONFIG_FILE="$PIPER_MODEL_FILE.json"
PIPER_MODEL_URL="https://huggingface.co/rhasspy/piper-voices/resolve/main/hu/hu_HU/anna/medium/hu_HU-anna-medium.onnx"
PIPER_CONFIG_URL="https://huggingface.co/rhasspy/piper-voices/resolve/main/hu/hu_HU/anna/medium/hu_HU-anna-medium.onnx.json"
JSR135_SOURCES_DIR="$ROOT_DIR/../test-app/build-support/jsr135"
VOICE_PHRASES="$ROOT_DIR/resources/audio/phrases.txt"
mkdir -p "$TOOLS_DIR" "$LIB_DIR" "$VOICE_MODEL_DIR" "$DIST_DIR"

download() {
    local url="$1"
    local destination="$2"
    if [ ! -s "$destination" ]; then
        echo "Downloading $(basename "$destination")"
        curl --fail --location --retry 6 --retry-all-errors --retry-delay 3 --retry-max-time 180 --silent --show-error "$url" -o "$destination.tmp"
        mv "$destination.tmp" "$destination"
    fi
}

echo "== AshaAI Mini offline build =="
printf 'Java: '
java -version 2>&1 | head -n 1
command -v ffmpeg >/dev/null 2>&1 || { echo "Missing ffmpeg." >&2; exit 1; }
command -v python3 >/dev/null 2>&1 || { echo "Python 3 is required." >&2; exit 1; }
test -s "$VOICE_PHRASES" || { echo "Missing voice phrase source." >&2; exit 1; }

echo "== Install local neural Hungarian voice generator =="
python3 -m pip install --disable-pip-version-check --quiet --break-system-packages "piper-tts==1.9.2"
download "$PIPER_MODEL_URL" "$PIPER_MODEL_FILE"
download "$PIPER_CONFIG_URL" "$PIPER_CONFIG_FILE"
download "$MAVEN/org/eclipse/jdt/ecj/$ECJ_VERSION/ecj-$ECJ_VERSION.jar" "$ECJ_JAR"
download "$MAVEN/org/microemu/cldcapi11/2.0.4/cldcapi11-2.0.4.jar" "$CLDC_JAR"
download "$MAVEN/org/microemu/midpapi20/2.0.4/midpapi20-2.0.4.jar" "$MIDP_JAR"
download "$PROGUARD_URL" "$PROGUARD_ZIP"
if [ ! -x "$PROGUARD_SCRIPT" ]; then unzip -q -o "$PROGUARD_ZIP" -d "$TOOLS_DIR"; fi
for file in "$ECJ_JAR" "$CLDC_JAR" "$MIDP_JAR"; do
    test -s "$file" || { echo "Missing or empty dependency: $file" >&2; exit 1; }
done
test -x "$PROGUARD_SCRIPT" || { echo "ProGuard executable not found." >&2; exit 1; }

rm -rf "$BUILD_DIR"
mkdir -p "$CLASSES_DIR" "$PREVERIFY_DIR" "$JSR135_STUB_CLASSES" "$VOICE_WAV_DIR" "$VOICE_BUILD_DIR/audio/hu"
echo "== Generate neural Hungarian speech clips with Piper =="
VOICE_NAMES_FILE="$VOICE_BUILD_DIR/voice-names.txt"
VOICE_TEXT_FILE="$VOICE_BUILD_DIR/voice-input.txt"
awk -F'|' 'NF >= 2 && $1 !~ /^#/ { print $1 }' "$VOICE_PHRASES" > "$VOICE_NAMES_FILE"
awk -F'|' 'NF >= 2 && $1 !~ /^#/ { sub(/^[^|]*\|/, ""); print }' "$VOICE_PHRASES" > "$VOICE_TEXT_FILE"
VOICE_EXPECTED="$(wc -l < "$VOICE_NAMES_FILE" | tr -d '[:space:]')"
if [ "$VOICE_EXPECTED" -lt 40 ]; then echo "Too few voice phrases: $VOICE_EXPECTED" >&2; exit 1; fi
python3 -m piper_tts -m "$PIPER_MODEL_FILE" --input-file "$VOICE_TEXT_FILE" --output-dir "$VOICE_WAV_DIR"
python3 - "$VOICE_NAMES_FILE" "$VOICE_WAV_DIR" "$VOICE_BUILD_DIR/audio/hu" <<'PY'
import pathlib, subprocess, sys
names_path, wav_dir, mp3_dir = map(pathlib.Path, sys.argv[1:])
names = [line.strip() for line in names_path.read_text(encoding="utf-8").splitlines() if line.strip()]
wavs = sorted(wav_dir.glob("*.wav"), key=lambda p: int(p.stem))
if len(wavs) != len(names):
    raise SystemExit("Piper produced %d WAV files for %d phrases" % (len(wavs), len(names)))
for name, wav in zip(names, wavs):
    target = mp3_dir / (name + ".mp3")
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(wav),
        "-ar", "22050", "-ac", "1", "-b:a", "40k", "-codec:a", "libmp3lame",
        "-write_xing", "0", "-id3v2_version", "0", "-write_id3v1", "0", str(target)], check=True)
PY
rm -f "$VOICE_WAV_DIR/"*.wav "$VOICE_TEXT_FILE" "$VOICE_NAMES_FILE"
VOICE_COUNT="$(find "$VOICE_BUILD_DIR/audio/hu" -type f -name '*.mp3' | wc -l | tr -d '[:space:]')"
if [ "$VOICE_COUNT" -lt 40 ]; then echo "Too few generated voice clips: $VOICE_COUNT" >&2; exit 1; fi

find "$JSR135_SOURCES_DIR" -name '*.java' -type f -print0 | sort -z | \
    xargs -0 java -jar "$ECJ_JAR" -nowarn -source 1.3 -target 1.1 \
    -bootclasspath "$CLDC_JAR" -classpath "$CLDC_JAR" -d "$JSR135_STUB_CLASSES"
jar cf "$JSR135_STUB_JAR" -C "$JSR135_STUB_CLASSES" .
API_CP="$CLDC_JAR:$JSR135_STUB_JAR:$MIDP_JAR"
SOURCE_COUNT="$(find "$ROOT_DIR/src" -name '*.java' -type f | wc -l | tr -d '[:space:]')"
if [ "$SOURCE_COUNT" -eq 0 ]; then echo "No Java sources found." >&2; exit 1; fi
echo "== Compile for CLDC 1.1 / MIDP 2.0 =="
find "$ROOT_DIR/src" -name '*.java' -type f -print0 | sort -z | \
    xargs -0 java -jar "$ECJ_JAR" -nowarn -source 1.3 -target 1.1 \
    -bootclasspath "$API_CP" -classpath "$API_CP" -d "$CLASSES_DIR"

echo "== CLDC preverification =="
jar cf "$BUILD_DIR/unverified.jar" -C "$CLASSES_DIR" .
"$PROGUARD_SCRIPT" -injars "$BUILD_DIR/unverified.jar" -outjars "$BUILD_DIR/preverified.jar" \
    -libraryjars "$CLDC_JAR" -libraryjars "$MIDP_JAR(!javax/microedition/media/**)" \
    -libraryjars "$JSR135_STUB_JAR" -microedition -dontshrink -dontoptimize -dontobfuscate \
    -dontwarn -keep 'class hu.ashaai.app.** { *; }'
(cd "$PREVERIFY_DIR" && jar xf "$BUILD_DIR/preverified.jar")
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
if jar tf "$APP_JAR" | grep -q '^javax/microedition/media/'; then echo "JSR-135 stubs were packaged." >&2; exit 1; fi
for required in greeting fallback sun dog cat rain heart stranger school; do
    jar tf "$APP_JAR" | grep -q "^audio/hu/$required.mp3$"
done
for class in hu.ashaai.app.AshaAIMidlet hu.ashaai.app.OfflineBrain hu.ashaai.app.VoiceEngine; do
    CLASS_INFO="$(javap -verbose -classpath "$APP_JAR" "$class")"
    MAJOR="$(awk '/major version:/ { print $3 }' <<<"$CLASS_INFO")"
    MINOR="$(awk '/minor version:/ { print $3 }' <<<"$CLASS_INFO")"
    if [ "$MAJOR" != "45" ] || [ "$MINOR" != "3" ]; then
        echo "Unexpected Java class version for $class: $MAJOR.$MINOR; expected 45.3." >&2
        exit 1
    fi
done
(cd "$DIST_DIR" && sha256sum AshaAI.jar AshaAI.jad > SHA256SUMS)
echo
echo "Build succeeded:"
ls -lh "$APP_JAR" "$APP_JAD" "$DIST_DIR/SHA256SUMS"
du -sh "$PREVERIFY_DIR/audio/hu"
echo "Hungarian neural voice: Piper Anna (medium quality, 22.05 kHz)"
echo "Offline spoken answers: $VOICE_COUNT"
echo "MIDlet class version: 45.3"
echo "JAR size in JAD: $JAR_SIZE bytes"
