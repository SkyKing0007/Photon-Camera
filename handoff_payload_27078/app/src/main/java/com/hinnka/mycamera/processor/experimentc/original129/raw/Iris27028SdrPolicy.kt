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

    /** SDR spatial-only exposure field. Three symmetric normalized box passes
     * in each axis approximate a broad Gaussian. Scale follows map extent, not
     * the lens or pixel resolution. Positive constant fields and the arithmetic
     * mean gain are preserved; no per-edge correction or borrowed RGB is used.
     * Reflect at image boundaries so a bright border is not over-represented.
     */
    fun broadExposureField27067(gains: FloatArray, w: Int, h: Int): FloatArray? {
        if (w < 32 || h < 32 || w.toLong()*h != gains.size.toLong() ||
            gains.any { !it.isFinite() || it <= 0f }) return null
        val lo = gains.minOrNull() ?: return null
        val hi = gains.maxOrNull() ?: return null
        if (lo == hi) return null
        val rx = maxOf(1, w / 16)
        val ry = maxOf(1, h / 16)
        var source = gains.copyOf()
        var target = FloatArray(gains.size)
        fun reflected(i: Int, n: Int): Int = when {
            i < 0 -> -i - 1
            i >= n -> 2*n - i - 1
            else -> i
        }
        fun pass(horizontal: Boolean, radius: Int) {
            val length = if (horizontal) w else h
            val lines = if (horizontal) h else w
            val stride = if (horizontal) 1 else w
            val count = (radius*2 + 1).toDouble()
            for (line in 0 until lines) {
                val start = if (horizontal) line*w else line
                var sum = 0.0
                for (k in -radius..radius) sum += source[start + reflected(k,length)*stride]
                for (i in 0 until length) {
                    target[start+i*stride] = (sum/count).toFloat().coerceIn(lo,hi)
                    if (i+1 < length) {
                        sum -= source[start+reflected(i-radius,length)*stride]
                        sum += source[start+reflected(i+radius+1,length)*stride]
                    }
                }
            }
            val swap = source; source = target; target = swap
        }
        repeat(3) { pass(true,rx); pass(false,ry) }
        return source
    }

    // A scene-referred, capture-private curve. The measured old output is only used
    // to locate highlight pressure, never as a substitute for original scene color.
    internal data class CaptureHighlight27032(val x: FloatArray, val y: FloatArray, val slopes: FloatArray, val sceneShoulder27042: Boolean = false)

    internal fun planCaptureHighlight27032(samples: FloatArray, report27037: ((String)->Unit)? = null): CaptureHighlight27032? {
        fun reject27037(reason:String):CaptureHighlight27032? { report27037?.invoke(reason);return null }
        if (samples.size < 64 || samples.size % 4 != 0) return reject27037("invalid probe geometry")
        val bright = ArrayList<Float>()
        val lower = ArrayList<Pair<Float,Float>>()
        val upper = ArrayList<Pair<Float,Float>>()
        var valid = 0
        for (i in samples.indices step 4) {
            val x = samples[i]; val code = samples[i+1]; val peak = samples[i+2]; val fallback = samples[i+3]
            if (!x.isFinite() || !code.isFinite() || !peak.isFinite() || x <= 0f || code !in 0f..1f || peak !in 0f..1f) continue
            valid++
            if(fallback.isFinite() && fallback < .95f){
                if(code in .65f.. .71f)lower.add(x to code)
                if(code in .78f.. .84f)upper.add(x to code)
            }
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
        // Join one scene-referred shoulder to measured ordinary SDR below the old
        // flattened shoulder. No edge blur and no separate encoded-code mask.
        fun median(values:List<Float>):Float {
            val a=values.sorted();return (a[(a.size-1)/2]+a[a.size/2])*.5f
        }
        var sceneShoulder27042=false
        if(lower.size>=16 && upper.size>=16){
            val a=median(lower.map{it.first});val b=median(upper.map{it.first})
            val c=median(lower.map{it.second});val d=median(upper.map{it.second})
            if(a>0f && b>a && b<x[2] && d>c){
                x[0]=a;x[1]=b;y[0]=c;y[1]=d;y[2]=.985f;y[3]=.999f
                sceneShoulder27042=true
            }
        }
        val sec = FloatArray(3) { (y[it+1]-y[it])/(x[it+1]-x[it]) }
        val m = floatArrayOf(sec[0],minOf(sec[0],sec[1]),minOf(sec[1],sec[2]),sec[2])
        report27037?.invoke("active valid=$valid bright=${bright.size} lo=$lo hi=$hi sceneShoulder27042=$sceneShoulder27042")
        return CaptureHighlight27032(x,y,m,sceneShoulder27042)
    }
    /** Independent HDR display white roll-off. Negative probe values below -1
     * are physically censored lower bounds, NOT observed radiance. They establish
     * a display white level only; no detail is fabricated. The observed upper
     * range retains scene-dependent HDR capacity, not a fixed display ratio. */
    internal fun planHdrShoulder27042(samples:FloatArray):FloatArray? {
        val observed=ArrayList<Float>();val censored=ArrayList<Float>()
        if(samples.size%4!=0)return null
        for(i in samples.indices step 4){
            val x=samples[i]
            if(!x.isFinite())continue
            if(x>0f)observed.add(x)
            else if(x < -1f)censored.add(-x-1f)
        }
        if(observed.size<64 || censored.size<4)return null
        observed.sort();censored.sort()
        val white=censored[(.10f*censored.lastIndex).toInt()]
        val knee=minOf(observed[(.999f*observed.lastIndex).toInt()],white*.65f)
        val peak=maxOf(white,observed.last())
        if(knee<=0f || white<=knee || !peak.isFinite() || peak<=white)return null
        return floatArrayOf(knee,white,peak,1f)
    }
}
