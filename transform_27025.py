from pathlib import Path
import sys
root=Path(sys.argv[1]); p=next(root.rglob('Iris26998GlesMgcRawSpatialStacker.kt')); s=p.read_text()
start=s.index('    private fun processSabreFrames(');end=s.index('    private fun renderSabreExtract(',start);part=s[start:end]
def one(a,b):
 global part
 assert part.count(a)==1,a
 part=part.replace(a,b)
one('''            if (useCurrentGlContext) attachCurrentEgl() else initEgl()
''','''            // Capture-local authority established before any noise-dependent processing.
            val calibratedNoise27025 = calibrateNormalNoise27025(frames, resolvedNoiseModels)
            val normalNoise27025 = calibratedNoise27025 ?: resolvedNoiseModels.first().model
            if (useCurrentGlContext) attachCurrentEgl() else initEgl()
''')
one('beginHotPixelSuppression(frames.first(), resolvedNoiseModels.first().model)','beginHotPixelSuppression(frames.first(), normalNoise27025)')
one('''                frameCount = frames.size,
            )
            val sabreKernelParameters''','''                frameCount = frames.size,
                noiseOverride27025 = calibratedNoise27025,
            )
            val sabreKernelParameters''')
one('''                kernelTuning = kernelTuning,
            )
            val noiseFrames''','''                kernelTuning = kernelTuning,
                noiseOverride27020 = calibratedNoise27025,
            )
            val noiseFrames''')
one('''            val empiricalReference27024=referenceNoiseFloor27024(referenceExtracted,zeroFlow,referenceCalibration.blackLevels,
                resolvedNoiseModels.first().model,extractedWidth,extractedHeight)''','''            // Validated temporal variance supersedes the single-frame spatial fit. Keep the
            // entire 27024 fallback (including its conservative floor) if no correction qualifies.
            val empiricalReference27024=if(calibratedNoise27025==null)
                referenceNoiseFloor27024(referenceExtracted,zeroFlow,referenceCalibration.blackLevels,
                    normalNoise27025,extractedWidth,extractedHeight) else null''')
one('val calibration = calibrationForFrame(frame, exposureScale, kernelTuning)','val calibration = calibrationForFrame(frame, exposureScale, kernelTuning, calibratedNoise27025)')
# Auxiliary exposure profiles are still independently qualified. Share the same NORMAL
# reference coefficients when the native Camera2 reference would otherwise overwrite them.
one('''            val refActualNoise = frames.first().channelNoiseProfile?.let(RawNoiseModel::fromCamera2NoiseProfile)''','''            val refActualNoiseOriginal27025 = frames.first().channelNoiseProfile?.let(RawNoiseModel::fromCamera2NoiseProfile)
            val refActualNoiseValid27025 = refActualNoiseOriginal27025?.hasValidCamera2Profile == true
            val refActualNoise = if(refActualNoiseValid27025) calibratedNoise27025 ?: refActualNoiseOriginal27025 else refActualNoiseOriginal27025''')
one('refActualNoise?.hasValidCamera2Profile == true','refActualNoiseValid27025 && refActualNoise != null')
s=s[:start]+part+s[end:]
anchor='''    private fun createBayerKernelTuning(
        frame: RawStackFrame,
        image: SafeImage,
        frameCount: Int,
    ): BayerKernelTuning {'''
assert s.count(anchor)==1
s=s.replace(anchor,'''    private fun createBayerKernelTuning(
        frame: RawStackFrame,
        image: SafeImage,
        frameCount: Int,
        noiseOverride27025: RawNoiseModel? = null,
    ): BayerKernelTuning {''')
