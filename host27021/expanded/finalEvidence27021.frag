#version 300 es
precision highp float;
precision highp int;
precision highp usampler2D;
precision highp sampler2D;
uniform usampler2D uNormalResolved;
uniform usampler2D uShortResolved;
uniform sampler2D uEvidence;
uniform ivec2 uRedSite;
uniform float uNormalizationScale;
        uniform ivec2 uGridSize;
layout(location=0) out vec4 oColor;
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy/vec2(uGridSize)*vec2(textureSize(uNormalResolved,0)));
    ivec2 q=clamp(p+uRedSite,ivec2(0),textureSize(uEvidence,0)-1);
    vec3 n=vec3(texelFetch(uNormalResolved,p,0).rgb)*(uNormalizationScale/65535.0);
    vec3 h=vec3(texelFetch(uShortResolved,p,0).rgb)*(1.0/65535.0);
    float a=texelFetch(uEvidence,q,0).g;
    // Blend whole RGB, not independent per-channel decisions.
    // Protect against a false dark or saturated candidate after Resolve.
    float np=max(n.r,max(n.g,n.b));float hp=max(h.r,max(h.g,h.b));
    if(hp<0.90*np||hp>=0.9999)a=0.0;
    oColor=vec4(a,0,0,1);
}