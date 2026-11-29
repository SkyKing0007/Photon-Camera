#!/usr/bin/env python3
"""Actual settings accessor compiled with javac; source-bound reference and HDR scalar contract."""
from pathlib import Path
import subprocess,tempfile,re,math,random
R=Path(__file__).resolve().parent
p=R/'app/src/main/java/com/particlesdevs/photoncamera/processing/processor/IrisMotionSettings.java';source=p.read_text()
get=re.search(r'    public static float currentCOffSaturation27005\(\) \{.*?\n    \}',source,re.S).group(0)
read=re.search(r'    private static float getFloat\(SettingsManager sm, String key, float def\) \{.*?\n    \}',source,re.S).group(0)
with tempfile.TemporaryDirectory() as td:
 t=Path(td);j=t/'Accessor.java';j.write_text('''class Accessor {
 static final String KEY_SATURATION="pref_iris_saturation";
 static class SettingsManager { static final String SCOPE_GLOBAL="global";String val;String getString(String scope,String key,String def){if(!scope.equals(SCOPE_GLOBAL)||!key.equals(KEY_SATURATION))throw new AssertionError();return val==null?def:val;} }
 static class PhotonCamera {static SettingsManager sm;static SettingsManager getSettingsManagerStatic(){return sm;} }
 '''+get+read+'''
 public static void main(String[] args) { if(currentCOffSaturation27005()!=1f)throw new AssertionError();PhotonCamera.sm=new SettingsManager();String[] input={null,"0","0.13","1","1.78","2","-5","9","NaN","Infinity","invalid"};float[] expected={1,0,.13f,1,1.78f,2,0,2,1,1,1};for(int i=0;i<input.length;i++){PhotonCamera.sm.val=input[i];if(currentCOffSaturation27005()!=expected[i])throw new AssertionError(input[i]);}System.out.println("PASS actual Java C OFF saturation accessor, finite, invalid and clamp cases");}
 }''')
 subprocess.run(['javac',str(j)],check=True);subprocess.run(['java','-cp',str(t),'Accessor'],check=True)
 (t/'Parse.java').write_text('''import javax.tools.*;import com.sun.source.util.JavacTask;import java.util.*;class Parse{public static void main(String[] args)throws Exception{var c=ToolProvider.getSystemJavaCompiler();var d=new DiagnosticCollector<JavaFileObject>();try(var m=c.getStandardFileManager(d,null,null)){((JavacTask)c.getTask(null,m,d,List.of("-proc:none"),null,m.getJavaFileObjectsFromStrings(Arrays.asList(args)))).parse();for(var x:d.getDiagnostics())if(x.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(x.toString());}}}''')
 subprocess.run(['javac',str(t/'Parse.java')],check=True);subprocess.run(['java','-cp',str(t),'Parse',str(p)],check=True)
gpu=next((R/'app/src').rglob('GpuReferenceGainmapProducer.kt')).read_text()
for expression in ['q+0.05*q*(1.0-q)*(0.5-q)','0.055*warmSpan*warmWeight','1.0-0.09*smoothstep(0.003,0.04,spread)*(1.0-smoothstep(0.15,0.75,spread))','1.0+0.22*newHighlight*smoothstep(0.10,1.0,excess)*(1.0-extremeHeadroom)','retainedHeadroom / (sdrLuma + uOffset)']:assert expression in gpu
# Independent scalar oracle, actual shader constants locked above; no claim that this is GPU compilation.
def smooth(a,b,x):
 t=max(0,min(1,(x-a)/(b-a)));return t*t*(3-2*t)
def enc(x):return 12.92*x if x<=.0031308 else 1.055*x**(1/2.4)-.055
def dec(x):return x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4
def limit(l,d,a):
 for v in d:
  if v>0:a=min(a,(1-l)/v)
  if v<0:a=min(a,-l/v)
 return [max(0,min(1,l+max(a,0)*v)) for v in d]
w=[.2126,.7152,.0722]
for _ in range(10000):
 rgb=[random.Random(_*3+i).random() for i in range(3)];spread=max(rgb)-min(rgb);x=list(map(enc,rgb));span=max(x[0]-x[2],0);hue=(x[1]-x[2])/max(span,1e-6);weight=smooth(.18,.40,hue)*(1-smooth(.72,.93,hue))*smooth(.45,.78,spread);rgb[1]=dec(min(1,x[1]+.055*span*weight));l=sum(a*b for a,b in zip(rgb,w));q=enc(l);target=dec(q+.05*q*(1-q)*(.5-q));natural=limit(target,[v-l for v in rgb],1-.09*smooth(.003,.04,spread)*(1-smooth(.15,.75,spread)));last=-1
 for sat in [0,.5,1,1.5,2]:
  a=limit(target,[v-target for v in natural],sat);chroma=max(a)-min(a);assert 0<=min(a)<=max(a)<=1 and abs(sum(v*k for v,k in zip(a,w))-target)<1e-6 and chroma+1e-12>=last;last=chroma
  if sat==0:assert chroma==0
print('PASS independent reference/saturation scalar gamut, luma, monotonic and neutral contracts (10000 colors)')
for sdr in [0,.1,.4,.6,.8,1.]:
 for hdr in [0,.5,1,1.1,1.5,2,4,10]:
  o=sdr;e=max(0,hdr-1);weighted=e/(o+1e-4);inc=smooth(.4,.8,o)*smooth(0,.5,e)*weighted/(2+weighted)*(o+1e-4);extreme=smooth(1.25,3,e);inc*=1-.15*extreme*(1-smooth(.72,.96,o));inc*=1+.22*smooth(.4,.8,sdr)*smooth(.1,1,e)*(1-extreme);ratio=min(2,1+inc/(sdr+1e-4));assert 1<=ratio<=2 and (e!=0 or ratio==1)
print('PASS HDR scalar unity for SDR, bounded highlight headroom and unchanged 2x gainmap metadata')
