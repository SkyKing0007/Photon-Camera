package com.hinnka.mycamera.processor.experimentc.original129.raw

/** Narrow safeguards for the independent C Photo SDR rendering owner. */
internal object Iris27028SdrPolicy {
    // A viewfinder match can only be relaxed toward zero, never made positive.
    fun preserveSubjectExposure(matchEv: Float, budgetEv: Float): Float {
        if (!matchEv.isFinite() || !budgetEv.isFinite() || matchEv >= 0f || budgetEv <= 0f) return matchEv
        return minOf(0f, matchEv + budgetEv.coerceIn(0f, .45f))
    }

    /** gamma=1: table interpolation is g(x)=linear(g[i-1],g[i]). The output x*g(x)
     * has derivative g[i]+i*(g[i]-g[i-1]) at the right end of a falling interval.
     * The bound i/(i+1)*g[i-1] guarantees nonnegative slope throughout that interval.
     * Bilinear spatial blending preserves the inequality for a fixed RGB ray and position.
     * Start at N=0.5 (normalized table coordinate), keep preceding knots and already-safe
     * curves bit-identical, and never write to the original HDR map. Spatial variation and
     * later tone stages are distinct issues; this is not proof of the observed JPEG defect. */
    fun monotonicGainRows(gains: FloatArray, n: Int): FloatArray? {
        if (n < 3 || gains.isEmpty() || gains.size % n != 0 ||
            gains.any { !it.isFinite() || it <= 0f }) return null
        val first = maxOf(1, n / 2)
        var result: FloatArray? = null
        for (row in gains.indices step n) for (i in first until n) {
            val source = result ?: gains
            val previous = source[row + i - 1]
            val bound = (previous.toDouble()*i/(i+1.0)).toFloat()
            // Next representable float above the mathematical bound avoids FP32 round-down.
            val safe = if (bound > 0f) java.lang.Math.nextUp(bound) else bound
            if (source[row+i] < safe) {
                if (result == null) result = gains.copyOf()
                result[row+i] = minOf(previous,safe)
            }
        }
        return result
    }
}
