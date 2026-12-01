internal data class RawSceneLinearFrame(
    val width: Int,
    val height: Int,
    /** Interleaved, colorized linear-RGB samples from the exact RAW frame. */
    val rgb: FloatArray,
    val fastMomentsStats: RawSceneAERawStats,
)

/** The 1/16-resolution RAW-domain statistics consumed only by Fast Moments mode 2. */
data class RawSceneFastMomentsMeteringFrame(
    /** 64 x 64 sensor-normalized camera RGB before LSC, AWB, rgb2rgb, and U15 conversion. */
    val sensorRgb: FloatArray,
    /** Capture-time gain map owned by this metering frame, independent of fused-pixel LSC. */
    val lensShadingMap: FloatArray? = null,
    val lensShadingMapWidth: Int = 0,
    val lensShadingMapHeight: Int = 0,
    val lensShadingMapGrid: FloatArray? = null,
)

data class RawSceneAERawStats(
    val width: Int,
    val height: Int,
    /** Pixel extent represented before the fixed 1/16 RAW-statistics downsample. */
    val sourceWidth: Int,
    val sourceHeight: Int,
    /** Per-cell component maxima in canonical [R, Gr, Gb, B] order. */
    val channelMax: FloatArray,
    /** True for direct black-subtracted sensor samples; false for camera-RGB fallback data. */
    val sensorNormalized: Boolean,
    /** Normalized source bounds represented by this statistics surface. */
    val sourceBounds: FloatArray,
    val sourceRotationDegrees: Int,
    /**
     * Optional metering surface from the selected base RAW. Carrying it alongside the clipping
     * surface prevents ML AE from accidentally observing the merged LinearRaw image.
     */
    val baseFrameMetering: RawSceneFastMomentsMeteringFrame? = null,
)

/** Capture-side value consumed by MGC HDRNet. */
internal data class RawSceneExposureEstimate(
    val hdrRatio: Float,
    val finalShortTetMs: Float,
    val finalLongTetMs: Float,
    val finalShortGain: Float,
    val safeUnderexposure: Float,
    val fractionPixelsClippedAtFinalShortTet: Float,
    /** Capture-time MGC AE inputs and outputs embedded in the DNG as photon:SummaryText. */
    val summaryText: String,
) {
    init {
        require(hdrRatio.isFinite() && hdrRatio >= 1f)
        require(finalShortTetMs.isFinite() && finalShortTetMs > 0f)
        require(finalLongTetMs.isFinite() && finalLongTetMs >= finalShortTetMs)
        require(finalShortGain.isFinite() && finalShortGain > 0f)
        require(safeUnderexposure.isFinite() && safeUnderexposure >= 1f)
        require(
            fractionPixelsClippedAtFinalShortTet.isFinite() &&
                fractionPixelsClippedAtFinalShortTet in 0f..1f,
        )
        require(summaryText.isNotBlank())
    }
}

internal data class RawSceneBrightnessMeasurement(
    val geometricSignal: Float,
    val predictedImageBrightness: Float,
    val exposureTimeMs: Float,
    val overallGain: Float,
    val currentTetMs: Float,
    val sensorSensitivity: Float,
    val logSceneBrightness: Float,
    val useLensSensitivity: Boolean = false,
)

internal enum class RawSceneExposureShotMaxSource {
    MAX_POST_CAPTURE_GAIN,
    MAX_OVERALL_GAIN,
}

internal data class RawSceneExposureShotRange(
    /** Lower endpoint supplied to ComputeAeResults before mode-2 RAW-stat adjustment. */
    val requestMinTetMs: Float,
    /** Lower endpoint reconstructed by ProcessAeStats from the current frame and request. */
    val minTetMs: Float,
    val maxTetMs: Float,
    val maxPostCaptureTetMs: Float,
    val maxOverallTetMs: Float,
    val maxSource: RawSceneExposureShotMaxSource,
)

