#!/usr/bin/env python3
import sys
import build_27021_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27021'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
path=lambda n:next(p for p in changed if p.endswith('/'+n))
read=lambda n:(root/path(n)).read_text()
s=read('Iris26998GlesMgcRawSpatialStacker.kt');assert 'if(scene27020==accumulatedColor) renderSabreDehomogenize(' in s and 'Iris27020SabreAuxiliaryShaders.gather' in s and 'Iris27020SabreAuxiliaryShaders.finishHdr' in s and 'auxShortCount27020 = shortCount27020' in s and 'baselineExposureEv = if(rangeScale27020<1f)' in s and 'coherenceScale = sensorSizeGroup27019.coherence' in s
s=read('Iris26975CPinnedDonorProEngine.kt');assert 'frames = frames + auxiliaryFrames27020' in s and 'val auxiliaryFrames27020 = if (photo1291)' in s and 'baselineExposureEv = merged.baselineExposureEv?.plus(' in s and 'gpuLinearRgbSource = denoisedSource' in s and 'rawGpuGainmapProducer.build' in s
for n in ('CaptureController.java','Iris26972CCamera2ShutterSession.kt','Iris27020CAuxiliaryPolicy.java','Iris27018ChromaCleanup.kt','RawDemosaicProcessor.kt','Iris26998GlesMgcSabreResolveShaders.kt','GlesMgcGreenDemosaicShaders.kt','PhotonSensorSizeGroup.kt','MgcSabreMergedNoiseModel.kt','PhotonSharpenTuning.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcRawMaxDenoiseTuning.kt','MgcSharpenCurveBuilder.kt','GlesMgcRawSabreShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 for p in paths:assert base[p]==expected[p],p
s=read('Iris26998GlesMgcRawSpatialStacker.kt');assert 'Iris27020SabreAuxiliaryShaders.assess27021' in s
assert 'shortPostResolveSampleCoverage=' in s and 'gainPreResolveSampleCoverage=' in s
s=read('Iris27020SabreAuxiliaryShaders.kt');assert '(if(isShort) inliers>=.65f*observed else quality.isFinite() && quality>=.35)' in s
assert 'if (uAuxRole == 2 && va >= 0.9 * vr) return 0.0;' in s and 'else if(uShort)' in s and 'uShort&&speed>15.0' in s
assert 'uAuxSharpnessRamp' in s and 'finalEvidence27021' in s
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
if live:
 b.exact(R,'27021_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27021_BASE_27020_FULL_APP.sha256','actual predecessor source')
  p=path('Iris26998GlesMgcRawSpatialStacker.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  marker='// The optional groups never alter the NORMAL frame count, exposure, weights or coverage.'
  assert old.split(marker,1)[0]==new.split(marker,1)[0], 'NORMAL reconstruction changed'
  p=path('Iris26975CDonorStackFrameAdapter.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  marker='private fun adaptFrames('; assert old.split(marker,1)[1]==new.split(marker,1)[1], 'NORMAL adapter changed'
  p=path('Iris26975CPinnedDonorProEngine.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  # Only the private JPEG EXIF callback may differ in the pinned engine.
  assert old.split('baseExifWriter =',1)[0]==new.split('baseExifWriter =',1)[0]
  assert old.split(') && Jpeg444ExportEncoder.isJpegR',1)[1]==new.split(') && Jpeg444ExportEncoder.isJpegR',1)[1]
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 host=(folder/'raw/RawDemosaicProcessor.kt').read_text();assert 'if (photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT)' in host and host.index('Iris27018ChromaCleanup.render(')<host.index('val gpuReturnStartNs = System.nanoTime()')
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS Photo-only optional capture/fusion, normal exposure and protected render/native source')
