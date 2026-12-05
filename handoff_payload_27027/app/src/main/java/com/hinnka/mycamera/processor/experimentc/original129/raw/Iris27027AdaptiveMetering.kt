package com.hinnka.mycamera.processor.experimentc.original129.raw

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** C Photo-only spatial metering from the selected, calibrated, unrotated base RAW.
 * The existing ML AE, Camera2 capture, 27011 latitude, PGTM and viewfinder match remain owners.
 * These are bounded Iris adaptation parameters, not the donor's wholesale AE finalizer. */
internal object Iris27027AdaptiveMetering {
    enum class Kind { FACE, SPOT }
    data class Region(val left: Float, val top: Float, val right: Float, val bottom: Float,
                      val weight: Float, val kind: Kind) {
        init {
            require(listOf(left, top, right, bottom, weight).all { it.isFinite() && it in 0f..1f })
            require(right > left && bottom > top && weight > 0f)
        }
    }
    data class Target(val sourceWidth: Int, val sourceHeight: Int, val regions: List<Region>)
    data class Plan(val shortTet: Float, val longTet: Float, val portraitTet: Float,
                    val subjectEv: Float, val p99: Float, val mode: String)
    private const val FLOOR = 10.0 / 32768.0
    private const val MAX_EV = 0.20f
    private const val HEADROOM = 0.90f
    private val LOG2 = ln(2.0)

    fun plan(rgb: FloatArray, width: Int, height: Int, target: Target,
             currentTet: Float, shortTet: Float, longTet: Float, portraitTet: Float,
             minTet: Float, maxTet: Float, maxRatio: Float, manualEv: Float): Plan? {
        if (width != 64 || height != 64 || rgb.size != width * height * 3 ||
            target.sourceWidth <= 0 || target.sourceHeight <= 0 ||
            listOf(currentTet, shortTet, longTet, portraitTet, minTet, maxTet, maxRatio)
                .any { !it.isFinite() || it <= 0f } || longTet < shortTet || portraitTet < shortTet ||
            maxTet < minTet || maxRatio < 1f || !manualEv.isFinite() || abs(manualEv) > 1e-5f) return null
        val n = width * height
        val peaks = FloatArray(n)
        var globalLog = 0.0
        var centreLog = 0.0
        var centreWeight = 0.0
        var subjectLog = 0.0
        var subjectWeight = 0.0
        val spots = target.regions.filter { it.kind == Kind.SPOT }
        val subjects = spots.ifEmpty { target.regions.filter { it.kind == Kind.FACE } }
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            val r = rgb[3*i]; val g = rgb[3*i+1]; val b = rgb[3*i+2]
            if (!r.isFinite() || !g.isFinite() || !b.isFinite()) return null
            val peak = maxOf(r,g,b,0f)
            peaks[i] = peak
            val logSignal = ln(peak.toDouble()+FLOOR)
            globalLog += logSignal
            val u = (x+.5f)/width; val v = (y+.5f)/height
            // Mild continuous radial weighting, not a separate selectable metering mode.
            val dx = (u-.5f)*2f; val dy = (v-.5f)*2f
            val radial = (1f - .5f*(dx*dx+dy*dy)).coerceIn(0f,1f)
            val cw = 1.0 + 1.5*radial*radial
            centreLog += cw*logSignal; centreWeight += cw
            var w = 0f
            for (region in subjects) {
                val rx = (u-(region.left+region.right)*.5f)/((region.right-region.left)*.5f)
                val ry = (v-(region.top+region.bottom)*.5f)/((region.bottom-region.top)*.5f)
                val falloff = (1f-rx*rx-ry*ry).coerceIn(0f,1f)
                w = maxOf(w,region.weight*falloff)
            }
            subjectLog += w*logSignal; subjectWeight += w
        }
        val global = globalLog/n
        val signal = (kotlin.math.exp(global)-FLOOR).coerceAtLeast(0.0)
        // Preserve the already corrected deep-underexposure/low-light latitude and explicit EV.
        if (signal*shortTet/currentTet <= .055) return null
        peaks.sort()
        val p10 = peaks[((n-1)*.10).toInt()]
        val p90 = peaks[((n-1)*.90).toInt()]
        val p99 = peaks[((n-1)*.99).toInt()]
        if (!p99.isFinite() || p99 <= 0f) return null
        val sceneContrast = ((p90+.001f)/(p10+.001f)-2f).coerceIn(0f,6f)/6f
        val hasSubject = subjectWeight >= 4.0
        val targetLog = if (hasSubject) subjectLog/subjectWeight else centreLog/centreWeight
        // Cap face/spot influence; no exposure jumps for nearly uniform scenes.
        val influence = if (hasSubject) .35 else .20*sceneContrast
        val subjectEv = ((global-targetLog)/LOG2*influence).toFloat().coerceIn(-MAX_EV,MAX_EV)
        val boundedEv = if (abs(subjectEv) < .015f) 0f else subjectEv
        val subjectGain = 2f.pow(boundedEv)
        // The short branch is never brightened. Bright-tail protection may reduce it by <=0.2 EV.
        val highlightGain = HEADROOM*currentTet/p99
        val shortFloor = maxOf(minOf(minTet,shortTet),shortTet*2f.pow(-MAX_EV))
        val newShort = minOf(shortTet,highlightGain).coerceAtLeast(shortFloor)
        // Do not retroactively reinterpret the inherited post-finalizer ratio floor.
        val ratioLimit = maxOf(maxRatio,longTet/shortTet)
        val longFloor = maxOf(newShort, minOf(minTet,longTet),longTet*2f.pow(-MAX_EV))
        val longCeiling = minOf(maxOf(maxTet,longTet),newShort*ratioLimit,longTet*2f.pow(MAX_EV))
        if (longCeiling < longFloor) return null
        val newLong = (longTet*subjectGain).coerceIn(longFloor,longCeiling)
        val newPortrait = (portraitTet*(newLong/longTet)).coerceIn(newShort,maxOf(maxTet,portraitTet))
        if (abs(ln((newShort/shortTet).toDouble())/LOG2) < .015 &&
            abs(ln((newLong/longTet).toDouble())/LOG2) < .015) return null
        return Plan(newShort,newLong,newPortrait,boundedEv,p99,
            if (hasSubject) (if (spots.isNotEmpty()) "SPOT" else "FACE") else "BALANCED_CENTER_HIGHLIGHT")
    }
}
