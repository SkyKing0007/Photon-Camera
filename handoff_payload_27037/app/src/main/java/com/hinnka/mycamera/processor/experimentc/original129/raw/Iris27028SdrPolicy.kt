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

    // A scene-referred, capture-private curve. The measured old output is only used
    // to locate highlight pressure, never as a substitute for original scene color.
    internal data class CaptureHighlight27032(val x: FloatArray, val y: FloatArray, val slopes: FloatArray)

    internal fun planCaptureHighlight27032(samples: FloatArray, report27037: ((String)->Unit)? = null): CaptureHighlight27032? {
        fun reject27037(reason:String):CaptureHighlight27032? { report27037?.invoke(reason);return null }
        if (samples.size < 64 || samples.size % 4 != 0) return reject27037("invalid probe geometry")
        val bright = ArrayList<Float>()
        var valid = 0
        for (i in samples.indices step 4) {
            val x = samples[i]; val code = samples[i+1]; val peak = samples[i+2]; val fallback = samples[i+3]
            if (!x.isFinite() || !code.isFinite() || !peak.isFinite() || x <= 0f || code !in 0f..1f || peak !in 0f..1f) continue
            valid++
            // Unrecoverable plateaus are not evidence of recoverable scene contrast.
            if (fallback.isFinite() && fallback < .95f && (code >= .90f || (code >= .76f && peak >= .985f))) bright.add(x)
        }
        if (valid < 16 || bright.size < 12) return reject27037("insufficient valid bright samples valid=$valid bright=${bright.size}")
        bright.sort()
        fun q(t: Float): Float = bright[(t * bright.lastIndex).toInt()]
        val lo = q(.10f); val hi = q(.95f)
        // Do not invent contrast when the scene carrier itself is essentially flat.
        if (!lo.isFinite() || lo <= 1e-6f || hi <= lo*1.025f) return reject27037("insufficient scene range valid=$valid bright=${bright.size} lo=$lo hi=$hi")
        val x = floatArrayOf(lo*.55f,lo,hi,maxOf(q(.999f),hi*1.15f))
        if (x.any { !it.isFinite() } || (1..3).any { x[it] <= x[it-1] }) return reject27037("invalid curve knots")
        // Reserve display headroom in the FINAL encoded domain, not before Adobe/PGTM.
        // The upper midtones may be compressed; the dark, unchanged legacy branch remains exact.
        val y = floatArrayOf(.88f,.917f,.978f,.994f)
        val sec = FloatArray(3) { (y[it+1]-y[it])/(x[it+1]-x[it]) }
        val m = floatArrayOf(sec[0],minOf(sec[0],sec[1]),minOf(sec[1],sec[2]),sec[2])
        report27037?.invoke("active valid=$valid bright=${bright.size} lo=$lo hi=$hi")
        return CaptureHighlight27032(x,y,m)
    }
}
