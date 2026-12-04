import com.particlesdevs.photoncamera.processing.experimentc.*;
import java.nio.*;
import java.util.*;
public class Iris27020RendezvousTest {
    static int checks;
    static void check(boolean c){checks++;if(!c)throw new AssertionError("check "+checks);}
    static Iris27020CAuxiliaryPolicy.Plan plan(){
        ByteBuffer b=ByteBuffer.allocate(32*32*2).order(ByteOrder.nativeOrder());
        for(int i=0;i<32*32;i++) b.putShort(i*2,(short)(i<128?1023:8));
        var e=Iris27020CAuxiliaryPolicy.measure(b,64,0,0,32,32,1023,new float[4]);
        double[] s={0.001,0.001,0.001,0.001},r={0.0001,0.0001,0.0001,0.0001};
        var n=new Iris27020CAuxiliaryPolicy.Noise(50,s,r);
        var g=new Iris27020CAuxiliaryPolicy.Noise(800,s,r);
        return Iris27020CAuxiliaryPolicy.plan(true,true,800000,50,30,10000,800,5,e,n,List.of(g));
    }
    public static void main(String[] args){
        var p=plan();check(p.auxiliary.size()==5);check(p.normalCount==30);
        List<Integer> released=new ArrayList<>();
        var j=new Iris27020CAuxiliaryRendezvous<Integer,String>(p,released::add);
        var a=p.auxiliary.get(0);var b=p.auxiliary.get(1);var c=p.auxiliary.get(2);var d=p.auxiliary.get(3);var e=p.auxiliary.get(4);
        check(!j.owns(100));check(!j.raw(100,99));check(released.equals(List.of(99)));
        check(j.start(a,101,1));check(!j.start(a,102,2));check(!j.start(b,101,2));check(j.start(b,102,2));
        check(j.start(c,103,3));check(j.start(d,104,4));check(j.start(e,105,5));
        check(!j.total(a,101,99,a.shutterNs,a.iso,"foreign",true));
        check(j.raw(101,1));check(!j.raw(101,11));check(j.total(a,101,1,a.shutterNs,a.iso,"A",true));
        check(j.total(b,102,2,b.shutterNs,b.iso,"B",true));check(j.raw(102,2));
        check(j.raw(103,3));check(!j.total(c,103,3,c.shutterNs+1,c.iso,"bad shutter",true));
        check(j.raw(104,4));check(!j.total(d,104,4,d.shutterNs,d.iso,"uncalibrated",false));
        check(j.raw(105,5));check(!j.allResolved());
        String audit=j.audit27021();check(audit.contains(":start=true:raw=true:meta=true:rejected=false"));check(audit.contains(":start=true:raw=false:meta=false:rejected=true"));check(audit.contains(":start=true:raw=true:meta=false:rejected=false"));
        var pairs=j.seal();check(pairs.size()==2);check(pairs.get(0).raw==1&&pairs.get(1).raw==2);check(pairs.get(0).metadata.equals("A"));
        check(!j.raw(105,15));check(released.containsAll(List.of(99,11,3,4,5,15)));check(!released.contains(1)&&!released.contains(2));
        j.close();j.close();check(released.size()==8);check(new HashSet<>(released).size()==released.size());
        var x=new Iris27020CAuxiliaryRendezvous<Integer,String>(p,released::add);check(x.start(a,110,7));check(x.raw(110,6));x.reject(a);check(released.contains(6));check(!x.total(a,110,7,a.shutterNs,a.iso,"late",true));check(x.seal().isEmpty());x.close();
        System.out.println("PASS "+checks+" auxiliary ownership assertions");
    }
}
