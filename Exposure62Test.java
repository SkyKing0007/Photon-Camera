import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy;
import com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy;
import java.nio.*;
public class Exposure62Test {
 static int tests=0;
 static void check(boolean v){if(!v)throw new AssertionError("test "+tests);tests++;}
 public static void main(String[] args){
  var raw=ByteBuffer.allocate(64*64*2).order(ByteOrder.nativeOrder());
  for(int y=0;y<64;y++)for(int x=0;x<64;x++)raw.putShort((short)(y<32?20:4095));raw.flip();
  var e=Iris27020CAuxiliaryPolicy.measure(raw,128,0,0,64,64,4095,new float[4]);
  var n=new Iris27020CAuxiliaryPolicy.Noise(100,new double[]{.001,.001,.001,.001},new double[]{.0001,.0001,.0001,.0001});
  var p=Iris27020CAuxiliaryPolicy.planSnapshot27062(10_000_000L,100,15,1000,100_000_000L,50,200,5,10_000_000L,e,n);
  check(p.snapshot27062);check(p.normalCount==15);check(p.normalIso==100);check(p.normalShutterNs==10_000_000L);check(p.auxiliary.size()==5);
  var r=p.auxiliary.get(2);check(r.role==Iris27020CAuxiliaryPolicy.Role.SHADOW_GAIN);check(r.iso==200);check(r.shutterNs==40_000_000L);
  check(Iris27020CAuxiliaryPolicy.actualMatches(p,r,40_000_000L,200));check(!Iris27020CAuxiliaryPolicy.actualMatches(p,r,10_000_000L,200));check(!Iris27020CAuxiliaryPolicy.actualMatches(p,r,40_000_000L,400));
  check(Iris27020CAuxiliaryPolicy.physicalRoleMatches27062(10_000_000L,100,r.role,20_000_000L,100));check(!Iris27020CAuxiliaryPolicy.physicalRoleMatches27062(10_000_000L,100,r.role,10_000_000L,100));
  var capped=Iris27020CAuxiliaryPolicy.planSnapshot27062(10_000_000L,100,15,1000,30_000_000L,50,200,5,8_333_333L,e,n);
  check(capped.auxiliary.get(2).shutterNs==24_999_999L);
  var full=Iris27020CAuxiliaryPolicy.planSnapshot27062(10_000_000L,100,15,1000,100_000_000L,50,1600,5,0,e,n);
  check(full.auxiliary.get(2).iso==800);check(full.auxiliary.get(2).shutterNs==10_000_000L);
  check(Iris27062CSnapshotPolicy.longBlur(4,1,10,3,1,2000,20,1,2000,0,0));
  check(!Iris27062CSnapshotPolicy.longBlur(4,160,10,3,1,2000,20,1,2000,0,0));
  check(!Iris27062CSnapshotPolicy.longBlur(4,1,10,3,1,2000,20,1,2000,.1,0));
  check(!Iris27062CSnapshotPolicy.longBlur(4,1,10,1,1,2000,20,1,2000,0,0));
  System.out.println("PASS actual exposure and early LONG policy: "+tests+" synthetic host cases");
 }
}
