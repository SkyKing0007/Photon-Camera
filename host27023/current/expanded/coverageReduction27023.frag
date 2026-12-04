#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uEvidence;
layout(location=0) out vec4 oCounts;
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy)*16;
    ivec2 size=textureSize(uEvidence,0);vec4 count=vec4(0);
    for(int y=0;y<16;y++)for(int x=0;x<16;x++){
        ivec2 q=p+ivec2(x,y);if(any(greaterThanEqual(q,size)))continue;
        vec4 v=texelFetch(uEvidence,q,0);
        count+=vec4(v.r>.001?1.:0.,v.g>.001?1.:0.,v.a>.001?1.:0.,1.);
    }
    oCounts=count;
}