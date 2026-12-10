package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.hinnka.mycamera.processor.experimentc.original129.camera.AspectRatio
import com.hinnka.mycamera.processor.experimentc.original129.camera.RawBlackBorderCrop
import com.hinnka.mycamera.processor.experimentc.original129.preview.PortraitMaskSnapshot

/** Routes capture-time adaptive exposure into one complete, mutually exclusive processing path. */
internal object RawCaptureProfileCoordinator {
    suspend fun prepareCaptureProfile(
        renderer: RawDemosaicProcessor,
        context: Context,
        input: RawDngCaptureProfileInput,
        mode: RawAdaptiveExposureMode,
        aspectRatio: AspectRatio?,
        cropRegion: Rect?,
        rotation: Int,
        capturePreviewThumbnail: Bitmap?,
        capturePortraitMask: PortraitMaskSnapshot?,
        viewfinderMirroredHorizontally: Boolean,
        viewfinderPreviewToCaptureRotationDegrees: Int,
        statsBounds: Rect?,
        rawBlackPointCorrection: Float = 0f,
        rawWhitePointCorrection: Float = 0f,
        applyLensShadingCorrection: Boolean = true,
        rawBlackBorderCrop: RawBlackBorderCrop = RawBlackBorderCrop(),
        rawNoiseProfileId: String = RawNoiseProfileManager.DEFAULT_PROFILE_ID,
        maxHdrRatio: Float = RawSceneExposureMath.FAST_MOMENTS_MAX_HDR_RATIO,
        useLensSensitivity: Boolean = false,
        mergedRenderingSnr27011: Float? = null,
        adaptiveMetering27027: Iris27027AdaptiveMetering.Target? = null,
        deferHdrNetUpload27052: Boolean = false,
        googleLtm27054: Iris27054LtmSettings? = null,
    ): RawDngCaptureProfileResult? {
        val photonRequest = if (mode.usesPhotonHdr) {
            RawSceneExposureMatcher.createRequest(
                context = context,
                metadata = input.metadata,
                deviceLimits = input.sceneExposureDeviceLimits,
                portraitMask = capturePortraitMask,
                maxHdrRatio = maxHdrRatio,
                useLensSensitivity = useLensSensitivity,
                mergedRenderingSnr27011 = mergedRenderingSnr27011,
                adaptiveMetering27027 = adaptiveMetering27027,
            )
        } else {
            null
        }
        val legacyRequest = RawLegacyAutoExposureMatcher.createRequest(
            capturePreviewThumbnail = capturePreviewThumbnail,
            capturePortraitMask = capturePortraitMask,
            viewfinderMirroredHorizontally = viewfinderMirroredHorizontally,
            viewfinderPreviewToCaptureRotationDegrees =
                viewfinderPreviewToCaptureRotationDegrees,
            highlightClippingConstraint = if (mode == RawAdaptiveExposureMode.OFF) {
                RawLegacyHighlightClippingConstraint.HDR_PLUS_DISABLED
            } else {
                null
            },
        )
        return renderer.prepareCaptureProfile(
            context = context,
            input = input,
            aspectRatio = aspectRatio,
            cropRegion = cropRegion,
            rotation = rotation,
            sceneExposureRequest = photonRequest,
            legacyAutoExposureRequest = legacyRequest,
            generatePhotonPgtm = mode.usesPhotonHdr || mode.usesLegacyAutoExposure,
            statsBounds = statsBounds,
            rawBlackPointCorrection = rawBlackPointCorrection,
            rawWhitePointCorrection = rawWhitePointCorrection,
            applyLensShadingCorrection = applyLensShadingCorrection,
            rawBlackBorderCrop = rawBlackBorderCrop,
            rawNoiseProfileId = rawNoiseProfileId,
            deferHdrNetUpload27052 = deferHdrNetUpload27052,
            googleLtm27054 = googleLtm27054,
        )
    }
}
