#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uNormalFiltered; uniform sampler2D uShortLayer;
uniform float uNormalizationScale; layout(location=0) out vec4 oColor;
void main(){ ivec2 p=ivec2(gl_FragCoord.xy);
vec3 n=texelFetch(uNormalFiltered,p,0).rgb;
vec4 h=texelFetch(uShortLayer,p,0);
float a=clamp(h.a,0.,1.);
oColor=vec4(mix(n*uNormalizationScale,h.rgb,a),1.); }
