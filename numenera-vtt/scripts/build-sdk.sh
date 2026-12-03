#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/sdk
sdk="${ANDROID_HOME:?Android SDK required}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p "$out/apk"
rm -rf "$out/classes" "$out/dex"
mkdir -p "$out/classes" "$out/dex"
keypath="${ANDROID_DEBUG_KEYSTORE:-$out/debug.keystore}"
if [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then
 test -n "${ANDROID_DEBUG_KEYSTORE:-}" && test -f "$keypath" || { echo "APK bloqueado: informe a chave original." >&2; exit 1; }
 expected="$(printf "%s" "${NUMENERA_SIGNER_SHA256:-}" | tr -d ":" | tr "[:upper:]" "[:lower:]")"
 [[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "APK bloqueado: informe a impressão SHA-256 do certificado instalado em NUMENERA_SIGNER_SHA256." >&2; exit 1; }
 actual="$(keytool -exportcert -keystore "$keypath" -storepass android -alias androiddebugkey | sha256sum | cut -d " " -f1)"
 test "$actual" = "$expected" || { echo "APK bloqueado: certificado da chave não corresponde ao instalado." >&2; exit 1; }
fi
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
if [ -n "${NUMENERA_AUDIO_PACK:-}" ]; then
 node scripts/prepare-audio.cjs "$NUMENERA_AUDIO_PACK" "$assets"
elif [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then
 echo "APK bloqueado: informe NUMENERA_AUDIO_PACK com as gravações privadas." >&2; exit 1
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
"$bt/apksigner" verify --verbose --print-certs "$out/apk/Braseiro_Numenera_0.10.0-dev.apk"
if [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then
 signed="$("$bt/apksigner" verify --print-certs "$out/apk/Braseiro_Numenera_0.10.0-dev.apk" | sed -n "s/^Signer #1 certificate SHA-256 digest: //p")"
 test "$signed" = "$expected" || { rm -f "$out/apk/Braseiro_Numenera_0.10.0-dev.apk"; echo "Certificado final incorreto." >&2; exit 1; }
fi
