#!/usr/bin/env python3
import sys
import build_27010_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27010'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
raw=read('RawDemosaicProcessor.kt');srgb=read('RawSrgbPass.kt');matrix=read('RawLinearRcdPass.kt');profile=read('AdobeCurveToneAlgorithm.kt');uniforms=read('RawProfileExposureGl.kt');tone=read('GpuReferenceGainmapProducer.kt');motion=read('MotionTrace.java');capture=read('Iris26972CCamera2ShutterSession.kt');engine=read('Iris26975CPinnedDonorProEngine.kt')
assert 'val adaptiveGamut27010 = photonSharpenTuning.adaptiveMaster27007 && useAdobeProfilePipeline' in raw and 'borrowedGpuSource != null && actualWidth.toLong() * actualHeight <= 14_000_000L' in raw and '(photonHdrRatio ?: 0f) >= 4f' not in raw
assert 'usesGuidedToneUpsample(outputGeometry) && !nativeHdrFinish27009' in raw and 'naturalHighlight27009 = adaptiveGamut27010' in raw and 'toMgcCurveStrength27007(sharpeningValue)' in raw and 'adjustablePhoto27008 = photo1291' in raw
assert 'val naturalHighlight27009: Boolean = false' in srgb and 'if (uNaturalHighlight27009 != 0)' in srgb
assert 'val adaptiveGamut27010: Boolean = false' in matrix and 'val adaptiveGamut27010: Boolean = false' in uniforms and 'iris27010ProfileRange(color)' in profile and 'softChroma27010' in tone
assert 'public static void experimentC(' in motion and 'Log.flushMotionNow();' in motion and 'C_MOTION_TRACE shot=' in motion and 'motion27010("TERMINAL"' in capture and 'motion27010("HDRNET"' in engine
if live:
 b.exact(R,'27010_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27010_BASE_27009_FULL_APP.sha256','actual predecessor source')
print('PASS exact 27010 C OFF source scope, continuous color shoulder, bounded native resolution, independent trace; old sharpening/denoise owners retained')
