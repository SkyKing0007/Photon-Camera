import com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy;
public class Snapshot66Test {
 static int n; static void ck(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
 public static void main(String[] args){long m=1000000L;long a=10000*m;
  ck(Iris27062CSnapshotPolicy.snapshotGap27066(33*m)==500*m);
  ck(Iris27062CSnapshotPolicy.snapshotGap27066(200*m)==600*m);
  ck(Iris27062CSnapshotPolicy.contiguousSuffix(new long[]{a-1000*m,a-607*m,a},33*m)==2);
  ck(Iris27062CSnapshotPolicy.contiguousSuffix(new long[]{a-450*m,a-225*m,a},33*m)==0);
  ck(Iris27062CSnapshotPolicy.contiguousSuffix(new long[]{a,a},33*m)==1);
  for(long gap:new long[]{607,641,1370,2000})for(int i=0;i<14;i++)ck(Iris27062CSnapshotPolicy.ownedNormal27066(a+(gap+i*33)*m,a));
  ck(!Iris27062CSnapshotPolicy.ownedNormal27066(a,a));ck(!Iris27062CSnapshotPolicy.ownedNormal27066(0,a));ck(!Iris27062CSnapshotPolicy.ownedNormal27066(a,0));
  ck(Iris27062CSnapshotPolicy.completePinnedPair27066(a-33*m,a,true,false));
  ck(!Iris27062CSnapshotPolicy.completePinnedPair27066(a+33*m,a,true,false));ck(!Iris27062CSnapshotPolicy.completePinnedPair27066(a-33*m,a,false,false));ck(!Iris27062CSnapshotPolicy.completePinnedPair27066(a-33*m,a,true,true));
  ck(!Iris27062CSnapshotPolicy.completePinnedPair27066(a,0,true,false));
  ck(Iris27062CSnapshotPolicy.severeBlur(1,10,3,1,2000,10,1,2000));
  ck(!Iris27062CSnapshotPolicy.severeBlur(9,10,3,1,2000,10,1,2000));
  ck(!Iris27062CSnapshotPolicy.severeBlur(1,10,1,1,2000,10,1,2000));
  ck(Iris27062CSnapshotPolicy.longBlur(2,1,10,3,1,2000,10,1,2000,0,0));
  ck(!Iris27062CSnapshotPolicy.longBlur(2,1,10,3,1,2000,10,1,2000,.02,0));
  System.out.println("PASS actual snapshot/top-up, late pairing and existing blur policy: "+n+" cases");
 }
}
