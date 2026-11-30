package android.content;
import java.util.*;
public class Context {
 public static final int MODE_PRIVATE=0;
 final Map<String,Map<String,Boolean>> store=new HashMap<>();
 public SharedPreferences getSharedPreferences(String name,int mode){
  var m=store.computeIfAbsent(name,k->new HashMap<>());
  return new SharedPreferences(){ public boolean getBoolean(String k,boolean d){return m.getOrDefault(k,d);}
   public Editor edit(){return new Editor(){public Editor putBoolean(String k,boolean v){m.put(k,v);return this;}public void apply(){}};}};
 }
}
