package com.hinnka.mycamera.processor.experimentc.original129.processor

import kotlin.math.abs
import kotlin.math.max

internal object Iris27047SabreProjectiveField {
    data class Field(val width:Int,val height:Int,val values:FloatArray,val boundRawPixels:Double)
    fun make(h:DoubleArray,w:Int,height:Int):Field? {
        require(h.size==9 && w>0 && height>0 && h.all{it.isFinite()})
        // H maps quad-centre index coordinates; image edge is -0.5, not 0.
        val x0=-.5;val x1=w-.5;val y0=-.5;val y1=height-.5
        val corners=listOf(x0 to y0,x0 to y1,x1 to y0,x1 to y1)
        fun d(x:Double,y:Double)=h[6]*x+h[7]*y+h[8]
        val den=corners.minOf{(x,y)->d(x,y)}
        if(den<=0.0)return null
        var n=33
        while(n<=257){
            var err=0.0
            for(k in listOf(0,3)){
                fun num(x:Double,y:Double)=h[k]*x+h[k+1]*y+h[k+2]
                // The numerator of each first derivative is affine, so its
                // maximum absolute value is bounded by the four corners.
                val ax=corners.maxOf{(x,y)->abs(h[k]*d(x,y)-h[6]*num(x,y))}
                val ay=corners.maxOf{(x,y)->abs(h[k+1]*d(x,y)-h[7]*num(x,y))}
                val xx=2*abs(h[6])*ax/(den*den*den)
                val yy=2*abs(h[7])*ay/(den*den*den)
                val dx=w.toDouble()/(n-1);val dy=height.toDouble()/(n-1)
                err=max(err,2*(xx*dx*dx+yy*dy*dy)/8)
            }
            // Conservative two-axis bound in raw pixels, excluding hardware
            // sampler precision (actual GLES replay remains mandatory).
            val bound=2*err
            if(bound<=.005){
                val data=FloatArray(n*n*4);var i=0
                for(j in 0 until n)for(k in 0 until n){
                    val x=w.toDouble()*k/(n-1)-.5;val y=height.toDouble()*j/(n-1)-.5
                    val z=d(x,y);val u=(h[0]*x+h[1]*y+h[2])/z;val v=(h[3]*x+h[4]*y+h[5])/z
                    data[i++]=((u-x)/w).toFloat();data[i++]=((v-y)/height).toFloat();data[i++]=0f;data[i++]=0f
                }
                if(data.any{!it.isFinite()})return null
                return Field(n,n,data,bound)
            }
            n=2*n-1
        }
        return null
    }
}
