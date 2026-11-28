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
