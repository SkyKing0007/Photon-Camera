from pathlib import Path
import re, subprocess, itertools
import tempfile
R=Path(__file__).resolve().parent
p=R/'app/src/main/cpp/iris26985c_lkr2420/tools/lkr-lite/src/main/cpp'
tmp=tempfile.TemporaryDirectory();a=Path(tmp.name)
s=(p/'lkrl_solver.cpp').read_text(); f=s[s.index('static bool MeasureDctNoiseSpectrum'):s.index('bool LiteSolver::denoiseDct(')]
struct=s[s.index('struct DctPush {'):s.index('// float -> IEEE half')]
ph=(p/'lkrl_phase.cpp').read_text(); ph=ph[ph.index('static float PhaseGuideCost'):ph.index('void PhaseSearch::rank(')]
hdr=(p/'lkrl_phase.h').read_text(); print(re.findall(r'kSide\s*=\s*[^;]+',hdr))
source='''#include <vector>
#include <array>
#include <algorithm>
#include <cmath>
#include <cassert>
#include <cstdint>
#include <cstdio>
#include <limits>
#include <random>
#include <cstddef>
class PhaseSearch {public: static constexpr int kSide=128,kPixels=kSide*kSide; static float cost_at(const float*,uint32_t,float,float);};
'''+struct+f+ph+'''
int main(){
 const int H=128,W=128,N=H*W; float wb[3]={1,1,1}, shape[64];
 std::vector<float> im(3*N,.3f),ns(N,1.f);
 assert(MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,.0001f,shape));
 assert(shape[0]==0); for(float a:shape) assert(a>=0 && a<.00001f);
 puts("PASS constant / DC preservation");
 for(int c=0;c<3;++c)for(int y=0;y<H;++y)for(int x=0;x<W;++x)im[c*N+y*W+x]=.3f+.01f*std::cos(3.141592653589793*(2*(x%8)+1)*6/16);
 assert(MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,.0001f,shape));
 assert(shape[6]>25.f && shape[6]<35.f); for(int i=1;i<64;++i)if(i!=6)assert(shape[i]<1e-5f);
 puts("PASS isolated horizontal frequency / coefficient indexing");
 for(int c=0;c<3;++c)for(int y=0;y<H;++y)for(int x=0;x<W;++x)im[c*N+y*W+x]=.3f+.02f*std::cos(3.141592653589793*(2*(y%8)+1)*5/16);
 assert(MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,.0001f,shape)); assert(shape[40]>120 && shape[40]<135);
 puts("PASS vertical frequency / amplitude scaling");
 std::fill(ns.begin(),ns.end(),2.f);assert(!MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,.0001f,shape));for(float a:shape)assert(a==0);
 puts("PASS reject entirely lost-frame support");
 std::fill(ns.begin(),ns.end(),1.f);assert(!MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,0,shape));
 std::fill(im.begin(),im.end(),std::numeric_limits<float>::quiet_NaN());assert(!MeasureDctNoiseSpectrum(im,H,W,wb,&ns,0,1,.0001f,shape));
 puts("PASS zero noise model and nonfinite samples");
 std::vector<float> g(2*128*128);auto field=[](int x,int y){return float(.4*sin(.113*x+.17*y)+.3*cos(.21*x-.07*y)+.2*sin(.19*x+.37*y));};
 for(int y=0;y<128;++y)for(int x=0;x<128;++x){g[y*128+x]=field(x,y);g[128*128+y*128+x]=field(x-6,y+3)+.12f;}
 assert(PhaseSearch::cost_at(g.data(),1,6,-3)<1e-6f);assert(PhaseSearch::cost_at(g.data(),1,0,0)>.01f);
 assert(std::isinf(PhaseSearch::cost_at(g.data(),1,20,0)));assert(std::isinf(PhaseSearch::cost_at(g.data(),0,0,0)));
 puts("PASS phase displacement / exposure offset / range guards");
 for(float x:{-19.f,19.f})for(float y:{-19.f,19.f})assert(std::isfinite(PhaseSearch::cost_at(g.data(),1,x,y)));
 puts("PASS phase cost edge bounds");
 printf("PASS DctPush %zu-byte actual layout\\n",sizeof(DctPush));
}
'''
(a/'test_actual_new.cpp').write_text(source)
subprocess.run(['g++','-std=c++17','-O2','-fsanitize=address,undefined','-fno-omit-frame-pointer',str(a/'test_actual_new.cpp'),'-o',str(a/'test_actual_new')],check=True)
subprocess.run([str(a/'test_actual_new')],check=True)
shader=(p/'shaders/rescue_apply.comp').read_text(); med=shader[shader.index('float median9'):shader.index('void main')]; pairs=[tuple(map(int,x)) for x in re.findall(r'S2\((\d+),\s*(\d+)\)',med)]; assert len(pairs)==19
for bits in itertools.product((0,1),repeat=9):
 v=list(bits)
 for i,j in pairs:v[i],v[j]=min(v[i],v[j]),max(v[i],v[j])
 assert v[4]==sorted(bits)[4]
print('PASS exact shader median network: all 512 binary inputs (zero-one principle)')

