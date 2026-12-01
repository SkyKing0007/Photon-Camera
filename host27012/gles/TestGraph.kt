package com.hinnka.mycamera.processor.experimentc.original129.raw
import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random
fun main(args:Array<String>){
 println("Actual GLES runner: ${G.init()}")
 val w=256;val h=256;val n=w*h*4
 val source=MgcGlesSurfaces.texture(G.GL_RGBA16F,w,h,"host source"); val target=MgcGlesSurfaces.texture(G.GL_RGBA16F,w,h,"host target")
 val fbo=MgcGlesSurfaces.framebuffer("readback",target)
 val denoise=GlesMgcDenoise();check(Iris26998MgcGpuDenoiseConfig.ensureInitialized(android.content.Context(java.io.File(args[0]))))
 val rng=Random(27008);val seeds=FloatArray(n){rng.nextFloat()*2f-1f}
 fun config(snr:Float,l:Float,c:Float,lb:FloatArray,cb:FloatArray,ob:MgcRawStackNoiseObservation)=Iris26998MgcGpuDenoiseConfig.prepareRawGpuDenoiseConfig(w,h,metadata=RawMetadata(),sourceIsBayer=false,tuningSnr=snr,pass=Iris26998MgcGpuDenoiseConfig.Pass.SABRE_DEFAULT,lumaStrengthScale=l,chromaStrengthScale=c,observedStackNoise=ob,lumaBands1291=lb,chromaBands1291=cb,adjustablePhoto27008=true)
 fun read(tex:Int):FloatArray{G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo);G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,tex,0);check(G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE);val b=ByteBuffer.allocateDirect(n*4).order(ByteOrder.nativeOrder()).asFloatBuffer();G.glReadPixels(0,0,w,h,G.GL_RGBA,G.GL_FLOAT,b);check(G.glGetError()==0);return FloatArray(n).also{b.get(it)}}
 fun dist(a:FloatArray,b:FloatArray)=a.indices.sumOf{abs(a[it]-b[it]).toDouble()}/n
 var cases=0;var failures=0
 for(snr in listOf(3.5f,9f,36f)){
  val input=FloatArray(n){i->val x=(i/4)%w;val y=(i/4)/w;val c=i%4;val base=.12f+.10f*x/w+.06f*y/h;val texture=.02f*sin(x*.45f)+.018f*cos(y*.31f)+.006f*sin(x*2.4f+y*1.7f)+.016f*sin(x*.036f+y*.049f)+.012f*cos(y*.018f);val color=.025f*sin(x*.09f+y*.13f)*(c-1);if(c==3)1f else (base+texture+color+seeds[i]*(.16f/snr)+.015f*sin(x*.3f+y*.15f)*(c-1)).coerceIn(.005f,.95f)}
  G.glBindTexture(G.GL_TEXTURE_2D,source);G.glTexSubImage2D(G.GL_TEXTURE_2D,0,0,0,w,h,G.GL_RGBA,G.GL_FLOAT,java.nio.FloatBuffer.wrap(input));G.glBindTexture(G.GL_TEXTURE_2D,0);check(G.glGetError()==0)
  val actual=read(source)
  val obs=checkNotNull(denoise.observeRawStackNoise(source,w,h,RawMetadata(),MgcDenoiseTiming(true)))
  println("measured input SNR=${obs.snr} tiles=${obs.tileCount} nominal=$snr")
  // Use the observed RAW noise coefficients, and explicitly exercise three representative tuning nodes.
  val measured=obs
  val ones=FloatArray(5){1f};val zeros=FloatArray(5)
  fun run(l:Float,c:Float,lb:FloatArray=ones,cb:FloatArray=ones):FloatArray{val cfg=config(measured.snr,l,c,lb,cb,measured)?:return actual.copyOf();denoise.render(source,target,w,h,0,0,w,h,cfg);return read(target).also{check(it.all(Float::isFinite));cases++}}
  check(run(0f,0f).contentEquals(actual));check(run(1f,1f,zeros,zeros).contentEquals(actual));check(run(0f,1f,zeros,ones).contentEquals(run(0f,1f)));check(run(1f,0f,ones,zeros).contentEquals(run(1f,0f)))
  for(channel in 0..1){
   val base=if(channel==0)run(1f,0f)else run(0f,1f)
   var prev=actual
   for(s in listOf(.5f,1f,2f)){val res=if(channel==0)run(s,0f)else run(0f,s);val d=dist(prev,res);println("SNR=$snr channel=$channel master=$s diff=$d");if(d==0.0)failures++;prev=res}
   for(b in 0..4){
    var prevBand:FloatArray?=null
    for(v in listOf(0f,.5f,1f,4f,16f)){
     val bands=ones.copyOf();bands[b]=v
     val out=if(channel==0)run(1f,0f,bands,ones)else run(0f,1f,ones,bands)
     val d=dist(base,out);val step=prevBand?.let{dist(it,out)};println("SNR=$snr channel=$channel band=${b+1} value=$v diffFromDefault=$d step=$step")
     if(v==1f)check(d==0.0) else if(d==0.0)failures++
     if(step==0.0)failures++
     prevBand=out
    }
   }
  }
  // Both components active exercises reuse of padded initial YUV scratch.
  val combined=run(1f,1f);check(dist(combined,actual)>0);println("combined diff=${dist(combined,actual)}")
 }
 println("GLES execution cases=$cases nonresponsive comparisons=$failures")
 denoise.release();MgcGlesSurfaces.deleteFramebuffers(fbo);MgcGlesSurfaces.deleteTextures(source,target)
 check(failures==0){"Some GPU output comparisons did not respond"}
}
