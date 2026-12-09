#!/usr/bin/env python3
"""Pecah game .jar (J2ME) menjadi:
   - app/libs/AoW2_GL_classes.jar       : semua .class (di-dex oleh Gradle)
   - app/src/main/resources/            : semua resource (png, wav, peta, dll.)
   - app/src/main/assets/jad.properties : atribut MIDlet-* dari MANIFEST.MF
Pemakaian:  python3 tools/split_jar.py "Art_of_War_2_-_Global_Liberation_EN.jar"
"""
import os, re, shutil, sys, zipfile

if len(sys.argv) != 2:
    sys.exit(__doc__)

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
libs = os.path.join(root, 'app', 'libs')
res = os.path.join(root, 'app', 'src', 'main', 'resources')
assets = os.path.join(root, 'app', 'src', 'main', 'assets')
os.makedirs(libs, exist_ok=True)
os.makedirs(assets, exist_ok=True)
shutil.rmtree(res, ignore_errors=True)
os.makedirs(res)

src = zipfile.ZipFile(sys.argv[1])
out = zipfile.ZipFile(os.path.join(libs, 'AoW2_GL_classes.jar'), 'w', zipfile.ZIP_DEFLATED)
n_cls = n_res = 0
for info in src.infolist():
    name = info.filename
    if name.endswith('/') or name.startswith('META-INF/'):
        continue
    data = src.read(name)
    if name.endswith('.class'):
        out.writestr(name, data)
        n_cls += 1
    else:
        path = os.path.join(res, *name.split('/'))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'wb') as f:
            f.write(data)
        n_res += 1
out.close()

props = []
if 'META-INF/MANIFEST.MF' in src.namelist():
    mf = src.read('META-INF/MANIFEST.MF').decode('utf8', 'replace').replace('\r\n', '\n')
    mf = re.sub(r'\n ', '', mf)
    for line in mf.split('\n'):
        if ':' in line and line.split(':')[0].startswith(('MIDlet', 'MicroEdition')):
            k, v = line.split(':', 1)
            props.append(k.strip() + '=' + v.strip().replace('\\', '\\\\'))
with open(os.path.join(assets, 'jad.properties'), 'w', encoding='utf8') as f:
    f.write('\n'.join(props) + '\n')

print('class: %d  resource: %d  jad: %d baris' % (n_cls, n_res, len(props)))
