package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.graphics.Bitmap
import android.graphics.Rect

data class RawRenderPlan(
    val sceneNormalizationGain: Float,
    val sdrCurveLut: FloatArray? = null,
)

data class RawHdrRenderResult(
    val sdrBitmap: Bitmap,
    val hdrReferenceBitmap: Bitmap? = null,
    val rawInputWidth: Int = 0,
    val rawInputHeight: Int = 0,
    val outputSourceBounds: Rect? = null,
    val outputRotation: Int = 0,
    val effectiveDefaultCrop: Rect? = null,
    /** Private scene-linear carrier for final capture-only tone. The capture engine owns recycling. */
    val captureScene27032: Bitmap? = null,
    /** Exact renderer-selected scene exposure, independent of the SDR curve. */
    val captureSceneExposureGain27035: Float? = null,
)
