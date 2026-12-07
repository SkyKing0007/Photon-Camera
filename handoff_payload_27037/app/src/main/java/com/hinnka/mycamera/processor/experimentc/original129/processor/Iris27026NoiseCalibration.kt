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

    /** Exact raw integer moments on GPU, before hot-pixel repair or normalization. */
    val rawMomentsGpu27037 = """
        #version 310 es
        precision highp float; precision highp int; precision highp usampler2D;
        layout(local_size_x=64,local_size_y=1,local_size_z=1) in;
        layout(std430,binding=0) buffer Moments { uint outputWords[]; };
        uniform usampler2D uA; uniform usampler2D uB;
        uniform int uPhase;
        shared uvec4 s0[64];
        shared uvec4 s1[64];
        shared uvec4 s2[64];
        uvec2 add64(uvec2 a,uvec2 b){uint carry;uint lo=uaddCarry(a.x,b.x,carry);return uvec2(lo,a.y+b.y+carry);}
        uvec2 product(uint a,uint b){uint hi,lo;umulExtended(a,b,hi,lo);return uvec2(lo,hi);}
        void main(){
            uint lane=gl_LocalInvocationIndex;
            ivec2 base=ivec2(gl_WorkGroupID.xy)*64;
            uint sa=0u,sb=0u,ma=0u,mb=0u;
            uvec2 aa=uvec2(0),bb=uvec2(0),ab=uvec2(0),hh=uvec2(0);
            for(uint quad=lane;quad<256u;quad+=64u){
                ivec2 origin=base+ivec2(int(quad%16u)*4+uPhase,int(quad/16u)*4);
                int h=0;
                for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                    ivec2 xy=origin+ivec2(x*2,y*2);
                    uint a=texelFetch(uA,xy,0).r,b=texelFetch(uB,xy,0).r;
                    sa+=a;sb+=b;ma=max(ma,a);mb=max(mb,b);
                    aa=add64(aa,product(a,a));bb=add64(bb,product(b,b));ab=add64(ab,product(a,b));
                    h+=(x==y?int(a):-int(a));
                }
                uint absolute=uint(abs(h));hh=add64(hh,product(absolute,absolute));
            }
            s0[lane]=uvec4(sa,sb,ma,mb);s1[lane]=uvec4(aa,bb);s2[lane]=uvec4(ab,hh);barrier();
            for(uint stride=32u;stride>0u;stride>>=1u){
                if(lane<stride){
                    uvec4 a=s0[lane],b=s0[lane+stride];s0[lane]=uvec4(a.xy+b.xy,max(a.zw,b.zw));
                    a=s1[lane];b=s1[lane+stride];s1[lane]=uvec4(add64(a.xy,b.xy),add64(a.zw,b.zw));
                    a=s2[lane];b=s2[lane+stride];s2[lane]=uvec4(add64(a.xy,b.xy),add64(a.zw,b.zw));
                }
                barrier();
            }
            if(lane==0u){
                uint start=12u*(gl_WorkGroupID.y*gl_NumWorkGroups.x+gl_WorkGroupID.x);
                for(uint i=0u;i<4u;i++){outputWords[start+i]=s0[0][i];outputWords[start+4u+i]=s1[0][i];outputWords[start+8u+i]=s2[0][i];}
            }
        }
    """.trimIndent()

    // Only calibration-domain scalar arithmetic is done here; no per-pixel RAW traversal.
    // The original RAW subtraction is float32. These binary-exact black values make that
    // subtraction exact for every possible unsigned 16-bit sensor code.
    fun supportsExactRawMoments27037(black:Float):Boolean = black.isFinite() && black>=0f && black<=65535f &&
        black.toDouble()*256.0 == (black.toDouble()*256.0).toLong().toDouble()

    fun blocksFromGpuMoments27037(words:IntArray,blackA:Float,blackB:Float,white:Float):List<Block> {
        require(words.size%12==0 && supportsExactRawMoments27037(blackA) && supportsExactRawMoments27037(blackB) &&
            white.isFinite() && white>max(blackA,blackB))
        val ia=1.0/(white-blackA);val ib=1.0/(white-blackB);val count=1024.0;val denom=count*count
        fun u32(i:Int):Long=words[i].toLong() and 0xffffffffL
        fun u64(i:Int):Long { val high=u32(i+1);check(high<=1024L);return u32(i)+(high shl 32) }
        val blocks=ArrayList<Block>(words.size/12)
        for(i in words.indices step 12){
            val a=u32(i).toDouble();val b=u32(i+1).toDouble();val ma=u32(i+2);val mb=u32(i+3)
            check(ma<=65535L&&mb<=65535L&&a<=count*ma&&b<=count*mb)
            if((ma.toInt()-blackA)*ia>=.9||(mb.toInt()-blackB)*ib>=.9)continue
            val va=count*u64(i+4)-a*a;val vb=count*u64(i+6)-b*b;val cov=count*u64(i+8)-a*b
            check(va>=0.0&&vb>=0.0)
            // Integer cancellation occurs exactly before normalization for equal black ranges.
            val temporal=if(ia==ib)(va+vb-2.0*cov)*ia*ia else va*ia*ia+vb*ib*ib-2.0*cov*ia*ib
            blocks.add(Block((a/count-blackA)*ia,max(0.0,va*ia*ia/denom),max(0.0,.5*temporal/denom),u64(i+10)*ia*ia/1024.0))
        }
        return blocks
    }

    // Exact native-code histogram for the same central-3/4 green lattice as the
    // original donor SNR estimator. No float reduction/rounding on the GPU.
    val referenceSignalHistogramGpu27037 = """
        #version 310 es
        precision highp int; precision highp usampler2D;
        layout(local_size_x=128,local_size_y=1,local_size_z=1) in;
        layout(std430,binding=0) buffer SignalHistogram27037 { uint bins[65536]; };
        uniform usampler2D uRaw;
        uniform ivec4 uSampling; // first X, first Y, sample columns, sample rows
        void main(){
            uint i=gl_GlobalInvocationID.x;
            if(i>=uint(uSampling.z)*uint(uSampling.w))return;
            ivec2 xy=ivec2(uSampling.x+int(i%uint(uSampling.z))*2,uSampling.y+int(i/uint(uSampling.z))*8);
            uint code=texelFetch(uRaw,xy,0).r;
            atomicAdd(bins[code],1u);
        }
    """.trimIndent()

    // Scalar lookup over the occupied native-code bins preserves the existing donor
    // quantization and double-precision sqrt-domain calculation.
    fun referenceSignalFromHistogram27037(histogram:IntArray,black:Float,white:Float,expectedCount:Int):Float? {
        require(histogram.size==65536&&expectedCount>0)
        val range=white-black
        if(!black.isFinite()||!range.isFinite()||range<=0f)return null
        val tail=white.toInt()-1024
        val shift=if(tail<1024)0 else Int.SIZE_BITS-Integer.numberOfLeadingZeros(tail ushr 10)
        val half=(1 shl shift)/2
        var sum=0.0;var count=0L
        for(raw in histogram.indices){
            val occurrences=histogram[raw];check(occurrences>=0)
            if(occurrences==0)continue
            val center=if(shift==0||raw<1024)raw else 1024+(((raw-1024) shr shift) shl shift)+half
            sum+=kotlin.math.sqrt(max(center-black,0f).toDouble())*occurrences.toDouble()
            count+=occurrences.toLong()
        }
        check(count==expectedCount.toLong())
        val mean=sum/count.toDouble()
        return ((mean*mean)/range.toDouble()).toFloat().takeIf{it.isFinite()&&it>=0f}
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
