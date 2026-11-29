#!/usr/bin/env python3
import sys
import build_27007_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27007'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
find=lambda name:next(p for p in changed if p.endswith('/'+name))
read=lambda name:(root/find(name)).read_text()
engine=read('Iris26975CPinnedDonorProEngine.kt');raw=read('RawDemosaicProcessor.kt');curve=read('MgcSharpenCurveBuilder.kt');tuning=read('PhotonSharpenTuning.kt');lk=read('lkrl_full.cpp');cm=read('CMakeLists.txt')
assert 'if (photo1291) PhotonSharpenTuning.PHOTO_27007 else PhotonSharpenTuning.DEFAULT' in engine
assert 'amount = transaction.sharpenBands' in engine and 'contrast27003 = transaction.contrast27003' in engine
assert 'if (photo1291) transaction.masterSharpening else it' in engine
assert 'toMgcCurveStrength27007(sharpeningValue)' in raw and 'if (adaptiveMaster) 1f else RawSharpeningDefaults.toMgcStrength(sharpeningValue)' in raw
assert 'haloSuppression = legacyStrength * runtimeAttenuation' in raw and 'curveStrength = curveStrength' in raw
assert 'phase_seed' in lk and 'PhaseSearch' in lk and 'phase_fft phase_cross' in cm and 'lkrl_phase.cpp' in cm
assert 'DCT rejected' in read('lkrl_solver.cpp') and 'CPU path' in read('lkrl_adapter.cpp')
if live:
 b.exact(R,'27007_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27007_BASE_27006_FULL_APP.sha256','actual predecessor source')
assert 'next=Math.min(maxOffset,attack)' in read('Iris26981CExposureTracking.java') and 'next=0; // direct return' in read('Iris26981CExposureTracking.java')
assert 'LIVE_PROTECTION_MAX_EV = .35f' in read('Iris26981CExposureTracking.java') and 'Math.floor((double)LIVE_PROTECTION_MAX_EV/step)' in read('Iris26981CExposureTracking.java')
print('PASS exact 25-path source scope, protected capture/settings/rendering, C Photo adaptive master/contrast/bands and C ON LK-R integration')
