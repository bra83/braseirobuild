#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:?Android SDK required}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
src=app/src/main
out=build/unsigned-public
rm -rf "$out"
mkdir -p "$out/classes" "$out/dex" "$out/handoff/scripts" "$out/handoff/app/src/main/assets"
# Only public assets. No private map, audio recordings or signer are used here.
sed 's@<manifest @<manifest package="br.com.braseiro.cypher" android:versionCode="11" android:versionName="0.10.0-rc5" @' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$bt/aapt2" compile --dir "$src/res" -o "$out/launcher.zip"
"$bt/aapt2" link -0 wav -o "$out/base.apk" -I "$jar" --manifest "$out/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -A "$src/assets" "$out/launcher.zip"
"$bt/aapt" dump badging "$out/base.apk" > "$out/badging.txt"
"$bt/aapt" dump xmltree "$out/base.apk" AndroidManifest.xml > "$out/manifest-tree.txt"
grep -E 'android:icon.*=@0x' "$out/manifest-tree.txt"
unzip -Z1 "$out/base.apk" | grep -F 'ic_launcher.xml'
javac --release 8 -classpath "$jar" -d "$out/classes" "$src/java/br/com/braseiro/cypher/MainActivity.java"
jar cf "$out/classes.jar" -C "$out/classes" .
"$bt/d8" --lib "$jar" --min-api 26 --output "$out/dex" "$out/classes.jar"
(cd "$out/dex" && zip -q -0 ../base.apk classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/handoff/base-SEM-ASSINATURA.apk"
"$bt/zipalign" -c 4 "$out/handoff/base-SEM-ASSINATURA.apk"
cp scripts/prepare-atlas.cjs scripts/prepare-audio.cjs scripts/assemble-private.py "$out/handoff/scripts/"
cp "$src/assets/atlas-core.js" "$out/handoff/app/src/main/assets/"
cp "$bt/lib/apksigner.jar" "$out/handoff/scripts/apksigner.jar"
git rev-parse HEAD > "$out/handoff/COMMIT.txt"
(cd "$out/handoff" && sha256sum base-SEM-ASSINATURA.apk > SHA256SUMS.txt)
