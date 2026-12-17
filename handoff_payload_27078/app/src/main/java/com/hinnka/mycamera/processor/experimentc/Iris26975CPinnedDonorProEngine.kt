package com.hinnka.mycamera.processor.experimentc

import android.content.Context
import android.graphics.Rect
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawHdrRenderResult
import kotlin.math.abs
import kotlin.math.roundToInt
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.net.Uri
import com.hinnka.mycamera.processor.experimentc.original129.camera.associateMetadataCameraId
import com.hinnka.mycamera.processor.Iris26972CCaptureToGallery
import com.hinnka.mycamera.processor.experimentc.original129.camera.CaptureInfo
import com.hinnka.mycamera.processor.experimentc.original129.gallery.Jpeg444ExportEncoder
import com.hinnka.mycamera.processor.experimentc.original129.hdr.GainmapSourceSet
import com.hinnka.mycamera.processor.experimentc.original129.hdr.HdrBuffer
import com.hinnka.mycamera.processor.experimentc.original129.hdr.HdrBufferEncoding
import com.hinnka.mycamera.processor.experimentc.original129.hdr.SourceKind
import com.hinnka.mycamera.processor.experimentc.original129.hdr.GpuReferenceGainmapProducer
import com.hinnka.mycamera.processor.experimentc.original129.hdr.HdrGainmapStrength
import com.hinnka.mycamera.processor.experimentc.original129.hdr.NoLookLutRawGainmapSidecar
import com.hinnka.mycamera.processor.experimentc.original129.processor.GpuLinearRgbStorage
import com.hinnka.mycamera.processor.experimentc.original129.processor.MultiFrameStacker
import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSharpenTuning
import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSensorSizeGroup
import com.hinnka.mycamera.processor.experimentc.original129.processor.RawNoiseProfileSelection
import com.hinnka.mycamera.processor.experimentc.original129.processor.RawStackFrame
import com.hinnka.mycamera.processor.experimentc.original129.raw.DngNoiseProfile
import com.hinnka.mycamera.processor.experimentc.original129.raw.MgcSpatialGpuDenoiseMode
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawAdaptiveExposureMode
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27027AdaptiveMetering
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawCaptureProfileCoordinator
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawDemosaicProcessor
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawDngCaptureProfilePreparer
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawDngProfilePreparationOptions
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawMgcTuningSnr
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawMetadata
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawNoiseProfileManager
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawRenderingEngine
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27054LtmSettings
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawSceneExposureMath
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawToneMappingParameters
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.hinnka.mycamera.processor.experimentc.original129.utils.LargeDirectBuffer
import com.hinnka.mycamera.processor.experimentc.original129.utils.RawProcessor
import com.hinnka.mycamera.processor.experimentc.original129.utils.SuperResolutionDngWriter
import com.particlesdevs.photoncamera.processing.experimentc.Iris26975CDonorMediaStorePublisher
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File

// Photo-only source exposure authority. Preserve accepted SHORT range restoration
// and the pre-existing Night policy (including its nullable metadata fallback).
internal fun iris27068ProfileBaselineExposure(
    photo: Boolean,
    mergedRangeEv: Float?,
    admittedShortCount: Int,
    shortRangeApplied: Boolean,
    oemPostRawBoostPercent: Int?,
): Float? {
    val rangeEv = mergedRangeEv?.takeIf { admittedShortCount == 0 || shortRangeApplied }
    if (photo) return rangeEv ?: 0f
    return rangeEv?.plus(
        oemPostRawBoostPercent?.takeIf { it > 0 }?.let { kotlin.math.log2(it / 100f) } ?: 0f,
    )
}

/**
 * Original Pro Mode pipeline, C-only. No alternative algorithms or A/B dispatch.
 * This is source-integrated, NOT build-proven; the externally controlled production
 * gate must remain FALSE until the original JNI/Java ABI and Actions assembly pass.
 */