# Actual adaptive Photo helpers: same existing host test slot.
host27028='package com.hinnka.mycamera.processor.experimentc.original129.raw\nimport com.hinnka.mycamera.processor.experimentc.original129.processor.Iris27027SharpenSupport\nimport kotlin.math.abs\nfun main() {\n    val m=Iris27027AdaptiveMetering\n    val empty=Iris27027AdaptiveMetering.Target(4000,3000,emptyList())\n    fun rgb(centre:Float,edge:Float)=FloatArray(64*64*3){ i -> val x=i/3%64; val y=i/3/64; if(x in 20..43 && y in 20..43) centre else edge }\n    fun plan(rgb:FloatArray,t:Iris27027AdaptiveMetering.Target=empty,ev:Float=0f,short:Float=1f,long:Float=2f)=m.plan(rgb,64,64,t,1f,short,long,2f,.1f,4f,8f,ev)\n    check(plan(rgb(.3f,.3f))==null)\n    check(plan(rgb(.01f,.01f))==null)\n    check(plan(rgb(.15f,.65f),ev=.5f)==null)\n    val face=Iris27027AdaptiveMetering.Target(4000,3000,listOf(Iris27027AdaptiveMetering.Region(.32f,.32f,.68f,.68f,1f,Iris27027AdaptiveMetering.Kind.FACE)))\n    val f=checkNotNull(plan(rgb(.15f,.65f),face));check(f.longTet>2f && f.longTet<=2.298f && f.shortTet<=1f)\n    val spot=Iris27027AdaptiveMetering.Target(4000,3000,listOf(Iris27027AdaptiveMetering.Region(.32f,.32f,.68f,.68f,1f,Iris27027AdaptiveMetering.Kind.SPOT)))\n    val s=checkNotNull(plan(rgb(.8f,.3f),spot));check(s.longTet<2f && s.longTet>=1.74f)\n    val h=checkNotNull(plan(rgb(.3f,1f)));check(h.shortTet in .87f.. .9f && h.longTet/h.shortTet<=8f)\n    check(m.plan(FloatArray(12),2,2,empty,1f,1f,2f,2f,.1f,4f,8f,0f)==null)\n    val r=FloatArray(16){if(it%4==3) .2f else .01f};val sh=FloatArray(16){if(it%4==3) 4f else .01f};sh[3]=1f;r[5]=.09f\n    val map=checkNotNull(Iris27027SharpenSupport.fromMeasured(2,2,4000,3000,r,sh,.01f,.01f));val a=map.values()\n    check(abs(a[0]-.25f)<1e-6 && a[1]<a[2] && a[2]==1f && a[3]==1f)\n    a[2]=0f;check(map.values()[2]==1f)\n    check(Iris27027SharpenSupport.fromMeasured(2,2,4000,3000,FloatArray(16){Float.NaN},sh,.01f,.01f)==null)\n    val dark=checkNotNull(plan(rgb(.075f,.65f),face));check(dark.subjectRecoveryEv27028 in .01f.. .45f)\n    check(Iris27028SdrPolicy.preserveSubjectExposure(-.6f,.45f) in -.151f.. -.149f)\n    check(Iris27028SdrPolicy.preserveSubjectExposure(-.1f,.45f)==0f)\n    check(Iris27028SdrPolicy.preserveSubjectExposure(.2f,.45f)==.2f)\n    val safe=floatArrayOf(1f,1f,1f,1f);check(Iris27028SdrPolicy.monotonicGainRows(safe,4)==null)\n    val input=floatArrayOf(2f,2f,.4f,.1f,1f,1f,1f,1f);val saved=input.copyOf()\n    val fixed=checkNotNull(Iris27028SdrPolicy.monotonicGainRows(input,4));check(input.contentEquals(saved));check(fixed[0]==input[0] && fixed[1]==input[1]);check(fixed.copyOfRange(4,8).contentEquals(saved.copyOfRange(4,8)))\n    for(i in 2..3)check(fixed[i].toDouble()+i.toDouble()*(fixed[i]-fixed[i-1])>=0.0)\n    check(Iris27028SdrPolicy.monotonicGainRows(floatArrayOf(Float.NaN,1f,1f,1f),4)==null)\n    val probe=ArrayList<Float>()\n    fun witness(x:Float,c:Float,f:Float){probe.addAll(listOf(x,c,c,f))}\n    repeat(32){witness(.001f+it*.000001f,.68f,0f);witness(.002f+it*.000002f,.81f,0f);witness(.008f+it*.0001f,.96f,0f)}\n    repeat(8){witness(-1.015f,.98f,1f)};witness(.05f,.99f,0f)\n    val shoulder=checkNotNull(Iris27028SdrPolicy.planCaptureHighlight27032(probe.toFloatArray()));check(shoulder.sceneShoulder27042 && shoulder.x.toList().zipWithNext().all{it.first<it.second})\n    val hdr=checkNotNull(Iris27028SdrPolicy.planHdrShoulder27042(probe.toFloatArray()));check(hdr[0]>0f && hdr[1]>hdr[0] && hdr[2]>hdr[1])\n    check(Iris27028SdrPolicy.planHdrShoulder27042(floatArrayOf(-1f,1f,1f,1f))==null)\n    println("PASS measured scene shoulder and censored display-white policy")\n    println("PASS adaptive metering/support, bounded face recovery and monotonic PGTM helper cases")\n}\n'
(a/'host27028.kt').write_text(host27028)
k=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
(a/'MapStub.kt').write_text('package com.hinnka.mycamera.processor.experimentc.original129.raw\n// Host platform boundary fixture; actual numerical plan and ACR3 are compiled unchanged.\ndata class DngProfileGainTableMap(val mapPointsV:Int,val mapPointsH:Int,val mapSpacingV:Double,val mapSpacingH:Double,val mapOriginV:Double,val mapOriginH:Double,val mapPointsN:Int,val mapInputWeights:FloatArray,val gamma:Float,val gains:FloatArray){val isValid get()=gains.size==mapPointsV*mapPointsH*mapPointsN && gains.all{it.isFinite()&&it>0}}\n')
subprocess.run(['kotlinc',str(k/'raw/ACR3Curve.kt'),str(a/'MapStub.kt'),str(k/'processor/Iris27027SharpenSupport.kt'),str(k/'raw/Iris27027AdaptiveMetering.kt'),str(k/'raw/Iris27028SdrPolicy.kt'),str(a/'host27028.kt'),'-include-runtime','-d',str(a/'host27028.jar')],check=True)
subprocess.run(['java','-jar',str(a/'host27028.jar')],check=True)

