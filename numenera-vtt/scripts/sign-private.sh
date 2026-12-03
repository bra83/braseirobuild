#!/usr/bin/env bash
# Private delivery, using the existing Braseiro development signer. Never upload private assets or signing material to public artifacts.
set -euo pipefail
cd "$(dirname "$0")/.."
[ "$#" -eq 2 ] || { echo "Uso: sign-private.sh entrada.apk saida.apk" >&2; exit 2; }
input="$(realpath "$1")"; output="$(realpath -m "$2")"
[ "$input" != "$output" ] || { echo "Entrada e saída devem ser diferentes." >&2; exit 2; }
[ -f "$input" ] || exit 2
signer="${NUMENERA_APKSIGNER_JAR:-${ANDROID_HOME:-}/build-tools/35.0.0/lib/apksigner.jar}"
test -f "$signer"
expected=6aa87a24a2eb4762c3f493c9d5fddbf10b60cc8659a90423aed7cde8ae582bd3
umask 077
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
# Prefer an explicitly provisioned local stable signer. Existing shared development key is a compatibility fallback.
if [ -n "${BRASEIRO_STABLE_KEYSTORE:-}" ]; then key="$BRASEIRO_STABLE_KEYSTORE"
else
 key="$temp/stable.p12"
 base64 -d ../build-signing/braseiro-stable-debug.keystore.b64 > "$key"
fi
export NUMENERA_STORE_PASS="${NUMENERA_STORE_PASS:-android}"
actual="$(keytool -exportcert -keystore "$key" -storepass:env NUMENERA_STORE_PASS -alias androiddebugkey | sha256sum | cut -d' ' -f1)"
test "$actual" = "$expected" || { echo "Certificado Braseiro divergente." >&2; exit 1; }
python3 - "$input" <<'PY'
import sys,zipfile,json
with zipfile.ZipFile(sys.argv[1]) as z:
 assert z.testzip() is None
 a=z.read('assets/atlas-preloaded.js').decode()
 atlas=json.loads(a.split('=',1)[1].strip().rstrip(';'))
 assert sum(len(r['atlas']['hexes']) for r in atlas['regions'])>=8000
 assert len([n for n in z.namelist() if n.startswith('assets/audio/private/track-')])>=8
 assert 'classes.dex' in z.namelist()
PY
java -jar "$signer" sign --ks "$key" --ks-pass env:NUMENERA_STORE_PASS --ks-key-alias androiddebugkey --out "$temp/signed.apk" "$input"
proof="$(java -jar "$signer" verify --verbose --print-certs "$temp/signed.apk")"
printf '%s\n' "$proof"
grep -Fx "Signer #1 certificate SHA-256 digest: $expected" <<< "$proof" >/dev/null
grep -Fx 'Verified using v2 scheme (APK Signature Scheme v2): true' <<< "$proof" >/dev/null
mv "$temp/signed.apk" "$output"
sha256sum "$output"