internal data class RawSceneExposureBranches(
    val shortLogGain: Float,
    val longLogGain: Float,
    val portraitLogGain: Float,
)

internal data class RawSceneExposureIdeals(
    val shortTetMs: Float,
    val longTetMs: Float,
    val portraitTetMs: Float,
    val shortGain: Float,
    val longGain: Float,
    val portraitGain: Float,
)

/** State produced by MGC's Fast Moments process-AE-stats step (`ComputeAeResults(..., true)`). */
internal data class RawSceneFastMomentsAeStats(
    val processAeStatsExecuted: Boolean,
    val statsShotMinTetMs: Float,
    val statsShotMaxTetMs: Float,
    val anticipatedUnderexposure: Float,
    val safeUnderexposure: Float,
    val allowedUnderexposure: Float,
    val adjustedShotMinTetMs: Float,
    val fractionPixelsClippedAtBaseTet: Float,
)

/** Inputs to MGC's post-inference ComputeAeResults finalization. */
internal data class RawSceneExposureFinalization(
    val shotMinTetMs: Float,
    val shotMaxTetMs: Float,
    /** User-requested AE target offset. MGC applies it after ML inference, in stops. */
    val exposureCompensationEv: Float = 0f,
    val maxHdrRatio: Float? = null,
    val safeUnderexposureTetMs: Float? = null,
    val finalShortTetOverrideMs: Float? = null,
    val finalLongTetOverrideMs: Float? = null,
    val finalPortraitTetOverrideMs: Float? = null,
)

internal data class RawSceneExposureFusion(
    val idealShortTetMs: Float,
    val idealLongTetMs: Float,
    val idealPortraitTetMs: Float,
    val exposureCompensationGain: Float,
    val compensatedShortTetMs: Float,
    val compensatedLongTetMs: Float,
    val finalShortTetMs: Float,
    val finalLongTetMs: Float,
    val finalPortraitTetMs: Float,
    val shortIdealGain: Float,
    val longIdealGain: Float,
    val portraitIdealGain: Float,
    val finalShortGain: Float,
    val finalLongGain: Float,
    val finalPortraitGain: Float,
    val finalGain: Float,
    val hdrRatioBeforeLimit: Float,
    val finalHdrRatio: Float,
    val hdrRatioLimited: Boolean,
    val safeUnderexposureApplied: Boolean,
    val sourceClippedFraction: Float,
    val shortClippedFraction: Float,
    val longClippedFraction: Float,
    val portraitClippedFraction: Float,
    val finalClippedFraction: Float,
)


internal object RawSceneExposureDeviceLimits { const val MIN_TET_MS=0.04f }
internal object RawSceneExposureMath {
    const val MAX_POST_CAPTURE_GAIN = 26.5f
    const val MAX_OVERALL_GAIN = 102f
    const val HDR_RATIO_LIMIT_SHORT_POWER = 0.5f
    private const val MODEL_LINEAR_GAIN_EPSILON = 1e-6
    private const val HIGHLIGHT_CLIP_LEVEL = 1.0
    private const val HIGHLIGHT_PRESERVATION_RATIO_FLOOR = 24f
    fun resolveMgcShotRange(
        exposureTimeMs: Float,
        overallGain: Float,
        deviceMinTetMs: Float = RawSceneExposureDeviceLimits.MIN_TET_MS,
        maxPostCaptureGain: Float = MAX_POST_CAPTURE_GAIN,
        maxOverallGain: Float = MAX_OVERALL_GAIN,
    ): RawSceneExposureShotRange? {
        if (!exposureTimeMs.isFinite() || exposureTimeMs <= 0f ||
            !overallGain.isFinite() || overallGain <= 0f ||
            !deviceMinTetMs.isFinite() || deviceMinTetMs <= 0f ||
            !maxPostCaptureGain.isFinite() || maxPostCaptureGain < 1f ||
            !maxOverallGain.isFinite() || maxOverallGain < 1f
        ) {
            return null
        }
        val currentTetMs = exposureTimeMs * overallGain
        val maxPostCaptureTetMs = currentTetMs * maxPostCaptureGain
        val maxOverallTetMs = exposureTimeMs * maxOverallGain
        if (!currentTetMs.isFinite() || !maxPostCaptureTetMs.isFinite() ||
            !maxOverallTetMs.isFinite()
        ) {
            return null
        }
        val minTetMs = maxOf(currentTetMs, deviceMinTetMs)
        val limitedMaxTetMs = minOf(maxPostCaptureTetMs, maxOverallTetMs)
        val maxTetMs = maxOf(minTetMs, limitedMaxTetMs)
        val maxSource = if (maxPostCaptureTetMs <= maxOverallTetMs) {
            RawSceneExposureShotMaxSource.MAX_POST_CAPTURE_GAIN
        } else {
            RawSceneExposureShotMaxSource.MAX_OVERALL_GAIN
        }
        return RawSceneExposureShotRange(
            requestMinTetMs = deviceMinTetMs,
            minTetMs = minTetMs,
            maxTetMs = maxTetMs,
            maxPostCaptureTetMs = maxPostCaptureTetMs,
            maxOverallTetMs = maxOverallTetMs,
            maxSource = maxSource,
        )
    }

