package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import com.hinnka.mycamera.processor.experimentc.original129.preview.PortraitMaskSnapshot
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog

/**
 * Capture-side Photon HDR ratio estimator.
 *
 * Despite the historical class name, this path no longer compares a viewfinder thumbnail with a
 * rendered RAW preview. The renderer supplies one colorized, scene-linear 64 x 64 image from the
 * selected base RAW before fusion. A device-independent scene model predicts the final long/short
 * TET ratio from the full spatial image and its physical scene-brightness coordinate. This path is
 * Fast Moments mode 2 and never produces or changes BaselineExposure.
 */
internal object RawSceneExposureMatcher {
    private const val TAG = "RawSceneExposureMatcher"

    internal fun createRequest(
        context: Context,
        metadata: RawMetadata,
        deviceLimits: RawSceneExposureDeviceLimits? = null,
        portraitMask: PortraitMaskSnapshot? = null,
        maxHdrRatio: Float = RawSceneExposureMath.FAST_MOMENTS_MAX_HDR_RATIO,
        useLensSensitivity: Boolean = false,
        mergedRenderingSnr27011: Float? = null,
        calibrateSourceBaseline27015: Boolean = useLensSensitivity,
        adaptiveMetering27027: Iris27027AdaptiveMetering.Target? = null,
    ): RawSceneExposureRequest {
        val faceMeteringMask = portraitMask?.let(RawSceneExposureMath::prepareFaceMeteringMask)
        return object : RawSceneExposureRequest {
            override val useLensSensitivity: Boolean = useLensSensitivity
            override val calibrateSourceBaseline27015: Boolean = calibrateSourceBaseline27015
            override fun solve(frame: RawSceneLinearFrame): RawSceneExposureResult? {
                val result = RawSceneExposureEstimator.estimate(
                    context = context.applicationContext,
                    frame = frame,
                    metadata = metadata,
                    deviceLimits = deviceLimits,
                    faceMask = faceMeteringMask,
                    configuredMaxHdrRatio = maxHdrRatio,
                    useLensSensitivity = useLensSensitivity,
                    mergedRenderingSnr27011 = mergedRenderingSnr27011,
                    calibrateSourceBaseline27015 = calibrateSourceBaseline27015,
                    adaptiveMetering27027 = adaptiveMetering27027,
                )
                if (result == null) {
                    PLog.w(TAG, "RAW scene exposure unavailable; MGC AE result omitted")
                }
                return result?.let { estimate ->
                    RawSceneExposureResult(
                        hdrRatio = estimate.hdrRatio,
                        finalShortTetMs = estimate.finalShortTetMs,
                        finalLongTetMs = estimate.finalLongTetMs,
                        finalShortGain = estimate.finalShortGain,
                        safeUnderexposure = estimate.safeUnderexposure,
                        fractionPixelsClippedAtFinalShortTet =
                            estimate.fractionPixelsClippedAtFinalShortTet,
                        summaryText = estimate.summaryText,
                        subjectRecoveryEv27028 = estimate.subjectRecoveryEv27028,
                    )
                }
            }
        }
    }
}

internal fun interface RawSceneExposureRequest {
    val useLensSensitivity: Boolean get() = false
    val calibrateSourceBaseline27015: Boolean get() = false
    fun solve(frame: RawSceneLinearFrame): RawSceneExposureResult?
}

internal data class RawSceneExposureResult(
    val hdrRatio: Float,
    val finalShortTetMs: Float,
    val finalLongTetMs: Float,
    val finalShortGain: Float,
    val safeUnderexposure: Float,
    val fractionPixelsClippedAtFinalShortTet: Float,
    val summaryText: String? = null,
    val subjectRecoveryEv27028: Float = 0f,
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
        require(summaryText == null || summaryText.isNotBlank())
    }
}
