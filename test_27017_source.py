#!/usr/bin/env python3
"""Exact C OFF Photo-only SDR/HDR render scope and continuous white contract."""
import sys
import build_27017_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27017'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
planner=read('Iris26978CFinalOutput.kt');engine=read('Iris26975CPinnedDonorProEngine.kt');gpu=read('GpuReferenceGainmapProducer.kt');adobe=read('AdobeCurveToneAlgorithm.kt');srgb=read('RawSrgbPass.kt')
assert 'val span=maxOf(p95-p10, (p99-p10)*0.85f)' in planner
assert 'val hdrBalance = strength * smooth27013(.28f,.55f,span)' in planner
assert 'val weight=strength*confidence*(1f-hdrBalance)' in planner
assert 'smooth27013(.26f,.40f,p50)' not in planner and 'brightFraction' not in planner
assert 'if (photo1291) {' in engine and 'rawRenderingEngine = RawRenderingEngine.AdobeCurve' in engine
assert 'if (photo1291) PhotonSharpenTuning.PHOTO_27007 else PhotonSharpenTuning.DEFAULT' in engine
assert 'preToneSdr27001 = preToneSdr27001,' in engine and 'hdrBalance27016 = hdrBalance27016,' not in engine
assert 'policy=27017_continuous_render' in engine
assert 'if (uMeasure27013==0) rgb=balanceHdr27016(rgb);' in gpu
assert 'if (uHdrBalance27016 <= 0.0) return rgb;' not in gpu and 'float roll=' not in gpu
assert 'float whiteFade=smoothstep(0.90,1.0,q);' in gpu and 'float restraint=1.0-0.18*warm*chroma;' in gpu
assert 'if (uAdaptiveGamut27010 && !uProfileExposureSupportOverrange) color = iris27010ProfileRange(color);' in adobe
assert 'yp = 0.96 + 0.04 * t * (2.0 - t);' in adobe and 'if (yp >= 1.0) return vec3(1.0);' in adobe
assert 'if (uNaturalHighlight27009 != 0) color = naturalHighlight27009(color);' in srgb
assert 'if (y >= 1.0) return vec3(1.0);' in srgb and 'delta *= 1.0 - smoothstep(0.86, 1.0, y);' in srgb
assert 'correctedPhotoBase = preTone != null,' in gpu and 'uPreToneSdrTexture' not in gpu
assert 'strengthRatio = 1.0 + finalHighlight * headroomWeight * excessGain;' in gpu
assert 'targetHdrLuma - 1.0' in gpu and 'RawGainmapMath.MAX_GAIN_RATIO' in gpu
assert 'uRetune27001 != 0' in gpu and 'hdrPop' not in gpu
if live:
 b.exact(R,'27017_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27017_BASE_27016_FULL_APP.sha256','actual predecessor source')
 # The unchanged C private caller binds the early shader gates only to PHOTO_27007.
 dem=(R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawDemosaicProcessor.kt').read_text()
 assert 'val adaptiveGamut27010 = photonSharpenTuning.adaptiveMaster27007 && useAdobeProfilePipeline' in dem
 assert 'naturalHighlight27009 = adaptiveGamut27010,' in dem
print('PASS exact C OFF Photo rendering scope, independent highlight white endpoint and gainmap; protected capture, detail, other modes and native/vendor')
