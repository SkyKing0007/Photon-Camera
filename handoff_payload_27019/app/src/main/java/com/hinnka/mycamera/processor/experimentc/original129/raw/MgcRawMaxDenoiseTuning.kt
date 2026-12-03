package com.hinnka.mycamera.processor.experimentc.original129.raw

import com.hinnka.mycamera.processor.experimentc.original129.processor.PhotonSensorSizeGroup

/** Per-level adjustments to the interpolated FinishRaw binarypb tuning for observed RAWmax SNR. */
internal object MgcRawMaxDenoiseTuning {
    data class Scales(
        val lumaStrength: FloatArray,
        val chromaStrength: FloatArray,
        val lumaRevert: FloatArray,
    )

    private data class Point(val snr: Float, val scales: Scales)

    // Fine to coarse. Both merge modes use these factors with their own luma assets.
    // The SNR 5 point retains the knee of the shared chroma asset.
    private val points = listOf(
        Point(3.5f, Scales(
            lumaStrength = floatArrayOf(1.4162f, 1.4357f, 2.0043f, 2.3018f, 1.8671f),
            chromaStrength = floatArrayOf(2.38f, 2.24f, 2.12f, 1.8118f, 1.68f),
            lumaRevert = floatArrayOf(0.1633f, 0.34f, 0.7589f, 0.9682f, 1.0f),
        )),
        Point(5f, Scales(
            lumaStrength = floatArrayOf(1.1702f, 1.2216f, 2.0043f, 2.3018f, 1.8671f),
            chromaStrength = floatArrayOf(2.296f, 2.18f, 2.072f, 3.454f, 2.145f),
            lumaRevert = floatArrayOf(0.1633f, 0.34f, 0.7589f, 0.9682f, 1.0f),
        )),
        Point(6f, Scales(
            lumaStrength = floatArrayOf(1.0195f, 1.0959f, 2.0183f, 2.3459f, 1.9453f),
            chromaStrength = floatArrayOf(2.24f, 2.14f, 2.125f, 3.19f, 2.1421f),
            lumaRevert = floatArrayOf(0.1633f, 0.34f, 0.7288f, 0.9473f, 1.0f),
        )),
        Point(9f, Scales(
            lumaStrength = floatArrayOf(1.2986f, 1.4169f, 2.062f, 2.4895f, 2.2329f),
            chromaStrength = floatArrayOf(2.112f, 2.046f, 2.3833f, 2.64f, 2.3375f),
            lumaRevert = floatArrayOf(0.2613f, 0.45f, 0.7481f, 0.9493f, 1.0f),
        )),
        Point(12f, Scales(
            lumaStrength = floatArrayOf(1.2103f, 1.3072f, 1.9028f, 2.3692f, 2.3429f),
            chromaStrength = floatArrayOf(2.024f, 2.0396f, 2.3375f, 2.5208f, 2.3571f),
            lumaRevert = floatArrayOf(0.4654f, 0.71f, 0.939f, 1.0974f, 1.0f),
        )),
        Point(18f, Scales(
            lumaStrength = floatArrayOf(0.9598f, 1.0735f, 1.2888f, 1.7668f, 2.577f),
            chromaStrength = floatArrayOf(1.88f, 2.1905f, 2.2f, 2.7738f, 2.6545f),
            lumaRevert = floatArrayOf(0.5879f, 0.78f, 0.8603f, 0.9878f, 1.0f),
        )),
        Point(36f, Scales(
            lumaStrength = floatArrayOf(0.6528f, 0.8819f, 1.4894f, 1.3173f, 1.5772f),
            chromaStrength = floatArrayOf(1.36f, 1.6f, 1.5125f, 2.0625f, 2.1f),
            lumaRevert = floatArrayOf(0.6438f, 0.98f, 1.0f, 1.1057f, 1.0f),
        )),
    )

    fun atSnr(snr: Float): Scales {
        val clamped = snr.coerceIn(points.first().snr, points.last().snr)
        val upper = points.indexOfFirst { it.snr >= clamped }.coerceAtLeast(1)
        val low = points[upper - 1]
        val high = points[upper]
        val rate = (clamped - low.snr) / (high.snr - low.snr)
        fun mix(a: FloatArray, b: FloatArray) = FloatArray(a.size) { a[it] + (b[it] - a[it]) * rate }
        return Scales(
            mix(low.scales.lumaStrength, high.scales.lumaStrength),
            mix(low.scales.chromaStrength, high.scales.chromaStrength),
            mix(low.scales.lumaRevert, high.scales.lumaRevert),
        )
    }

