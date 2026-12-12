import com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy;
import java.util.Arrays;
public class Snapshot62Test {
 static int tests=0;
 static void check(boolean b){if(!b)throw new AssertionError("test "+tests);tests++;}
 public static void main(String[] args){
  long m=1_000_000L;
  check(Iris27062CSnapshotPolicy.freshnessNs(133*m)==399*m);
  check(Iris27062CSnapshotPolicy.freshnessNs(0)==150*m);
  check(Iris27062CSnapshotPolicy.freshnessNs(Long.MAX_VALUE)==750*m);
  check(Iris27062CSnapshotPolicy.fresh(2000*m,1990*m,1900*m,true,399*m));
  check(!Iris27062CSnapshotPolicy.fresh(2000*m,2001*m,1900*m,true,399*m));
  check(!Iris27062CSnapshotPolicy.fresh(2000*m,1990*m,1600*m,true,399*m));
  check(Iris27062CSnapshotPolicy.fresh(2000*m,1990*m,1600*m,false,399*m));
  check(!Iris27062CSnapshotPolicy.fresh(2000*m,1600*m,1990*m,false,399*m));
  check(Iris27062CSnapshotPolicy.contiguousSuffix(new long[]{100*m,233*m,366*m,1736*m,1869*m},133*m)==3);
  check(Iris27062CSnapshotPolicy.contiguousSuffix(new long[]{100*m,233*m,366*m},133*m)==0);
  check(Arrays.equals(Iris27062CSnapshotPolicy.anchorEpoch(new long[]{100*m,1470*m,1603*m},0,17*m),new int[]{0,1}));
  check(Arrays.equals(Iris27062CSnapshotPolicy.anchorEpoch(new long[]{100*m,233*m,366*m},1,17*m),new int[]{0,3}));
  check(Arrays.equals(Iris27062CSnapshotPolicy.anchorEpoch(new long[]{100*m,700*m,1300*m},1,200*m),new int[]{0,3}));
  check(Iris27062CSnapshotPolicy.severeBlur(1,10,3,1,2000,10,1,2000));
  check(!Iris27062CSnapshotPolicy.severeBlur(1,10,1,1,2000,10,1,2000));
  check(!Iris27062CSnapshotPolicy.severeBlur(9,10,3,1,2000,10,1,2000));
  check(!Iris27062CSnapshotPolicy.severeBlur(Double.NaN,10,3,1,2000,10,1,2000));
  System.out.println("PASS actual snapshot policy: "+tests+" cases");
 }
}
