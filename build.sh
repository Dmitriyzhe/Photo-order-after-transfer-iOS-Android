#!/usr/bin/env bash
# Builds out/PhotoOrder.apk without Gradle.
# Needs: JDK 17+ (JAVA_HOME or java on PATH) and the Android SDK (ANDROID_HOME or ANDROID_SDK_ROOT)
# with build-tools and an android-34+ platform installed.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$SDK" ] || { echo "Set ANDROID_HOME to your Android SDK folder"; exit 1; }
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
PLATFORM="$SDK/platforms/$(ls "$SDK/platforms" | sort -V | tail -1)"
JBIN="${JAVA_HOME:+$JAVA_HOME/bin/}"

# Windows (Git Bash) tools have .exe / .bat suffixes and need Windows paths
exe() { if [ -f "$1.exe" ]; then echo "$1.exe"; elif [ -f "$1.bat" ]; then echo "$1.bat"; else echo "$1"; fi; }
winpath() { if command -v cygpath >/dev/null; then cygpath -w "$1"; else echo "$1"; fi; }
JAR=$(winpath "$PLATFORM/android.jar")
KS="${KEYSTORE:-release.jks}"
KS_PASS="${KEYSTORE_PASS:-photoorder}"

rm -rf out && mkdir -p out/classes out/dex
"$(exe "$BT/aapt2")" link -o out/base.apk -I "$JAR" --manifest app/AndroidManifest.xml \
  --min-sdk-version 30 --target-sdk-version 34
"$(exe "${JBIN}javac")" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$JAR" \
  -d out/classes $(find app/src -name '*.java')
"$(exe "$BT/d8")" --release --min-api 30 --lib "$JAR" --output out/dex $(find out/classes -name '*.class')
cp out/base.apk out/unsigned.apk
(cd out/dex && "$(exe "${JBIN}jar")" -u -M -f ../unsigned.apk classes.dex)
"$(exe "$BT/zipalign")" -f -p 4 out/unsigned.apk out/aligned.apk
[ -f "$KS" ] || "$(exe "${JBIN}keytool")" -genkeypair -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
  -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=PhotoOrder" >/dev/null 2>&1
"$(exe "$BT/apksigner")" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out out/PhotoOrder.apk out/aligned.apk
"$(exe "$BT/apksigner")" verify out/PhotoOrder.apk
echo "Built: out/PhotoOrder.apk"
