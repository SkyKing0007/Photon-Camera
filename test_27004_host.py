#!/usr/bin/env python3
"""Actual Java tracker, display matching, RAW meter and exposure group; parse Android callers."""
import pathlib,subprocess,tempfile,sys,re
R=pathlib.Path(__file__).resolve().parent
P=R/'app/src/main/java/com/particlesdevs/photoncamera'
E=P/'processing/experimentc'
C=P/'capture/CaptureController.java';M=P/'ui/camera/views/viewfinder/MainRenderer.java'
with tempfile.TemporaryDirectory() as d:
 t=pathlib.Path(d)
 # Execute the actual controller admission fragment without Android platform mocks.
 c=C.read_text();start=c.index('final boolean retainPartial27004=');end=c.index('if (retainedLimit27004==0',start)
 fragment=c[start:end].replace('CaptureRequest.CONTROL_AE_MODE_OFF','0')
 (t/'Admission.java').write_text('''import java.util.*;class Admission {static int retain(boolean cLockedGroup,boolean cUserManualExposure,Integer cRequestedAe,Long cRequestedShutter,Integer cRequestedIso,Long exposure,Integer iso,long cPostExposure,int cPostIso,int available,int maxPreShutter,int frames){List<Integer> eligible=Collections.nCopies(available,1);'''+fragment+'''return retainedLimit27004;}}''')
 (t/'Test.java').write_text('''import java.nio.*;import com.particlesdevs.photoncamera.processing.experimentc.*;
public class Test {
 static void yes(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static void near(float a,float b){yes(Math.abs(a-b)<.001f,a+" != "+b);}
 static Iris26981CExposureTracking tracker(){Iris26981CExposureTracking t=new Iris26981CExposureTracking();t.selectLens("physical-any");t.selectUserComp(0);return t;}
 static long ns(int ms){return ms*1000000L;}
 public static void main(String[] args){
  var t=tracker();yes(!t.observeLockedProtection(ns(100),.8f,.054f,0,1f/6,0,-12,12),"first evidence");yes(!t.observeLockedProtection(ns(100),.8f,.054f,0,1f/6,0,-12,12),"duplicate");yes(t.observeLockedProtection(ns(300),.8f,.054f,0,1f/6,0,-12,12),"persistent clip");yes(t.compensation(0,-12,12,1f/6)==-5,"initial bounded compensation");
  t.resetRequest();yes(!t.observeLockedProtection(ns(500),.8f,.054f,5f/6,1f/6,0,-12,12),"new request first witness");yes(t.observeLockedProtection(ns(700),.8f,.054f,5f/6,1f/6,0,-12,12),"reprotect");near(t.protectionEv(),1.5f);yes(t.compensation(0,-12,12,1f/6)==-9,"EV cap");yes(!t.observeLockedProtection(ns(900),.8f,.054f,1.5f,1f/6,0,-12,12),"at cap 1");yes(!t.observeLockedProtection(ns(1100),.8f,.054f,1.5f,1f/6,0,-12,12),"at cap 2");
  t=tracker();yes(!t.observeLockedProtection(ns(100),.8f,.05f,0,.333f,0,-4,4),"first");yes(!t.observeLockedProtection(ns(300),Float.NaN,Float.NaN,0,.333f,0,-4,4),"invalid resets");yes(!t.observeLockedProtection(ns(500),.8f,.05f,0,.333f,0,-4,4),"no stale vote");yes(!t.observeLockedProtection(ns(1600),.8f,.05f,0,.333f,0,-4,4),"gap resets");yes(t.observeLockedProtection(ns(1800),.8f,.05f,0,.333f,0,-4,4),"new pair");t.selectLens("another");near(t.protectionEv(),0);
  t=tracker();yes(!t.observeLocked27004(ns(100),.1f,0,.3f,120),"anchor");for(int i=0;i<20;i++)yes(!t.observeLocked27004(ns(300+i*200),i%2==0?.22f:.05f,0,.5f,120),"alternating hand movement");yes(!t.observeLocked27004(ns(4500),.22f,0,.5f,120),"persistent first");yes(!t.observeLocked27004(ns(4700),.22f,0,.5f,120),"persistent second");yes(!t.observeLocked27004(ns(4900),.22f,0,.5f,120),"persistent third");yes(t.observeLocked27004(ns(5100),.22f,0,.5f,120),"real change");
  t=tracker();t.observeLocked27004(ns(100),.1f,0,.3f,1);yes(t.observeLocked27004(ns(300),.25f,0,.4f,1),"wide response unchanged");
  var p=new Iris26988CPreviewContinuity();Object a=new Object(),b=new Object();p.setZoom27004(120);p.beginAuto(a,false);p.observe(a,ns(100),100,100,.1f);p.sample(a,ns(100),.4f);yes(p.anchorReady(),"anchor");p.beginManual(a,b,ns(200));p.observe(b,ns(300),100,100,.1f);p.sample(b,ns(300),.1f);near(p.gain(b,ns(300)),1);float mid=p.gain(b,ns(425));yes(mid>1&&mid<6,"smooth ramp");near(p.gain(b,ns(550)),6);p.observe(b,ns(600),100,100,.9f);p.sample(b,ns(600),.2f);near(p.gain(b,ns(700)),6);yes(Float.isNaN(p.gain(a,ns(700))),"stale request forbidden");
  var g=new Iris26980CExactExposureGroup(15);yes(g.admit(20000000,6404),"old seed");for(int i=0;i<44;i++)yes(!g.admit(20000000,6400),"old mismatch rejected");yes(g.accepted()==1&&g.attemptsRemaining()==0,"recorded stall reproduced");
  yes(Admission.retain(false,false,1,20000000L,6404,20000000L,6404,20000000L,6400,1,15,15)==0,"fresh auto mismatch no pre");yes(Admission.retain(false,false,1,null,null,20000000L,6404,20000000L,6400,15,15,15)==15,"all pre retained");yes(Admission.retain(true,false,0,20000000L,6400,20000000L,6404,20000000L,6400,8,15,15)==15,"proved same locked request");yes(Admission.retain(false,true,0,20000000L,6400,20000000L,6400,20000000L,6400,6,15,15)==15,"identical manual");
  g=new Iris26980CExactExposureGroup(15);for(int i=0;i<15;i++)yes(g.admit(20000000,6400),"fresh accepted");yes(g.accepted()==15,"full group");
  // Native RAW crop uses the actual production meter, including CFA phase and stride.
  int w=128,h=96;ByteBuffer raw=ByteBuffer.allocate(w*h*2).order(ByteOrder.nativeOrder());for(int y=0;y<h;y++)for(int x=0;x<w;x++)raw.putShort((y*w+x)*2,(short)(x<48?4095:128));float[] black={0,0,0,0};var full=Iris26975CRawHighlightMeter.measure(raw,w*2,2,0,0,w,h,4095,black);var roi=Iris26975CRawHighlightMeter.measure(raw,w*2,2,64,16,112,80,4095,black);yes(full.clippedFraction>.25f&&roi.clippedFraction==0,"actual cropped RAW metering");
  System.out.println("PASS actual tracker clip votes/cap/reset, highzoom jitter/real light, preview ramp/ownership, ISO mismatch reproduction and fresh exact burst, visible RAW ROI");
 }}''')
 (t/'Syntax.java').write_text('''import java.util.*;import javax.tools.*;import com.sun.source.util.*;public class Syntax{public static void main(String[] args)throws Exception{JavaCompiler c=ToolProvider.getSystemJavaCompiler();DiagnosticCollector<JavaFileObject>d=new DiagnosticCollector<>();try(StandardJavaFileManager f=c.getStandardFileManager(d,null,null)){JavacTask t=(JavacTask)c.getTask(null,f,d,List.of("-proc:none"),null,f.getJavaFileObjectsFromStrings(Arrays.asList(args)));for(var u:t.parse()){}for(var x:d.getDiagnostics())if(x.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(x.toString());}System.out.println("PASS javac syntax 4 Android/Java files (not Android typecheck)");}}''')
 names=['Iris26981CExposureTracking.java','Iris26988CPreviewContinuity.java','Iris26980CExactExposureGroup.java','Iris26975CRawHighlightMeter.java']
 subprocess.run(['javac','-d',str(t),*[str(E/n) for n in names],str(t/'Admission.java'),str(t/'Test.java'),str(t/'Syntax.java')],check=True)
 subprocess.run(['java','-ea','-cp',str(t),'Test'],check=True)
 subprocess.run(['java','-cp',str(t),'Syntax',str(C),str(M),str(E/names[0]),str(E/names[1])],check=True)