# 27030 capture selection, empirical calibration and conservative shader equation cases.
j=R/'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc/Iris27020CAuxiliaryPolicy.java'
(a/'Capture27030.java').write_text('''import java.nio.*;import java.nio.file.*;import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy;
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryRendezvous;
public class Capture27030 {
 static Iris27020CAuxiliaryPolicy.Evidence measure(ByteBuffer b,int w,int h){return Iris27020CAuxiliaryPolicy.measure(b,w*2,0,0,w,h,1023,new float[]{64,64,64,64});}
 static void ok(boolean v){if(!v)throw new AssertionError();}
 static void exposure27056(){
 var raw=ByteBuffer.allocate(32*32*2).order(ByteOrder.nativeOrder());for(int y=0;y<32;y++)for(int x=0;x<32;x++)raw.putShort((short)(x<8?1023:66));raw.flip();
 var e=Iris27020CAuxiliaryPolicy.measure(raw,64,0,0,32,32,1023,new float[]{64,64,64,64});
 var noise=new Iris27020CAuxiliaryPolicy.Noise(2140,new double[]{.01,.01,.01,.01},new double[]{.001,.001,.001,.001});
 var p=Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,20000000,2140,15,1000,50,16000,5,e,noise);
 var s=p.auxiliary.stream().filter(x->x.role==Iris27020CAuxiliaryPolicy.Role.HIGHLIGHT_SHORT&&x.shutterNs==2500000).findFirst().orElseThrow();
 var g=p.auxiliary.stream().filter(x->x.role==Iris27020CAuxiliaryPolicy.Role.SHADOW_GAIN).findFirst().orElseThrow();
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,1070))==true);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,1069))==true);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,1400))==true);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,500))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,2141))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2500000,0))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,-1,1070))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,s,2800000,1070))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,g,20000000,g.iso-1))==true);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,g,20000000,2140))==false);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,g,19999999,g.iso))==false);
 var q=Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,20000000,2140,15,1000,50,16000,5,e,noise);
 ok((Iris27020CAuxiliaryPolicy.actualMatches(p,q.auxiliary.get(0),2500000,1069))==false);
 try(var j=new Iris27020CAuxiliaryRendezvous<String,String>(p,x->{})){ok((j.start(s,123,4))==true);ok((j.total(s,124,4,2500000,1069,"metadata",true))==false);ok((j.total(s,123,5,2500000,1069,"metadata",true))==false);ok((j.total(s,123,4,2500000,1069,"metadata",true))==true);}
 try(var j=new Iris27020CAuxiliaryRendezvous<String,String>(p,x->{})){ok((j.start(s,123,4))==true);ok((j.total(s,123,4,2500000,1070,"metadata",false))==false);}

 System.out.println("PASS 27056 18 actual exposure/immutable ticket/calibration fixtures");
 }
 public static void main(String[] args)throws Exception {
 exposure27056();
 int w=1024,h=768; ByteBuffer b=ByteBuffer.allocate(w*h*2).order(ByteOrder.nativeOrder());for(int i=0;i<w*h;i++)b.putShort(i*2,(short)100);
 ok(!measure(b,w,h).localHighlight);b.putShort((22*w+18)*2,(short)1023);ok(!measure(b,w,h).localHighlight);
 for(int y=22;y<24;y++)for(int x=18;x<22;x++)b.putShort((y*w+x)*2,(short)1023);
 var e=measure(b,w,h);ok(e.localHighlight&&e.clippedShare<.002);
 var n=new Iris27020CAuxiliaryPolicy.Noise(100,new double[]{.001,.001,.001,.001},new double[]{.00001,.00001,.00001,.00001});
 var p=Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,8000000,100,15,1000,1600,5,e,n);ok(p.auxiliary.size()==5);ok(p.auxiliary.get(0).shutterNs==2000000&&p.auxiliary.get(1).shutterNs==500000);for(int i=2;i<5;i++)ok(p.auxiliary.get(i).shutterNs==8000000&&p.auxiliary.get(i).iso>100);
 var adaptive=Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,8000000,100,15,1000,50,1600,5,e,n);ok(adaptive.auxiliary.get(0).iso==50&&adaptive.auxiliary.get(0).shutterNs==4000000);ok(adaptive.auxiliary.get(1).iso==50&&adaptive.auxiliary.get(1).shutterNs==1000000);
 var S=Iris27020CAuxiliaryPolicy.Role.HIGHLIGHT_SHORT;var G=Iris27020CAuxiliaryPolicy.Role.SHADOW_GAIN;
 long ss=8333333;int iso=362;
 ok(Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,S,4166666,181));
 ok(Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,S,2083333,181));
 for(int i=0;i<3;i++)ok(Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,G,ss,3200));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,S,ss,181));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,S,4166666,363));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,S,1000,181));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,G,ss/2,3200));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,G,ss,iso));
 ok(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27041(ss,iso,null,ss,iso));
 for(var req:adaptive.auxiliary)ok(Iris27020CAuxiliaryPolicy.actualMatches(adaptive,req,req.shutterNs,req.iso));
 System.out.println("PASS 27040 recorded 2 SHORT + 3 LONG physical exposure regression and invalid role negatives");
 ok(Iris27020CAuxiliaryPolicy.planWithGainProbe(false,true,8000000,100,15,1000,1600,5,e,n).auxiliary.isEmpty());
 ok(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,8000000,100,15,1000,1600,1,e,n).auxiliary.size()==1);
 ok(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,8000000,100,15,5000000,1600,5,e,n).auxiliary.stream().noneMatch(r->r.role==Iris27020CAuxiliaryPolicy.Role.HIGHLIGHT_SHORT));
 if(args.length>0){var ar=measure(ByteBuffer.wrap(Files.readAllBytes(Path.of(args[0]))),4096,3072);ok(ar.localHighlight);System.out.println("PASS supplied ArkCam base RAW coherent highlight "+ar.clippedShare);}
 System.out.println("PASS actual capture policy small coherent highlight/hot pixel/physical shutter/slot/manual and same-shutter gain guards");
 }}''')