    fun modelLogGainToLinear(logGain: Float): Float? {
        if (!logGain.isFinite()) return null
        val gain = kotlin.math.exp(logGain.toDouble()) - MODEL_LINEAR_GAIN_EPSILON
        return gain.takeIf { it.isFinite() && it > 0.0 }?.toFloat()
    }

    fun resolveIdealExposure(
        currentTetMs: Float,
        branches: RawSceneExposureBranches,
    ): RawSceneExposureIdeals? {
        if (!currentTetMs.isFinite() || currentTetMs <= 0f) return null
        val shortGain = modelLogGainToLinear(branches.shortLogGain) ?: return null
        val longGain = modelLogGainToLinear(branches.longLogGain) ?: return null
        val portraitGain = modelLogGainToLinear(branches.portraitLogGain) ?: return null
        val shortTetMs = currentTetMs * shortGain
        val longTetMs = currentTetMs * longGain
        val portraitTetMs = currentTetMs * portraitGain
        if (!validPositiveTets(shortTetMs, longTetMs, portraitTetMs)) return null
        return RawSceneExposureIdeals(
            shortTetMs = shortTetMs,
            longTetMs = longTetMs,
            portraitTetMs = portraitTetMs,
            shortGain = shortGain,
            longGain = longGain,
            portraitGain = portraitGain,
        )
    }

    internal fun renderingGain27011(
        legacyGain: Float, requestedGain: Float, geometricSignal: Float,
        mergedSnr: Float?, rawPeak: Float, rgbPeak: Float,
        sensorEvidence: Boolean,
    ): Float {
        if (!sensorEvidence || mergedSnr == null || !mergedSnr.isFinite() || mergedSnr <= 0f ||
            !legacyGain.isFinite() || legacyGain <= 0f || !requestedGain.isFinite() ||
            requestedGain <= legacyGain || !geometricSignal.isFinite() || geometricSignal <= 0f ||
            !rawPeak.isFinite() || rawPeak <= 0f || !rgbPeak.isFinite() || rgbPeak <= 0f) return legacyGain
        // Retain the donor post-capture maximum and a 2% margin below the observed peak.
        val safeGain = minOf(requestedGain, MAX_POST_CAPTURE_GAIN, 0.98f / maxOf(rawPeak, rgbPeak))
        if (safeGain <= legacyGain) return legacyGain
        // The existing encoded reference toe ends around 0.12. Full relaxation is reserved
        // for the deep-underexposure deficit, gradually withdrawing by the low midtones.
        // These are signal-domain shoulders, not a scene HDR ratio or ISO threshold.
        val t = ((geometricSignal * legacyGain - 0.008f) / (0.055f - 0.008f)).coerceIn(0f, 1f)
        val darkness = 1f - t * t * (3f - 2f * t)
        // Conservative log-gain interpolation: a merged SNR near/below one receives little
        // additional amplification. Preserve the user's denoise controls; no hidden filter.
        val snr = mergedSnr.toDouble()
        val confidence = (snr * snr / (snr * snr + 4.0)).toFloat()
        val gain = legacyGain * Math.pow((safeGain / legacyGain).toDouble(),
            (darkness * confidence).toDouble()).toFloat()
        return gain.coerceIn(legacyGain, safeGain)
    }

