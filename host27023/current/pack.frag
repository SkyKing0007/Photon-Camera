#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uSource; layout(location=0) out uvec4 oColor;
void main(){vec4 v=clamp(texelFetch(uSource,ivec2(gl_FragCoord.xy),0),0.,1.);
uint rg=packHalf2x16(v.rg),ba=packHalf2x16(v.ba);
oColor=uvec4(rg&65535u,rg>>16,ba&65535u,ba>>16);}
