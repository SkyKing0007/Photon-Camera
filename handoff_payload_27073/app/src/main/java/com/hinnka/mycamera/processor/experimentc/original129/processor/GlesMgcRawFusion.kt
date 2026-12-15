package com.hinnka.mycamera.processor.experimentc.original129.processor

import android.graphics.Rect
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog

/**
 * Entry point for the non-AI MGC Spatial RAW pipeline recovered from
 * MGC 9.6.080 V24's libgcastartup.
 *
 * MGC selects a non-ultrashort base frame before SpatialMergeProcessor::Run. Photon preserves that
 * contract with MGC's RAW-content sharpness objective: reference candidacy and merge admission are
 * separate, so choosing a base never removes another normal frame from the stack. Valid long
 * bracketed frames enter regular SpatialMerge, while the single lowest-TET ultrashort frame enters
 * Bento's clipped-highlight path.
 */
internal class GlesMgcRawFusion(
    private val sourceWidth: Int,
    private val sourceHeight: Int,
    private val sourceBounds: Rect,
    private val cfaPattern: Int,
    private val blackLevel: FloatArray,
    private val whiteLevel: Int,
    private val whiteBalanceGains: FloatArray,
    private val cameraWhite: FloatArray,
    private val noiseProfileSelection: RawNoiseProfileSelection,
    private val lensShading: FloatArray?,
    private val lensShadingWidth: Int,
    private val lensShadingHeight: Int,
    private val outputMode: MgcSpatialOutputMode,
    private val mergeMethod: MgcMergeMethod,
    private val useCurrentGlContext: Boolean,
    private val exportGpuLinearRgbSource: Boolean,
    private val gpuLinearRgbStorage: GpuLinearRgbStorage,
    private val photo1291: Boolean = false,
    private val sensorSizeGroup27019: PhotonSensorSizeGroup? = null,
) {
    private val width = sourceBounds.width()
    private val height = sourceBounds.height()

    fun processFrames(frames: List<RawStackFrame>): RawStackResult? {
        if (frames.isEmpty()) return null
        if (cfaPattern !in 0..3) {
            PLog.e(
                TAG,
                "MGC Spatial ${outputMode.name} merge only supports the four 2x2 Bayer layouts; " +
                    "cfaPattern=$cfaPattern",
            )
            frames.forEach { it.image.close() }
            return null
        }
        val normalIndicesBeforeSelection = frames.indices.filter { index ->
            frames[index].role == RawBurstFrameRole.NORMAL
        }
        if (normalIndicesBeforeSelection.isEmpty()) {
            PLog.e(TAG, "MGC Spatial ${outputMode.name} merge has no NORMAL reference candidate")
            frames.forEach { it.image.close() }
            return null
        }
        val canReuseSpatialReferenceUpload =
            normalIndicesBeforeSelection.size == 1 &&
                mergeMethod != MgcMergeMethod.SABRE &&
                width >= 8 && height >= 8
        val baseFrameSelection = if (canReuseSpatialReferenceUpload) {
            GlesMgcRawBaseFrameSelection(
                referenceIndex = normalIndicesBeforeSelection.single(),
                candidateIndices = normalIndicesBeforeSelection.toIntArray(),
                prunedLatestIndex = null,
                measurements = emptyMap(),
            )
        } else {
            GlesMgcRawBaseFrameSelector(
                width = width,
                height = height,
                sourceBounds = sourceBounds,
                cfaPattern = cfaPattern,
                canonicalBlackLevel = blackLevel,
                whiteLevel = whiteLevel,
                noiseProfileSelection = noiseProfileSelection,
                useCurrentGlContext = useCurrentGlContext,
            ).select(
                frames = frames,
            )
        }
        if (baseFrameSelection == null) {
            PLog.e(TAG, "MGC Spatial ${outputMode.name} RAW-content base-frame selection failed")
            frames.forEach { it.image.close() }
            return null
        }
        val fastMomentsSubmission = baseFrameSelection.fastMomentsSubmission
        return try {
            processSelectedFrames(
                frames = frames,
                normalIndicesBeforeSelection = normalIndicesBeforeSelection,
                baseFrameSelection = baseFrameSelection,
                canReuseSpatialReferenceUpload = canReuseSpatialReferenceUpload,
            )?.let { result ->
                // Collected after the merge so the statistics never stall it.
                fastMomentsSubmission?.let { submission ->
                    result.copy(fastMomentsRawStats = submission.collect().takeUnless { result.auxShortCount27020 > 0 })
                } ?: result
            }
        } finally {
            fastMomentsSubmission?.release()
        }
    }

    private fun processSelectedFrames(
        frames: List<RawStackFrame>,
        normalIndicesBeforeSelection: List<Int>,
        baseFrameSelection: GlesMgcRawBaseFrameSelection,
        canReuseSpatialReferenceUpload: Boolean,
    ): RawStackResult? {
        val selectedBaseIndex = baseFrameSelection.referenceIndex
        // Only the HDR shutter snapshot route owns preliminary NORMAL donor admission.
        // Retain the protected anchor and all independently qualified auxiliary inputs.
        val snapshot=frames[selectedBaseIndex].shutterReference27061
        val admitted=baseFrameSelection.candidateIndices.toSet()
        val referenceFirstFrames=buildList(frames.size){
            add(frames[selectedBaseIndex])
            frames.indices.forEach { idx ->
                if(idx!=selectedBaseIndex){
                    if(snapshot && frames[idx].role==RawBurstFrameRole.NORMAL && idx !in admitted){
                        PLog.i(TAG,"IRIS_27066_NORMAL_DONOR_REJECT frame=${frames[idx].frameNumber} invalid_or_duplicate_timestamp_or_measured_severe_blur")
                        frames[idx].image.close()
                    }else if(snapshot && idx in baseFrameSelection.rejectedLongIndices27062){
                        PLog.i(TAG,"IRIS_27062_LONG_DONOR_REJECT frame=${frames[idx].frameNumber} measured_early_blur")
                        frames[idx].image.close()
                    }else add(frames[idx])
                }
            }
        }
        PLog.i(
            TAG,
            "MGC Spatial ${outputMode.name} baseFrame=" +
                "${frames[selectedBaseIndex].frameNumber} source=" +
                if(frames[selectedBaseIndex].shutterReference27061) {
                    "shutter_snapshot27061"
                } else if (normalIndicesBeforeSelection.size == 1) {
                    "single_normal"
                } else {
                    "gles_raw_sharpness"
                },
        )
        val fastMomentsRawStats = baseFrameSelection.fastMomentsRawStats
        if (mergeMethod == MgcMergeMethod.SABRE) {
            if (photo1291) Iris27024StageDump.current()?.selectedRaw27036(referenceFirstFrames, sourceBounds, whiteLevel)
            return GlesMgcRawSabreProcessor(
                width = width,
                height = height,
                sourceBounds = sourceBounds,
                cfaPattern = cfaPattern,
                blackLevel = blackLevel,
                whiteLevel = whiteLevel,
                whiteBalanceGains = whiteBalanceGains,
                noiseProfileSelection = noiseProfileSelection,
                lensShading = lensShading,
                lensShadingWidth = lensShadingWidth,
                lensShadingHeight = lensShadingHeight,
                useCurrentGlContext = useCurrentGlContext,
                exportGpuLinearRgbSource = exportGpuLinearRgbSource,
                gpuLinearRgbStorage = gpuLinearRgbStorage,
                photo1291 = photo1291,
                sensorSizeGroup27019 = sensorSizeGroup27019,
            ).processFrames(referenceFirstFrames)?.copy(
                fastMomentsRawStats = fastMomentsRawStats,
            )?.let { result ->
                if (result.auxShortCount27020 > 0) result.copy(fastMomentsRawStats = null) else result
            }
        }

        val baseIndex = referenceFirstFrames.indexOfFirst { it.role == RawBurstFrameRole.NORMAL }
        if (baseIndex < 0) {
            PLog.e(TAG, "MGC Spatial ${outputMode.name} merge has no non-ultrashort NORMAL base frame")
            referenceFirstFrames.forEach { it.image.close() }
            return null
        }
        val baseExposure = strictExposureProduct(referenceFirstFrames[baseIndex])
        val normalIndices = referenceFirstFrames.indices.filter { index ->
            referenceFirstFrames[index].role == RawBurstFrameRole.NORMAL
        }
        val longIndices = referenceFirstFrames.indices.filter { index ->
            val frame = referenceFirstFrames[index]
            frame.role == RawBurstFrameRole.SHADOW_LONG &&
                baseExposure != null &&
                strictExposureProduct(frame)?.let { it > baseExposure } == true
        }
        val taggedShortIndices = referenceFirstFrames.indices.filter { index ->
            referenceFirstFrames[index].role == RawBurstFrameRole.HIGHLIGHT_SHORT
        }
        val shortIndex = taggedShortIndices.singleOrNull()?.takeIf { index ->
            val shortExposure = strictExposureProduct(referenceFirstFrames[index])
                ?: return@takeIf false
            val comparisonIndices = normalIndices + longIndices
            comparisonIndices.all { otherIndex ->
                strictExposureProduct(referenceFirstFrames[otherIndex])
                    ?.let { shortExposure < it } == true
            }
        }

        val acceptedIndices = buildList {
            add(baseIndex)
            normalIndices.filterTo(this) { it != baseIndex }
            addAll(longIndices)
            shortIndex?.let(::add)
        }
        val acceptedIndexSet = acceptedIndices.toSet()
        val excludedIndices = referenceFirstFrames.indices.filterNot(acceptedIndexSet::contains)
        excludedIndices.forEach { referenceFirstFrames[it].image.close() }

        if (taggedShortIndices.isNotEmpty() && shortIndex == null) {
            PLog.w(
                TAG,
                "Bento disabled: expected exactly one HIGHLIGHT_SHORT frame whose TET is lower " +
                    "than every accepted merge frame; tagged=${taggedShortIndices.size}",
            )
        }
        val invalidLongCount = referenceFirstFrames.indices.count { index ->
            referenceFirstFrames[index].role == RawBurstFrameRole.SHADOW_LONG && index !in longIndices
        }
        if (invalidLongCount > 0) {
            PLog.w(
                TAG,
                "Excluded $invalidLongCount SHADOW_LONG frame(s): MGC bracketed normalization " +
                    "requires referenceTET/longTET < 1.0",
            )
        }
        val scheduledFrames = acceptedIndices.map(referenceFirstFrames::get)
        val shortRatio = shortIndex?.let { index ->
            val shortExposure = checkNotNull(strictExposureProduct(referenceFirstFrames[index]))
            checkNotNull(baseExposure) / shortExposure
        }
        PLog.i(
            TAG,
            "MGC Spatial ${outputMode.name} schedule " +
                "baseFrame=${referenceFirstFrames[baseIndex].frameNumber} " +
                "normal=${normalIndices.size} long=${longIndices.size} " +
                "ultrashort=${if (shortIndex != null) 1 else 0} " +
                "shortRatio=${shortRatio ?: "none"} excluded=${excludedIndices.size} " +
                "AI alignment=disabled",
        )
        return GlesMgcRawSpatialStacker(
            width = width,
            height = height,
            sourceBounds = sourceBounds,
            cfaPattern = cfaPattern,
            blackLevel = blackLevel,
            whiteLevel = whiteLevel,
            whiteBalanceGains = whiteBalanceGains,
            cameraWhite = cameraWhite,
            noiseProfileSelection = noiseProfileSelection,
            lensShading = lensShading,
            lensShadingWidth = lensShadingWidth,
            lensShadingHeight = lensShadingHeight,
            outputMode = outputMode,
            mergeMethod = mergeMethod,
            useCurrentGlContext = useCurrentGlContext,
            exportGpuLinearRgbSource = exportGpuLinearRgbSource,
            gpuLinearRgbStorage = gpuLinearRgbStorage,
            computeFastMomentsRawStats = canReuseSpatialReferenceUpload,
        ).processFrames(scheduledFrames).let { result ->
            fastMomentsRawStats?.let { stats ->
                result?.copy(fastMomentsRawStats = stats)
            } ?: result
        }
    }

    private fun strictExposureProduct(frame: RawStackFrame): Double? =
        frame.exposureProduct.takeIf { it.isFinite() && it > 0.0 }

    private companion object {
        const val TAG = "GlesMgcRawFusion"
    }
}
