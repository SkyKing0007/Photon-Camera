package com.hinnka.mycamera.processor.experimentc

import android.util.Size
import android.graphics.Rect
import kotlin.math.roundToInt
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawDigitalZoomResampling
import com.hinnka.mycamera.processor.experimentc.original129.camera.RawBlackBorderCrop
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import com.hinnka.mycamera.processor.experimentc.original129.raw.RawPhysicalCrop
import com.hinnka.mycamera.processor.experimentc.original129.utils.RawProcessor
import com.particlesdevs.photoncamera.processing.experimentc.Iris26975COutputGeometry

object Iris26977CPhysicalGeometry {
    class Frozen internal constructor(
        val geometry: Iris26975COutputGeometry, internal val physicalCrop: RawPhysicalCrop,
        internal val nativeOutputSize: Size?, internal val jpegCrop27003: Rect,
        val jpegGeometry27003: Iris26975COutputGeometry, internal val jpegNativeSize27003: Size?,
        val opticalInverted: Boolean,
    )
    @JvmStatic fun freeze(width: Int, height: Int, characteristics: CameraCharacteristics,
                         result: CaptureResult, rotation: Int): Frozen {
        return freezePhotoZoom27003(width,height,characteristics,result,rotation,1f,1f)
    }

    /** The existing hardware crop remains the RAW/DNG/merge owner. Only JPEG finishing uses
     * the remaining requested zoom; no second hardware crop and no smaller Sabre input.
     */
    @JvmStatic @JvmOverloads fun freezePhotoZoom27003(width: Int, height: Int, characteristics: CameraCharacteristics,
        result: CaptureResult, rotation: Int, localZoom: Float, residualZoom: Float, opticalInverted: Boolean = false): Frozen {
        require(localZoom.isFinite() && localZoom in 1f..30f && residualZoom.isFinite() && residualZoom in 1f..30f)
        val crop = RawProcessor.resolveCameraRawPhysicalCrop(width, height, characteristics, result)
        val nativeSize = RawDigitalZoomResampling.readPhysicalSize(
            RawDigitalZoomResampling.resolveCaptureProperties(
                RawDigitalZoomResampling.captureProperties(true), crop, RawBlackBorderCrop(),
            ),
        )
        val nativeWidth = nativeSize?.width ?: crop.width
        val nativeHeight = nativeSize?.height ?: crop.height
        val quarter = rotation == 90 || rotation == 270
        require(nativeWidth >= 16 && nativeHeight >= 16 && crop.width >= 16 && crop.height >= 16)
        val r = crop.sourceBounds
        val geometry = Iris26975COutputGeometry(width,height,r.left,r.top,r.right,r.bottom,rotation,
            if (quarter) nativeHeight else nativeWidth, if (quarter) nativeWidth else nativeHeight)
        val relative = if (residualZoom <= 1.0001f) crop.outputBounds else {
            // Target the full active physical grid / requested local zoom exactly once.
            // The HAL crop center stays authoritative; dimensions cannot exceed it.
            fun dimension(active: Int, current: Int): Int =
                ((active / localZoom.toDouble()).roundToInt() and -2).coerceIn(2,current)
            val w = dimension(crop.activeSourceBounds.width(),crop.width)
            val h = dimension(crop.activeSourceBounds.height(),crop.height)
            val left = ((crop.width-w)/2) and -2
            val top = ((crop.height-h)/2) and -2
            Rect(left,top,left+w,top+h)
        }
        val jpegGeometry = if (relative == crop.outputBounds) geometry else Iris26975COutputGeometry(
            width,height,r.left+relative.left,r.top+relative.top,r.left+relative.right,r.top+relative.bottom,
            rotation,geometry.outputWidth,geometry.outputHeight)
        android.util.Log.i("Iris27003CZoom", "local=$localZoom residual=$residualZoom hardware=$r jpeg=$relative native=${geometry.outputWidth}x${geometry.outputHeight}")
        return Frozen(geometry, crop, nativeSize, relative, jpegGeometry,
            if (jpegGeometry !== geometry) Size(nativeWidth,nativeHeight) else nativeSize, opticalInverted)
    }
}
