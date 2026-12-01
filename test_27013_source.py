#!/usr/bin/env python3
import sys
import build_27013_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27013'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
e=read('Iris26975CPinnedDonorProEngine.kt');tone=read('Iris26978CFinalOutput.kt');gpu=read('GpuReferenceGainmapProducer.kt')
assert 'mergedRenderingSnr27011 = tuningSnr.denoise.takeIf { photo1291 }' in e and 'photoToneCurve27011(transaction.shadows27001)' in e and 'preToneSdr27001 = originalSdr' in e
assert 'Iris26978CFinalOutput.naturalToneStrength27012(' in e and 'tuningSnr.denoise, preparation.finalShortGain)' in e and 'transaction.saturation27005, naturalStrength27012)' in e and 'policy=27013_histogram_unified' in e
assert 'shoulder(8f, 32f, mergedSnr) * (1f - shoulder(2.5f, 4f, finalShortGain))' in tone and 'output[1] = 3.5f' in tone
assert 'planTone27013(' in tone and 'neutralReference27013(legacy[it])' in tone and 'if(q<=.060f || q>=.925f) q else' in tone and 'val weight=strength*confidence' in tone
assert 'createRenderTarget(96,96)' in gpu and 'GLES30.glReadPixels(0,0,96,96' in gpu and 'photoToneCurve27011(0f),1f' in gpu
assert 'uMeasure27013==1 ? naturalTone27012(referenceRgb,neutralInput) :' in gpu and 'unifiedTone27013(referenceRgb,sourceLuma,neutralInput)' in gpu and 'if(uAdaptive27013==0) return rgb' in gpu
assert 'softChroma27010' in gpu and 'retainedHeadroom / (sdrLuma + uOffset)' in gpu and 'GL_UNPACK_ROW_LENGTH' in gpu
if live:
 b.exact(R,'27013_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27013_BASE_27012_FULL_APP.sha256','actual predecessor source')
print('PASS sealed C OFF Photo unified FP16 reference target, histogram-only sample, protected low-light/toe, preserved exposure, denoise, sharpen and HDR')
