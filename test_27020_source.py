#!/usr/bin/env python3
import sys
import build_27020_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27020'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
path=lambda n:next(p for p in changed if p.endswith('/'+n))
read=lambda n:(root/path(n)).read_text()
s=read('CaptureController.java'); assert 'final boolean cAuxEligible27020 = !night && !cUserManualExposure && cRawSaver27020==0;' in s
aux=s.split('final Runnable cFinishAux27020 =',1)[1].split('// These tags prove per-request ownership',1)[0]
assert 'captureSession.captureBurst(auxRequests' in aux and 'setRepeatingRequest' not in aux and 'CONTROL_AE_MODE_OFF' in aux and 'owner.onAuxFailed27020' in aux
assert 'cAuxPhase27020.compareAndSet(1,2)' in aux
s=read('Iris26998GlesMgcRawSpatialStacker.kt');assert 'if(scene27020==accumulatedColor) renderSabreDehomogenize(' in s and 'Iris27020SabreAuxiliaryShaders.gather' in s and 'Iris27020SabreAuxiliaryShaders.finishHdr' in s and 'auxShortCount27020 = shortCount27020' in s and 'baselineExposureEv = if(rangeScale27020<1f)' in s and 'coherenceScale = sensorSizeGroup27019.coherence' in s
s=read('Iris26975CPinnedDonorProEngine.kt');assert 'frames = frames + auxiliaryFrames27020' in s and 'val auxiliaryFrames27020 = if (photo1291)' in s and 'baselineExposureEv = merged.baselineExposureEv?.plus(' in s and 'gpuLinearRgbSource = denoisedSource' in s and 'rawGpuGainmapProducer.build' in s
for n in ('Iris27018ChromaCleanup.kt','RawDemosaicProcessor.kt','Iris26998GlesMgcSabreResolveShaders.kt','GlesMgcGreenDemosaicShaders.kt','PhotonSensorSizeGroup.kt','MgcSabreMergedNoiseModel.kt','PhotonSharpenTuning.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcRawMaxDenoiseTuning.kt','MgcSharpenCurveBuilder.kt','GlesMgcRawSabreShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 for p in paths:assert base[p]==expected[p],p
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
if live:
 b.exact(R,'27020_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27020_BASE_27019_FULL_APP.sha256','actual predecessor source')
  p=path('CaptureController.java');old=(b.BASE/p).read_text();new=(R/p).read_text();start='private void iris26976CStartIndependentCamera2Owned(';end='private void iris27003CWatchdog('
  assert old.split(start)[0]==new.split(start)[0] and old.split(end)[1]==new.split(end)[1]
  # The original normal request builder/exposure settings remain identical.
  start='// These tags prove per-request ownership';end='final CameraCaptureSession.CaptureCallback'
  assert start in old and start in new
  normal=lambda s:s.split(start,1)[1].split('captureSession.captureBurst',1)[0]
  # Compare the actual NORMAL request creation before timing/watchdog changes.
  a=normal(old);c=normal(new);marker='final java.util.ArrayList<CaptureRequest> requests';a=a.split(marker,1)[1];c=c.split(marker,1)[1]
  assert a[:a.index('captureSession.stopRepeating();')]==c[:c.index('captureSession.stopRepeating();')]
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 host=(folder/'raw/RawDemosaicProcessor.kt').read_text();assert 'if (photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT)' in host and host.index('Iris27018ChromaCleanup.render(')<host.index('val gpuReturnStartNs = System.nanoTime()')
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS Photo-only optional capture/fusion, normal exposure and protected render/native source')
