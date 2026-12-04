#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=build/sdk
qa="${NUMENERA_QA_LITE:-0}"
if [ "$qa" = "1" ]; then out=build/sdk-qa; fi
mode="${1:-build}"
case "$mode" in build|--preflight) ;; *) echo "Uso: build-sdk.sh [--preflight]" >&2; exit 2;; esac
alias="${NUMENERA_KEY_ALIAS:-androiddebugkey}"
export NUMENERA_STORE_PASS="${NUMENERA_STORE_PASS:-android}"
export NUMENERA_KEY_PASS="${NUMENERA_KEY_PASS:-$NUMENERA_STORE_PASS}"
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
 if [ -n "${NUMENERA_PREVIOUS_APK:-}" ]; then
  test -f "$NUMENERA_PREVIOUS_APK" || { echo "APK anterior não encontrado." >&2; exit 1; }
  info="$("$bt/aapt" dump badging "$NUMENERA_PREVIOUS_APK" | sed -n '/^package:/p')"
  [[ "$info" == *"name='br.com.braseiro.cypher'"* ]] || { echo "Pacote Android anterior incompatível." >&2; exit 1; }
  version="$(printf "%s" "$info" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p")"
  [[ "$version" =~ ^[0-9]+$ ]] && [ "$version" -lt 11 ] || { echo "VersionCode novo precisa superar o APK anterior." >&2; exit 1; }
  prior="$("$bt/apksigner" verify --print-certs "$NUMENERA_PREVIOUS_APK" | sed -n "s/^Signer #1 certificate SHA-256 digest: //p")"
  if [ -n "$expected" ] && [ "$expected" != "$prior" ]; then echo "Certificado informado não corresponde ao APK anterior." >&2; exit 1; fi
  expected="$prior"
 fi
 [[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "APK bloqueado: informe a impressão SHA-256 do certificado instalado em NUMENERA_SIGNER_SHA256." >&2; exit 1; }
 actual="$(keytool -exportcert -keystore "$keypath" -storepass:env NUMENERA_STORE_PASS -alias "$alias" | sha256sum | cut -d " " -f1)"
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
if [ "$mode" = "--preflight" ]; then echo "Pré-validação concluída; nenhum APK compilado."; exit 0; fi
filename=Braseiro_Numenera_0.10.0-dev.apk
if [ "$qa" = "1" ]; then filename=Braseiro_Numenera_QA_NAO_DISTRIBUIR.apk; fi
final="$out/apk/$filename"
tmp="$out/signed-pending.apk"
rm -f "$final" "$tmp"
trap 'rm -f "$tmp"' EXIT
sed 's@<manifest @<manifest package="br.com.braseiro.cypher" android:versionCode="11" android:versionName="0.10.0-rc5" @' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$bt/aapt2" compile --dir "$src/res" -o "$out/launcher.zip"
"$bt/aapt2" link -0 wav -o "$out/base.apk" -I "$jar" --manifest "$out/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -A "$assets" "$out/launcher.zip"
"$bt/aapt" dump badging "$out/base.apk" > "$out/badging.txt"
"$bt/aapt" dump xmltree "$out/base.apk" AndroidManifest.xml > "$out/manifest-tree.txt"
grep -E 'android:icon.*=@0x' "$out/manifest-tree.txt"
unzip -Z1 "$out/base.apk" | grep -F 'ic_launcher.xml'
javac --release 8 -classpath "$jar" -d "$out/classes" "$src/java/br/com/braseiro/cypher/MainActivity.java"
jar cf "$out/classes.jar" -C "$out/classes" .
"$bt/d8" --lib "$jar" --min-api 26 --output "$out/dex" "$out/classes.jar"
(cd "$out/dex" && zip -q -0 ../base.apk classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
keypath="${ANDROID_DEBUG_KEYSTORE:-$out/debug.keystore}"
if [ ! -f "$keypath" ]; then
 if [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then echo "APK bloqueado: chave de assinatura original ausente." >&2; exit 1; fi
 keytool -genkeypair -keystore "$keypath" -storepass:env NUMENERA_STORE_PASS -keypass:env NUMENERA_KEY_PASS -alias "$alias" -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$bt/apksigner" sign --ks "$keypath" --ks-key-alias "$alias" --ks-pass env:NUMENERA_STORE_PASS --key-pass env:NUMENERA_KEY_PASS --out "$tmp" "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$tmp"
if [ "${NUMENERA_QA_LITE:-0}" != "1" ]; then
 signed="$("$bt/apksigner" verify --print-certs "$tmp" | sed -n "s/^Signer #1 certificate SHA-256 digest: //p")"
 test "$signed" = "$expected" || { rm -f "$tmp"; echo "Certificado final incorreto." >&2; exit 1; }
fi

mv "$tmp" "$final"
sha256sum "$final"
