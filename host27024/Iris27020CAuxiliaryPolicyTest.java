import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy;
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.*;
import java.nio.*;
import java.util.*;

public class Iris27020CAuxiliaryPolicyTest {
    static int checks=0;
    static void check(boolean v,String m) { checks++; if(!v)throw new AssertionError(m); }
    static double[] four(double v){return new double[]{v,v,v,v};}
    static Noise n(int iso,double s,double o){return new Noise(iso,four(s),four(o));}
    static Evidence scene(int darkCols,int clipCols) {
        ByteBuffer b=ByteBuffer.allocate(128*96*2).order(ByteOrder.nativeOrder());
        float[] black={64,65,66,67};
        for(int y=0;y<96;y++)for(int x=0;x<128;x++){
            double s=x<darkCols?.006:x>=128-clipCols?.999:.3;
            float bl=black[(y&1)*2+(x&1)];
            b.putShort((short)Math.round(bl+s*(1023-bl)));
        }
        b.flip(); int pos=b.position();
        Evidence e=Iris27020CAuxiliaryPolicy.measure(b,256,0,0,128,96,1023,black);
        check(b.position()==pos,"measurement cannot mutate buffer position");return e;
    }
    static Plan p(boolean eligible,boolean matched,Evidence e,Noise normal,List<Noise> gains,int slots,long min){
        return Iris27020CAuxiliaryPolicy.plan(eligible,matched,323000,50,15,min,1600,slots,e,normal,gains);
    }
    public static void main(String[] args){
        Noise base=n(50,.000027,.0000004), high=n(1600,.000745,.00000233), bad=n(1600,.1,.1);
        Evidence mixed=scene(80,8), ordinary=scene(0,0);
        check(mixed.shadowShare>.6 && mixed.deepShadowShare>.6 && mixed.clippedShare>.06,"mixed RAW statistics");
        Plan q=p(true,true,mixed,base,List.of(high),5,1000);
        check(q.normalCount==15&&q.normalIso==50&&q.normalShutterNs==323000,"normal invariant");
        check(q.auxiliary.size()==5,"2 short and 3 gain probes");
        for(int i=0;i<5;i++){
            Request r=q.auxiliary.get(i);
            check(r.role==(i<2?Role.HIGHLIGHT_SHORT:Role.SHADOW_GAIN),"immutable role order");
            check(Iris27020CAuxiliaryPolicy.actualMatches(q,r,r.shutterNs,r.iso),"request/actual match");
            check(!Iris27020CAuxiliaryPolicy.actualMatches(q,r,323000,50),"normal cannot satisfy aux");
            if(i>=2)check(r.shutterNs==323000&&r.iso==1600,"same SS shadow gain");
        }
        check(p(false,true,mixed,base,List.of(high),5,1000).auxiliary.isEmpty(),"other modes untouched");
        check(p(true,false,mixed,base,List.of(high),5,1000).auxiliary.isEmpty(),"stale evidence rejected");
        check(p(true,true,null,base,List.of(high),5,1000).auxiliary.isEmpty(),"missing evidence rejected");
        check(p(true,true,ordinary,base,List.of(high),5,1000).auxiliary.isEmpty(),"ordinary scene unchanged");
        check(p(true,true,mixed,base,List.of(bad),5,1000).auxiliary.size()==2,"bad noise no gain capture");
        check(p(true,true,mixed,null,List.of(high),5,1000).auxiliary.size()==2,"uncalibrated no gain capture");
        check(p(true,true,mixed,base,List.of(high),2,1000).auxiliary.size()==2,"bounded memory slots");
        check(p(true,true,mixed,base,List.of(high),0,1000).auxiliary.isEmpty(),"no aux capacity");
        check(p(true,true,mixed,base,List.of(high),5,323000).auxiliary.size()==3,"min shutter prevents short");
        check(p(true,true,scene(10,0),base,List.of(high),5,1000).auxiliary.size()==1,"one shadow frame");
        check(p(true,true,scene(20,0),base,List.of(high),5,1000).auxiliary.size()==3,"deep shadow threshold");
        // A 20% shadow region without deep shadows would select 2; test via raw fixture below.
        ByteBuffer b=ByteBuffer.allocate(128*96*2).order(ByteOrder.nativeOrder());
        for(int y=0;y<96;y++)for(int x=0;x<128;x++)b.putShort((short)(x<26?105:350));b.flip();
        Evidence mid=Iris27020CAuxiliaryPolicy.measure(b,256,0,0,128,96,1023,new float[]{64,64,64,64});
        check(p(true,true,mid,base,List.of(high),5,1000).auxiliary.size()==2,"two shadow frames");
        Request shadow=q.auxiliary.get(2);
        check(!Iris27020CAuxiliaryPolicy.actualMatches(q,shadow,323001,1600),"no longer shadow shutter");
        check(!Iris27020CAuxiliaryPolicy.actualMatches(q,shadow,323000,800),"wrong gain rejected");
        check(Math.abs(high.variance(0,.005,1./32)-(.000745*.005/32+.00000233/1024))<1e-15,"variance transport");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.SHADOW_GAIN,.005,false,.16,1./32,1,base,high,0)>1,"beneficial shadow weighted");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.SHADOW_GAIN,.005,false,.99,1./32,1,base,high,0)==0,"clipped high ISO excluded");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.SHADOW_GAIN,.005,false,.16,1./32,0,base,high,0)==0,"alignment failure excluded");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.SHADOW_GAIN,.005,false,.16,1./32,1,base,bad,0)==0,"nonbeneficial gain excluded");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.SHADOW_GAIN,.2,false,.5,1./32,1,base,high,0)==0,"no gain assist in midtone");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.HIGHLIGHT_SHORT,1,true,.3,8,1,base,base,0)>0,"short restores radiance 2.4 (>1)");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.HIGHLIGHT_SHORT,.5,false,.0625,8,1,base,base,0)==0,"short cannot interfere with body exposure");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.HIGHLIGHT_SHORT,1,true,.01,8,1,base,base,0)==0,"mismatched short sample rejected");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.HIGHLIGHT_SHORT,1,true,.99,8,1,base,base,0)==0,"saturated short excluded");
        check(Iris27020CAuxiliaryPolicy.auxiliaryWeight(Role.HIGHLIGHT_SHORT,1,true,.3,8,Double.NaN,base,base,0)==0,"invalid alignment excluded");
        try{q.auxiliary.clear();throw new AssertionError("mutable plan");}catch(UnsupportedOperationException expected){checks++;}
        try{n(100,Double.NaN,.1);throw new AssertionError("bad noise accepted");}catch(IllegalArgumentException expected){checks++;}
        Plan probe=Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,323000,50,15,1000,1600,5,mixed,base);
        check(probe.auxiliary.size()==5,"bounded candidate gain probes");
        check(probe.auxiliary.get(2).iso==800&&probe.auxiliary.get(2).shutterNs==323000,"deep shadow probe same shutter");
        check(Iris27020CAuxiliaryPolicy.gainBeneficial(base,high),"actual gain benefit admitted");
        check(!Iris27020CAuxiliaryPolicy.gainBeneficial(base,bad),"bad actual gain rejected");
        check(!Iris27020CAuxiliaryPolicy.gainBeneficial(base,base),"no gain benefit at equal ISO");
        check(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,323000,50,15,0,1600,5,mixed,base).auxiliary.isEmpty(),"invalid shutter capability rejected");
        check(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,false,323000,50,15,1000,1600,5,mixed,base).auxiliary.isEmpty(),"stale evidence prevents probe");
        check(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,323000,50,15,1000,75,5,mixed,base).auxiliary.size()==2,"insufficient analog gain leaves shorts only");
        check(Iris27020CAuxiliaryPolicy.planWithGainProbe(true,true,323000,50,15,1000,1600,2,mixed,base).auxiliary.size()==2,"budget prevents probe");
        // The measured scene contains a deeper usable interval missed by the fixed x=.0078125 probe.
        Noise nr=n(100,.001,.000001), ng=n(800,.008,.00002048);
        ByteBuffer deepRaw=ByteBuffer.allocate(64*64*2).order(ByteOrder.nativeOrder());
        for(int i=0;i<4096;i++)deepRaw.putShort((short)100);deepRaw.flip();
        Evidence deepActual=Iris27020CAuxiliaryPolicy.measure(deepRaw,128,0,0,64,64,65535,new float[]{64,64,64,64});
        // Reference signal .00055; independently calibrated read variance improves only at low signal.
        ng=n(800,.008,.0000128);
        check(!Iris27020CAuxiliaryPolicy.gainBeneficial(nr,ng),"fixed probe misses deep benefit");
        check(Iris27020CAuxiliaryPolicy.beneficialShadowQuads(nr,ng,deepActual)>0,"actual deep signal admitted");
        check(Iris27020CAuxiliaryPolicy.beneficialShadowQuads(nr,ng,ordinary)==0,"no measured shadow no gain");
        check(Iris27020CAuxiliaryPolicy.beneficialShadowQuads(nr,bad,deepActual)==0,"bad sensor gain rejected");
        check(Iris27020CAuxiliaryPolicy.beneficialShadowQuads(nr,nr,deepActual)==0,"same gain rejected");
        System.out.println("PASS "+checks+" host assertions: RAW statistics, immutable NORMAL exposure, role counts, calibrated noise, budget, actual metadata, saturation and alignment weight math");
    }
}
