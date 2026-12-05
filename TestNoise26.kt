package com.hinnka.mycamera.processor.experimentc.original129.processor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.File
import kotlin.math.sqrt
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
fun main(args:Array<String>){
 val a=.0005201443;val b=.0000012868178
 if(args.isNotEmpty()){
 val bytes=File(args[0]).readBytes();val raw=Iris27026NoiseCalibration.Plane(ByteBuffer.wrap(bytes),8192,64f)
 val stats=Iris27026NoiseCalibration.measure(raw,raw,0,0,4096,3072,0,1023f)
 val res=Iris27026NoiseCalibration.decide(stats,a,b)
 check(res.hhBlocks==3045 && abs(res.hhP15!!-5.151)<.003){res.toString()}
 println("PASS physical DNG HH count=${res.hhBlocks} ratio=${res.hhP15}; second RAW unavailable, no temporal claim")
 }
 val rng=java.util.Random(27026L);val w=1024;val h=1024
 fun make(cfa:Int,factor:Double,which:Int,bits:Int):Iris27026NoiseCalibration.Plane{
  val black=(64 shl (bits-10));val white=(1 shl bits)-1
  val data=ByteBuffer.allocate(w*h*2).order(ByteOrder.LITTLE_ENDIAN)
  for(y in 0 until h)for(x in 0 until w){
   val block=(y/64)*(w/64)+x/64
   val m=if(which==1 && block<64) .0012 else listOf(.004,.01,.02,.05,.1,.2)[block%6]
   val v=m+rng.nextGaussian()*sqrt(factor*(a*m+b))
   data.putShort((black+(white-black)*v).roundToInt().coerceIn(0,white).toShort())
  }
  data.flip();return Iris27026NoiseCalibration.Plane(data,w*2,black.toFloat())
 }
 for(cfa in 0..3)for(bits in listOf(10,12))for(f in listOf(.5,1.0,2.0,4.93,8.0)){
  val m=Iris27026NoiseCalibration.measure(make(cfa,f,0,bits),make(cfa,f,0,bits),0,0,w,h,cfa,((1 shl bits)-1).toFloat())
  val r=Iris27026NoiseCalibration.decide(m,a,b)
  check(if(f<=1)r.primary==1.0 else abs(r.primary-minOf(f,4.0))<.35){"$cfa $bits $f $r"}
 }
 println("PASS 40 actual Kotlin RAW pair cases, 4 CFAs / 2 bit depths / 5 noise levels")
 val dark=List(80){Iris27026NoiseCalibration.Block(.001,.000006,.000006,.000006)}
 val d=Iris27026NoiseCalibration.decide(dark,a,b)
 check(d.primary==1.0 && d.readBoost>1.0)
 println("PASS independent dark calibration when primary retained: ${d.readBoost}")
 fun blocks(r:Double,h:Double,n:Int=120):List<Iris27026NoiseCalibration.Block>{val m=.05;val v=a*m+b;return List(n){Iris27026NoiseCalibration.Block(m,v*r,v*r,v*h)}}
 for ((r,h,k) in listOf(Triple(1.49,1.49,1.0),Triple(2.0,1.4,1.0),Triple(5.881,5.151,4.0),Triple(26.0,6.0,1.0),Triple(7.0,0.0,1.0),Triple(3.0,0.0,3.0))) check(abs(Iris27026NoiseCalibration.decide(blocks(r,h),a,b).primary-k)<1e-9)
 check(Iris27026NoiseCalibration.decide(blocks(5.0,5.0,99),a,b).primary==1.0)
 check(Iris27026NoiseCalibration.decide(blocks(5.0,5.0).map{it.copy(spatial=it.temporal*2)},a,b).primary==1.0)
 println("PASS 8 decision boundaries / insufficient flat evidence")
}
