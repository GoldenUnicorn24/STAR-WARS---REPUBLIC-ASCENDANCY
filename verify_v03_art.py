#!/usr/bin/env python3
"""Validate the known premium assets in a source tree or built APK (stdlib only)."""
import argparse, collections, hashlib, json, struct, sys, zipfile
from pathlib import Path, PurePosixPath

def require(condition, message):
    if not condition: raise ValueError(message)

def webp_size(d):
    require(len(d)>=30 and d[:4]==b'RIFF' and d[8:12]==b'WEBP', 'invalid WebP')
    mode=d[12:16]
    if mode==b'VP8X': return tuple(1+int.from_bytes(d[i:i+3],'little') for i in (24,27))
    if mode==b'VP8L':
        require(d[20]==0x2f,'invalid VP8L')
        n=int.from_bytes(d[21:25],'little'); return (n&0x3fff)+1,((n>>14)&0x3fff)+1
    require(mode==b'VP8 ' and d[23:26]==b'\x9d\x01\x2a','invalid VP8')
    return tuple(n&0x3fff for n in struct.unpack_from('<HH',d,26))

def verify(read, paths, lock, incomplete):
    m=json.loads(read('manifest.json')); require(m['schema']==1,'wrong manifest schema')
    seen={}; files=set(); digests=set(); pending=[]
    for e in m['entries']:
        k=(e['id'],e['variant']); require(k not in seen,f'duplicate key {k}'); seen[k]=e
        require(e.get('source') and e.get('license'),f'missing provenance {k}')
        if e['status']=='pending':
            require(not {'path','sha256','bytes','width','height'}.intersection(e),f'pending entry has file metadata {k}')
            pending.append(k); continue
        require(e['status'] in ('reviewed','development'),f'bad status {k}')
        p=e['path']; pp=PurePosixPath(p)
        require(not pp.is_absolute() and '..' not in pp.parts and '\\' not in p and str(pp)==p and p.endswith('.webp'),f'unsafe path {p}')
        require(p not in files,f'duplicate path {p}'); files.add(p)
        d=read(p); h=hashlib.sha256(d).hexdigest()
        require(h==e['sha256'] and h not in digests,f'hash mismatch or duplicate {k}'); digests.add(h)
        require(0<len(d)==e['bytes']<=2*1024*1024,f'wrong byte size {k}')
        require(webp_size(d)==(e['width'],e['height']),f'wrong dimensions {k}')
    require(files==paths,f'unregistered/missing files: {sorted(paths^files)}')
    for old in lock['required_baseline']:
        k=(old['id'],old['variant']); e=seen.get(k)
        require(e is not None and e['status']=='reviewed',f'baseline missing or inactive: {k}')
        for field in ('sha256','bytes','width','height','type'):
            require(e[field]==old[field],f'baseline changed {k} {field}')
    missing=[]
    for old in lock['required_additions']:
        k=(old['id'],old['variant']); e=seen.get(k)
        if e is None or e['status']!='reviewed' or e['type']!='planet': missing.append('.'.join(k))
    require(incomplete or not missing,f'final art gate failed; missing {len(missing)}: {", ".join(missing)}')
    reviewed=[e for e in seen.values() if e['status']=='reviewed']
    counts=collections.Counter(e['type'] for e in reviewed)
    print(f'PASS: all {len(lock["required_baseline"])} baseline images verified; {len(reviewed)} reviewed, {len(pending)} pending, {len(files)} WebP files')
    print('Reviewed types:',dict(counts))
    print('Missing final additions:',', '.join(missing) or 'none')
    if missing: print('INTERIM ONLY: not final premium release')
    else: print('Final 203-image baseline gate passed (not a UI or gameplay test).')

def main():
    a=argparse.ArgumentParser(description=__doc__); g=a.add_mutually_exclusive_group(required=True)
    g.add_argument('--source',type=Path,help='repository root'); g.add_argument('--apk',type=Path)
    a.add_argument('--lock',type=Path,default=Path(__file__).with_name('ASCENDANCY_V03_Asset_Lock.json'))
    a.add_argument('--allow-incomplete',action='store_true',help='allow the nine not-yet-delivered additions only, never missing baseline art')
    args=a.parse_args(); lock=json.loads(args.lock.read_text(encoding='utf-8'))
    if args.source:
        root=(args.source/'app/src/main/assets/art').resolve()
        def read(p):
            f=(root/p).resolve(); require(f.is_relative_to(root),f'path escape {p}'); return f.read_bytes()
        verify(read,{p.relative_to(root).as_posix() for p in root.rglob('*.webp')},lock,args.allow_incomplete)
    else:
        with zipfile.ZipFile(args.apk) as z:
            require(z.testzip() is None,'bad APK ZIP CRC'); names=z.namelist(); require(len(names)==len(set(names)),'duplicate ZIP path')
            prefix='assets/art/'; verify(lambda p:z.read(prefix+p),{n[len(prefix):] for n in names if n.startswith(prefix) and n.endswith('.webp')},lock,args.allow_incomplete)
if __name__=='__main__':
    try: main()
    except (ValueError, KeyError, OSError, zipfile.BadZipFile) as e: print('FAIL:',e,file=sys.stderr); sys.exit(1)