internal object Iris26975CPinnedDonorProEngine : Iris26975COriginalDonorEngine.Engine {
    // Reuse the donor GPU context/worker across C captures; do not spawn one per JPEG.
    private val rawGpuGainmapProducer = GpuReferenceGainmapProducer()
    override fun process(
        context: Context,
        transaction: Iris26972CCaptureToGallery.OriginalTransaction,
        frames: List<RawStackFrame>,
        proSabre1x: Iris26975CProSabre1xSelection,
        stillLive: () -> Boolean,
    ): Uri? {
        // Gallery owns the diagnostic lease across ingress, processing and failure.
        val dump=transaction.diagnosticDump27041
        return runBlocking(dump?.coroutineContext() ?: EmptyCoroutineContext) {
        try {
        transaction.validate()
        require(frames.size == proSabre1x.normalFrameCount && frames.size in (if(transaction.rawBurst.hdrSnapshot27061&&!transaction.shutter.night)1 else 2)..30)
        val burst = transaction.rawBurst
        val reference = burst.reference
        val rawFrame = reference.metadata
        if(dump!=null) {
            dump.text("capture_identity","lens=${burst.physicalCameraId} captureReference=${burst.referenceTimestampNs} aux=${burst.auxiliaryAudit27021}")
            for((i,f) in (burst.frames+burst.auxiliaryFrames27020).withIndex()) {
                val m=f.metadata;val n=m.copyCanonicalNoiseForAudit()
                dump.text("raw_${i}_metadata","timestamp=${m.sensorTimestampNs} frame=${m.frameNumber} role=${f.auxiliaryRole27020 ?: "NORMAL"} exposureNs=${m.exposureTimeNs} iso=${m.sensitivityIso} cfa=${m.cfaPattern} white=${m.sensorWhiteLevel} black=${m.copyCanonicalBlackForAudit().contentToString()} wb=${m.copyCanonicalWbForAudit().contentToString()} shot=${n.first.contentToString()} read=${n.second.contentToString()} focus=${m.focusDistanceDiopters} lensState=${m.lensState} rollingShutterNs=${m.rollingShutterSkewNs} minIso=${m.minimumSensitivityIso} maxAnalogIso=${m.maximumAnalogSensitivityIso}")
            }
        }
        val output = transaction.output
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val characteristics = cameraManager.getCameraCharacteristics(burst.physicalCameraId)
        val cameraResult: CaptureResult = reference.physicalCaptureResult
        val photo1291 = !transaction.shutter.night
        val colorResult27063 = if(photo1291) burst.shutterWb27063 ?: cameraResult else cameraResult
        val wbOrigin27063 = if(colorResult27063 === cameraResult) "NORMAL_FALLBACK" else "PHYSICAL_SHUTTER_PREVIEW"
        fun wbAudit27063(result:CaptureResult):String =
            "timestamp=${result.get(CaptureResult.SENSOR_TIMESTAMP)} frame=${result.frameNumber} " +
            "awbMode=${result.get(CaptureResult.CONTROL_AWB_MODE)} awbState=${result.get(CaptureResult.CONTROL_AWB_STATE)} " +
            "gains=${result.get(CaptureResult.COLOR_CORRECTION_GAINS)} " +
            "neutral=${result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)?.contentToString()} " +
            "ccm=${result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)} colorMode=${result.get(CaptureResult.COLOR_CORRECTION_MODE)}"
        PLog.i("CProSabre","IRIS_27063_WB_AUTHORITY $wbOrigin27063 ${wbAudit27063(colorResult27063)}")
        if(dump!=null) {
            dump.text("wb_authority27063","source=$wbOrigin27063 lens=${burst.physicalCameraId} ${wbAudit27063(colorResult27063)}")
            for((i,f) in (burst.frames+burst.auxiliaryFrames27020).withIndex())
                dump.text("wb_frame_${i}_27063",wbAudit27063(f.physicalCaptureResult))
        }
        val googleLtm27054 = if (photo1291) Iris27054LtmSettings.freeze() else null
        val denoise1291 = transaction.denoise1291
        check(photo1291 == (denoise1291 != null))
        val photoCalibration1291 = if (photo1291) {
            characteristics.associateMetadataCameraId(burst.physicalCameraId)
            com.hinnka.mycamera.processor.experimentc.original129.raw.Iris26998RawColorCalibrationPolicy
                .fromCapture(characteristics, colorResult27063, logDecision = true)
        } else null
        val renderer = RawDemosaicProcessor.getInstance()
        val physicalCrop = transaction.donorGeometry.physicalCrop
        val shutterGrid = transaction.donorGeometry.jpegGeometry27003
        require(shutterGrid.rawWidth == reference.rawWidth && shutterGrid.rawHeight == reference.rawHeight &&
            shutterGrid.outputWidth == output.finalWidth && shutterGrid.outputHeight == output.finalHeight &&
            shutterGrid.rotation == output.rotationDegrees && physicalCrop.sourceWidth == reference.sensorWidth &&
            physicalCrop.sourceHeight == reference.sensorHeight) { "C donor frozen physical RAW dimensions mismatch" }
        val bounds = Rect(physicalCrop.sourceBounds).apply { offset(-reference.cropLeft, -reference.cropTop) }
        require(Rect(0, 0, reference.rawWidth, reference.rawHeight).contains(bounds)) {
            "C packed RAW does not cover donor physical crop"
        }
        // Match original GalleryManager: donor color space, rebased physical LSC, requested
        // AE compensation, and the same selected profile applied to capture metadata.
        val captureMetadata = physicalCrop.rebase(RawMetadata.create(
            width = reference.sensorWidth, height = reference.sensorHeight,
            characteristics = characteristics, captureResult = cameraResult,
            captureExposureCompensationEv = transaction.captureExposureCompensationEv,
            colorSpace = renderer.getRawColorSpace(RawRenderingEngine.AdobeCurve),
            photo1291 = photo1291,
            colorResult27063 = colorResult27063,
        )).copy(exposureCompensation = transaction.captureExposureCompensationEv)
        check(captureMetadata.cfaPattern == rawFrame.cfaPattern &&
            captureMetadata.whiteLevel.toInt() == rawFrame.sensorWhiteLevel &&
            captureMetadata.whiteBalanceGains.size == 4 && captureMetadata.cameraWhite.size >= 3) {
            "Pinned donor/physical Camera2 metadata mismatch; cannot substitute Iris A/B"
        }
        val noiseSelection: RawNoiseProfileSelection =
            RawNoiseProfileManager(context).resolveSelection(null, captureMetadata)
        val metadata = captureMetadata.withNoiseProfileSelection(noiseSelection)
        if(dump!=null){
            dump.floats("camera_matrix",metadata.colorCorrectionMatrix)
            dump.floats("camera_white",metadata.cameraWhite)
            dump.floats("camera2_transform",metadata.camera2ColorCorrectionTransform)
            dump.floats("lens_shading",metadata.lensShadingMap,"float32 LE ${metadata.lensShadingMapWidth}x${metadata.lensShadingMapHeight} RGGB")
            dump.floats("lens_shading_grid",metadata.lensShadingMapGrid)
        }
        val sensorSizeGroup27019 = if (photo1291) PhotonSensorSizeGroup.forCapture(
            metadata.sensorPhysicalWidthMm, metadata.sensorPhysicalHeightMm,
        ) else null
        val shutterCrop = physicalCrop.outputBounds
        val previewRotation = Math.floorMod(output.rotationDegrees -
            (characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0) -
            (if (transaction.donorGeometry.opticalInverted) 180 else 0), 360)
        // Original CameraViewModel rotates the already display-oriented preview by this delta;
        // the original matcher receives the identical delta and the physical front-lens mirror flag.
        val originalPreview = transaction.previewThumbnail
        val tag = "CProSabre"
        fun motion27010(stage: String, details: String) =
            com.particlesdevs.photoncamera.util.MotionTrace.experimentC(
                transaction.shutterTimeMillis, burst.physicalCameraId, stage, details, false)
        if (sensorSizeGroup27019 != null) motion27010("SENSOR_PROFILE", "group=$sensorSizeGroup27019 " +
            "widthMm=${metadata.sensorPhysicalWidthMm} heightMm=${metadata.sensorPhysicalHeightMm} " +
            "fallback=${PhotonSensorSizeGroup.fromPhysicalSize(metadata.sensorPhysicalWidthMm, metadata.sensorPhysicalHeightMm) == null}")
        motion27010("REFERENCE", "frames=${frames.size} ssNs=${rawFrame.exposureTimeNs} " +
            "iso=${rawFrame.sensitivityIso} ev=${transaction.captureExposureCompensationEv} photo=$photo1291")
        var stageMs = SystemClock.elapsedRealtime()
        fun stage(name: String) {
            val now = SystemClock.elapsedRealtime()
            PLog.i(tag, "IRIS_26977_C_STAGE $name elapsedMs=${now - stageMs}")
            motion27010("PROCESSING_STAGE", "$name elapsedMs=${now - stageMs}")
            stageMs = now
        }
        check(stillLive()) { "C original Pro Sabre shutter session closed" }
        var stackResult: com.hinnka.mycamera.processor.experimentc.original129.processor.RawStackResult? = null
        var mergedRgbReleased = false
        var mergedBayerReleased = false
        var mergedBufferReleased = false
        var denoisedSource: com.hinnka.mycamera.processor.experimentc.original129.processor.GpuLinearRgbSource? = null
        var sdr: android.graphics.Bitmap? = null
        var hdr: android.graphics.Bitmap? = null
        var gainmapContents: Bitmap? = null
        var preToneSdr27001: Bitmap? = null
        var captureScene27032: Bitmap? = null
        var hdrBalance27016 = 0f
        var neutralLookLuma: com.hinnka.mycamera.processor.experimentc.original129.hdr.LuminanceGainMap? = null
        val temporary = File(output.scratchDirectory, "original129_sabre_${transaction.shutterTimeMillis}.jpg")
        require(!temporary.exists()) { "C scratch name collision" }
        var capturePreview = originalPreview
        try {
            capturePreview = if (previewRotation == 0) originalPreview else Bitmap.createBitmap(
            originalPreview, 0, 0, originalPreview.width, originalPreview.height,
            Matrix().apply { postRotate(previewRotation.toFloat()) }, true,
        )
            val auxiliaryFrames27020 = if (photo1291) {
                try { Iris26975CDonorStackFrameAdapter.toAuxiliaryDonorFrames27020(burst) }
                catch (failure: Exception) {
                    PLog.w(tag, "27020 optional auxiliary ingress rejected: ${failure.message}")
                    emptyList()
                }
            } else emptyList()
            try {
            stackResult = renderer.runStackingOnGlContext(reuseHdrPrograms27073=photo1291) {
                MultiFrameStacker.processBurstRaw(
                    frames = frames + auxiliaryFrames27020, cfaPattern = metadata.cfaPattern,
                    outputMode = proSabre1x.stackOutputMode,
                    mergeMethod = proSabre1x.mergeMethod,
                    masterBlackLevel = metadata.blackLevel.copyOf(),
                    whiteLevel = rawFrame.sensorWhiteLevel,
                    whiteBalanceGains = metadata.whiteBalanceGains.copyOf(),
                    cameraWhite = metadata.cameraWhite.copyOf(),
                    noiseProfileSelection = noiseSelection,
                    lensShading = metadata.lensShadingMap,
                    lensShadingWidth = metadata.lensShadingMapWidth,
                    lensShadingHeight = metadata.lensShadingMapHeight,
                    applyLensShadingCorrection = true,
                    sourceBounds = bounds,
                    useCurrentGlContext = true,
                    exportGpuLinearRgbSource = true,
                    gpuLinearRgbStorage = GpuLinearRgbStorage.RGBA16F,
                    enableHdrFusion = auxiliaryFrames27020.isNotEmpty(), // C-private optional RAW roles only.
                    photo1291 = photo1291,
                    sensorSizeGroup27019 = sensorSizeGroup27019,
                )
            } ?: error("Original bjzhou Pro Sabre GPU merge failed")
            } finally { auxiliaryFrames27020.forEach { it.image.close() } }
            val merged = checkNotNull(stackResult)
            check((if(burst.hdrSnapshot27061) merged.mergedFrameCount in 1..frames.size
                else merged.mergedFrameCount == frames.size) && merged.isNormalizedSensorData &&
                merged.mgcDenoiseCorrelation?.size == 128 &&
                merged.mgcDenoiseReadNoise?.size == 3 &&
                merged.mgcDenoiseShotNoise?.size == 3) {
                "Original Sabre did not return a complete admitted-burst/noise solution"
            }
            motion27010("SABRE", "merged=${merged.mergedFrameCount} requested=${frames.size} " +
                "width=${merged.width} height=${merged.height} snr=${merged.mgcDenoiseTuningSnr} " +
                "auxShort=${merged.auxShortCount27020} auxGain=${merged.auxGainCount27020} rangeEv=${merged.baselineExposureEv}")
            if(dump!=null){
                dump.text("merge_result","merged=${merged.mergedFrameCount} snr=${merged.mgcDenoiseTuningSnr} sharpenSnr=${merged.mgcSharpenTuningSnr} short=${merged.auxShortCount27020} gain=${merged.auxGainCount27020} audit=${merged.auxAudit27021}")
                dump.floats("merged_read_noise",merged.mgcDenoiseReadNoise)
                dump.floats("merged_shot_noise",merged.mgcDenoiseShotNoise)
                dump.floats("merged_noise_correlation",merged.mgcDenoiseCorrelation)
                merged.sharpenSupport27027?.let{support->dump.floats("sharpen_support",support.values(),"float32 LE ${support.width}x${support.height} source=${support.sourceWidth}x${support.sourceHeight}")}
            }
            stage("Sabre merge")
            check(merged.width == physicalCrop.width && merged.height == physicalCrop.height) {
                "Original Pro Sabre must preserve native physical 1x RAW dimensions"
            }
            val samples = merged.inputColStepSamples ?: 3
            check(samples == 3 && merged.width > 0 && merged.height > 0)
            val rowSamples = merged.inputRowStepSamples ?: merged.width * samples
            val mergeMetadata = metadata.copy(
                width = merged.width, height = merged.height,
                blackLevel = merged.blackLevel.copyOf(), whiteLevel = 65535f,
                frameCount = merged.mergedFrameCount,
                mgcDenoiseCorrelation = merged.mgcDenoiseCorrelation,
                mgcDenoiseReadNoise = merged.mgcDenoiseReadNoise,
                mgcDenoiseShotNoise = merged.mgcDenoiseShotNoise,
                mgcSpatialStrengthMap = merged.mgcSpatialStrengthMap,
                mgcDenoiseTuningSnr = merged.mgcDenoiseTuningSnr,
                mgcSharpenTuningSnr = merged.mgcSharpenTuningSnr,
                mgcSharpenAttenuationScale = merged.mgcSharpenAttenuationScale,
            )
            val denoised = renderer.processMgcSpatialGpuLinearRgb(
                context = context, rawData = merged.fusedBayerBuffer,
                width = merged.width, height = merged.height,
                rowStride = rowSamples * Short.SIZE_BYTES,
                samplesPerPixel = samples,
                gpuLinearRgbSource = merged.gpuLinearRgbSource,
                gpuBayerSource = merged.gpuBayerSource,
                metadata = mergeMetadata,
                sourcePixelsIncludeLensShadingCorrection = merged.lensShadingCorrectionApplied,
                applyLensShadingCorrection = true,
                mode = MgcSpatialGpuDenoiseMode.SABRE_DEFAULT,
                lumaStrengthScale = denoise1291?.luma ?: Iris26975COriginalDonorEngine.DEFAULT_LUMA,
                chromaStrengthScale = denoise1291?.chroma ?: Iris26975COriginalDonorEngine.DEFAULT_CHROMA,
                photo1291 = photo1291,
                lumaBands1291 = denoise1291?.lumaBands() ?: FloatArray(5) { 1f },
                chromaBands1291 = denoise1291?.chromaBands() ?: FloatArray(5) { 1f },
            ) ?: error("Original Sabre full-resolution chroma denoise failed")
            denoisedSource = denoised.gpuLinearRgbSource
            // Exact original GalleryManager ownership: release consumed fusion buffers before
            // profile/model/render work, retaining only the default-denoised GPU RGB lease.
            if (merged.gpuLinearRgbSource?.textureId != denoisedSource.textureId) {
                mergedRgbReleased = true
                renderer.releaseGpuLinearRgbSource(merged.gpuLinearRgbSource?.let { source ->
                    if(denoisedSource.normalClip27035!=0 && denoisedSource.normalClip27035==source.normalClip27035)
                        source.copy(normalClip27035=0) else source
                })
            }
            mergedBayerReleased = true
            renderer.releaseGpuBayerSource(merged.gpuBayerSource)
            mergedBufferReleased = true
            if (merged.fusedBayerUsesNativeAllocator) LargeDirectBuffer.free(merged.fusedBayerBuffer)
            merged.fusedBayerBuffer = null
            motion27010("DENOISE", "luma=${denoise1291?.luma ?: Iris26975COriginalDonorEngine.DEFAULT_LUMA} " +
                "chroma=${denoise1291?.chroma ?: Iris26975COriginalDonorEngine.DEFAULT_CHROMA} " +
                "lumaBands=${denoise1291?.lumaBands()?.contentToString()} chromaBands=${denoise1291?.chromaBands()?.contentToString()}")
            stage("full-resolution denoise")
            val tuningSnr = requireNotNull(RawMgcTuningSnr.read(RawMgcTuningSnr.write(
                emptyMap(), sharpen = merged.mgcSharpenTuningSnr, denoise = merged.mgcDenoiseTuningSnr,
            ))) { "Original merged capture tuning SNR unavailable" }
            PLog.i(tag, "IRIS_26977_C_NOISE selection=${noiseSelection.id} sharpenSnr=${tuningSnr.sharpen} " +
                "denoiseSnr=${tuningSnr.denoise} read=${merged.mgcDenoiseReadNoise?.contentToString()} " +
                "shot=${merged.mgcDenoiseShotNoise?.contentToString()}")
            val stackedMetadata = mergeMetadata.copy(
                blackLevel = FloatArray(4), whiteLevel = 65535f, frameCount = 1,
                mgcDenoiseCorrelation = null, mgcDenoiseReadNoise = null,
                mgcDenoiseShotNoise = null, mgcSpatialStrengthMap = null,
                mgcDenoiseTuningSnr = null,
            )
            val meteringTarget27027 = if (photo1291 && merged.fastMomentsRawStats?.baseFrameMetering != null) {
                val selected = burst.frames.singleOrNull { it.metadata.sensorTimestampNs == merged.selectedBaseTimestamp27027 }
                selected?.let { frame ->
                    val result = frame.physicalCaptureResult
                    val pre = characteristics.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
                    val active = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                    val distortionOff = android.os.Build.VERSION.SDK_INT >= 28 &&
                        result.get(CaptureResult.DISTORTION_CORRECTION_MODE) ==
                        CaptureResult.DISTORTION_CORRECTION_MODE_OFF
                    // A corrected Camera2 rectangle is not a RAW coordinate. If the mapping is
                    // not exact, drop only spatial metadata and retain automatic scene weighting.
                    val coordinateSafe = pre != null && (distortionOff || pre == active) &&
                        result.get(CaptureResult.SCALER_CROP_REGION) == cameraResult.get(CaptureResult.SCALER_CROP_REGION)
                    val regions = buildList<Iris27027AdaptiveMetering.Region> {
                        fun addRegion(rect: Rect, weight: Float, kind: Iris27027AdaptiveMetering.Kind) {
                            val raw = Rect(physicalCrop.sensorOriginX, physicalCrop.sensorOriginY,
                                physicalCrop.sensorOriginX + physicalCrop.width,
                                physicalCrop.sensorOriginY + physicalCrop.height)
                            val overlap = Rect(rect)
                            if (!overlap.intersect(raw) || overlap.isEmpty || weight <= 0f) return
                            add(Iris27027AdaptiveMetering.Region(
                                (overlap.left-raw.left).toFloat()/raw.width(), (overlap.top-raw.top).toFloat()/raw.height(),
                                (overlap.right-raw.left).toFloat()/raw.width(), (overlap.bottom-raw.top).toFloat()/raw.height(),
                                weight.coerceIn(0.01f,1f), kind))
                        }
                        if (coordinateSafe) {
                            // Use real face rectangles only when HAL supplied them; never invent a face.
                            result.get(CaptureResult.STATISTICS_FACES)?.filter { it.score >= 60 }
                                ?.forEach { addRegion(it.bounds, it.score/100f, Iris27027AdaptiveMetering.Kind.FACE) }
                            // Actual small, positively weighted AF/AE region is the available spot intent.
                            val submitted = result.get(CaptureResult.CONTROL_AE_REGIONS)?.toList().orEmpty() +
                                result.get(CaptureResult.CONTROL_AF_REGIONS)?.toList().orEmpty()
                            val area = physicalCrop.width.toLong()*physicalCrop.height
                            submitted.filter { it.meteringWeight > 0 && it.rect.width().toLong()*it.rect.height() <= area/8 }
                                .maxByOrNull { it.meteringWeight }
                                ?.let { addRegion(it.rect,it.meteringWeight/1000f,Iris27027AdaptiveMetering.Kind.SPOT) }
                        }
                    }
                    Iris27027AdaptiveMetering.Target(physicalCrop.width,physicalCrop.height,regions)
                }
            } else null
            val preparationOptions = RawDngProfilePreparationOptions(
                generatePhotonPgtm = RawToneMappingParameters.DEFAULT.usePhotonHdr,
                statsBounds = Rect(shutterCrop), // donor physical crop is the full merged native grid
                captureProfilePreparer = RawDngCaptureProfilePreparer { input ->
                    // Small diagnostic settings from the actual capture-local AE inputs.
                    if(photo1291 && dump!=null && googleLtm27054!=null)runCatching {
                        input.sceneExposureDeviceLimits?.let { limits ->
                            dump.text("replay_ltm_controls27074",org.json.JSONObject()
                                .put("maxExposureMs",limits.maxExposureTimeMs.toDouble())
                                .put("deviceMaxOverallGain",limits.deviceMaxOverallGain.toDouble())
                                .put("referenceIso",limits.referenceSensitivityIso)
                                .put("maxHdrRatio",googleLtm27054.maxHdrRatio.toDouble())
                                .put("dehaze",googleLtm27054.options.dehazeStrength.toDouble())
                                .put("dha",googleLtm27054.options.dhaStrength.toDouble()).toString())
                        }
                    }
                    RawCaptureProfileCoordinator.prepareCaptureProfile(
                        renderer = renderer, context = context, input = input,
                        mode = RawAdaptiveExposureMode.resolve(
                            usePhotonHdr = RawToneMappingParameters.DEFAULT.usePhotonHdr,
                            useLegacyAutoExposure = false,
                        ),
                        aspectRatio = null, cropRegion = null,
                        rotation = output.rotationDegrees,
                        capturePreviewThumbnail = capturePreview, capturePortraitMask = null,
                        viewfinderMirroredHorizontally = characteristics.get(
                            CameraCharacteristics.LENS_FACING
                        ) == CameraCharacteristics.LENS_FACING_FRONT,
                        viewfinderPreviewToCaptureRotationDegrees = previewRotation,
                        statsBounds = Rect(shutterCrop),
                        rawNoiseProfileId = noiseSelection.id,
                        maxHdrRatio = RawSceneExposureMath.FAST_MOMENTS_MAX_HDR_RATIO,
                        useLensSensitivity = photo1291,
                        mergedRenderingSnr27011 = tuningSnr.denoise.takeIf { photo1291 },
                        adaptiveMetering27027 = meteringTarget27027,
                        deferHdrNetUpload27052 = photo1291,
                        googleLtm27054 = googleLtm27054,
                    )
                },
            )
            val profileScale27023 = denoisedSource.auxiliaryRangeScale27023
            val shortApplied27023 = profileScale27023 < 1f
            check(!shortApplied27023 || merged.auxShortCount27020 > 0)
            val mergedNoise = requireNotNull(DngNoiseProfile.fromMergedModel(
                read = merged.mgcDenoiseReadNoise?.map { it*profileScale27023*profileScale27023 }?.toFloatArray(),
                shot = merged.mgcDenoiseShotNoise?.map { it*profileScale27023 }?.toFloatArray(),
            )) { "Original merged DNG noise profile missing" }
            // RAW samples already reflect the sensor exposure. OEM post-RAW
            // ISP brightness is not an exposure normalization for Photo RAW.
            // Explicit zero prevents RawProcessor's nullable HAL fallback.
            val oemPostRawBoost27068 = cameraResult.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST)
            val profileBaseline27068 = iris27068ProfileBaselineExposure(
                photo1291, merged.baselineExposureEv, merged.auxShortCount27020,
                shortApplied27023, oemPostRawBoost27068,
            )
            if (photo1291) PLog.i("CProSabre",
                "IRIS_27068_RAW_EXPOSURE oemPostRawBoostPercent=$oemPostRawBoost27068 " +
                "appliedOemBoostEv=0 rangeEv=$profileBaseline27068 " +
                "manualEv=${transaction.captureExposureCompensationEv}")
            val preparation = RawProcessor.prepareRawDngProfile(
                rawBuffer = null, gpuLinearRgbSource = denoisedSource,
                fastMomentsRawStats = merged.fastMomentsRawStats,
                width = merged.width, height = merged.height,
                characteristics = characteristics, captureResult = cameraResult,
                captureExposureCompensationEv = transaction.captureExposureCompensationEv,
                cfaPattern = metadata.cfaPattern,
                blackLevel = FloatArray(4), whiteLevel = 65535,
                valueDomain = RawProcessor.RawBufferValueDomain.NORMALIZED_SENSOR_RANGE,
                baselineExposureEv = profileBaseline27068,
                imageLayout = SuperResolutionDngWriter.ImageLayout.LINEAR_RAW_RGB,
                inputRowStepSamples = rowSamples, inputColStepSamples = 3,
                pixelsIncludeLensShadingCorrection = denoised.pixelsIncludeLensShadingCorrection,
                options = preparationOptions,
                defaultCrop = Rect(shutterCrop),
                physicalRawCrop = physicalCrop,
                noiseProfile = mergedNoise,
                photoCalibration1291 = photoCalibration1291,
                colorResult27063 = colorResult27063,
            ) ?: error("Original DNG/Adobe/Photon PGTM profile construction failed")
            if (RawToneMappingParameters.DEFAULT.usePhotonHdr) {
                check(preparation.profileGainTableMap != null) {
                    "Original Photon HDR PGTM required; never render a substitute"
                }
            }
            motion27010("HDRNET", "ratio=${preparation.hdrRatio} finalShortGain=${preparation.finalShortGain} " +
                "inputEv=${preparation.hdrNetInputExposureEv} postEv=${preparation.hdrNetPostExposureEv}")
            stage("original Adobe HDRNet PGTM")
            val renderMetadata = RawProcessor.buildLinearDngRenderMetadata(
                width = merged.width, height = merged.height,
                characteristics = characteristics, captureResult = cameraResult,
                baseMetadata = stackedMetadata,
                defaultCrop = Rect(shutterCrop),
                rotation = output.rotationDegrees,
                profilePreparation = preparation,
                noiseProfile = mergedNoise,
                photoCalibration1291 = photoCalibration1291,
                colorResult27063 = colorResult27063,
            )
            val embeddedPlan = SuperResolutionDngWriter.resolveEmbeddedRenderPlan(
                characteristics = characteristics,
                metadata = renderMetadata,
                imageLayout = SuperResolutionDngWriter.ImageLayout.LINEAR_RAW_RGB,
                profileGainTableMap = renderMetadata.profileGainTableMap,
                profileToneCurve = null,
                photoCalibration1291 = photoCalibration1291,
            ) ?: error("Original Adobe DNG embedded color profile unavailable")
            check(embeddedPlan.lookTable == null && embeddedPlan.hueSatMap == null &&
                embeddedPlan.toneCurveLut == null) {
                "Experiment C original Pro Sabre must never apply a film/look/profile LUT"
            }
            val sharpenTuning = (if (photo1291) PhotonSharpenTuning.PHOTO_27007 else PhotonSharpenTuning.DEFAULT)
                .copy(amount = transaction.sharpenBands,
                contrast27003 = transaction.contrast27003, sensorSizeGroup27019 = sensorSizeGroup27019,
                sharpenSupport27027 = merged.sharpenSupport27027.takeIf { photo1291 })
            PLog.i(tag, "IRIS_26982_C_MGC_SHARPEN physical=${burst.physicalCameraId} " +
                "band0=${transaction.sharpenBands.band0} band1=${transaction.sharpenBands.band1} " +
                "band2=${transaction.sharpenBands.band2} master=${transaction.masterSharpening} contrast=${transaction.contrast27003}")
            // Approved 27075 Photo shadow bias: -0.375 maps to a 30% deep-toe reduction.
            val effectiveShadows27075=(transaction.shadows27001-0.375f).coerceIn(-1f,1f)
            if(photo1291 && dump!=null)runCatching {
                dump.text("replay_render_controls27074",org.json.JSONObject()
                    .put("rotation",output.rotationDegrees)
                    .put("hueSat",embeddedPlan.hueSatMap!=null).put("lookTable",embeddedPlan.lookTable!=null)
                    .put("userAdjustmentDenoise",Iris26975COriginalDonorEngine.DEFAULT_LUMA>0f)
                    .put("legacyShadows",effectiveShadows27075)
                    .put("strength",HdrGainmapStrength.DEFAULT.toDouble())
                    .put("jpegQuality",Iris26975COriginalDonorEngine.DEFAULT_JPEG_QUALITY)
                    .put("watermark",transaction.watermarkEnabled).toString())
            }
            val rendered = renderer.processDngBufferForHdrSources(
                context = context, rawData = null,
                width = merged.width, height = merged.height,
                rowStride = rowSamples * Short.SIZE_BYTES,
                samplesPerPixel = 3, gpuLinearRgbSource = denoisedSource,
                metadata = (if (transaction.donorGeometry.jpegGeometry27003 !== transaction.donorGeometry.geometry)
                    renderMetadata.copy(defaultCrop = Rect(transaction.donorGeometry.jpegCrop27003)) else renderMetadata)
                    .copy(sdrPgtmGuard27028 = photo1291 && preparation.hdrRatio != null,
                        adaptiveHighlight27032 = photo1291 && preparation.hdrRatio != null),
                aspectRatio = null, cropRegion = null,
                rotation = output.rotationDegrees,
                sharpeningValue = Iris26975COriginalDonorEngine.DEFAULT_SHARPENING.let {
                    if (photo1291) transaction.masterSharpening else it
                },
                photonSharpenTuning = sharpenTuning,
                denoiseValue = Iris26975COriginalDonorEngine.DEFAULT_LUMA,
                // Photo has already applied the adjustable, SNR-adaptive RAW denoise pass.
                // Do not apply the legacy fixed chroma user-adjustment a second time.
                chromaDenoiseValue = if (photo1291) 0f else Iris26975COriginalDonorEngine.DEFAULT_CHROMA,
                rawNoiseProfileId = noiseSelection.id,
                mgcTuningSnr = tuningSnr,
                embeddedDngRenderPlan = embeddedPlan,
                rawRenderingEngine = RawRenderingEngine.AdobeCurve,
                iris26993COffShadowLift = true,
                rawToneMappingParameters = RawToneMappingParameters.DEFAULT,
                rawOutputScale = 1f,
                rawOutputUpscaleMode = proSabre1x.outputUpscaleMode,
                // Donor RawOutputGeometry swaps the reference internally for
                // 90/270 rotation. Passing the already-rotated dimensions here
                // transposes portrait JPEGs and breaks their output size.
                rawPhysicalOutputSize = transaction.donorGeometry.jpegNativeSize27003,
                // C has exactly one output mode: original SDR base + original HDR reference.
                includeHdrReference = true,
                photonHdrRatio = preparation.hdrRatio,
                photonSourceToShortGain = preparation.finalShortGain,
                photonHdrNetPostExposureEv = preparation.hdrNetPostExposureEv,
                photonHdrNetInputExposureEv = preparation.hdrNetInputExposureEv,
            ) ?: error("Original Adobe SDR/linear-HDR renderer failed")
            stage("original Adobe SDR/HDR rendering and Lanczos-3")
            sdr = rendered.sdrBitmap
            hdr = rendered.hdrReferenceBitmap
            captureScene27032 = rendered.captureScene27032
            val originalSdr = checkNotNull(sdr)
            dump?.bitmap("renderer_sdr",originalSdr)
            if(dump!=null)hdr?.let{dump.bitmap("renderer_hdr_reference",it)}
            if (photo1291) {
                // Keep the donor's encoded-sRGB half-float raster and its aligned HDR reference.
                // Do not round shadow colors to bytes before the final reference rendering.
                check(Iris26978CFinalOutput.isHighPrecisionEncodedSdr27011(originalSdr)) {
                    "C Photo requires the donor's high-precision sRGB output"
                }
                preToneSdr27001 = originalSdr
                val naturalStrength27012 = Iris26978CFinalOutput.naturalToneStrength27012(
                    tuningSnr.denoise, preparation.finalShortGain?.let { it * profileScale27023 })
                val toneReference27078 = burst.frames.singleOrNull {
                    it.metadata.sensorTimestampNs == merged.selectedBaseTimestamp27027
                }?.metadata ?: rawFrame
                val balanced27016 = rawGpuGainmapProducer.recalibratePhoto27003(originalSdr,
                    toneReference27078.sensitivityIso, toneReference27078.exposureTimeNs,
                    Iris26978CFinalOutput.photoToneCurve27011(effectiveShadows27075),
                    transaction.saturation27005, naturalStrength27012, captureScene27032,
                    hasShort27037 = denoisedSource.storage == GpuLinearRgbStorage.RGBA16UI_HALF_BITS_27023)
                // Keep the capture scene alive for the independent adaptive gainmap pass.
                sdr = balanced27016.bitmap
                hdrBalance27016 = balanced27016.hdrBalance
                motion27010("NATURAL_TONE", "policy=27017_continuous_render midtoneBalance=$hdrBalance27016 guard=$naturalStrength27012 mergedSnr=${tuningSnr.denoise} " +
                    "finalShortGain=${preparation.finalShortGain} physicalPolicyGain=${preparation.finalShortGain?.let { it * profileScale27023 }} toe=protected")
                stage("27017 continuous highlight and adaptive FP16 reference tone/color, saturation=${transaction.saturation27005}")
                motion27010("SDR_PRECISION", "input=RGBA_F16 output=ARGB_8888 quantization=final-only " +
                    "mergedSnr=${tuningSnr.denoise} shadows=$effectiveShadows27075 userShadows=${transaction.shadows27001}")
            } else {
                val finalSdr = Iris26978CFinalOutput.prepareSdr(originalSdr)
                sdr = finalSdr
                if (finalSdr !== originalSdr) originalSdr.recycle()
            }
            stage("neutral encoded sRGB JPEG base preparation")
            check(sdr?.width == output.finalWidth && sdr?.height == output.finalHeight) {
                "Original 1x Lanczos-3 physical output does not match frozen Iris geometry"
            }
            val sourceHdr = checkNotNull(hdr) { "Original HDR reference missing; no estimated SDR fallback allowed" }
            val hdrBitmap = checkNotNull(normalizeRawHdrReferenceForGainmap(rendered, checkNotNull(sdr), sourceHdr))
            if (hdrBitmap !== sourceHdr && !sourceHdr.isRecycled) sourceHdr.recycle()
            hdr = hdrBitmap
            Iris26978CFinalOutput.validateHdrPair(checkNotNull(sdr), hdrBitmap)
            check(stillLive()) { "C session closed before rendered pixel validation" }
            validateNonBlackBase(checkNotNull(sdr), reference, shutterGrid)
            // The original GPU RAW gainmap needs an explicit LUT-ratio input.
            // No film/look LUT is applied: an exact identity sidecar leaves the
            // HDR-to-SDR gain computed solely by donor RAW HDR/SDR pixels.
            neutralLookLuma = NoLookLutRawGainmapSidecar.create(checkNotNull(sdr))
            Iris26978CFinalOutput.validateSidecar(checkNotNull(sdr), checkNotNull(neutralLookLuma))
            check(Jpeg444ExportEncoder.isSupported) { "Original native JPEG/R encoder unavailable" }
            val gainmap = rawGpuGainmapProducer.build(
                GainmapSourceSet(
                    sdrBase = checkNotNull(sdr),
                    lutLuminanceGainMap = neutralLookLuma,
                    hdrReference = HdrBuffer(hdrBitmap, HdrBufferEncoding.LINEAR_SRGB),
                    sourceKind = SourceKind.RAW,
                    confidence = 0.8f,
                    preToneSdr27001 = preToneSdr27001,
                    captureScene27034 = captureScene27032.takeIf { photo1291 },
                    captureSceneExposureGain27035 = rendered.captureSceneExposureGain27035.takeIf { photo1291 },
                ),
                HdrGainmapStrength.DEFAULT,
            ) ?: error("Original JPEG/R gainmap unavailable")
            gainmapContents = gainmap.gainmap.gainmapContents
            if(dump!=null){
                dump.bitmap("aligned_hdr_reference",hdrBitmap)
                dump.bitmap("gainmap_before_watermark",checkNotNull(gainmapContents))
                val g=gainmap.gainmap
                dump.text("gainmap_metadata","ratioMin=${g.ratioMin.contentToString()} ratioMax=${g.ratioMax.contentToString()} gamma=${g.gamma.contentToString()} epsilonSdr=${g.epsilonSdr.contentToString()} epsilonHdr=${g.epsilonHdr.contentToString()} displayFull=${g.displayRatioForFullHdr} displayTransition=${g.minDisplayRatioForHdrTransition}")
            }
            check(!checkNotNull(gainmapContents).isRecycled &&
                checkNotNull(gainmapContents).width == checkNotNull(neutralLookLuma).bitmap.width &&
                checkNotNull(gainmapContents).height == checkNotNull(neutralLookLuma).bitmap.height) {
                "Original gainmap result geometry invalid"
            }
            preToneSdr27001?.recycle()
            preToneSdr27001 = null
            stage("original GPU gainmap")
            check(stillLive()) { "C session closed before original JPEG/R encoding" }
            // All donor processing and gain generation are complete. Only the final
            // publication raster and the corresponding local gain samples may change.
            if (transaction.watermarkEnabled) {
                val beforeOverlay = checkNotNull(sdr)
                sdr = Iris26994COffWatermark.apply(context, beforeOverlay, gainmap.gainmap)
                if (sdr !== beforeOverlay) beforeOverlay.recycle()
                stage("C OFF adaptive final watermark")
            }
            val info = CaptureInfo(
                exposureTime = rawFrame.exposureTimeNs,
                iso = rawFrame.sensitivityIso,
                aperture = cameraResult.get(CaptureResult.LENS_APERTURE),
                focalLength = cameraResult.get(CaptureResult.LENS_FOCAL_LENGTH),
                exposureBias = transaction.captureExposureCompensationEv,
                exposureCompensation = transaction.captureExposureCompensationEv,
                orientation = 0,
                imageWidth = checkNotNull(sdr).width,
                imageHeight = checkNotNull(sdr).height,
                captureTime = transaction.shutterTimeMillis,
            )
            dump?.bitmap("exact_pre_jpeg_sdr",checkNotNull(sdr))
            dump?.bitmap("final_gainmap",gainmap.gainmap.gainmapContents)
            check(Jpeg444ExportEncoder.write(
                checkNotNull(sdr), temporary,
                Iris26975COriginalDonorEngine.DEFAULT_JPEG_QUALITY,
                gainmapResult = gainmap,
                captureInfo = info,
                baseExifWriter = { base -> Iris26979CExif.write(base, info,
                    if(photo1291) "Iris27021 "+burst.auxiliaryAudit27021+" rawIngress=${burst.auxiliaryFrames27020.size} sabreIngress=${auxiliaryFrames27020.size} admittedShort=${merged.auxShortCount27020} unifiedShortApplied27040=$shortApplied27023 finalShort=${if(shortApplied27023) merged.auxShortCount27020 else 0} admittedGain=${merged.auxGainCount27020} "+merged.auxAudit27021 else null) },
            ) && Jpeg444ExportEncoder.isJpegR(temporary) && Iris26979CExif.verify(temporary, info)) {
                "Original bjzhou native JPEG 4:4:4/Q95 + JPEG/R packaging failed"
            }
            stage("original JPEG/R encoding")
            check(stillLive()) { "C shutter session closed before gallery publication" }
            // Donor rendered bitmap has the requested physical rotation. EXIF is NORMAL.
            Iris26975CDonorMediaStorePublisher.publish(
                context, temporary, transaction.displayName,
                transaction.shutterTimeMillis, 0,
            ) { stillLive() }.also { published ->
                stage("MediaStore publication")
                if(dump!=null){
                    if(published!=null){dump.file("final_jpeg_r.jpg",temporary);dump.recordLog27070()}
                    else dump.finish("MediaStore publisher returned no visible URI")
                }
            }
        } finally {
            withContext(NonCancellable) {
                suspend fun cleanup27039(label:String, action:suspend ()->Unit) {
                    try { action() }
                    catch (failure:Exception) { PLog.e(tag,"27039 cleanup $label failed: ${failure.message}",failure) }
                }
                cleanup27039("preview") { if (capturePreview !== originalPreview) capturePreview.recycle() }
                cleanup27039("scratch JPEG") { temporary.delete() }
                cleanup27039("SDR") { sdr?.recycle() }
                cleanup27039("pre-tone SDR") { preToneSdr27001?.let { if (it !== sdr && !it.isRecycled) it.recycle() } }
                cleanup27039("HDR") { hdr?.recycle() }
                cleanup27039("scene texture") { rawGpuGainmapProducer.releaseCaptureScene27038(captureScene27032) }
                cleanup27039("scene bitmap") { captureScene27032?.recycle() }
                cleanup27039("neutral sidecar") { neutralLookLuma?.bitmap?.recycle() }
                cleanup27039("gainmap") { gainmapContents?.recycle() }
                val fused = stackResult
                val final = denoisedSource
                cleanup27039("denoised texture") { if (final != null) renderer.releaseGpuLinearRgbSource(final) }
                if (fused != null) {
                    cleanup27039("merged RGB") {
                        if (!mergedRgbReleased && fused.gpuLinearRgbSource?.textureId != final?.textureId) renderer.releaseGpuLinearRgbSource(fused.gpuLinearRgbSource)
                    }
                    cleanup27039("merged Bayer") { if (!mergedBayerReleased) renderer.releaseGpuBayerSource(fused.gpuBayerSource) }
                    cleanup27039("merged buffer") {
                        if (!mergedBufferReleased && fused.fusedBayerUsesNativeAllocator) LargeDirectBuffer.free(fused.fusedBayerBuffer)
                    }
                    fused.fusedBayerBuffer = null
                }
            }
        }
        } catch (failure:Throwable) {
            // Still inside this capture's diagnostic context; preserve the actual failure,
            // never publish an invalid image, and never replace the original exception.
            try { dump?.finish("${failure.javaClass.simpleName}: ${failure.message}") }
            catch (diagnosticFailure:Exception) { PLog.w("CProSabre","Failed capture diagnostic queue: ${diagnosticFailure.message}") }
            catch (_:OutOfMemoryError) { PLog.w("CProSabre","Failed capture diagnostic memory limit") }
            throw failure
        }
        }
    }

    private fun normalizeRawHdrReferenceForGainmap(
        rawResult: RawHdrRenderResult,
        sdrBitmap: Bitmap,
        hdrReferenceBitmap: Bitmap?,
    ): Bitmap? {
        val hdr = hdrReferenceBitmap ?: return null
        if (hdr.width == sdrBitmap.width && hdr.height == sdrBitmap.height) {
            return hdr
        }

        val cropped = cropFullRawHdrReferenceToOutput(rawResult, hdr)
        val aligned = cropped?.let { candidate ->
            alignHdrReferenceSizeToSdr(sdrBitmap, candidate, "raw_output_bounds").also { aligned ->
                if (aligned !== candidate && candidate !== hdr && !candidate.isRecycled) {
                    candidate.recycle()
                }
            }
        } ?: alignHdrReferenceSizeToSdr(sdrBitmap, hdr, "raw_size_fallback")

        PLog.w(
            "PhotoProcessor",
            "RAW HDR reference size normalized for gainmap: " +
                "sdr=${sdrBitmap.width}x${sdrBitmap.height}, " +
                "hdr=${hdr.width}x${hdr.height}, " +
                "raw=${rawResult.rawInputWidth}x${rawResult.rawInputHeight}, " +
                "bounds=${rawResult.outputSourceBounds}, " +
                "effectiveDefaultCrop=${rawResult.effectiveDefaultCrop}, " +
                "result=${aligned.width}x${aligned.height}"
        )
        return aligned
    }

    private fun cropFullRawHdrReferenceToOutput(
        rawResult: RawHdrRenderResult,
        hdrReferenceBitmap: Bitmap,
    ): Bitmap? {
        val rawWidth = rawResult.rawInputWidth.takeIf { it > 0 } ?: return null
        val rawHeight = rawResult.rawInputHeight.takeIf { it > 0 } ?: return null
        if (hdrReferenceBitmap.width != rawWidth || hdrReferenceBitmap.height != rawHeight) {
            return null
        }
        val sourceBounds = rawResult.outputSourceBounds ?: return null
        val safeBounds = Rect(sourceBounds)
        if (!safeBounds.intersect(Rect(0, 0, rawWidth, rawHeight)) || safeBounds.isEmpty) {
            return null
        }
        val cropped = Bitmap.createBitmap(
            hdrReferenceBitmap,
            safeBounds.left,
            safeBounds.top,
            safeBounds.width(),
            safeBounds.height()
        )
        val rotated = rotateBitmapForRawOutput(cropped, rawResult.outputRotation)
        if (rotated !== cropped && !cropped.isRecycled) {
            cropped.recycle()
        }
        return rotated
    }

    private fun rotateBitmapForRawOutput(input: Bitmap, rotation: Int): Bitmap {
        val normalized = ((rotation % 360) + 360) % 360
        if (normalized == 0) return input
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(input, 0, 0, input.width, input.height, matrix, true)
    }

    private fun alignHdrReferenceSizeToSdr(
        sdrBitmap: Bitmap,
        hdrReferenceBitmap: Bitmap,
        label: String,
    ): Bitmap {
        val aspectAligned = cropHdrReferenceToSdrAspect(sdrBitmap, hdrReferenceBitmap, label)
        if (aspectAligned.width == sdrBitmap.width && aspectAligned.height == sdrBitmap.height) {
            return aspectAligned
        }
        PLog.w(
            "PhotoProcessor",
            "Scaling RAW HDR reference for gainmap ($label): " +
                "hdr=${aspectAligned.width}x${aspectAligned.height}, " +
                "sdr=${sdrBitmap.width}x${sdrBitmap.height}"
        )
        val scaled = Bitmap.createScaledBitmap(aspectAligned, sdrBitmap.width, sdrBitmap.height, true)
        if (aspectAligned !== hdrReferenceBitmap && !aspectAligned.isRecycled) {
            aspectAligned.recycle()
        }
        return scaled
    }

    private fun cropHdrReferenceToSdrAspect(
        sdrBitmap: Bitmap,
        hdrReferenceBitmap: Bitmap,
        label: String,
    ): Bitmap {
        if (sdrBitmap.width <= 0 || sdrBitmap.height <= 0 ||
            hdrReferenceBitmap.width <= 0 || hdrReferenceBitmap.height <= 0
        ) {
            return hdrReferenceBitmap
        }

        val targetAspect = sdrBitmap.width.toFloat() / sdrBitmap.height.toFloat()
        val sourceAspect = hdrReferenceBitmap.width.toFloat() / hdrReferenceBitmap.height.toFloat()
        val aspectError = abs(sourceAspect - targetAspect) / targetAspect
        if (aspectError <= 0.0015f) {
            return hdrReferenceBitmap
        }

        val cropWidth: Int
        val cropHeight: Int
        if (sourceAspect > targetAspect) {
            cropHeight = hdrReferenceBitmap.height
            cropWidth = (cropHeight * targetAspect).roundToInt()
                .coerceIn(1, hdrReferenceBitmap.width)
        } else {
            cropWidth = hdrReferenceBitmap.width
            cropHeight = (cropWidth / targetAspect).roundToInt()
                .coerceIn(1, hdrReferenceBitmap.height)
        }

        if (cropWidth == hdrReferenceBitmap.width && cropHeight == hdrReferenceBitmap.height) {
            return hdrReferenceBitmap
        }

        val left = (hdrReferenceBitmap.width - cropWidth).coerceAtLeast(0) / 2
        val top = (hdrReferenceBitmap.height - cropHeight).coerceAtLeast(0) / 2
        PLog.w(
            "PhotoProcessor",
            "Cropping RAW HDR reference to SDR aspect ($label): " +
                "hdr=${hdrReferenceBitmap.width}x${hdrReferenceBitmap.height}, " +
                "sdr=${sdrBitmap.width}x${sdrBitmap.height}, " +
                "crop=${left},${top},${cropWidth}x${cropHeight}"
        )
        return Bitmap.createBitmap(hdrReferenceBitmap, left, top, cropWidth, cropHeight)
    }

    /** Reject an exactly black SDR base only when the actual same-crop RAW has
     * meaningful signal. No exposure rescue, color change or substitution.
     * A sparse positive probe avoids a full scan for normal photos; a suspected
     * black image is confirmed across every row before rejection. */
    private fun validateNonBlackBase(bitmap: android.graphics.Bitmap,
            reference: Iris26975COriginalRawBurst.Frame,
            geometry: com.particlesdevs.photoncamera.processing.experimentc.Iris26975COutputGeometry) {
        if (bitmap.isRecycled) error("C donor returned a recycled SDR bitmap")
        for (iy in 0 until 8) for (ix in 0 until 8) {
            val x = (ix * 2 + 1) * bitmap.width / 16
            val y = (iy * 2 + 1) * bitmap.height / 16
            if (bitmap.getPixel(x,y) and 0x00ffffff != 0) return
        }
        val phase = when(reference.metadata.cfaPattern) {
            0 -> intArrayOf(0,1,2,3); 1 -> intArrayOf(1,0,3,2)
            2 -> intArrayOf(2,3,0,1); 3 -> intArrayOf(3,2,1,0)
            else -> error("C unknown CFA in rendered-pixel guard")
        }
        val canonical = reference.metadata.copyCanonicalBlackForAudit()
        val raw = com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.measure(
            reference.raw16(), reference.rawWidth * 2, 2,
            geometry.cropLeft,geometry.cropTop,geometry.cropRight,geometry.cropBottom,
            reference.metadata.sensorWhiteLevel,FloatArray(4) { canonical[phase[it]] })
        // Preserve genuinely dark photographs. This is deliberately not a general IQ metric.
        if (raw.mean < 0.08f) return
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row,0,bitmap.width,0,y,bitmap.width,1)
            if (row.any { (it and 0x00ffffff) != 0 }) return
        }
        error("C original donor SDR was exactly black despite substantial physical RAW signal")
    }
}
