package com.hinnka.mycamera.processor.experimentc.original129.processor

/** Previously validated HDR registration and censor-aware support, feeding existing Sabre. */
internal object Iris27047SabreHdrShaders {
    val guide47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 guide;
        uniform highp sampler2D rawQuad;
        uniform vec4 black;
        uniform float white,ratio;
        uniform int cfa;
        int refl(int x,int n){if(n<=1)return 0;int t=2*(n-1),r=((x%t)+t)%t;return min(r,t-r);}
        vec2 greens(ivec2 p){vec4 r=max((texelFetch(rawQuad,p,0)-black)/max(vec4(white)-black,vec4(1.)),vec4(0.));return (cfa==0||cfa==3)?r.gb:r.ra;}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(rawQuad,0);
            const float k[5]=float[5](.054488685,.24420134,.40261995,.24420134,.054488685);
            float sum=0.;for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){ivec2 q=p+ivec2(x,y);q=ivec2(refl(q.x,sz.x),refl(q.y,sz.y));vec2 g=greens(q);sum+=k[x+2]*k[y+2]*.5*(g.x+g.y);}
            float v=min(sum*ratio,1.);vec2 g=greens(p);float bad=(max(g.x,g.y)>=.98||v>=.98)?1.:0.;
            guide=vec4(round(255.*log(1.+15.*v)/log(16.))/255.,bad,0.,0.);
        }
    """.trimIndent()
    val pyramid47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 guide;
        uniform highp sampler2D source;
        int refl(int x,int n){if(n<=1)return 0;int t=2*(n-1),r=((x%t)+t)%t;return min(r,t-r);}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy)*2,sz=textureSize(source,0);const float k[5]=float[5](.0625,.25,.375,.25,.0625);
            float sum=0.,bad=0.;for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){ivec2 q=p+ivec2(x,y);q=ivec2(refl(q.x,sz.x),refl(q.y,sz.y));vec2 z=texelFetch(source,q,0).rg;sum+=k[x+2]*k[y+2]*z.x;bad=max(bad,z.y);}
            guide=vec4(sum,bad,0.,0.);
        }
    """.trimIndent()
    val features47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(local_size_x=8,local_size_y=8) in;
        layout(std430,binding=0) buffer Points { vec4 pts[]; };
        uniform highp sampler2D guide;
        uniform ivec2 grid;
        shared float quality[64];shared vec2 positions[64];
        void main(){
            ivec2 tile=ivec2(gl_WorkGroupID.xy),sz=textureSize(guide,0);int idx=int(gl_LocalInvocationIndex);
            ivec2 lo=tile*sz/grid,hi=(tile+1)*sz/grid;ivec2 p=lo+(ivec2(gl_LocalInvocationID.xy)*2+1)*(hi-lo)/16;
            quality[idx]=-1.;positions[idx]=vec2(p);
            if(all(greaterThanEqual(p,ivec2(12)))&&all(lessThan(p,sz-12))){
                bool clean=true;float a=0.,b=0.,c=0.;for(int y=-5;y<=5;y++)for(int x=-5;x<=5;x++){ivec2 q=p+ivec2(x,y);if(texelFetch(guide,q,0).g>.5)clean=false;if(abs(x)<=3&&abs(y)<=3){float dx=.5*(texelFetch(guide,q+ivec2(1,0),0).r-texelFetch(guide,q-ivec2(1,0),0).r);float dy=.5*(texelFetch(guide,q+ivec2(0,1),0).r-texelFetch(guide,q-ivec2(0,1),0).r);a+=dx*dx;b+=dx*dy;c+=dy*dy;}}
                if(clean)quality[idx]=.5*(a+c-length(vec2(a-c,2.*b)));
            }
            barrier();
            if(idx==0){int best=0;for(int i=1;i<64;i++)if(quality[i]>quality[best])best=i;pts[tile.y*grid.x+tile.x]=vec4(positions[best],quality[best],quality[best]>.00005?1.:0.);}
        }
    """.trimIndent()
    val track47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(local_size_x=32) in;
        layout(std430,binding=0) readonly buffer Points { vec4 pts[]; };
        layout(std430,binding=1) writeonly buffer Matches { vec4 matches[]; };
        uniform highp sampler2D r0,r1,r2,r3,d0,d1,d2,d3;
        uniform int count;
        // Work in index coordinates. Exposure normalization has already occurred in
        // the guide. Local zero-mean correlation permits small gain/offset mismatch.
        vec2 clampIndex(vec2 p,ivec2 sz){return clamp(p,vec2(0.),vec2(sz-1));}
        float pix(sampler2D t,vec2 p){ivec2 sz=textureSize(t,0);return texture(t,(clampIndex(p,sz)+.5)/vec2(sz)).r;}
        float sampleGuide(bool rev,bool dest,int level,vec2 p){bool alt=rev!=dest;
            if(alt){if(level==0)return pix(d0,p);if(level==1)return pix(d1,p);if(level==2)return pix(d2,p);return pix(d3,p);}
            if(level==0)return pix(r0,p);if(level==1)return pix(r1,p);if(level==2)return pix(r2,p);return pix(r3,p);
        }
        float cost(bool rev,int level,vec2 a,vec2 b){
            float sa=0.,sb=0.,aa=0.,bb=0.,ab=0.;const float n=81.;
            for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++){vec2 o=vec2(x,y);float p=sampleGuide(rev,false,level,a+o),q=sampleGuide(rev,true,level,b+o);sa+=p;sb+=q;aa+=p*p;bb+=q*q;ab+=p*q;}
            float va=aa-sa*sa/n,vb=bb-sb*sb/n;return va>.000025&&vb>.000025?1.-clamp((ab-sa*sb/n)*inversesqrt(va*vb),-1.,1.):3.;
        }
        vec3 track(bool rev,vec2 from){vec2 shift=vec2(0.);float best=3.;
            for(int level=3;level>=0;level--){vec2 a=from/float(1<<level);if(level<3)shift*=2.;vec2 start=shift,win=shift;best=3.;int radius=level==3?3:2;
                for(int y=-3;y<=3;y++)for(int x=-3;x<=3;x++){if(abs(x)>radius||abs(y)>radius)continue;vec2 s=start+vec2(x,y);float z=cost(rev,level,a,a+s);if(z<best){best=z;win=s;}}
                // Two-axis parabolic refinement about the actual best offset, bounded
                // to its adjacent samples; no free interpolation of a confidence mask.
                float left=cost(rev,level,a,a+win-vec2(1,0)),right=cost(rev,level,a,a+win+vec2(1,0));float up=cost(rev,level,a,a+win-vec2(0,1)),down=cost(rev,level,a,a+win+vec2(0,1));float cx=left+right-2.*best,cy=up+down-2.*best;
                shift=win+vec2(cx>1e-6?clamp(.5*(left-right)/cx,-.5,.5):0.,cy>1e-6?clamp(.5*(up-down)/cy,-.5,.5):0.);
            }
            return vec3(from+shift,best);
        }
        void main(){uint id=gl_GlobalInvocationID.x;if(id>=uint(count))return;vec4 p=pts[id];matches[id]=vec4(p.xy,0.,0.);if(p.w<.5)return;
            vec3 q=track(false,p.xy);ivec2 sz=textureSize(d0,0);ivec2 a=ivec2(round(q.xy));if(q.z>.32||length(q.xy-p.xy)>=32.||any(lessThan(a,ivec2(5)))||any(greaterThanEqual(a,sz-5)))return;
            for(int y=-5;y<=5;y++)for(int x=-5;x<=5;x++)if(texelFetch(d0,a+ivec2(x,y),0).g>.5)return;
            vec3 back=track(true,q.xy);if(back.z>.32||length(back.xy-p.xy)>=.6)return;
            matches[id]=vec4(p.xy,q.xy);
        }
    """.trimIndent()
    val patch47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 moments;
        uniform highp sampler2D normalRaw,donorRaw;
        uniform vec4 normalBlack,donorBlack;
        uniform float normalWhite,donorWhite;
        uniform ivec2 grid;
        uniform int cfa;
        uniform vec3 h0,h1,h2;
        // Physical phase order in textures; canonical R,Gr,Gb,B output for the
        // preserved Iris physical flat-patch calibration solver.
        int phase(int c){if(cfa==1)return c^1;if(cfa==2)return c^2;if(cfa==3)return c^3;return c;}
        vec2 warp(vec2 p){vec3 q=vec3(p,1.);return vec2(dot(h0,q),dot(h1,q))/dot(h2,q);}
        void main(){
            moments=vec4(0.);ivec2 outp=ivec2(gl_FragCoord.xy),sz=textureSize(normalRaw,0);
            int c=outp.x%4,ph=phase(c);vec2 offset=vec2(float(ph%2),float(ph/2))*.5-.25;
            ivec2 centre=ivec2((vec2(outp.x/4,outp.y)+.5)*vec2(sz)/vec2(grid));ivec2 p=centre-4;
            vec2 shift=warp(vec2(centre)+offset)-offset-vec2(centre);
            if(any(isnan(shift))||any(isinf(shift)))return;
            for(int y=0;y<=1;y++)for(int x=0;x<=1;x++){vec2 q=vec2(p+ivec2(x,y)*7);if(length(warp(q+offset)-offset-q-shift)>.25)return;}
            vec2 d=vec2(p)+shift;ivec2 a=ivec2(floor(d));vec2 t=fract(d);
            if(any(lessThan(p,ivec2(0)))||any(lessThan(a,ivec2(0)))||any(greaterThanEqual(p+7,sz))||any(greaterThanEqual(a+8,sz)))return;
            vec4 weight=vec4((1.-t.x)*(1.-t.y),t.x*(1.-t.y),(1.-t.x)*t.y,t.x*t.y);
            float mr=0.,rr=0.;vec4 ma=vec4(0.),aa=vec4(0.);int n=0;
            float rn=max(normalWhite-normalBlack[ph],1.),an=max(donorWhite-donorBlack[ph],1.);
            for(int y=0;y<8;y++)for(int x=0;x<8;x++){
                ivec2 delta=ivec2(x,y);float r=(texelFetch(normalRaw,p+delta,0)[ph]-normalBlack[ph])/rn;
                ivec2 q=a+delta;vec4 s=(vec4(texelFetch(donorRaw,q,0)[ph],texelFetch(donorRaw,q+ivec2(1,0),0)[ph],texelFetch(donorRaw,q+ivec2(0,1),0)[ph],texelFetch(donorRaw,q+1,0)[ph])-donorBlack[ph])/an;
                if(r>.95||any(greaterThan(s,vec4(.95))))return;
                n++;float dr=r-mr;vec4 ds=s-ma;mr+=dr/float(n);ma+=ds/float(n);rr+=dr*(r-mr);aa+=ds*(s-ma);
            }
            // Never derive a sensor variance from an interpolated RAW sample.
            moments=vec4(mr,dot(weight,ma),rr/63.,dot(weight,aa)/63.);
        }
    """.trimIndent()
    val register47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 registeredRaw;
        layout(location=1) out vec4 registration;
        uniform highp sampler2D donorRaw;
        uniform vec3 h0,h1,h2;
        uniform vec4 black;
        uniform float white;
        uniform int admitted;
        // H maps reference Bayer-quad *index* coordinates to donor coordinates.
        // Phase offsets are relative to the centre of the quad. Never interpolate
        // different CFA sites together, or treat a non-contributing clipped tap as evidence.
        void main(){
            registeredRaw=black;registration=vec4(0.);
            if(admitted==0)return;
            ivec2 size=textureSize(donorRaw,0);vec2 at=vec2(ivec2(gl_FragCoord.xy));
            bool inside=true,censored=false;
            vec4 rawValues=black;
            for(int p=0;p<4;p++){
                vec2 phase=vec2(float(p%2),float(p/2))*.5-.25;
                vec3 coord=vec3(at+phase,1.);float den=dot(h2,coord);
                if(den<=0.||isnan(den)||isinf(den)){inside=false;continue;}
                vec2 uv=vec2(dot(h0,coord),dot(h1,coord))/den-phase;
                if(any(isnan(uv))||any(isinf(uv))||any(lessThan(uv,vec2(0.)))||any(greaterThan(uv,vec2(size-1)))){inside=false;continue;}
                ivec2 lo=ivec2(floor(uv));vec2 t=fract(uv);float total=0.;
                float threshold=black[p]+.98*(white-black[p]);
                for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                    float w=(x==0?1.-t.x:t.x)*(y==0?1.-t.y:t.y);
                    if(w<=0.)continue;
                    ivec2 pos=lo+ivec2(x,y);
                    if(any(greaterThanEqual(pos,size))){inside=false;continue;}
                    float v=texelFetch(donorRaw,pos,0)[p];
                    if(isnan(v)||isinf(v)){inside=false;continue;}
                    total+=w*v;
                    censored=censored||v>=threshold;
                }
                rawValues[p]=total;
            }
            if(!inside){registeredRaw=black;return;}
            registeredRaw=rawValues;
            vec4 n=max((registeredRaw-black)/max(vec4(white)-black,vec4(1.)),vec4(0.));
            registration=vec4(1.,censored?1.:0.,max(max(n.r,n.g),max(n.b,n.a)),0.);
        }
    """.trimIndent()
    val compare47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 classified;
        uniform highp sampler2D normalRaw, registeredRaw, registration;
        uniform vec4 normalBlack,donorBlack,normalShot,normalRead,donorShot,donorRead;
        uniform float normalWhite,donorWhite,ratio;
        uniform int roleLong;
        float peak(vec4 v){return max(max(v.r,v.g),max(v.b,v.a));}
        vec4 normalAt(ivec2 p){return max((texelFetch(normalRaw,p,0)-normalBlack)/max(vec4(normalWhite)-normalBlack,vec4(1.)),vec4(0.));}
        void main(){
            ivec2 pos=ivec2(gl_FragCoord.xy),hi=textureSize(normalRaw,0)-1;
            vec4 r=texelFetch(registration,pos,0);
            classified=vec4(0.);if(r.x<=0.)return;
            vec4 n=normalAt(pos),s=max((texelFetch(registeredRaw,pos,0)-donorBlack)/max(vec4(donorWhite)-donorBlack,vec4(1.)),vec4(0.));
            float p=peak(n),lo=p,top=p;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                float z=peak(normalAt(clamp(pos+ivec2(x,y),ivec2(0),hi)));lo=min(lo,z);top=max(top,z);
            }
            vec4 z=s*ratio;
            vec4 delta=mix(abs(n-z),max(n-z,vec4(0.)),greaterThanEqual(n,vec4(.98)));
            bool observed=r.y<=0.;
            bool bad=observed && peak(delta)>.025+.15*p+.7*(top-lo);
            bool benefit=true;float strength=r.z;
            if(roleLong!=0){
                vec4 nv=normalShot*n+normalRead,sv=(donorShot*s+donorRead)*ratio*ratio;
                benefit=all(greaterThan(nv,vec4(0.)))&&all(greaterThan(sv,vec4(0.)))&&
                    all(lessThan(sv,.90*nv))&&!any(isnan(nv))&&!any(isnan(sv))&&!any(isinf(nv))&&!any(isinf(sv));
                vec4 advantage=pow(max(nv/max(sv,vec4(1e-20)),vec4(1.)),vec4(.85));
                strength=benefit?clamp(min(min(advantage.r,advantage.g),min(advantage.b,advantage.a)),1.,4.):0.;
            }
            // Censored SHORT samples are distinct from observed color. A LONG
            // that clips is neither useful shadow evidence nor HDR highlight evidence.
            vec4 variance=max(normalShot*n+normalRead+(donorShot*s+donorRead)*ratio*ratio,vec4(1e-12));
            bool strongLong=roleLong!=0 && observed && any(greaterThan(delta,6.*sqrt(variance)+.7*(top-lo)));
            classified=vec4(observed&&benefit?1.:0.,roleLong!=0?(strongLong?1.:0.):(!observed?1.:0.),strength,bad?1.:0.);
        }
    """.trimIndent()
    val density47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 density;
        uniform highp sampler2D source;
        uniform ivec2 direction;
        // Match the prior symmetric reflected border; clamp explicitly for small fixtures.
        int reflectIndex(int a,int n){if(n<=1)return 0;int period=2*(n-1);int b=((a%period)+period)%period;return min(b,period-b);}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(source,0);
            float total=0.;for(int k=-3;k<=3;k++){ivec2 q=p+direction*k;q=ivec2(reflectIndex(q.x,sz.x),reflectIndex(q.y,sz.y));total+=texelFetch(source,q,0).a;}
            density=vec4(0.,0.,0.,total/7.);
        }
    """.trimIndent()
    val support47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 support;
        uniform highp sampler2D classification,density;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);vec4 c=texelFetch(classification,p,0);
            float d=texelFetch(density,p,0).a;
            float quality=(1.-smoothstep(.08,.35,d))*c.x;
            support=vec4(quality,c.y,clamp(c.z,0.,4.),d);
        }
    """.trimIndent()
    // Preserve a confirmed LONG-only mismatch through the density averaging.
    val longMotionSupport27059 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 support;
        uniform highp sampler2D classification,density;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(classification,0)-1;
            vec4 c=texelFetch(classification,p,0);
            float d=texelFetch(density,p,0).a;
            float quality=(1.-smoothstep(.08,.35,d))*c.x;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                if(texelFetch(classification,clamp(p+ivec2(x,y),ivec2(0),hi),0).y>.5)quality=0.;
            }
            support=vec4(quality,0.,clamp(c.z,0.,4.),d);
        }
    """.trimIndent()
    // Additional NORMAL motion evidence is independent of luminance-guide averaging.
    // Work in exposure-normalized native CFA signal; no WB or RGB rendering change.
    val normalMotionResidual27059 = """
        #version 310 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uReferenceRaw,uAlternateRaw,uFlow;
        uniform vec4 uFlowScaleOffset,uRefBlack,uAltBlack,uRefGain,uAltGain;
        uniform vec4 uRefShot,uRefRead,uAltShot,uAltRead;
        uniform float uExposureScale;
        layout(location=0) out vec4 oResidual;
        vec4 refAt(ivec2 p){return max((texelFetch(uReferenceRaw,p,0)-uRefBlack)*uRefGain,vec4(0.));}
        vec4 altAt(ivec2 p){return max((texelFetch(uAlternateRaw,p,0)-uAltBlack)*uAltGain,vec4(0.));}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(uReferenceRaw,0);
            oResidual=vec4(0.);
            if(any(lessThan(p,ivec2(1)))||any(greaterThanEqual(p,sz-1)))return;
            vec2 uv=(vec2(p)+.5)/vec2(sz);
            vec2 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw).xy*vec2(sz);
            if(any(isnan(f))||any(isinf(f)))return;
            vec2 q=vec2(p)+f;ivec2 i=ivec2(floor(q));vec2 t=fract(q);
            if(any(lessThan(i,ivec2(0)))||any(greaterThanEqual(i,sz-1)))return;
            vec4 a00=altAt(i),a10=altAt(i+ivec2(1,0)),a01=altAt(i+ivec2(0,1)),a11=altAt(i+ivec2(1,1));
            vec4 a=mix(mix(a00,a10,t.x),mix(a01,a11,t.x),t.y),r=refAt(p);
            // Compare only independently observed (not clipped) native evidence.
            if(any(greaterThanEqual(max(max(a00,a10),max(a01,a11)),vec4(.96*uExposureScale)))||any(greaterThanEqual(r,vec4(.96))))return;
            vec4 l=refAt(p+ivec2(-1,0)),rr=refAt(p+ivec2(1,0)),d=refAt(p+ivec2(0,-1)),u=refAt(p+ivec2(0,1));
            vec4 ld=refAt(p+ivec2(-1,-1)),lu=refAt(p+ivec2(-1,1)),rd=refAt(p+ivec2(1,-1)),ru=refAt(p+ivec2(1,1));
            if(any(greaterThanEqual(max(max(max(l,rr),max(d,u)),max(max(ld,lu),max(rd,ru))),vec4(.96))))return;
            // Nine half-cell positions, including diagonal displacements.
            vec4 lo=min(r,min(min((r+l)*.5,(r+rr)*.5),min((r+d)*.5,(r+u)*.5)));
            vec4 hi=max(r,max(max((r+l)*.5,(r+rr)*.5),max((r+d)*.5,(r+u)*.5)));
            vec4 c0=(r+l+d+ld)*.25,c1=(r+l+u+lu)*.25,c2=(r+rr+d+rd)*.25,c3=(r+rr+u+ru)*.25;
            lo=min(lo,min(min(c0,c1),min(c2,c3)));hi=max(hi,max(max(c0,c1),max(c2,c3)));
            vec4 curve=max(abs(l+rr-2.*r),abs(d+u-2.*r))+.5*abs(ru-rd-lu+ld);
            // A small additional allowance at donor texture protects subpixel
            // interpolation on steep color edges; smooth moving surfaces remain testable.
            vec4 donorCurve=abs(a11-a10-a01+a00);
            vec4 residual=max(a-hi,vec4(0.))-max(lo-a,vec4(0.));
            vec4 sigma=sqrt(max(uRefShot*r+uRefRead+uAltShot*a+uAltRead,vec4(1e-12)));
            vec4 margin=.25*max(curve,donorCurve)+.001*max(r,a);
            oResidual=clamp(sign(residual)*max(abs(residual)-margin,vec4(0.))/sigma,vec4(-64.),vec4(64.));
        }
    """.trimIndent()

    // Preserve the existing Sabre dilation exactly wherever there is no
    // independent, spatially corroborated native motion. In a confirmed motion
    // neighborhood the donor weight is zero; the original reference remains.
    val normalMotionDilation27059 = """
        #version 310 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uRejection,uResidual;
        uniform ivec2 uInputSize;
        layout(location=0) out float oWeight;
        float rejectionAt(vec2 p){return texture(uRejection,p/vec2(uInputSize)).r;}
        bool motionAt(ivec2 p){
            ivec2 sz=textureSize(uResidual,0);
            if(any(lessThan(p,ivec2(0)))||any(greaterThanEqual(p,sz)))return false;
            vec4 r=texelFetch(uResidual,p,0);
            if(any(greaterThan(abs(r),vec4(8.))))return true;
            if(all(lessThanEqual(abs(r),vec4(2.8))))return false;
            vec4 sum=vec4(0.),count=vec4(0.);
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                ivec2 q=p+ivec2(x,y);if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,sz)))continue;
                vec4 v=texelFetch(uResidual,q,0)*sign(r);vec4 ok=step(vec4(2.),v);sum+=ok*v;count+=ok;
            }
            vec4 confidence=sum/max(count,vec4(1.))*sqrt(min(count,vec4(3.)));
            return (abs(r.x)>2.8&&count.x>=3.&&confidence.x>6.)||(abs(r.y)>2.8&&count.y>=3.&&confidence.y>6.)||
                (abs(r.z)>2.8&&count.z>=3.&&confidence.z>6.)||(abs(r.w)>2.8&&count.w>=3.&&confidence.w>6.);
        }
        void main(){
            // Exact inherited 5x5 box/dilation mapping and coefficients.
            vec2 texCoord=2.0*floor(gl_FragCoord.xy-vec2(0.5))+vec2(1.5);
            float rejection=4.0*rejectionAt(texCoord+vec2(-1.5,-1.5))+4.0*rejectionAt(texCoord+vec2(0.5,-1.5))+
                2.0*rejectionAt(texCoord+vec2(2.0,-1.5))+4.0*rejectionAt(texCoord+vec2(-1.5,0.5))+
                4.0*rejectionAt(texCoord+vec2(0.5,0.5))+2.0*rejectionAt(texCoord+vec2(2.0,0.5))+
                2.0*rejectionAt(texCoord+vec2(-1.5,2.0))+2.0*rejectionAt(texCoord+vec2(0.5,2.0))+rejectionAt(texCoord+vec2(2.0,2.0));
            rejection=(rejection-0.2)*0.5;oWeight=1.0-rejection;
            // Do not average away a strong native witness. Cover the same
            // footprint as the legacy reduction and protect interpolated weights.
            ivec2 center=ivec2(texCoord);
            for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++)if(motionAt(center+ivec2(x,y))){oWeight=0.;return;}
        }
    """.trimIndent()

    // 27060 experimental role-specific admission. Independent implementation of the
    // donor principles; threshold values are replay candidates, not donor constants.
    val roleEvidence27060 = """
        #version 310 es
        precision highp float; precision highp int;
        layout(location=0) out vec4 evidence;
        layout(location=1) out vec4 signedResidual;
        uniform highp sampler2D normalRaw,donorRaw,registeredRaw,registration,geometry;
        uniform vec4 normalBlack,donorBlack,normalShot,normalRead,donorShot,donorRead;
        uniform vec3 h0,h1,h2;
        uniform float white,ratio;
        uniform int roleLong,recoverUnknown27064;
        float peak(vec4 v){return max(max(v.x,v.y),max(v.z,v.w));}
        float brightness(vec4 v){return max(max(v.x,v.w),.5*(v.y+v.z));}
        vec4 base(ivec2 p){return clamp((texelFetch(normalRaw,p,0)-normalBlack)/max(vec4(white)-normalBlack,vec4(1.)),0.,1.);}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(normalRaw,0),cs=textureSize(geometry,0);
            evidence=vec4(0.);signedResidual=vec4(0.);
            vec4 v=texelFetch(registration,p,0);if(v.x<=0.)return;
            float geom=texelFetch(geometry,clamp(ivec2((vec2(p)+.5)*vec2(cs)/vec2(sz)),ivec2(0),cs-1),0).r;
            vec4 n=base(p),z=max((texelFetch(registeredRaw,p,0)-donorBlack)/max(vec4(white)-donorBlack,vec4(1.)),0.)*ratio;
            vec4 nv=normalShot*n+normalRead,sv=donorShot*z+donorRead;
            if(any(isnan(z))||any(isinf(z))||any(isnan(nv+sv))||any(isinf(nv+sv))||any(lessThanEqual(nv+sv,vec4(0.))))return;
            vec4 sig=sqrt(max(nv+sv,vec4(1e-12)));
            if(roleLong!=0){
                vec4 lo=n,hi=n;
                for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                    vec4 q=.5*(n+base(clamp(p+ivec2(x,y),ivec2(0),sz-1)));lo=min(lo,q);hi=max(hi,q);
                }
                signedResidual=roleLong==2?(z-n)/sig:(max(z-hi,0.)-max(lo-z,0.))/sig;
                bool good=v.y<=0.&&geom>=0.&&all(greaterThan(nv,vec4(0.)))&&all(greaterThan(sv,vec4(0.)))&&all(lessThan(sv,.9*nv));
                // Require unclipped contributing donor footprint, independently of motion.
                vec4 advantage=pow(max(nv/max(sv,vec4(1e-20)),vec4(1.)),vec4(.85));
                float gain=min(min(advantage.x,advantage.y),min(advantage.z,advantage.w));
                evidence=vec4(good?1.:0.,v.y>0.?1.:0.,clamp(gain,1.,4.),1.);
                return;
            }
            if(geom<0. || (geom==0. && recoverUnknown27064==0)){evidence.a=geom<0.?-1.:0.;return;}
            // Alternate mask is only a radiometric witness. It never enters fusion alone.
            if(recoverUnknown27064!=0)geom=.25;
            // Brightness agreement against clipped NORMAL is one-sided. A
            // same-phase donor footprint can explain a subpixel edge without
            // treating radiometric disagreement as geometric motion.
            vec4 lo=vec4(1e20),hi=vec4(0.);bool complete=true;
            ivec2 ds=textureSize(donorRaw,0);
            for(int c=0;c<4;c++){
                vec2 phase=vec2(float(c%2),float(c/2))*.5-.25;
                vec3 q=vec3(vec2(p)+phase,1.);float den=dot(h2,q);
                if(!(den>0.))return;
                vec2 uv=vec2(dot(h0,q),dot(h1,q))/den-phase;
                if(any(isnan(uv))||any(isinf(uv)))return;
                ivec2 a=ivec2(floor(uv));if(any(lessThan(a,ivec2(0)))||any(greaterThanEqual(a+1,ds)))return;
                for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                    float t=max((texelFetch(donorRaw,a+ivec2(x,y),0)[c]-donorBlack[c])/max(white-donorBlack[c],1.),0.);
                    complete=complete&&t<.98;lo[c]=min(lo[c],t*ratio);hi[c]=max(hi[c],t*ratio);
                }
            }
            vec4 envelopeSigma=sqrt(max(nv+donorShot*max(hi,z)+donorRead,vec4(1e-12)));
            bvec4 clip=greaterThanEqual(n,vec4(.98));
            bool interval=all(greaterThanEqual(hi+3.*envelopeSigma,n))&&all(bvec4(clip.x||lo.x-3.*envelopeSigma.x<=n.x,clip.y||lo.y-3.*envelopeSigma.y<=n.y,clip.z||lo.z-3.*envelopeSigma.z<=n.z,clip.w||lo.w-3.*envelopeSigma.w<=n.w));
            float b=brightness(n),d=brightness(min(z,1.));
            // Any physically clipped CFA phase makes the bright side unbounded,
            // even when the averaged greens fall below the RGB brightness gate.
            float err=max(max(b-d,0.),!any(clip)&&b<.85?max(d-b,0.):0.);
            float error=max(err-3.*peak(sig),0.)/max(b,.08);
            float confidence=1.-smoothstep(.05,.25,error);
            // A footprint interval can establish observed support only when the
            // entire interpolation footprint is unclipped. Lower bounds are not RGB observations.
            bool observed=v.y<=0.&&complete&&(confidence>0.||interval);
            bool bound=v.y>0.&&any(clip)&&geom>.5&&all(greaterThanEqual(z+3.*sig,n))&&interval;
            // Keep full observed ownership when per-phase radiometry proves
            // it. Otherwise preserve graded brightness confidence; do not
            // promote a marginal observation to full authority.
            evidence=vec4(observed?(interval?1.:confidence):0.,bound?1.:0.,confidence,1.);
        }
    """.trimIndent()
    val roleShortFinal27060 = """
        #version 310 es
        precision highp float;precision highp int;
        layout(location=0) out vec2 weight;
        uniform highp sampler2D evidence;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(evidence,0)-1;
            vec4 e=texelFetch(evidence,p,0);weight=vec2(0.);if(e.a<=0.)return;
            // Quarantine neighboring corroborated geometry failures, not
            // clipping. Never grow support into an unqualified observation.
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                if(texelFetch(evidence,clamp(p+ivec2(x,y),ivec2(0),hi),0).a<0.)return;
            }
            weight=e.rg;
        }
    """.trimIndent()
    // Recover only missing observed ownership with independent accepted donor witnesses.
    // Never replace a known geometry failure, a censored donor, or existing valid support.
    val shortFootprint27064 = """
        #version 310 es
        precision highp float;precision highp int;
        layout(location=0) out vec2 m0;layout(location=1) out vec2 m1;
        uniform highp sampler2D normalRaw,reg0,reg1,base0,base1,alt0,alt1,geo0,geo1;
        uniform vec4 normalBlack,black0,black1,shot0,shot1,read0,read1;
        uniform float white,ratio0,ratio1;
        ivec2 sz;
        ivec2 edge(ivec2 p){return clamp(p,ivec2(0),sz-1);}
        vec4 normAt(sampler2D t,ivec2 p,vec4 b,float r){return (texelFetch(t,edge(p),0)-b)/max(vec4(white)-b,vec4(1.))*r;}
        float cert(sampler2D t,ivec2 p){ivec2 d=textureSize(t,0);return texelFetch(t,clamp(ivec2((vec2(p)+.5)*vec2(d)/vec2(sz)),ivec2(0),d-1),0).r;}
        float mean4(vec4 a){return dot(a,vec4(.25));}
        int mirror(int a,int n){if(n<=1)return 0;int k=2*(n-1);int b=((a%k)+k)%k;return min(b,k-b);}
        float lum(sampler2D t,ivec2 p,vec4 b,float r){return mean4(normAt(t,ivec2(mirror(p.x,sz.x),mirror(p.y,sz.y)),b,r));}
        vec2 gradient(sampler2D t,ivec2 p,vec4 b,float r){
            float a=lum(t,p+ivec2(-1,-1),b,r),c=lum(t,p+ivec2(1,-1),b,r),d=lum(t,p+ivec2(-1,1),b,r),f=lum(t,p+ivec2(1,1),b,r);
            return vec2(c+f-a-d+2.*(lum(t,p+ivec2(1,0),b,r)-lum(t,p-ivec2(1,0),b,r)),d+f-a-c+2.*(lum(t,p+ivec2(0,1),b,r)-lum(t,p-ivec2(0,1),b,r)));
        }
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);sz=textureSize(normalRaw,0);
            m0=texelFetch(base0,p,0).rg;m1=texelFetch(base1,p,0).rg;
            if(m0.r>0.||m1.r>0.||texelFetch(alt0,p,0).r<=0.||texelFetch(alt1,p,0).r<=0.||cert(geo0,p)<0.||cert(geo1,p)<0.)return;
            bool clip=false;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                ivec2 q=edge(p+ivec2(x,y));
                clip=clip||any(greaterThanEqual(normAt(normalRaw,q,normalBlack,1.),vec4(.98)));
                // Even invalid registration may not conceal measured motion in a neighbor.
                if(cert(geo0,q)<0.||cert(geo1,q)<0.)return;
            }
            if(!clip)return;
            vec4 a=normAt(reg0,p,black0,ratio0),b=normAt(reg1,p,black1,ratio1);
            vec4 var=max(a,0.)*shot0+read0+max(b,0.)*shot1+read1;
            if(any(isnan(a))||any(isinf(a))||any(isnan(b))||any(isinf(b))||any(isnan(var))||any(isinf(var))||any(lessThanEqual(var,vec4(0.))))return;
            vec4 sig=3.*sqrt(var);
            bool agree=all(lessThanEqual(abs(a-b),sig));
            if(!agree){
                vec4 lo0=a,hi0=a,lo1=b,hi1=b;
                for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                    ivec2 q=p+ivec2(x,y);vec4 z0=normAt(reg0,q,black0,ratio0),z1=normAt(reg1,q,black1,ratio1);
                    lo0=min(lo0,z0);hi0=max(hi0,z0);lo1=min(lo1,z1);hi1=max(hi1,z1);
                }
                bool interval=all(greaterThanEqual(a,lo1-sig))&&all(lessThanEqual(a,hi1+sig))&&all(greaterThanEqual(b,lo0-sig))&&all(lessThanEqual(b,hi0+sig));
                if(interval){vec2 ga=gradient(reg0,p,black0,ratio0),gb=gradient(reg1,p,black1,ratio1);float n=length(ga)*length(gb);agree=n>1e-5&&dot(ga,gb)>=.9*n;}
            }
            if(agree){m0.r=1.;m1.r=1.;}
        }
    """.trimIndent()
    val roleLongIntersect27064 = """
        #version 310 es
        precision highp float;precision highp int;
        layout(location=0) out vec2 weight;
        uniform highp sampler2D baseline,strict;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);weight=min(texelFetch(baseline,p,0).rg,texelFetch(strict,p,0).rg);}
    """.trimIndent()
    val roleLongSpatial27060 = """
        #version 310 es
        precision highp float;precision highp int;
        layout(location=0) out vec4 localEvidence;
        uniform highp sampler2D evidence,residual;
        float peak(vec4 v){return max(max(v.x,v.y),max(v.z,v.w));}
        void main(){ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(evidence,0)-1;
            vec4 e=texelFetch(evidence,p,0),r=texelFetch(residual,p,0);vec4 coherenceSum=vec4(0.),energy=vec4(0.);bool clipped=false;
            for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){
                ivec2 q=clamp(p+ivec2(x,y),ivec2(0),hi);vec4 d=texelFetch(residual,q,0);vec4 a=max(abs(d)-2.,0.);energy+=a*a;
                if(abs(x)<=1&&abs(y)<=1){coherenceSum+=d/3.;clipped=clipped||texelFetch(evidence,q,0).y>.5;}
            }
            float mag=peak(abs(r)),coh=peak(abs(coherenceSum));
            bool hard=mag>8.||coh>6.||peak(sqrt(energy))>7.;
            float confidence=min(1.-smoothstep(2.5,5.5,mag),1.-smoothstep(3.,6.,coh));
            localEvidence=vec4(e.x>0.&&!clipped?confidence:0.,hard?1.:0.,e.z,0.);
        }
    """.trimIndent()
    val roleLongFinal27060 = """
        #version 310 es
        precision highp float;precision highp int;
        layout(location=0) out vec2 weight;
        uniform highp sampler2D localEvidence,normalRaw;
        uniform vec4 black;uniform float white,ratio,sharpness;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(localEvidence,0)-1;
            vec4 e=texelFetch(localEvidence,p,0);weight=vec2(0.);if(e.x<=0.)return;
            float quality=e.x;
            for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++){
                vec4 q=texelFetch(localEvidence,clamp(p+ivec2(x,y),ivec2(0),hi),0);
                if(q.y>.5)return;
                if(abs(x)<=1&&abs(y)<=1)quality=min(quality,q.x);
            }
            vec4 n=max((texelFetch(normalRaw,p,0)-black)/max(vec4(white)-black,vec4(1.)),0.);
            float k=sqrt(max(.01,ratio)),scope=1.-smoothstep(.8*k,.88*k,sqrt(dot(n,vec4(.25))));
            weight=vec2(quality*scope*mix(1.,e.z,clamp(sharpness,0.,1.)),0.);
        }
    """.trimIndent()
    val demand47 = """
        #version 310 es
        precision highp float;
        precision highp int;
        layout(location=0) out vec4 demand;
        uniform highp sampler2D normalRaw;
        uniform vec4 black;
        uniform float white;
        float base(ivec2 p){vec4 v=max((texelFetch(normalRaw,p,0)-black)/max(vec4(white)-black,vec4(1.)),vec4(0.));return smoothstep(.75,.98,max(max(v.r,v.g),max(v.b,v.a)));}
        int ref(int a,int n){if(n<=1)return 0;int period=2*(n-1);int b=((a%period)+period)%period;return min(b,period-b);}
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(normalRaw,0);float b=base(p),sum=0.,norm=0.;
            for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){
                float w=exp(-float(x*x+y*y)/1.62);ivec2 q=p+ivec2(x,y);q=ivec2(ref(q.x,sz.x),ref(q.y,sz.y));sum+=base(q)*w;norm+=w;
            }
            float m=b>=1.?1.:min(b,sum/norm+.08);demand=vec4(m,0.,0.,0.);
        }
    """.trimIndent()
    // Only the local observed support and highlight scope enter Sabre; never
    // smooth a validity classification into a positive observation.
    val shortWeight = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uSupport,uDemand,uReference,uRegistered,uCertificate;
        uniform vec4 uRefBlack,uAltBlack;uniform float uWhite,uRatio;
        layout(location=0) out vec2 oWeight;
        // A fully censored reference can use same-phase local slope
        // consistency instead of requiring an almost-flat donor edge. No support propagation.
        bool fullWitnessCell(ivec2 q,ivec2 sz,out vec4 v){
            v=vec4(0.);
            if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,sz)))return false;
            vec4 t=texelFetch(uSupport,q,0);
            if(t.g<=0.||t.a>=.35)return false;
            vec4 n=(texelFetch(uReference,q,0)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1.));
            v=(texelFetch(uRegistered,q,0)-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1.))*uRatio;
            return all(greaterThanEqual(n,vec4(.98)))&&all(greaterThanEqual(v,n))&&!any(isnan(v))&&!any(isinf(v));
        }
        bool agrees(vec4 a,vec4 b){return all(lessThanEqual(abs(a-b),.15*max(a,b)));}
        bool phaseEdge(ivec2 p,ivec2 q,ivec2 sz){
            vec4 a,b,c;
            if(!fullWitnessCell(p,sz,a)||!fullWitnessCell(q,sz,b))return false;
            if(agrees(a,b))return true;
            ivec2 d=q-p;
            if(fullWitnessCell(p-d,sz,c)&&agrees(a,.5*(c+b)))return true;
            if(fullWitnessCell(q+d,sz,c)&&agrees(b,.5*(a+c)))return true;
            return false;
        }
        // A curved highlight rim can reach independently accepted anchors without a
        // straight path. Fixed three-hop search inside the existing density window.
        // No recursive certification: only original density-qualified anchors count.
        bool curvedWitness(ivec2 p,ivec2 sz){
            int queue[49];bool visited[49];int depth[49];
            for(int i=0;i<49;i++)visited[i]=false;
            queue[0]=24;depth[0]=0;visited[24]=true;int end=1,count=0;
            for(int i=0;i<49;i++){
                if(i>=end)break;
                int t=queue[i];ivec2 a=p+ivec2(t%7-3,t/7-3);
                if(t!=24&&texelFetch(uSupport,a,0).a<.08){count++;if(count>=2)return true;}
                if(depth[i]>=3)continue;
                for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                    if(x==0&&y==0)continue;
                    ivec2 off=ivec2(t%7,t/7)+ivec2(x,y);
                    if(any(lessThan(off,ivec2(0)))||any(greaterThanEqual(off,ivec2(7))))continue;
                    int j=off.y*7+off.x;if(visited[j])continue;
                    if(!phaseEdge(a,a+ivec2(x,y),sz))continue;
                    visited[j]=true;queue[end]=j;depth[end]=depth[i]+1;end++;
                }
            }
            return false;
        }
        bool legacyWitness(ivec2 p,ivec2 sz,vec4 z){
                int witnesses=0;
                // Bounded straight paths through actual censored cells, with
                // stepwise physical continuity rather than flat-intensity matching.
                // A smooth brightness gradient can be legitimate inside clipping.
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dy==0)continue;
                    vec4 previous=z;
                    for(int k=1;k<=3;k++){
                        ivec2 q=p+k*ivec2(dx,dy);
                        if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,sz)))break;
                        vec4 t=texelFetch(uSupport,q,0);
                        if(t.g<=0. || t.a>=.35)break;
                        vec4 nq=(texelFetch(uReference,q,0)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1.));
                        if(any(lessThan(nq,vec4(.98))))break;
                        vec4 zq=(texelFetch(uRegistered,q,0)-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1.))*uRatio;
                        if(any(isnan(zq))||any(isinf(zq))||any(lessThan(zq,nq)))break;
                        if(any(greaterThan(abs(zq-previous),.15*max(zq,previous))))break;
                        if(t.a<.08)witnesses++;
                        previous=zq;
                    }
                }
                return witnesses>=2;
        }
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);
            vec4 s=texelFetch(uSupport,p,0);
            oWeight=vec2(s.g>0.0?0.0:clamp(s.r,0.0,1.0)*texelFetch(uDemand,p,0).r,0.0);
            if(s.g<=0.)return;
            ivec2 cs=textureSize(uCertificate,0),sz=textureSize(uReference,0);
            ivec2 cp=clamp(ivec2((vec2(p)+.5)*vec2(cs)/vec2(sz)),ivec2(0),cs-1);
        
            vec4 n=(texelFetch(uReference,p,0)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1.));
            bool partial=any(lessThan(n,vec4(.98)));
            if(partial && all(lessThan(n,vec4(.98))))return;
            vec4 z=(texelFetch(uRegistered,p,0)-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1.))*uRatio;
            // Do not claim a censored lower bound when any phase contradicts the
            // original radiometric safety tolerance. No observed support is restored.
            if(any(lessThan(z,n-vec4(.025+.15)))||any(isnan(z))||any(isinf(z)))return;
            // Preserve observed RGB rejection. A fully clipped reference can
            // retain its own compatible censored lower bound if adjacent directly
            // accepted witnesses corroborate it; no recursive support or borrowed radiance.
            if(partial){
                if(texelFetch(uCertificate,cp,0).r<0.)return;
                vec4 phaseLo=n,phaseHi=n;
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    ivec2 q=clamp(p+ivec2(dx,dy),ivec2(0),sz-1);
                    vec4 nq=(texelFetch(uReference,q,0)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1.));
                    phaseLo=min(phaseLo,nq);phaseHi=max(phaseHi,nq);
                }
                // Same .7 local contrast coefficient as current observed radiometry, per phase.
                vec4 tol=vec4(.175)+.7*(phaseHi-phaseLo);
                if(s.a>=.08 || any(greaterThan(mix(abs(z-n),max(n-z,vec4(0.)),greaterThanEqual(n,vec4(.98))),tol)))return;
            }
            bool certified=s.a<.08 || (s.a<.35 && texelFetch(uCertificate,cp,0).r>.5);
            if(!certified){
                if(s.a>=.35 || any(lessThan(z,n)))return;
                int witnesses=0;
                // Bounded straight paths through actual censored cells, with
                // stepwise physical continuity rather than flat-intensity matching.
                // A smooth brightness gradient can be legitimate inside clipping.
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dy==0)continue;
                    vec4 previous=z;
                    for(int k=1;k<=6;k++){
                        ivec2 q=p+k*ivec2(dx,dy);
                        if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,sz)))break;
                        vec4 t=texelFetch(uSupport,q,0);
                        if(t.g<=0. || t.a>=.35)break;
                        vec4 nq=(texelFetch(uReference,q,0)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1.));
                        if(any(lessThan(nq,vec4(.98))))break;
                        vec4 zq=(texelFetch(uRegistered,q,0)-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1.))*uRatio;
                        if(any(isnan(zq))||any(isinf(zq))||any(lessThan(zq,nq)))break;
                        if(!agrees(zq,previous)){
                            // Keep the original 15% residual budget, test it against
                            // independently sampled same-phase linear slopes. The path
                            // length is bounded by the 7x7 mismatch-density diameter.
                            ivec2 d=ivec2(dx,dy);vec4 before,after;
                            bool smoothSlope=false;
                            if(fullWitnessCell(q-2*d,sz,before))smoothSlope=agrees(previous,.5*(before+zq));
                            if(fullWitnessCell(q+d,sz,after))smoothSlope=smoothSlope||agrees(zq,.5*(previous+after));
                            if(!smoothSlope)break;
                        }
                        if(t.a<.08)witnesses++;
                        previous=zq;
                    }
                }
                if(texelFetch(uCertificate,cp,0).r<.1){if(!legacyWitness(p,sz,z))return;}
                else if(witnesses<2&&!curvedWitness(p,sz))return;
            }
            oWeight.g=1.;
        }
    """.trimIndent()
    // b80feea-style continuous demand is applied in full-resolution RGB gather,
    // after nearest physical admission. Keep existing lower-bound certificates.
    val shortAdmission27057 by lazy {
        val old="*texelFetch(uDemand,p,0).r"
        check(shortWeight.indexOf(old)>=0&&shortWeight.indexOf(old,shortWeight.indexOf(old)+old.length)<0)
        shortWeight.replace(old,"")
    }
    // LONG uses the same coherent support but the unchanged physical shadow
    // scope. The common reference-domain variance check happens before this
    // weight. Never make a clipped donor a shadow observation.
    val longWeight = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uSupport,uReference;
        uniform vec4 uBlack; uniform float uWhite,uRatio,uSharpness;
        layout(location=0) out vec2 oWeight;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);
            vec4 s=texelFetch(uSupport,p,0);
            vec4 q=max((texelFetch(uReference,p,0)-uBlack)/max(vec4(uWhite)-uBlack,vec4(1)),vec4(0));
            float y=dot(q,vec4(.25));float k=sqrt(max(.01,uRatio));
            float scope=1.-smoothstep(.80*k,.88*k,sqrt(y));
            oWeight=vec2(clamp(s.r,0.,1.)*scope*mix(1.,clamp(s.b,1.,4.),clamp(uSharpness,0.,1.)),0.);
        }
    """.trimIndent()
    // LONG owns shadow noise only: one clipped sample invalidates the actual
    // contributing 3x3 RAW kernel. All support estimators share this gather.
    val longGather27060: String by lazy {
        val a="if(bayerValue[ix][iy]>=clip[bucket])weights[ix][iy]=0.0;"
        check(shortGather.indexOf(a)>=0&&shortGather.indexOf(a)==shortGather.lastIndexOf(a))
        shortGather.replace(a,"if(bayerValue[ix][iy]>=clip[bucket])return;")
    }
    val longSupport by lazy { Iris27020SabreAuxiliaryShaders.support27024(longGather27060) }
    // Prefer the full native-CFA resolve. Near clipped edges a wider stencil
    // may be invalid even though the actual compact RAW observation is valid.
    // Store an alternate observation in the fallback layer, never mix it into native RGB.
    // Reconstruct ONLY from a completely observed 3x3 same-frame stencil;
    // no clipped sample, invented chroma, or admission across a motion veto.
    val compactShortFallback27060 by lazy {
        fun String.once(a:String,b:String):String {
            val i=indexOf(a);check(i>=0 && indexOf(a,i+a.length)<0){"27060 compact native anchor $a"}
            return replaceRange(i,i+a.length,b)
        }
        Iris26998GlesMgcSabreResolveShaders.nativeShortGather27057
            .once("uniform float uShortRatio;", """
                uniform float uShortRatio;
                uniform highp sampler2D uExtractedBayer,uCovariance,uCompactLensShading;
                uniform vec4 uGains,uBlackLevelsTimesGains,uNativeClipEnd,uCovRangeRg;
                uniform vec2 uCovRangeB;
                uniform vec3 uCompactCameraGains;
                uniform int uCfaPattern;
            """.trimIndent())
            .once("void main() {", """
                bool compactObserved(vec2 donorUv,out vec3 camera){
                    ivec2 size=textureSize(uExtractedBayer,0)*2;
                    vec2 pos=donorUv*vec2(size);
                    ivec2 center=ivec2(floor(pos));
                    if(any(lessThan(center,ivec2(1)))||any(greaterThanEqual(center+1,size)))return false;
                    vec3 packedValue=texture(uCovariance,donorUv).rgb;
                    vec3 cov=vec3(packedValue.x*uCovRangeRg.y+uCovRangeRg.x,packedValue.y*uCovRangeRg.w+uCovRangeRg.z,packedValue.z*uCovRangeB.y+uCovRangeB.x);
                    vec3 sums=vec3(0.),weights=vec3(0.);
                    for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                        ivec2 q=center+ivec2(x,y);
                        int phase=(q.x&1)+2*(q.y&1),channel=phase^(uCfaPattern&3);
                        float code=texelFetch(uExtractedBayer,q/2,0)[phase];
                        if(code>=uNativeClipEnd[channel]||isnan(code)||isinf(code))return false;
                        vec2 delta=vec2(q)+.5-pos;
                        float d=delta.x*delta.x*cov.x+delta.y*delta.y*cov.y+2.*delta.x*delta.y*cov.z;
                        float w=exp2(-.5*d)+.00005;
                        float shade=texture(uCompactLensShading,(vec2(q)+.5)/vec2(size))[channel];
                        float value=max(code*uGains[channel]+uBlackLevelsTimesGains[channel],0.)*shade;
                        int c=channel==0?0:(channel==3?2:1);
                        sums[c]+=value*w;weights[c]+=w;
                    }
                    if(any(lessThanEqual(weights,vec3(0.))))return false;
                    camera=sums/weights*uCompactCameraGains;
                    return !any(isnan(camera))&&!any(isinf(camera));
                }
                void main() {
            """.trimIndent())
            .once("if(sampleRgb.a<1.0)return;\n    vec3 camera=sampleRgb.rgb*uShortRatio;", """
                vec3 camera;
                if(sampleRgb.a>=1.0 || !compactObserved(donorUv,camera))discard;
            """.trimIndent())
            .once("layout(location = 1) out vec2 oWeightsGb;", "")
            .once("oColorAndRWeight=vec4(0.);oWeightsGb=vec2(0.);", "")
            .once("oColorAndRWeight=vec4(camera*weight,weight);", "oColorAndRWeight=vec4(camera,2.+scope);")
            .once("oWeightsGb=uShortIndex27057==0?vec2(scope,0.):vec2(0.,scope);", "")
            .replace(")return;", ")discard;")
    }

    // Reuse the native NORMAL RBF arithmetic, not the old independent bilinear
    // SHORT demosaic. The WIP7/8 tap exclusion is applied to the actual stencil.
    val shortGather: String by lazy {
        fun String.once(a:String,b:String):String {
            val i=indexOf(a);check(i>=0 && indexOf(a,i+a.length)<0){"27047 native Sabre anchor $a"}
            return replaceRange(i,i+a.length,b)
        }
        GlesMgcRawSabreShaders.merge
            .once("uniform vec4 uBlackLevelsTimesGains;", "uniform vec4 uBlackLevelsTimesGains;\nuniform vec4 uNativeClipEnd;")
            .once("vec4 cornerWeights = vec4(", """
                vec4 clip = swizzleForType(uNativeClipEnd,type);
                for(int iy=0;iy<3;iy++)for(int ix=0;ix<3;ix++){
                    int bucket=(ix==1?1:0)+(iy==1?2:0);
                    if(bayerValue[ix][iy]>=clip[bucket])weights[ix][iy]=0.0;
                }
                vec4 cornerWeights = vec4(
            """.trimIndent())
            .once("vec2 sampleUv = mirrorUvs(referenceUv + flow.xy);", """
                vec2 sampleUv = referenceUv + flow.xy;
                vec2 margin=max(uFrameBorderPadded.xy,2.0/vec2(uOutputSize));
                if(any(isnan(flow))||any(isinf(flow))||any(lessThan(sampleUv,margin))||any(greaterThan(sampleUv,vec2(1.0)-margin))){
                    oColorAndRWeight=vec4(0.0);oWeightsGb=vec2(0.0);return;
                }
            """.trimIndent())
            .once("accumulatedColor *= frameWeight;", """
                ivec2 sz=textureSize(uRejection,0);
                frameWeight=texelFetch(uRejection,clamp(ivec2(referenceUv*vec2(sz)),ivec2(0),sz-1),0).r;
                // Each donor must provide a complete RGB observation. Preserve the
                // original RBF per-channel normalization, then apply one scalar.
                if(frameWeight<=0.0 || any(lessThanEqual(accumulatedWeight,vec3(0.0)))||
                    any(isnan(accumulatedColor))||any(isinf(accumulatedColor))){
                    oColorAndRWeight=vec4(0.0);oWeightsGb=vec2(0.0);return;
                }
                accumulatedColor/=accumulatedWeight;
                accumulatedWeight=vec3(1.0);
                accumulatedColor *= frameWeight;
            """.trimIndent())
    }
    val censorGather: String by lazy {
        fun String.once(a:String,b:String):String {
            val i=indexOf(a);check(i>=0 && indexOf(a,i+a.length)<0){"27047 censor Sabre anchor $a"}
            return replaceRange(i,i+a.length,b)
        }
        shortGather
            .once("layout(location = 1) out vec2 oWeightsGb;", "")
            .once("if(bayerValue[ix][iy]>=clip[bucket])weights[ix][iy]=0.0;", "bayerValue[ix][iy]=min(bayerValue[ix][iy],clip[bucket]);")
            .replace("oColorAndRWeight=vec4(0.0);oWeightsGb=vec2(0.0);return;", "discard;")
            .once("),sz-1),0).r;", "),sz-1),0).g;")
            .once("accumulatedColor *= frameWeight;", "")
            .once("accumulatedWeight *= frameWeight;", "")
            .once("oColorAndRWeight = vec4(accumulatedColor, accumulatedWeight.r);", "oColorAndRWeight = vec4(accumulatedColor, 1.0);")
            .once("oWeightsGb = accumulatedWeight.gb;", "")
            .also { check("oWeightsGb" !in it) }
    }

    // b80feea continuous Bento scope. Exact .80/.95 and .92/.97 ramps.
    // Physical quad extraction is already present in Iris; use those sensor
    // phases, not RGB rendered luminance or an independently normalized WB map.
    val bentoDemand27057 = """
        #version 310 es
        precision highp float;precision highp int;precision highp sampler2D;
        uniform sampler2D normalRaw;uniform vec4 black;uniform float white;
        layout(location=0) out vec2 oMask;
        float peakAt(ivec2 q){
            vec4 v=max((texelFetch(normalRaw,q,0)-black)/max(vec4(white)-black,vec4(1.)),vec4(0.));
            return max(max(v.r,v.g),max(v.b,v.a));
        }
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(normalRaw,0)-1;
            float localMax=0.;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++)
                localMax=max(localMax,peakAt(clamp(p+ivec2(x,y),ivec2(0),hi)));
            oMask=vec2(smoothstep(.80,.95,localMax),smoothstep(.92,.97,localMax));
        }
    """.trimIndent()

    // Exact donor two-pass bilateral feather parameters. Only demand is
    // filtered; shortWeight's independent geometric/radiometric admission is
    // applied afterwards, so this never manufactures valid SHORT pixels.
    val bentoFeather27057 = """
        #version 310 es
        precision highp float;precision highp int;precision highp sampler2D;
        uniform sampler2D uSourceMask,normalRaw;uniform vec4 black;uniform float white;
        uniform ivec2 uDirection;uniform int uApplyCoreAndGate;
        layout(location=0) out vec2 oMask;
        float guidePeak(ivec2 q){
            vec4 v=clamp((texelFetch(normalRaw,q,0)-black)/max(vec4(white)-black,vec4(1.)),0.,1.);
            return max(max(v.r,v.g),max(v.b,v.a));
        }
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(normalRaw,0)-1;
            vec2 center=texelFetch(uSourceMask,p,0).rg;
            float c=guidePeak(p),sum=0.,weights=0.;
            for(int i=-6;i<=6;i++){
                ivec2 q=clamp(p+uDirection*i,ivec2(0),hi);
                float d=guidePeak(q)-c,offset=float(i);
                float w=exp(-offset*offset/(2.*3.*3.)-d*d/(2.*.12*.12));
                sum+=w*texelFetch(uSourceMask,q,0).r;weights+=w;
            }
            float feathered=weights>1e-6?sum/weights:center.r;
            oMask=vec2(uApplyCoreAndGate!=0?clamp(max(center.g,feathered*smoothstep(.55,.78,c)),0.,1.):feathered,center.g);
        }
    """.trimIndent()
}
