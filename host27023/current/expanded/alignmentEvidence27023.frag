#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uReference;
uniform sampler2D uAlternate;
uniform sampler2D uFlow;
uniform ivec2 uRawSize;
uniform ivec2 uGridSize;
uniform vec4 uFlowScaleOffset;
uniform int uCfaPattern;
uniform vec4 uRefBlack;
uniform vec4 uAltBlack;
uniform float uWhite;
uniform float uExposureScale;
uniform bool uShort;
uniform sampler2D uReverseFlow;
uniform vec4 uReverseScaleOffset;
bool reciprocal(vec2 uv,vec4 f){
    vec2 q=uv+f.xy;
    vec2 margin=2.0/vec2(uRawSize);
    if(any(lessThan(q,margin))||any(greaterThan(q,vec2(1)-margin)))return false;
    vec4 rev=texture(uReverseFlow,q*uReverseScaleOffset.xy+uReverseScaleOffset.zw);
    if(any(isnan(rev))||any(isinf(rev))||rev.z*float(max(uRawSize.x,uRawSize.y))>5.0)return false;
    // Same RAW-pixel agreement bound as the original local corroboration rule.
    // Absolute translation is not itself an alignment error.
    return length((f.xy+rev.xy)*vec2(uRawSize))<=1.5;
}
uniform vec4 uReferenceShot;
uniform vec4 uReferenceRead;
uniform vec4 uAuxShot;
uniform vec4 uAuxRead;
layout(location=0) out vec4 oEvidence;
vec4 canonical(vec4 x) {
    if(uCfaPattern==0)return x;
    if(uCfaPattern==1)return x.yxwz;
    if(uCfaPattern==2)return x.zwxy;
    return x.wzyx;
}
vec4 normAt(sampler2D img,ivec2 p,vec4 black) {
    return (canonical(texelFetch(img,p,0))-black)/max(vec4(uWhite)-black,vec4(1.0));
}
void main(){
    vec2 uv=gl_FragCoord.xy/vec2(uGridSize);
    vec4 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
    vec2 displacement=f.xy*vec2(uRawSize);
    float speed=length(displacement);
    if(any(isnan(f))||any(isinf(f))||any(greaterThanEqual(abs(f.xy),vec2(1.0)))||(uShort&&!reciprocal(uv,f))||f.z*float(max(uRawSize.x,uRawSize.y))>5.0 ){oEvidence=vec4(0,1,0,uShort?2.0:1.0);return;}
    ivec2 q=textureSize(uReference,0);float good=0.0,total=0.0,textureSpan=0.0;
    vec4 centerRef=vec4(0),centerAlt=vec4(0),centerVr=vec4(0),centerVa=vec4(0),centerValid=vec4(0);
    float refEnergy=0.0,altEnergy=0.0;
    // Five sparse Bayer-quad locations with same-phase comparison.
    // Bilinear alternate samples use four physically valid taps only.
    for(int i=0;i<5;i++){
        ivec2 off=i==0?ivec2(0):i==1?ivec2(-2,0):i==2?ivec2(2,0):i==3?ivec2(0,-2):ivec2(0,2);
        ivec2 p=ivec2(uv*vec2(q))+off;
        vec2 pos=vec2(p)+f.xy*vec2(q);ivec2 a=ivec2(floor(pos));vec2 t=fract(pos);
        if(any(lessThan(p,ivec2(0)))||any(greaterThanEqual(p,q))||any(lessThan(a,ivec2(0)))||any(greaterThanEqual(a+1,q)))continue;
        vec4 ref=normAt(uReference,p,uRefBlack);
        vec4 a0=normAt(uAlternate,a,uAltBlack),a1=normAt(uAlternate,a+ivec2(1,0),uAltBlack);
        vec4 a2=normAt(uAlternate,a+ivec2(0,1),uAltBlack),a3=normAt(uAlternate,a+1,uAltBlack);
        vec4 alt=mix(mix(a0,a1,t.x),mix(a2,a3,t.x),t.y)*uExposureScale;
        vec4 peak=max(max(a0,a1),max(a2,a3));
        for(int c=0;c<4;c++){
            if(ref[c]>.95||peak[c]>.95||ref[c]<0.001||alt[c]<0.0)continue;
            float signal=max(ref[c],0.0);
            float vr=max(uReferenceShot[c]*signal+uReferenceRead[c],1.0e-10);
            // Reference-domain variance of the four independent interpolated sensor taps.
            vec4 k=vec4((1.0-t.x)*(1.0-t.y),t.x*(1.0-t.y),(1.0-t.x)*t.y,t.x*t.y);
            vec4 nativeSamples=vec4(a0[c],a1[c],a2[c],a3[c])*uExposureScale;
            float va=max(dot(k*k,uAuxShot[c]*max(nativeSamples,vec4(0))+uAuxRead[c]),1.0e-10);
            // Both roles use actual interpolated, exposure-transported variance.
            float v=vr+va;
            float tol=4.0*sqrt(v)+0.035*signal+0.001;
            float match=1.0-smoothstep(tol,2.0*tol,abs(alt[c]-ref[c]));
            total+=1.0;good+=match;
            if(uShort){
                if(i==0){centerRef[c]=ref[c];centerVr[c]=vr;centerValid[c]=1.0;}
                else if(centerValid[c]>0.5){
                    float dr=ref[c]-centerRef[c];
                    textureSpan=max(textureSpan,sqrt(max(dr*dr-vr-centerVr[c],0.0)));
                }
            }else{
                if(i==0){centerRef[c]=ref[c];centerAlt[c]=alt[c];centerVr[c]=vr;centerVa[c]=va;centerValid[c]=match;}
                else if(min(centerValid[c],match)>=0.65){
                    float dr=ref[c]-centerRef[c],da=alt[c]-centerAlt[c];
                    float nr=vr+centerVr[c],na=va+centerVa[c];
                    // Ref and alternate use exactly the same matched structure. A noise-only
                    // region cannot claim texture. Keep signed alternate residual so noise
                    // cannot be promoted to detail by positive-only accumulation.
                    if(dr*dr>nr){refEnergy+=dr*dr-nr;altEnergy+=da*da-na;}
                }
            }
            // SHORT texture is reference-domain, noise-corrected and independent of match.
        }
    }
    float observable=total>=4.0?1.0:0.0;
    // Extremely dark/fully clipped support cannot invent reliable matching.
    float confidence=observable*(good/max(total,1.0));
    // GAIN uses the otherwise spare channels for measured gradient energies.
    // 256x scale prevents loss of low-signal precision in the existing RGBA16F texture.
    oEvidence=uShort?vec4(confidence,observable,clamp(textureSpan,0.0,1.0),1.0):
        vec4(confidence,observable,refEnergy*256.0,altEnergy*256.0);
}