#!/usr/bin/env python3
"""Exact prior/current execution, static transport invariants, no device timing claim."""
from pathlib import Path
import hashlib, tempfile, subprocess, re, os
R=Path(__file__).resolve().parent
TMP=R/'.photon_27081_work'
old={p:h for h,p in (l.split('  ') for l in (R/'27088_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
def read(n):
 p=next(p for p in old if p.endswith('/'+n))
 return (R/p).read_text()
def witness(n,tag):
 p=next(p for p in old if p.endswith('/'+n))
 f=TMP/('authority_27088_'+tag)
 assert hashlib.sha256(f.read_bytes()).hexdigest()==old[p],n
 return f.read_text()
fit=read('Iris27047HdrProjectiveFit.java')
cal=read('Iris27023RawCalibration.kt')
tone=read('GpuReferenceGainmapProducer.kt')
baseTone=witness('GpuReferenceGainmapProducer.kt','tone.kt')
# Exact GLSL bodies, preserved finish math and fallback, no new draw/compute/transfer.
old90={p:h for h,p in (l.split('  ') for l in (R/'27090_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
prior90=TMP/'authority_27090_tone.kt'
assert hashlib.sha256(prior90.read_bytes()).hexdigest()==next(h for p,h in old90.items() if p.endswith('/GpuReferenceGainmapProducer.kt'))
before="                float loss=smoothstep(.10,.95,residual);\n                vec3 neutral=mix(rgb,vec3(y),loss*roll);\n                return mix(neutral,vec3(1.),roll);"
after="                // 27091: one continuous luminance-preserving hue ray to white.\n                // No extra grey desaturation for one-channel/censored warm lights.\n                return mix(rgb,vec3(1.),roll);"
old91={p:h for h,p in (l.split('  ') for l in (R/'27091_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
prior91=TMP/'authority_27091_tone.kt'
assert hashlib.sha256(prior91.read_bytes()).hexdigest()==next(h for p,h in old91.items() if p.endswith('/GpuReferenceGainmapProducer.kt'))
t91=prior91.read_text()
a=tone.index('            vec3 terminalWhite27092(');z=tone.index('            // Neutral photographic look',a)
a91=t91.index('            vec3 terminalWhite27088(');z91=t91.index('            // Neutral photographic look',a91)
assert (tone[:a]+t91[a91:z91]+tone[z:]).replace('rgb=terminalWhite27092(rgb,p);','rgb=terminalWhite27088(rgb,p);')==t91
raw91=TMP/'authority_27091_raw.kt'
assert hashlib.sha256(raw91.read_bytes()).hexdigest()==next(h for p,h in old91.items() if p.endswith('/RawOutputPass.kt'))
raw=read('RawOutputPass.kt')
start=raw.index('                    // Keep finite positive scene luminance')
end=raw.index('unpackHalf2x16(word27036).x);return;',start)+len('unpackHalf2x16(word27036).x);return;')
assert raw[:start]+'                    fragColor=vec4(valid27036?scene27036:vec3(0.0),unpackHalf2x16(word27036).x);return;'+raw[end:]==raw91.read_text()
assert t91.count(after)==1 and t91.replace(after,before)==prior90.read_text()
assert re.findall(r'"""(.*?)"""',t91.replace(after,before),re.S)==re.findall(r'"""(.*?)"""',baseTone,re.S)
for name in ('drawQuad(','glDispatchCompute(','glReadPixels(','replayFinalTonePatches27037('):
 assert tone.count(name)==baseTone.count(name),name
assert 'if(Iris27024StageDump.current()!=null || !Iris27008JpegFdNative.available)return false' in tone
assert 'borrowed!=0 && readFinalBitmap27089' in tone and 'copyPixelsFromBuffer(read(packed))' in tone
stack=read('original129/processor/Iris26998GlesMgcRawSpatialStacker.kt')
assert 'reference27089!!.scale.toRawBits()!=scale27089.toRawBits()' in stack
assert 'Iris27024StageDump.current()==null && Iris27073HdrProgramCache.current()!=null' in stack
assert 'transient-=count' in stack and 'finally {\n                    retireShortReference27073(reference27089)' in stack
assert 'retireReference27089()\n                        if(isShort' in stack
cm=read('CMakeLists.txt') if not (R/'app/src/main/cpp/CMakeLists.txt').exists() else (R/'app/src/main/cpp/CMakeLists.txt').read_text()
assert 'target_link_libraries(iris27008cjpeg PRIVATE\n    iris26983_con_turbojpeg' in cm and '-DCMAKE_BUILD_TYPE=RelWithDebInfo' in cm
jpeg=read('Jpeg444ExportEncoder.kt')
baseJpeg=witness('Jpeg444ExportEncoder.kt','jpeg.kt')
normalized=jpeg.replace('            val nativeStart27089=System.nanoTime()\n','').replace('            val nativeMs27089=(System.nanoTime()-nativeStart27089)/1000000\n            val verifyStart27089=System.nanoTime()\n','').replace(' nativeMs=$nativeMs27089 verifyMs=${(System.nanoTime()-verifyStart27089)/1000000}','')
assert normalized==baseJpeg
print('PASS only approved final GLSL change, guarded direct readbacks, capture-local reference lease, pinned optimized codec, timing-only JPEG wrapper')
with tempfile.TemporaryDirectory(prefix='27089-equivalence-') as td:
 t=Path(td)
 def renamed(src,orig,new):
  return re.sub(r'^package .*\n','',src,flags=re.M).replace(orig,new)
 (t/'BaselineFit.java').write_text(renamed(witness('Iris27047HdrProjectiveFit.java','fit.java'),'Iris27047HdrProjectiveFit','BaselineFit'))
 (t/'CandidateFit.java').write_text(renamed(fit,'Iris27047HdrProjectiveFit','CandidateFit'))
 (t/'Bench.java').write_text(r'''import java.nio.*;import java.nio.file.*;import java.util.*;
public class Bench {
 static long[] tb={0,0},tc={0,0};static int cases=0,accepted=0;
 static void verify(float[] p,int w,int h,boolean shortRole) {
  long t=System.nanoTime();var a=BaselineFit.fitGpuMatches(p,w,h,shortRole);tb[0]+=System.nanoTime()-t;
  t=System.nanoTime();var b=CandidateFit.fitGpuMatches(p,w,h,shortRole);tc[0]+=System.nanoTime()-t;
  if(!a.toString().equals(b.toString())||!Arrays.equals(a.homography(),b.homography()))throw new AssertionError(a+" != "+b);
  if(a.accepted){accepted++;t=System.nanoTime();float[] x=BaselineFit.localCensorCertificate(p,a.homography(),w,h,32,24);tb[1]+=System.nanoTime()-t;
  t=System.nanoTime();float[] y=CandidateFit.localCensorCertificate(p,b.homography(),w,h,32,24);tc[1]+=System.nanoTime()-t;
  if(!Arrays.equals(x,y))throw new AssertionError("different local certificate");}cases++;
 }
 public static void main(String[] args)throws Exception{
  for(String file:args){byte[] a=Files.readAllBytes(Path.of(file));float[] p=new float[a.length/4];ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(p);verify(p,2048,1536,true);verify(p,2048,1536,false);}
  int real=cases;
  Random rng=new Random(5151);for(int k=0;k<16;k++){float[] p=new float[32*24*4];for(int i=0;i<768;i++){int o=i*4;float x=(i%32)*64+16+rng.nextFloat()*16,y=(i/32)*64+16+rng.nextFloat()*16;p[o]=x;p[o+1]=y;p[o+2]=x+1+(rng.nextFloat()-.5f)*(k*.16f);p[o+3]=y-2+(rng.nextFloat()-.5f)*(k*.16f);if(rng.nextFloat()<k*.015f){p[o+2]+=5;p[o+3]-=4;}}verify(p,2048,1536,true);}
  System.out.printf("PASS bit-identical homographies, acceptance and full 256x192 certificates: %d real role tests + %d synthetic, %d accepted; fit %.1f -> %.1f ms aggregate, certificate %.1f -> %.1f ms aggregate (host, not device)\n",real,cases-real,accepted,tb[0]/1e6,tc[0]/1e6,tb[1]/1e6,tc[1]/1e6);
 }
}
''')
 subprocess.run(['javac','BaselineFit.java','CandidateFit.java','Bench.java'],cwd=t,check=True)
 args=[]
 if os.environ.get('PHOTON_27089_MATCH_FIXTURES'):args=sorted(str(p.resolve()) for p in Path(os.environ['PHOTON_27089_MATCH_FIXTURES']).rglob('*matches.f32le'))
 subprocess.run(['java','-cp',str(t),'Bench',*args],check=True)
 (t/'Baseline.kt').write_text(renamed(witness('Iris27023RawCalibration.kt','calibration.kt'),'Iris27023RawCalibration','Baseline'))
 (t/'Candidate.kt').write_text(renamed(cal,'Iris27023RawCalibration','Candidate'))
 (t/'CalibrationTest.kt').write_text("""
import kotlin.random.Random
fun verify(a:FloatArray,ratio:Float,w:Int){
 val shot=FloatArray(4){.0002f};val read=FloatArray(4){.000001f}
 val x=Baseline.qualify(a,ratio,shot,read,shot,read,w)
 val y=Candidate.qualify(a,ratio,shot,read,shot,read,w)
 check(x.modes==y.modes)
 val u=x.estimate;val v=y.estimate
 check((u==null)==(v==null))
 if(u!=null&&v!=null){
  check(u.offset.contentEquals(v.offset)&&u.shot.contentEquals(v.shot)&&u.read.contentEquals(v.read)&&u.empiricalRead.contentEquals(v.empiricalRead)&&u.exposureCorrection27030.toRawBits()==v.exposureCorrection27030.toRawBits())
 }
 val a1=Baseline.sharedResponse27036(a,ratio,shot,read,shot,read,w)
 val b1=Candidate.sharedResponse27036(a,ratio,shot,read,shot,read,w)
 check((a1==null)==(b1==null))
 if(a1!=null&&b1!=null)check(a1.offset.contentEquals(b1.offset)&&a1.shot.contentEquals(b1.shot)&&a1.read.contentEquals(b1.read)&&a1.empiricalRead.contentEquals(b1.empiricalRead)&&a1.exposureCorrection27030.toRawBits()==b1.exposureCorrection27030.toRawBits())
}
fun main(){
 val rng=Random(27089)
 for(k in 0 until 64){
  val w=24;val a=FloatArray(w*16*16)
  val ratio=.2f+k%7*.06f
  for(i in 0 until a.size step 4){
   val x=.001f+rng.nextFloat()*.058f
   a[i]=x;a[i+1]=(x/ratio)*(1f+(k%5-2)*.024f)+(k%3-1)*.0001f
   a[i+2]=.0002f*x+.000001f;a[i+3]=.0002f*a[i+1]+.000001f
   if(k%9==0&&i%88==0)a[i]=Float.NaN
  }
  val backup=a.copyOf()
  verify(a,ratio,w);check(a.contentEquals(backup))
 }
 println("PASS 64 exact Kotlin calibration/fallback equivalence and input immutability cases")
}
""")
 subprocess.run(['kotlinc',str(t/'Baseline.kt'),str(t/'Candidate.kt'),str(t/'CalibrationTest.kt'),'-include-runtime','-d',str(t/'cal.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'cal.jar')],check=True)
# Compile the actual new native read function with instrumented Android/GL ABI
# shims. This verifies byte/stride/fallback/error ownership, not a device driver.
native=(R/'app/src/main/cpp/iris27008c_export/jpeg_export_jni.cpp').read_text()
fn=native[native.index('extern "C" JNIEXPORT jint JNICALL\nJava_com_hinnka_mycamera_processor_experimentc_original129_gallery_Iris27008JpegFdNative_readRgba27089'): ]
with tempfile.TemporaryDirectory(prefix='27089-read-') as td:
 t=Path(td)
 pre=r"""
#include <cstdint>
#include <cstring>
#include <cassert>
#include <cstdio>
using JNIEnv=void; using jobject=void*;using jint=int;using jboolean=bool;
using GLint=int;using GLenum=unsigned;
#define JNIEXPORT
#define JNICALL
#define JNI_TRUE true
enum {ANDROID_BITMAP_RESULT_SUCCESS=0,ANDROID_BITMAP_FORMAT_A_8=8,ANDROID_BITMAP_FORMAT_RGBA_8888=1};
enum {GL_PIXEL_PACK_BUFFER_BINDING=1,GL_PACK_ROW_LENGTH,GL_PACK_SKIP_ROWS,GL_PACK_SKIP_PIXELS,GL_PACK_ALIGNMENT,GL_RGBA,GL_UNSIGNED_BYTE,GL_NO_ERROR=0};
struct AndroidBitmapInfo{uint32_t width,height,stride,format,flags;};
struct Bitmap{AndroidBitmapInfo info;unsigned char bytes[64];};
int state[]={0,0,0,0,0,4};int locks=0,unlocks=0,reads=0,lockError=0,unlockError=0;unsigned err=0,readError=0;
int AndroidBitmap_getInfo(JNIEnv*,jobject b,AndroidBitmapInfo*i){*i=((Bitmap*)b)->info;return 0;}
int AndroidBitmap_lockPixels(JNIEnv*,jobject b,void**p){if(lockError)return lockError;locks++;*p=((Bitmap*)b)->bytes;return 0;}
int AndroidBitmap_unlockPixels(JNIEnv*,jobject){unlocks++;return unlockError;}
void glGetIntegerv(int what,GLint*p){*p=state[what];}
GLenum glGetError(){auto x=err;err=0;return x;}
void glReadPixels(int x,int y,int w,int h,int format,int type,void*p){assert(x==0&&y==0&&format==GL_RGBA&&type==GL_UNSIGNED_BYTE);reads++;for(int i=0;i<w*h*4;i++)((unsigned char*)p)[i]=(unsigned char)(i+1);err=readError;}
"""
 main=r"""
#define READ(b,w,h,p) Java_com_hinnka_mycamera_processor_experimentc_original129_gallery_Iris27008JpegFdNative_readRgba27089(nullptr,nullptr,&b,w,h,p)
int main(){
 Bitmap b{{3,2,12,ANDROID_BITMAP_FORMAT_RGBA_8888,0},{}};
 assert(READ(b,3,2,false)==1&&reads==1&&locks==1&&unlocks==1);
 for(int i=0;i<24;i++)assert(b.bytes[i]==i+1);
 assert(b.bytes[24]==0);
 b.info={12,2,12,ANDROID_BITMAP_FORMAT_A_8,0};assert(READ(b,3,2,true)==1&&reads==2);
 b.info.stride=16;assert(READ(b,3,2,true)==0&&reads==2);b.info.stride=12;
 state[1]=1;assert(READ(b,3,2,true)==0&&reads==2);state[1]=0;
 state[2]=4;assert(READ(b,3,2,true)==0&&reads==2);state[2]=0;
 state[5]=8;assert(READ(b,3,2,true)==0&&reads==2);state[5]=4;
 lockError=-1;assert(READ(b,3,2,true)==0&&reads==2);lockError=0;
 err=1;assert(READ(b,3,2,true)==-1&&reads==2);
 readError=1;assert(READ(b,3,2,true)==-1&&reads==3&&locks==unlocks);readError=0;
 unlockError=-1;assert(READ(b,3,2,true)==-1&&reads==4&&locks==unlocks);
 std::puts("PASS actual native read function: exact RGBA and alpha bytes, guard bytes, stride/PBO/packing/lock fallback and failed-read cleanup");
}
"""
 (t/'read.cpp').write_text(pre+fn+main)
 subprocess.run(['g++','-std=c++17','-Wall','-Wextra','-Werror',str(t/'read.cpp'),'-o',str(t/'read')],check=True)
 subprocess.run([str(t/'read')],check=True)
