#!/usr/bin/env python3
import sys,pathlib,re
import build_27004_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27004'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
def get(n):
 p=[x for x in changed if x.endswith('/'+n)];assert len(p)==1;return (root/p[0]).read_text()
c=get('CaptureController.java');t=get('Iris26981CExposureTracking.java');v=get('Iris26988CPreviewContinuity.java');m=get('MainRenderer.java')
assert 'if (iris26975CSelectedForMotion())' in c and 'raw.getTimestamp()!=previewTs.longValue()' in c
assert 'zoom.ownerCameraId,route.provenOwnerId' in c and 'crop.intersect(visible.cropLeft,visible.cropTop,visible.cropRight,visible.cropBottom)' in c
assert 'freezePhotoZoom27003(' in c and 'zoom.outputLocalZoom,zoom.residualSoftwareZoom' in c
assert 'final boolean persistentClip27004=locked && compRange!=null' in c and '&& !clipping27004 && !persistentClip27004' in c
assert c.index('observeLockedProtection(ts,meter.protectionEv')<c.index('final boolean sceneChanged=locked && mIris26979CTracking.observeLocked27004')
assert 'if(ts<=clipTs || ts<=0L) return false;' in t and 'if(++clipVotes<2) return false;' in t and 'Math.min(1.50f,Math.max(old,appliedEv)' in t
assert 'sceneDirection!=direction' in t and 'ts-sceneSince>=480_000_000L' in t and '250_000_000f' in v
assert 'iris26872ProbeDraw(mSoftwareZoom);' in m and 'private void iris26872ProbeDraw() { iris26872ProbeDraw(1f); }' in m and m.count('iris26872ProbeDraw();')==2
assert 'if(iris27004ProbeZoom>1.0)uv=vec2(0.5)+(uv-vec2(0.5))/iris27004ProbeZoom;' in m
assert 'final boolean retainPartial27004=cLockedGroup' in c and 'Math.min(eligible.size(),maxPreShutter)==frames ? maxPreShutter : 0;' in c
assert 'if (!night) {\n                    final android.graphics.Rect provedCrop' in c and 'if(provedZoom!=null) b.set(CaptureRequest.CONTROL_ZOOM_RATIO,provedZoom);' in c
assert 'if (!night && owner.acceptedResultCount()<2)' in c and 'owner.onCaptureFailed("C exact exposure attempts exhausted; fewer than two physical results")' in c
seq=c[c.index('IRIS_26996_C_TOPUP_EXHAUSTED'):c.index('@Override public void onCaptureSequenceAborted',c.index('IRIS_26996_C_TOPUP_EXHAUSTED'))]
assert seq.index('cSequenceFence.markCameraSequenceEnded()')<seq.index('owner.onCaptureFailed')<seq.index('cReleaseAfterSequence.run()')
assert 'if (!night) iris27003CWatchdog(owner' in c and 'if (night) cWatchdog.start();' in c and 'owner.fenceCancellation27003();' in c
assert 'mIris27003RetiredCReader=reader; closeCamera(); restartCamera();' in c and 'cameraAck.get() && rawAck.get()' in c
assert '3L * frames * Math.max(100L, Math.max(exposure / 1_000_000L,' in c
if live:
 b.exact(R,'27004_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27004_BASE_27003_FULL_APP.sha256','actual predecessor source')
  for name,start in [('Iris26988CPreviewContinuity.java','    public static float matchGain(')]:
   p=next(x for x in changed if x.endswith('/'+name));old=(b.BASE/p).read_text();new=get(name);assert old[old.index(start):]==new[new.index(start):]
print('PASS exact C metering/preview/capture scope, independent protection and recovery, all inherited processing/native files protected')
