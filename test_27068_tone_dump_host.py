#!/usr/bin/env python3
"""Compile the exact staging and full-raster selection methods against a mock GL boundary."""
import pathlib,subprocess,tempfile
R=pathlib.Path(__file__).resolve().parent
s=next((R/'app/src/main/java').rglob('Iris27024StageDump.kt')).read_text()
stage=s[s.index('    private fun stage('):s.index('    fun buffer(')]
raster=s[s.index('    private fun fullToneRaster27065('):s.index('    // The bytes are the actual texture values',s.index('    private fun fullToneRaster27065('))]
bitmap=s[s.index('    fun bitmap('):s.index('    fun file(')]
# Use the exact staging implementation with a small configurable host-only capacity,
# not the Android GPU. Simulate normal RGBA16F and float fallback and compare bytes.
code='''import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
object GLES30 {const val GL_RGBA=6408;const val GL_HALF_FLOAT=5131;const val GL_FLOAT=5126}
class Bitmap(val width:Int,val height:Int,val config:Config=Config.ARGB_8888){
 enum class Config {ARGB_8888, OTHER}
 val byteCount=width*height*4;val rowBytes=width*4;val colorSpace="sRGB"
 fun getPixels(p:IntArray,off:Int,stride:Int,x:Int,y:Int,w:Int,h:Int){for(j in 0 until h)for(i in 0 until w)p[off+j*stride+i]=0xff000000.toInt() or ((y+j)*width+x+i)}
 fun copyPixelsToBuffer(b:ByteBuffer){repeat(width*height){b.putInt(0)}}
}
class Stage(val dir:File,val fullTone27065:Boolean=true){
 val manifest=ArrayList<String>();var bytes=0L;var replayRawBytes27036=0L;var finalReplayBytes27037=0L;var rawWitnessBytes27058=0L;var toneReplayBytes27065=0L;var sequence=0
 val MAX_TONE_REPLAY_BYTES27065=1024L*1024;val MAX_RAW_WITNESS_BYTES27058=1024L;val FINAL_REPLAY_RESERVE27037=1024L;val maxReplayBytes27038=2048L;val MAX_BYTES=2048L*1024;val RESERVE_BYTES=0L
 var rejectHalf=false;var rejectAll=false
 fun captureRegion(name:String,texture:Int,fullTextureW:Int,fullTextureH:Int,x:Int,y:Int,width:Int,height:Int,format:Int,type:Int,bpp:Int,originX:Int,originY:Int,spanW:Int,spanH:Int,fullW:Int,fullH:Int,replay:Boolean=false,finalReplay27037:Boolean=false,toneReplay27065:Boolean=false){
  stage(name,width.toLong()*height*bpp,"test raster",replay,finalReplay27037,toneReplay27065=toneReplay27065){out->
   if(rejectAll||(rejectHalf&&type==GLES30.GL_HALF_FLOAT)){out.write(1);error("simulated GL failure")}
   for(i in 0 until width*height*bpp)out.write(i and 255)
  }
 }
'''+stage+raster+bitmap+'''
 fun run(name:String,w:Int,h:Int){fullToneRaster27065(name,1,w,h,6408,5131,8)}
}
fun main(args:Array<String>){
 val dir=File(args[0]);dir.mkdirs();val s=Stage(dir)
 s.run("profile",32,16);check(s.toneReplayBytes27065==4096L);check(File(dir,"0001_profile.bin").readBytes().contentEquals(ByteArray(4096){it.toByte()}))
 s.rejectHalf=true;s.run("fallback",16,8);check(s.toneReplayBytes27065==6144L);check(!File(dir,"0002_fallback.bin").exists());check(File(dir,"0003_fallback_float32.bin").length()==2048L)
 s.rejectAll=true;s.run("missing",8,8);check(s.toneReplayBytes27065==6144L);check(s.manifest.last().contains("full tone raster unavailable; replay not certified"));s.rejectAll=false
 s.rejectHalf=false;s.run("cap",512,512);check(s.toneReplayBytes27065==6144L);check(s.manifest.last().contains("full tone raster unavailable"))
 s.bitmap("exact_pre_jpeg_sdr",Bitmap(64,70));val f=dir.listFiles()!!.single{it.name.endsWith("exact_pre_jpeg_sdr_full27065.bin")};val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);check(f.length()==64L*70*4);for(i in 0 until 64*70)check(b.int==0xff000000.toInt() or i)
 check(s.bytes==0L&&s.rawWitnessBytes27058==0L&&s.finalReplayBytes27037==0L)
 println("PASS actual Kotlin full-tone stage bytes, streamed bitmap, half fallback, failure cleanup, bounded capacity and separate legacy budget (host GL stub only)")
}
'''
# Kotlin precedence around bitwise or is explicit in assertions.
code=code.replace('check(b.int==0xff000000.toInt() or i)','check(b.int==(0xff000000.toInt() or i))')
with tempfile.TemporaryDirectory() as td:
 t=pathlib.Path(td);(t/'Test.kt').write_text(code)
 subprocess.run(['kotlinc',str(t/'Test.kt'),'-nowarn','-include-runtime','-d',str(t/'test.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'test.jar'),str(t/'staged')],check=True)
