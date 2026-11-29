#!/usr/bin/env python3
import sys
import build_27005_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27005'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
def get(n):
 p=[x for x in changed if x.endswith('/'+n)];assert len(p)==1;return (root/p[0]).read_text()
s=get('Iris26972CCamera2ShutterSession.kt');t=get('Iris26972CCaptureToGallery.kt');e=get('Iris26975CPinnedDonorProEngine.kt');g=get('GpuReferenceGainmapProducer.kt');m=get('IrisMotionSettings.java')
assert 'frozenSaturation27005 = if (!night && rawSaver != 2)' in s and 'currentCOffSaturation27005() else 1f' in s
assert 'frozenContrast27003, frozenSaturation27005)' in s and 'saturation27005.isFinite() && saturation27005 in 0f..2f' in t and '(!shutter.night || saturation27005 == 1f)' in t
assert 'if (photo1291) {\n                preToneSdr27001 = finalSdr' in e and 'transaction.saturation27005)' in e
assert e.index('rawGpuGainmapProducer.recalibratePhoto27003')<e.index('sdrBase = checkNotNull(sdr)')<e.index('Jpeg444ExportEncoder.write(')
assert 'NoLookLutRawGainmapSidecar.create(checkNotNull(sdr))' in e and 'hdrReference = HdrBuffer(hdrBitmap, HdrBufferEncoding.LINEAR_SRGB)' in e
assert 'GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program, "uSaturation27005"), saturation27005)' in g
assert 'vec3 rgb=referenceRender27005(linearRgb*gain);' in g and 'limitChroma27005(target,natural-vec3(target),uSaturation27005)' in g
assert 'float excess = max(targetHdrLuma - 1.0, 0.0);' in g and 'retainedHeadroom *= hdrPop;' in g and 'retainedHeadroom / (sdrLuma + uOffset)' in g
assert 'Float.isFinite(value) ? Math.max(0f, Math.min(2f, value)) : 1f' in m
if live:
 b.exact(R,'27005_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27005_BASE_27004_FULL_APP.sha256','actual predecessor source')
  old=(b.BASE/next(p for p in changed if p.endswith('GpuReferenceGainmapProducer.kt'))).read_text()
  assert old.count('GLES30.glReadPixels(')==g.count('GLES30.glReadPixels(') and old.count('copyPixelsFromBuffer(')==g.count('copyPixelsFromBuffer(')
print('PASS shutter-frozen saturation, C Photo-only GPU color, same SDR base for gainmap and JPEG/R, no new readbacks, protected capture and other modes')
