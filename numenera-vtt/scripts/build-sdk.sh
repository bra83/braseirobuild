#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/sdk
sdk="${ANDROID_HOME:?Android SDK required}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p "$out/classes" "$out/dex" "$out/apk"
src=app/src/main
# Private release assets never enter git. QA-only packages require an explicit opt-in.
assets="$out/assets"
rm -rf "$assets"
cp -a "$src/assets" "$assets"
if [ -n "${NUMENERA_ATLAS_PACK:-}" ]; then
 node scripts/prepare-atlas.cjs "$NUMENERA_ATLAS_PACK" "$assets/atlas-preloaded.js"
elif [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then
 echo "APK bloqueado: informe NUMENERA_ATLAS_PACK com o pacote privado validado." >&2; exit 1
fi
sed 's@<manifest @<manifest package="br.com.braseiro.cypher" android:versionCode="7" android:versionName="0.10.0-dev" @' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$bt/aapt2" link -0 wav -o "$out/base.apk" -I "$jar" --manifest "$out/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -A "$assets"
javac --release 8 -classpath "$jar" -d "$out/classes" "$src/java/br/com/braseiro/cypher/MainActivity.java"
jar cf "$out/classes.jar" -C "$out/classes" .
"$bt/d8" --lib "$jar" --min-api 26 --output "$out/dex" "$out/classes.jar"
(cd "$out/dex" && zip -q -0 ../base.apk classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
keypath="${ANDROID_DEBUG_KEYSTORE:-$out/debug.keystore}"
if [ ! -f "$keypath" ]; then
 if [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then echo "APK bloqueado: chave de assinatura original ausente." >&2; exit 1; fi
 keytool -genkeypair -keystore "$keypath" -storepass android -keypass android -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$bt/apksigner" sign --ks "$keypath" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$out/apk/Braseiro_Numenera_0.10.0-dev.apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$out/apk/Braseiro_Numenera_0.10.0-dev.apk"
