#!/usr/bin/env python3
"""ECO: configure an owner-controlled APK signing key. No patient data or plaintext secrets on disk."""
import argparse
import base64
import getpass
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import warnings

REPO = "bra83/braseirobuild"
BRANCH = "codex/eco-023-takeover-20261125"

def run(args, *, data=None, env=None, capture=False):
    result = subprocess.run(args, input=data, env=env, stdout=subprocess.PIPE if capture else None,
                            stderr=subprocess.PIPE if capture else None, check=False)
    if result.returncode:
        raise RuntimeError(f"Falha em {args[0]} (código {result.returncode}). Nenhuma senha será exibida.")
    return result.stdout

def password(prompt):
    # Never fall back to an echoed password when there is no secure terminal.
    with warnings.catch_warnings():
        warnings.simplefilter("error", getpass.GetPassWarning)
        value = getpass.getpass(prompt)
    if len(value) < 6:
        raise ValueError("Senha do keystore precisa ter pelo menos seis caracteres.")
    return value

def fingerprint(path, storepass, keytool):
    env = dict(os.environ, ECO_LOCAL_STOREPASS=storepass)
    args = [keytool, "-J-Duser.language=en", "-J-Duser.country=US", "-keystore", str(path),
            "-storepass:env", "ECO_LOCAL_STOREPASS", "-alias", "eco"]
    info = run([*args, "-list", "-v"], env=env, capture=True)
    if b"PrivateKeyEntry" not in info:
        raise ValueError("Alias eco não contém uma chave privada.")
    cert = run([*args, "-exportcert"], env=env, capture=True)
    if not cert:
        raise ValueError("Certificado vazio.")
    return hashlib.sha256(cert).hexdigest()

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--keystore", required=True, type=Path, help="Arquivo privado fora de qualquer repositório")
    ap.add_argument("--new-key", action="store_true", help="Criar nova chave; não permite atualização sobre assinatura antiga diferente")
    ap.add_argument("--installed-cert", required=True, help="SHA-256 do APK instalado, ou NONE somente para aparelho sem instalação")
    ap.add_argument("--configure", action="store_true", help="Enviar somente aos secrets do GitHub e fixar certificado")
    ap.add_argument("--dispatch", action="store_true", help="Disparar workflow após configuração")
    a = ap.parse_args()
    if a.dispatch and not a.configure:
        ap.error("--dispatch requer --configure")
    path = a.keystore.expanduser().resolve()
    if any((parent / ".git").exists() for parent in [path.parent, *path.parent.parents]):
        raise ValueError("Use uma pasta privada FORA de qualquer repositório Git.")
    keytool = shutil.which("keytool")
    if not keytool:
        raise ValueError("Instale JDK 17 e coloque keytool no PATH.")
    gh = shutil.which("gh") if a.configure else None
    if a.configure and not gh:
        raise ValueError("Instale GitHub CLI e autentique-se com gh auth login.")
    expected = a.installed_cert.strip().lower().replace(":", "")
    if expected != "none" and not re.fullmatch(r"[0-9a-f]{64}", expected):
        raise ValueError("Informe o SHA-256 completo do certificado instalado.")
    if a.new_key:
        if path.exists():
            raise ValueError("Arquivo já existe; nunca sobrescrever chave.")
        if input("Criar chave NOVA, que pode exigir migração do aplicativo atual? Digite CRIAR: ") != "CRIAR":
            raise ValueError("Cancelado.")
        storepass = password("Nova senha forte do keystore: ")
        if len(storepass) < 16 or storepass != password("Repita a senha: "):
            raise ValueError("A nova senha precisa ter 16 ou mais caracteres e coincidir.")
        keypass = storepass
        path.parent.mkdir(parents=True, exist_ok=True)
        env = dict(os.environ, ECO_LOCAL_STOREPASS=storepass)
        run([keytool, "-genkeypair", "-alias", "eco", "-keyalg", "RSA", "-keysize", "4096",
             "-sigalg", "SHA256withRSA", "-validity", "10000", "-storetype", "PKCS12",
             "-keystore", str(path), "-storepass:env", "ECO_LOCAL_STOREPASS",
             "-keypass:env", "ECO_LOCAL_STOREPASS", "-dname", "CN=ECO APK Signing"], env=env)
        try:
            os.chmod(path, 0o600)
        except OSError:
            pass
    else:
        if not path.is_file():
            raise ValueError("Chave existente não encontrada. Não crie outra automaticamente.")
        storepass = password("Senha do keystore existente: ")
        keypass = storepass
        if a.configure:
            with warnings.catch_warnings():
                warnings.simplefilter("error", getpass.GetPassWarning)
                entered = getpass.getpass("Senha da chave eco (Enter se igual): ")
            if entered:
                keypass = entered
    cert = fingerprint(path, storepass, keytool)
    print("Certificado SHA-256:", cert)
    if expected != "none" and cert != expected:
        print("BLOQUEIO: certificado diferente. A atualização direta é impossível.")
        print("Não remova o aplicativo atual. Preserve backup integral e comprove restauração em ambiente separado.")
        if a.configure and input("Confirma que esta é uma chave NOVA para migração futura, NÃO uma atualização direta? Digite MIGRACAO: ") != "MIGRACAO":
            raise ValueError("Configuração cancelada.")
    elif expected == "none":
        print("Certificado instalado não fornecido; nenhuma compatibilidade de atualização demonstrada.")
    else:
        print("Certificado coincide com o informado. Ainda é necessário testar a atualização.")
    if not a.configure:
        print("Inspeção concluída. Nenhuma configuração do GitHub alterada.")
        return
    run([gh, "auth", "status"])
    if input("Confirma configurar os secrets de " + REPO + "? Digite ECO: ") != "ECO":
        raise ValueError("Cancelado.")
    # Stdin, never password in command-line arguments or files.
    # The certificate pin is written first: mixed or incomplete secrets fail closed in CI.
    run([gh, "variable", "set", "ECO_CERT_SHA256", "--repo", REPO, "--body", cert])
    for name, value in [
        ("ECO_KEYSTORE_PASSWORD", storepass.encode()),
        ("ECO_KEY_PASSWORD", keypass.encode()),
        ("ECO_KEYSTORE_B64", base64.b64encode(path.read_bytes())),
    ]:
        run([gh, "secret", "set", name, "--repo", REPO], data=value)
    print("Configuração enviada. Guarde duas cópias cifradas da chave e a senha em local separado.")
    if a.dispatch:
        run([gh, "workflow", "run", "tutor-clinico-android.yml", "--repo", REPO, "--ref", BRANCH])
        print("Workflow solicitado; verifique o resultado da assinatura e do CI.")
    print("A configuração não autoriza desinstalar o ECO atual.")

if __name__ == "__main__":
    try:
        main()
    except (Exception, KeyboardInterrupt) as exc:
        print("INTERROMPIDO:", str(exc), file=sys.stderr)
        sys.exit(1)