assert s.count('val noiseModel = noiseModelForFrame(frame)')==1
s=s.replace('val noiseModel = noiseModelForFrame(frame)','val noiseModel = noiseOverride27025 ?: noiseModelForFrame(frame)')
# Only the new Photo Sabre entry calls this function. No global profile mutation.
anchor='    private fun createBayerKernelTuning('
helper='''    /** Only measured, identical NORMAL exposure groups qualify. No correction is carried
     * across ISO, exposure, lens, capture or any independently qualified HDR auxiliary frame. */
    private fun calibrateNormalNoise27025(
        frames: List<RawStackFrame>, models: List<ResolvedRawNoiseModel>,
    ): RawNoiseModel? {
        fun keep(reason:String):RawNoiseModel? {
            PLog.i(SABRE_TAG,"27025 burst noise mode=profile_kept reason=$reason")
            DngCaptureDiagnostics.put("noise27025.mode","profile_kept")
            DngCaptureDiagnostics.put("noise27025.reason",reason)
            return null
        }
        if (noiseProfileSelection !is RawNoiseProfileSelection.Camera2 || frames.size < 6 ||
            models.size != frames.size || models.any { it.source != RawNoiseModelSource.CAMERA2_PER_FRAME }) return keep("ineligible_profile_or_count")
        val ref = frames.first()
        val original = models.first().model
        val pairs = original.canonicalChannelPairs(cfaPattern)
        if (ref.exposureTimeNs <= 0L || ref.sensitivityIso <= 0 ||
            !ref.exposureProduct.isFinite() || ref.exposureProduct <= 0.0 ||
            frames.map { it.sensorTimestampNs }.toSet().size != frames.size ||
            frames.any { it.sensorTimestampNs <= 0L || it.role != RawBurstFrameRole.NORMAL ||
                it.sensitivityIso != ref.sensitivityIso || it.exposureTimeNs != ref.exposureTimeNs ||
                it.exposureProduct != ref.exposureProduct || it.image.width != ref.image.width ||
                it.image.height != ref.image.height || it.lensState == 1 ||
                (ref.focusDistanceDiopters.isFinite() != it.focusDistanceDiopters.isFinite()) ||
                (ref.focusDistanceDiopters.isFinite() && kotlin.math.abs(it.focusDistanceDiopters-ref.focusDistanceDiopters) > .03f) } ||
            models.any { !it.model.canonicalChannelPairs(cfaPattern).contentEquals(pairs) }) return keep("incompatible_normal_metadata")
        val start = System.nanoTime()
        return try {
            // Spread independent pairs over the captured burst. Read only sparse RAW16 regions;
            // SafeImage leases remain owned by the existing merge, with no extra frame copies.
            val chosen = (0..5).map { frames[it*(frames.size-1)/5] }
            val planes = chosen.map { frame ->
                val plane = frame.image.planes.single()
                if (plane.pixelStride != RAW_BYTES_PER_PIXEL) return keep("unsupported_raw_stride")
                Iris27025BurstNoiseCalibration.Plane(plane.buffer, plane.rowStride, canonicalBlackLevelForFrame(frame))
            }
            val estimate = Iris27025BurstNoiseCalibration.estimate(planes,sourceBounds.left,sourceBounds.top,
                width,height,cfaPattern,sensorWhiteLevel,original.normalizedShotNoiseForShader(cfaPattern),
                original.normalizedReadNoiseForShader(cfaPattern))
            PLog.i(SABRE_TAG,"27025 burst noise mode=${if(estimate==null) "profile_kept" else "validated_uplift"} " +
                "iso=${ref.sensitivityIso} elapsed=${elapsedMs(start)}ms samples=${estimate?.samples?.contentToString()} " +
                "old=${pairs.contentToString()} shot=${estimate?.shot?.contentToString()} read=${estimate?.read?.contentToString()} " +
                "phases=${estimate?.modes}")
            DngCaptureDiagnostics.put("noise27025.mode",if(estimate==null) "profile_kept" else "validated_uplift")
            DngCaptureDiagnostics.put("noise27025.reason",if(estimate==null) "no_validated_uplift" else "independent_temporal_fit")
            DngCaptureDiagnostics.put("noise27025.original",pairs.contentToString())
            DngCaptureDiagnostics.put("noise27025.shot",estimate?.shot?.contentToString())
            DngCaptureDiagnostics.put("noise27025.read",estimate?.read?.contentToString())
            DngCaptureDiagnostics.put("noise27025.samples",estimate?.samples?.contentToString())
            estimate?.let { RawNoiseModel.fromCanonicalBayerChannels(it.shot,it.read) }
        } catch (failure: Exception) {
            PLog.w(SABRE_TAG,"27025 RAW noise calibration unavailable; original profile retained: ${failure.message}")
            keep("calibration_unavailable")
        }
    }

'''
assert s.count(anchor)==1
s=s.replace(anchor,helper+anchor)
p.write_text(s)
v=root/'app/version.properties';s=v.read_text();assert s.count('0.9727024')==1 and s.count('VERSION_BUILD=27024')==1;v.write_text(s.replace('0.9727024','0.9727025').replace('VERSION_BUILD=27024','VERSION_BUILD=27025'))
