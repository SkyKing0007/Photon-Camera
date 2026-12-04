#!/usr/bin/env python3
import sys
import build_27022_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27022'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
path=lambda n:next(p for p in changed if p.endswith('/'+n))
read=lambda n:(root/path(n)).read_text()
s=read('Iris26998GlesMgcRawSpatialStacker.kt')
assert 'if(scene27020==accumulatedColor) renderSabreDehomogenize(' in s and 'Iris27020SabreAuxiliaryShaders.gather' in s and 'Iris27020SabreAuxiliaryShaders.finishHdr' in s and 'auxShortCount27020 = shortCount27020' in s and 'baselineExposureEv = if(rangeScale27020<1f)' in s and 'coherenceScale = sensorSizeGroup27019.coherence' in s
assert 'GLES30.GL_RGBA8,\n            GLES30.GL_RGBA8UI,' in s and 'shortStructuralObserved=' in s
for n in ('Iris27018ChromaCleanup.kt','RawDemosaicProcessor.kt','Iris26998GlesMgcSabreResolveShaders.kt','GlesMgcGreenDemosaicShaders.kt','PhotonSensorSizeGroup.kt','MgcSabreMergedNoiseModel.kt','PhotonSharpenTuning.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcRawMaxDenoiseTuning.kt','MgcSharpenCurveBuilder.kt','GlesMgcRawSabreShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 for p in paths:assert base[p]==expected[p],p
for n in ('Iris26975CDonorStackFrameAdapter.kt','Iris26975CPinnedDonorProEngine.kt','Iris26975COriginalRawBurst.kt','Iris26979CExif.kt','MultiFrameStacker.kt','Iris26972CPhysicalRawSpool.kt','Iris27020CAuxiliaryRendezvous.java'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 assert all(base[p]==expected[p] for p in paths),n
s=read('Iris27020SabreAuxiliaryShaders.kt')
assert 'shortStructuralInliers>=.65f*shortStructuralObserved' in s and 'quality.isFinite() && quality>=.35' in s
assert 'if (uAuxRole == 2 && va >= 0.9 * vr) return 0.0;' in s and 'uShort&&speed>15.0' in s and 'uAuxSharpnessRamp' in s and 'finalEvidence27021' in s
assert 'float v=vr+va;' in s and 'x.b>=0.002' in s
assert 'Policy.beneficialShadowQuads' in read('Iris27020CAuxiliaryRawSpool.kt') and '<=.05f' in read('Iris27020CAuxiliaryRawSpool.kt')
assert 'owner.auxiliaryReferenceFocus27022()' in read('CaptureController.java') and 'physicalKeys27022.contains(CaptureRequest.LENS_FOCUS_DISTANCE)' in read('CaptureController.java')
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
if live:
 b.exact(R,'27022_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27022_BASE_27021_FULL_APP.sha256','actual predecessor source')
  p=path('Iris26998GlesMgcRawSpatialStacker.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  marker='// The optional groups never alter the NORMAL frame count, exposure, weights or coverage.'
  assert old.split(marker,1)[0]==new.split(marker,1)[0], 'NORMAL reconstruction changed'
  p=path('CaptureController.java');old=(b.BASE/p).read_text();new=(R/p).read_text()
  start='final java.util.ArrayList<CaptureRequest> auxRequests =';end='// Do not reset or fabricate the normal fence'
  assert old.split(start,1)[0]==new.split(start,1)[0] and old.split(end,1)[1]==new.split(end,1)[1], 'nonaux capture changed'
  p=path('Iris26972CCamera2ShutterSession.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  assert new.replace('    fun auxiliaryReferenceFocus27022():Float=auxiliary27020?.referenceFocus27022() ?: Float.NaN\n\n','',1)==old
  p=path('Iris27020SabreAuxiliaryShaders.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  assert old.split('val gather:',1)[1].split('val alignmentEvidence',1)[0]==new.split('val gather:',1)[1].split('val alignmentEvidence',1)[0], 'gather/combine changed'
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 host=(folder/'raw/RawDemosaicProcessor.kt').read_text();assert 'if (photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT)' in host and host.index('Iris27018ChromaCleanup.render(')<host.index('val gpuReturnStartNs = System.nanoTime()')
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS Photo-only auxiliary changes, original NORMAL, render/native and other mode protection')
