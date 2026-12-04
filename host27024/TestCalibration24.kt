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
  val e=Iris27023RawCalibration.qualify(a,ratio,refShot,refRead,shot,read).also{println(it.modes)}.estimate
  println("ratio=$ratio estimated=${e?.offset?.contentToString()} shot=${e?.shot?.contentToString()} read=${e?.read?.contentToString()}")
  check(e!=null);checks++
  for(c in 0..3){check(abs(e.offset[c]-off[c])<.00022f);checks++;check(abs(e.shot[c]/shot[c]-1)<.20);checks++;check(abs(e.read[c]/read[c]-1)<.70);checks++}
  val wrong=a.copyOf();for(i in wrong.indices step 4){wrong[i+1]*=1.15f;wrong[i+3]*=1.15f*1.15f}
  check(Iris27023RawCalibration.qualify(wrong,ratio,refShot,refRead,shot,read).estimate==null);checks++
  
 }
 // Flat dark field with correct metadata and no measurable slope; do not invent offset.
 val ratio=.2f;val rs=FloatArray(4){.0002f};val rr=FloatArray(4){1e-7f};val ashot=FloatArray(4){.0004f};val ar=FloatArray(4){2e-7f}
 val a=FloatArray(480*16)
 for(i in 0 until 480)for(c in 0..3){val x=.002;val y=x/ratio;val rv=rs[c]*x+rr[c];val av=ashot[c]*y+ar[c];val k=i*16+c*4
  a[k]=(x+rng.nextGaussian()*sqrt(rv/64)).toFloat();a[k+1]=(y+rng.nextGaussian()*sqrt(av/64)).toFloat();a[k+2]=rv.toFloat();a[k+3]=av.toFloat()}
 val q=Iris27023RawCalibration.qualify(a,ratio,rs,rr,ashot,ar);println(q.modes);check(q.estimate!=null);checks++
 check(q.estimate!!.offset.all{it==0f});checks++
 val bad=a.copyOf();for(i in 0 until 480)bad[i*16+1]+=.001f
 check(Iris27023RawCalibration.qualify(bad,ratio,rs,rr,ashot,ar).estimate==null);checks++
 val missing=a.copyOf();for(i in 0 until 480)missing[i*16+15]=0f
 check(Iris27023RawCalibration.qualify(missing,ratio,rs,rr,ashot,ar).estimate==null);checks++
 val n=Iris27024NoiseSupport.summarize(floatArrayOf(.001f,.002f,.003f,.01f,.002f,.003f,.004f,.02f),floatArrayOf(.02f,.03f,.04f,1f,.03f,.04f,.05f,2f),1f);check(n!=null&&n.effectiveGreenFrames==1f);checks++
 val f=FloatArray(12*48*16)
 val fs=FloatArray(4){.0002f};val fr=FloatArray(4){2e-7f}
 for(i in 0 until 12*48)for(c in 0..3){val x=(.001*2.0.pow((i/48)/2.0+.1)).toFloat();val k=i*16+c*4;f[k]=x;f[k+2]=fs[c]*x+1e-6f}
 val floor=Iris27023RawCalibration.referenceNoiseFloor(f,fs,fr)!!
 check(floor.read.all{it>8e-7f});checks++
 val short=Iris27023RawCalibration.referenceNoiseFloor(f.copyOf(48*16),fs,fr)!!
 check(short.read.contentEquals(fr));checks++
 println("PASS $checks actual Kotlin calibration/support assertions")
}
