#!/usr/bin/env bash
# Execute locally in Termux or another trusted device, NOT in a public CI job.
# Never upload the key, password file or this directory to a repository.
set -euo pipefail
umask 077
repo=bra83/braseirobuild
alias=cyberpunk-red-official-v1
dir="$HOME/.braseiro-signing/cyberpunk-red-v1"
for cmd in openssl gh base64 sha256sum; do
  command -v "$cmd" >/dev/null || { printf 'Instale %s antes de continuar.\n' "$cmd" >&2; exit 1; }
done
gh auth status >/dev/null 2>&1 || gh auth login --hostname github.com --web
# Check ability to list secret names before generating any credentials.
names="$(gh secret list --repo "$repo" --json name --jq '.[].name')"
if [[ ! -d "$dir" ]]; then
  if printf '%s\n' "$names" | grep -Eq '^CPRED_OFFICIAL_(KEYSTORE_B64|KEYSTORE_PASSWORD|CERT_SHA256)$'; then
    echo 'Já há Secrets de assinatura. Recupere a chave existente; não gere outra.' >&2
    exit 1
  fi
  mkdir -p "$dir"
  chmod 700 "$dir"
  openssl rand -hex 32 > "$dir/password"
  openssl req -x509 -newkey rsa:3072 -sha256 -days 36500 \
    -subj '/CN=Braseiro Cyberpunk RED Official v1' \
    -keyout "$dir/private.pem" -out "$dir/certificate.pem" \
    -passout "file:$dir/password"
fi
# Resume a failed export without replacing the original key or certificate.
if [[ ! -s "$dir/official.p12" ]]; then
  for f in password private.pem certificate.pem; do
    test -s "$dir/$f" || { echo 'Chave original incompleta: não regenerar automaticamente.' >&2; exit 1; }
  done
  if printf '%s\n' "$names" | grep -Eq '^CPRED_OFFICIAL_(KEYSTORE_B64|KEYSTORE_PASSWORD|CERT_SHA256)
  test -s "$dir/$f" || { echo 'Diretório incompleto; restaure a chave, não regenere.' >&2; exit 1; }
done
# Validate the actual P12 public certificate against the local certificate.
fingerprint="$(openssl x509 -in "$dir/certificate.pem" -outform DER | sha256sum | cut -d' ' -f1)"
actual="$(openssl pkcs12 -in "$dir/official.p12" -clcerts -nokeys -passin "file:$dir/password" | openssl x509 -outform DER | sha256sum | cut -d' ' -f1)"
test "$actual" = "$fingerprint"
# Refuse replacing an existing lineage without an explicit verified local marker.
if printf '%s\n' "$names" | grep -Eq '^CPRED_OFFICIAL_(KEYSTORE_B64|KEYSTORE_PASSWORD|CERT_SHA256)$'; then
  test -f "$dir/registration-attempt.sha256" && test "$(cat "$dir/registration-attempt.sha256")" = "$fingerprint" || {
    echo 'Secrets existentes sem vínculo local verificável: não sobrescrever.' >&2
    exit 1
  }
fi
printf '%s\n' "$fingerprint" > "$dir/registration-attempt.sha256"
base64 -w0 "$dir/official.p12" | gh secret set CPRED_OFFICIAL_KEYSTORE_B64 --repo "$repo"
tr -d '\r\n' < "$dir/password" | gh secret set CPRED_OFFICIAL_KEYSTORE_PASSWORD --repo "$repo"
printf '%s' "$fingerprint" | gh secret set CPRED_OFFICIAL_CERT_SHA256 --repo "$repo"
echo 'Secrets cadastrados. Faça uma cópia de segurança privada do diretório indicado (incluindo a senha).'
printf 'Diretório: %s\nCertificado público SHA-256: %s\n' "$dir" "$fingerprint"
echo 'Não envie o arquivo P12 ou a senha no chat ou em commits. Reexecute o job de assinatura que falhou.'
; then
    echo 'Secrets já existentes: não substituir chave sem verificar o certificado.' >&2
    exit 1
  fi
  # Independent file descriptors each start at line one, unlike identical file: arguments.
  tmp="$(mktemp "$dir/official.p12.XXXXXX")"
  trap 'rm -f -- "$tmp"' EXIT
  openssl pkcs12 -export -name "$alias" -inkey "$dir/private.pem" \
    -in "$dir/certificate.pem" -out "$tmp" \
    -passin fd:3 -passout fd:4 3< "$dir/password" 4< "$dir/password"
  openssl pkcs12 -in "$tmp" -noout -passin "file:$dir/password"
  mv -- "$tmp" "$dir/official.p12"
  trap - EXIT
fi
for f in password certificate.pem official.p12; do
  test -s "$dir/$f" || { echo 'Diretório incompleto; restaure a chave, não regenere.' >&2; exit 1; }
done
# Validate the actual P12 public certificate against the local certificate.
fingerprint="$(openssl x509 -in "$dir/certificate.pem" -outform DER | sha256sum | cut -d' ' -f1)"
actual="$(openssl pkcs12 -in "$dir/official.p12" -clcerts -nokeys -passin "file:$dir/password" | openssl x509 -outform DER | sha256sum | cut -d' ' -f1)"
test "$actual" = "$fingerprint"
# Refuse replacing an existing lineage without an explicit verified local marker.
if printf '%s\n' "$names" | grep -Eq '^CPRED_OFFICIAL_(KEYSTORE_B64|KEYSTORE_PASSWORD|CERT_SHA256)$'; then
  test -f "$dir/registration-attempt.sha256" && test "$(cat "$dir/registration-attempt.sha256")" = "$fingerprint" || {
    echo 'Secrets existentes sem vínculo local verificável: não sobrescrever.' >&2
    exit 1
  }
fi
printf '%s\n' "$fingerprint" > "$dir/registration-attempt.sha256"
base64 -w0 "$dir/official.p12" | gh secret set CPRED_OFFICIAL_KEYSTORE_B64 --repo "$repo"
tr -d '\r\n' < "$dir/password" | gh secret set CPRED_OFFICIAL_KEYSTORE_PASSWORD --repo "$repo"
printf '%s' "$fingerprint" | gh secret set CPRED_OFFICIAL_CERT_SHA256 --repo "$repo"
echo 'Secrets cadastrados. Faça uma cópia de segurança privada do diretório indicado (incluindo a senha).'
printf 'Diretório: %s\nCertificado público SHA-256: %s\n' "$dir" "$fingerprint"
echo 'Não envie o arquivo P12 ou a senha no chat ou em commits. Reexecute o job de assinatura que falhou.'
