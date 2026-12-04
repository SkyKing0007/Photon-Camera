#!/usr/bin/env python3
import sys,xml.etree.ElementTree as ET
import build_27024_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27024'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
path=lambda n:next(p for p in changed if p.endswith('/'+n))
read=lambda n:(root/path(n)).read_text()
for n in ('CaptureController.java','Iris27020CAuxiliaryPolicy.java','Iris27020CAuxiliaryRawSpool.kt','Iris26972CCamera2ShutterSession.kt','Iris27018ChromaCleanup.kt','Iris26998GlesMgcSabreResolveShaders.kt','GlesMgcGreenDemosaicShaders.kt','PhotonSensorSizeGroup.kt','MgcSabreMergedNoiseModel.kt','PhotonSharpenTuning.kt','MgcRawMaxDenoiseTuning.kt','MgcSharpenCurveBuilder.kt','GlesMgcRawSabreShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt','Iris26975CDonorStackFrameAdapter.kt','Iris26975COriginalRawBurst.kt','Iris26979CExif.kt','Iris26972CPhysicalRawSpool.kt','Iris27020CAuxiliaryRendezvous.java','Iris27023AuxiliaryLateResolve.kt','DngPhotonProfileGainTableAlgorithm.kt','RawLinearUintToFloatPass.kt','Iris26975CPinnedDonorProEngine.kt'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 assert all(base[p]==expected[p] for p in paths),n
s=read('Iris26998GlesMgcRawSpatialStacker.kt');h=read('RawDemosaicProcessor.kt');a=read('Iris27020SabreAuxiliaryShaders.kt');g=read('Iris26998MgcGpuDenoiseConfig.kt');c=read('Iris27023RawCalibration.kt');d=read('Iris27024StageDump.kt')
for term in ('if(scene27020==accumulatedColor) renderSabreDehomogenize(', 'Iris27020SabreAuxiliaryShaders.gather','Iris27023RawCalibration.qualify','Iris27020SabreAuxiliaryShaders.shortLayer27023','buildReferenceAlignmentProducts(pyramid)','localShort27023=isShort','auxShortCount27020 = shortCount27020','auxiliaryShortLayer27023 = exportedShortLayer27023','GLES30.GL_RGBA8,\n            GLES30.GL_RGBA8UI,','coherenceScale = sensorSizeGroup27019.coherence','mgcDenoiseReadNoise = mergedNoiseModel.read','auxCoverage27023(hdrExport27020)','support27024 = normalSupport27024','Iris27024NoiseSupport.summarize','Iris27024NoiseSupport.conservative','referenceNoiseFloor27024','Iris27020SabreAuxiliaryShaders.shadowAlignment27024'):
 assert term in s,term
assert 'Iris27020SabreAuxiliaryShaders.finishHdr' not in s
assert 'MgcSabreMergedNoiseModel.merge(' not in s.split('val normalSupport27024=',1)[1].split('val finishRawDenoiseSnr',1)[0]
assert 'else{reject27021("per_phase_calibration_unqualified");continue}' in s
assert 'shortStructuralInliers>=.65f*shortStructuralObserved' in a and 'quality.isFinite() && quality>=.35' in a and 'uAuxRole == 2 && va >= 0.9 * vr' in a
assert 'fun assess27021' in a and 'good>=3.0&&bad==0.0' in a
assert 'source.storage == GpuLinearRgbStorage.RGBA16UI &&' in h.split('fun materializeGpuLinearRgbSource',1)[1].split('fun ',1)[0]
assert h.index('stageDump27024?.capture("01_resolved"')<h.index('observeRawStackNoise(workingFloatTexture')<h.index('stageDump27024?.capture("02_denoised"')<h.index('Iris27018ChromaCleanup.render(')<h.index('stageDump27024?.capture("03_chroma_cleanup"')<h.index('Iris27023AuxiliaryLateResolve.render(')
assert 'if(!shortApplied27023) renderLinearRawFloatToUint(' in h and 'auxiliaryRangeScale27023 = if(shortApplied27023)' in h
assert 'photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT' in h
assert 'if(photo1291 && mode==MgcSpatialGpuDenoiseMode.SABRE_DEFAULT) Iris27024StageDump.open' in h
assert 'if(useDonorRawMax27015) MgcChromaNoiseModel.withObservedFloor27024(base,observation?.chroma) else base' in g
assert 'val useDonorRawMax27015 = adjustablePhoto27008 && useSabreModel' in g
assert 'getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)' in d and 'if(!enabled)return null' in d
assert 'fun qualify(' in c and 'verified_metadata' in c
x=ET.parse(root/'app/src/main/res/xml/preferences.xml');ns='{http://schemas.android.com/apk/res/android}';items=[e for e in x.iter() if e.get(ns+'key')=='pref_iris_27024_intermediate_dump'];assert len(items)==1 and items[0].get(ns+'defaultValue')=='false'
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
if live:
 b.exact(R,'27024_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  p=path('Iris26998GlesMgcRawSpatialStacker.kt');old=(b.BASE/p).read_text();new=(R/p).read_text()
  for name in ('renderSabreResolve','renderSabreDehomogenize','estimatedTextureBytes','renderSabreCoverage','maxSabreAccumulatedWeight','calibrationForFrame'):
   anchor='    private fun '+name+'(';assert old.count(anchor)>=1 and new.count(anchor)>=1
   assert old.split(anchor,1)[1].split('\n    }',1)[0]==new.split(anchor,1)[1].split('\n    }',1)[0],name
  p=path('Iris27020SabreAuxiliaryShaders.kt');old=(b.BASE/p).read_text();new=(R/p).read_text();start=new.index('    // Sparse evaluation of the exact full-resolution RBF gather.');end=new.index('    /** All three groups',start);new=new[:start]+new[end:];start=new.index('    // GAIN only: protect chroma');end=new.index('    private val reciprocalUniforms',start);new=new[:start]+new[end:];assert old==new,'legacy gather, combine, highlight, acceptance algorithms changed'
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS measured support and per-phase calibration Photo-only scope; original geometry, SHORT, capture, texture accounting and other modes protected')