    fun finalizeAeResults(
        frame: RawSceneLinearFrame,
        currentTetMs: Float,
        branches: RawSceneExposureBranches,
        finalization: RawSceneExposureFinalization,
    ): RawSceneExposureFusion? {
        if (!currentTetMs.isFinite() || currentTetMs <= 0f ||
            !validTetRange(finalization.shotMinTetMs, finalization.shotMaxTetMs) ||
            !finalization.exposureCompensationEv.isFinite()
        ) {
            return null
        }
        val ideals = resolveIdealExposure(currentTetMs, branches) ?: return null
        val shortIdealGain = ideals.shortGain
        val longIdealGain = ideals.longGain
        val portraitIdealGain = ideals.portraitGain
        val idealShortTetMs = ideals.shortTetMs
        val idealLongTetMs = ideals.longTetMs
        val idealPortraitTetMs = ideals.portraitTetMs
        // AeHelper::ComputeAeResults applies ShotParams::exposure_compensation after the ML
        // ideals are decoded. The current capture TET defines the re-exposure starting point;
        // this separate factor moves the desired output target and therefore is not already
        // represented by the shutter/ISO of an underexposed metering frame.
        val exposureCompensationGain = Math.pow(
            2.0,
            finalization.exposureCompensationEv.toDouble(),
        ).toFloat()
        if (!exposureCompensationGain.isFinite() || exposureCompensationGain <= 0f) return null
        val compensatedShortTetMs =
            minOf(idealShortTetMs, idealLongTetMs, idealPortraitTetMs) *
                exposureCompensationGain
        val compensatedLongTetMs = idealLongTetMs * exposureCompensationGain
        if (!validPositiveTets(compensatedShortTetMs, compensatedLongTetMs)) return null

        // MGC's AeResults finalizer treats every positive portrait TET as a frame-role constraint;
        // face presence never switches the displayed result from short to portrait.
        var finalShortTetMs = compensatedShortTetMs
            .coerceIn(finalization.shotMinTetMs, finalization.shotMaxTetMs)
        var finalLongTetMs = compensatedLongTetMs.coerceIn(
            finalization.shotMinTetMs,
            finalization.shotMaxTetMs,
        )

        val hdrRatioBeforeLimit = finalLongTetMs / finalShortTetMs
        var hdrRatioLimited = false
        finalization.maxHdrRatio
            ?.takeIf { it.isFinite() && it > 0f && hdrRatioBeforeLimit > it }
            ?.let { maxHdrRatio ->
                val reduction = hdrRatioBeforeLimit / maxHdrRatio
                // Split an excessive HDR ratio symmetrically in log-exposure space. Both short
                // and long therefore move by sqrt(reduction), preserving their geometric mean.
                val shortMigrationPower = HDR_RATIO_LIMIT_SHORT_POWER
                finalShortTetMs *= Math.pow(
                    reduction.toDouble(),
                    shortMigrationPower.toDouble(),
                ).toFloat()
                finalLongTetMs /= Math.pow(
                    reduction.toDouble(),
                    (1f - shortMigrationPower).toDouble(),
                ).toFloat()
                hdrRatioLimited = true
            }

        // MGC factorizes portrait with the same achieved/ideal ratio as long, rather than
        // independently clipping portrait. This preserves the learned portrait/long relationship
        // when the desired long TET lies outside the achievable shot range.
        var finalPortraitTetMs = (idealPortraitTetMs * (finalLongTetMs / idealLongTetMs))
            .coerceIn(finalization.shotMinTetMs, finalization.shotMaxTetMs)

        var safeUnderexposureApplied = false
        finalization.safeUnderexposureTetMs
            ?.takeIf { it.isFinite() && it > 0f }
            ?.let { safeUnderexposureTetMs ->
                // This is the original highlight-preservation floor. The effective HDR-ratio
                // limit is used as the denominator, with 24 as MGC's hard-coded lower bound.
                val preservedShortTetMs = maxOf(
                    safeUnderexposureTetMs,
                    finalLongTetMs / maxOf(
                        finalization.maxHdrRatio ?: 0f,
                        HIGHLIGHT_PRESERVATION_RATIO_FLOOR,
                    ),
                )
                if (preservedShortTetMs < finalShortTetMs) {
                    finalShortTetMs = preservedShortTetMs
                    safeUnderexposureApplied = true
                }
            }

        positiveOverride(finalization.finalShortTetOverrideMs)?.let { finalShortTetMs = it }
        positiveOverride(finalization.finalLongTetOverrideMs)?.let { finalLongTetMs = it }
        positiveOverride(finalization.finalPortraitTetOverrideMs)?.let {
            finalPortraitTetMs = it
        }

        // MGC repeats this invariant after every override; it never selects portrait as the
        // display baseline and never allows short to become longer than either companion role.
        finalShortTetMs = minOf(finalShortTetMs, finalLongTetMs, finalPortraitTetMs)
        if (!validPositiveTets(finalShortTetMs, finalLongTetMs, finalPortraitTetMs)) return null

        val finalShortGain = finalShortTetMs / currentTetMs
        val finalLongGain = finalLongTetMs / currentTetMs
        val finalPortraitGain = finalPortraitTetMs / currentTetMs
        if (!validPositiveTets(finalShortGain, finalLongGain, finalPortraitGain)) return null
        val finalGain = finalShortGain
        val sourceClippedFraction = clippedFraction(frame, 1f) ?: return null
        val shortClippedFraction = clippedFraction(frame, shortIdealGain) ?: return null
        val longClippedFraction = clippedFraction(frame, longIdealGain) ?: return null
        val portraitClippedFraction = clippedFraction(frame, portraitIdealGain) ?: return null
        val finalClippedFraction = clippedFraction(frame, finalGain) ?: return null
        return RawSceneExposureFusion(
            idealShortTetMs = idealShortTetMs,
            idealLongTetMs = idealLongTetMs,
            idealPortraitTetMs = idealPortraitTetMs,
            exposureCompensationGain = exposureCompensationGain,
            compensatedShortTetMs = compensatedShortTetMs,
            compensatedLongTetMs = compensatedLongTetMs,
            finalShortTetMs = finalShortTetMs,
            finalLongTetMs = finalLongTetMs,
            finalPortraitTetMs = finalPortraitTetMs,
            shortIdealGain = shortIdealGain,
            longIdealGain = longIdealGain,
            portraitIdealGain = portraitIdealGain,
            finalShortGain = finalShortGain,
            finalLongGain = finalLongGain,
            finalPortraitGain = finalPortraitGain,
            finalGain = finalGain,
            hdrRatioBeforeLimit = hdrRatioBeforeLimit,
            finalHdrRatio = finalLongTetMs / finalShortTetMs,
            hdrRatioLimited = hdrRatioLimited,
            safeUnderexposureApplied = safeUnderexposureApplied,
            sourceClippedFraction = sourceClippedFraction,
            shortClippedFraction = shortClippedFraction,
            longClippedFraction = longClippedFraction,
            portraitClippedFraction = portraitClippedFraction,
            finalClippedFraction = finalClippedFraction,
        )
    }

