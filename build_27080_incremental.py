#!/usr/bin/env python3
"""27080 guarded successor to successful 27063. 27074 Photo rendering with continuous white highlights; real compiler gates retained."""
import argparse,gzip,hashlib,io,json,os,pathlib,re,shutil,subprocess,sys,tarfile,urllib.request,zipfile
R=pathlib.Path(__file__).resolve().parent
SHADER_COUNT=425 # exact current 27080 physical required shader inventory; not skip
TMP=R/'.photon_27080_work';OUT=R/'photon_27080_outputs'
ART=TMP/'27063-success.zip';BASE=TMP/'authority_27063';CAND=TMP/'candidate_27080'
REPO='SkyKing0007/Photon-Camera';BRANCH='experimental-clean-photon-rebuild'
RUN=49128078515;COMMIT='ff52c25ada072c8c2ec8724fd16fc77f44721ac5';ART_ID=16681908436
ART_SHA='1ed45afee95a19cb387da3211e25d4fae2bb61bb573d936df9339c0533a34148'
TAR_SHA='bf9cb36bc862202dce79084c09a4d8dec1cf0f3fe7099936f03b9249d5f59c76'
BUILDER_SHA='ce5ab34c7c735b6ce84486d711f4d299f394d3760bcbafc05a00d779ba9364a4'
WORKFLOW_SHA='16dd4c08277918e0cbcfad194c5df9e53dec2a9ce7f9c5695a715d9c5c281fae'
PRIOR_APK_SHA='c1b02efdb92a9e1a4481ce2642f17857b672f6010ba64faa69e9a742c7a925b7'
PRIOR_APK_NAME='IrisCamera-0.9727063-27063-iris-rawr-debug.apk'
APKNAME='IrisCamera-0.9727080-27080-iris-rawr-debug.apk'
NBASE=2761;NFILES=2560;NCHANGE=53;NADDED=10;NMODIFIED=43;NDELETED=211;NPROTECTED=2507
NATIVE_SHA={'lib/arm64-v8a/liblkrpipeline.so': '037a5f62649dcac7034c789c8e7ea2f250ca818d1c1c364e09a59f6897530105', 'lib/arm64-v8a/libsrpipeline.so': 'f87cc70ad12a69345392a4eb73b6ec33739577ce8c39b7a4916180c344f67069', 'lib/armeabi-v7a/liblkrpipeline.so': '9297eb7c58ca242986bced32bf773dcc8d16c3beaa33c26142b152c585957b03', 'lib/armeabi-v7a/libsrpipeline.so': '48788035080e66efa63b693e35f0587d2f02e851b818c367f3915b6154b47d68'}
DONOR_SHA={
 'lib/arm64-v8a/libiris26972c129.so':'a70ba1b1e4e8c856b07c828bef4141d0097d19013a49f77c1f59e41ee0a52cae',
 'lib/arm64-v8a/libi72.so':'ab0698a4a7006564e22447402468a9e1ca349a9017180bc7767c4feec58e0331',
}
FILES=['27051_RAW_DEMOSAIC_HOST_REFERENCE.kt', '27063_SUCCESSFUL_EXECUTED_BUILDER_REFERENCE.py', '27063_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml', '27070_diagnostic_tests/TestDng.kt', '27070_diagnostic_tests/TestSessionGate.kt', '27070_diagnostic_tests/checklj.c', '27070_diagnostic_tests/test_archive_27070.py', '27070_diagnostic_tests/test_stage_27070.py', '27080_ADDED_RUNTIME_PATHS.txt', '27080_AUTHORITY_AND_SCOPE.json', '27080_BASE_27063_FULL_APP.sha256', '27080_BASE_27077_FULL_APP.sha256', '27080_CHANGED_RUNTIME_ALLOWLIST.txt', '27080_COMMIT_MESSAGE.txt', '27080_DELETED_RUNTIME_PATHS.txt', '27080_EXPANDED_SHADER.sha256', '27080_EXPECTED_FULL_APP.sha256', '27080_INFRASTRUCTURE_DIFF.txt', '27080_LEGACY_NATIVE.sha256', '27080_LOCAL_VERIFICATION.log', '27080_MODIFIED_ORIGINAL_PATHS.txt', '27080_NATIVE_SHADER_INVENTORY.json', '27080_PATCH_DATA_01.bin', '27080_PATCH_DATA_02.bin', '27080_PATCH_DATA_03.bin', '27080_PATCH_DATA_04.bin', '27080_PATCH_DATA_05.bin', '27080_PATCH_DATA_06.bin', '27080_PROTECTED_SOURCE.sha256', '27080_REUSED_EXECUTABLES.json', '27080_SHADER_KOTLIN_FILES.txt', '27080_SHADER_OBJECTS.txt', '27080_STAGE_1_UPLOAD_PATHS.txt', '27080_STAGE_2_UPLOAD_PATHS.txt', '27080_STAGE_3_UPLOAD_PATHS.txt', '27080_V6_CURRENT_SHADER_INVENTORY.json', 'Emit27080.kt', 'Exposure62Test.java', 'README_PHOTON_27080.md', 'Snapshot62Test.java', 'Snapshot66Test.java', 'build_27080_incremental.py', 'compile_27080_all.py', 'compile_27080_expanded.py', 'compile_27080_gainmap.py', 'compile_27080_probe.py', 'compile_27080_shaders.sh', 'compile_27080_shadow_expanded.py', 'compile_27080_tone.py', 'emit_27080_additions.py', 'expand_27080_adobe.py', 'restore_27080_patches.py', 'test_27080_exposure_host.py', 'test_27080_hdr_host.py', 'test_27080_latest_preflight.py', 'test_27080_lkr_host.py', 'test_27080_patches.py', 'test_27080_sealed_negatives.py', 'test_27080_selector_host.py', 'test_27080_short_semantics.py', 'test_27080_source.py', 'test_27080_tone_dump_host.py', 'test_27080_workflow_refs.py', 'transform_27080.py', 'verify_27080_native_glsl.py', 'verify_27080_v6_current_glsl.py', 'verify_dump_27070.py']
ALLOWED_MODIFIED=['app/build.gradle', 'app/src/main/cpp/CMakeLists.txt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesMgcRawSpatialStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/Iris26972CCamera2ShutterSession.kt', 'app/src/main/java/com/hinnka/mycamera/processor/Iris26972CCaptureToGallery.kt', 'app/src/main/java/com/hinnka/mycamera/processor/Iris26972CPhysicalRawSpool.kt', 'app/src/main/java/com/hinnka/mycamera/processor/Iris27020CAuxiliaryRawSpool.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975COriginalRawBurst.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975CPinnedDonorProEngine.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26977CDonorPrewarm.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/GpuReferenceGainmapProducer.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/GlesMgcRawBaseFrameSelector.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/GlesMgcRawFusion.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris26998GlesMgcRawSpatialStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27020SabreAuxiliaryShaders.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27047SabreHdrShaders.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/DngProfileGainTableMap.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/DngProfileGainTableRenderShader.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27023AuxiliaryLateResolve.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27024StageDump.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27028SdrPolicy.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27030DiagnosticArchiveService.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawDemosaicProcessor.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawOutputPass.kt', 'app/src/main/java/com/particlesdevs/photoncamera/capture/CaptureController.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/ImageSaver.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc/Iris26980CExactExposureGroup.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc/Iris27020CAuxiliaryPolicy.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc/Iris27062CSnapshotPolicy.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/processor/HdrxProcessor.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/processor/PhotonMotionMgc1271Bridge.kt', 'app/src/main/java/com/particlesdevs/photoncamera/processing/ultrahdr/MotionV2Jpeg444Encoder.java', 'app/src/main/java/com/particlesdevs/photoncamera/settings/Iris26856ABSettings.java', 'app/src/main/java/com/particlesdevs/photoncamera/settings/Iris26982CSharpenSettings.java', 'app/src/main/java/com/particlesdevs/photoncamera/settings/PreferenceKeys.java', 'app/src/main/java/com/particlesdevs/photoncamera/ui/camera/CameraActivity.java', 'app/src/main/java/com/particlesdevs/photoncamera/ui/camera/CameraFragment.java', 'app/src/main/java/com/particlesdevs/photoncamera/ui/camera/CameraUIViewImpl.java', 'app/src/main/java/com/particlesdevs/photoncamera/ui/settings/SettingsActivity.java', 'app/src/main/java/com/particlesdevs/photoncamera/util/SimpleStorageHelper.java', 'app/src/main/res/values/default_prefs.xml', 'app/src/main/res/xml/preferences.xml', 'app/version.properties']
ALLOWED_ADDED=['app/src/main/assets/iris27079/NOTICE.txt', 'app/src/main/assets/iris27079/cloud.onnx', 'app/src/main/assets/iris27079/face.onnx', 'app/src/main/assets/iris27079/skin.tflite', 'app/src/main/assets/iris27079/sky.onnx', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/Iris27079Sky.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27070ArchiveIntegrity.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27070LosslessDng.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27070RawWitness.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27070SessionGate.kt']
ALLOWED_DELETED=['app/src/main/assets/shaders/iris26876/b_fused_final_p3_gain.frag', 'app/src/main/cpp/iris26856/amaze/include/amaze/Amaze.hpp', 'app/src/main/cpp/iris26856/amaze/include/amaze/CommandSubmissionOwner.hpp', 'app/src/main/cpp/iris26856/amaze/include/amaze/ExternalFenceSync.hpp', 'app/src/main/cpp/iris26856/amaze/include/amaze/HardwareBufferImport.hpp', 'app/src/main/cpp/iris26856/amaze/include/amaze/PinnedSpirvAssets.hpp', 'app/src/main/cpp/iris26856/amaze/include/amaze/VulkanDeviceOwner.hpp', 'app/src/main/cpp/iris26856/amaze/shaders/amaze_export.comp', 'app/src/main/cpp/iris26856/amaze/shaders/amaze_import.comp', 'app/src/main/cpp/iris26856/amaze/shaders/amaze_tile.glsl', 'app/src/main/cpp/iris26856/amaze/src/AmazeGlVulkanJni.cpp', 'app/src/main/cpp/iris26856/amaze/src/CommandSubmissionOwner.cpp', 'app/src/main/cpp/iris26856/amaze/src/ExternalFenceSync.cpp', 'app/src/main/cpp/iris26856/amaze/src/HardwareBufferImport.cpp', 'app/src/main/cpp/iris26856/amaze/src/PinnedSpirvAssets.cpp', 'app/src/main/cpp/iris26856/amaze/src/Pipeline.cpp', 'app/src/main/cpp/iris26856/amaze/src/VulkanDeviceOwner.cpp', 'app/src/main/cpp/iris26864/Iris26864BMergePlan.hpp', 'app/src/main/cpp/iris26864/Iris26864FrozenDirectRawrRunner.cpp', 'app/src/main/cpp/iris26864/Iris26864FrozenDirectRawrRunner.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrpAlignmentBindings.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrpRawPrepareBindings.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqBurstBindOwner.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqFrequencyStageBindings.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedAssetProvider.cpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedAssetProvider.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedPipelineOwner.cpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedPipelineOwner.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedSpirvRegistry.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqPinnedStageBindings.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqSchedule.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqScratchLayout.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqScratchOwner.cpp', 'app/src/main/cpp/iris26864/Iris26864HdrqScratchOwner.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqTrustedSubmissionBridge.cpp', 'app/src/main/cpp/iris26864/Iris26864HdrqTrustedSubmissionBridge.hpp', 'app/src/main/cpp/iris26864/Iris26864HdrqVulkanRecorder.cpp', 'app/src/main/cpp/iris26864/Iris26864HdrqVulkanRecorder.hpp', 'app/src/main/cpp/iris26864/Iris26864JniGpuInteropImpl.inc', 'app/src/main/cpp/iris26864/Iris26864NativeBridgeShaders.cpp', 'app/src/main/cpp/iris26864/Iris26864NativeBridgeShaders.hpp', 'app/src/main/cpp/iris26864/Iris26864PackedSensorClipToGl.comp', 'app/src/main/cpp/iris26864/Iris26864PinnedSpirvAbi.hpp', 'app/src/main/cpp/iris26864/Iris26864RealRawrCoordinator.cpp', 'app/src/main/cpp/iris26864/Iris26864RealRawrCoordinator.hpp', 'app/src/main/cpp/iris26864/Iris26864TwoSlotRaw16Uploader.cpp', 'app/src/main/cpp/iris26864/Iris26864TwoSlotRaw16Uploader.hpp', 'app/src/main/cpp/iris26864/Iris26864VendorRawr.cmake', 'app/src/main/cpp/iris26864/Iris26864VulkanBufferArena.cpp', 'app/src/main/cpp/iris26864/Iris26864VulkanBufferArena.hpp', 'app/src/main/cpp/iris26864/Iris26864VulkanImageArena.cpp', 'app/src/main/cpp/iris26864/Iris26864VulkanImageArena.hpp', 'app/src/main/cpp/iris26864/Iris26864VulkanKernelExecutor.cpp', 'app/src/main/cpp/iris26864/Iris26864VulkanKernelExecutor.hpp', 'app/src/main/cpp/iris26864/Iris26864Wronski2xPackedBinding.hpp', 'app/src/main/cpp/iris26864/Iris26864Wronski2xSensorProvenance.hpp', 'app/src/main/cpp/iris26864/Iris26864Wronski2xSingleOwnerBridge.cpp', 'app/src/main/cpp/iris26864/Iris26864Wronski2xSingleOwnerBridge.hpp', 'app/src/main/cpp/iris26864/Iris26864WronskiPackedCfa2x.comp', 'app/src/main/cpp/iris26864/Iris26880WaveletCopy.comp', 'app/src/main/cpp/iris26864/Iris26885WronskiChromaGuide.comp', 'app/src/main/cpp/iris26864/Iris26931LkrAndroidInterop.cpp', 'app/src/main/cpp/iris26864/Iris26943GpuZslRing.cpp', 'app/src/main/cpp/iris26864/Iris26943GpuZslRing.hpp', 'app/src/main/cpp/iris26864/Iris26943RawAhbIngress.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26864CfaToAmazeContract.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26864CfaToAmazeContract.hpp', 'app/src/main/cpp/iris26864/bridge/Iris26864HdrqCanonicalGpuBridge.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26864HdrqCanonicalGpuBridge.hpp', 'app/src/main/cpp/iris26864/bridge/Iris26864HdrqCfaToAmaze.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffHdrqDeconvolute.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffHdrqMerge.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffHdrqMismatchNorm.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffHdrqRecorder.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffRawPhaseDiversity.hpp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffRawWitnessAccumulate.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffRawWitnessFinalize.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffRawWitnessGlobalSeeds.hpp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffRawWitnessTileRefineRaw16.comp', 'app/src/main/cpp/iris26864/bridge/Iris26887BOffStrictWitnessReconcile.comp', 'app/src/main/cpp/iris26864/bridge/Iris26888BOffHdrqCoordinator.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26888BOffHdrqMismatch.comp', 'app/src/main/cpp/iris26864/bridge/Iris26888BOffHdrqPrivateHeader.hpp', 'app/src/main/cpp/iris26864/bridge/Iris26888BOffVulkanExecutor.cpp', 'app/src/main/cpp/iris26864/bridge/Iris26923WronskiFinalize.comp', 'app/src/main/cpp/iris26864/bridge/Iris26943BOffHdrqBorder.comp', 'app/src/main/cpp/iris26864/bridge/Iris26970BOffGrainEven.comp', 'app/src/main/cpp/iris26864/compile_locked_rawr_glslc.py', 'app/src/main/cpp/iris26864/vendor/rawr/IRIS26864_RAWR_VENDOR_SOURCE_LOCK.json', 'app/src/main/cpp/iris26864/vendor/rawr/IRIS26864_TWOSLOT_RUNTIME_SOURCE_PROOF.json', 'app/src/main/cpp/iris26864/vendor/rawr/LICENSE', 'app/src/main/cpp/iris26864/vendor/rawr/NOTICE', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/include/rawr/raw_alignment_gpu/RawAlignmentGpu.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/alignment_local5.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/block_match.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/flow_dense_smooth.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/flow_upsample.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/lk_refine.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/pyramid_decimate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/alignment/shaders/pyramid_gaussian.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/UPSTREAM.md', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/include/rawr/raw_merge_hdrplus_gpu/RawMergeHdrPlusGpu.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_accumulate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_avg_pool.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_best_tile.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_blur.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_color_diff.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_column_sum.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_correct_upsampling.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_finalize.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_hot_pixel.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_mean.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_merge_weight.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_prepare.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_tile_diff.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_upsample_align.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrp_warp.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_accumulate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_backward_dft.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_border.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_deconvolute.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_forward_dft.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_forward_dft.glsl', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_highlights_norm.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_merge.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_mismatch.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_mismatch_norm.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_normalize.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_region_mean.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_rms.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_seed_dft.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_shift_table.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_to_rgba.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_hdrplus/shaders/hdrq_warp_rgba.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/include/rawr/raw_merge_wronski_gpu/RawMergeWronskiGpu.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/a11_finalize.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/accumulate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/affine_fit.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/affine_gate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/fallback_chroma.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/kernel_estimate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/reference_accumulate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_erode5.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_flow_scale.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_guide.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_photometric.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_stats.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/robust_warp.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/merge_wronski/shaders/support_accumulate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/CMakeLists.txt', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/AndroidBurstCoordinator.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/BurstNoiseEstimate.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/HdrPlusRecorder.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/MergeMath.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/MultiframeRecorder.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/ReconstructionTiling.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/ReplayMetadata.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/ResourceArena.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/ResourceGeometry.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/ScratchLayout.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/include/rawr/raw_gpu_pipeline/VulkanExecutor.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/shaders/hot_pixel_conceal.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/shaders/noise_estimate.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/shaders/raw_normalize.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/AndroidBurstCoordinator.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/BurstNoiseEstimate.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/HdrPlusRecorder.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/MultiframeRecorder.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/ReconstructionTiling.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/ResourceArena.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/ResourceGeometry.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/ScratchLayout.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/multiframe/pipeline/src/VulkanExecutor.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/CMakeLists.txt', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/include/raw_denoise/DenoisePipeline.hpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/shaders/denoise_img_atrous.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/shaders/denoise_img_backtransform.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/shaders/denoise_img_precondition.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/shaders/denoise_img_threshold.comp', 'app/src/main/cpp/iris26864/vendor/rawr/native/raw_denoise/src/DenoisePipeline.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/shader_common/shaders/cfa_common.glsl', 'app/src/main/cpp/iris26864/vendor/rawr/native/shader_common/shaders/lens_shading.glsl', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/CMakeLists.txt', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/cmake/EmbedBinary.cmake', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/cmake/EmbedSpirv.cmake', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/include/rawr/vk/DeviceObjects.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/include/rawr/vk/GpuContext.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/include/rawr/vk/OwnedImage.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/vk_common/src/OwnedImage.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/zsl_ring/CMakeLists.txt', 'app/src/main/cpp/iris26864/vendor/rawr/native/zsl_ring/include/rawr/zsl_ring/RawImageRing.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/zsl_ring/include/rawr/zsl_ring/ZslRing.h', 'app/src/main/cpp/iris26864/vendor/rawr/native/zsl_ring/src/RawImageRing.cpp', 'app/src/main/cpp/iris26864/vendor/rawr/native/zsl_ring/src/ZslRing.cpp', 'app/src/main/cpp/iris26874_b_jpeg_writer.cpp', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26856AmazeNative.java', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26864FrozenRawrIngress.kt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26864NativeRawr.java', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26868DirectLong.kt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26870GpuSharpest.kt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26889BOffSceneMotion.kt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26912HighlightReference.kt', 'app/src/main/java/com/hinnka/mycamera/processor/GlesIris26931LkrBridge.java', 'app/src/main/java/com/hinnka/mycamera/processor/Iris26920NativeProbe.java', 'app/src/main/java/com/matthew/rawlens/LkrBridge.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/processor/IrisNightBProcessor26903.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/ultrahdr/Iris26874BJpegPublisher.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/ultrahdr/Iris26876BFinalRgbaGainCarrier.java', 'app/src/main/java/com/particlesdevs/photoncamera/processing/ultrahdr/Iris26876BGpuFinalRenderer.java', 'app/src/main/java/com/particlesdevs/photoncamera/ui/settings/custompreferences/Iris26982CBandPreference.java', 'app/src/main/java/com/rawlens/srpipeline/SrpBridge.java']

def fail(msg):raise RuntimeError('27080 BLOCKED: '+str(msg))
def sha(path):
 h=hashlib.sha256()
 with open(path,'rb') as f:
  for b in iter(lambda:f.read(4*1024*1024),b''):h.update(b)
 return h.hexdigest()
def parse(path):
 d={}
 for line in path.read_text().splitlines():
  try:h,p=line.split('  ',1)
  except ValueError:fail('bad manifest '+str(path))
  if not re.fullmatch('[0-9a-f]{64}',h) or not p.startswith('app/') or '..' in pathlib.PurePosixPath(p).parts or p in d:fail('malformed/duplicate manifest '+p)
  d[p]=h
 return d
def scan(root):
 src=root/'app/src';required=[root/'app/build.gradle',root/'app/version.properties']
 if not src.is_dir() or not all(x.is_file() for x in required):fail('missing complete app/source/Gradle '+str(root))
 d={}
 for p in [*src.rglob('*'),*required]:
  if p.is_symlink():fail('source symlink '+str(p))
  if p.is_file():d[p.relative_to(root).as_posix()]=sha(p)
 return d
def exact(root,file,label):
 want=parse(R/file);got=scan(root)
 if got!=want:fail(label+f' missing={sorted(set(want)-set(got))[:8]} extra={sorted(set(got)-set(want))[:8]} mismatched={[p for p in want.keys()&got.keys() if want[p]!=got[p]][:8]}')
 print('PASS '+label+f': {len(got)} physical files')
 return got

def scope():
 a=parse(R/'27080_BASE_27063_FULL_APP.sha256');b=parse(R/'27080_EXPECTED_FULL_APP.sha256')
 changed=set((R/'27080_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines())
 added=set((R/'27080_ADDED_RUNTIME_PATHS.txt').read_text().splitlines())
 modified=set((R/'27080_MODIFIED_ORIGINAL_PATHS.txt').read_text().splitlines())
 deleted=set((R/'27080_DELETED_RUNTIME_PATHS.txt').read_text().splitlines())
 if (len(a),len(b),len(changed),len(added),len(modified),len(deleted))!=(NBASE,NFILES,NCHANGE,NADDED,NMODIFIED,NDELETED):fail('count/protected source regression')
 if changed!=added|modified or added&set(a) or modified-set(a) or set(b)!=((set(a)|added)-deleted) or deleted-set(a) or deleted&changed:fail('unexpected runtime change/deletion')
 if {p for p in set(a)&set(b) if a[p]!=b[p]}!=modified:fail('original source edits outside allowlist')
 protected={p:h for p,h in a.items() if p not in changed and p not in deleted}
 if len(protected)!=NPROTECTED or protected!=parse(R/'27080_PROTECTED_SOURCE.sha256'):fail('protected source failed')
 if sha(R/'27063_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml')!=WORKFLOW_SHA or sha(R/'27063_SUCCESSFUL_EXECUTED_BUILDER_REFERENCE.py')!=BUILDER_SHA:fail('27063 actual executed reference changed')
 if (R/'handoff_payload_27080/app/version.properties').read_text()!='VERSION_MAJOR=0\nVERSION_MINOR=9726440\nVERSION_NAME=0.9727080\nVERSION_BUILD=27080\n':fail('27080 version not exact')
 allowed_modified=set(json.loads((R/'27080_AUTHORITY_AND_SCOPE.json').read_text())['allowed_modified_exact'])
 if allowed_modified!=modified:fail('changed original paths not explicit')
 if modified!=set(ALLOWED_MODIFIED) or added!=set(ALLOWED_ADDED) or deleted!=set(ALLOWED_DELETED):fail('new scope not exact')
 prior=R/'27080_BASE_27077_FULL_APP.sha256'
 if sha(prior)!='329f3ee129591ef53b9afb46f6f96579fe16da397a65dec8d35ab35600e7997c':fail('27077 predecessor manifest tampered')
 old=parse(prior)
 if set(old)&set(['app/src/main/assets/iris27079/NOTICE.txt', 'app/src/main/assets/iris27079/cloud.onnx', 'app/src/main/assets/iris27079/face.onnx', 'app/src/main/assets/iris27079/skin.tflite', 'app/src/main/assets/iris27079/sky.onnx', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/Iris27079Sky.kt']) or set(old)|set(['app/src/main/assets/iris27079/NOTICE.txt', 'app/src/main/assets/iris27079/cloud.onnx', 'app/src/main/assets/iris27079/face.onnx', 'app/src/main/assets/iris27079/skin.tflite', 'app/src/main/assets/iris27079/sky.onnx', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/Iris27079Sky.kt'])!=set(b) or {p for p in old if old[p]!=b[p]}!=set(['app/src/main/java/com/hinnka/mycamera/processor/Iris26972CCaptureToGallery.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975CPinnedDonorProEngine.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/GpuReferenceGainmapProducer.kt', 'app/version.properties']):fail('27077 protected runtime changed')
 print('PASS exact 27077 to 27080 delta; 2550 retained byte-identical files')
 legacy=parse(R/'27080_LEGACY_NATIVE.sha256')
 if len(legacy)!=6 or any(a.get(p)!=h for p,h in legacy.items()) or any(b.get(p)!=h for p,h in legacy.items() if p not in modified):fail('exact predecessor C native source authority mismatch')
 if any(p not in ALLOWED_MODIFIED+ALLOWED_ADDED for p in changed):fail('runtime processing/source isolation violated')
 prior79={'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/GpuReferenceGainmapProducer.kt': 'fbbfaf0dfb8f6fbcb2e905b1cbcc5a7e325de07a15d78fd292e465b134628d8f', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/hdr/Iris27079Sky.kt': 'ac7b519698249a3961855d99bf6a4d555290996326cca02e0a6e9788fc9666ec', 'app/version.properties': '2915c4b642eb952b4b12cc6cfdb5080a29610d63bc2728992161317841ee39e0'}
 if any(b.get(p)==h for p,h in prior79.items()):fail('missing 27080 change')
 restored=dict(b);restored.update(prior79)
 if hashlib.sha256(''.join(h+'  '+p+'\n' for p,h in sorted(restored.items())).encode()).hexdigest()!='452dead6457d085d1de4c611ff14007682b99c3ce7f5eca4d54f0aca92ded4a1':fail('27079 protected manifest mismatch')
 print('PASS 2557 files identical to 27079; only sky, tone wiring and version changed')
 return changed,a,b

def seal():
 changed,a,b=scope();wf='.github/workflows/build-27080-change-aware.yml';trigger='TRIGGER_27080.txt'
 expect=set(FILES)|{wf,trigger}|{'handoff_payload_27080/'+p for p in changed}
 sealed={}
 for line in (R/'27080_HANDOFF_HASHES.sha256').read_text().splitlines():
  try:h,p=line.split('  ',1)
  except ValueError:fail('bad handoff hash seal')
  if p in sealed or not (R/p).is_file() or sha(R/p)!=h:fail('missing/tampered handoff file '+p)
  sealed[p]=h
 if set(sealed)!=expect:fail('missing/extra handoff file set '+str(sorted(set(sealed)^expect)[:10]))
 stages=[(R/f'27080_STAGE_{i}_UPLOAD_PATHS.txt').read_text().splitlines() for i in (1,2,3)]
 if stages[0]!=sorted((expect|{'27080_HANDOFF_HASHES.sha256'})-{wf,trigger}) or stages[1]!=[wf] or stages[2]!=[trigger]:fail('three upload stages not strict')
 payload=R/'handoff_payload_27080'
 if {p.relative_to(payload).as_posix() for p in payload.rglob('*') if p.is_file()}!=changed:fail('payload missing/extra')
 for p in changed:
  if sha(payload/p)!=b[p]:fail('source input tampering '+p)
 if sha(R/'.github/workflows/build-27080-change-aware.yml')!=sealed[wf]:fail('workflow after seal changed')
 subprocess.run([sys.executable,'-S','test_27080_workflow_refs.py'],cwd=R,check=True)
 if os.getenv('GITHUB_ACTIONS')=='true':
  from compile_27080_all import verify_reused,verify_compiler_transform
  verify_reused();verify_compiler_transform(R/'compile_26989_shaders.sh')
 print(f'PASS 27080 three-stage SHA seal, {NPROTECTED} protected, {NCHANGE} source delta')

def fetch():
 seal();token=os.getenv('GITHUB_TOKEN','')
 if not token or os.getenv('GITHUB_REPOSITORY')!=REPO or os.getenv('GITHUB_REF_NAME')!=BRANCH:fail('Actions credentials/target branch unavailable')
 def get(endpoint):
  req=urllib.request.Request('https://api.github.com/repos/'+REPO+'/'+endpoint,headers={'Authorization':'Bearer '+token,'Accept':'application/vnd.github+json'})
  with urllib.request.urlopen(req,timeout=120) as resp:return json.load(resp)
 run=get('actions/runs/'+str(RUN));art=get('actions/artifacts/'+str(ART_ID))
 if run.get('id')!=RUN or run.get('conclusion')!='success' or run.get('head_sha')!=COMMIT or run.get('head_branch')!=BRANCH:fail('27063 Actions run not successful/exact')
 if art.get('id')!=ART_ID or art.get('expired') or art.get('digest')!='sha256:'+ART_SHA or art.get('workflow_run',{}).get('id') not in (RUN,None):fail('27063 artifact identity/published digest')
 TMP.mkdir(parents=True,exist_ok=True)
 subprocess.run(['curl','--fail','--location','--retry','3','--silent','--show-error','-H','Authorization: Bearer '+token,'-H','Accept: application/vnd.github+json',f'https://api.github.com/repos/{REPO}/actions/artifacts/{ART_ID}/zip','-o',str(ART)],check=True)
 if sha(ART)!=ART_SHA:fail('downloaded successful 27063 ZIP mismatch')
 print('PASS exact successful 27063 Actions artifact fetched')

def prior_zip():
 if not ART.is_file() or sha(ART)!=ART_SHA:fail('successful 27063 ZIP inaccessible or wrong hash')
 return zipfile.ZipFile(ART)
def safe_extract_tar(data,dest):
 with tarfile.open(fileobj=io.BytesIO(data),mode='r:gz') as t:
  for m in t:
   path=pathlib.PurePosixPath(m.name)
   if not m.isfile() or not path.parts or path.parts[0]!='app' or path.is_absolute() or '..' in path.parts or m.issym() or m.islnk():fail('unsafe 27063 compiled TAR entry '+m.name)
  t.extractall(dest,filter='data')

def recover():
 seal()
 for folder in (BASE,CAND):
  if folder.exists():shutil.rmtree(folder)
 BASE.mkdir(parents=True)
 with prior_zip() as z:
  if z.testzip():fail('27063 ZIP CRC invalid')
  def get(name):
   p='photon_27063_outputs/'+name
   if p not in z.namelist():fail('27063 successful compiled receipt missing '+p)
   return z.read(p)
  src=get('27063_candidate_app_source.tar.gz')
  if hashlib.sha256(src).hexdigest()!=TAR_SHA or get('27063_candidate_app_source.tar.gz.sha256')!=f'{TAR_SHA}  27063_candidate_app_source.tar.gz\n'.encode():fail('27063 actual compiled TAR mismatch')
  if get('27063_EXPECTED_FULL_APP.sha256')!=(R/'27080_BASE_27063_FULL_APP.sha256').read_bytes() or get('27063_PREBUILD_SEALED_APP.sha256')!=(R/'27080_BASE_27063_FULL_APP.sha256').read_bytes():fail('compiled source manifest authority differs')
  if hashlib.sha256(get('ACTUAL_EXECUTED_build_27063_incremental.py')).hexdigest()!=BUILDER_SHA or BUILDER_SHA not in get('27063_ACTUAL_EXECUTED_BUILDER.sha256').decode():fail('successful executed builder not pinned')
  if hashlib.sha256(get('ACTUAL_EXECUTED_build-27063-change-aware.yml')).hexdigest()!=WORKFLOW_SHA or WORKFLOW_SHA not in get('27063_ACTUAL_EXECUTED_WORKFLOW.sha256').decode():fail('successful executed workflow not pinned')
  if PRIOR_APK_NAME not in z.namelist() or PRIOR_APK_SHA not in get('27063_APK.sha256').decode() or hashlib.sha256(z.read(PRIOR_APK_NAME)).hexdigest()!=PRIOR_APK_SHA:fail('successful 27063 APK identity')
  identity=get('27063_ACTIONS_IDENTITY.txt').decode()
  if 'git_sha='+COMMIT not in identity or 'github_run_id='+str(RUN) not in identity:fail('27063 Actions job identity')
  if len(get('27063_PROTECTED_SOURCE.sha256').decode().splitlines())!=2751:fail('27063 protected manifest count')
  compiler=get('27063_COMPILER_STATUS.txt').decode()
  for phrase in ('REAL PINNED GLSL COMPILE: PASS','REAL SPIR-V VALIDATION/OPTIMIZATION: PASS','REAL KOTLIN COMPILE: PASS','REAL JAVA COMPILE: PASS','REAL TWO-ABI NDK/CMake COMPILE: PASS','REAL ANDROID Gradle :app:assembleDebug: PASS','RUNTIME SOURCE INVARIANCE: PASS'):
   if phrase not in compiler:fail('27063 compiler proof absent: '+phrase)
  for task in (':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL'):
   if 'PASS '+task not in get('27063_REAL_GRADLE_TASKS.txt').decode():fail('27063 predecessor Gradle task absent: '+task)
  safe_extract_tar(src,BASE)
 exact(BASE,'27080_BASE_27063_FULL_APP.sha256','actual successful 27063 compiled source')
 shutil.copytree(BASE,CAND)
 changed,_,b=scope()
 for p in ALLOWED_DELETED:(CAND/p).unlink()
 for p in sorted(changed):
  dest=CAND/p;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(R/'handoff_payload_27080'/p,dest)
 exact(CAND,'27080_EXPECTED_FULL_APP.sha256','exact 27080 isolated candidate')
 with __import__('tempfile').TemporaryDirectory() as td:
  t=pathlib.Path(td)
  for p in ALLOWED_MODIFIED+ALLOWED_DELETED:
   q=t/p;q.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(BASE/p,q)
  subprocess.run([sys.executable,'-S',str(R/'transform_27080.py'),str(t)],check=True)
  for p in ALLOWED_MODIFIED+ALLOWED_ADDED:
   if sha(t/p)!=b[p]:fail('non-deterministic transform '+p)
  if any((t/p).exists() for p in ALLOWED_DELETED):fail('transform failed to delete retired A/B source')
 print('PASS actual 27063 compiled authority and isolated 27080 candidate recovered')

def restore_live(root):
 if not (R/'gradlew').is_file() or not (R/'app/build.gradle').is_file():fail('live checkout missing real Gradle')
 if (R/'app/src').exists():shutil.rmtree(R/'app/src')
 shutil.copytree(root/'app/src',R/'app/src')
 shutil.copyfile(root/'app/version.properties',R/'app/version.properties')
 shutil.copyfile(root/'app/build.gradle',R/'app/build.gradle')
 if (R/'app/.cxx').exists():shutil.rmtree(R/'app/.cxx')

def prepare_base():
 # Single latest compiled runtime authority. No previous source reconstruction.
 recover();restore_live(BASE)
 exact(R,'27080_BASE_27063_FULL_APP.sha256','actual 27063 live predecessor restored')
 subprocess.run([sys.executable,'-S','test_27080_latest_preflight.py'],cwd=R,check=True)
 OUT.mkdir(parents=True,exist_ok=True)
 changed,_,_=scope()
 (OUT/'27080_SOURCE_SCOPE.txt').write_text(f'27063 Actions={RUN} commit={COMMIT} artifact={ART_ID} artifact_zip_sha={ART_SHA} actual_compiled_source_tar_sha={TAR_SHA}\nactual_runner_sha={BUILDER_SHA} actual_workflow_sha={WORKFLOW_SHA} prior_apk_sha={PRIOR_APK_SHA}\nbase={NBASE} candidate={NFILES} changes={NCHANGE} modified={NMODIFIED} added={NADDED} protected={NPROTECTED} deleted={NDELETED}\n'+''.join(p+'\n' for p in sorted(changed)))
 print('PASS latest-only 27063 authority, verified successful predecessor receipts; no recursive replay')

def install():
 seal();exact(BASE,'27080_BASE_27063_FULL_APP.sha256','27063 baseline before install')
 exact(CAND,'27080_EXPECTED_FULL_APP.sha256','27080 frozen candidate before install')
 old=OUT/'27063_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt'
 # Historical 26904 checks have been run; require predecessor successful Actions compiler receipt too.
 with prior_zip() as z:
  source=z.read('photon_27063_outputs/27063_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS actual 26974 24/24 C GLES' not in source or 'PASS inherited historical 24/24 and actual current 425/425 26989 donor/Iris C shader compilation' not in source:fail('27063 real pinned GLSL/SPIR-V receipt missing')
 (OUT/'27063_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt').write_text(source)
 with prior_zip() as z:
  con=z.read('photon_27063_outputs/27063_CON_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in con:fail('27063 real C ON shader proof absent')
 (OUT/'27063_SUCCESSFUL_CON_REAL_GLSL_SPIRV_COMPILER.txt').write_text(con)
 with prior_zip() as z:
  native=z.read('photon_27063_outputs/27063_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS 65/65 private Vulkan variants real compile/opt/val' not in native:fail('27063 real native shader proof absent')
 (OUT/'27063_SUCCESSFUL_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').write_text(native)
 with prior_zip() as z:
  for name, phrase in (('27063_EXPANDED_REAL_GLSL_SPIRV.txt','PASS 27063 exact expanded donor shader GLSL/SPIR-V compile/opt/val and pair link'),('27063_SHADOW_REAL_GLSL_SPIRV.txt','PASS 27063 expanded RAW adjustment pair original/310 GLSL and SPIR-V opt/val'),('27063_GAINMAP_REAL_GLSL_SPIRV.txt','PASS 27063 actual HDR gainmap pair original/310 GLSL and SPIR-V opt/val'),('27063_TONE_REAL_GLSL_SPIRV.txt','PASS 27063 actual GPU SDR tone pair original/310 GLSL and SPIR-V opt/val')):
   receipt=z.read('photon_27063_outputs/'+name).decode()
   if phrase not in receipt:fail('27063 predecessor expanded shader proof missing '+name)
   (OUT/('27063_SUCCESSFUL_'+name.removeprefix('27063_'))).write_text(receipt)
 shutil.rmtree(R/'app/src');shutil.copytree(CAND/'app/src',R/'app/src')
 shutil.copyfile(CAND/'app/version.properties',R/'app/version.properties')
 shutil.copyfile(CAND/'app/build.gradle',R/'app/build.gradle')
 exact(R,'27080_EXPECTED_FULL_APP.sha256','live installed 27080 SHA source')
 print('PASS installed exact 27080 27074 Photo rendering with continuous white highlights; production unapproved')

def regress():
 seal();exact(R,'27080_EXPECTED_FULL_APP.sha256','27080 live protected runtime')
 subprocess.run([sys.executable,'-S','test_27080_source.py','--live'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_lkr_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_tone_dump_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_selector_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_hdr_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_exposure_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27080_short_semantics.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','compile_27080_probe.py','--audit'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','verify_27080_v6_current_glsl.py','--audit'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','verify_27080_native_glsl.py','--audit'],cwd=R,check=True)
 exact(R,'27080_EXPECTED_FULL_APP.sha256','27080 live after host tests')
 (OUT/'27080_HOST_TEST_SOURCE_SEAL.txt').write_text(sha(R/'27080_EXPECTED_FULL_APP.sha256')+'\n')

def verified_regress():
 seal();exact(R,'27080_EXPECTED_FULL_APP.sha256','27080 live protected runtime')
 if (OUT/'27080_HOST_TEST_SOURCE_SEAL.txt').read_text()!=sha(R/'27080_EXPECTED_FULL_APP.sha256')+'\n':fail('current host execution receipt missing')
 subprocess.run([sys.executable,'-S','test_27080_source.py','--live'],cwd=R,check=True)

def stage_native():
 # Retain the physical input gate, but A/B-only RawLens binaries must not be staged.
 seal()
 folder=R/'app/build/verified_rawlens26931'
 if folder.exists():shutil.rmtree(folder)
 print('PASS retired A/B-only RawLens staging absent; C private native inputs retained')

def verify_compiled():
 verified_regress();from compile_27080_all import verify_receipts
 verify_receipts();success=OUT/'27063_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt'
 current=OUT/'27080_REAL_GLSL_SPIRV_COMPILER.txt'
 if 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in (OUT/'27063_SUCCESSFUL_CON_REAL_GLSL_SPIRV_COMPILER.txt').read_text():fail('27063 predecessor C ON shader receipt missing')
 if not success.is_file() or 'PASS actual 26974 24/24 C GLES' not in success.read_text() or 'PASS inherited historical 24/24 and actual current 425/425 26989 donor/Iris C shader compilation' not in success.read_text():fail('27063 actual successful shader proof missing')
 if not current.is_file() or 'PASS actual 26974 24/24 C GLES' not in current.read_text() or 'PASS inherited historical 24/24 and actual current {SHADER_COUNT}/{SHADER_COUNT} 26989 donor/Iris C shader compilation'.format(SHADER_COUNT=SHADER_COUNT) not in current.read_text():fail('current Actions 24/24 + 27080 425/425 shader recompilation proof missing')
 con=OUT/'27080_CON_REAL_GLSL_SPIRV_COMPILER.txt'
 if not con.is_file() or 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in con.read_text():fail('new C ON real shader compiler proof missing')
 v6=OUT/'27080_V6_CURRENT_STATIC_GLSL_SPIRV_COMPILER.txt'
 if not v6.is_file() or f'PASS 26989 physical current {SHADER_COUNT}/{SHADER_COUNT} static donor/Iris C ESSL GLSL + SPIR-V opt/val' not in v6.read_text():fail('current C shader parser and SPIR-V optimizer must actually pass')
 if (R/'app/build/verified_rawlens26931').exists():fail('retired RawLens staging present')
 for p,want in DONOR_SHA.items():
  if sha(R/'app/src/main/jniLibs'/p.removeprefix('lib/'))!=want:fail('original pinned donor sidecar mismatch')
 OUT.mkdir(exist_ok=True)
 (OUT/'27080_PREBUILD_SEALED_APP.sha256').write_bytes((R/'27080_EXPECTED_FULL_APP.sha256').read_bytes())
 if 'PASS 65/65 private Vulkan variants real compile/opt/val' not in (OUT/'27080_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').read_text():fail('missing actual private Vulkan compiler proof')
 if 'PASS 27080 expanded RAW adjustment pair original/310 GLSL and SPIR-V opt/val' not in (OUT/'27080_SHADOW_REAL_GLSL_SPIRV.txt').read_text():fail('missing new expanded shadow shader proof')
 if 'PASS exact 26989 runtime ESSL300 OES preview pair compile/link' not in (OUT/'27080_PREVIEW_REAL_GLSL.txt').read_text():fail('current real preview shader compile/link missing')
 if 'PASS exact 27080 runtime ESSL300 OES zoom probe compile/link' not in (OUT/'27080_C_PROBE_REAL_GLSL.txt').read_text():fail('new actual OES zoom probe compiler proof absent')
 print('PASS prebuild source seal + current actual pinned SPIR-V/GLSL + dual ABI native input')

def finalize():
 verified_regress();from compile_27080_all import verify_receipts
 verify_receipts()
 if (OUT/'27080_PREBUILD_SEALED_APP.sha256').read_bytes()!=(R/'27080_EXPECTED_FULL_APP.sha256').read_bytes():fail('prebuild SHA seal absent')
 log=(OUT/'27080_gradle_assemble.log').read_text(errors='replace')
 tasks=(':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL')
 for task in tasks:
  if task not in log:fail('not proven actual Gradle task '+task)
 subprocess.run([sys.executable,'-S','verify_26906_native_cache.py','postflight'],cwd=R,check=True)
 apks=list((R/'app/build/outputs/apk').rglob('*.apk'))
 if len(apks)!=1:fail('exactly one newly assembled Android APK required')
 shutil.copy2(apks[0],R/APKNAME)
 if (R/APKNAME).stat().st_size<1_000_000:fail('suspicious APK size')
 with zipfile.ZipFile(R/APKNAME) as apk:
  if apk.testzip() or not {'AndroidManifest.xml','classes.dex'}<=set(apk.namelist()):fail('invalid Android output APK archive')
  bank='assets/experimentc/original129/mgc_ltm/curve_bank.bin'
  if bank not in apk.namelist() or bank+'.gz' in apk.namelist() or hashlib.sha256(apk.read(bank)).hexdigest()!='94695ed502051e430804786b292fdcb344ea4d8b4034d76e9405ce7d365bf3a9':fail('Google LTM packaged curve bank path or bytes differ from successful 27063 APK')
  for p in ALLOWED_ADDED:
   if p.startswith('app/src/main/assets/iris27079/'):
    entry=p[len('app/src/main/'):]
    if hashlib.sha256(apk.read(entry)).hexdigest()!=sha(R/p):fail('27080 V5 packaged asset mismatch '+entry)
  for p,want in DONOR_SHA.items():
   if hashlib.sha256(apk.read(p)).hexdigest()!=want:fail('assembled APK native binary hash mismatch '+p)
  if any(x in apk.namelist() for x in NATIVE_SHA) or any(x.rsplit('/',1)[-1] in ('libiris26874bjpeg.so','libiris26856amaze.so') for x in apk.namelist()):fail('retired A/B native library packaged')
  if not any(x.startswith('lib/arm64-v8a/libiris26972c.so') for x in apk.namelist()):fail('original C native library not linked')
  for abi in ('arm64-v8a','armeabi-v7a'):
   for lib in ('libiris26983conlkr.so','libiris26983conjpeg.so','libiris26985clkr2420.so','libiris27008cjpeg.so'):
    if f'lib/{abi}/{lib}' not in apk.namelist():fail('C ON native link missing '+abi+'/'+lib)
   import tempfile
   with tempfile.TemporaryDirectory() as td:
    so=pathlib.Path(td)/'private.so';so.write_bytes(apk.read(f'lib/{abi}/libiris26985clkr2420.so'))
    deps=subprocess.check_output(['readelf','-d',str(so)],text=True)
    if any(lib in deps for lib in ('liblkrpipeline.so','libsrpipeline.so','libneuralnetworks.so')):fail('C native isolation failure '+abi)
    syms=subprocess.check_output(['readelf','-Ws',str(so)],text=True)
    if any('Java_com_hinnka_mycamera_processor_Iris26985CLkrNative_'+m not in syms for m in ('nativeMerge','nativeSetDenoise','nativeFree','nativeSetNoiseModel','nativeRecordRawNoise')):fail('private JNI missing '+abi)
    export=pathlib.Path(td)/'export.so';export.write_bytes(apk.read(f'lib/{abi}/libiris27008cjpeg.so'))
    syms=subprocess.check_output(['readelf','-Ws',str(export)],text=True)
    for method in ('writeNative','writeJpegRNative','isJpegRNative'):
     if 'Java_com_hinnka_mycamera_processor_experimentc_original129_gallery_Iris27008JpegFdNative_'+method not in syms:fail('direct export JNI missing '+abi+'/'+method)
    interop=pathlib.Path(td)/'interop.so';interop.write_bytes(apk.read(f'lib/{abi}/libiris26983conlkr.so'))
    syms=subprocess.check_output(['readelf','-Ws',str(interop)],text=True)
    for method in ('nativePrepare','nativePublishRgba16f','nativePublishClipR16f'):
     if 'Java_com_hinnka_mycamera_processor_GlesIris26983COnLkrBridge_'+method not in syms:fail('C private interop JNI missing '+abi+'/'+method)
 exact(R,'27080_EXPECTED_FULL_APP.sha256','actual assembled 27080 source unchanged')
 OUT.mkdir(exist_ok=True)
 (OUT/'27080_COMPILER_STATUS.txt').write_text('REAL PINNED GLSL COMPILE: PASS\nREAL SPIR-V VALIDATION/OPTIMIZATION: PASS\nREAL KOTLIN COMPILE: PASS\nREAL JAVA COMPILE: PASS\nREAL TWO-ABI NDK/CMake COMPILE: PASS\nREAL ANDROID Gradle :app:assembleDebug: PASS\nRUNTIME SOURCE INVARIANCE: PASS (2507 protected, 43 modified, 10 added, 211 deleted)\nEXPERIMENT C LOSSLESS DIAGNOSTICS VALIDATION: ENABLED\nEXPERIMENT C PRODUCTION READY: NO\nDEVICE IQ VALIDATION: NOT RUN\n')
 (OUT/'27080_REAL_GRADLE_TASKS.txt').write_text(''.join('PASS '+p+'\n' for p in tasks))
 with prior_zip() as z:
  old_size=z.getinfo(PRIOR_APK_NAME).file_size
  current_size=(R/APKNAME).stat().st_size
  (OUT/'27080_APK_SIZE.txt').write_text(f'27063 APK bytes={old_size}\n27080 APK bytes={current_size}\ndelta bytes={current_size-old_size}\n27077 APK not included in prior authority\n')
 (OUT/'27080_APK.sha256').write_text(sha(R/APKNAME)+'  '+APKNAME+'\n')
 wf=R/'.github/workflows/build-27080-change-aware.yml'
 (OUT/'27080_ACTUAL_EXECUTED_BUILDER.sha256').write_text(sha(R/'build_27080_incremental.py')+'  build_27080_incremental.py\n')
 (OUT/'27080_ACTUAL_EXECUTED_WORKFLOW.sha256').write_text(sha(wf)+'  '+wf.relative_to(R).as_posix()+'\n')
 (OUT/'27080_ACTIONS_IDENTITY.txt').write_text('git_sha='+os.getenv('GITHUB_SHA','NOT_IN_ACTIONS')+'\ngithub_run_id='+os.getenv('GITHUB_RUN_ID','NOT_IN_ACTIONS')+'\n')
 for item in ('27080_BASE_27063_FULL_APP.sha256','27080_EXPECTED_FULL_APP.sha256','27080_PROTECTED_SOURCE.sha256','27080_CHANGED_RUNTIME_ALLOWLIST.txt','27080_ADDED_RUNTIME_PATHS.txt','27080_MODIFIED_ORIGINAL_PATHS.txt','27080_DELETED_RUNTIME_PATHS.txt','27080_AUTHORITY_AND_SCOPE.json'):
  shutil.copy2(R/item,OUT/item)
 shutil.copy2(R/'build_27080_incremental.py',OUT/'ACTUAL_EXECUTED_build_27080_incremental.py')
 shutil.copy2(wf,OUT/'ACTUAL_EXECUTED_build-27080-change-aware.yml')
 with (OUT/'27080_candidate_app_source.tar.gz').open('wb') as f:
  with gzip.GzipFile(filename='',mode='wb',compresslevel=1,mtime=0,fileobj=f) as gz:
   with tarfile.open(fileobj=gz,mode='w') as t:
    for rel in sorted(parse(R/'27080_EXPECTED_FULL_APP.sha256')):
     path=R/rel;m=t.gettarinfo(str(path),arcname=rel);m.uid=m.gid=0;m.uname=m.gname='';m.mtime=0
     with path.open('rb') as opened:t.addfile(m,opened)
 (OUT/'27080_candidate_app_source.tar.gz.sha256').write_text(sha(OUT/'27080_candidate_app_source.tar.gz')+'  27080_candidate_app_source.tar.gz\n')
 print('PASS real compiled 27080 source/APK SHA proof; IQ not proven until on-device')

if __name__=='__main__':
 try:
  parser=argparse.ArgumentParser();parser.add_argument('command',choices=('seal','fetch','prepare-base','install','regress','stage-native','verify-compiled','finalize'));args=parser.parse_args()
  globals()[args.command.replace('-','_')]()
 except Exception as e:print('27080 BUILD ERROR:',e,file=sys.stderr);sys.exit(1)
