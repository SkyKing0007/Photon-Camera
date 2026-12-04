#version 300 es
precision highp float;
precision highp sampler2D;
uniform sampler2D uSource;
uniform float uNormalizationScale;
layout(location=0) out vec4 oColor;
void main() {
    vec4 x=texelFetch(uSource,ivec2(gl_FragCoord.xy),0);
    oColor=vec4(x.rgb*uNormalizationScale,x.a);
}