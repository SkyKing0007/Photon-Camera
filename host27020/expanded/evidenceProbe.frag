#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uEvidence;
uniform ivec2 uGridSize;
layout(location=0) out vec4 oEvidence;
void main(){oEvidence=texture(uEvidence,gl_FragCoord.xy/vec2(uGridSize));}