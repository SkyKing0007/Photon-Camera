#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uNormalColor;
uniform sampler2D uNormalGb;
uniform sampler2D uShadowColor;
uniform sampler2D uShadowGb;
uniform sampler2D uShortColor;
uniform sampler2D uShortGb;
uniform sampler2D uReferenceExtracted;
uniform sampler2D uCoverage;
uniform vec4 uPhaseBlack;
uniform float uWhite;
uniform int uCfaPattern;
uniform vec3 uCameraDomain; // undo calculation WB for sensor-domain evidence
uniform float uAlphaScale;
uniform float uAlphaBias;
uniform bool uHasShadow;
uniform bool uHasShort;
        uniform float uNormalizationScale;
layout(location=0) out vec4 oColor;
layout(location=1) out vec4 oEvidence;
        layout(location=2) out vec4 oShortScene;
vec3 weights(vec4 color, vec2 gb) { return vec3(color.a, gb); }
float low(vec3 x) { return min(x.x, min(x.y,x.z)); }
float high(vec3 x) { return max(x.x, max(x.y,x.z)); }
vec3 groupMean(vec4 color, vec3 w) { return color.rgb / max(w, vec3(1.0e-7)); }
bool finiteRgb(vec3 v) { return !any(isnan(v)) && !any(isinf(v)); }
vec4 canonical(vec4 p) {
    if(uCfaPattern==0) return p;
    if(uCfaPattern==1) return p.yxwz;
    if(uCfaPattern==2) return p.zwxy;
    return p.wzyx;
}
void main() {
    ivec2 p=ivec2(gl_FragCoord.xy);
    vec4 n=texelFetch(uNormalColor,p,0);
    vec3 nw=weights(n,texelFetch(uNormalGb,p,0).rg);
    vec3 base=groupMean(n,nw);
    vec2 uv=gl_FragCoord.xy/vec2(textureSize(uNormalColor,0));
    float coverage=texture(uCoverage,uv).r*uAlphaScale+uAlphaBias;
    vec4 phase=texelFetch(uReferenceExtracted,p/2,0);
    vec4 ref=canonical(clamp((phase-uPhaseBlack)/max(vec4(uWhite)-uPhaseBlack,vec4(1.0)),0.0,1.0));
    float refPeak=max(max(ref.x,ref.y),max(ref.z,ref.w));
    float shadowAlpha=0.0;
    float shortAlpha=0.0;
    // Shadow contribution is confined to genuine low sensor-domain
    // signal, not merely a low display luminance after HDRNet.
    if(uHasShadow && refPeak < 0.0625 && high(base*uCameraDomain)<0.0625) {
        vec4 a=texelFetch(uShadowColor,p,0);
        vec3 aw=weights(a,texelFetch(uShadowGb,p,0).rg);
        if(low(aw)>1.0e-5) {
            vec3 mean=groupMean(a,aw);
            if(finiteRgb(mean) && high(mean*uCameraDomain)<0.0625) {
                vec3 fraction=aw/max(aw+nw,vec3(1.0e-7));
                shadowAlpha=low(fraction)*(1.0-smoothstep(0.03125,0.0625,refPeak));
                base=mix(base,mean,shadowAlpha);
            }
        }
    }
    vec3 shortScene=base;
            if(uHasShort && refPeak>0.90) {
        vec4 a=texelFetch(uShortColor,p,0);
        vec3 aw=weights(a,texelFetch(uShortGb,p,0).rg);
        if(low(aw)>1.0e-5) {
            vec3 mean=groupMean(a,aw);
            vec3 sensor=mean*uCameraDomain;
            // Each saturated reference phase must be consistent with
            // the shorter observation. Never turn a clipped highlight
            // into a falsely dark hole or accept a lone color channel.
            bool consistent=(ref.x<0.98||sensor.r>=0.95)&&
                (max(ref.y,ref.z)<0.98||sensor.g>=0.95)&&
                (ref.w<0.98||sensor.b>=0.95);
            if(finiteRgb(mean)&&consistent&&low(sensor)>=-0.01) {
                shortAlpha=smoothstep(0.90,0.98,refPeak);
                shortScene=mean;
            }
        }
    }
    // Deliberately no [0,1] clamp. A true short observation at 4x
    // reference radiance must remain 4x here, including color ratios.
    oColor=vec4(base,coverage);
    oEvidence=vec4(shadowAlpha,shortAlpha,refPeak,1.0);
            oShortScene=vec4(shortScene*uNormalizationScale,coverage);
}