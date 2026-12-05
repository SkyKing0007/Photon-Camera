package com.hinnka.mycamera.processor.experimentc.original129.processor

import kotlin.math.sqrt

/** Capture-private, native-grid confidence from the existing Sabre support readback.
 * Coefficients stay in the RAW domain; only their dimensionless relative reliability
 * crosses into encoded-luma sharpening. Never infer support from requested frame count. */
class Iris27027SharpenSupport private constructor(
    val width: Int, val height: Int, val sourceWidth: Int, val sourceHeight: Int,
    private val reliability: FloatArray,
) {
    fun values(): FloatArray = reliability.copyOf()
    companion object {
        fun fromMeasured(width: Int, height: Int, sourceWidth: Int, sourceHeight: Int,
            read: FloatArray, shot: FloatArray, representativeRead: Float,
            representativeShot: Float): Iris27027SharpenSupport? {
            if (width <= 0 || height <= 0 || sourceWidth <= 0 || sourceHeight <= 0 ||
                read.size != width * height * 4 || shot.size != read.size ||
                !representativeRead.isFinite() || representativeRead < 0f ||
                !representativeShot.isFinite() || representativeShot < 0f) return null
            var valid = 0
            val values = FloatArray(width * height) { p ->
                val i = 4 * p
                val signal = read[i + 3]
                val n = shot[i + 3]
                val r = read[i + 1]
                val s = shot[i + 1]
                if (!signal.isFinite() || signal < 0f || !n.isFinite() || n < .999f ||
                    !r.isFinite() || r < 0f || !s.isFinite() || s < 0f) 0f
                else {
                    val local = r + s * signal
                    val representative = representativeRead + representativeShot * signal
                    if (!local.isFinite() || local <= 0f || !representative.isFinite() || representative <= 0f) 0f
                    else {
                        valid++
                        // Four actually supported frames are enough to remove the extra caution;
                        // above this never boost the existing reference-SNR curve.
                        minOf((n / 4f).coerceIn(0f, 1f), sqrt(representative / local).coerceIn(0f, 1f))
                    }
                }
            }
            if (valid < values.size * 3 / 4 || valid == 0) return null
            return Iris27027SharpenSupport(width, height, sourceWidth, sourceHeight, values)
        }
    }
}
