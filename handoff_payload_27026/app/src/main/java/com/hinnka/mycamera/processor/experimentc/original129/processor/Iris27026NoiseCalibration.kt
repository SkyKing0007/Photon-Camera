package com.hinnka.mycamera.processor.experimentc.original129.processor

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.max

/** Capture-local temporal/diagonal-HH variance measurement in the original sensor domain.
 * The reference and alternate must be compatible NORMAL frames. Blocks are 64x64 RAW
 * pixels, sampled on the first-row green phase. No spatial resampling or WB is applied.
 * The original per-channel Camera2 coefficients retain their relative calibration.
 */
internal object Iris27026NoiseCalibration {
    data class Plane(val buffer: ByteBuffer, val rowStride: Int, val black: Float)
    data class Block(val mean: Double, val spatial: Double, val temporal: Double, val hh: Double)
    data class Result(val validBlocks: Int, val flatBlocks: Int, val hhBlocks: Int,
        val darkBlocks: Int, val medianRatio: Double?, val hhP15: Double?, val primary: Double,
        val darkMean: Double?, val darkRatio: Double?, val readBoost: Double) {
        val corrected: Boolean get() = primary > 1.0 || readBoost > 1.0
    }

    fun measure(a: Plane, b: Plane, left: Int, top: Int, width: Int, height: Int,
                cfa: Int, white: Float, scaleB: Double = 1.0): List<Block> {
        require(cfa in 0..3 && left >= 0 && top >= 0 && width >= 64 && height >= 64)
        require((left and 1) == 0 && (top and 1) == 0)
        require(a.black.isFinite() && b.black.isFinite() && white.isFinite() && white > max(a.black,b.black))
        require(scaleB.isFinite() && scaleB > 0.0)
        val aa = a.buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bb = b.buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val pa = aa.position(); val pb = bb.position()
        require(a.rowStride.toLong() >= (left.toLong()+width)*2L && b.rowStride.toLong() >= (left.toLong()+width)*2L)
        require(pa.toLong()+(top.toLong()+height-1)*a.rowStride+(left.toLong()+width)*2 <= aa.limit())
        require(pb.toLong()+(top.toLong()+height-1)*b.rowStride+(left.toLong()+width)*2 <= bb.limit())
        val ia = 1.0/(white-a.black); val ib = 1.0/(white-b.black)
        val phase = if(cfa==0 || cfa==3) 1 else 0
        val result = ArrayList<Block>((width/64)*(height/64))
        for(by in 0 until height/64) for(bx in 0 until width/64) {
            var count=0; var mean=0.0; var diffMean=0.0; var ss=0.0; var ds=0.0; var hh=0.0; var clipped=false
            // Welford accumulators avoid cancellation in the same population-variance equation.
            for(y in 0 until 32 step 2) for(x in 0 until 32 step 2) {
                var h=0.0
                for(j in 0..1) for(i in 0..1) {
                    val sy=top+by*64+2*(y+j); val sx=left+bx*64+2*(x+i)+phase
                    val va=((aa.getShort(pa+sy*a.rowStride+2*sx).toInt() and 0xffff)-a.black)*ia
                    val vb=((bb.getShort(pb+sy*b.rowStride+2*sx).toInt() and 0xffff)-b.black)*ib
                    if(va>=.9 || vb>=.9) clipped=true
                    val delta=va-vb*scaleB
                    count++
                    val v=va-mean; mean+=v/count; ss+=v*(va-mean)
                    val d=delta-diffMean; diffMean+=d/count; ds+=d*(delta-diffMean)
                    h+=if(i==j) va else -va
                }
                hh+=.25*h*h
            }
            if(!clipped) result.add(Block(mean,max(0.0,ss/1024),max(0.0,.5*ds/1024),hh/256))
        }
        return result
    }

    private fun quantile(v: List<Double>, q: Double): Double? = if(v.isEmpty()) null else v.sorted()[(v.size*q).toInt().coerceIn(0,v.lastIndex)]

    /** Valid Camera2 profile path. No fixed lens or ISO multiplier; the scalar cap is the
     * recovered native decision, not a target. Dark read noise is independent of primary uplift.
     * Invalid-profile fallback and special long-auxiliary calibration are deliberately outside
     * this NORMAL-only routine. */
    fun decide(blocks: List<Block>, shot: Double, read: Double): Result {
        require(shot.isFinite() && read.isFinite() && shot>0.0 && read>0.0)
        val valid=blocks.filter{it.mean>0.0 && it.mean.isFinite() && it.spatial.isFinite() && it.temporal.isFinite() && it.hh.isFinite()}
        fun variance(b:Block)=shot*b.mean+read
        val flat=valid.filter{it.temporal>0.0 && it.spatial<=1.5*it.temporal}
        val light=flat.filter{it.mean>.002}
        val hf=valid.filter{it.mean>.002 && it.hh>0.0}
        val r=if(light.size>=100) quantile(light.map{it.temporal/variance(it)},.5) else null
        val h=if(hf.size>=100) quantile(hf.map{it.hh/variance(it)},.15) else null
        val e=if(r==null)null else if(h==null)r else min(r,h)
        val k=if(r!=null && e!=null && e>=1.5 && r<=if(h!=null)25.0 else 6.0) min(e,4.0) else 1.0
        val dark=flat.filter{it.mean<=.002}
        val dm=if(dark.size>=50) quantile(dark.map{it.mean},.5) else null
        val dr=if(dark.size>=50) quantile(dark.map{it.temporal/variance(it)},.5) else null
        val boost=if(dm!=null && dr!=null) (((shot*dm+read)*dr-shot*dm*k)/(read*k)).coerceIn(1.0,16.0) else 1.0
        return Result(valid.size,light.size,hf.size,dark.size,r,h,k,dm,dr,boost)
    }
}
