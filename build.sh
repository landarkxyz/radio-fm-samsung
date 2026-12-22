#!/usr/bin/env bash
# Build RadioFM-v10.apk — radio FM offline untuk Samsung berchip FM
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
CHART="$ROOT/../chart-apk"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$CHART/toolchain/jdk17" ]; then
  export JAVA_HOME="$CHART/toolchain/jdk17"
fi
if [ -n "${JAVA_HOME:-}" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$CHART/toolchain/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
APP="$ROOT/app"
BUILD="$ROOT/build"
OUT="$ROOT/RadioFM-v10.apk"
KS="$ROOT/radiofm.keystore"
PWFILE="$ROOT/keystore-password.txt"

if [ ! -f "$KS" ]; then
  if [ ! -f "$PWFILE" ]; then
    head -c 24 /dev/urandom | base64 | tr -d '/+=' > "$PWFILE"
    chmod 600 "$PWFILE"
  fi
  keytool -genkeypair -keystore "$KS" -alias radiofm -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$(cat "$PWFILE")" -keypass "$(cat "$PWFILE")" \
    -dname "CN=Radio FM, O=Landark, C=ID" >/dev/null 2>&1
  chmod 600 "$KS"
fi
PW="$(cat "$PWFILE")"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

"$BT/aapt2" compile --dir "$APP/res" -o "$BUILD/compiled.zip"
"$BT/aapt2" link -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  -o "$BUILD/unsigned.apk" \
  "$BUILD/compiled.zip"

find "$APP/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$BUILD/dex" @"$BUILD/classes.txt"

cp "$BUILD/unsigned.apk" "$BUILD/withdex.apk"
(cd "$BUILD/dex" && zip -q "$BUILD/withdex.apk" classes*.dex)

"$BT/zipalign" -f 4 "$BUILD/withdex.apk" "$BUILD/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-key-alias radiofm \
  --ks-pass "pass:$PW" --key-pass "pass:$PW" \
  --out "$OUT" "$BUILD/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT"

echo "OK: $OUT ($(stat -c%s "$OUT") byte)"
sha256sum "$OUT"
"$BT/aapt2" dump badging "$OUT" > "$BUILD/badging.txt"
head -6 "$BUILD/badging.txt"
