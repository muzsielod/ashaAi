#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TOOLS_DIR="$ROOT_DIR/.build-tools"
LIB_DIR="$TOOLS_DIR/lib"
PROGUARD_DIR="$TOOLS_DIR/proguard-7.8.2"
BUILD_DIR="$ROOT_DIR/build"
CLASSES_DIR="$BUILD_DIR/classes"
PREVERIFY_DIR="$BUILD_DIR/preverified"
JSR135_STUB_CLASSES="$BUILD_DIR/jsr135-api-classes"
JSR135_STUB_JAR="$BUILD_DIR/jsr135-api-stubs.jar"
DIST_DIR="$ROOT_DIR/dist"

ECJ_VERSION="3.38.0"
ECJ_JAR="$TOOLS_DIR/ecj-$ECJ_VERSION.jar"
CLDC_JAR="$LIB_DIR/cldcapi11-2.0.4.jar"
MIDP_JAR="$LIB_DIR/midpapi20-2.0.4.jar"
PROGUARD_ZIP="$TOOLS_DIR/proguard-7.8.2.zip"
PROGUARD_SCRIPT="$PROGUARD_DIR/bin/proguard.sh"

MAVEN="https://repo.maven.apache.org/maven2"
PROGUARD_URL="https://github.com/Guardsquare/proguard/releases/download/v7.8.2/proguard-7.8.2.zip"

mkdir -p "$TOOLS_DIR" "$LIB_DIR" "$DIST_DIR"

download() {
    local url="$1"
    local destination="$2"
    if [ ! -s "$destination" ]; then
        echo "Downloading $(basename "$destination")"
        curl --fail --location --retry 3 --silent --show-error "$url" -o "$destination.tmp"
        mv "$destination.tmp" "$destination"
    fi
}

echo "== AshaAI Hardware Test build =="
JAVA_VERSION="$(java -version 2>&1)"
printf 'Java: %s\n' "${JAVA_VERSION%%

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
mkdir -p "$CLASSES_DIR" "$PREVERIFY_DIR" "$JSR135_STUB_CLASSES"

# Compile the minimal JSR-135 declarations against CLDC only. They are a
# compile-time API surface, not an implementation, and are never shipped.
mapfile -t JSR135_SOURCES < <(find "$ROOT_DIR/build-support/jsr135" -name '*.java' -type f | sort)
java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$CLDC_JAR" \
    -classpath "$CLDC_JAR" \
    -d "$JSR135_STUB_CLASSES" "${JSR135_SOURCES[@]}"
jar cf "$JSR135_STUB_JAR" -C "$JSR135_STUB_CLASSES" .

API_CP="$CLDC_JAR:$JSR135_STUB_JAR:$MIDP_JAR"
mapfile -t SOURCES < <(find "$ROOT_DIR/src" -name '*.java' -type f | sort)
if [ "${#SOURCES[@]}" -eq 0 ]; then
    echo "No Java sources found." >&2
    exit 1
fi

echo "== Compile for CLDC 1.1 / MIDP 2.0 =="
java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$API_CP" \
    -classpath "$API_CP" \
    -d "$CLASSES_DIR" "${SOURCES[@]}"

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
    -keep 'class hu.ashaai.test.** { *; }'

echo "== Package JAR and JAD =="
(
    cd "$PREVERIFY_DIR"
    jar xf "$BUILD_DIR/preverified.jar"
)
rm -f "$PREVERIFY_DIR/META-INF/MANIFEST.MF"
rmdir "$PREVERIFY_DIR/META-INF" 2>/dev/null || true

APP_JAR="$DIST_DIR/AshaAI-Hardware-Test.jar"
APP_JAD="$DIST_DIR/AshaAI-Hardware-Test.jad"
jar cfm "$APP_JAR" "$ROOT_DIR/MANIFEST.MF" -C "$PREVERIFY_DIR" .

JAR_SIZE="$(wc -c < "$APP_JAR" | tr -d '[:space:]')"
sed "s/@@JAR_SIZE@@/$JAR_SIZE/g" "$ROOT_DIR/application.jad" > "$APP_JAD"

echo "== Validate package =="
unzip -tqq "$APP_JAR"
grep -q "^MIDlet-Jar-Size: $JAR_SIZE$" "$APP_JAD"
grep -q '^MIDlet-Jar-URL: AshaAI-Hardware-Test.jar$' "$APP_JAD"
if jar tf "$APP_JAR" | grep -q '^javax/microedition/media/'; then
    echo "Unexpected JSR-135 API stubs packaged in the MIDlet. The device must provide the real API." >&2
    exit 1
fi

