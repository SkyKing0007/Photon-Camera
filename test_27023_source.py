#!/usr/bin/env python3
import sys
import build_27023_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27023'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
path=lambda n:next(p for p in changed if p.endswith('/'+n))
read=lambda n:(root/path(n)).read_text()
# Protect every predecessor runtime path except explicitly sealed C OFF Photo helpers and version.
for n in ('CaptureController.java','Iris27020CAuxiliaryPolicy.java','Iris27020CAuxiliaryRawSpool.kt','Iris26972CCamera2ShutterSession.kt','Iris27018ChromaCleanup.kt','Iris26998GlesMgcSabreResolveShaders.kt','GlesMgcGreenDemosaicShaders.kt','PhotonSensorSizeGroup.kt','MgcSabreMergedNoiseModel.kt','PhotonSharpenTuning.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcRawMaxDenoiseTuning.kt','MgcSharpenCurveBuilder.kt','GlesMgcRawSabreShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt','Iris26975CDonorStackFrameAdapter.kt','Iris26975COriginalRawBurst.kt','Iris26979CExif.kt','Iris26972CPhysicalRawSpool.kt','Iris27020CAuxiliaryRendezvous.java'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 assert all(base[p]==expected[p] for p in paths),n
s=read('Iris26998GlesMgcRawSpatialStacker.kt');h=read('RawDemosaicProcessor.kt');a=read('Iris27020SabreAuxiliaryShaders.kt');e=read('Iris26975CPinnedDonorProEngine.kt')
for term in ('if(scene27020==accumulatedColor) renderSabreDehomogenize(', 'Iris27020SabreAuxiliaryShaders.gather','Iris27023RawCalibration.estimate','Iris27020SabreAuxiliaryShaders.shortLayer27023','buildReferenceAlignmentProducts(pyramid)','localShort27023=isShort','auxShortCount27020 = shortCount27020','auxiliaryShortLayer27023 = exportedShortLayer27023','GLES30.GL_RGBA8,\n            GLES30.GL_RGBA8UI,','coherenceScale = sensorSizeGroup27019.coherence','mgcDenoiseReadNoise = mergedNoiseModel.read','auxCoverage27023(hdrExport27020)'):
 assert term in s,term
assert 'Iris27020SabreAuxiliaryShaders.finishHdr' not in s
assert 'exportGpuLinearRgbSource && gpuLinearRgbStorage == GpuLinearRgbStorage.RGBA16F' in s
assert 'else{reject27021("empirical_calibration_unqualified");continue}' in s
assert 'shortStructuralInliers>=.65f*shortStructuralObserved' in a and 'quality.isFinite() && quality>=.35' in a and 'uAuxRole == 2 && va >= 0.9 * vr' in a
assert 'fun assess27021' in a and 'good>=3.0&&bad==0.0' in a
assert 'source.storage == GpuLinearRgbStorage.RGBA16UI &&' in h.split('fun materializeGpuLinearRgbSource',1)[1].split('fun ',1)[0]
assert h.index('observeRawStackNoise(workingFloatTexture')<h.index('Iris27018ChromaCleanup.render(')<h.index('Iris27023AuxiliaryLateResolve.render(')
assert 'if(!shortApplied27023) renderLinearRawFloatToUint(' in h and 'auxiliaryRangeScale27023 = if(shortApplied27023)' in h
assert 'photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT' in h
assert 'halfBits27023 = halfBits27023' in h and 'uHalfBits27023' in read('DngPhotonProfileGainTableAlgorithm.kt') and 'uHalfBits27023' in read('RawLinearUintToFloatPass.kt')
assert 'denoisedSource.auxiliaryRangeScale27023' in e and 'merged.auxShortCount27020 == 0 || shortApplied27023' in e
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
if live:
 b.exact(R,'27023_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27023_BASE_27022_FULL_APP.sha256','actual predecessor source')
  p=path('Iris26998GlesMgcRawSpatialStacker.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  marker='// The optional groups never alter the NORMAL frame count, exposure, weights or coverage.'
  assert old.split(marker,1)[0]==new.split(marker,1)[0].replace('        var exportedShortLayer27023 = 0\n','',1),'NORMAL reconstruction changed'
  # Whole existing core functions are retained verbatim, including noise model and texture accounting.
  for name in ('renderSabreResolve','renderSabreDehomogenize','estimatedTextureBytes'):
   anchor='    private fun '+name+'(';assert old.count(anchor)>=1 and new.count(anchor)>=1
   assert old.split(anchor,1)[1].split('\n    }',1)[0]==new.split(anchor,1)[1].split('\n    }',1)[0],name
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS exact Photo-only changes; original NORMAL reconstruction, capture, tuning, render/native and other mode protection')
