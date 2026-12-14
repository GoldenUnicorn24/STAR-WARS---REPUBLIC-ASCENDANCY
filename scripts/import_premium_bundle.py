#!/usr/bin/env python3
"""Merge the supplied ASCENDANCY premium ZIP into a checked-out source tree."""
import argparse, hashlib, json, os, shutil, tempfile, zipfile
from pathlib import Path, PurePosixPath

PREFIX = 'app/src/main/assets/art/'

def key(e): return e['id'], e['variant']
def require(ok, msg):
    if not ok: raise ValueError(msg)

def safe_path(p):
    q = PurePosixPath(p)
    require(not q.is_absolute() and '..' not in q.parts and '\\' not in p and str(q) == p and p.endswith('.webp'), 'Unsafe path: '+p)
    return p

def checked(e, data):
    require(len(data) == e['bytes'] and hashlib.sha256(data).hexdigest() == e['sha256'], 'Incorrect bytes: '+str(key(e)))
    require(data[:4] == b'RIFF' and data[8:12] == b'WEBP', 'Invalid WebP: '+str(key(e)))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('bundle', type=Path); p.add_argument('--repo', type=Path, default=Path('.')); p.add_argument('--apply', action='store_true')
    a=p.parse_args(); root=(a.repo/PREFIX).resolve(); target=root/'manifest.json'
    old=json.loads(target.read_text(encoding='utf-8')); require(old['schema']==1, 'Invalid target schema')
    merged={key(e):e for e in old['entries']}; require(len(merged)==len(old['entries']), 'Duplicate target ID')
    with zipfile.ZipFile(a.bundle) as z:
        names=z.namelist(); require(len(names)==len(set(names)) and z.testzip() is None, 'Invalid ZIP')
        m=json.loads(z.read(PREFIX+'manifest.json')); require(m['schema']==1, 'Invalid source schema')
        incoming={key(e):e for e in m['entries']}; require(len(incoming)==len(m['entries']), 'Duplicate incoming ID')
        active={k:e for k,e in incoming.items() if e['status']=='reviewed'}; require(len(active)>=194, 'Expected at least 194 reviewed assets')
        lock=json.loads(z.read('ASCENDANCY_V03_Asset_Lock.json'))
        for e in lock['required_baseline']:
            x=active.get(key(e)); require(x is not None and all(x[f]==e[f] for f in ('sha256','bytes','width','height','type')), 'Baseline missing or modified: '+str(key(e)))
        data={}
        for k,e in active.items():
            path=safe_path(e['path']); b=z.read(PREFIX+path); checked(e,b); data[path]=b; merged[k]=e
        paths={}; hashes=set()
        for k,e in merged.items():
            if e['status']=='pending': continue
            path=safe_path(e['path']); require(path not in paths, 'Path collision: '+path); paths[path]=k
            require(e['sha256'] not in hashes,'Duplicate digest: '+str(k)); hashes.add(e['sha256'])
            f=(root/path).resolve(); require(f.is_relative_to(root),'Path escape')
            checked(e,data[path] if path in data else f.read_bytes())
        print(f'Validated {len(active)} incoming assets; merged manifest: {len(merged)} entries, {len(paths)} files. No changes without --apply.')
        if not a.apply: return
        with tempfile.TemporaryDirectory(prefix='premium-import-',dir=root.parent) as tmp:
            stage=Path(tmp)/'new'; backup=Path(tmp)/'old'; shutil.copytree(root,stage)
            for path,b in data.items():
                f=stage/path; f.parent.mkdir(parents=True,exist_ok=True); f.write_bytes(b)
            for f in stage.rglob('*.webp'):
                if f.relative_to(stage).as_posix() not in paths: f.unlink()
            old['entries']=list(merged.values()); (stage/'manifest.json').write_text(json.dumps(old,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
            os.replace(root,backup)
            try: os.replace(stage,root)
            except BaseException: os.replace(backup,root); raise
        print('Imported premium files. Run verify_assets.py and verify_v03_art.py before commit/build.')
if __name__=='__main__': main()
