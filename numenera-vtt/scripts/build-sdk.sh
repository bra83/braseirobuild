#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/sdk
sdk="${ANDROID_HOME:?Android SDK required}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p "$out/classes" "$out/dex" "$out/apk"
src=app/src/main
sed 's@<manifest @<manifest package="br.com.braseiro.cypher" android:versionCode="6" android:versionName="0.10.0-dev" @' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$bt/aapt2" link -0 wav -o "$out/base.apk" -I "$jar" --manifest "$out/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -A "$src/assets"
javac --release 8 -classpath "$jar" -d "$out/classes" "$src/java/br/com/braseiro/cypher/MainActivity.java"
jar cf "$out/classes.jar" -C "$out/classes" .
"$bt/d8" --lib "$jar" --min-api 26 --output "$out/dex" "$out/classes.jar"
(cd "$out/dex" && zip -q -0 ../base.apk classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
keypath="${ANDROID_DEBUG_KEYSTORE:-$out/debug.keystore}"
if [ ! -f "$keypath" ]; then
 keytool -genkeypair -keystore "$keypath" -storepass android -keypass android -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$bt/apksigner" sign --ks "$keypath" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$out/apk/Braseiro_Numenera_0.10.0-dev.apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$out/apk/Braseiro_Numenera_0.10.0-dev.apk"
