#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK directory}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to the signing keystore path}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS to the signing key alias}"
tools="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
output="build/hour-back-$version.apk"

if [[ -n "${ECJ_JAR:-}" ]]; then
    compiler=(java -jar "$ECJ_JAR")
else
    compiler=(javac)
fi

mkdir -p build
scratch=$(mktemp -d build/compile.XXXXXXXX)
trap 'rm -rf -- "$scratch"' EXIT
mkdir -p "$scratch/generated" "$scratch/classes" "$scratch/dex"

"$tools/aapt2" compile --dir res -o "$scratch/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java "$scratch/generated" \
    -o "$scratch/unsigned.apk" "$scratch/resources.zip"
mapfile -t sources < <(find src "$scratch/generated" -name '*.java' | sort)
"${compiler[@]}" -encoding UTF-8 -source 8 -target 8 -classpath "$platform" -d "$scratch/classes" "${sources[@]}"
class_archive="$PWD/$scratch/classes.jar"
(cd "$scratch/classes" && zip -qr "$class_archive" .)
"$tools/d8" --lib "$platform" --min-api 23 --output "$scratch/dex" "$scratch/classes.jar"
apk="$PWD/$scratch/unsigned.apk"
(cd "$scratch/dex" && zip -q "$apk" classes*.dex)
"$tools/zipalign" -f 4 "$scratch/unsigned.apk" "$scratch/aligned.apk"
"$tools/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" \
    --out "$scratch/signed.apk" "$scratch/aligned.apk"
"$tools/apksigner" verify "$scratch/signed.apk"
mv -- "$scratch/signed.apk" "$output"
printf '%s\n' "$output"