for class in hu.ashaai.test.HardwareTestMidlet hu.ashaai.test.AudioTestBridge; do
    CLASS_INFO="$(javap -verbose -classpath "$APP_JAR" "$class")"
    MAJOR="$(awk '/major version:/ { value=$3 } END { print value }' <<< "$CLASS_INFO")"
    MINOR="$(awk '/minor version:/ { value=$3 } END { print value }' <<< "$CLASS_INFO")"
    if [ "$MAJOR" != "45" ] || [ "$MINOR" != "3" ]; then
        echo "Unexpected Java class version for $class: $MAJOR.$MINOR; expected 45.3." >&2
        exit 1
    fi
done

(
    cd "$DIST_DIR"
    sha256sum AshaAI-Hardware-Test.jar AshaAI-Hardware-Test.jad > SHA256SUMS
)

echo
echo "Build succeeded:"
ls -lh "$APP_JAR" "$APP_JAD" "$DIST_DIR/SHA256SUMS"
echo "MIDlet class version: 45.3"
echo "JAR size in JAD: $JAR_SIZE bytes"
\n'*}"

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
mkdir -p "$CLASSES_DIR" "$PREVERIFY_DIR" "$JSR135_STUB_CLASSES"

# Compile the minimal JSR-135 declarations against CLDC only. They are a
# compile-time API surface, not an implementation, and are never shipped.
mapfile -t JSR135_SOURCES < <(find "$ROOT_DIR/build-support/jsr135" -name '*.java' -type f | sort)
java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$CLDC_JAR" \
    -classpath "$CLDC_JAR" \
    -d "$JSR135_STUB_CLASSES" "${JSR135_SOURCES[@]}"
jar cf "$JSR135_STUB_JAR" -C "$JSR135_STUB_CLASSES" .

API_CP="$CLDC_JAR:$JSR135_STUB_JAR:$MIDP_JAR"
mapfile -t SOURCES < <(find "$ROOT_DIR/src" -name '*.java' -type f | sort)
if [ "${#SOURCES[@]}" -eq 0 ]; then
    echo "No Java sources found." >&2
    exit 1
fi

echo "== Compile for CLDC 1.1 / MIDP 2.0 =="
java -jar "$ECJ_JAR" -nowarn \
    -source 1.3 -target 1.1 \
    -bootclasspath "$API_CP" \
    -classpath "$API_CP" \
    -d "$CLASSES_DIR" "${SOURCES[@]}"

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
    -keep 'class hu.ashaai.test.** { *; }'

echo "== Package JAR and JAD =="
(
    cd "$PREVERIFY_DIR"
    jar xf "$BUILD_DIR/preverified.jar"
)
rm -f "$PREVERIFY_DIR/META-INF/MANIFEST.MF"
rmdir "$PREVERIFY_DIR/META-INF" 2>/dev/null || true

APP_JAR="$DIST_DIR/AshaAI-Hardware-Test.jar"
APP_JAD="$DIST_DIR/AshaAI-Hardware-Test.jad"
jar cfm "$APP_JAR" "$ROOT_DIR/MANIFEST.MF" -C "$PREVERIFY_DIR" .

JAR_SIZE="$(wc -c < "$APP_JAR" | tr -d '[:space:]')"
sed "s/@@JAR_SIZE@@/$JAR_SIZE/g" "$ROOT_DIR/application.jad" > "$APP_JAD"

echo "== Validate package =="
unzip -tqq "$APP_JAR"
grep -q "^MIDlet-Jar-Size: $JAR_SIZE$" "$APP_JAD"
grep -q '^MIDlet-Jar-URL: AshaAI-Hardware-Test.jar$' "$APP_JAD"
if jar tf "$APP_JAR" | grep -q '^javax/microedition/media/'; then
    echo "Unexpected JSR-135 API stubs packaged in the MIDlet. The device must provide the real API." >&2
    exit 1
fi

for class in hu.ashaai.test.HardwareTestMidlet hu.ashaai.test.AudioTestBridge; do
    CLASS_INFO="$(javap -verbose -classpath "$APP_JAR" "$class")"
    MAJOR="$(printf '%s\n' "$CLASS_INFO" | awk '/major version:/ {print $3; exit}')"
    MINOR="$(printf '%s\n' "$CLASS_INFO" | awk '/minor version:/ {print $3; exit}')"
    if [ "$MAJOR" != "45" ] || [ "$MINOR" != "3" ]; then
        echo "Unexpected Java class version for $class: $MAJOR.$MINOR; expected 45.3." >&2
        exit 1
    fi
done

(
    cd "$DIST_DIR"
    sha256sum AshaAI-Hardware-Test.jar AshaAI-Hardware-Test.jad > SHA256SUMS
)

echo
echo "Build succeeded:"
ls -lh "$APP_JAR" "$APP_JAD" "$DIST_DIR/SHA256SUMS"
echo "MIDlet class version: 45.3"
echo "JAR size in JAD: $JAR_SIZE bytes"
