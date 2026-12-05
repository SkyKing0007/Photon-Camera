#!/usr/bin/env python3
import sys,re
import build_27026_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27026'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
p=next(p for p in changed if p.endswith('/Iris26998GlesMgcRawSpatialStacker.kt'));s=(root/p).read_text()
cal=next(p for p in changed if p.endswith('/Iris27026NoiseCalibration.kt'));t=(root/cal).read_text()
shader=next(p for p in changed if p.endswith('/Iris26998GlesMgcSabreResolveShaders.kt'));g=(root/shader).read_text()
a=s.split('private fun processSabreFrames(',1)[1].split('private fun renderSabreExtract(',1)[0]
assert a.index('calibrateNormalNoise27026(frames, resolvedNoiseModels)')<a.index('beginHotPixelSuppression')<a.index('createBayerKernelTuning')<a.index('createSabreNoiseLut')<a.index('renderSabreRejection')
for term in ['noiseOverride27025 = calibratedNoise27025','noiseOverride27020 = calibratedNoise27025','correctedNoise27026(resolvedNoiseModels[index], correction)','val empiricalReference27024=referenceNoiseFloor27024','refActualNoiseValid27025 && refActualNoise != null','Iris27024NoiseSupport.conservative','resolveNoiseSupport27024','mgcDenoiseReadNoise = mergedNoiseModel.read','mgcDenoiseShotNoise = mergedNoiseModel.shot','mgcDenoiseCorrelation = mergedNoiseModel.correlation','mgcDenoiseTuningSnr = finishRawDenoiseSnr','mgcSharpenTuningSnr = kernelTuning.referenceSnr','coherenceScale = sensorSizeGroup27019.coherence','gainCount27020 == 0','+ retainedSupport27026','adaptiveSupport27026 = resolveSupport27026','it.current.all { texture -> texture in textures }']:
 assert term in a,term
assert 'val noiseModel = noiseOverride27025 ?: noiseModelForFrame(frame)' in s and 'val frameNoiseModel = noiseOverride27020 ?: noiseModelForFrame(frame)' in s
assert 'noiseProfileSelection !is RawNoiseProfileSelection.Camera2' in s and 'RawNoiseModelSource.CAMERA2_PER_FRAME' in s
assert 'frames.size < 2' in s and 'Iris27026NoiseCalibration.measure' in s and 'calibrateNormalNoise27025(' not in s and 'Iris27025BurstNoiseCalibration.estimate' not in s
assert 'if (measurement == null || !measurement.corrected' in s
assert 'val empiricalReference27024=if' not in a
assert 'adaptiveSupport27026: SabreNoiseSupport27024? = null' in s and 'normalFrameCount27026: Int = 1' in s
assert 'if (!uAdaptive27026' in g and 'w.g*w.g/w.a' in g and 'y = adaptiveY27026(source, color, shading, y, accumulatedY);' in g
assert 'light.size>=100' in t and 'dark.size>=50' in t and 'hf.size>=100' in t and 'min(e,4.0)' in t
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
for name in ('CaptureController.java','GlesMgcRawSabreProcessor.kt','RawNoiseModel.kt','RawNoiseProfileSelection.kt','Iris27020SabreAuxiliaryShaders.kt','Iris27023RawCalibration.kt','Iris27024NoiseSupport.kt','Iris27024StageDump.kt','RawDemosaicProcessor.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcChromaNoiseModel.kt','Iris27018ChromaCleanup.kt','MgcSabreMergedNoiseModel.kt','MgcSabreNoiseEstimatesLut.kt','MgcSabreKernelTuning.kt','PhotonSensorSizeGroup.kt','MgcSharpenCurveBuilder.kt','Iris26975CPinnedDonorProEngine.kt','GpuReferenceGainmapProducer.kt'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name
 assert all(base[p]==expected[p] for p in paths),name
if live:
 b.exact(R,'27026_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  old=(b.BASE/p).read_text()
  assert re.findall(r'"""(.*?)"""',old,re.S)==re.findall(r'"""(.*?)"""',s,re.S),'stacker shader literals changed'
  for name in ('renderSabreDehomogenize','estimatedTextureBytes','renderSabreCoverage','maxSabreAccumulatedWeight','calibrationForFrame','referenceNoiseFloor27024','noiseFrame27024','createSabreNoiseLut','renderSabreRejection','renderSabreMerge','resolveNoiseSupport27024'):
   anchor='    private fun '+name+'(';assert old.count(anchor)==s.count(anchor)>0,name
   assert [v.split('\n    }',1)[0] for v in old.split(anchor)[1:]]==[v.split('\n    }',1)[0] for v in s.split(anchor)[1:]],name
  assert old.split('    private fun processSabreFrames(',1)[0]==s.split('    private fun processSabreFrames(',1)[0],'Spatial or non-Sabre entry changed'
print('PASS single calibrated NORMAL authority, restored 27024 chroma floor, actual weighted support, isolated adaptive Resolve and protected runtime')