subprocess.run(['javac','--release','17','-d',str(a),str(j),str(j.with_name('Iris27020CAuxiliaryRendezvous.java')),str(a/'Capture27030.java')],check=True)
subprocess.run(['java','-cp',str(a),'Capture27030'],check=True)
# Actual 27041 ingress: compile the production Java policy/contract and Kotlin RawBurst.
# Android metadata transport is represented by typed, immutable host stubs only.
contract=j.with_name('Iris26972CContract.java')
subprocess.run(['javac','--release','17','-d',str(a),str(contract)],check=True)
(a/'Camera2IngressStub.kt').write_text('''package android.hardware.camera2
open class CaptureResult(private val values:Map<Key<*>,Any>){
 class Key<T>
 @Suppress("UNCHECKED_CAST") fun <T> get(key:Key<T>):T?=values[key] as T?
 companion object {val SENSOR_TIMESTAMP=Key<Long>();val SENSOR_EXPOSURE_TIME=Key<Long>();val SENSOR_SENSITIVITY=Key<Int>()}
}
class TotalCaptureResult(values:Map<CaptureResult.Key<*>,Any>):CaptureResult(values)
''')
(a/'MetadataIngressStub.kt').write_text('''package com.hinnka.mycamera.processor
internal object Iris26972CPhysicalRawMetadata {
 class Frozen(val physicalCameraId:String,val frameNumber:Long,val sensorTimestampNs:Long,val exposureTimeNs:Long,val sensitivityIso:Int,val cfaPattern:Int=0,val sensorWhiteLevel:Int=1023){
  val exposureProduct:Double get()=exposureTimeNs.toDouble()*sensitivityIso.toDouble()
 }
}
''')
(a/'RawIngress27041.kt').write_text('''package com.hinnka.mycamera.processor.experimentc
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import com.hinnka.mycamera.processor.Iris26972CPhysicalRawMetadata
import com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Role
import java.nio.ByteBuffer
fun main(){
 val ss=8333333L;val iso=362;val ref=100000L;val p=Iris26972CContract.freeze("2",15,false,ref)
 fun frame(i:Int,t:Long,iso:Int,role:Role?=null,lens:String="2",ts:Long=ref+i*1000,actualIso:Int=iso,cfa:Int=0):Iris26975COriginalRawBurst.Frame{
  val m=Iris26972CPhysicalRawMetadata.Frozen(lens,i.toLong(),ts,t,iso,cfa)
  val result=TotalCaptureResult(mapOf(CaptureResult.SENSOR_TIMESTAMP to ts,CaptureResult.SENSOR_EXPOSURE_TIME to t,CaptureResult.SENSOR_SENSITIVITY to actualIso))
  return Iris26975COriginalRawBurst.Frame(m,result,result,16,16,0,0,16,16,ByteBuffer.allocateDirect(512),role)
 }
 val normal=(listOf(0)+(6..19)).map{frame(it,ss,iso)}
 val aux=listOf(frame(1,4166666,181,Role.HIGHLIGHT_SHORT),frame(2,2083333,181,Role.HIGHLIGHT_SHORT))+(3..5).map{frame(it,ss,3200,Role.SHADOW_GAIN)}
 fun validate(n:List<Iris26975COriginalRawBurst.Frame>,x:List<Iris26975COriginalRawBurst.Frame>)=Iris26975COriginalRawBurst.create("2",ref,n,x).validateAgainst(p)
 validate(normal,emptyList())
 fun rejects(n:List<Iris26975COriginalRawBurst.Frame>,x:List<Iris26975COriginalRawBurst.Frame>){check(runCatching{validate(n,x)}.exceptionOrNull() is IllegalArgumentException)}
 rejects(normal,listOf(frame(1,ss,181,Role.HIGHLIGHT_SHORT)))
 rejects(normal,listOf(frame(1,ss/2,3200,Role.SHADOW_GAIN)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,lens="0")))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,actualIso=182)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,cfa=1)))
 rejects(normal,aux+aux.first());rejects(normal.dropLast(1),aux)
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref)))
 // Exact reported metadata (physical Camera2 results represented by immutable host stubs).
 val recordedNormal=listOf(frame(197,8333000L,178,null,ts=2850451847254023L),frame(203,8333000L,178,null,ts=2850452412819648L),frame(204,8333000L,178,null,ts=2850452446088190L),frame(205,8333000L,178,null,ts=2850452479356732L),frame(206,8333000L,178,null,ts=2850452512625273L),frame(207,8333000L,178,null,ts=2850452545893815L),frame(208,8333000L,178,null,ts=2850452579162357L),frame(209,8333000L,178,null,ts=2850452597259077L),frame(210,8333000L,178,null,ts=2850452622439702L),frame(211,8333000L,178,null,ts=2850452648564440L),frame(212,8333000L,178,null,ts=2850452667605065L),frame(213,8333000L,178,null,ts=2850452686645482L),frame(214,8333000L,178,null,ts=2850452705686107L),frame(215,8333000L,178,null,ts=2850452724726732L),frame(216,8333000L,178,null,ts=2850452757995273L))
 val recordedAux=listOf(frame(198,4166500L,89,Role.HIGHLIGHT_SHORT,ts=2850452117565091L),frame(199,1041625L,89,Role.HIGHLIGHT_SHORT,ts=2850452153958288L),frame(200,8333000L,2848,Role.SHADOW_GAIN,ts=2850452179940065L),frame(201,8333000L,2848,Role.SHADOW_GAIN,ts=2850452213208607L),frame(202,8333000L,2848,Role.SHADOW_GAIN,ts=2850452246477148L))
 val rt=recordedNormal.first().metadata.sensorTimestampNs
 val recordedPlan=Iris26972CContract.freeze("2",15,false,rt)
 val recorded=Iris26975COriginalRawBurst.create("2",rt,recordedNormal,recordedAux)
 recorded.validateAgainst(recordedPlan)
 validate(normal,aux)
 val partial=recordedNormal.take(2);Iris26975COriginalRawBurst.create("2",rt,partial,recordedAux).validateAgainst(Iris26972CContract.freeze("2",2,false,rt))
 Iris26975COriginalRawBurst.create("2",rt,recordedNormal).validateAgainst(Iris26972CContract.freeze("2",15,true,rt))
 check(runCatching{recorded.validateAgainst(Iris26972CContract.freeze("2",15,true,rt))}.exceptionOrNull() is IllegalArgumentException)
 rejects(normal,listOf(frame(20,ss/2,181,Role.HIGHLIGHT_SHORT)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref+6000)))
 rejects(normal,listOf(frame(6,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref+1000)))
 rejects(normal,listOf(frame(-1,ss/2,181,Role.HIGHLIGHT_SHORT)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref-1)))
 rejects(normal,listOf(frame(7,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref+1500)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT),frame(2,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref+1000)))
 rejects(normal,listOf(frame(1,ss/2,181,Role.HIGHLIGHT_SHORT),frame(1,ss/2,181,Role.HIGHLIGHT_SHORT,ts=ref+2000)))
 println("PASS exact reported 27047 15 NORMAL + 2 SHORT + 3 LONG capture metadata replay; paired partial, NORMAL-only, Night exclusion and physical rejection regressions")
}
''')
burst=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975COriginalRawBurst.kt'
subprocess.run(['kotlinc','-classpath',str(a),str(burst),str(a/'Camera2IngressStub.kt'),str(a/'MetadataIngressStub.kt'),str(a/'RawIngress27041.kt'),'-include-runtime','-d',str(a/'rawIngress27041.jar')],check=True)
subprocess.run(['java','-cp',str(a/'rawIngress27041.jar')+':'+str(a),'com.hinnka.mycamera.processor.experimentc.RawIngress27041Kt'],check=True)
cal='''package com.hinnka.mycamera.processor.experimentc.original129.processor
import kotlin.math.abs
fun main(){
 val ratio=.125f;val rs=FloatArray(4){.0001f};val rr=FloatArray(4){1e-7f};val ashot=FloatArray(4){.001f};val ar=FloatArray(4){1e-6f}
 fun fit(dev:DoubleArray,offset:Double=0.0,n:Int=1200):Iris27023RawCalibration.Qualified{
 val s=FloatArray(n*16);for(i in 0 until n)for(c in 0..3){val x=.004f+.04f*i/(n-1);val y=(x*(1+dev[c])/ratio+offset).toFloat();val p=i*16+c*4;s[p]=x;s[p+1]=y;s[p+2]=rs[c]*x+rr[c];s[p+3]=ashot[c]*(y-offset.toFloat())+ar[c]};return Iris27023RawCalibration.qualify(s,ratio,rs,rr,ashot,ar)}
 for(d in listOf(0.0,.004,.006,.023125,-.04335)){val e=checkNotNull(fit(DoubleArray(4){d}).estimate);if(abs(d)>.005)check(abs(e.exposureCorrection27030-1/(1+d))<.001);println("PASS common response $d -> ${e.exposureCorrection27030}")}
 check(fit(doubleArrayOf(0.0,.023,.023,.023)).estimate==null);check(fit(DoubleArray(4){.25}).estimate==null);check(fit(DoubleArray(4){.023},n=10).estimate==null)
 val e=checkNotNull(fit(DoubleArray(4){.043},.001).estimate);check(abs(e.exposureCorrection27030-(1-.001)/(1+.043))<.001)
 println("PASS phase mismatch, out-of-bounds response, insufficient support, common gain/pedestal transport")
 run {

 val shot=FloatArray(4){.0001f}; val read=FloatArray(4){.000001f}
 fun test(r:Float,actual:Float,phase:Boolean=false,spatial:Boolean=false,sparse:Boolean=false):Float?{
  val w=32;val h=32;val m=FloatArray(w*h*16)
  for(p in 0 until w*h)for(c in 0..3){
   val x=.15f+(p%13)*.02f+c*.009f
   val a=actual*(if(phase&&c==0)1.25f else 1f)*(if(spatial&&p/w>=h/2)1.3f else 1f)
   val y=x/a;val k=p*16+c*4
   m[k]=x;m[k+1]=y;m[k+2]=shot[c]*x+read[c];m[k+3]=shot[c]*y+read[c]
   if(sparse&&p>=16)m[k]=0f
  }
  return Iris27023RawCalibration.shortExposureCorrection27034(m,r,shot,read,shot,read,w)
 }
 for((r,a) in listOf(4f to 2.98f,8f to 6.22f,4f to 4f)){
  val v=checkNotNull(test(r,a));check(abs(v*r-a)<1e-5);println("PASS synthetic metadata=$r measured=${v*r}")
 }
 check(test(4f,2.98f,phase=true)==null);check(test(4f,2.98f,spatial=true)==null);check(test(4f,2.98f,sparse=true)==null)
 println("PASS rejects per-phase mismatch, inconsistent spatial ratio and sparse support")

 }
}'''
(a/'Calibration27030.kt').write_text(cal)
k=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27023RawCalibration.kt'
subprocess.run(['kotlinc',str(k),str(a/'Calibration27030.kt'),'-include-runtime','-d',str(a/'Calibration27030.jar')],check=True)
subprocess.run(['java','-jar',str(a/'Calibration27030.jar')],check=True)
# Equation-level model of changed center cap and inward taper; not a GPU execution.
import math
def ramp(a,b,x):
 t=max(0,min(1,(x-a)/(b-a)));return t*t*(3-2*t)
