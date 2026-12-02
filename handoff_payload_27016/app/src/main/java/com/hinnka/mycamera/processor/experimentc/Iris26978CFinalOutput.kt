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

    // 27013: empirically calibrated SDR luminance targets, NOT ArkCam settings.
    // Three registered pairs from 27012_hdrwindow.zip. Two wide-room pairs share a
    // validated target, while the shadow-dominant pair supplies a limited trial target.
    // Outside the measured histogram support, preserve the 27011 precision/color
    // base; do not extrapolate the fixed 27012 darkening to unknown scenes.
    internal data class TonePlan27013(val baseline: FloatArray, val target: FloatArray,
        val weight: Float, val wide: Float, val evidence: String,
        val hdrBalance27016: Float = 0f)
    private val toneX27013 = floatArrayOf(0.00000000f, 0.04500000f, 0.07500000f, 0.12500000f, 0.17500000f, 0.25000000f, 0.35000000f, 0.45000000f, 0.55000000f, 0.65000000f, 0.75000000f, 0.85000000f, 0.94000000f, 1.00000000f)
    private val toneWide27013 = floatArrayOf(0.00000000f, 0.04500000f, 0.05550000f, 0.08321616f, 0.14424576f, 0.20869714f, 0.27039091f, 0.32010743f, 0.40860356f, 0.56652569f, 0.70301609f, 0.75648852f, 0.94000000f, 1.00000000f)
    private val toneShadow27013 = floatArrayOf(0.00000000f, 0.04500000f, 0.07256637f, 0.19756637f, 0.28359310f, 0.33509321f, 0.40277687f, 0.46719077f, 0.57684953f, 0.64492576f, 0.85394744f, 0.89096629f, 0.94000000f, 1.00000000f)
    private fun smooth27013(a: Float, b: Float, v: Float): Float {
        val t = ((v-a)/(b-a)).coerceIn(0f,1f)
        return t*t*(3f-2f*t)
    }
    private fun support27013(lo: Float, hi: Float, v: Float): Float {
        val width = hi-lo
        return smooth27013(lo-width,lo,v)*(1f-smooth27013(hi,hi+width,v))
    }
    // This is the old 27012 reference prediction ONLY. It is never an additional
    // full-resolution rendering correction in the new output path.
    private fun priorTone27013(q: Float, strength: Float): Float {
        if (q <= .045f || q >= .94f) return q
        return q*(1f-strength*smooth27013(.045f,.20f,q)*
            (.19f*(1f-smooth27013(.23f,.62f,q))+.12f*(1f-smooth27013(.46f,.94f,q))))
    }
    private fun profile27013(q: Float, wide: Float): Float {
        var k=0
        while (k<toneX27013.lastIndex-1 && q>toneX27013[k+1]) k++
        val t=((q-toneX27013[k])/(toneX27013[k+1]-toneX27013[k])).coerceIn(0f,1f)
        val a=toneShadow27013[k]+t*(toneShadow27013[k+1]-toneShadow27013[k])
        val b=toneWide27013[k]+t*(toneWide27013[k+1]-toneWide27013[k])
        return a+(b-a)*wide
    }
    // Fold the existing neutral reference's continuous legacy curve, PCHIP and
    // small reference contrast term into a single source-domain target. The old
    // color path supplies only the relative chromaticity/luma calibration.
    private fun neutralReference27013(legacy: Float): Float {
        val q=legacy.toDouble().coerceIn(0.0,1.0)
        var k=0
        while (k<toneInput27002.lastIndex-1 && q>toneInput27002[k+1]) k++
        val h=toneInput27002[k+1]-toneInput27002[k]
        val t=(q-toneInput27002[k])/h
        val t2=t*t; val t3=t2*t
        val desired=(2*t3-3*t2+1)*toneOutput27002[k]+(t3-2*t2+t)*h*toneSlope27002[k]+
            (-2*t3+3*t2)*toneOutput27002[k+1]+(t3-t2)*h*toneSlope27002[k+1]
        val v=maxOf(q,desired.coerceIn(0.0,1.0))
        return (v+0.05*v*(1-v)*(0.5-v)).coerceIn(0.0,1.0).toFloat()
    }
    internal fun planTone27013(rgba: ByteArray?, strength: Float, legacy: FloatArray): TonePlan27013 {
        require(legacy.size==256 && legacy.all { it.isFinite() && it in 0f..1f })
        require(strength.isFinite() && strength in 0f..1f)
        val base=FloatArray(256) { neutralReference27013(legacy[it]) }
        fun fallback(reason: String)=TonePlan27013(base,base.copyOf(),0f,0f,reason)
        if (strength<=0f || rgba==null || rgba.size!=96*96*4) return fallback("27011_guard")
        val hist=IntArray(256)
        for (i in rgba.indices step 4) {
            val rr=(rgba[i].toInt() and 255)/255.0
            val gg=(rgba[i+1].toInt() and 255)/255.0
            val bb=(rgba[i+2].toInt() and 255)/255.0
            val y=encode27002(.2126*decode27002(rr)+.7152*decode27002(gg)+.0722*decode27002(bb))
            hist[kotlin.math.round(y*255).toInt().coerceIn(0,255)]++
        }
        fun percentile(f: Float): Float {
            val rank=(f*(96*96-1)).toInt(); var count=0
            for (k in hist.indices) { count+=hist[k]; if(count>rank) return k/255f }
            return 1f
        }
        val p10=percentile(.10f); val p50=percentile(.50f)
        val p90=percentile(.90f); val p95=percentile(.95f)
        val ratio=p50/maxOf(p10,1f/255f)
        // Bounds come from the 96x96 reference samples (including the unmatched
        // repeat): p10=.066-.092, p90=.525-.587, p95=.673-.706. Rounded outward
        // to the sample quantization; feather by the observed range, no hard mode cut.
        val confidence=support27013(.063f,.096f,p10)*support27013(.51f,.60f,p90)*
            support27013(.665f,.715f,p95)
        val wide=smooth27013(1.58f,2.65f,ratio)
        // Bright-tail plus a dark body distinguishes backlit interiors from low-key
        // scenes and isolated speculars. Preserve the previous reference profile elsewhere.
        // The same measured scene weight owns SDR balance and HDR highlight restraint.
        val brightFraction = hist.drop(153).sum().toFloat() / (96*96)
        val hdrBalance = strength * smooth27013(.48f,.66f,p95) *
            smooth27013(.32f,.50f,p95-p50) *
            (1f-smooth27013(.26f,.40f,p50)) * smooth27013(.005f,.03f,brightFraction)
        val weight=strength*confidence*(1f-hdrBalance)
        if(weight<=0f && hdrBalance<=0f) return fallback("outside_reference_support p10=$p10 p50=$p50 p90=$p90 p95=$p95")
        val target=FloatArray(256) { i ->
            val q=base[i]
            // Leave a full interpolation margin around the 27011 protected toe
            // and highlight threshold. Bound both ends of the calibrated curve
            // to positive slope; preserve continuous entry/exit at the anchors.
            if(q<=.060f || q>=.925f) q else {
                val calibrated=profile27013(priorTone27013(q,strength),wide)
                val lower=maxOf(.060f+.35f*(q-.060f),.925f-2.5f*(.925f-q))
                val upper=minOf(.060f+2.5f*(q-.060f),.925f-.35f*(.925f-q))
                (q+(calibrated.coerceIn(lower,upper)-q)*weight).coerceIn(0f,1f)
            }
        }
        // Convex combinations of the constrained monotone targets are monotone.
        // Fail safely for unexpected input, never introduce a flattened dark toe.
        if((1..255).any { target[it]<target[it-1] } || target.any { !it.isFinite() })
            return TonePlan27013(base,base.copyOf(),0f,wide,"nonmonotone_reference hdrBalance27016=$hdrBalance",hdrBalance)
        return TonePlan27013(base,target,weight,wide,"p10=$p10 p50=$p50 p90=$p90 p95=$p95 ratio=$ratio wide=$wide weight=$weight hdrBalance27016=$hdrBalance brightFraction=$brightFraction",hdrBalance)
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
