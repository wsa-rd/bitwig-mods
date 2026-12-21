"""Build the Shape companion mod (Patchbay / BML) and run BML's offline check.

    python mod/build.py            build into build/mod/<mod id>
    python mod/build.py --check    build, then BML's offline check against your Bitwig (prints PREPARE_OK)
    python mod/build.py --install  build, check, then copy into your BML install's mods folder (Bitwig closed)

Reads ../mod.json (the manifest; its mod.id names the mod), build.json, src/ and ../README.md. The compile jar
is made from your own Bitwig install into ../build/ and is never shipped. Paths outside this repository come
from the environment variables below (../BUILDING.md).
"""
import json, os, shutil, subprocess, sys
from pathlib import Path


def setting(name, default):
    return Path(os.path.expandvars(os.environ.get(name, default)))


HERE = Path(__file__).resolve().parent                      # shape/mod
PRODUCT = HERE.parent                                       # shape
MANIFEST = PRODUCT / 'mod.json'
MOD_ID = json.loads(MANIFEST.read_text(encoding='utf-8'))['mod']['id']
BUILD = PRODUCT / 'build'
OUT_ROOT = BUILD / 'mod'
OUT = OUT_ROOT / MOD_ID
WORK = BUILD / 'work'
COMPILE_JAR = BUILD / 'bitwig-compile.jar'
LICENSE = PRODUCT.parent / 'LICENSE'

JDK = setting('SHAPE_JDK', r'C:\Program Files\Zulu\zulu-25\bin')
BML = setting('SHAPE_BML', r'%LOCALAPPDATA%\PatchbayLauncher\installs\BML-0.36.0-dev.17-windows')
BITWIG_BIN = setting('SHAPE_BITWIG', r'C:\Program Files\Bitwig Studio') / 'bin'
BITWIG_JAR = BITWIG_BIN / 'bitwig.jar'
LIBS_JAR = BITWIG_BIN / 'libs.jar'
KIT = BML / 'modkit'


def run(*args):
    print('>', ' '.join(str(a) for a in args))
    result = subprocess.run([str(a) for a in args], capture_output=True, text=True)
    sys.stdout.write(result.stdout)
    sys.stderr.write(result.stderr)
    if result.returncode:
        sys.exit(f'step failed ({result.returncode})')
    return result.stdout


def target_id(target, targets):
    for key, value in targets.items():
        if value == target:
            return key
    base = target['class'] if target['kind'] == 'class' else target['owner'] + '.' + target['name']
    base = base.replace('/', '.').replace('$', '_')
    base = ''.join(c for c in base if c.isalnum() or c in '_.-')
    key, n = base, 2
    while key in targets:
        key, n = f'{base}-{n}', n + 1
    targets[key] = target
    return key


def finished_manifest(source, hooks_json):
    manifest = json.loads(source.read_text(encoding='utf-8'))
    hooks = json.loads(hooks_json.read_text(encoding='utf-8'))
    targets = manifest.setdefault('targets', {})
    out_hooks = manifest.setdefault('hooks', [])
    for hook in hooks.get('hooks', []):
        entry = {'id': hook['id'], 'target': target_id(hook['target'], targets), 'transform': hook['transform']}
        if 'returns' in hook:
            entry['returns'] = hook['returns']
        if 'method_from' in hook:
            entry['method'] = {'from_target': target_id(hook['method_from'], targets)}
            entry['body'] = {'template': hook['body']}
        if 'match' in hook:
            match = hook['match']
            if 'target' in match:
                entry['match'] = {'opcode': match['opcode'], 'target': target_id(match['target'], targets),
                                  'occurrence': match['occurrence']}
            else:
                entry['match'] = {k: match[k] for k in ('opcode', 'owner', 'name', 'descriptor', 'occurrence')
                                  if k in match}
        entry['bridge'] = hook['bridge']
        out_hooks.append(entry)
    if hooks.get('hook_classes'):
        manifest['helper'] = {'jar': 'helper.jar', 'class': hooks['hook_classes'][0]}
    fields = []
    for field in hooks.get('fields', []):
        owner = target_id({'kind': 'class', 'class': field['owner']}, targets)
        fields.append({'id': field['id'], 'owner': owner, 'name': field['name'], 'descriptor': field['descriptor']})
    if fields:
        manifest['fields'] = fields
    opens = sorted({target_id(a, targets) for a in hooks.get('access', [])})
    if opens:
        manifest['opens'] = opens
    order = ['manifest_version', 'mod', 'built_against', 'helper', 'targets', 'hooks', 'fields', 'opens']
    return {k: manifest[k] for k in order if k in manifest} | {k: v for k, v in manifest.items() if k not in order}


