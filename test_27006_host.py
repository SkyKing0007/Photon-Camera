#!/usr/bin/env python3
"""Real Java exposure policy and C live compensation regression. No Android HAL simulation claim."""
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/particlesdevs/photoncamera';E=P/'processing/experimentc'
with tempfile.TemporaryDirectory(prefix='27006-host-') as td:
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
  for(String lens:new String[]{"wide-any","aux-any","tele-any","front-any"}) for(float step:new float[]{1f/6,1f/3,.5f,1f}){
   var t=fresh(lens,0);int min=-12,max=12, applied=0;long time=100;
   int maxOffset=(int)Math.floor(1.5f/step+.0001f);int calls=0;
   while(applied>-maxOffset){
    yes(!vote(t,time,.8f,1f,.054f,applied,step,0,min,max,true),"first clip vote");
    yes(!vote(t,time,.8f,1f,.054f,applied,step,0,min,max,true),"duplicate");
    yes(vote(t,time+133,.8f,1f,.054f,applied,step,0,min,max,true),"protection despite SEARCHING");
    int next=t.compensation(0,min,max,step);yes(next<applied&&next>=-maxOffset,"bounded protection");
    yes((applied-next)*step<=Math.max(.5f,step)+.0001f,"bounded step");
    yes(!vote(t,time+266,.8f,1f,.054f,applied,step,0,min,max,true),"stale unapplied request ignored");
    applied=next;t.resetRequest();time+=399;yes(++calls<=10,"bounded attack");
   }
   yes(t.protectionEv()<=1.5001f,"cap");
   // Bright to dark: strong real headroom releases even when vendor never converges.
   int releaseCycles=0;
   while(applied<0){
    time+=1230;yes(!vote(t,time,0f,.12f,0f,applied,step,0,min,max,true),"first release");
    yes(vote(t,time+133,0f,.12f,0f,applied,step,0,min,max,true),"release across telephoto RAW groups");
    int next=t.compensation(0,min,max,step);yes(next>applied&&next<=0,"release toward user EV");
    applied=next;t.resetRequest();time+=133;yes(++releaseCycles<=10,"bounded release");
   }
   yes(t.protectionEv()==0f,"dark scene restores user compensation");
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
  System.out.println("PASS actual 27006 live tracker: bounded attack/release, intermittent telephoto evidence, SEARCHING release, no stale target, jitter, invalid samples, lens/user-EV reset; original still SS/ISO planner, focal/shake/ISO limits and exact RAW group");
 }
}''')
 (t/'Syntax.java').write_text('''import java.util.*;import javax.tools.*;import com.sun.source.util.*;public class Syntax{public static void main(String[] args)throws Exception{JavaCompiler c=ToolProvider.getSystemJavaCompiler();DiagnosticCollector<JavaFileObject>d=new DiagnosticCollector<>();try(StandardJavaFileManager f=c.getStandardFileManager(d,null,null)){JavacTask t=(JavacTask)c.getTask(null,f,d,List.of("-proc:none"),null,f.getJavaFileObjectsFromStrings(Arrays.asList(args)));for(var u:t.parse()){}for(var x:d.getDiagnostics())if(x.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(x.toString());}System.out.println("PASS real javac parse of changed Android Java source; Android type compilation still required");}}''')
 names=['Iris26981CExposureTracking.java','Iris26981CManualExposure.java','Iris26988CExposurePlan.java','Iris26980CExactExposureGroup.java']
 subprocess.run(['javac','-d',str(t),*[str(E/n) for n in names],str(t/'LiveTest.java'),str(t/'Syntax.java')],check=True)
 subprocess.run(['java','-ea','-cp',str(t),'LiveTest'],check=True)
 subprocess.run(['java','-cp',str(t),'Syntax',str(P/'capture/CaptureController.java'),str(E/names[0])],check=True)
