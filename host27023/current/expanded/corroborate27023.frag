#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uEvidence;
uniform sampler2D uFlow;
uniform vec4 uFlowScaleOffset;
uniform ivec2 uRawSize;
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
layout(location=0) out vec4 oWeight;
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy),size=textureSize(uEvidence,0);
    vec2 uv=gl_FragCoord.xy/vec2(size);
    vec4 e=texelFetch(uEvidence,p,0);
    vec4 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
    float w=0.0;
    if(!any(isnan(f))&&!any(isinf(f))&&all(lessThan(abs(f.xy),vec2(1.0)))&&(!uShort||reciprocal(uv,f))&&f.z*float(max(uRawSize.x,uRawSize.y))<=5.0){
        if(!uShort && e.g>=0.5)w=smoothstep(0.65,0.95,e.r);
else if(uShort && (e.g<0.5 || e.r>=0.85)){
            float good=0.0,bad=0.0;
            // Nearby, mutually observable samples on the same displacement field.
            for(int k=0;k<8;k++){
                ivec2 delta=k==0?ivec2(2,0):k==1?ivec2(-2,0):k==2?ivec2(0,2):k==3?ivec2(0,-2):k==4?ivec2(4,4):k==5?ivec2(-4,4):k==6?ivec2(4,-4):ivec2(-4,-4);
                ivec2 q=p+delta;if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,size)))continue;
                vec4 x=texelFetch(uEvidence,q,0);if(x.g<0.5)continue;
                vec2 qUv=(vec2(q)+0.5)/vec2(size);
                vec4 qVector=texture(uFlow,qUv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
vec2 qFlow=qVector.xy;
if(!reciprocal(qUv,qVector)){bad+=1.0;continue;}
                if(x.r>=0.85&&x.b>=0.002&&length((qFlow-f.xy)*vec2(uRawSize))<=1.5)good+=1.0;else bad+=1.0;
            }
            if(good>=3.0&&bad==0.0)w=e.g>=0.5?smoothstep(0.85,0.95,e.r):0.5;
        }
    }
    oWeight=vec4(w,0,0,1);
}