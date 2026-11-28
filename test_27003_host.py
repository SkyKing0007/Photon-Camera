#!/usr/bin/env python3
"""Compile exact current MGC/geometry/settings math and parse changed Android source; no Android assembly claim."""
import pathlib,subprocess,sys,tempfile,shutil,re,xml.etree.ElementTree as ET,os
R=pathlib.Path(sys.argv[1]).resolve() if len(sys.argv)>1 else pathlib.Path(__file__).resolve().parent
app=R/'app'; J=app/'src/main/java'; P=J/'com/particlesdevs/photoncamera'; K=J/'com/hinnka/mycamera/processor/experimentc/original129'
def find(name):
 p=list(J.rglob(name));assert len(p)==1,(name,p);return p[0]
def run(*args,**kw):subprocess.run([str(x) for x in args],check=True,**kw)
with tempfile.TemporaryDirectory(prefix='27003-host-') as td:
 t=pathlib.Path(td);classes=t/'classes';classes.mkdir()
 # Android boundaries mocked only; actual geometry, native MGC and preference data store code compiled.
 files={
 'Rect.kt':'''package android.graphics
 data class Rect(var left:Int,var top:Int,var right:Int,var bottom:Int){
 constructor(r:Rect):this(r.left,r.top,r.right,r.bottom)
 fun width()=right-left;fun height()=bottom-top;val isEmpty get()=width()<=0||height()<=0
 fun contains(r:Rect)=left<=r.left&&top<=r.top&&right>=r.right&&bottom>=r.bottom
 }
 ''',
 'Size.kt':'''package android.util
 data class Size(val width:Int,val height:Int)
 object Log { @JvmStatic fun i(tag:String,msg:String)=0 }
 ''',
 'Camera.kt':'''package android.hardware.camera2
 class CameraCharacteristics
 class CaptureResult
 ''',
 'Metadata.kt':'''package com.hinnka.mycamera.processor.experimentc.original129.raw
 import android.graphics.Rect
 import com.hinnka.mycamera.processor.experimentc.original129.camera.RawBlackBorderCrop
 data class RawMetadata(val width:Int=0,val height:Int=0,val lensShadingMap:FloatArray?=null,val lensShadingMapWidth:Int=0,val lensShadingMapHeight:Int=0,val lensShadingMapGrid:Any?=null,val afRegions:Any?=null,val activeArray:Rect?=null,val defaultCrop:Rect?=null)
 object RawDefaultCropOverride {fun resolveRawBlackBorderDefaultCrop(width:Int,height:Int,rawBlackBorderCrop:RawBlackBorderCrop,metadataDefaultCrop:Rect?):Rect? {check(!rawBlackBorderCrop.hasCrop);return null}}
 ''',
 'RawProcessor.kt':'''package com.hinnka.mycamera.processor.experimentc.original129.utils
 import android.hardware.camera2.*
 import com.hinnka.mycamera.processor.experimentc.original129.raw.RawPhysicalCrop
 object RawProcessor {lateinit var crop:RawPhysicalCrop
 fun resolveCameraRawPhysicalCrop(w:Int,h:Int,c:CameraCharacteristics,r:CaptureResult)=crop}
 ''',
 'Context.java':'''package android.content; public class Context {public Context getApplicationContext(){return this;}}''',
 'SharedPreferences.java':'''package android.content; public interface SharedPreferences {String getString(String key,String fallback);boolean contains(String key);Editor edit();interface Editor {Editor putString(String k,String v);Editor remove(String k);void apply();}}''',
 'PreferenceDataStore.java':'''package androidx.preference;public abstract class PreferenceDataStore {public String getString(String k,String d){return d;} public void putString(String k,String v){}}''',
 'PreferenceManager.java':'''package androidx.preference;import java.util.*;import android.content.*;public class PreferenceManager {static final Map<String,String> m=new HashMap<>();static SharedPreferences p=new SharedPreferences(){public String getString(String k,String d){return m.getOrDefault(k,d);}public boolean contains(String k){return m.containsKey(k);}public Editor edit(){return new Editor(){public Editor putString(String k,String v){m.put(k,v);return this;}public Editor remove(String k){m.remove(k);return this;}public void apply(){}};}};public static SharedPreferences getDefaultSharedPreferences(Context c){return p;}}''',
 'SettingsTest.java':'''import android.content.Context;import androidx.preference.*;import com.particlesdevs.photoncamera.settings.Iris26982CSharpenSettings;public class SettingsTest{public static void main(String[] args){Context c=new Context();Iris26982CSharpenSettings.prepareUiAliases(c);for(int k=4;k<=6;k++){String key=Iris26982CSharpenSettings.uiKey(k);PreferenceDataStore a=Iris26982CSharpenSettings.forSelectedLens(c,"logical-5","5",k,null),b=Iris26982CSharpenSettings.forSelectedLens(c,"6","6",k,null);if(!a.getString(key,"").equals("1.00")||!b.getString(key,"").equals("1.00"))throw new AssertionError();for(String[] v:new String[][]{{"0.237","0.24"},{"-2","0.00"},{"5","1.00"},{"NaN","1.00"},{"0.37","0.37"}}){a.putString(key,v[0]);if(!a.getString(key,"").equals(v[1]))throw new AssertionError(v[0]);if(!b.getString(key,"").equals("1.00"))throw new AssertionError("other lens");}}for(float v:Iris26982CSharpenSettings.freezeContrast(c,"logical-5","5"))if(v!=.37f)throw new AssertionError();System.out.println("PASS real Java per-lens preference persistence, range, precision, defaults, frozen snapshot");}}''',
 'Syntax.java':'''import java.util.*;import javax.tools.*;import com.sun.source.util.*;public class Syntax{public static void main(String[] args)throws Exception{JavaCompiler c=ToolProvider.getSystemJavaCompiler();DiagnosticCollector<JavaFileObject>d=new DiagnosticCollector<>();try(StandardJavaFileManager f=c.getStandardFileManager(d,null,null)){JavacTask t=(JavacTask)c.getTask(null,f,d,List.of("-proc:none"),null,f.getJavaFileObjectsFromStrings(Arrays.asList(args)));for(var u:t.parse()){}for(var x:d.getDiagnostics())if(x.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(x.toString());}System.out.println("PASS javac syntax parse "+args.length+" changed Java files (not Android typecheck)");}}''',
 }
 for n,s in files.items():(t/n).write_text(s)
 # Original exact UI cap from unchanged production controller.
 z=find('IrisZoomController.java').read_text();a=z.index('    private static float safeGlobalMaximum(');b=z.index('\n    private static float clamp(',a);assert 'LOCAL_MAX_ZOOM = 30' in z and 'GLOBAL_MAX_ZOOM = 120' in z
 (t/'ZoomCap.java').write_text('public class ZoomCap {static final float LOCAL_MAX_ZOOM=30f,GLOBAL_MAX_ZOOM=120f;'+z[a:b].replace('private static','public static')+'}')
 run('javac','-d',classes,*t.glob('*.java'),find('Iris26982CSharpenSettings.java'),find('Iris26975COutputGeometry.java'))
 run('java','-cp',classes,'SettingsTest')
 names=['CaptureController.java','PreferenceKeys.java','Iris26982CSharpenSettings.java','SettingsActivity.java','UniversalSeekBarPreference.java'];run('java','-cp',classes,'Syntax',*[find(n) for n in names])
 # Compare actual existing native response at default against predecessor's original compiled source
 base=pathlib.Path(sys.argv[2]).resolve() if len(sys.argv)>2 else R/'.photon_27003_work/authority_27002'
 old=list((base/'app/src/main/java').rglob('MgcSharpenCurveBuilder.kt'));assert len(old)==1,old
 (t/'OldCurve.kt').write_text(old[0].read_text().replace('MgcSharpenCurveBuilder','MgcSharpenCurveBuilder27002'))
 (t/'Main.kt').write_text('''import com.hinnka.mycamera.processor.experimentc.original129.processor.*
 import com.hinnka.mycamera.processor.experimentc.original129.raw.*
 import com.hinnka.mycamera.processor.experimentc.original129.utils.RawProcessor
 import com.hinnka.mycamera.processor.experimentc.Iris26977CPhysicalGeometry
 import android.graphics.Rect
 import android.hardware.camera2.*
 import kotlin.math.abs
 fun main(){
 val def=PhotonSharpenTuning.DEFAULT
 for(snr in listOf(0f,5f,7.5f,10f,20f,30f,40f,60f,80f,120f))for(bands in listOf(PhotonSharpenBands(),PhotonSharpenBands(0f,.3f,2f),PhotonSharpenBands(2f,0f,1f))){
 val tune=def.copy(amount=bands);val orig=MgcSharpenCurveBuilder.build(snr,tune)
 check(orig.points.contentEquals(MgcSharpenCurveBuilder27002.build(snr,tune).points))
 check(orig.points.contentEquals(MgcSharpenCurveBuilder.build(snr,tune.copy(contrast27003=PhotonSharpenContrast27003(1f,1f,1f))).points))
 val zero=MgcSharpenCurveBuilder.build(snr,tune.copy(contrast27003=PhotonSharpenContrast27003(0f,0f,1f))).points
 val half=MgcSharpenCurveBuilder.build(snr,tune.copy(contrast27003=PhotonSharpenContrast27003(.5f,.5f,.5f))).points
 for(b in 0..2){for(p in 1..2){val x=b*5+p;check(zero[x+15]==zero[x]);check(abs(half[x+15]-(orig.points[x]+.5f*(orig.points[x+15]-orig.points[x])))<1e-6)};val h=b*5+3;check(half[h+15]<=orig.points[h+15]);check(abs((half[h+16]-half[h+15])-(orig.points[h+16]-orig.points[h+15]))<1e-6);if(bands[b]==0f)for(p in 0..4)check(half[b*5+p]==half[b*5+p+15])}
 }
 println("PASS exact native MGC tuning compiled, adaptive low/main fractions, high rolloff, master band zero, defaults")
 for((anchor,global) in listOf(.5f to 15f,1f to 30f,2f to 60f,3f to 90f,4f to 120f,4.1f to 120f,5f to 120f,10f to 120f)){
 check(abs(ZoomCap.safeGlobalMaximum(anchor)-global)<.001f);val local=global/anchor
 for(hw in listOf(1f,2f,10f).filter{it<=local})for(rotation in listOf(0,90,180,270)){
 val active=Rect(0,0,4000,3000);val w=(4000/hw).toInt() and -2;val h=(3000/hw).toInt() and -2;val l=((4000-w)/2) and -2;val t=((3000-h)/2) and -2
 val raw=Rect(l,t,l+w,t+h);RawProcessor.crop=RawPhysicalCrop(raw,4000,3000,active,0,0,4000,3000)
 val f=Iris26977CPhysicalGeometry.freezePhotoZoom27003(4000,3000,CameraCharacteristics(),CaptureResult(),rotation,local,local/hw)
 check(f.physicalCrop.sourceBounds==raw);check(f.geometry.cropLeft==l&&f.geometry.cropRight==l+w)
 check(abs(f.jpegCrop27003.width()-4000/local)<=2.1f);check(abs(f.jpegCrop27003.height()-3000/local)<=2.1f)
 check(f.jpegGeometry27003.cropLeft==l+f.jpegCrop27003.left);check(f.jpegNativeSize27003!!.width==4000)
 check(f.jpegGeometry27003.outputWidth==(if(rotation==90||rotation==270)3000 else 4000));check(f.jpegGeometry27003.outputHeight==(if(rotation==90||rotation==270)4000 else 3000))
 val original=Iris26977CPhysicalGeometry.freeze(4000,3000,CameraCharacteristics(),CaptureResult(),rotation);check(original.jpegGeometry27003===original.geometry)
 }
 }
 println("PASS actual optical cap function + physical crop/native output/rotation on eight optical anchors, three hardware caps")
 }''')
 run('kotlinc',*[p for p in t.glob('*.kt')],K/'processor/PhotonSharpenTuning.kt',K/'raw/MgcSharpenCurveBuilder.kt',K/'raw/RawDigitalZoomResampling.kt',K/'raw/RawPhysicalCrop.kt',K/'camera/RawBlackBorderCrop.kt',find('Iris26977CPhysicalGeometry.kt'),'-classpath',classes,'-include-runtime','-d',t/'host.jar')
 run('java','-cp',f'{t}/host.jar:{classes}','MainKt')
 # Original real Kotlin CPU scalar oracle and HDR numerical safeguards retained.
 if (R/'test_27003_math.py').is_file():run(sys.executable,'-S',R/'test_27003_math.py')
# Real XML parse and exact layout/icon inheritance; no visual device claim.
android='{http://schemas.android.com/apk/res/android}';auto='{http://schemas.android.com/apk/res-auto}'
xml=ET.parse(app/'src/main/res/xml/preferences.xml').getroot();nodes=list(xml.iter());keys=[n.get(android+'key') for n in nodes];i=keys.index('pref_iris_26982_c_mgc_band_2');prefix='pref_iris_26982_c_mgc_band_';assert keys[i+1:i+4]==[prefix+str(x) for x in (4,5,6)]
for n in nodes[i+1:i+4]:
 assert n.tag==nodes[i].tag and n.get(android+'layout')==nodes[i].get(android+'layout') and n.get(android+'icon')==nodes[i].get(android+'icon')
 assert n.get(auto+'minValue')=='0.0' and n.get(auto+'maxValue')=='1.0' and n.get(auto+'stepPerUnit')=='100' and n.get(android+'defaultValue')=='1.00'
 assert n.get(android+'summary')
print('PASS exact UI order, inherited layout/icon, decimals, default, valid XML')
