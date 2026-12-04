#version 300 es
precision highp float; precision highp int; precision highp usampler2D;
uniform usampler2D uSource; layout(location=0) out vec4 oColor;
void main(){uvec4 v=texelFetch(uSource,ivec2(gl_FragCoord.xy),0);
oColor=vec4(unpackHalf2x16(v.r|(v.g<<16)),unpackHalf2x16(v.b|(v.a<<16)));}
