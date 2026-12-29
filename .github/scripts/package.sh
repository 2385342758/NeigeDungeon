#!/usr/bin/env bash
set -euo pipefail

version=$(sed -n 's/^version=//p' gradle.properties | tr -d '\r')
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid version" >&2; exit 1; }
mkdir -p build/release
"${PYTHON:-python3}" - "$version" <<'PY'
from pathlib import Path
import sys
from zipfile import ZipFile, ZIP_DEFLATED
from shutil import copyfile

version = sys.argv[1]
out = Path('build/release')
for mc, module, major in [('1.20.1', 'server-1201', 61), ('26.3', 'server-plugin', 69)]:
    jar = Path(module) / f'build/libs/NeigeDungeon-paper-{mc}-{version}.jar'
    prefix = f'NeigeDungeon-MC{mc}'
    with ZipFile(jar) as z:
        if z.testzip() or f"version: '{version}'" not in z.read('plugin.yml').decode():
            raise ValueError(f'Invalid plugin: {jar}')
        if int.from_bytes(z.read('pers/neige/dungeon/NeigeDungeonPlugin.class')[6:8], 'big') != major:
            raise ValueError(f'Wrong Java target: {jar}')
        for path in ('config.yml', 'dungeons/demo.yml', 'encounters/demo.yml', 'encounters/zenith.yml',
                     'item-conditions/example.yml', 'neigeengine/neigedungeon-party.yml',
                     'migrations/index.yml', f'migrations/{version}.md'):
            z.read(path).decode('utf-8')
        if any(path.startswith(('pers/neige/neigeitems/', 'pers/neige/engine/', 'pers/neige/mobs/',
                                'net/minecraft/', 'org/bukkit/', 'me/clip/')) for path in z.namelist()):
            raise ValueError(f'Unexpected dependency in {jar}')
    copyfile(jar, out / f'{prefix}-ServerPlugin-Paper-v{version}.jar')
    with ZipFile(out / f'{prefix}-EchoChamber-v{version}.zip', 'w', ZIP_DEFLATED) as z:
        for path in ['dungeons/ruins.yml', 'encounters/echo.yml', 'encounters/watch.yml']:
            z.write(Path('examples/echo') / path, 'NeigeDungeon/' + path)
        z.write(f'examples/terrain/{mc}/ruins/r.0.0.mca', 'NeigeDungeon/templates/ruins/region/r.0.0.mca')
PY
echo "version=$version" >> "${GITHUB_OUTPUT:-/dev/stdout}"
