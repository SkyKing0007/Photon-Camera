#!/usr/bin/env python3
import sys, tempfile, subprocess, shutil, re, hashlib
from pathlib import Path
import build_27025_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27025'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
p=next(p for p in changed if p.endswith('/Iris26998GlesMgcRawSpatialStacker.kt'));s=(root/p).read_text()
cal=next(p for p in changed if p.endswith('/Iris27025BurstNoiseCalibration.kt'));t=(root/cal).read_text()
a=s.split('private fun processSabreFrames(',1)[1].split('private fun renderSabreExtract(',1)[0]
assert a.index('calibrateNormalNoise27025(frames, resolvedNoiseModels)')<a.index('beginHotPixelSuppression')<a.index('createBayerKernelTuning')<a.index('createSabreNoiseLut')<a.index('renderSabreRejection')
for term in ['noiseOverride27025 = calibratedNoise27025','noiseOverride27020 = calibratedNoise27025','calibrationForFrame(frame, exposureScale, kernelTuning, calibratedNoise27025)','val empiricalReference27024=if(calibratedNoise27025==null)','referenceNoiseFloor27024(referenceExtracted,zeroFlow,referenceCalibration.blackLevels,','refActualNoiseValid27025 && refActualNoise != null','Iris27024NoiseSupport.conservative','resolveNoiseSupport27024','mgcDenoiseReadNoise = mergedNoiseModel.read','mgcDenoiseShotNoise = mergedNoiseModel.shot','mgcDenoiseCorrelation = mergedNoiseModel.correlation','mgcDenoiseTuningSnr = finishRawDenoiseSnr','mgcSharpenTuningSnr = kernelTuning.referenceSnr','coherenceScale = sensorSizeGroup27019.coherence']:
 assert term in a,term
assert 'val noiseModel = noiseOverride27025 ?: noiseModelForFrame(frame)' in s
assert 'val frameNoiseModel = noiseOverride27020 ?: noiseModelForFrame(frame)' in s
assert 'noiseProfileSelection !is RawNoiseProfileSelection.Camera2' in s and 'RawNoiseModelSource.CAMERA2_PER_FRAME' in s
assert 'models.any { !it.model.canonicalChannelPairs(cfaPattern).contentEquals(pairs) }' in s
assert 'Iris27025BurstNoiseCalibration.estimate' in s and s.count('calibrateNormalNoise27025(')==2
assert 'if(outS.contentEquals(shot)&&outR.contentEquals(read))return null' in t
assert 'val train = Array(4)' in t and 'val validation = Array(4)' in t
assert 'fun estimate(' in t and 'if(new.shot>old.shot*8||new.read>old.read*8)return null' in t
assert not any(p.startswith(('app/src/main/cpp/','app/src/main/jniLibs/')) or p=='app/build.gradle' for p in changed)
# Explicit protected ownership paths; exact hash comparison guards *all* other files.
for name in ('CaptureController.java','GlesMgcRawSabreProcessor.kt','RawNoiseModel.kt','RawNoiseProfileSelection.kt','Iris27020SabreAuxiliaryShaders.kt','Iris27023RawCalibration.kt','Iris27024NoiseSupport.kt','Iris27024StageDump.kt','RawDemosaicProcessor.kt','Iris26998MgcGpuDenoiseConfig.kt','MgcChromaNoiseModel.kt','Iris27018ChromaCleanup.kt','MgcSabreMergedNoiseModel.kt','MgcSabreNoiseEstimatesLut.kt','MgcSabreKernelTuning.kt','PhotonSensorSizeGroup.kt','MgcSharpenCurveBuilder.kt','Iris26975CPinnedDonorProEngine.kt','GpuReferenceGainmapProducer.kt','Iris26998GlesMgcSabreResolveShaders.kt'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name
 assert all(base[p]==expected[p] for p in paths),name
if live:
 b.exact(R,'27025_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  old=(b.BASE/p).read_text()
  # Full deterministic transform of exact authority; the helper is the only new source.
  with tempfile.TemporaryDirectory() as td:
   d=Path(td)
   for rel in [p,'app/version.properties']:
    dest=d/rel;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(b.BASE/rel,dest)
   subprocess.run([sys.executable,'-S',str(R/'transform_27025.py'),str(d)],check=True)
   assert all(b.sha(d/rel)==expected[rel] for rel in [p,'app/version.properties'])
  assert re.findall(r'"""(.*?)"""',old,re.S)==re.findall(r'"""(.*?)"""',s,re.S),'shader literals changed'
  for name in ('renderSabreResolve','renderSabreDehomogenize','estimatedTextureBytes','renderSabreCoverage','maxSabreAccumulatedWeight','calibrationForFrame','referenceNoiseFloor27024','noiseFrame27024','createSabreNoiseLut','renderSabreRejection','renderSabreMerge','resolveNoiseSupport27024'):
   anchor='    private fun '+name+'(';assert old.count(anchor)==s.count(anchor)>0,name
   assert [v.split('\n    }',1)[0] for v in old.split(anchor)[1:]]==[v.split('\n    }',1)[0] for v in s.split(anchor)[1:]],name
  assert old.split('    private fun processSabreFrames(',1)[0]==s.split('    private fun processSabreFrames(',1)[0],'Spatial or non-Sabre entry changed'
print('PASS single calibrated NORMAL authority, original fallback, 27024 chroma and actual weighted noise propagation, HDR/native/other-mode protection')
