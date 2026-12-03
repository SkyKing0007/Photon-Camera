package com.hinnka.mycamera.processor.experimentc.original129.raw

import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSharpenCurve
import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSharpenTuning
import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSensorSizeGroup

/** Converts Photon's named controls to the original Halide [point, frequency, coordinate] ABI. */
internal object MgcSharpenCurveBuilder {
    data class Selection(
        val points: FloatArray,
        val lowerSnr: Float,
        val upperSnr: Float,
        val interpolation: Float,
    ) {
        val mainGains: List<Float>
            get() = if (points.size == 30) (0..2).map { points[17 + 5 * it] / points[2 + 5 * it] }
            else listOf(1f + points[3 * 14], 1f + points[3 * 14 + 1], points[54 + 27] / points[54 + 12])
    }

    fun build(snr: Float, tuning: PhotonSharpenTuning, curveStrength: Float = 1f): Selection {
        require(curveStrength.isFinite() && curveStrength in 0f..2f)
        require(snr.isFinite() && snr >= 0f)
        if (tuning.adaptiveMaster27007) return buildPhoto27015(snr, tuning, curveStrength)
        val nodes = tuning.nodes
        // Revalidate the list at the boundary: callers may have supplied a mutable List.
        require(nodes.isNotEmpty() && nodes.zipWithNext().all { (a, b) -> a.snr < b.snr })
        val upperIndex = nodes.indexOfFirst { it.snr >= snr }
            .let { if (it < 0) nodes.lastIndex else it }
        val lowerIndex = if (snr >= nodes.last().snr) nodes.lastIndex
            else (upperIndex - 1).coerceAtLeast(0)
        val lower = nodes[lowerIndex]
        val upper = nodes[upperIndex]
        val t = if (lowerIndex == upperIndex) 0f else (snr - lower.snr) / (upper.snr - lower.snr)
        val result = FloatArray(30)
        for (band in 0..2) {
            val a = points(lower[band])
            val b = points(upper[band])
            val amount = tuning.amount[band] * curveStrength
            for (point in 0..4) {
                // Interpolate actual x/y points, never gains or an amount-scaled SNR fraction.
                val x = a[point] * (1f - t) + b[point] * t
                val y = a[point + 5] * (1f - t) + b[point + 5] * t
                val nativeAdjusted = when (amount) {
                    0f -> x
                    1f -> y // Preserve the original default's Float rounding.
                    else -> x + amount * (y - x)
                }
                val contrast = tuning.contrast27003
                // Scale departure from identity only at low/main knots; never replace adaptive SNR.
                // Preserve high tail slope; frequency=0 remains identity and high softening is bounded.
                val adjusted = when {
                    point == 1 && contrast.low != 1f -> x + contrast.low * (nativeAdjusted - x)
                    point == 2 && contrast.main != 1f -> x + contrast.main * (nativeAdjusted - x)
                    point >= 3 && contrast.high != 1f -> {
                        val highX = a[3] * (1f-t) + b[3] * t
                        (nativeAdjusted - highX * (1f-contrast.high) * amount.coerceAtMost(1f)).coerceAtLeast(0f)
                    }
                    else -> nativeAdjusted
                }
                require(x.isFinite() && adjusted.isFinite() && adjusted >= 0f) {
                    "Invalid sharpen response at band=$band point=$point amount=$amount"
                }
                result[point + 5 * band] = x
                result[point + 5 * band + 15] = adjusted
                require(point == 0 || x > result[point - 1 + 5 * band]) {
                    "Sharpen input knots collapsed at band=$band point=$point"
                }
            }
        }
        return Selection(result, lower.snr, upper.snr, t)
    }

    // bjzhou 946a887, absolute input contrast knots and signed output-input deltas.
    internal val contrastKnots27015 = floatArrayOf(
        0f, .0001f, .0002f, .0005f, .001f, .0015f, .00433333f, .008f,
        .0088f, .01f, .014f, .02f, .024f, .03f, 1f, 1.405f, 2f, 3f,
    )
    private val snrKnots27015 = floatArrayOf(4f, 8f, 16f, 32f, 48f, 64f)
    private val low0 = floatArrayOf(
        0f, .00001289062f, .00002578124f, .00006445312f, .00012890623f, .00019335929f, .00055859314f,
        .003525266f, .0041725393f, .00514345f, .00837982f, .013234373f, .014781248f, .017101558f,
        .017101558f, .017101558f, .017101558f, .017101558f,
    )
    private val low1 = floatArrayOf(
        0f, .00001289062f, .00002578124f, .00006445312f, .00012890623f, .00019335936f, .0013614494f,
        .0028730987f, .0032029126f, .0036976333f, .0053467047f, .00782031f, .009367186f, .011687499f,
        .011687499f, .011687499f, .011687499f, .011687499f,
    )
    private val mid0 = floatArrayOf(
        0f, .000012890626f, .000025781252f, .00006445314f, .00012890628f, .0005144942f, .0026994897f,
        .0055271373f, .0061440784f, .007069489f, .010154193f, .014781248f, .016328124f, .018648433f,
        .018648433f, .018648433f, .018648433f, .018648433f,
    )
    private val mid1 = floatArrayOf(
        0f, .000012890626f, .000025781252f, .00006445314f, .0003029848f, .00054151635f, .0018931939f,
        .0036424284f, .0040240786f, .004596554f, .006504807f, .0093671875f, .010914061f, .013234373f,
        .013234373f, .013234373f, .013234373f, .013234373f,
    )
    private val high0 = floatArrayOf(
        0f, .00035234375f, .0007046875f, .0017617188f, .0035234375f, .0052851564f, .015268218f,
        .0281875f, .03100625f, .035234373f, .04932813f, .070468746f, .07201563f, .07433594f,
        .07433594f, .07433594f, .07433594f, .07433594f,
    )
    private val high1 = floatArrayOf(
        0f, -.000030507812f, -.000062958934f, -.00016031231f, -.00032256794f, -.00048482354f, -.0014042708f,
        -.0025941466f, -.0028537554f, -.0032431688f, -.004541214f, -.006488281f, -.004941406f, -.002621094f,
        -.002621094f, -.002621094f, -.002621094f, -.002621094f,
    )
    private val donorBands27015 = listOf(low0 to low1, mid0 to mid1, high0 to high1,
        high0 to high1, high0 to high1, high0 to high1)