    // bjzhou 946a887deb70e36b3d0fc2da9edbbc4759ea3417: currentApp RAWmax
    // absolute FinishRaw tuning, rather than multiplying the old binarypb rows.
    // Isolated to C OFF Photo; old atSnr() remains available for legacy owners.
    data class AbsoluteTuning(val strength: FloatArray, val revert: FloatArray, val outlier: FloatArray)
    private val detailSnr27015 = floatArrayOf(4f, 8f, 16f, 32f, 48f, 64f)
    private val sabreAbsolute27015 = listOf(
        AbsoluteTuning(floatArrayOf(0.25f, 0.6875f, 0.15625f, 0.515625f, 0.21875f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.5151604f, 0.18844785f, 0.19883858f, 0.19362228f, 0.28216326f)),
        AbsoluteTuning(floatArrayOf(0.24375f, 0.68125004f, 0.15f, 0.4625f, 0.1875f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.49399844f, 0.2109969f, 0.21139964f, 0.23744334f, 0.32031026f)),
        AbsoluteTuning(floatArrayOf(0.22708333f, 0.6645833f, 0.13333334f, 0.32083333f, 0.10416666f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.43756643f, 0.2711277f, 0.24489574f, 0.35429952f, 0.42203552f)),
        AbsoluteTuning(floatArrayOf(0.246875f, 0.33749998f, 0.10625f, 0.18568751f, 0.04375f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.4771388f, 0.42619732f, 0.33501172f, 0.34204027f, 0.22706357f)),
        AbsoluteTuning(floatArrayOf(0.303f, 0.125f, 0.09375f, 0.14281249f, 0.03125f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.52233106f, 0.50953346f, 0.38392365f, 0.2949154f, 0.063173875f)),
        AbsoluteTuning(floatArrayOf(0.303f, 0.125f, 0.09375f, 0.14281249f, 0.03125f), floatArrayOf(0.3125f, 0.3125f, 0.3125f, 0.3125f, 0.3125f), floatArrayOf(0.52233106f, 0.50953346f, 0.38392365f, 0.2949154f, 0.063173875f)),
    )
    private val chromaAbsolute27015 = listOf(
        AbsoluteTuning(floatArrayOf(0.625f, 0.625f, 0.625f, 0.21875f, 0.3125f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
        AbsoluteTuning(floatArrayOf(0.625f, 0.625f, 0.55f, 0.125f, 0.2125f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
        AbsoluteTuning(floatArrayOf(0.625f, 0.55f, 0.5f, 0.11f, 0.15f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
        AbsoluteTuning(floatArrayOf(0.625f, 0.5f, 0.5f, 0.1f, 0.125f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
        AbsoluteTuning(floatArrayOf(0.625f, 0.5f, 0.5f, 0.1f, 0.125f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
        AbsoluteTuning(floatArrayOf(0.625f, 0.5f, 0.5f, 0.1f, 0.125f), floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 5.0f, 5.0f, 4.0f, 4.0f)),
    )
    fun sabreAtSnr27015(snr: Float): AbsoluteTuning = interpolate27015(snr, sabreAbsolute27015)
    fun chromaAtSnr27015(snr: Float): AbsoluteTuning = interpolate27015(snr, chromaAbsolute27015)
    // c27fb432: absolute six-node LMv2 curves (not multipliers on the 27018 curve).
    private val lowSabre27019 = FloatArray(5) { 0.05f }
    private val sabreStrength27019 = listOf(
        lowSabre27019, floatArrayOf(0.54f, 0.44f, 0.46f, 0.78f, 0.61f),
        floatArrayOf(1.8466667f, 1.48f, 1.5533333f, 2.7266667f, 2.1033332f),
        floatArrayOf(1.03f, 0.83f, 0.87f, 1.51f, 1.17f), lowSabre27019, lowSabre27019,
    )
    private val highChroma27019 = floatArrayOf(5f, 2f, 2f, 0f, 0f)
    private val chromaStrength27019 = listOf(
        floatArrayOf(5f, 5f, 5f, 1.75f, 2.5f), floatArrayOf(5f, 3.2f, 3.2f, 0.7f, 1.1f),
        floatArrayOf(5f, 2f, 2f, 0.2f, 0.2f), highChroma27019, highChroma27019, highChroma27019,
    )
    private val sabreProfiles27019 = PhotonSensorSizeGroup.entries.associateWith { group ->
        sabreStrength27019.map { row -> AbsoluteTuning(FloatArray(5) { row[it] * group.lumaScale }, FloatArray(5), FloatArray(5)) }
    }
    private val chromaProfiles27019 = PhotonSensorSizeGroup.entries.associateWith { group ->
        chromaStrength27019.map { row -> AbsoluteTuning(FloatArray(5) { row[it] * if (it < 4) group.fineChromaScale else group.coarseChromaScale },
            FloatArray(5), floatArrayOf(0f, 5f, 5f, 4f, 4f)) }
    }
    fun sabreAtSnr27019(snr: Float, group: PhotonSensorSizeGroup): AbsoluteTuning = interpolate27015(snr, sabreProfiles27019.getValue(group))
    fun chromaAtSnr27019(snr: Float, group: PhotonSensorSizeGroup): AbsoluteTuning = interpolate27015(snr, chromaProfiles27019.getValue(group))

    private fun interpolate27015(snr: Float, rows: List<AbsoluteTuning>): AbsoluteTuning {
        val x = snr.takeIf { it.isFinite() && it >= 0f } ?: detailSnr27015.first()
        val upper = detailSnr27015.indexOfFirst { it > x }.let { if (it < 0) detailSnr27015.lastIndex else it }
        val lower = if (x >= detailSnr27015.last()) detailSnr27015.lastIndex else (upper - 1).coerceAtLeast(0)
        val t = if (lower == upper) 0f else (x - detailSnr27015[lower]) / (detailSnr27015[upper] - detailSnr27015[lower])
        val a = rows[lower]
        val b = rows[upper]
        fun mix(a: FloatArray, b: FloatArray) = FloatArray(a.size) { a[it] + (b[it] - a[it]) * t }
        return AbsoluteTuning(mix(a.strength, b.strength), mix(a.revert, b.revert), mix(a.outlier, b.outlier))
    }
}
