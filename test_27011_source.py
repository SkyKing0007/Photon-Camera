#!/usr/bin/env python3
import sys
import build_27011_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27011'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
e=read('Iris26975CPinnedDonorProEngine.kt');tone=read('Iris26978CFinalOutput.kt');gpu=read('GpuReferenceGainmapProducer.kt');ae=read('RawSceneExposureEstimator.kt');matcher=read('RawSceneExposureMatcher.kt');co=read('RawCaptureProfileCoordinator.kt')
assert 'mergedRenderingSnr27011 = tuningSnr.denoise.takeIf { photo1291 }' in e and 'photoToneCurve27011(transaction.shadows27001)' in e and 'preToneSdr27001 = originalSdr' in e
assert 'isHighPrecisionEncodedSdr27011' in e and 'Iris26978CFinalOutput.prepareSdr(originalSdr)' in e and 'IRIS_27011_RENDER_LATITUDE' in ae
assert 'FloatArray(256)' in tone and 'output[1] = 3.5f' in tone and 'uniform vec4 uLegacyTone[64]' in gpu and 'continuousTone27011' in gpu and 'GL_UNPACK_ROW_LENGTH' in gpu
assert 'softChroma27010' in gpu and 'candidate.finalShortGain >= donorFusion.finalShortGain' in ae and 'candidate.finalLongGain) == 0f' in ae and 'stats27011.sensorNormalized' in ae and 'allCapped27011' in ae
assert 'mergedRenderingSnr27011: Float? = null' in co and 'mergedRenderingSnr27011: Float? = null' in matcher and 'mergedRenderingSnr27011: Float? = null' in ae
if live:
 b.exact(R,'27011_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27011_BASE_27010_FULL_APP.sha256','actual predecessor source')
print('PASS sealed C OFF Photo high precision path and RAW/SNR/headroom gate; original capture, denoising, sharpening and MotionTrace owners protected')
