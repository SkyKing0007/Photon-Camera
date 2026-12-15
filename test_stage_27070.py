#!/usr/bin/env python3
"""Compile actual diagnostic stage methods against a bounded host GL mock, never production GPU validation."""
import pathlib,sys,subprocess,tempfile
root=pathlib.Path(sys.argv[1]);s=next((root/'app/src').rglob('Iris27024StageDump.kt')).read_text()
stage=s[s.index('    private fun stage('):s.index('    fun buffer(')]
raster=s[s.index('    fun capture('):s.index('    private fun captureRegion(')]
bitmap=s[s.index('    fun bitmap('):s.index('    fun file(')]
code='''import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
object GLES30 {const val GL_RGBA=6408;const val GL_RGBA_INTEGER=36249;const val GL_HALF_FLOAT=5131;const val GL_FLOAT=5126;const val GL_UNSIGNED_SHORT=5123;const val GL_UNSIGNED_INT=5125;const val GL_UNSIGNED_BYTE=5121}
class Bitmap(val width:Int,val height:Int,val config:Config=Config.ARGB_8888){
 enum class Config {ARGB_8888, OTHER}
 val byteCount=width*height*4;val rowBytes=width*4;val colorSpace="sRGB"
 fun getPixels(p:IntArray,off:Int,stride:Int,x:Int,y:Int,w:Int,h:Int){for(j in 0 until h)for(i in 0 until w)p[off+j*stride+i]=0xff000000.toInt() or ((y+j)*width+x+i)}
 fun copyPixelsToBuffer(b:ByteBuffer){repeat(width*height){b.putInt(0)}}
}
class Stage(val dir:File){
 val manifest=ArrayList<String>();val stageHashes27070=HashMap<String,String>();var bytes=0L;var sequence=0
 val MAX_BYTES=2048L*1024;val RESERVE_BYTES=0L
 var rejectHalf=false;var rejectAll=false
 fun captureRegion(name:String,texture:Int,fullTextureW:Int,fullTextureH:Int,x:Int,y:Int,width:Int,height:Int,format:Int,type:Int,bpp:Int,originX:Int,originY:Int,spanW:Int,spanH:Int,fullW:Int,fullH:Int,replay:Boolean=false,finalReplay27037:Boolean=false){
  check(x==0&&y==0&&width==fullTextureW&&height==fullTextureH)
  stage(name,width.toLong()*height*bpp,"test raster",replay,finalReplay27037){out->
   if(rejectAll||(rejectHalf&&type==GLES30.GL_HALF_FLOAT)){out.write(1);error("simulated GL failure")}
   for(i in 0 until width*height*bpp)out.write(i and 255)
  }
 }
'''+stage+raster+bitmap+'''
}
fun main(args:Array<String>){
 val dir=File(args[0]);dir.mkdirs();val s=Stage(dir)
 s.capture("profile",1,32,16);check(s.bytes==4096L);check(File(dir,"0001_profile.bin").readBytes().contentEquals(ByteArray(4096){it.toByte()}))
 s.rejectHalf=true;s.capture("fallback",1,16,8);check(s.bytes==6144L);check(!File(dir,"0002_fallback.bin").exists());check(File(dir,"0003_fallback_expanded.bin").length()==2048L);check(s.manifest.none{it.startsWith("SKIPPED")})
 s.rejectAll=true;s.capture("missing",1,8,8);check(s.bytes==6144L);check(s.manifest.last().startsWith("SKIPPED"));s.rejectAll=false
 s.rejectHalf=false;s.capture("cap",1,1024,512);check(s.bytes==6144L);check(s.manifest.last().contains("scratch limit"))
 s.bitmap("exact_pre_jpeg_sdr",Bitmap(64,70));val f=dir.listFiles()!!.single{it.name.endsWith("exact_pre_jpeg_sdr.bin")};val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN);check(f.length()==64L*70*4);for(i in 0 until 64*70)check(b.int==(0xff000000.toInt() or i))
 check(s.stageHashes27070[f.name]==java.security.MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString(""){"%02x".format(it)})
 println("PASS actual stage methods: full raster, half fallback, failure cleanup, capacity, full bitmap, SHA (host GL mock)")
}
'''
with tempfile.TemporaryDirectory() as d:
 t=pathlib.Path(d);(t/'Test.kt').write_text(code);subprocess.run(['kotlinc',str(t/'Test.kt'),'-nowarn','-include-runtime','-d',str(t/'test.jar')],check=True);subprocess.run(['java','-jar',str(t/'test.jar'),str(t/'stage')],check=True)
