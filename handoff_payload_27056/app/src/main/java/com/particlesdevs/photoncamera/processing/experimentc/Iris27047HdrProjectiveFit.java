package com.particlesdevs.photoncamera.processing.experimentc;
import java.util.*;
/** Exact GPU-correspondence model fitter tested on host. No CPU image tracker. */
public final class Iris27047HdrProjectiveFit {
    private Iris27047HdrProjectiveFit(){}
    public static final class Result {
        public final boolean accepted;public final String reason;
        public final int matches;public final double train,heldOut,maxRawShift,p90Raw;
        private final double[] h;
        Result(boolean ok,String why,int n,double t,double v,double shift,double p90,double[] H){accepted=ok;reason=why;matches=n;train=t;heldOut=v;maxRawShift=shift;p90Raw=p90;h=H==null?null:H.clone();}
        public double[] homography(){return h==null?null:h.clone();}
        public String toString(){return "accepted="+accepted+" reason="+reason+" matches="+matches+" train="+train+" heldOut="+heldOut+" maxRawShift="+maxRawShift+" p90Raw="+p90Raw+" H="+Arrays.toString(h);}
    }
    private record Pt(double x,double y){}
    private record Match(Pt a,Pt b){}
    private static double[] solve(double[][] a,double[] b){int n=b.length;for(int i=0;i<n;i++){int p=i;for(int j=i+1;j<n;j++)if(Math.abs(a[j][i])>Math.abs(a[p][i]))p=j;if(Math.abs(a[p][i])<1e-12)return null;double[] t=a[p];a[p]=a[i];a[i]=t;double z=b[p];b[p]=b[i];b[i]=z;double d=a[i][i];for(int j=i;j<n;j++)a[i][j]/=d;b[i]/=d;for(int j=0;j<n;j++)if(j!=i){double f=a[j][i];for(int k=i;k<n;k++)a[j][k]-=f*a[i][k];b[j]-=f*b[i];}}return b;}
    private static double[] multiply(double[] a,double[] b){double[] c=new double[9];for(int i=0;i<3;i++)for(int j=0;j<3;j++)for(int k=0;k<3;k++)c[i*3+j]+=a[i*3+k]*b[k*3+j];return c;}
    private static double[] fit(List<Match> a,int w,int h){if(a.size()<4)return null;double scale=2./Math.max(w,h),cx=w*.5,cy=h*.5;double[][] ata=new double[8][8];double[] atb=new double[8];
        for(Match m:a){double x=(m.a.x-cx)*scale,y=(m.a.y-cy)*scale,u=(m.b.x-cx)*scale,v=(m.b.y-cy)*scale;double[][] rows={{x,y,1,0,0,0,-u*x,-u*y},{0,0,0,x,y,1,-v*x,-v*y}};double[] rhs={u,v};for(int r=0;r<2;r++)for(int i=0;i<8;i++){atb[i]+=rows[r][i]*rhs[r];for(int j=0;j<8;j++)ata[i][j]+=rows[r][i]*rows[r][j];}}
        double[] s=solve(ata,atb);if(s==null)return null;double[] H=Arrays.copyOf(s,9);H[8]=1;H=multiply(new double[]{1/scale,0,cx,0,1/scale,cy,0,0,1},multiply(H,new double[]{scale,0,-cx*scale,0,scale,-cy*scale,0,0,1}));if(Math.abs(H[8])<1e-12)return null;double k=H[8];for(int i=0;i<9;i++){H[i]/=k;if(!Double.isFinite(H[i]))return null;}return H;
    }
    private static Pt project(double[] h,Pt p){double d=h[6]*p.x+h[7]*p.y+h[8];return new Pt((h[0]*p.x+h[1]*p.y+h[2])/d,(h[3]*p.x+h[4]*p.y+h[5])/d);}
    private static double error(double[] h,Match m){Pt p=project(h,m.a);double e=Math.hypot(p.x-m.b.x,p.y-m.b.y);return Double.isFinite(e)?e:Double.POSITIVE_INFINITY;}
    private static boolean distributed(List<Match>a,int w,int h){int bits=0;for(Match m:a)bits|=1<<((m.a.x>w*.5?1:0)+(m.a.y>h*.5?2:0));return Integer.bitCount(bits)>=3;}
    private static Result qualify(List<Match> all,int w,int h,boolean shortRole){int n=all.size();if(n<48)return new Result(false,"insufficient distributed support",n,0,0,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,null);
        ArrayList<Match> copy=new ArrayList<>(all);Collections.shuffle(copy,new Random(27047));int t=n/4;List<Match> test=copy.subList(0,t),train=copy.subList(t,n);Random rng=new Random(27047);ArrayList<Match> best=new ArrayList<>();double bestError=Double.POSITIVE_INFINITY;double[] H=null;
        for(int it=0;it<3000;it++){ArrayList<Match> pick=new ArrayList<>(4);while(pick.size()<4){Match m=train.get(rng.nextInt(train.size()));if(!pick.contains(m))pick.add(m);}double[] model=fit(pick,w,h);if(model==null)continue;ArrayList<Match> in=new ArrayList<>();double cost=0;for(Match m:train){double e=error(model,m);if(e<=1){in.add(m);cost+=e*e;}}if(in.size()>best.size()||(in.size()==best.size()&&cost<bestError)){best=in;bestError=cost;H=model;}if(it>=128&&best.size()>=.97*train.size())break;}
        if(H==null||best.size()<4)return new Result(false,"no projective model",n,0,0,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,null);
        for(int it=0;it<2;it++){double[] refined=fit(best,w,h);if(refined!=null)H=refined;ArrayList<Match> next=new ArrayList<>();for(Match m:train)if(error(H,m)<=1)next.add(m);if(next.size()<4)break;best=next;}
        ArrayList<Match> hold=new ArrayList<>();double[] errors=new double[test.size()];for(int i=0;i<test.size();i++){errors[i]=error(H,test.get(i));if(errors[i]<=1)hold.add(test.get(i));}Arrays.sort(errors);double pos=.9*(errors.length-1);int lo=(int)pos,hi=Math.min(lo+1,errors.length-1);double p90=2*(errors[lo]+(errors[hi]-errors[lo])*(pos-lo));
        double shift=0;boolean valid=true;for(Pt p:List.of(new Pt(0,0),new Pt(w,0),new Pt(w,h),new Pt(0,h),new Pt(w*.5,h*.5))){double den=H[6]*p.x+H[7]*p.y+H[8];Pt q=project(H,p);shift=Math.max(shift,2*Math.hypot(q.x-p.x,q.y-p.y));valid&=den>=.8&&den<=1.2;}double f=(double)best.size()/train.size(),v=(double)hold.size()/test.size();String reason=!valid||shift>(shortRole?15:28)?"field safety limit":f<.65||v<.65||!distributed(best,w,h)||!distributed(hold,w,h)?"held-out spatial consistency":"qualified";return new Result(reason.equals("qualified"),reason,n,f,v,shift,p90,H);
    }
    /** Runtime geometry authority consumes the compact correspondence buffer
     * from the independent GPU tracker. Invalid/sentinel entries are omitted;
     * model training and held-out checks are identical for host and Android. */
    public static Result fitGpuMatches(float[] points,int w,int h,boolean shortRole){
        if(points==null||points.length%4!=0||points.length>4*4096||w<16||h<16)throw new IllegalArgumentException("GPU match buffer");
        ArrayList<Match> valid=new ArrayList<>();HashSet<Long> seen=new HashSet<>();
        for(int i=0;i<points.length;i+=4){float x=points[i],y=points[i+1],u=points[i+2],v=points[i+3];
            if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(u)||!Float.isFinite(v)||x<5||x>=w-5||y<5||y>=h-5||u<5||u>=w-5||v<5||v>=h-5||Math.hypot(u-x,v-y)>=32)continue;
            long key=((long)Float.floatToIntBits(x)<<32)|(Float.floatToIntBits(y)&0xffffffffL);if(!seen.add(key))continue;
            valid.add(new Match(new Pt(x,y),new Pt(u,v)));
        }
        return qualify(valid,w,h,shortRole);
    }
    /** A cell is certified only if every corner is strictly inside the convex hull
     * of accurately registered bidirectional features, with a nearby good track and
     * no contradictory nearby track. The radii derive from the existing feature grid.
     * This does not establish motion inside clipped pixels; it is additional evidence
     * for a conservative radiometric lower bound, never for observed SHORT detail.
     * 0.25 denotes nearby good track without a full local certificate; 1 retains
     * exactly the prior hull/contradiction qualification. -0.25 denotes two
     * nearby independently tracked features with coherent residual motion. */
    public static float[] localCensorCertificate(float[] points,double[] H,int w,int h,int gx,int gy){
        if(points==null||points.length%4!=0||points.length>4*4096||H==null||H.length!=9||w<16||h<16||gx<=0||gy<=0||gx>64||gy>64)throw new IllegalArgumentException("local HDR certificate");
        final int cw=gx*8,ch=gy*8;
        final float[] out=new float[cw*ch];
        for(double d:H)if(!Double.isFinite(d))return out;
        ArrayList<Match> all=new ArrayList<>();HashSet<Long> seen=new HashSet<>();
        for(int i=0;i<points.length;i+=4){
            float x=points[i],y=points[i+1],u=points[i+2],v=points[i+3];
            if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(u)||!Float.isFinite(v)||x<5||x>=w-5||y<5||y>=h-5||u<5||u>=w-5||v<5||v>=h-5||Math.hypot(u-x,v-y)>=32)continue;
            long key=((long)Float.floatToIntBits(x)<<32)|(Float.floatToIntBits(y)&0xffffffffL);
            if(!seen.add(key))continue;
            all.add(new Match(new Pt(x,y),new Pt(u,v)));
        }
        all.sort(Comparator.comparingDouble((Match m)->m.a.x).thenComparingDouble(m->m.a.y));
        final int n=all.size();double[] err=new double[n], rx=new double[n], ry=new double[n];Pt[] a=new Pt[n];
        for(int i=0;i<n;i++){Match m=all.get(i);Pt q=project(H,m.a);rx[i]=m.b.x-q.x;ry[i]=m.b.y-q.y;err[i]=error(H,m);a[i]=m.a;}
        final double dx=(double)w/cw,dy=(double)h/ch,r=Math.min((double)w/gx,(double)h/gy),margin=.5*Math.hypot(dx,dy);
        if(r<=margin)return out;
        final double near=(r-margin)*(r-margin),far=(2*r-margin)*(2*r-margin),veto=(r+margin)*(r+margin);
        Pt[] support=new Pt[n],hull=new Pt[2*n+1];
        for(int y=0;y<ch;y++)for(int x=0;x<cw;x++){
            double lx=Math.ceil((double)x*w/cw-.5),ly=Math.ceil((double)y*h/ch-.5),hx=Math.ceil((double)(x+1)*w/cw-.5)-1,hy=Math.ceil((double)(y+1)*h/ch-.5)-1;
            if(hx<lx||hy<ly)continue;
            double cx=(lx+hx)*.5,cy=(ly+hy)*.5;
            int count=0,first=-1,second=-1;double firstD=Double.POSITIVE_INFINITY,secondD=Double.POSITIVE_INFINITY;boolean nearest=false,contradiction=false;
            for(int i=0;i<n;i++){
                double ex=a[i].x-cx,ey=a[i].y-cy,d=ex*ex+ey*ey;
                if(d<firstD){second=first;secondD=firstD;first=i;firstD=d;}else if(d<secondD){second=i;secondD=d;}
                if(err[i]>1.0&&d<=veto)contradiction=true;
                if(err[i]<=.5&&d<=far){support[count++]=a[i];nearest|=d<=near;}
            }
            // 0.25 only records a nearby independently registered feature;
            // it is NOT a local certificate, and cannot qualify observed detail.
            if(count>0)out[y*cw+x]=.25f;
            // Coherent residuals from two independent nearby features are motion
            // evidence, not an inference from clipped intensity or minor shake.
            if(second>=0&&secondD<=far&&err[first]>2.0&&err[second]>2.0
                    &&Math.hypot(rx[first]-rx[second],ry[first]-ry[second])<=.5*Math.max(err[first],err[second]))
                out[y*cw+x]=-.25f;
            if(contradiction||!nearest||count<3)continue;
            int k=0;
            for(int i=0;i<count;i++){while(k>=2&&cross(hull[k-2],hull[k-1],support[i].x,support[i].y)<=0)k--;hull[k++]=support[i];}
            int lower=k;
            for(int i=count-2;i>=0;i--){while(k>lower&&cross(hull[k-2],hull[k-1],support[i].x,support[i].y)<=0)k--;hull[k++]=support[i];}
            if(k<4)continue;
            boolean inside=true;
            for(int i=0;i<k-1;i++){
                Pt u=hull[i],v=hull[i+1];double edge=Math.hypot(v.x-u.x,v.y-u.y);
                if(cross(u,v,lx,ly)<=edge||cross(u,v,hx,ly)<=edge||cross(u,v,lx,hy)<=edge||cross(u,v,hx,hy)<=edge){inside=false;break;}
            }
            if(inside)out[y*cw+x]=1f;
        }
        return out;
    }
    private static double cross(Pt a,Pt b,double x,double y){return (b.x-a.x)*(y-a.y)-(b.y-a.y)*(x-a.x);}

}
