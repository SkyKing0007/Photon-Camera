#!/usr/bin/env python3
import sys
import build_27012_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27012'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
e=read('Iris26975CPinnedDonorProEngine.kt');tone=read('Iris26978CFinalOutput.kt');gpu=read('GpuReferenceGainmapProducer.kt')
assert 'mergedRenderingSnr27011 = tuningSnr.denoise.takeIf { photo1291 }' in e and 'photoToneCurve27011(transaction.shadows27001)' in e and 'preToneSdr27001 = originalSdr' in e
assert 'Iris26978CFinalOutput.naturalToneStrength27012(' in e and 'tuningSnr.denoise, preparation.finalShortGain)' in e and 'transaction.saturation27005, naturalStrength27012)' in e and 'motion27010("NATURAL_TONE"' in e
assert 'shoulder(8f, 32f, mergedSnr) * (1f - shoulder(2.5f, 4f, finalShortGain))' in tone and 'output[1] = 3.5f' in tone
assert 'uniform float uNaturalStrength27012;' in gpu and 'if (q <= 0.045 || q >= 0.94) return rgb;' in gpu and '0.19*shadowWeight+0.12*midWeight' in gpu and 'rgb*(targetLinear/lum)' in gpu
assert 'softChroma27010' in gpu and 'retainedHeadroom / (sdrLuma + uOffset)' in gpu and 'GL_UNPACK_ROW_LENGTH' in gpu
if live:
 b.exact(R,'27012_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27012_BASE_27011_FULL_APP.sha256','actual predecessor source')
print('PASS sealed C OFF Photo FP16 adaptive tonal shoulder, protected toe and low-light guard; inherited exposure, denoise, sharpen and HDR pipeline preserved')
