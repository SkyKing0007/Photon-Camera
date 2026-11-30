#!/usr/bin/env python3
import sys,xml.etree.ElementTree as E
import build_27008_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27008'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
find=lambda name:next(p for p in changed if p.endswith('/'+name))
read=lambda name:(root/find(name)).read_text()
engine=read('Iris26975CPinnedDonorProEngine.kt');raw=read('RawDemosaicProcessor.kt');denoise=read('GlesMgcDenoise.kt');config=read('Iris26998MgcGpuDenoiseConfig.kt');capture=read('CaptureController.java')
assert 'if (photo1291) PhotonSharpenTuning.PHOTO_27007 else PhotonSharpenTuning.DEFAULT' in engine
assert 'amount = transaction.sharpenBands' in engine and 'contrast27003 = transaction.contrast27003' in engine
assert 'toMgcCurveStrength27007(sharpeningValue)' in raw and 'haloSuppression = legacyStrength * runtimeAttenuation' in raw
assert 'adjustablePhoto27008 = photo1291' in raw and 'globalStrengthScale = if (adjustablePhoto27008) 1f else finiteChromaScale' in config
assert 'userBandGain = FloatArray(5)' in config and 'chromaBands1291.any { it > 0f }' in config
assert 'reconstructionScratch = if (lumaOutTex != 0) initYuv else 0' in denoise
assert 'uUserGain' in read('GlesMgcChromaDenoiseShaders.kt') and 'uUserGain' in read('GlesMgcLumaDenoiseShaders.kt')
assert 'final boolean opticalInverted;' in capture and 'cActualRoute.opticalInverted' in capture
assert 'Iris27008JpegFdNative' in read('Jpeg444ExportEncoder.kt') and 'retaining verified original encoder' in read('Jpeg444ExportEncoder.kt')
ns='{http://schemas.android.com/apk/res/android}';tree=E.parse(root/find('preferences.xml'));found=False
for parent in tree.iter():
 children=list(parent)
 for i,a in enumerate(children):
  if a.get(ns+'key')=='@string/pref_horizon':
   switch=children[i+1];assert switch.get(ns+'title')=='External Lens Support' and children[i+2].get(ns+'key')=='@string/pref_preview_format_key';assert {k:v for k,v in a.attrib.items() if k not in (ns+'key',ns+'title')}=={k:v for k,v in switch.attrib.items() if k not in (ns+'key',ns+'title')};found=True
assert found
if live:
 b.exact(R,'27008_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27008_BASE_27007_FULL_APP.sha256','actual predecessor source')
print('PASS exact sealed source scope and preserved sharpening, per-lens switch layout, denoise and isolated export ownership')
