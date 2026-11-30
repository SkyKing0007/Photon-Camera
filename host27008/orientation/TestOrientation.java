import android.content.Context;
import com.particlesdevs.photoncamera.settings.Iris27008ExternalLensSettings;
public class TestOrientation {
 public static void main(String[] args){
  Context c=new Context();
  for(String id:new String[]{"0","2","5","0-5","0/5"})assert !Iris27008ExternalLensSettings.read(c,id);
  assert Iris27008ExternalLensSettings.write(c,"0-5",true);
  assert Iris27008ExternalLensSettings.read(c,"0/5");assert Iris27008ExternalLensSettings.read(c,"5");
  assert !Iris27008ExternalLensSettings.read(c,"0");assert !Iris27008ExternalLensSettings.read(c,"2");
  assert Iris27008ExternalLensSettings.write(c,"5",false);assert !Iris27008ExternalLensSettings.read(c,"0-5");
  assert !Iris27008ExternalLensSettings.write(c,"",true);
  int count=0;
  for(int sensor:new int[]{0,90,180,270})for(int rotation:new int[]{0,90,180,270})for(boolean enabled:new boolean[]{false,true}){
    int s=Iris27008ExternalLensSettings.orient(sensor,enabled);int out=Math.floorMod(s+rotation,360);
    assert out==Math.floorMod(sensor+rotation+(enabled?180:0),360);
    assert Math.floorMod(out-s,360)==rotation;
    if(enabled)assert Iris27008ExternalLensSettings.orient(s,true)==sensor;
    count++;
  }
  System.out.println("PASS actual lens setting per-lens defaults/alias/isolation and "+count+" rotation/output-matcher cases");
 }
}
