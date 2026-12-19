#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK directory}"
tools="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"

if [[ -n "${ECJ_JAR:-}" ]]; then
    compiler=(java -jar "$ECJ_JAR")
else
    compiler=(javac)
fi

mkdir -p build/classes build/dex
"${compiler[@]}" -encoding UTF-8 -source 8 -target 8 -classpath "$platform" -d build/classes src/MainActivity.java
"$tools/d8" --lib "$platform" --min-api 23 --output build/dex \
    build/classes/com/justawesome360/comingsoon/MainActivity.class
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml -o build/unsigned.apk
zip -q -j build/unsigned.apk build/dex/classes.dex
"$tools/zipalign" -f 4 build/unsigned.apk build/aligned.apk

: "${APK_KEYSTORE:?Set APK_KEYSTORE to the signing keystore path}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS to the signing key alias}"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" \
    --out build/hour-back-1.0.1.apk build/aligned.apk
"$tools/apksigner" verify build/hour-back-1.0.1.apk
