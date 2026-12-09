package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.opengl.GLES30
import android.opengl.GLES31

/** Capture-local C Photo cleanup. Operates on normalized camera RGB, before the
 * shared Adobe SDR/HDR path. The input matrix maps camera RGB to linear ProPhoto D50.
 * No scene/global saturation adjustment, no luma filtering, no extra CPU readback.
 */
internal object Iris27018ChromaCleanup {
    fun render(quad: RawFullscreenQuad, source: Int, scratch: Int, target: Int,
               width: Int, height: Int, cameraToProPhoto: FloatArray, hdrEvidence27047: Int = 0, hdrRedSite27047: Int = 0) {
        // target may reuse the owned denoise input only after stage 0 consumes it.
        require(source != scratch && scratch != target)
        require(cameraToProPhoto.size == 9 && cameraToProPhoto.all { it.isFinite() })
        val xyz = DngSdkColorSpec.multiplyMatrix3x3(floatArrayOf(
            0.7976749f, 0.1351917f, 0.0313534f,
            0.2880402f, 0.7118741f, 0.0000857f,
            0f, 0f, 0.8252100f,
        ), cameraToProPhoto)
        val inverse = checkNotNull(DngSdkColorSpec.invertMatrix3x3(xyz)) { "27018 invalid calibrated matrix" }
        fun columns(m: FloatArray) = FloatArray(9) { i -> m[(i % 3)*3+i/3] }
        val program = quad.createProgram(shader, "Iris27018ChromaCleanup")
        check(program != 0) { "27018 chroma shader unavailable" }
        var framebuffer = 0
        try {
            GLES31.glMemoryBarrier(GLES31.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT or GLES31.GL_TEXTURE_FETCH_BARRIER_BIT or GLES31.GL_FRAMEBUFFER_BARRIER_BIT)
            GLES30.glUseProgram(program)
            GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(program, "uCameraToXyz"), 1, false, columns(xyz), 0)
            GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(program, "uXyzToCamera"), 1, false, columns(inverse), 0)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uInput"), 0)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uHdrEvidence"), 1)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uHdrRedSite"), hdrRedSite27047)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uHasHdrEvidence"), if (hdrEvidence27047 != 0) 1 else 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hdrEvidence27047)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            for (stage in 0..1) {
                framebuffer = MgcGlesSurfaces.framebuffer("27018 chroma $stage", if (stage == 0) scratch else target)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
                GLES30.glViewport(0, 0, width, height)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (stage == 0) source else scratch)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uStage"), stage)
                quad.draw(program)
                GLES31.glMemoryBarrier(GLES31.GL_FRAMEBUFFER_BARRIER_BIT or GLES31.GL_TEXTURE_FETCH_BARRIER_BIT)
                check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "27018 chroma dispatch $stage failed" }
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                MgcGlesSurfaces.deleteFramebuffers(framebuffer)
                framebuffer = 0
            }
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            GLES30.glUseProgram(0)
            MgcGlesSurfaces.deleteFramebuffers(framebuffer)
            GLES30.glDeleteProgram(program)
        }
    }

    // RAWR-inspired calibrated opponent chroma, RawLens-inspired multi-radius
    // robust estimates, with explicit directional support and luminance bounds.
    // Independently implemented, not a literal donor port.
    val shader = """
        #version 300 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uInput;
        uniform mat3 uCameraToXyz;
        uniform mat3 uXyzToCamera;
        uniform int uStage;
        uniform highp sampler2D uHdrEvidence;
        uniform int uHasHdrEvidence;
        uniform int uHdrRedSite;
        layout(location=0) out vec4 fragColor;
        const vec3 WHITE = vec3(0.96422, 1.0, 0.82521);
        vec3 xyzAt(ivec2 p) {
            ivec2 n = textureSize(uInput,0);
            return uCameraToXyz * texelFetch(uInput,clamp(p,ivec2(0),n-1),0).rgb;
        }
        // Luminance-relative opponent coordinates; D50 neutral is (0,0).
        vec2 uvAt(vec3 xyz) {
            return vec2(xyz.x/WHITE.x-xyz.y,xyz.z/WHITE.z-xyz.y)/max(xyz.y,0.0005);
        }
        float labF(float t) { return t > 0.008856452 ? pow(t,1.0/3.0) : (7.787037*t+0.137931); }
        vec2 labAB(vec3 xyz) {
            vec3 v = xyz/WHITE;
            return vec2(500.0*(labF(v.x)-labF(v.y)),200.0*(labF(v.y)-labF(v.z)));
        }
        vec2 medianNine(vec2 v[9]) {
            for (int i=0;i<8;i++) for (int j=i+1;j<9;j++) {
                vec2 lo=min(v[i],v[j]); v[j]=max(v[i],v[j]);v[i]=lo;
            }
            return v[4];
        }
        vec2 estimate(ivec2 p, int radius, vec3 xyz, vec2 centre, out float spread, out vec2 mean, out float diversity) {
            vec2 v[9]; int i=0; float sum=0.0; vec2 acc=vec2(0.0); float norm=0.0; float opposed=0.0;
            for (int y=-1;y<=1;y++) for (int x=-1;x<=1;x++) {
                vec3 q=xyzAt(p+radius*ivec2(x,y));
                vec2 uv=uvAt(q);
                // Do not import chroma from the other side of a strong luma edge.
                float w=1.0-smoothstep(0.24,0.82,abs(q.y-xyz.y)/max(max(q.y,xyz.y),0.003));
                v[i++]=mix(centre,uv,w);
                acc+=uv*w; norm+=w; sum+=w*length(uv-centre);
                opposed+=w*smoothstep(0.02,0.13,length(uv-centre))*
                    (1.0-smoothstep(-0.2,0.5,dot(uv,centre)/max(length(uv)*length(centre),1e-5)));
            }
            spread=sum/8.0;mean=acc/max(norm,1.0);diversity=opposed/8.0;
            return medianNine(v);
        }
        float coherentLine(ivec2 p, vec2 centre) {
            const ivec2 dirs[4]=ivec2[4](ivec2(1,0),ivec2(0,1),ivec2(1,1),ivec2(1,-1));
            float evidence=0.0;
            float tol=0.025+0.12*length(centre);
            for (int i=0;i<4;i++) {
                ivec2 d=dirs[i]; ivec2 crossD=ivec2(-d.y,d.x);
                float along=max(length(uvAt(xyzAt(p+d))-centre),length(uvAt(xyzAt(p-d))-centre));
                along=max(along,max(length(uvAt(xyzAt(p+3*d))-centre),length(uvAt(xyzAt(p-3*d))-centre)));
                vec2 sideA=uvAt(xyzAt(p+crossD)),sideB=uvAt(xyzAt(p-crossD));
                float drift=max(length(sideA-uvAt(xyzAt(p+2*crossD))),length(sideB-uvAt(xyzAt(p-2*crossD))));
                drift=max(drift,max(length(sideA-uvAt(xyzAt(p+4*crossD))),length(sideB-uvAt(xyzAt(p-4*crossD)))));
                // A genuine line or step has coherent flanks; a periodically
                // repeating CFA artifact can have a stable diagonal but not flanks.
                evidence=max(evidence,1.0-smoothstep(tol,2.5*tol,max(along,drift)));
            }
            return evidence;
        }
        vec3 boundedCamera(vec3 original, vec3 xyz, vec2 chroma) {
            vec3 desired=uXyzToCamera*vec3(WHITE.x*(1.0+chroma.x)*xyz.y,xyz.y,WHITE.z*(1.0+chroma.y)*xyz.y);
            vec3 delta=desired-original;
            float scale=1.0;
            // Scale the chromatic displacement, not individual channels. Both
            // endpoints have identical calibrated Y, so the bound preserves Y.
            for (int i=0;i<3;i++) {
                if (delta[i]>0.0) scale=min(scale,max(1.0-original[i],0.0)/delta[i]);
                if (delta[i]<0.0) scale=min(scale,max(original[i],0.0)/(-delta[i]));
            }
            return original+clamp(scale,0.0,1.0)*delta;
        }
        // Separate HDR chroma owner. Gate by measured NORMAL saturation and SHORT
        // ownership, not display white. Preserve calibrated luminance, even above one.
        float hdrCore(ivec2 p) {
            vec4 e=texelFetch(uHdrEvidence,clamp(p+ivec2(uHdrRedSite&1,uHdrRedSite>>1),ivec2(0),textureSize(uHdrEvidence,0)-1),0);
            return max(smoothstep(0.82,0.98,e.b),smoothstep(0.005,0.18,e.g));
        }
        float hdrProtection(ivec2 p) {
            if(uHasHdrEvidence==0) return 0.0;
            float a=hdrCore(p);
            for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
                float s=(abs(i)+abs(j)<=1)?0.82:((abs(i)+abs(j)<=3)?0.68:0.52);
                a=max(a,s*hdrCore(p+ivec2(i,j)));
            }
            return a;
        }
        // HDR-only dezipper: continuous local calibrated-chroma estimate.
        // A soft reference pool avoids isolated directional votes and noise.
        // Keep Y and retain real saturated color; never force scene white.
        vec3 hdrDefringe(ivec2 p,vec3 rgb,vec3 xyz,float gate) {
            vec2 c=uvAt(xyz);
            vec2 sum=vec2(0.0);float total=0.0, possible=0.0;
            for(int j=-4;j<=4;j++) for(int i=-4;i<=4;i++) {
                vec3 q=xyzAt(p+4*ivec2(i,j));
                if(q.y<=0.0005) continue;
                vec2 d=uvAt(q);
                float spatial=exp(-0.10*float(i*i+j*j));
                float lum=exp(-0.65*pow(log(q.y/xyz.y),2.0));
                float base=spatial*lum;
                // Soft chroma reference, favor observed low-excess chroma;
                // this is a measured local color, not a neutral destination.
                float chroma=1.0/(1.0+80.0*dot(d,d));
                float w=base*chroma;
                sum+=w*d;total+=w;possible+=base;
            }
            if(total<=1e-5 || possible<=1e-5) return rgb;
            vec2 ref=sum/total;
            // Protect chromatically coherent/saturated regions by the pool's
            // confidence, not the center fringe's own color.
            float confidence=smoothstep(0.16,0.60,total/possible);
            float amount=gate*confidence;
            vec2 target=mix(c,ref,amount);
            vec3 desired=uXyzToCamera*vec3(WHITE.x*(1.0+target.x)*xyz.y,xyz.y,WHITE.z*(1.0+target.y)*xyz.y);
            vec3 change=desired-rgb;
            float limit=1.0;
            for(int i=0;i<3;i++) if(change[i]<0.0) limit=min(limit,max(rgb[i],0.0)/(-change[i]));
            return rgb+clamp(limit,0.0,1.0)*change;
        }
        void main() {
            ivec2 p=ivec2(gl_FragCoord.xy);
            vec4 src=texelFetch(uInput,p,0);
            vec3 xyz=uCameraToXyz*src.rgb;
            if (xyz.y<=0.0005 || any(lessThan(src.rgb,vec3(0.0)))) { fragColor=src;return; }
            float hdrGate=hdrProtection(p);
            if(hdrGate>0.0 && uStage==0) {
                fragColor=vec4(hdrDefringe(p,src.rgb,xyz,hdrGate),src.a);return;
            }
            if (any(greaterThan(src.rgb,vec3(1.0))) || hdrGate>=1.0) { fragColor=src;return; }
            vec2 centre=uvAt(xyz);
            vec2 candidate=centre;
            float amount=0.0;
            if (uStage==0) {
                // Matrix-calibrated violet outlier, on the darker side of a bright edge.
                vec2 lab=labAB(xyz);
                float hue=smoothstep(1.0,9.0,lab.x)*smoothstep(1.0,9.0,-lab.y);
                if(hue<=0.0) { fragColor=src;return; }
                float maxY=xyz.y; float similar=0.0;vec2 acc=vec2(0.0);float norm=0.0;
                for (int j=-4;j<=4;j+=2) for (int i=-4;i<=4;i+=2) {
                    vec3 q=xyzAt(p+ivec2(i,j));maxY=max(maxY,q.y);
                    vec2 ab=labAB(q);vec2 uv=uvAt(q);
                    bool same=dot(ab,lab)>0.85*length(ab)*length(lab) && length(ab)>0.45*length(lab);
                    if (same) similar+=1.0;
                    // Reliable nearby colors, rather than forcing all purple to neutral.
                    float w=(same?0.0:1.0)/(1.0+length(uv)*length(uv));acc+=uv*w;norm+=w;
                }
                if(norm<2.0) { fragColor=src;return; }
                candidate=acc/norm;
                float edge=smoothstep(0.06,0.25,maxY-xyz.y);
                float outlier=smoothstep(0.035,0.15,length(centre-candidate));
                float background=1.0-smoothstep(0.10,0.38,length(candidate));
                amount=hue*edge*outlier*background*(1.0-smoothstep(7.0,14.0,similar));
            } else {
                float spread1,spread2,spread3,spread4,div1,div2,div3,div4;
                vec2 mean1,mean2,mean3,mean4;
                vec2 fine=estimate(p,1,xyz,centre,spread1,mean1,div1);
                vec2 mid=estimate(p,2,xyz,centre,spread2,mean2,div2);
                vec2 odd=estimate(p,3,xyz,centre,spread3,mean3,div3);
                vec2 wide=estimate(p,4,xyz,centre,spread4,mean4,div4);
                float variation=max(max(spread1,spread2),max(spread3,spread4));
                if(variation<0.015) { fragColor=src;return; }
                float guard=1.0-coherentLine(p,centre);
                // A median alone fails a checkerboard with a majority of equal
                // phase taps. Opposed hues across independent radii authorize
                // an edge-weighted mean, never a uniform desaturation.
                vec2 average=0.25*(mean1+mean2+mean3+mean4);
                vec2 robust=0.25*(fine+mid+odd+wide);
                float diversity=max(max(div1,div2),max(div3,div4));
                float repeated=smoothstep(0.025,0.23,diversity);
                candidate=mix(robust,average,repeated);
                float residual=length(centre-candidate);
                float noise=smoothstep(0.02,0.10,residual)*smoothstep(0.025,0.12,variation);
                amount=noise*guard;
            }
            amount*=1.0-hdrGate;
            if (amount<=0.00001) { fragColor=src;return; }
            fragColor=vec4(boundedCamera(src.rgb,xyz,mix(centre,candidate,amount)),src.a);
        }
    """.trimIndent()
}
