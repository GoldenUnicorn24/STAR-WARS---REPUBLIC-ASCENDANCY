#!/usr/bin/env python3
"""Rebuild the complete premium bundle using a GitHub delta and existing source assets."""
import argparse, hashlib, json, subprocess, sys, tempfile, zipfile
from pathlib import Path, PurePosixPath

PREFIX = 'app/src/main/assets/art/'
META = ('ASCENDANCY_V03_Asset_Lock.json', 'verify_v03_art.py', 'ASCENDANCY_9_Planeten_Bildprompts_Korrigiert.txt')

def check(ok, msg):
    if not ok: raise ValueError(msg)

def digest(data): return hashlib.sha256(data).hexdigest()

def safe(s):
    p=PurePosixPath(s)
    check(not p.is_absolute() and '..' not in p.parts and '\\' not in s and str(p)==s and s.endswith('.webp'), 'Unsafe path: '+s)
    return s

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('delta',type=Path); p.add_argument('--repo',type=Path,default=Path('.')); p.add_argument('--apply',action='store_true')
    a=p.parse_args(); repo=a.repo.resolve(); root=repo/PREFIX
    original=json.loads((root/'manifest.json').read_text(encoding='utf-8'))
    old={e['sha256']:e for e in original['entries'] if e['status']!='pending'}
    with zipfile.ZipFile(a.delta) as z, tempfile.TemporaryDirectory() as td:
        names=z.namelist(); check(len(names)==len(set(names)) and z.testzip() is None,'Corrupt delta ZIP')
        manifest=json.loads(z.read(PREFIX+'manifest.json')); entries=[e for e in manifest['entries'] if e['status']=='reviewed']
        check(manifest['schema']==1 and len(entries)==194 and len({(e['id'],e['variant']) for e in entries})==194,'Expected 194 unique reviewed assets')
        lock=json.loads(z.read(META[0])); baseline={(e['id'],e['variant']):e for e in lock['required_baseline']}
        check(len(baseline)==194,'Invalid baseline lock')
        bundle=Path(td)/'full.zip'; supplied=0; reused=0
        with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED) as out:
            out.writestr(PREFIX+'manifest.json',z.read(PREFIX+'manifest.json'))
            for name in META: out.writestr(name,z.read(name))
            for e in entries:
                k=e['id'],e['variant']; b=baseline[k]
                check(all(e[f]==b[f] for f in ('sha256','bytes','width','height','type')),f'Lock mismatch: {k}')
                path=safe(e['path']); name=PREFIX+path
                if name in names: data=z.read(name); supplied+=1
                else:
                    prior=old.get(e['sha256']); check(prior is not None,f'Missing source asset: {k}')
                    local=(root/safe(prior['path'])).resolve(); check(local.is_relative_to(root.resolve()),'Path escape')
                    data=local.read_bytes(); reused+=1
                check(len(data)==e['bytes'] and digest(data)==e['sha256'],f'Asset bytes differ: {k}')
                out.writestr(name,data)
        print(f'PASS: {supplied} supplied + {reused} reused = {len(entries)} verified assets')
        importer=repo/'scripts/import_premium_bundle.py'
        cmd=[sys.executable,str(importer),str(bundle),'--repo',str(repo)]
        if a.apply: cmd.append('--apply')
        subprocess.run(cmd,check=True)
        if a.apply:
            for name in META:
                (repo/name).write_bytes(z.read(name))
            subprocess.run([sys.executable,str(repo/'verify_v03_art.py'),'--source',str(repo),'--allow-incomplete'],check=True)
            print('Source import complete. Run the full lock verifier on the source and final APK; nine unreleased motifs remain.')
if __name__=='__main__': main()
