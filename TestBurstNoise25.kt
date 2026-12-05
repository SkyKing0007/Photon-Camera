package com.hinnka.mycamera.processor.experimentc.original129.processor

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.*

private val S = floatArrayOf(.00052f,.00045f,.00046f,.00058f)
private val O = floatArrayOf(1.4e-6f,1.2e-6f,1.3e-6f,1.6e-6f)
private fun test(cfa:Int, sf:Float, rf:Float, mode:String, bits:Int=12):Iris27025BurstNoiseCalibration.Estimate? {
    val w=512;val h=384;val stride=(w+4)*2;val white=((1 shl bits)-1).toFloat()
    val black=FloatArray(4){(1 shl (bits-4)).toFloat()+it}
    val rng=Random(27025L+bits*3+cfa*2)
    val buffers=List(6){ByteBuffer.allocateDirect(stride*h).order(ByteOrder.nativeOrder())}
    val levels=DoubleArray(12){.0005*1.65.pow(it)}
    val phaseToCanonical=when(cfa){1->intArrayOf(1,0,3,2);2->intArrayOf(2,3,0,1);3->intArrayOf(3,2,1,0);else->intArrayOf(0,1,2,3)}
    for(gy in 0 until 24)for(gx in 0 until 32){
        val level=if(mode=="narrow") .02 else levels[(gx/2+gy*3)%levels.size]
        for(phase in 0..3){val ch=phaseToCanonical[phase];val sig=level*doubleArrayOf(.9,1.0,1.03,.75)[ch]
            val sd=sqrt(S[ch]*sig*sf+O[ch]*rf)
            for(f in 0..5){val b=buffers[f];for(y in 0..7){val rowNoise=if(mode=="correlated")rng.nextGaussian()*sd*5 else 0.0
                for(x in 0..7){val grad=(x-3.5)/3.5;val bad=mode=="mixed"&&gx<6
                    val v=sig+rng.nextGaussian()*sd+rowNoise+when{
                        mode=="texture" -> .055*grad
                        mode=="motion"||bad -> .04*(if(f%2==0)1 else -1)*grad
                        mode=="flicker" -> .04*(if(f%2==0)1 else -1)
                        mode=="clipped" -> 1.1
                        mode=="impulse" && x==0&&y==0&&f==0 -> .25
                        mode=="insufficient"&&gx>3 -> .05*grad
                        else -> 0.0}
                    val raw=(black[ch]+(white-black[ch])*v).roundToInt().coerceIn(0,white.toInt())
                    b.putShort((gy*16+2*y+(phase shr 1))*stride+(gx*16+2*x+(phase and 1))*2,raw.toShort())
                }
            }}
        }
    }
    val planes=buffers.map{Iris27025BurstNoiseCalibration.Plane(it,stride,black.copyOf())}
    return Iris27025BurstNoiseCalibration.estimate(planes,0,0,w,h,cfa,white,S,O)
}
fun main(){
    var checks=0
    for(cfa in 0..3)for(bits in listOf(10,12)){
        for((sf,rf,mode) in listOf(Triple(1f,1f,"flat"),Triple(4.93f,4.93f,"flat"),Triple(1f,4f,"flat"),Triple(4f,1f,"flat"),Triple(.5f,.5f,"flat"),Triple(4.93f,4.93f,"mixed"),Triple(1f,1f,"texture"),Triple(1f,1f,"motion"),Triple(1f,1f,"flicker"),Triple(4.93f,4.93f,"clipped"),Triple(4.93f,4.93f,"insufficient"),Triple(4.93f,4.93f,"narrow"),Triple(1f,1f,"correlated"),Triple(1f,1f,"impulse"))){
            val e=test(cfa,sf,rf,mode,bits)
            val change=(mode=="flat"||mode=="mixed")&&(sf>1||rf>1)
            val ok=if(!change)e==null else e!=null&&e.shot.indices.all{abs(e.shot[it]/S[it]/sf-1)<.30&&abs(e.read[it]/O[it]/rf-1)<.30}
            println("cfa=$cfa bits=$bits sf=$sf rf=$rf $mode expected=$change ${if (ok) "PASS" else "FAIL"} shot=${e?.shot?.mapIndexed{i,v->v/S[i]}} read=${e?.read?.mapIndexed{i,v->v/O[i]}} samples=${e?.samples?.contentToString()}")
            check(ok);checks++
        }
    }
    println("PASS $checks actual Kotlin RAW16 calibration cases")
}
