"""dist/*.zab holds one .zpk per screen type; the Zepp app installs a single .zpk."""
import zipfile, glob, json, io
NAME = {8519937: 'Balance', 9568513: 'Balance2', 11141377: 'Balance3', 11075841: 'BalanceUltra', 8716545: 'TRex3', 10551553: 'TRex3Pro48', 10682625: 'TRex3Pro44', 10879233: 'TRexUltra2', 10813697: 'ActiveMax',
        9961729: 'Cheetah2Ultra', 11010305: 'Cheetah2Pro', 10944769: 'Active3Premium', 8126721: 'CheetahPro', 8913153: 'Active2Round', 8192257: 'CheetahRound', 6553857: 'TRexUltra', 7930113: 'GTR4', 415: 'Falcon', 8388865: 'ActiveEdge',
        10223873: 'Active2Square', 9765121: 'Bip6', 8323329: 'Active', 8257793: 'CheetahSquare', 7995649: 'GTS4', 11206915: 'BipMax', 8782089: 'Bip5Unity'}
z = zipfile.ZipFile(glob.glob('dist/*.zab')[0])
for n in z.namelist():
    if not n.endswith('.zpk'): continue
    b = z.read(n); dev = zipfile.ZipFile(io.BytesIO(zipfile.ZipFile(io.BytesIO(b)).read('device.zip')))
    a = json.loads(dev.read('app.json')); src = [p['deviceSource'] for p in a.get('platforms', [])]
    print('packageInfo', a.get('packageInfo')); assert (a.get('packageInfo') or {}).get('mode') == 'preview'
    t = '-'.join(NAME[x] for x in src if x in NAME) or n.split('/')[-1][:8]
    print(n, t, len(b), src); open(f'out/Zakkironi-Amazfit-{t}.zpk', 'wb').write(b)
