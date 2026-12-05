#!/usr/bin/env python3
"""Valida a RC13 corrigida a partir do APK original, sem gerar APK.
Uso: python verify_rc13.py APK HANDOFF.zip OVERLAY PASTA_NOVA [--browser]
Requer Python 3.10+, Node 22+; --browser requer Playwright e Chromium.
"""
import argparse, hashlib, json, os, re, subprocess, sys, zipfile
from pathlib import Path, PurePosixPath

HANDOFF_SHA = 'ee81cba9fc5bc5744e733f8286f2a49c5b5f922514617027331d8ca66824eed8'
BROWSER_TESTS = ('antigravity_abilities_browser.py','area_barrier_browser.py','press_browser.py','media_resume_browser.py','tts_cancel_browser.py','tts_bridge_browser.py','regional_continuity_browser.py','presence_parity_browser.py','native_table_parity_browser.py','master_transport_browser.py','physical_dice_browser.py','martial_moves_browser.py','cypher_consequences_browser.py','browser_audit_smoke.py','rc11_acceptance.py','android_store_prompt_browser.py','kokoro_continuity_browser.py')

def sha(data):
    return hashlib.sha256(data).hexdigest()

def verify(data, expected, label):
    if sha(data) != expected:
        raise ValueError(f'SHA-256 divergente: {label}')


def safe_path(name):
    p = PurePosixPath(name)
    if p.is_absolute() or '..' in p.parts or '\\' in name or not p.parts:
        raise ValueError(f'Caminho inválido: {name}')
    return p


def write(root, name, data):
    target = root.joinpath(*safe_path(name).parts)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)


def run(cmd, root, logfile, env):
    with logfile.open('w', encoding='utf-8') as log:
        result = subprocess.run(cmd, cwd=root, env=env, stdout=log, stderr=subprocess.STDOUT, timeout=180, check=False)
    if result.returncode:
        raise RuntimeError(f'Falha ({result.returncode}): {logfile}')
    print(f'PASS {logfile.name}', flush=True)


def stage(apk, handoff, overlay, root):
    manifest = json.loads((overlay/'manifest.json').read_text(encoding='utf-8'))
    verify(apk.read_bytes(), manifest['baseApkSha256'], 'APK original')
    verify(handoff.read_bytes(), HANDOFF_SHA, 'handoff')
    patches = {}
    for name, expected in manifest['files'].items():
        path = safe_path(name)
        if path.parts[0] not in ('assets','tests'):
            raise ValueError(f'Arquivo fora do overlay: {name}')
        data = overlay.joinpath(*path.parts).read_bytes()
        verify(data, expected, name)
        patches[name] = data
    # Não usar assets de versões anteriores nem extrair código nativo do handoff.
    with zipfile.ZipFile(apk) as z, zipfile.ZipFile(handoff) as h:
        if len(z.namelist()) != len(set(z.namelist())) or len(h.namelist()) != len(set(h.namelist())):
            raise ValueError('ZIP com entradas duplicadas')
        for name, expected in manifest['baseAssets'].items():
            verify(z.read(name), expected, f'base/{name}')
        if set(manifest['baseAssets']) != {k for k in patches if k.startswith('assets/')}:
            raise ValueError('Lista de assets base não corresponde ao overlay')
        root.mkdir(parents=True, exist_ok=False)
        for name in z.namelist():
            if name.startswith('assets/') and not name.endswith('/'):
                write(root, name, patches.get(name, z.read(name)))
        for name in h.namelist():
            if name.startswith('runtime/tests/') and name.endswith(('.py','.cjs')):
                write(root, name.removeprefix('runtime/'), h.read(name))
        for name in ('prepare-atlas.cjs','prepare-audio.cjs'):
            write(root, f'scripts/{name}', h.read(f'runtime/scripts/{name}'))
    for name, data in patches.items():
        if name.startswith('tests/'):
            write(root, name, data)
    (root/'app/src/main').mkdir(parents=True)
    (root/'app/src/main/assets').symlink_to('../../../assets', target_is_directory=True)
    (root/'tests/assets').symlink_to('../assets', target_is_directory=True)
    return manifest


def main():
    p = argparse.ArgumentParser(description=__doc__)
    for key in ('apk','handoff','overlay','output'):
        p.add_argument(key, type=Path)
    p.add_argument('--browser', action='store_true')
    a = p.parse_args()
    root = a.output.resolve()
    manifest = stage(a.apk.resolve(), a.handoff.resolve(), a.overlay.resolve(), root)
    logs = root/'qa'; logs.mkdir()
    env = dict(os.environ, ASSET_ROOT=str(root/'assets'), NUMENERA_ASSETS=str(root/'assets'))
    run(['node','--test', *[str(t) for t in sorted((root/'tests').glob('*.test.cjs'))]], root, logs/'node.log', env)
    text = (logs/'node.log').read_text()
    match = re.search(r'^# pass (\d+)$', text, re.M)
    failures = re.search(r'^# fail (\d+)$', text, re.M)
    skipped = re.search(r'^# skipped (\d+)$', text, re.M)
    cancelled = re.search(r'^# cancelled (\d+)$', text, re.M)
    total = re.search(r'^# tests (\d+)$', text, re.M)
    if not match or int(match[1]) != manifest['testCount'] or not total or int(total[1]) != int(match[1]) or not failures or int(failures[1]) != 0 or not skipped or int(skipped[1]) != 0 or not cancelled or int(cancelled[1]) != 0:
        raise RuntimeError('Contagem de testes incompatível com o manifesto')
    if a.browser:
        for name in BROWSER_TESTS:
            run([sys.executable, str(root/'tests'/name)], root, logs/(name+'.log'), env)
    print(f'Validação concluída: {match[1]} testes Node; navegador={a.browser}. Nenhum APK gerado.', flush=True)
    print('Android físico, API Gemini e assinatura não são validados por este script.')


if __name__ == '__main__':
    main()
