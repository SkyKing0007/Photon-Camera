package com.hinnka.mycamera.processor.experimentc

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Rect
import com.hinnka.mycamera.processor.experimentc.original129.hdr.RawGainmapMath
import com.hinnka.mycamera.processor.experimentc.original129.hdr.LuminanceGainMap
import com.hinnka.mycamera.processor.experimentc.original129.hdr.LuminanceGainMapEncoding

/** Neutral output boundary only. Donor no-look render clamps RGB to [0,1] in RGBA8.
 * Extended encoded sRGB has the same in-range transfer and primaries as sRGB.
 * Draw through Android's color-managed Canvas into an explicitly bounded sRGB
 * destination; never relabel the source or modify the linear HDR reference.
 */
internal object Iris26978CFinalOutput {
    fun prepareSdr(source: Bitmap): Bitmap {
        require(!source.isRecycled && source.width > 0 && source.height > 0)
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        val extended = ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB)
        require(source.colorSpace?.id == srgb.id || source.colorSpace?.id == extended.id) {
            "C donor returned unexpected SDR color space: ${source.colorSpace}"
        }
        if (source.config == Bitmap.Config.ARGB_8888 && source.colorSpace?.isSrgb == true) return source
        val target = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888, false, srgb)
        try {
            // Explicit source/destination rectangles: no density scaling or geometry change.
            val bounds = Rect(0, 0, source.width, source.height)
            Canvas(target).drawBitmap(source, bounds, bounds, null)
            check(target.colorSpace?.isSrgb == true && target.config == Bitmap.Config.ARGB_8888)
            return target
        } catch (failure: Throwable) {
            target.recycle()
            throw failure
        }
    }

    // One common monotonic encoded-sRGB transfer, measured from five 27000/Lightroom pairs.
    // No saturation, WB, denoise, spatial filtering, or channel-specific color tuning.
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

    fun recalibratePhoto27001(source: Bitmap, shadows: Float): Bitmap {
        require(!source.isRecycled && source.config == Bitmap.Config.ARGB_8888 && source.colorSpace?.isSrgb == true)
        val table = photoToneLut27001(shadows)
        val target = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888, false,
            ColorSpace.get(ColorSpace.Named.SRGB))
        try {
            // Bounded row working memory; source raster retained only through gain generation.
            val rows = 32.coerceAtMost(source.height)
            val pixels = IntArray(source.width * rows)
            var y = 0
            while (y < source.height) {
                val count = rows.coerceAtMost(source.height - y)
                source.getPixels(pixels, 0, source.width, 0, y, source.width, count)
                for (i in 0 until source.width * count) {
                    val v = pixels[i]
                    pixels[i] = (v and -0x1000000) or (table[(v ushr 16) and 255] shl 16) or
                        (table[(v ushr 8) and 255] shl 8) or table[v and 255]
                }
                target.setPixels(pixels, 0, source.width, 0, y, source.width, count)
                y += count
            }
            return target
        } catch (failure: Throwable) {
            target.recycle()
            throw failure
        }
    }

    fun validateHdrPair(sdr: Bitmap, hdr: Bitmap) {
        require(!sdr.isRecycled && !hdr.isRecycled && sdr.width > 0 && sdr.height > 0)
        require(sdr.config == Bitmap.Config.ARGB_8888 && sdr.colorSpace?.isSrgb == true)
        require(hdr.config == Bitmap.Config.RGBA_F16 && hdr.colorSpace?.id ==
            ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB).id) {
            "C donor HDR reference must remain linear extended sRGB RGBA_F16"
        }
        require(sdr.width == hdr.width && sdr.height == hdr.height) { "C SDR/HDR geometry mismatch" }
    }

    fun validateSidecar(sdr: Bitmap, sidecar: LuminanceGainMap) {
        val d = RawGainmapMath.DOWNSAMPLE
        val b = sidecar.bitmap
        require(!b.isRecycled && sidecar.encoding == LuminanceGainMapEncoding.LINEAR_RATIO &&
            b.config == Bitmap.Config.RGBA_F16 && b.colorSpace?.id ==
            ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB).id &&
            b.width == (sdr.width + d - 1) / d && b.height == (sdr.height + d - 1) / d) {
            "C donor RAW gainmap luminance sidecar contract failed"
        }
    }
}
