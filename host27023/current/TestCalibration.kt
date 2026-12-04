package com.hinnka.mycamera.processor.experimentc.original129.processor
import kotlin.math.*
import java.util.Random
fun main(){
 val rng=Random(27023);var checks=0
 for(ratio in listOf(.18f,.32f,.12f,.5f)){
  val n=4800;val refShot=FloatArray(4){.00012f};val refRead=FloatArray(4){4e-7f}
  val shot=floatArrayOf(.00026f,.00017f,.00032f,.00009f);val read=floatArrayOf(4e-7f,1e-7f,2e-7f,8e-8f);val off=floatArrayOf(.00065f,-.0004f,.0002f,-.00065f)
  val a=FloatArray(n*16)
  for(i in 0 until n)for(c in 0..3){val x=exp(log(.0009,Math.E)+rng.nextDouble()*ln(.035/.0009));val y=x/ratio+off[c];var mr=0.0;var ma=0.0;var rr=0.0;var aa=0.0;val vr=refShot[c]*x+refRead[c];val va=shot[c]*x/ratio+read[c]
   for(k in 1..64){val r=x+rng.nextGaussian()*sqrt(vr);val s=y+rng.nextGaussian()*sqrt(va)+(if(i<350) .015*(if(i%2==0)1 else -1) else 0.0);val dr=r-mr;val da=s-ma;mr+=dr/k;ma+=da/k;rr+=dr*(r-mr);aa+=da*(s-ma)}
   val k=i*16+c*4;a[k]=mr.toFloat();a[k+1]=ma.toFloat();a[k+2]=(rr/63).toFloat();a[k+3]=(aa/63).toFloat()
  }
  val e=Iris27023RawCalibration.estimate(a,ratio,refShot,refRead,shot,read)
  println("ratio=$ratio estimated=${e?.offset?.contentToString()} shot=${e?.shot?.contentToString()} read=${e?.read?.contentToString()}")
  check(e!=null);checks++
  for(c in 0..3){check(abs(e.offset[c]-off[c])<.00022f);checks++;check(abs(e.shot[c]/shot[c]-1)<.20);checks++;check(abs(e.read[c]/read[c]-1)<.70);checks++}
  val wrong=a.copyOf();for(i in wrong.indices step 4){wrong[i+1]*=1.15f;wrong[i+3]*=1.15f*1.15f}
  check(Iris27023RawCalibration.estimate(wrong,ratio,refShot,refRead,shot,read)==null);checks++
  check(Iris27023RawCalibration.estimate(a.copyOf(64*16),ratio,refShot,refRead,shot,read)==null);checks++
 }
 println("PASS $checks actual Kotlin calibration assertions")
}
