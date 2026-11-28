import pathlib,subprocess,tempfile,sys
R=pathlib.Path(__file__).resolve().parent
J=R/'app/src/main/java/com/particlesdevs/photoncamera/settings/Iris26982CSharpenSettings.java'
def run(*a):subprocess.run(list(map(str,a)),cwd=R,check=True)
with tempfile.TemporaryDirectory(prefix='27001-host-') as d:
 t=pathlib.Path(d)
 run('javac','-d',t,R/'Parse27001Java.java')
 run('java','-cp',t,'Parse27001Java',*[R/p for p in (R/'27001_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines() if p.endswith('.java')])
 files={
 'android/content/Context.java':'package android.content; public class Context { public Context getApplicationContext(){return this;} }',
 'android/content/SharedPreferences.java':'package android.content; public interface SharedPreferences { String getString(String k,String d); boolean contains(String k); Editor edit(); interface Editor { Editor putString(String k,String v); void apply(); }}',
 'androidx/preference/PreferenceDataStore.java':'package androidx.preference; public class PreferenceDataStore { public String getString(String k,String d){return d;} public void putString(String k,String v){} }',
 'androidx/preference/PreferenceManager.java':'''package androidx.preference; import android.content.*; import java.util.*; public class PreferenceManager { static final Map<String,String> map=new HashMap<>(); static final SharedPreferences prefs=new SharedPreferences(){ public String getString(String k,String d){return map.getOrDefault(k,d);} public boolean contains(String k){return map.containsKey(k);} public Editor edit(){return new Editor(){public Editor putString(String k,String v){map.put(k,v);return this;}public void apply(){}};}}; public static SharedPreferences getDefaultSharedPreferences(Context c){return prefs;} }''',
 'TestMaster.java':'''import android.content.Context; import com.particlesdevs.photoncamera.settings.Iris26982CSharpenSettings; public class TestMaster { static void ck(boolean b){if(!b)throw new AssertionError();} public static void main(String[] args){Context c=new Context();var s=Iris26982CSharpenSettings.class;int b=Iris26982CSharpenSettings.MASTER;String k=Iris26982CSharpenSettings.uiKey(b);var a=Iris26982CSharpenSettings.forSelectedLens(c,"0-2","2",b,null);ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==0.2f);a.putString(k,"0.36");ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==0.4f);ck(Iris26982CSharpenSettings.freezeMaster(c,"0-3","3")==0.2f);a.putString(k,"4");ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==1f);a.putString(k,"-1");ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==0f);a.putString(k,"NaN");ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==0.2f);var band=Iris26982CSharpenSettings.forSelectedLens(c,"0-2","2",0,null);band.putString(Iris26982CSharpenSettings.uiKey(0),"1.87");ck(Iris26982CSharpenSettings.freezeSelectedLens(c,"0-2","2")[0]==1.9f);ck(Iris26982CSharpenSettings.freezeMaster(c,"0-2","2")==0.2f);System.out.println("PASS actual Java per-lens master store with preference stubs, defaults, snap, clamp, isolation and legacy band behavior");}}'''}
 for name,src in files.items():p=t/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(src)
 run('javac','-d',t,J,*[t/x for x in files]);run('java','-cp',t,'TestMaster')
 run(sys.executable,'-S',R/'test_27001_math.py')

# V2: actual full Java owner and the exact Kotlin shutter initializer, not a source-token check.
# The V1 regression is regenerated from the corrected source and pinned to its original SHA.
import hashlib,re
P='com/particlesdevs/photoncamera/'
java=R/'app/src/main/java'
owner=java/(P+'processing/processor/IrisMotionSettings.java')
shutter=java/'com/hinnka/mycamera/processor/Iris26972CCamera2ShutterSession.kt'
method='''    public static float currentCOffShadow27001() {
        SettingsManager sm = PhotonCamera.getSettingsManagerStatic();
        return sm == null ? 0f : snap01(getFloat(sm, KEY_SHADOWS, 0f), -1f, 1f);
    }

'''
fixed=owner.read_text();assert fixed.count(method)==1
marker='        public static Snapshot current() { return current(false); }'
assert fixed.count(marker)==1
bad=fixed.replace(method,'').replace(marker,'    '+method+'    public static Snapshot current() { return current(false); }')
assert hashlib.sha256(bad.encode()).hexdigest()=='7f26964d0140a4fc6d01de5093b600206b642e9ed1af0b281de7d5838edd0bca'
expr=re.search(r'    private val frozenShadows27001 = .*? else 0f',shutter.read_text(),re.S).group(0)
assert expr.count('\n')==1 and '.IrisMotionSettings.currentCOffShadow27001()' in expr
with tempfile.TemporaryDirectory(prefix='27001-v2-owner-') as d:
 t=pathlib.Path(d)
 fixtures={
 P+'app/PhotonCamera.java':'''package com.particlesdevs.photoncamera.app; import com.particlesdevs.photoncamera.settings.SettingsManager; public class PhotonCamera { public static SettingsManager manager; public static SettingsManager getSettingsManagerStatic(){return manager;} }''',
 P+'settings/SettingsManager.java':'''package com.particlesdevs.photoncamera.settings; import java.util.*; public class SettingsManager { public static final String SCOPE_GLOBAL="global"; private final Map<String,String> map=new HashMap<>(); public String getString(String s,String k,String d){return map.getOrDefault(k,d);} public boolean getBoolean(String s,String k,boolean d){return map.containsKey(k)?Boolean.parseBoolean(map.get(k)):d;} public void set(String s,String k,String v){map.put(k,v);} public void set(String s,String k,boolean v){map.put(k,Boolean.toString(v));} }''',
 P+'settings/PreferenceKeys.java':'''package com.particlesdevs.photoncamera.settings; public class PreferenceKeys { public static boolean isHdrxNrOn(){return true;} }''',
 P+'settings/TunableInjector.java':'''package com.particlesdevs.photoncamera.settings; public class TunableInjector { public static void inject(Object v){} }''',
 'ShutterOwner.kt':'''import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager
import com.particlesdevs.photoncamera.processing.processor.IrisMotionSettings
class ShutterOwner(night:Boolean,rawSaver:Int) {
'''+expr+'''
    fun value()=frozenShadows27001
}
fun main(){
    fun take(night:Boolean=false,rawSaver:Int=0)=ShutterOwner(night,rawSaver).value()
    check(take()==0f)
    val sm=SettingsManager();PhotonCamera.manager=sm
    check(take()==0f)
    for ((v,w) in listOf("-0.64" to -0.6f,"0.64" to 0.6f,"-2" to -1f,"2" to 1f,"NaN" to 0f,"bad" to 0f)){
        sm.set(SettingsManager.SCOPE_GLOBAL,IrisMotionSettings.KEY_SHADOWS,v)
        check(take()==w);check(take(true)==0f);check(take(false,2)==0f)
    }
    sm.set(SettingsManager.SCOPE_GLOBAL,IrisMotionSettings.KEY_SHADOWS,"-0.5")
    val frozen=ShutterOwner(false,0)
    check(IrisMotionSettings.current().shadows==0.30f)
    sm.set(SettingsManager.SCOPE_GLOBAL,IrisMotionSettings.KEY_SHADOWS,"0.5")
    check(frozen.value()==-0.5f);check(take()==0.5f)
    println("PASS actual Java outer owner and exact Kotlin shutter initializer, signed range, default, invalid input, Night/DNG bypass, legacy snapshot and shutter freeze")
}
'''}
 for name,src in fixtures.items():p=t/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(src)
 for name,src in [('negative',bad),('positive',fixed)]:
  folder=t/name;folder.mkdir();f=folder/'IrisMotionSettings.java';f.write_text(src);classes=folder/'classes';classes.mkdir()
  run('javac','-d',classes,f,java/(P+'settings/annotations/Tunable.java'),*[t/x for x in fixtures if x.endswith('.java')])
  cmd=['kotlinc',str(t/'ShutterOwner.kt'),'-classpath',str(classes),'-include-runtime','-d',str(folder/'test.jar')]
  result=subprocess.run(cmd,cwd=R,capture_output=True,text=True)
  if name=='negative':
   assert result.returncode!=0 and re.search(r'unresolved reference.*currentCOffShadow27001',result.stdout+result.stderr,re.I),result.stdout+result.stderr
   print('PASS exact V1 Kotlin unresolved reference reproduced; V1 rejected')
  else:
   assert result.returncode==0,result.stdout+result.stderr
   run('java','-cp',str(folder/'test.jar')+':'+str(classes),'ShutterOwnerKt')
