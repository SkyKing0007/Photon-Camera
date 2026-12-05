package com.hinnka.mycamera.processor.experimentc.original129.processor

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** Capture-local RAW code-domain variance calibration. No smoothing, resampling, gain-map
 * changes, ISO profile substitution or persistence. Six independent same-exposure frames;
 * two pairs / checkerboard half for estimation, a different pair / half for confirmation.
 * Flat-region gates use temporal differences and cross-frame structure rather than assuming
 * the supplied noise profile is correct. Only validated upward corrections are supported:
 * an underestimated profile can reject useful samples, but an optimistic decrease is unsafe.
 * All four phases must qualify. Ambiguous evidence leaves the complete original model intact.
 */
internal object Iris27025BurstNoiseCalibration {
    internal data class Plane(val buffer: ByteBuffer, val rowStride: Int, val black: FloatArray)
    internal data class Estimate(val shot: FloatArray, val read: FloatArray, val samples: IntArray,
        val modes: List<String>)
    private data class Sample(val signal: Double, val variance: Double)
    private data class Bin(val signal: Double, val variance: Double, val count: Int)
    private data class Coeff(val shot: Double, val read: Double)
    private const val SIDE = 8
    private const val N = SIDE * SIDE
    private const val GRID_X = 32
    private const val GRID_Y = 24
    private const val MIN_PATCHES = 100

