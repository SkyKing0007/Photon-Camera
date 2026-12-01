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

    // Android may tag an F16 sRGB raster as extended sRGB. Both have the same positive
    // in-range transfer and primaries; neither is linear extended sRGB or Display P3.
    internal fun isHighPrecisionEncodedSdr27011(source: Bitmap): Boolean =
        !source.isRecycled && source.config == Bitmap.Config.RGBA_F16 &&
            (source.colorSpace?.id == ColorSpace.get(ColorSpace.Named.SRGB).id ||
                source.colorSpace?.id == ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB).id)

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

    // 27002: exact seven-pair PCHIP preview transfer in linear-light Rec.709 luminance.
    // Preserve legacy signed Shadows, apply one gamut-limited common RGB gain, no color tuning.
    private val toneInput27002 = doubleArrayOf(0.0,0.025,0.05,0.10,0.15,0.20,0.30,0.40,0.50,0.60,0.70,0.80,0.90,0.95,1.0)
    private val toneOutput27002 = doubleArrayOf(0.0,0.03529411926865578,0.06765545904636383,0.1349755823612213,0.19531956315040588,0.25849008560180664,0.37837374210357666,0.49663978815078735,0.6053968667984009,0.701880156993866,0.7922705411911011,0.8754631876945496,0.9493629336357117,0.9764705300331116,1.0)
    private val toneSlope27002 = doubleArrayOf(1.4704203605651858,1.3505665345056095,1.3170384396570447,1.272828962078989,1.234498198426148,1.2338722104732869,1.1906935753766288,1.133124186233352,1.022531857559813,0.9333750939208901,0.8664228582110888,0.7827133249556245,0.6149538074979168,0.5038422808450691,0.4348081350326527)
    private fun decode27002(x: Double): Double = if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    private fun encode27002(x: Double): Double = if (x <= 0.0031308) 12.92 * x else 1.055 * Math.pow(x, 1.0 / 2.4) - 0.055
    private val decodeTable27002 by lazy { DoubleArray(256) { decode27002(it / 255.0) } }
    private val encodeTable27002 by lazy { IntArray(65537) { kotlin.math.round(encode27002(it / 65536.0) * 255).toInt().coerceIn(0,255) } }
    private val desiredTable27002 by lazy {
        var segment = 0
        DoubleArray(65537) { i ->
            val q = encode27002(i / 65536.0).coerceIn(0.0,1.0)
            while (segment < toneInput27002.lastIndex - 1 && q > toneInput27002[segment+1]) segment++
            val h = toneInput27002[segment+1] - toneInput27002[segment]
            val t = (q - toneInput27002[segment]) / h
            val t2 = t*t
            val t3 = t2*t
            val y = (2*t3-3*t2+1)*toneOutput27002[segment] + (t3-2*t2+t)*h*toneSlope27002[segment] +
                (-2*t3+3*t2)*toneOutput27002[segment+1] + (t3-t2)*h*toneSlope27002[segment+1]
            decode27002(y.coerceIn(0.0,1.0))
        }
    }
    internal fun photoTonePixel27002(legacyTone: Int): Int {
        val d = decodeTable27002
        val e = encodeTable27002
        val desired = desiredTable27002
        val r = d[(legacyTone ushr 16) and 255]
        val g = d[(legacyTone ushr 8) and 255]
        val b = d[legacyTone and 255]
        val peak = maxOf(r,g,b)
        if (peak == 0.0) return legacyTone
        val l = 0.2126*r + 0.7152*g + 0.0722*b
        val pos = l*65536
        val lo = pos.toInt().coerceIn(0,65535)
        val target = desired[lo] + (pos-lo)*(desired[lo+1]-desired[lo])
        val gain = minOf(target/l,1.0/peak).coerceAtLeast(1.0)
        fun adjusted(channel: Double): Int = e[kotlin.math.round(channel*gain*65536).toInt().coerceIn(0,65536)]
        return (legacyTone and -0x1000000) or (adjusted(r) shl 16) or (adjusted(g) shl 8) or adjusted(b)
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
