#!/usr/bin/env python3
"""Real Java one-shot C live compensation regression, including measured 27006 failure witness; no Android HAL simulation claim."""
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/particlesdevs/photoncamera';E=P/'processing/experimentc'
with tempfile.TemporaryDirectory(prefix='27007-exposure-host-') as td:
 t=Path(td)
 (t/'LiveTest.java').write_text('''import com.particlesdevs.photoncamera.processing.experimentc.*;
public class LiveTest {
 static void yes(boolean b,String m){if(!b)throw new AssertionError(m);}
 static long ns(long ms){return ms*1000000L;}
 static Iris26981CExposureTracking fresh(String lens,int user){var x=new Iris26981CExposureTracking();x.selectLens(lens);x.selectUserComp(user);return x;}
 static boolean vote(Iris26981CExposureTracking t,long ms,float d,float h,float c,int applied,float step,int user,int lo,int hi,boolean searching){
  return t.observeLive27006(ns(ms),d,h,c,applied,step,user,lo,hi,searching);
 }
 public static void main(String[] args){
  // Real observed 27005 intervals: 133ms RAW observations in short groups, ~1.23s gaps.
  // high signal / searching are synthetic stress inputs: the log did not contain these fields.
  for(String lens:new String[]{"wide-any","aux-any","tele-any","front-any"}) for(float step:new float[]{1f/12,.1f,1f/6,.25f,1f/3,.35f,.35001f,.5f,1f}){
   var t=fresh(lens,0);int min=-12,max=12, applied=0;long time=100;
   int maxOffset=(int)Math.floor((double).35f/step);
   int expected=-Math.min(maxOffset,(int)Math.ceil(.8f/step));
   yes(!vote(t,time,.8f,1f,.054f,applied,step,0,min,max,true),"first clip vote");
   yes(!vote(t,time,.8f,1f,.054f,applied,step,0,min,max,true),"duplicate");
   yes(vote(t,time+133,.8f,1f,.054f,applied,step,0,min,max,true)==(expected!=0),"first correction only if legal despite SEARCHING");
   int next=t.compensation(0,min,max,step);
   yes(next==expected&&-next*step<=.35f,"strict quantized 0.35 EV cap");
   if(expected==0){
    for(int i=0;i<30;i++)yes(!vote(t,time+266+i*133,.8f,1f,.054f,0,step,0,min,max,true)&&t.compensation(0,min,max,step)==0,"coarse device never exceeds cap");
    continue;
   }
   yes(!vote(t,time+266,.8f,1f,.054f,applied,step,0,min,max,true),"stale unapplied request ignored");
   applied=next;t.resetRequest();time+=399;
   for(int i=0;i<20;i++) {
    yes(!vote(t,time+i*133,.8f,1f,.054f,applied,step,0,min,max,i%2==0),"persistent clipping cannot stack");
    yes(t.compensation(0,min,max,step)==applied,"exact first offset retained");
    if(i%4==3)t.resetRequest();
   }
   time+=4000;
   // Headroom for one small step is not sufficient for the whole release.
   float marginal=(float)(.90/Math.pow(2.0,-applied*step));
   for(int i=0;i<8;i++)yes(!vote(t,time+i*133,0f,marginal,0f,applied,step,0,min,max,false),"no partial release");
   time+=2000;
   yes(!vote(t,time,0f,.12f,0f,applied,step,0,min,max,true),"first release witness");
   yes(vote(t,time+133,0f,.12f,0f,applied,step,0,min,max,true),"direct full release despite SEARCHING");
   yes(t.compensation(0,min,max,step)==0,"one request returns to user base");
   t.resetRequest();time+=399;
   yes(!vote(t,time,.8f,1f,.054f,0,step,0,min,max,true),"new bright scene rearmed");
   yes(vote(t,time+133,.8f,1f,.054f,0,step,0,min,max,true),"new scene first correction");
   yes(t.compensation(0,min,max,step)==applied,"same first correction after release");
   t.clearProtection();t.selectUserComp(0);time+=399;
   yes(t.protectionEv()==0f,"explicit reset");
   // Zoom movement: transient alternating clipped and dark evidence must not accumulate.
   for(int i=0;i<100;i++) yes(!vote(t,time+200+i*133,i%2==0?.8f:0f,i%2==0?1f:.2f,i%2==0?.05f:0f,0,step,0,min,max,true),"alternating movement");
   t.selectLens(lens+"new");yes(t.protectionEv()==0f,"lens transition");
  }
  var t=fresh("tele",2);float step=1f/3;
  yes(!vote(t,100,.8f,1f,.05f,2,step,2,-2,4,false),"first");yes(vote(t,240,.8f,1f,.05f,2,step,2,-2,4,false),"attack");
  int applied=t.compensation(2,-2,4,step);yes(applied==1,"user EV relative");t.resetRequest();
  for(int i=0;i<6;i++)yes(!vote(t,500+i*140,0f,.87f,0f,applied,step,2,-2,4,false),"near highlight headroom deadband");
  t.selectUserComp(3);yes(t.compensation(3,-2,4,step)==3,"new explicit EV");
  yes(!vote(t,2500,Float.NaN,.2f,0f,3,step,3,-2,4,false),"invalid");
  yes(!vote(t,2600,.8f,1f,.1f,3,0f,3,-2,4,false),"unsupported step");
  yes(t.shouldSampleLive27006(ns(1000))&&!t.shouldSampleLive27006(ns(1000))&&!t.shouldSampleLive27006(ns(1119))&&t.shouldSampleLive27006(ns(1120)),"rate limit");
  t.resetRequest();yes(t.shouldSampleLive27006(ns(20)),"new physical request time");
  // Actual 16:18:21.460–21.963 RAW measurements from supplied 27006 log.
  // First sample high is not logged; use 1 as a synthetic value (clipped fraction independently satisfies gate).
  var logged=fresh("2",0);float six=1f/6f;
  yes(!vote(logged,100,.51182264f,1f,.0120689655f,0,six,0,-12,12,true),"logged first");
  yes(vote(logged,233,.5013999f,1f,.011420436f,0,six,0,-12,12,true),"logged original scene: new 0 to -2");
  yes(logged.compensation(0,-12,12,six)==-2,"first logged correction capped at two sixth-EV increments");
  // Subsequent old-log demands are stress inputs relabelled at the new bias; not new device measurements.
  logged.resetRequest();
  yes(!vote(logged,471,.44293058f,1f,.0077823475f,-2,six,0,-12,12,false),"logged residual first");
  yes(!vote(logged,603,.44420165f,1f,.007861436f,-2,six,0,-12,12,false),"logged residual stop-down prevented");
  yes(logged.compensation(0,-12,12,six)==-2,"no cumulative third correction");
  for(int i=0;i<12;i++)yes(!vote(logged,1000+i*133,.4f,1f,.005f,-2,six,0,-12,12,false),"residual remains protected");
  yes(!vote(logged,3000,0f,.56f,0f,-2,six,0,-12,12,false),"moderate release vote 1");
  yes(!vote(logged,3133,0f,.56f,0f,-2,six,0,-12,12,false),"moderate release vote 2");
  yes(vote(logged,3266,0f,.56f,0f,-2,six,0,-12,12,false),"direct moderate full release");
  yes(logged.compensation(0,-12,12,six)==0,"no intermediate compensation");
  var dark=fresh("dark",0);
  for(int i=0;i<20;i++)yes(!vote(dark,100+i*133,0f,.12f,0f,0,six,0,-12,12,true)&&dark.compensation(0,-12,12,six)==0,"dark closet stays at normal AE");
  var limited=fresh("bounded",-1);yes(!vote(limited,100,.8f,1f,.05f,-1,six,-1,-2,4,false),"limited first");
  yes(vote(limited,240,.8f,1f,.05f,-1,six,-1,-2,4,false)&&limited.compensation(-1,-2,4,six)==-2,"compensation respects HAL lower bound");
  var small=fresh("small",0);yes(!vote(small,100,.09f,.95f,.003f,0,six,0,-12,12,false),"small first");
  yes(vote(small,240,.09f,.95f,.003f,0,six,0,-12,12,false)&&small.compensation(0,-12,12,six)==-1,"adaptive smaller demand preserved");
  // Original unchanged adaptive still planner: low light can trade SS/ISO, while unsafe/flicker/telephoto conditions remain bounded.
  long ss=8_333_333L;int iso=1600;
  var p=Iris26988CExposurePlan.plan(ss,iso,1000L,100_000_000L,100,6400,100_000_000L,0,24f,0,.025f,.2f,.4f,0f,0f,0f,true);
  yes(p.shutterNs>=ss&&p.iso<=iso&&p.shutterNs<=66_666_666L&&p.exposureRatio>=.98&&p.exposureRatio<=1.0001,"existing adaptive pair");
  yes(p.shutterNs>ss&&p.iso<iso,"priority retained at still");
  var q=Iris26988CExposurePlan.plan(ss,iso,1000L,100_000_000L,100,6400,100_000_000L,38,100f,2,.025f,.2f,.4f,0f,0f,0f,true);
  yes(q.shutterNs==ss&&q.iso==iso,"shake guard");
  var r=Iris26988CExposurePlan.plan(ss,iso,1000L,100_000_000L,100,6400,100_000_000L,0,1200f,0,.025f,.2f,.4f,0f,0f,0f,true);
  yes(r.shutterNs<=p.shutterNs&&r.iso>=p.iso,"effective focal guard");
  var f=Iris26988CExposurePlan.plan(ss,6404,1000L,100_000_000L,100,6400,100_000_000L,38,1200f,2,.025f,.2f,.4f,0f,0f,0f,true);
  yes(f.iso==6400,"legal command at HAL limit");
  var g=new Iris26980CExactExposureGroup(15);for(int i=0;i<15;i++)yes(g.admit(ss,6400),"same exposure burst");yes(g.accepted()==15,"full group");
  System.out.println("PASS actual 27007 one-shot tracker: recorded first correction capped at 0.35 EV (0.333 EV on 1/6 EV HAL), residual stop-down blocked, full release in one request, no stale target, jitter, invalid samples, lens/user-EV reset; original still SS/ISO planner, focal/shake/ISO limits and exact RAW group");
 }
}''')
 (t/'Syntax.java').write_text('''import java.util.*;import javax.tools.*;import com.sun.source.util.*;public class Syntax{public static void main(String[] args)throws Exception{JavaCompiler c=ToolProvider.getSystemJavaCompiler();DiagnosticCollector<JavaFileObject>d=new DiagnosticCollector<>();try(StandardJavaFileManager f=c.getStandardFileManager(d,null,null)){JavacTask t=(JavacTask)c.getTask(null,f,d,List.of("-proc:none"),null,f.getJavaFileObjectsFromStrings(Arrays.asList(args)));for(var u:t.parse()){}for(var x:d.getDiagnostics())if(x.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(x.toString());}System.out.println("PASS real javac parse of changed Android Java source; Android type compilation still required");}}''')
 names=['Iris26981CExposureTracking.java','Iris26981CManualExposure.java','Iris26988CExposurePlan.java','Iris26980CExactExposureGroup.java']
 subprocess.run(['javac','-d',str(t),*[str(E/n) for n in names],str(t/'LiveTest.java'),str(t/'Syntax.java')],check=True)
 subprocess.run(['java','-ea','-cp',str(t),'LiveTest'],check=True)
 subprocess.run(['java','-cp',str(t),'Syntax',str(P/'capture/CaptureController.java'),str(E/names[0])],check=True)
