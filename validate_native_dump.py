#!/usr/bin/env python3
"""Validate an actual device-native trial archive against its original committed JPEG.
Requires numpy, tifffile, and (if DNG uses JPEG lossless) imagecodecs.
No historical prototype archive can pass the native schema gate.
"""
import sys, pathlib, zipfile, hashlib, json, io, collections
import numpy as np, tifffile

def check(ok, detail):
    if not ok: raise ValueError(detail)

def sha(data): return hashlib.sha256(data).hexdigest()

def validate(archive, jpeg):
    with zipfile.ZipFile(archive) as z:
        check(z.testzip() is None, 'ZIP CRC mismatch')
        m=json.loads(z.read('manifest.json'))
        check(m.get('schema')=='iris27064_native_dng_trial_v1', 'not a native trial archive')
        check(m['jpeg']==jpeg.name and sha(jpeg.read_bytes())==m['jpeg_sha256'], 'JPEG name/hash mismatch')
        check(m['capture_id'] in archive.name and jpeg.stem in archive.name, 'archive name identity mismatch')
        f=m['frames']; counts=collections.Counter(x['role'] for x in f)
        check(counts['NORMAL']==min(3,m['normal_delivered'])==m['normal_witnesses'], 'NORMAL witness count')
        check(len(f)-counts['NORMAL']==m['aux_delivered'], 'auxiliary witness count')
        check(len({x['timestamp_ns'] for x in f})==len(f) and len({x['frame'] for x in f})==len(f), 'duplicate frame identities')
        check(sum(x['role']=='NORMAL' and x['frame']==m['reference_frame'] and x['timestamp_ns']==m['reference_timestamp_ns'] for x in f)==1, 'reference mismatch')
        check(set(z.namelist())=={'manifest.json',*(x['name'] for x in f)}, 'unexpected/missing archive entries')
        for x in f:
            with tifffile.TiffFile(io.BytesIO(z.read(x['name']))) as t:
                pages=list(t.pages)
                for p in list(pages):
                    if p.pages is not None: pages.extend(list(p.pages))
                p=next((p for p in pages if int(p.photometric)==32803),None)
                check(p is not None, f'{x["name"]}: missing CFA IFD')
                raw=p.asarray(); check(raw.shape==(x['height'],x['width']), f'{x["name"]}: dimensions changed')
                check(raw.dtype.kind=='u' and raw.dtype.itemsize==2, f'{x["name"]}: not RAW16')
                check(sha(raw.astype('<u2',copy=False).tobytes())==x['raw_sha256'], f'{x["name"]}: decoded sensor samples changed')
                def tag(code):
                    for q in [p,*pages]:
                        if code in q.tags: return q.tags[code].value
                    return None
                for code in (50706,50708,50713,50714,50717,50721,50728,50829,33421,33422,274):
                    check(tag(code) is not None,f'{x["name"]}: missing DNG calibration tag {code}')
                patterns=[(0,1,1,2),(1,0,2,1),(1,2,0,1),(2,1,1,0)]
                check(tuple(tag(33422))==patterns[x['cfa']], f'{x["name"]}: CFA mismatch')
                white=x.get('dynamic_white',x['white']); check(np.all(np.asarray(tag(50717))==white),f'{x["name"]}: white level mismatch')
                check(int(tag(274))==m['dng_orientation'], f'{x["name"]}: orientation mismatch')
                desc=tag(270) or ''
                check(m['capture_id'] in str(desc) and x['name'] in str(desc),f'{x["name"]}: DNG identity mismatch')
                print('PASS',x['name'],'decoded RAW16 SHA-256, dimensions, CFA, basic calibration tags, orientation, identity')
        print('PASS',archive.name,dict(counts),'JPEG SHA and reference association')
        print('NOTE: Full calibration values, shading grid, raw active area, rejected acquisition pairs and rendered replay still require physical Camera2 comparison; this script does not certify them.')
if __name__=='__main__':
    if len(sys.argv)!=3: raise SystemExit('usage: validate_native_dump.py archive.zip original.jpg')
    validate(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))