    private data class Point27019(val lowInput: Float, val mainGain: Float)
    private fun donorBand27019(snr: Float, group: PhotonSensorSizeGroup, middle: Boolean): FloatArray {
        val points = if (middle) listOf(Point27019(0.002f, 1.8f), Point27019(0.0005f, 2.1f),
            Point27019(0.0001f, group.middleBandHighSnrMainGain)) else listOf(Point27019(0.006f, 2.5f),
            Point27019(0.001f, 2.8f), Point27019(0f, 4f))
        val lower = if (snr <= 8f) points[0] else points[1]
        val upper = if (snr <= 8f) points[1] else points[2]
        val fraction = if (snr <= 8f) (snr - 2f) / 6f else ((snr - 8f) / 8f).coerceAtMost(1f)
        fun mix(a: Float, b: Float, t: Float): Float = a * (1f - t) + b * t
        val lowerGain = lower.mainGain * group.sharpenMainGainScale
        val upperGain = upper.mainGain * group.sharpenMainGainScale
        val lowInput = mix(lower.lowInput, upper.lowInput, fraction)
        val lowOutput = mix(lower.lowInput * (2f * lowerGain).coerceAtMost(5f), upper.lowInput * (2f * upperGain).coerceAtMost(5f), fraction)
        val mainInput = 0.02f
        val highInput = 0.03f
        val mainOutput = mix(lowerGain * mainInput, upperGain * mainInput, fraction)
        val highOutput = mainOutput - mainInput + highInput * 5f
        return FloatArray(contrastKnots27015.size) { i ->
            val input = contrastKnots27015[i]
            val delta = when {
                input <= 0f -> 0f
                input < lowInput -> lowOutput * (input / lowInput) - input
                input < mainInput -> mix(lowOutput, mainOutput, (input - lowInput) / (mainInput - lowInput)) - input
                input < highInput -> mix(mainOutput, highOutput, (input - mainInput) / (highInput - mainInput)) - input
                else -> highOutput - highInput
            }
            group.sharpenContrastAmount * delta
        }
    }
    private val donorProfiles27019 = PhotonSensorSizeGroup.entries.associateWith { group ->
        snrKnots27015.map { snr -> donorBand27019(snr, group, false) to donorBand27019(snr, group, true) }
    }

    private fun buildPhoto27015(snr: Float, tuning: PhotonSharpenTuning, strength: Float): Selection {
        val upper = snrKnots27015.indexOfFirst { it >= snr }.let { if (it < 0) snrKnots27015.lastIndex else it }
        val lower = if (snr >= snrKnots27015.last()) snrKnots27015.lastIndex else (upper - 1).coerceAtLeast(0)
        val t = if (lower == upper) 0f else ((snr - snrKnots27015[lower]) / (snrKnots27015[upper] - snrKnots27015[lower])).coerceIn(0f, 1f)
        val donorBands = tuning.sensorSizeGroup27019?.let { donorProfiles27019.getValue(it) } ?: donorBands27015
        val a = donorBands[lower]; val b = donorBands[upper]
        // Retain the third existing Iris frequency control, which has no nonzero donor delta.
        // Keep the legacy third-band curve exactly, separately from the new two-band response.
        val legacy = build(snr, tuning.copy(adaptiveMaster27007 = false), strength).points
        val result = FloatArray(contrastKnots27015.size * 3 + legacy.size)
        val contrast = tuning.contrast27003
        for (i in contrastKnots27015.indices) {
            val x = contrastKnots27015[i]
            // Low/main controls map to the donor's low (0.008) and main (0.02) response knots.
            val mainWeight = ((x - .008f) / (.02f - .008f)).coerceIn(0f, 1f)
            val contrastScale = contrast.low * (1f - mainWeight) + contrast.main * mainWeight
            // Retain high-contrast softening as an independent control with a unit-slope tail.
            val highWeight = ((x - .02f) / (.03f - .02f)).coerceIn(0f, 1f)
            for (band in 0..1) {
                val da = if (band == 0) a.first[i] else a.second[i]
                val db = if (band == 0) b.first[i] else b.second[i]
                val amount = tuning.amount[band] * strength
                val delta = (da * (1f - t) + db * t) * amount * contrastScale
                val highSoftening = (1f - contrast.high) * minOf(x, .03f) * highWeight * amount.coerceAtMost(1f)
                result[3 * i + band] = (delta - highSoftening).coerceAtLeast(-x)
            }
        }
        legacy.copyInto(result, contrastKnots27015.size * 3)
        return Selection(result, snrKnots27015[lower], snrKnots27015[upper], t)
    }

    private fun points(curve: PhotonSharpenCurve): FloatArray = with(curve) {
        floatArrayOf(
            0f, lowContrastInput, mainContrastInput, highContrastInput, highContrastInput + tailSpan,
            0f, lowContrastInput * lowContrastGain, mainContrastInput * mainContrastGain,
            highContrastInput * highContrastGain, highContrastInput * highContrastGain + tailSpan,
        )
    }
}