    internal fun clippedFraction(frame: RawSceneLinearFrame, gain: Float): Float? {
        val pixelCount = frame.width * frame.height
        if (frame.width <= 0 || frame.height <= 0 || frame.rgb.size != pixelCount * 3 ||
            !gain.isFinite() || gain <= 0f
        ) {
            return null
        }
        var clipped = 0
        for (pixel in 0 until pixelCount) {
            val offset = pixel * 3
            val red = frame.rgb[offset]
            val green = frame.rgb[offset + 1]
            val blue = frame.rgb[offset + 2]
            if (!red.isFinite() || !green.isFinite() || !blue.isFinite()) return null
            if (maxOf(red, green, blue, 0f) * gain >= HIGHLIGHT_CLIP_LEVEL) clipped++
        }
        return clipped.toFloat() / pixelCount.toFloat()
    }

    private fun validTetRange(minTetMs: Float, maxTetMs: Float): Boolean =
        minTetMs.isFinite() && maxTetMs.isFinite() && minTetMs > 0f && maxTetMs >= minTetMs

    private fun validPositive(value: Float): Boolean = value.isFinite() && value > 0f

    private fun validPositiveTets(vararg tets: Float): Boolean = tets.all(::validPositive)

    private fun validNonNegative(value: Float): Boolean = value.isFinite() && value >= 0f

