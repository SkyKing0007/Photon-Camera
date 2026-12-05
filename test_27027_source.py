#!/usr/bin/env python3
import sys
import build_27027_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27027'
changed,base,expected=b.scope()
prefix='app/src/main/cpp/iris26985c_lkr2420/tools/lkr-lite/src/main/cpp/'
v2paths=['app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975CPinnedDonorProEngine.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris26998GlesMgcRawSpatialStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27027SharpenSupport.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/MultiFrameStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/PhotonSharpenTuning.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/GlesMgcSharpen.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/GlesMgcSharpenShaders.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27027AdaptiveMetering.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/MgcGuidedUpsample.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/MgcSharpen.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawCaptureProfileCoordinator.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawDemosaicProcessor.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawSceneExposureEstimator.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawSceneExposureMatcher.kt']
assert all(p.startswith(prefix) or p=='app/version.properties' or p in v2paths for p in changed)
assert set(v2paths) <= changed
assert all(b.sha(root/p)==expected[p] for p in changed)
for name in ('Iris27026NoiseCalibration.kt','Iris26998GlesMgcSabreResolveShaders.kt','Iris27024NoiseSupport.kt','Iris26985CLkrNative.java','GlesIris26983COnLkrBridge.java','CaptureController.java','lkrl_jni.cpp','lkrl_finish.cpp'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name
 assert all(base[p]==expected[p] for p in paths),name
checks={'lkrl_solver.cpp':['finelk_on = fine && normal','gpu_->copy(dpp, db, nLR * 12)','gate_median && s == 2 && !hdr','MeasureDctNoiseSpectrum','static_assert(sizeof(DctPush) == 120','const bool alias = normal && alias_env'], 'lkrl_full.cpp':['!hdr && !coarse_crop','ApplyGreenMap(gmap','s == 2 && !hdr && !prm.paper_parity && !sp.no_prior','LkAffineT','improves_robust'], 'lkrl_adapter.cpp':['!prm.no_prior && !prior','lp.dct_wiener = lp.dct ? prm.dct_wiener'], 'CMakeLists.txt':['upfine finelk perpix rescue_e'], 'shaders/rescue_apply.comp':['median9','unpackHalf2x16','strict'], 'shaders/lkr/dct_x.glsl':['float wien2','int sho','pc.sho + j*8 + r'], 'shaders/finelk.comp':['layout(std430, binding = 5)','misfitScale'], 'shaders/perpix.comp':['layout(std430, binding = 5)','dout[']}
for p,terms in checks.items():
 s=(root/(prefix+p)).read_text()
 for t in terms:assert t in s,(p,t)
for filename,terms in {
 'Iris26975CPinnedDonorProEngine.kt':['sharpenSupport27027 = merged.sharpenSupport27027.takeIf { photo1291 }','if (photo1291 && merged.fastMomentsRawStats?.baseFrameMetering != null)','adaptiveMetering27027 = meteringTarget27027'],
 'Iris26998GlesMgcRawSpatialStacker.kt':['mgcSharpenTuningSnr = kernelTuning.referenceSnr','shortCount27020 == 0','selectedBaseTimestamp27027 = frames.first().sensorTimestampNs'],
 'RawSceneExposureEstimator.kt':['baselineFusion27027','newClipping <= baseClipping','adaptiveFusion27027 ?: baselineFusion27027'],
 'MgcSharpen.kt':['curveStrength > 0f'],
 'RawDemosaicProcessor.kt':['if (hasActiveWarp) photonSharpenTuning.copy(sharpenSupport27027 = null)','config.photonSharpenTuning.copy(sharpenSupport27027 = null)'],
}.items():
 p=next(p for p in v2paths if p.endswith('/'+filename));text=(root/p).read_text()
 for term in terms:assert term in text,(filename,term)
if live:b.exact(R,'27027_EXPECTED_FULL_APP.sha256','live source scope')
print('PASS private C ON LK-R source scope and C OFF Photo isolated adaptive scope and protected runtime')
