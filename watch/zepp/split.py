"""dist/*.zab holds one .zpk per screen type; the Zepp app installs a single .zpk."""
import zipfile, glob, json, io
z = zipfile.ZipFile(glob.glob('dist/*.zab')[0])
print(z.namelist())
for n in z.namelist():
    if n.endswith('.json'): print(n, z.read(n).decode()[:1500])
for n in z.namelist():
    if not n.endswith('.zpk'): continue
    b = z.read(n); dev = zipfile.ZipFile(io.BytesIO(zipfile.ZipFile(io.BytesIO(b)).read('device.zip')))
    a = json.loads(dev.read('app.json')); src = [p['deviceSource'] for p in a.get('platforms', [])]
    t = 'round480' if 8519937 in src else 'round416' if 415 in src else 'square390' if 8323329 in src else 'square320' if 8782089 in src else n.split('/')[-1][:-4]
    print(n, t, len(b), src); open(f'out/Zakkerni-Amazfit-{t}.zpk', 'wb').write(b)