    private fun positiveOverride(value: Float?): Float? =
        value?.takeIf { it.isFinite() && it > 0f }
}


internal object Tone {
    private val toneInput27001 = intArrayOf(0,4,8,13,26,38,51,64,77,89,102,115,128,140,153,166,179,191,204,217,230,242,250,255)
    private val toneOutput27001 = intArrayOf(0,2,4,7,13,20,27,35,44,52,61,71,81,91,104,118,133,147,164,182,201,223,237,250)

    internal fun photoToneLut27001(shadows: Float): IntArray {
        require(shadows.isFinite() && shadows in -1f..1f)
        var segment = 0
        return IntArray(256) { code ->
            while (segment < toneInput27001.lastIndex - 1 && code > toneInput27001[segment + 1]) segment++
            val t = (code - toneInput27001[segment]).toFloat() /
                (toneInput27001[segment + 1] - toneInput27001[segment])
            val y = (toneOutput27001[segment] + t * (toneOutput27001[segment + 1] - toneOutput27001[segment])) / 255f
            val toe = 1f - y
            val adjusted = y * (1f + 0.80f * shadows * toe * toe * toe)
            kotlin.math.round(adjusted * 255f).toInt().coerceIn(if (code == 0) 0 else 1, 255)
        }
    }

    // Preserve the original midtone/highlight response, but do not merge positive shadow
    // signals into zero or equal integer codes before the final JPEG raster. The revised toe
    // remains anchored at zero; only its first three knots change. The user Shadows control
    // retains the original signed response and remains independent of capture exposure.
    internal fun photoToneCurve27011(shadows: Float): FloatArray {
        require(shadows.isFinite() && shadows in -1f..1f)
        val output = FloatArray(toneOutput27001.size) { toneOutput27001[it].toFloat() }
        output[1] = 3.5f
        output[2] = 6f
        output[3] = 8.5f
        var segment = 0
        return FloatArray(256) { code ->
            while (segment < toneInput27001.lastIndex - 1 && code > toneInput27001[segment + 1]) segment++
            val t = (code - toneInput27001[segment]).toFloat() /
                (toneInput27001[segment + 1] - toneInput27001[segment])
            val y = (output[segment] + t * (output[segment + 1] - output[segment])) / 255f
            val toe = 1f - y
            (y * (1f + 0.80f * shadows * toe * toe * toe)).coerceIn(0f, 1f)
        }
    }