def staged_sources():
    """src/ keeps the .java files flat; javac and the mod folder get them in their package folders."""
    staged = WORK / 'src'
    for java in sorted((HERE / 'src').glob('*.java')):
        package = next(line.split()[1].rstrip(';') for line in java.read_text(encoding='utf-8').splitlines()
                       if line.startswith('package '))
        target = staged.joinpath(*package.split('.'), java.name)
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(java, target)
    return staged


def build():
    shutil.rmtree(WORK, ignore_errors=True)
    shutil.rmtree(OUT, ignore_errors=True)
    (WORK / 'classes').mkdir(parents=True)
    OUT.mkdir(parents=True)
    if not COMPILE_JAR.exists() or COMPILE_JAR.stat().st_mtime < BITWIG_JAR.stat().st_mtime:
        run(JDK / 'java.exe', '-jar', KIT / 'bml-modkit.jar', 'compile-jar', BITWIG_JAR, COMPILE_JAR)
    deps = []
    for spec in json.loads((HERE / 'build.json').read_text())['classpath_mods']:
        jar = BML / 'mods' / spec.split('@')[0] / 'helper.jar'
        if not jar.exists():
            sys.exit(f'missing framework jar: {jar}')
        deps.append(jar)
    classpath = ';'.join(str(p) for p in [COMPILE_JAR, LIBS_JAR, KIT / 'bml-api.jar', *deps])
    src = staged_sources()
    sources = sorted(str(p) for p in src.rglob('*.java'))
    run(JDK / 'javac.exe', '--release', '21', '-proc:none', '-encoding', 'UTF-8', '-implicit:none',
        '-Xlint:all,-serial,-processing', '-sourcepath', src, '-cp', classpath, '-d', WORK / 'classes',
        *sources)
    run(JDK / 'java.exe', '-jar', KIT / 'bml-modkit.jar', 'finish', WORK / 'classes', WORK / 'hooks.json',
        BITWIG_JAR, LIBS_JAR, *deps)
    run(JDK / 'jar.exe', '--create', '--file', OUT / 'helper.jar', '-C', WORK / 'classes', '.')
    manifest = finished_manifest(MANIFEST, WORK / 'hooks.json')
    (OUT / 'mod.json').write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    shutil.copy2(PRODUCT / 'README.md', OUT / 'README.md')
    if LICENSE.exists():
        shutil.copy2(LICENSE, OUT / 'LICENSE')
    shutil.copytree(src, OUT / 'src')
    shutil.copy2(HERE / 'build.json', OUT / 'build.json')
    print('BUILD_OK', OUT)


def check():
    """BML's offline preparer, run from a copy of its loader: the installed one is locked while Bitwig runs."""
    folder = OUT_ROOT / 'check-mods'
    shutil.rmtree(folder, ignore_errors=True)
    folder.mkdir(parents=True)
    shutil.copytree(OUT, folder / MOD_ID)
    for spec in json.loads((HERE / 'build.json').read_text())['classpath_mods']:
        framework = spec.split('@')[0]
        shutil.copytree(BML / 'mods' / framework, folder / framework)
    loader_copy = BUILD / 'bml-check'
    if not (loader_copy / 'maps').exists():
        loader_copy.mkdir(parents=True, exist_ok=True)
        for name in ('maps', 'components'):
            subprocess.run(['cmd', '/c', 'mklink', '/J', str(loader_copy / name), str(BML / name)], check=True,
                           capture_output=True)
    shutil.rmtree(loader_copy / 'loader', ignore_errors=True)
    shutil.copytree(BML / 'loader', loader_copy / 'loader')
    out = run(loader_copy / 'loader' / 'prepare-mod.cmd', BITWIG_BIN, folder)
    if 'PREPARE_OK' not in out:
        sys.exit('offline check did not print PREPARE_OK')


def install():
    dest = BML / 'mods' / MOD_ID
    shutil.rmtree(dest, ignore_errors=True)
    shutil.copytree(OUT, dest)
    print('INSTALLED', dest)


if __name__ == '__main__':
    build()
    if '--check' in sys.argv or '--install' in sys.argv:
        check()
    if '--install' in sys.argv:
        install()