    /** Canonical R, Gr, Gb, B input and output. Source crop must preserve Bayer phase. */
    fun estimate(planes: List<Plane>, left: Int, top: Int, width: Int, height: Int,
        cfa: Int, white: Float, shot: FloatArray, read: FloatArray): Estimate? {
        if (planes.size != 6 || cfa !in 0..3 || left < 0 || top < 0 ||
            (left or top or width or height) and 1 != 0 || width < GRID_X*SIDE*2 || height < GRID_Y*SIDE*2 ||
            !white.isFinite() || white <= 0f || shot.size != 4 || read.size != 4 ||
            shot.any { !it.isFinite() || it <= 0f } || read.any { !it.isFinite() || it <= 0f }) return null
        val buffers = planes.map { it.buffer.duplicate().order(ByteOrder.nativeOrder()) }
        for ((i,p) in planes.withIndex()) {
            val end = buffers[i].position().toLong() + (top.toLong()+height-1)*p.rowStride + (left.toLong()+width)*2
            if (p.rowStride.toLong() < (left.toLong()+width)*2 || end > buffers[i].limit() ||
                p.black.size != 4 || p.black.any { !it.isFinite() || it < 0f || white-it < 64f }) return null
        }
        val canonical = when(cfa) {
            1 -> intArrayOf(1,0,3,2); 2 -> intArrayOf(2,3,0,1)
            3 -> intArrayOf(3,2,1,0); else -> intArrayOf(0,1,2,3)
        }
        val train = Array(4) { ArrayList<Sample>() }
        val validation = Array(4) { ArrayList<Sample>() }
        val data = Array(6) { DoubleArray(N) }
        val means = DoubleArray(6)
        val pairV = DoubleArray(3)
        val centered = DoubleArray(N)
        // Tile centers are distributed over the sensor, at the original sample coordinates.
        // Never use a warped/interpolated or demosaiced image to estimate shot/read variance.
        for (gy in 0 until GRID_Y) for (gx in 0 until GRID_X) {
            val x0 = left + (((gx+0.5)*width/GRID_X).toInt()-SIDE).coerceIn(0,width-SIDE*2).and(-2)
            val y0 = top + (((gy+0.5)*height/GRID_Y).toInt()-SIDE).coerceIn(0,height-SIDE*2).and(-2)
            for (phase in 0..3) {
                val ch = canonical[phase]
                var clipped = false
                for (f in 0..5) {
                    val p=planes[f]; val buf=buffers[f]; val black=p.black[ch].toDouble()
                    val scale=1.0/(white-black); var sum=0.0
                    for (y in 0 until SIDE) for (x in 0 until SIDE) {
                        val off=buf.position()+(y0+2*y+(phase shr 1))*p.rowStride+2*(x0+2*x+(phase and 1))
                        val raw=buf.getShort(off).toInt() and 0xffff
                        if(raw >= white-4f || raw <= 0) clipped=true
                        val v=(raw-black)*scale
                        data[f][y*SIDE+x]=v; sum+=v
                    }
                    means[f]=sum/N
                }
                if(clipped) continue
                val signal=means.average()
                if(signal !in 0.000244140625..0.5) continue
                val predicted=shot[ch]*signal+read[ch]
                val quant=1.0/(white-planes[0].black[ch])
                // When quantization dominates, a sub-code variance fit is not identifiable.
                if(predicted < quant*quant/3.0) continue
                var good=true
                for(k in 0..2) {
                    val a=2*k; val b=a+1; val drift=means[a]-means[b]
                    var sq=0.0; var peak=0.0
                    for(j in 0 until N) {
                        val d=data[a][j]-data[b][j]-drift
                        centered[j]=d; sq+=d*d; peak=max(peak,abs(d))
                    }
                    val variance=sq/(2.0*(N-1))
                    if(!variance.isFinite() || variance<=0 ||
                        abs(drift)>4.0*sqrt(2.0*variance/N)+quant || peak>6.0*sqrt(2.0*variance)) {good=false;break}
                    var h=0.0;var v=0.0
                    for(y in 0 until SIDE) for(x in 0 until SIDE) {
                        val j=y*SIDE+x
                        if(x+1<SIDE)h+=centered[j]*centered[j+1]
                        if(y+1<SIDE)v+=centered[j]*centered[j+SIDE]
                    }
                    // Reject correlated differences; they may be motion/texture or row noise.
                    // Do not turn correlated structure into a larger white-noise tolerance.
                    if(max(abs(h),abs(v))/(SIDE*(SIDE-1)*2.0*variance)>.40){good=false;break}
                    pairV[k]=variance
                }
                if(!good) continue
                val med=pairV.sorted()[1]
                if(pairV.any { it<med*.4 || it>med*2.5 })continue
                if(means.max()-means.min()>6.0*sqrt(med/N)+2*quant)continue
                // Repeated spatial structure survives cross-covariance of independent frames;
                // uncorrelated sensor noise does not. This rejects texture even when stationary.
                val cov=DoubleArray(3)
                val pairs=arrayOf(0 to 2,1 to 4,3 to 5)
                for(k in 0..2){val (a,b)=pairs[k];var sum=0.0
                    for(j in 0 until N)sum+=(data[a][j]-means[a])*(data[b][j]-means[b])
                    cov[k]=sum/(N-1)
                }
                if(cov.sorted()[1]>.30*med || cov.max()>1.0*med)continue
                if((gx+gy) and 1==0)train[ch].add(Sample((means[0]+means[1]+means[2]+means[3])/4,(pairV[0]+pairV[1])/2))
                else validation[ch].add(Sample((means[4]+means[5])/2,pairV[2]))
            }
        }
        val outS=shot.copyOf(); val outR=read.copyOf(); val modes=ArrayList<String>()
        for(c in 0..3){
            val a=bins(train[c]);val b=bins(validation[c]);if(a==null||b==null)return null
            val old=Coeff(shot[c].toDouble(),read[c].toDouble())
            val fitA=fit(a,old);val fitB=fit(b,old)
            if(fitA==null||fitB==null)return null
            val combined=Coeff((fitA.shot+fitB.shot)*.5,(fitA.read+fitB.read)*.5)
            // Require agreement in the measured signal range, including a deep-shadow bin
            // before an independently fitted read correction can affect the entire frame.
            if(a.any { abs(ln(predict(fitA,it.signal)/predict(fitB,it.signal)))>.20 } ||
                b.any { abs(ln(predict(fitA,it.signal)/predict(fitB,it.signal)))>.20 })return null
            if(combined.shot<old.shot*.80||combined.read<old.read*.80)return null
            val new=Coeff(if(fitA.shot>old.shot*1.30&&fitB.shot>old.shot*1.30)combined.shot else old.shot,
                if(fitA.read>old.read*1.30&&fitB.read>old.read*1.30)combined.read else old.read)
            if(new.shot>old.shot*8||new.read>old.read*8)return null
            if(new==old){modes.add("phase$c:profile_consistent");continue}
            if(abs(ln(fitA.shot/fitB.shot))>.25 || abs(ln(fitA.read/fitB.read))>.25)return null
            // Each independently held-out set must favor the correction. No extrapolation
            // into an unobserved regime with a free intercept or slope.
            fun error(m:Coeff,t:List<Bin>)=t.map{abs(ln(it.variance/predict(m,it.signal)))}.average()
            if(error(new,a)>error(old,a)*.65||error(new,b)>error(old,b)*.65 ||
                a.any { abs(ln(it.variance/predict(new,it.signal)))>.30 } ||
                b.any { abs(ln(it.variance/predict(new,it.signal)))>.30 })return null
            outS[c]=new.shot.toFloat();outR[c]=new.read.toFloat()
            modes.add("phase$c:validated_uplift")
        }
        if(outS.contentEquals(shot)&&outR.contentEquals(read))return null
        return Estimate(outS,outR,IntArray(4){train[it].size+validation[it].size},modes)
    }
    private fun predict(c:Coeff,s:Double)=c.shot*s+c.read
    private fun bins(samples:List<Sample>):List<Bin>? {
        if(samples.size<MIN_PATCHES)return null
        // Half-octave bins; robust patch medians limit outlier influence without assuming
        // Camera2 is correct. Variance median's small chi-square bias is corrected.
        val out=samples.groupBy{floor(ln(it.signal)/ln(2.0)*2).toInt()}.values.mapNotNull{g->
            if(g.size<12)null else {
                val sorted=g.map{it.variance}.sorted()
                val mid=sorted[sorted.size/2]*1.011
                Bin(g.map{it.signal}.average(),mid,g.size)
            }
        }.sortedBy{it.signal}
        return out.takeIf{it.size>=5 && it.sumOf{b->b.count}>=MIN_PATCHES && it.last().signal/it.first().signal>=16}
    }
    private fun fit(b:List<Bin>,old:Coeff):Coeff? {
        // Two independent coefficients require measured support near the read-dominated and
        // shot-dominated ends. Otherwise retain the original model; do not extrapolate.
        val lo=b.first().signal;val hi=b.last().signal
        if(lo*old.shot>old.read*2||hi*old.shot<old.read*3)return null
        var xx=0.0;var x=0.0;var w=0.0;var xy=0.0;var y=0.0
        for(p in b){val weight=p.count/(p.variance*p.variance);xx+=weight*p.signal*p.signal
            x+=weight*p.signal;w+=weight;xy+=weight*p.signal*p.variance;y+=weight*p.variance}
        val det=xx*w-x*x
        if(!det.isFinite()||det<=xx*w*.01)return null
        val result=Coeff((xy*w-x*y)/det,(xx*y-x*xy)/det)
        return result.takeIf{it.shot.isFinite()&&it.read.isFinite()&&it.shot>0&&it.read>0&&
            b.all{p->abs(ln(p.variance/predict(it,p.signal)))<=.30}}
    }
}
