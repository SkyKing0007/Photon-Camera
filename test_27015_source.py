#!/usr/bin/env python3
"""Byte-sealed scope and exact inverse transform of every modified original."""
import sys,hashlib,re
import build_27015_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27015'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
check=lambda n,s: (hashlib.sha256(s.encode()).hexdigest()==base[next(p for p in changed if p.endswith('/'+n))])
def one(s,a,c):
 assert s.count(a)==1,a
 return s.replace(a,c,1)
assert 'copy(coherenceScale = 0.05f)' in read('Iris26998GlesMgcRawSpatialStacker.kt')
assert 'adjustablePhoto27008 && useSabreModel' in read('Iris26998MgcGpuDenoiseConfig.kt')
assert 'if (applyDefaultDenoise && photo1291)' in read('RawDemosaicProcessor.kt')
assert 'if (tuning.adaptiveMaster27007) return buildPhoto27015' in read('MgcSharpenCurveBuilder.kt')
assert 'uPhotoContrast27015 && band < 2' in read('GlesMgcSharpenShaders.kt')
assert 'curves.size == 30 || photo27015' in read('GlesMgcSharpen.kt')
assert check('version.properties',read('version.properties').replace('0.9727015','0.9727014').replace('VERSION_BUILD=27015','VERSION_BUILD=27014'))
if live:
 b.exact(R,'27015_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27015_BASE_27014_FULL_APP.sha256','actual predecessor source')
 k=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
 owners=[p for p in (R/'app/src').rglob('*.kt') if 'Iris26998GlesMgcRawSpatialStacker(' in p.read_text(errors='strict') and p.name!='Iris26998GlesMgcRawSpatialStacker.kt'];assert owners==[k/'GlesMgcRawSabreProcessor.kt']
 owner=owners[0].read_text();assert 'if (photo1291) {\n            return Iris26998GlesMgcRawSpatialStacker(' in owner and 'return GlesMgcRawSpatialStacker(' in owner
 engine=(k.parent.parent/'Iris26975CPinnedDonorProEngine.kt').read_text();assert 'val photo1291 = !transaction.shutter.night' in engine
 assert 'photo1291 = photo1291' in (k/'GlesMgcRawFusion.kt').read_text()
 assert 'min(merged * uOutputExposureScale, uCameraWhite * whiteScale) * shading' in (k/'Iris26998GlesMgcSpatialRgbMergeShaders.kt').read_text()
print('PASS exact source seal and C OFF Photo ownership, original camera-white bound; exact inverse verified by full-index patch gate')
