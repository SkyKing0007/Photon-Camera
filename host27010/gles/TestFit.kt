package com.hinnka.mycamera.processor.experimentc.original129.raw
import kotlin.random.Random
import kotlin.math.pow
fun main(){
 val rng=Random(27008); var compared=0
 for(n in listOf(0,1,11,12,13,24,128,1024,4096)) for(style in 0..5) repeat(20){
   val old=ArrayList<OriginalNoiseFit.Tile>(); val opt=MgcRawStackNoiseObservation.Tiles(n)
   repeat(n){i->
      val signal=if(style==0) 0.03f else 2.0.pow(-10.0 + rng.nextDouble()*10.0).toFloat()
      val v=FloatArray(3){c-> when(style){1->0f;2->0.00003f;3->((c+1)*0.000001f+signal*0.0002f);4->rng.nextFloat()*0.001f;else->(0.000001f+signal*0.00001f)*(0.2f+rng.nextFloat()*2)} }
      val d=FloatArray(3){c-> v[c]*(0.15f+rng.nextFloat()*1.5f)}
      old.add(OriginalNoiseFit.Tile(signal,v,d));opt.add(signal,v,d)
   }
   val a=OriginalNoiseFit.fit(old);val b=MgcRawStackNoiseObservation.fit(opt)
   check((a==null)==(b==null));if(a!=null&&b!=null){
    fun f(a:Float,b:Float)=check(a.toRawBits()==b.toRawBits()){"different: $a $b"}
    fun arr(a:FloatArray,b:FloatArray){check(a.size==b.size);a.indices.forEach{f(a[it],b[it])}}
    f(a.snr,b.snr);check(a.tileCount==b.tileCount);f(a.luma.read,b.luma.read);f(a.luma.shot,b.luma.shot);f(a.luma.quadratic,b.luma.quadratic);arr(a.luma.correlation,b.luma.correlation);arr(a.chroma.read,b.chroma.read);f(a.chroma.sharedShot,b.chroma.sharedShot);f(a.chroma.sharedQuadratic,b.chroma.sharedQuadratic);arr(a.chroma.correlation,b.chroma.correlation);compared++
   }
 }
 println("PASS bit-exact measured-noise fit: $compared non-null cases, 360 insufficient-tile cases")
 testBands()
 val noise=MgcChromaNoiseModel.Q14ChromaNoise(floatArrayOf(100f,120f,80f),10f,0.02f,FloatArray(128){1f})
 for(s in listOf(0f,0.5f,1f,2f,4f,8f,16f)){
  val p=MgcChromaNoiseModel.buildPyramidParams(noise,1f,0f,FloatArray(5){s},FloatArray(5){4f})[0,1]
  println("strength=$s read=${p.readCoeff} shot=${p.shotCoeff} quad=${p.quadCoeff} U=${p.scaleU} V=${p.scaleV}")
 }
}