    // 27012: scene-independent shadow/midtone curve strength, with continuous protection
    // for weak measured signal and post-capture exposure rescue. No HDR-ratio threshold.
    // Missing/unreliable measurements retain the exact 27011 presentation.
    internal fun naturalToneStrength27012(mergedSnr: Float?, finalShortGain: Float?): Float {
        if (mergedSnr == null || finalShortGain == null || !mergedSnr.isFinite() ||
            !finalShortGain.isFinite() || mergedSnr <= 0f || finalShortGain <= 0f) return 0f
        fun shoulder(a: Float, b: Float, value: Float): Float {
            val t = ((value - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        return shoulder(8f, 32f, mergedSnr) * (1f - shoulder(2.5f, 4f, finalShortGain))
    }


}
fun main(args: Array<String>) {
 val legacy=102f/64f
 val shot=checkNotNull(RawSceneExposureMath.resolveMgcShotRange(70f,64f));check(shot.maxTetMs==7140f && shot.maxSource==RawSceneExposureShotMaxSource.MAX_OVERALL_GAIN)
 val ideal=20.241905f;val geo=0.003392837f;val snr=4.2522254f
 fun gain(signal:Float=geo,confidence:Float?=snr,rawPeak:Float=.02f,rgbPeak:Float=.04f,evidence:Boolean=true,request:Float=ideal)=RawSceneExposureMath.renderingGain27011(legacy,request,signal,confidence,rawPeak,rgbPeak,evidence)
 val corrected=gain();check(corrected in 8f..ideal);check(gain(.064f)==legacy);check(gain(rawPeak=.8f)==legacy);check(gain(confidence=null)==legacy);check(gain(confidence=Float.NaN)==legacy);check(gain(evidence=false)==legacy);check(gain(request=1f)==legacy)
 val b=RawSceneExposureBranches(kotlin.math.ln(30.218596f),kotlin.math.ln(ideal),kotlin.math.ln(31.843584f));val f=RawSceneLinearFrame(2,2,floatArrayOf(.003f,.004f,.002f,.005f,.008f,.003f,.02f,.04f,.01f,.001f,.002f,.003f),RawSceneAERawStats(1,1,2,2,FloatArray(4){.02f},true,floatArrayOf(0f,0f,1f,1f),0));val finalization=RawSceneExposureFinalization(shot.minTetMs,shot.maxTetMs,maxHdrRatio=9.8f)
 val old=checkNotNull(RawSceneExposureMath.finalizeAeResults(f,4480f,b,finalization));val revised=checkNotNull(RawSceneExposureMath.finalizeAeResults(f,4480f,b,finalization.copy(shotMaxTetMs=4480f*corrected)));check(old.finalGain==legacy && revised.finalGain>old.finalGain && revised.finalClippedFraction==0f && RawSceneExposureMath.clippedFraction(f,revised.finalLongGain)==0f)
 println("PASS actual Kotlin gain/finalizer: logged inputs with SYNTHETIC peak samples legacy=${old.finalGain} revised=${revised.finalGain}; not captured RAW replay")
 var count=0
 for (peak in listOf(.001f,.005f,.02f,.04f,.1f,.3f,.6f,.98f)) for (sig in listOf(.0001f,.001f,.0034f,.01f,.03f,.064f,.1f)) {var last=legacy;for (i in 0..100){val v=gain(sig,i*.1f,peak,peak);check(v.isFinite() && v>=legacy && v<=maxOf(legacy,minOf(ideal,.98f/peak)) && v+1e-5f>=last);last=v;count++}}
 println("PASS $count measured-SNR/headroom/darkness policy cases; missing sensor, invalid SNR, bright signal and saturated peak preserve legacy")
 val lines=mutableListOf<String>();for(sh in listOf(-1f,-.5f,0f,.5f,1f)){val y=Tone.photoToneCurve27011(sh);check(y.size==256 && y[0]==0f && y.all{it.isFinite()&&it in 0f..1f} && (1..255).all{y[it]>=y[it-1]});lines.add("new $sh "+y.joinToString(" "));lines.add("old $sh "+Tone.photoToneLut27001(sh).joinToString(" "))};java.io.File(args[0]).writeText(lines.joinToString("\n"));println("PASS actual 5 floating-point user Shadows LUTs and inherited legacy LUTs")
}