def clean(q):return [min(v,(q[max(0,i-1)]+2*v+q[min(len(q)-1,i+1)])/4) for i,v in enumerate(q)]
def lin(q,x):
 p=x/4-.5;i=math.floor(p);t=p-i
 return (1-t)*q[max(0,min(len(q)-1,i))]+t*q[max(0,min(len(q)-1,i+1))]
def out(q):
 c=clean(q);s=[min(lin(c,i+.5),c[i//4]) for i in range(len(q)*4)]
 return [min([v]+[min(s[max(0,i-d)],s[min(len(s)-1,i+d)])*(1-ramp(0,4,d))+ramp(0,4,d) for d in range(1,4)]) for i,v in enumerate(s)]
for q in ([0]*64,[1]*64,[.5]*64,[0,1]*32,[0]*16+[1]*32+[0]*16,[1]*31+[0]+[1]*32,[0]*31+[1]+[0]*32,[0]*31+[1,1]+[0]*31):
 o=out(q);assert all(0<=v<=q[i//4]+1e-12 for i,v in enumerate(o))
 if len(set(q))==1:assert all(abs(v-q[0])<1e-12 for v in o)
 if any(q):assert max(o)>0
 print('PASS SHORT confidence fixture maximum adjacent change',max(abs(b-a) for a,b in zip(o,o[1:])))
assert ramp(.90,.98,.90)==0 and ramp(.90,.98,.98)==1
print('PASS partial/all rejected cells never borrowed; 4/8px coherent strip survives; equation-level only')

# Compile and exercise the actual archive ownership/retry methods with host filesystem
# and stubbed Context/service delivery; Android provider and lifecycle remain device-only.
with tempfile.TemporaryDirectory(prefix='27034-archive-host-') as td:
 t=Path(td)
 src=next((R/'app/src/main/java').rglob('Iris27024StageDump.kt')).read_text()
 body=src[src.index('        private val reserved='):src.index('        fun open(context:Context)')]
 body=body.replace('        fun current()=active.get()\n','')
 # Exclude GLES-only diagnostic wrappers from the existing filesystem ownership fixture.
 i=body.index('        fun replayDraw27037(');j=body.index('        fun captureStarted()',i);body=body[:i]+body[j:]
 host='''import java.io.File
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
class Context(val noBackupFilesDir:File)
object PLog { fun w(tag:String,message:String){println(message)} }
object Iris27030DiagnosticArchiveService { var accepted=false; var requests=0; fun request(context:Context,id:String):Boolean {requests++;return accepted} }
object Archive {
'''+body+'''
 fun start(id:String){synchronized(ownershipLock){reserved.set(id);staging.set(id)}}
 fun finish(id:String){finishStaging(id)}
 fun reservation()=reserved.get()
}
fun main(args:Array<String>){
 val ctx=Context(File(args[0])); val root=Archive.root(ctx); root.mkdirs()
 val dir=File(root,"27034-test");dir.mkdir();val id=dir.name
 val first=Any();val second=Any()
 check(!Archive.claimArchive(ctx,id,first))
 Archive.start(id);check(Archive.claimArchive(ctx,id,first));check(!Archive.claimArchive(ctx,id,second))
 Archive.release(id);check(Archive.reservation()==id)
 Archive.releaseArchive(id,second);check(!Archive.claimArchive(ctx,id,second))
 Archive.noteArchiveFailure(ctx,id,"early start failure",first);check(!File(dir,".attempts").exists())
 File(dir,".ready").writeText(id);Archive.finish(id)
 Archive.noteArchiveFailure(ctx,id,"duplicate start");check(!File(dir,".attempts").exists())
 Archive.noteArchiveFailure(ctx,id,"provider failure",first);check(File(dir,".attempts").readText()=="1")
 Archive.releaseArchive(id,first);check(Archive.reservation()==null&&Archive.pending(ctx)==dir)
 Iris27030DiagnosticArchiveService.accepted=true;Archive.resumePending(ctx);Archive.resumePending(ctx)
 check(Iris27030DiagnosticArchiveService.requests==2&&Archive.reservation()==id)
 check(Archive.claimArchive(ctx,id,second));check(!Archive.claimArchive(ctx,id,first))
 Archive.noteArchiveFailure(ctx,id,"second provider failure",second);check(File(dir,".failed").isFile)
 Archive.releaseArchive(id,second);check(Archive.pending(ctx)==null&&Archive.reservation()==null)
 check(!Archive.claimArchive(ctx,id,first));check(dir.isDirectory)
 val other=File(root,"27034-next");other.mkdir();File(other,".ready").writeText(other.name)
 Iris27030DiagnosticArchiveService.accepted=false;Archive.resumePending(ctx);check(File(other,".attempts").readText()=="1")
 Archive.resumePending(ctx);check(File(other,".failed").isFile&&Archive.pending(ctx)==null)
 check(Archive.reservation()==null);println("PASS actual archive ownership, stale start recovery, no double owner, durable 2-attempt quarantine and subsequent jobs")
}
'''
 (t/'ArchiveHost.kt').write_text(host)
 subprocess.run(['kotlinc',str(t/'ArchiveHost.kt'),'-include-runtime','-d',str(t/'archive.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'archive.jar'),str(t/'storage')],check=True)
# Targeted regression in the inherited host check: run the exact production texture estimator.
with tempfile.TemporaryDirectory(prefix='27040-texture-host-') as td:
 t=Path(td)
 src=next((R/'app/src/main/java').rglob('Iris26998GlesMgcRawSpatialStacker.kt')).read_text()
 a0=src.index('    private fun estimatedTextureBytes(spec: TextureSpec): Long {');b0=src.index('    private fun drawRegion(',a0)
 estimator=src[a0:b0]
 formats={'GL_R8':(0x8229,1),'GL_RG8':(0x822b,2),'GL_R16F':(0x822d,2),'GL_R16I':(0x8233,2),'GL_R16UI':(0x8234,2),'GL_R32F':(0x822e,4),'GL_R32I':(0x8235,4),'GL_R32UI':(0x8236,4),'GL_RG16F':(0x822f,4),'GL_RGBA8':(0x8058,4),'GL_RGBA8UI':(0x8d7c,4),'GL_RGB10_A2':(0x8059,4),'GL_RGB16UI':(0x8d77,6),'GL_RGBA16F':(0x881a,8),'GL_RGBA16UI':(0x8d76,8),'GL_RGBA32F':(0x8814,16),'GL_RGBA32UI':(0x8d70,16)}
 assert set(re.findall(r'GLES30\.(GL_(?:R|RG|RGB|RGBA)\d+[A-Z0-9_]*)',src))==set(formats)
 assert set(re.findall(r'GLES30\.(GL_[A-Z0-9_]+)',estimator))==set(formats)
 old=estimator.replace('            GLES30.GL_RG8,\n','').replace('            GLES30.GL_R32UI,\n','').replace('estimatedTextureBytes(', 'oldEstimator(')
 const='object GLES30 {\n'+''.join(f' const val {n} = {v[0]}\n' for n,v in formats.items())+'}\n'
 cases='\n'.join(f' check(estimatedTextureBytes(TextureSpec(4096,3072,GLES30.{n}))==4096L*3072*{v[1]})' for n,v in formats.items())
 test=const+'data class TextureSpec(val width:Int,val height:Int,val internalFormat:Int)\n'+estimator+old+'\nfun main(){\n'+cases+'''\n for (f in listOf(0x822b,0x8236)) { check(runCatching { oldEstimator(TextureSpec(4096,3072,f)) }.exceptionOrNull()?.message=="Missing MGC texture byte size for format=0x"+f.toString(16)) }
 check(runCatching { estimatedTextureBytes(TextureSpec(1,1,0x1234)) }.isFailure)
 check(estimatedTextureBytes(TextureSpec(65536,65536,GLES30.GL_RGBA32F))==68719476736L)
 println("PASS 27038 estimator failure reproduction 0x822b/0x8236, 27041 all 17 sized internal formats and 64-bit accounting; unknown format remains rejected")
}\n'''
 (t/'TextureHost.kt').write_text(test);subprocess.run(['kotlinc',str(t/'TextureHost.kt'),'-include-runtime','-d',str(t/'texture.jar')],check=True);subprocess.run(['java','-jar',str(t/'texture.jar')],check=True)
# Exact terminal archive function using the inherited filesystem/stub method.
with tempfile.TemporaryDirectory(prefix='27040-terminal-host-') as td:
 t=Path(td);src=next((R/'app/src/main/java').rglob('Iris27024StageDump.kt')).read_text()
 method=src[src.index('    fun ingressFailure27041('):src.index('    companion object{',src.index('    fun finish(failure27039:'))]
 host='''import java.io.File
import java.nio.ByteBuffer
class Context
object PLog {fun w(tag:String,message:String){println(message)};fun i(tag:String,message:String){println(message)}}
object DngCaptureDiagnostics {fun makerNote(extraFacts:Map<String,String>)="capture log".toByteArray()}
object Iris27030DiagnosticArchiveService {var requests=0;var accepted=true;fun request(context:Context,id:String):Boolean {requests++;return accepted}}
class Stage(val dir:File){
 val context=Context();val path="diagnostics/${dir.name}.zip";val fullReplay27038=false;val fullTone27065=false;val toneReplayBytes27065=0L
 var handedOff=false;val manifest=ArrayList<String>();val bytes=0;val sequence=1
 var ended=false;var released=false;var attempts=0
 fun buffer(name:String,value:ByteBuffer,layout:String){val b=ByteArray(value.remaining());value.get(b);File(dir,name).writeBytes(b);manifest.add(name)}
 fun text(name:String,value:String)=buffer(name,ByteBuffer.wrap(value.toByteArray()),"UTF-8")
 fun finishStaging(id:String){ended=true};fun release(id:String){released=true};fun noteArchiveFailure(c:Context,id:String,reason:String){attempts++}
'''+method+'''\n}
fun main(args:Array<String>){
 val root=File(args[0]);root.mkdirs()
 val failed=Stage(File(root,"27040-failed").apply{mkdir()});File(failed.dir,"raw.bin").writeText("real input")
 failed.finish("IllegalStateException: Missing MGC texture byte size for format=0x822b\\nextra");failed.discardUnlessQueued()
 check(failed.handedOff&&failed.ended&&File(failed.dir,".ready").readText()==failed.dir.name)
 check(File(failed.dir,"manifest.txt").readText().contains("result=CAPTURE_FAILED\\nfailure=IllegalStateException: Missing MGC texture byte size for format=0x822b extra"))
 check(File(failed.dir,"raw.bin").readText()=="real input"&&!File(failed.dir,"final_jpeg_r.jpg").exists())
 failed.finish();check(Iris27030DiagnosticArchiveService.requests==1)
 val success=Stage(File(root,"27040-success").apply{mkdir()});success.finish();success.discardUnlessQueued();check(File(success.dir,"manifest.txt").readText().contains("result=JPEG_PUBLISHED\\nfailure=none"))
 val deferred=Stage(File(root,"27040-deferred").apply{mkdir()});Iris27030DiagnosticArchiveService.accepted=false;deferred.finish("encoder error");deferred.discardUnlessQueued();check(deferred.attempts==1&&deferred.released&&File(deferred.dir,".ready").isFile)
 Iris27030DiagnosticArchiveService.accepted=true
 val early=Stage(File(root,"27041-early").apply{mkdir()});early.ingressFailure27041(IllegalArgumentException("bad exposure"));early.discardUnlessQueued()
 check(early.handedOff&&File(early.dir,"ingress_failure27041").readText().contains("bad exposure"))
 check(File(early.dir,"manifest.txt").readText().contains("result=CAPTURE_FAILED"))
 val sealed=File(early.dir,"ingress_failure27041").readText();early.ingressFailure27041(IllegalStateException("late failure"));check(File(early.dir,"ingress_failure27041").readText()==sealed)
 println("PASS early failure stack trace, terminal ownership and no post-seal diagnostic mutation")
 println("PASS actual terminal stage commit: failed capture preserved without fake JPEG, success, duplicate finish, deferred service request; Android provider/device not run")
}
'''
 (t/'TerminalHost.kt').write_text(host);subprocess.run(['kotlinc',str(t/'TerminalHost.kt'),'-include-runtime','-d',str(t/'terminal.jar')],check=True);subprocess.run(['java','-jar',str(t/'terminal.jar'),str(t/'storage')],check=True)

# 27052: exact production upload methods, existing host-test slot. GL stub only at API boundary;
# actual FloatBuffer bytes, guard recurrence and ownership are compiled by Kotlin.
with tempfile.TemporaryDirectory(prefix='27052-pgtm-host-') as td:
 t=Path(td)
 src=next((R/'app/src/main/java').rglob('original129/raw/RawDemosaicProcessor.kt')).read_text()
 priorFile=R/'27051_RAW_DEMOSAIC_HOST_REFERENCE.kt'
 assert __import__('hashlib').sha256(priorFile.read_bytes()).hexdigest()=='75d44f681e8034e2f51399db44e5a7bbdf652e1e5cd8b1efdbdf6818b335475d'
 prior=priorFile.read_text()
 def methods(s,new):
  first='    private fun packProfileGainTable27052(' if new else '    private fun ensureProfileGainTableTexture('
  return s[s.index(first):s.index('    private fun renderSceneExposureRequest(',s.index(first))].replace('private fun ', 'fun ')
 pol=next((R/'app/src/main/java').rglob('Iris27028SdrPolicy.kt')).read_text()
 guard=pol[pol.index('    fun monotonicGainRows('):pol.index('    // A scene-referred,',pol.index('    fun monotonicGainRows('))]
 callbacks=src[src.index('                installProfileGainTableTexture = { map, textureId ->'):src.index('                deferHdrNetUpload27052 = deferHdrNetUpload27052,',src.index('                installProfileGainTableTexture = { map, textureId ->'))].removeprefix('                installProfileGainTableTexture = ').rstrip().removesuffix(',')
 # Execute the production deferred callback with the same parameter/receiver names.
 callback='fun prepare(map:DngProfileGainTableMap,textureId:Int,deferHdrNetUpload27052:Boolean,mode:DngPhotonProfileGainTableAlgorithm.Mode){val f:(DngProfileGainTableMap,Int)->Unit='+callbacks+';f(map,textureId)}'
 stub='''import java.nio.*
import kotlin.math.min
import kotlin.math.max
import java.security.MessageDigest
object PLog { fun d(t:String,m:String){}; fun w(t:String,m:String){} }
object DngPhotonProfileGainTableAlgorithm { enum class Mode { HDR_NET, LOCAL_LAPLACIAN } }
data class DngProfileGainTableMap(val mapPointsN:Int,val mapPointsH:Int,val mapPointsV:Int,val gains:FloatArray,val sourceTag:Int=1)
object GLES30 {
 const val GL_TEXTURE0=33984;const val GL_TEXTURE_2D=3553;const val GL_PIXEL_UNPACK_BUFFER=35052;const val GL_UNPACK_ROW_LENGTH=3314;const val GL_UNPACK_ALIGNMENT=3317
 const val GL_R32F=33326;const val GL_RED=6403;const val GL_FLOAT=5126;const val GL_TEXTURE_MIN_FILTER=10241;const val GL_TEXTURE_MAG_FILTER=10240;const val GL_NEAREST=9728
 const val GL_TEXTURE_WRAP_S=10242;const val GL_TEXTURE_WRAP_T=10243;const val GL_CLAMP_TO_EDGE=33071;const val GL_NO_ERROR=0
 var next=1;var bound=0;var unpack=3;var rowLength=17;var alignment=8;var error=0;var failUpload=false;var failGen=false
 val live=mutableSetOf<Int>();val content=mutableMapOf<Int,String>();var uploads=0;var maxLive=0;var lastShape=Pair(0,0)
 fun reset(){check(live.isEmpty());uploads=0;maxLive=0;error=0;failUpload=false;failGen=false;bound=0;unpack=3;rowLength=17;alignment=8}
 fun glGenTextures(n:Int,a:IntArray,o:Int){if(failGen){a[o]=0;error=1285;return};a[o]=next++;live.add(a[o]);maxLive=max(maxLive,live.size)}
 fun glDeleteTextures(n:Int,a:IntArray,o:Int){for(i in o until o+n){check(live.remove(a[i]));content.remove(a[i]);if(bound==a[i])bound=0}}
 fun glActiveTexture(u:Int){}
 fun glBindTexture(target:Int,id:Int){check(id==0||id in live);bound=id}
 fun glBindBuffer(target:Int,id:Int){check(target==GL_PIXEL_UNPACK_BUFFER);unpack=id}
 fun glPixelStorei(p:Int,v:Int){when(p){GL_UNPACK_ROW_LENGTH->rowLength=v;GL_UNPACK_ALIGNMENT->alignment=v}}
 fun glTexImage2D(t:Int,l:Int,format:Int,w:Int,h:Int,border:Int,external:Int,type:Int,b:FloatBuffer){
  check(bound in live&&format==GL_R32F&&external==GL_RED&&type==GL_FLOAT&&unpack==0&&rowLength==0&&alignment==1&&b.position()==0&&b.remaining()==w*h)
  if(failUpload){error=1285;return}
  uploads++;lastShape=Pair(w,h);content[bound]=hash(b)
 }
 fun glTexParameteri(t:Int,p:Int,v:Int){check(bound in live);check(v==if(p==GL_TEXTURE_MIN_FILTER||p==GL_TEXTURE_MAG_FILTER)GL_NEAREST else GL_CLAMP_TO_EDGE)}
 fun glGetError():Int{val e=error;error=0;return e}
}
fun hash(b:FloatBuffer):String{val d=MessageDigest.getInstance("SHA-256");val chunk=ByteBuffer.allocate(65536).order(ByteOrder.nativeOrder());val fb=b.duplicate();while(fb.hasRemaining()){chunk.clear();val n=min(fb.remaining(),chunk.capacity()/4);repeat(n){chunk.putInt(fb.get().toRawBits())};d.update(chunk.array(),0,n*4)};return d.digest().joinToString(""){"%02x".format(it)}}
fun bytes(a:FloatArray):FloatBuffer=ByteBuffer.allocateDirect(a.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply{put(a);position(0)}
'''
 common='''var profileGainTableTextureId=0;var profileGainTableTextureSource:DngProfileGainTableMap?=null
 val maxTextureSize=4096;val PROFILE_GAIN_TABLE_TEXTURE_UNIT=5;val TAG="host"
 fun checkGlError(t:String){while(GLES30.glGetError()!=0){}}
'''
 main='''
fun main(args:Array<String>){
 val spatial=New();GLES30.reset();val field=DngProfileGainTableMap(1,8,6,FloatArray(48){1f+it*.01f});val fieldId=spatial.ensureProfileGainTableTexture(field,true);check(GLES30.lastShape==Pair(8,6)&&GLES30.content[fieldId]==hash(bytes(field.gains)));spatial.releaseProfileGainTableTexture();println("PASS spatial N=1 PGTM upload 8x6")
 for(n in listOf(257,4096)){
  val h=3072;val a=FloatArray(n*h){i-> val x=i%n; val row=i/n; (1.0f+(row%64)*.001f)*(if(x<n/2) 1f+x.toFloat()/n else 1.5f-(x-n/2).toFloat()/n*1.7f)}
  val original=DngProfileGainTableMap(n,64,48,a)
  val corrected=checkNotNull(monotonicGainRows(a,n));val sdr=original.copy(gains=corrected)
  val old=Old();GLES30.reset()
  // Initial upload uses already validated CPU FP32 data; emulate the actual native-generator bulk upload.
  GLES30.glGenTextures(1,IntArray(1).also{ ids -> /* filled below */ },0)
  val early=GLES30.next-1;GLES30.content[early]=hash(bytes(a));GLES30.uploads++
  old.installProfileGainTableTexture(original,early)
  val oldSdr=GLES30.content.getValue(old.ensureProfileGainTableTexture(sdr));val oldHdr=GLES30.content.getValue(old.ensureProfileGainTableTexture(original));check(GLES30.uploads==3&&GLES30.maxLive==1)
  old.releaseProfileGainTableTexture();GLES30.reset()
  val candidate=New();candidate.prepare(original,0,true,DngPhotonProfileGainTableAlgorithm.Mode.HDR_NET)
  val newSdr=GLES30.content.getValue(candidate.ensureProfileGainTableTexture(sdr,true));val newHdr=GLES30.content.getValue(candidate.ensureProfileGainTableTexture(original,true))
  check(oldSdr==newSdr&&oldHdr==newHdr&&oldHdr==hash(bytes(a))&&oldSdr==hash(bytes(corrected)))
  check(GLES30.uploads==2&&GLES30.maxLive==1);check(candidate.ensureProfileGainTableTexture(original,true)==candidate.profileGainTableTextureId&&GLES30.uploads==2)
  candidate.releaseProfileGainTableTexture();GLES30.reset()
  val same=DngProfileGainTableMap(n,1,1,FloatArray(n){1f});check(monotonicGainRows(same.gains,n)==null)
  candidate.prepare(same,0,true,DngPhotonProfileGainTableAlgorithm.Mode.HDR_NET)
  val id=candidate.ensureProfileGainTableTexture(same,true);check(id==candidate.ensureProfileGainTableTexture(same,true)&&GLES30.uploads==1)
  candidate.prepare(same,0,true,DngPhotonProfileGainTableAlgorithm.Mode.HDR_NET);check(GLES30.live.isEmpty()&&candidate.profileGainTableTextureSource==null)
  // Invalid data sanitization and exact bits/min/max incl signed zero.
  val bad=floatArrayOf(Float.NaN,Float.NEGATIVE_INFINITY,Float.POSITIVE_INFINITY,-0f,0f,Float.MIN_VALUE,-2f,4f)
  val bb=ByteBuffer.allocateDirect(bad.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();val extrema=candidate.packProfileGainTable27052(bad,bb)
  check(bb.get(0)==1f&&bb.get(1)==1f&&bb.get(2)==1f&&bb.get(3).toRawBits()==(-0f).toRawBits()&&extrema==Pair(-2f,4f))
  // Prior physical pixel-store contract and OOM cleanup. No new texture can become cached after error.
  GLES30.failUpload=true;check(runCatching{candidate.ensureProfileGainTableTexture(same,true)}.isFailure);check(GLES30.live.isEmpty()&&candidate.profileGainTableTextureSource==null)
  GLES30.failUpload=false;GLES30.failGen=true;check(runCatching{candidate.ensureProfileGainTableTexture(same,true)}.isFailure);check(GLES30.live.isEmpty())
  candidate.releaseProfileGainTableTexture();GLES30.reset()
  // Non-optimized caller retains existing initial upload and old per-float path.
  GLES30.glGenTextures(1,IntArray(1),0);val legacy=GLES30.next-1;GLES30.content[legacy]=hash(bytes(same.gains));GLES30.uploads++
  candidate.prepare(same,legacy,false,DngPhotonProfileGainTableAlgorithm.Mode.HDR_NET);check(candidate.ensureProfileGainTableTexture(same,false)==legacy&&GLES30.uploads==1)
  candidate.releaseProfileGainTableTexture();check(GLES30.live.isEmpty())
  println("PASS N=$n rows=$h original/guarded FP32 exact SHA SDR=$newSdr HDR=$newHdr; three uploads to two, peak one texture; no-change, cache, failure and legacy branches")
 }
}
'''
 (t/'Pgtm27052.kt').write_text(stub+guard+'\nclass Old {\n'+common+methods(prior,False)+'}\nclass New {\n'+common+methods(src,True)+callback+'\n}\n'+main)
 subprocess.run(['kotlinc',str(t/'Pgtm27052.kt'),'-include-runtime','-d',str(t/'pgtm.jar')],check=True)
 subprocess.run(['java','-Xmx1024m','-jar',str(t/'pgtm.jar')],check=True)

# Integrated snapshot and exposure policies (actual Java production classes).
with tempfile.TemporaryDirectory(prefix="27062-policy-host-") as policy_dir:
 policy=R/"app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc/Iris27020CAuxiliaryPolicy.java"
 subprocess.run(["javac","--release","17","-d",policy_dir,str(policy),str(policy.with_name("Iris27062CSnapshotPolicy.java")),str(R/"Snapshot62Test.java"),str(R/"Exposure62Test.java"),str(R/"Snapshot66Test.java")],check=True)
 for cls in ("Snapshot62Test","Exposure62Test","Snapshot66Test"):subprocess.run(["java","-cp",policy_dir,cls],check=True)
