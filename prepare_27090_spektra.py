#!/usr/bin/env python3
"""Build-only Spektra seed. Never trust a cache hit without checking each Git blob."""
import base64, hashlib, json, os, pathlib, re, shutil, subprocess, sys, tempfile, time
import urllib.request
import zipfile
R=pathlib.Path(__file__).resolve().parent
CMAKE='app/src/main/cpp/CMakeLists.txt'
COMMIT='86476afc5b077de77e2278e3658d1ba9309892a1'
UPSTREAM='chaert-s/spektrafilm-ofx'
SEED='.photon_27090_spektra_seed'
SUFFIX='iris26681_spektrafilm_upstream'
ABI={'arm64-v8a','armeabi-v7a'}
def require(ok,msg):
    if not ok: raise RuntimeError('27090 V2 SPEKTRA: '+msg)
def sha256(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def blob(data): return hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()
def valid(p,expected):
    return p.is_file() and not p.is_symlink() and blob(p.read_bytes())==expected
def contract(root):
    p=root/CMAKE
    pin=json.loads((root/'27090_inputs.json').read_text())
    require(sha256(p)==pin['changes'][CMAKE],'CMake source not sealed')
    text=p.read_text()
    require('set(IRIS26681_SPEKTRA_COMMIT "'+COMMIT+'")' in text,'upstream commit drift')
    pairs=re.findall(r'^iris26681_fetch_blob\("([^"]+)" "([0-9a-f]{40})"\)$',text,re.M)
    require(len(pairs)==15 and len(dict(pairs))==15,'exact 15 blob contract')
    require(all(re.fullmatch(r'(src|shaders/vulkan)/[A-Za-z0-9_.]+',p) for p,_ in pairs),'unsafe path')
    return dict(pairs)
def roots(root):
    return sorted(p for p in (root/'app/.cxx').glob('*/*/*/'+SUFFIX)
                  if p.parent.name in ABI and p.is_dir() and not p.is_symlink())
def get_url(url, *, api):
    req=urllib.request.Request(url,headers={'User-Agent':'Photon-27090-V2-pinned-dependency',
        'Accept':'application/vnd.github+json' if api else 'application/octet-stream'})
    with urllib.request.urlopen(req,timeout=30) as res: return res.read(4*1024*1024)
def fetch(rel,want):
    # Git object endpoint is independent of the raw CDN that failed in V1.
    urls=[(f'https://api.github.com/repos/{UPSTREAM}/git/blobs/{want}',True),
          (f'https://raw.githubusercontent.com/{UPSTREAM}/{COMMIT}/{rel}',False)]
    last=None
    for attempt in range(3):
        for url,api in urls:
            try:
                d=get_url(url,api=api)
                if api:
                    obj=json.loads(d);require(obj.get('sha')==want and obj.get('encoding')=='base64','API blob identity')
                    d=base64.b64decode(obj['content'])
                require(blob(d)==want,'upstream blob mismatch '+rel)
                return d
            except Exception as e: last=e
        if attempt<2: time.sleep(2**attempt)
    raise RuntimeError('Pinned Spektra blob unavailable after API/raw retries: '+rel) from last
def prepare(root,fetcher=fetch):
    pins=contract(root); seed=root/SEED; cache=roots(root)
    require(not seed.exists(),'seed already exists; use fresh CI workspace')
    seed.mkdir()
    records=[]
    for rel,want in pins.items():
        src=next((d/rel for d in cache if valid(d/rel,want)),None)
        data=src.read_bytes() if src else fetcher(rel,want)
        require(blob(data)==want,'seed bytes mismatch '+rel)
        dst=seed/rel;dst.parent.mkdir(parents=True,exist_ok=True);dst.write_bytes(data)
        require(valid(dst,want),'seed readback '+rel)
        records.append({'path':rel,'git_blob':want,'sha256':sha256(dst),
                        'origin':src.relative_to(root).as_posix() if src else 'pinned upstream'})
    return records
def verify_legacy_inputs():
    # The fallback key is from the failed V1 exact restore. Confirm its three
    # non-app key inputs from that actual checkout before reusing the cache.
    root_pins={
        'build.gradle':'dadb00ffd48a5292fcc8abe00cfc354ef907d243',
        'settings.gradle':'d3ae6cb6c84db9cdecde8958043f4e0320d09c16',
        'gradle/wrapper/gradle-wrapper.properties':'9e5ff230a2295b53c5abb5d59093b9f723b35f2c'}
    for rel,want in root_pins.items(): require(valid(R/rel,want),'legacy native cache root input drift '+rel)
    contract(R)
    old={p:h for h,p in (l.split('  ') for l in (R/'27089_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
    new={p:h for h,p in (l.split('  ') for l in (R/'27090_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
    inputs={p for p in old if p.startswith('app/src/main/cpp/') or p=='app/build.gradle'}
    require({p for p in inputs if old[p]!=new[p]}=={CMAKE},'native fallback is not loader-only')
    require(all(sha256(R/p)==new[p] for p in inputs),'native inputs changed after seal')
    print('PASS legacy cache provenance: exact V1 non-app inputs and only sealed CMake loader delta')
def preflight():
    records=prepare(R)
    out=R/'photon_27090_outputs';out.mkdir(exist_ok=True)
    (out/'27090_SPEKTRA_PREFLIGHT.json').write_text(json.dumps({'commit':COMMIT,'files':records},indent=2)+'\n')
    count=sum(x['origin']=='pinned upstream' for x in records)
    print(f'PASS Spektra: {15-count}/15 recovered from verified existing cache; {count}/15 retrieved; all 15 Git blob hashes verified')
def postflight():
    pins=contract(R); ds=roots(R)
    gate=json.loads((R/'photon_27090_outputs/27090_SPEKTRA_CMAKE_OFFLINE_TEST.json').read_text())
    require(gate=={'cmake_sha256':sha256(R/CMAKE),'cases':['cold','cached','corrupt','missing','invalid']},'actual CMake test receipt')
    apks=list((R/'app/build/outputs/apk').rglob('*.apk'))
    require(len(apks)==1,'exactly one newly assembled APK')
    with zipfile.ZipFile(apks[0]) as apk:
        for abi in ABI:
            require(apk.getinfo(f'lib/{abi}/libspektra_iris.so').file_size>0,'Spektra native library missing '+abi)
    require(len(ds)==2 and {d.parent.name for d in ds}==ABI,'expected exactly two ABI Spektra roots')
    for d in ds:
        for rel,want in pins.items(): require(valid(d/rel,want),'compiled input mismatch '+str(d/rel))
    receipt=json.loads((R/'photon_27090_outputs/27090_SPEKTRA_PREFLIGHT.json').read_text())
    require(receipt['commit']==COMMIT and {x['path']:x['git_blob'] for x in receipt['files']}==pins,'preflight receipt mismatch')
    for item in receipt['files']:
        p=R/SEED/item['path'];require(valid(p,item['git_blob']) and sha256(p)==item['sha256'],'seed changed during build')
    (R/'photon_27090_outputs/27090_SPEKTRA_POSTFLIGHT.json').write_text(json.dumps({'commit':COMMIT,'roots':[d.relative_to(R).as_posix() for d in ds],'verified_blobs_per_abi':len(pins)},indent=2)+'\n')
    print('PASS exact pinned Spektra source blobs in both real ABI build trees')
def test_cmake(root=R):
    # Execute the actual helper, not a reimplemented stand-in. Disable the network route.
    pins=contract(root); source=(root/CMAKE).read_text()
    a=source.index('function(iris27090_blob_matches'); b=source.index('\niris26681_fetch_blob(',a)
    helper=source[a:b]
    rel,want=next(iter(pins.items())); seed=root/SEED
    with tempfile.TemporaryDirectory() as tmp:
        td=pathlib.Path(tmp);dst=td/'cache'/rel;dst.parent.mkdir(parents=True)
        script=td/'test.cmake'
        script.write_text('cmake_minimum_required(VERSION 3.22)\nfind_program(GIT_EXECUTABLE git REQUIRED)\n'
            +'set(IRIS26681_SPEKTRA_UPSTREAM "'+(td/'cache').as_posix()+'")\n'
            +'set(IRIS26681_SPEKTRA_RAW_BASE "file:///nonexistent-27090-network-forbidden")\n'
            +helper+f'\niris26681_fetch_blob("{rel}" "{want}")\n')
        def run(seedpath,ok):
            env=os.environ.copy();env['IRIS27090_SPEKTRA_SEED']=str(seedpath)
            p=subprocess.run(['cmake','-P',str(script)],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
            require((p.returncode==0)==ok,p.stdout)
            return p.stdout
        run(seed,True);require(valid(dst,want),'cold seed copy')
        mtime=dst.stat().st_mtime_ns
        require('(cached)' in run(td/'nonexistent',True) and dst.stat().st_mtime_ns==mtime,'valid cache unexpectedly rewritten')
        dst.write_bytes(b'corrupt');run(seed,True);require(valid(dst,want),'corrupt cache repair')
        dst.unlink();run(td/'nonexistent',False);require(not dst.exists(),'missing seed did not fail closed')
        bad=td/'bad'/rel;bad.parent.mkdir(parents=True);bad.write_bytes(b'bad')
        run(td/'bad',False);require(not dst.exists(),'bad seed accepted')
    (root/'photon_27090_outputs/27090_SPEKTRA_CMAKE_OFFLINE_TEST.json').write_text(json.dumps({'cmake_sha256':sha256(root/CMAKE),'cases':['cold','cached','corrupt','missing','invalid']},indent=2)+'\n')
    print('PASS actual CMake offline: cold, cache hit with missing seed, cache corruption recovery, missing and invalid seed rejection')
if __name__=='__main__':
    require(len(sys.argv)==2 and sys.argv[1] in ('preflight','postflight','test-cmake','verify-legacy-inputs'),'command')
    globals()[sys.argv[1].replace('-','_')]()
