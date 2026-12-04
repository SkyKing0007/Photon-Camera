#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uReference; uniform sampler2D uAlternate; uniform sampler2D uFlow;
uniform vec4 uFlowScaleOffset; uniform ivec2 uGridSize; uniform int uCfaPattern;
uniform vec4 uRefBlack; uniform vec4 uAltBlack; uniform float uWhite;
layout(location=0) out vec4 oMoments;
vec4 canon(vec4 v){if(uCfaPattern==1)return v.yxwz;if(uCfaPattern==2)return v.zwxy;if(uCfaPattern==3)return v.wzyx;return v;}
void main(){
    ivec2 px=ivec2(gl_FragCoord.xy);int c=px.x%4;
    vec2 uv=(vec2(px.x/4,px.y)+0.5)/vec2(uGridSize);
    ivec2 size=textureSize(uReference,0);ivec2 p=ivec2(uv*vec2(size))-4;
    vec4 flow=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
    oMoments=vec4(0);
    if(any(isnan(flow))||any(isinf(flow))||any(greaterThanEqual(abs(flow.xy),vec2(1)))||flow.z*float(max(size.x,size.y))*2.0>5.0)return;
    ivec2 a=p+ivec2(round(flow.xy*vec2(size)));
    if(any(lessThan(p,ivec2(0)))||any(lessThan(a,ivec2(0)))||any(greaterThanEqual(p+7,size))||any(greaterThanEqual(a+7,size)))return;
    float mr=0.0,ma=0.0,rr=0.0,aa=0.0;int n=0;
    for(int y=0;y<8;y++)for(int x=0;x<8;x++){
        ivec2 d=ivec2(x,y);vec4 r=canon(texelFetch(uReference,p+d,0));vec4 h=canon(texelFetch(uAlternate,a+d,0));
        float v=(r[c]-uRefBlack[c])/max(uWhite-uRefBlack[c],1.0);float z=(h[c]-uAltBlack[c])/max(uWhite-uAltBlack[c],1.0);
        if(v>.95||z>.95)return;
        n++;float dr=v-mr,da=z-ma;mr+=dr/float(n);ma+=da/float(n);rr+=dr*(v-mr);aa+=da*(z-ma);
    }
    oMoments=vec4(mr,ma,rr/63.0,aa/63.0);
}