package com.hinnka.mycamera.processor.experimentc.original129.processor

import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesMgcGreenDemosaicShaders.PLANE_PADDING
import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesMgcGreenDemosaicShaders.sabreChromaOps
import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesMgcGreenDemosaicShaders.header
import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesMgcGreenDemosaicShaders.sabreOps

/** bjzhou bfc27055 classic Sabre Resolve: common calculation white and luminance-only coverage blend. */
internal object Iris26998GlesMgcSabreResolveShaders {
    /** Pass 1, `converted_to_int`: int16(clamp(roundEven(c * S), -32768, 32767)). */
    val convertToInt = """
        ${header.prependIndent("        ").trimStart()}
        uniform highp sampler2D uAccumulated;
        uniform ivec2 uImageSize;
        uniform ivec2 uRedSite;
        uniform highp sampler2D uLensShading;
        uniform float uQuantizationScale;
        layout(location = 0) out highp ivec4 oConverted;

        void main() {
            ivec2 virtualSite = ivec2(gl_FragCoord.xy) - ivec2($PLANE_PADDING);
            ivec2 source = clamp(virtualSite + uRedSite, ivec2(0), uImageSize - ivec2(1));
            vec4 color = texelFetch(uAccumulated, source, 0);
            int cfaColor = (virtualSite.x & 1) + (virtualSite.y & 1);
            float sampleValue = cfaColor == 0 ? color.r : (cfaColor == 1 ? color.g : color.b);
            int channel = cfaColor == 1 ? 1 + (source.y & 1) : (cfaColor == 0 ? 0 : 3);
            vec2 uv = (vec2(source) + 0.5) / vec2(uImageSize);
            float shaded = sampleValue * texture(uLensShading, uv)[channel];
            float scaled = clamp(shaded, 0.0, 1.0) * uQuantizationScale;
            oConverted = ivec4(int(roundEven(scaled)), 0, 0, 0);
        }
    """.trimIndent()

    /**
     * Pass 4, `demosaic` + `output`. The coverage weight blends the accumulated colour toward the
     * demosaic; the result times the final gains and the lens shading is the black-free camera RGB,
     * stored as RGBA16UI on [0, 65535].
     */
    val resolveOutput = """
        ${header.prependIndent("        ").trimStart()}
        uniform highp sampler2D uAccumulated;
        uniform highp isampler2D uConverted;
        uniform highp isampler2D uGreen;
        uniform ivec2 uImageSize;
        uniform ivec2 uPlaneSize;
        uniform ivec2 uRedSite;
        uniform float uBlendBias;
        uniform float uBlendScale;
        uniform float uInverseQuantizationScale;
        uniform vec3 uFinalGains;
        uniform bool uAdaptive27026;
        uniform float uNormalFrames27026;
        uniform highp sampler2D uWeights27026;
        uniform highp sampler2D uRead27026;
        uniform highp sampler2D uShot27026;
        // RGGB gains of the lens shading map; a 1x1 map of ones when the capture has none.
        uniform highp sampler2D uLensShading;
        layout(location = 0) out highp uvec4 oResolved;

        ${sabreOps.prependIndent("        ").trimStart()}

        // Converted value; only read at R/B sites, where pass 2 kept it.
        int converted(int u, int v) { return planeAt(uConverted, uPlaneSize, u, v); }
        int green(int u, int v) { return planeAt(uGreen, uPlaneSize, u, v); }

        ${sabreChromaOps.prependIndent("        ").trimStart()}

        // Iris adaptation of noise-adaptive merged-luma reconstruction. Support is the
        // measured green effective-frame count (sum(w)^2/sum(w^2)), not planned count.
        // Propagated coefficients are in camera RGB; undo the calculation WB and account
        // for shading before evaluating variance in Resolve's balanced luminance domain.
        vec4 supportAt27026(ivec2 q, vec3 sensor, vec3 balance) {
            vec4 w = texelFetch(uWeights27026, q, 0);
            if (w.g <= 1e-7 || w.a <= 1e-12 || any(lessThanEqual(w.rgb, vec3(1e-7)))) return vec4(0.0);
            vec3 d = max(w.rgb*w.rgb, vec3(1e-20));
            vec3 rd = texelFetch(uRead27026, q, 0).rgb/d;
            vec3 sh = texelFetch(uShot27026, q, 0).rgb/d;
            vec3 coeff = vec3(1742.0, 5859.0, 591.0)/8192.0 * balance;
            float variance = dot(coeff*coeff, max(rd + sh*max(sensor,vec3(0.0)),vec3(0.0)));
            float n = clamp(w.g*w.g/w.a, 1.0, uNormalFrames27026);
            if (isnan(variance) || isinf(variance) || variance <= 0.0) return vec4(0.0);
            return vec4(n, variance, 0.0, 1.0);
        }
        float mergedY27026(ivec2 p) {
            p = clamp(p,ivec2(0),uImageSize-1);
            vec3 rgb = max(texelFetch(uAccumulated,p,0).rgb,vec3(0.0));
            vec4 ls = texture(uLensShading,(vec2(p)+0.5)/vec2(uImageSize));
            return dot(rgb*vec3(ls.r,0.5*(ls.g+ls.b),ls.a),vec3(1742.0,5859.0,591.0)/8192.0);
        }
        float adaptiveY27026(ivec2 p, vec4 color, vec4 shading, float y, float mergedY) {
            // Never affect clipped/highlight pixels, black or a missing support texture.
            if (!uAdaptive27026 || mergedY <= 0.0 || y <= 0.0 || max(max(color.r,color.g),color.b) >= 0.95) return y;
            ivec2 size = textureSize(uWeights27026,0);
            vec2 g = (vec2(p)+0.5)*vec2(size)/vec2(uImageSize)-0.5;
            ivec2 q = ivec2(floor(g)); vec2 f = fract(g);
            vec3 sensor = max(color.rgb*uFinalGains,vec3(0.0));
            vec3 balance = vec3(shading.r,0.5*(shading.g+shading.b),shading.a)/uFinalGains;
            vec4 stat = vec4(0.0);
            for(int j=0;j<2;++j) for(int i=0;i<2;++i) {
                float weight = (i==0?1.0-f.x:f.x)*(j==0?1.0-f.y:f.y);
                stat += weight*supportAt27026(clamp(q+ivec2(i,j),ivec2(0),size-1),sensor,balance);
            }
            if(stat.w < 0.999 || stat.y <= 0.0) return y;
            // Limit sparse-grid support with local coverage. No filtering at full support.
            float n = min(stat.x,clamp(color.a*uNormalFrames27026,1.0,uNormalFrames27026));
            float blurry = clamp(1.25-0.25*n,0.0,1.0);
            float fallbackWeight = clamp(1.0-(n-1.0)/max(1.0,uNormalFrames27026*0.70),0.0,1.0);
            float need = max(blurry,fallbackWeight);
            if(need <= 0.0) return y;
            // Use the recovered 3x3 symmetric-pair form, but retain a one-sided edge veto
            // in Iris's different RGB domain to avoid averaging opposite high-contrast edges.
            float variance = stat.y;
            float sigma = sqrt(variance);
            float key = mix(mergedY,(mergedY+mergedY27026(p+ivec2(-1,-1))+
                mergedY27026(p+ivec2(1,-1))+mergedY27026(p+ivec2(-1,1))+
                mergedY27026(p+ivec2(1,1)))*0.2,blurry);
            float inv = 0.5/(max(variance*0.4,1e-12)*0.69314718056);
            float total = mergedY*0.25; float totalW = 0.25;
            for(int j=-1;j<=0;++j) for(int i=-1;i<=1;++i) {
                if(j==0 && i!=1) continue;
                ivec2 offset = ivec2(i,j);
                float a = mergedY27026(p+offset); float b = mergedY27026(p-offset);
                float delta = (a+b)*0.5-key;
                float edge = max(abs(a-mergedY),abs(b-mergedY));
                float safeWeight = 1.0-smoothstep(3.0*sigma,5.0*sigma,edge);
                float weight = (i==0||j==0?0.125:0.0625)*exp2(-delta*delta*inv)*safeWeight;
                total += (a+b)*weight; totalW += 2.0*weight;
            }
            float filtered = total/max(totalW,1e-6);
            // Preserve the original Resolve's chromaticity and neutral-edge repair. The
            // correction is luminance-only, continuous, and bounded by measured noise.
            float deltaY = clamp(filtered-mergedY,-2.0*sigma,2.0*sigma);
            return max(0.0,y+deltaY*(0.8*need));
        }

        void main() {
            ivec2 site = ivec2(gl_FragCoord.xy);
            int u = site.x;
            int v = site.y;
            int cfaColor = (u & 1) + (v & 1);
            int demosaicedRed = cfaColor == 0 ? converted(u, v) : chroma(u, v, false);
            int demosaicedGreen = green(u, v);
            int demosaicedBlue = cfaColor == 2 ? converted(u, v) : chroma(u, v, true);
            vec3 demosaiced = vec3(demosaicedRed, demosaicedGreen, demosaicedBlue) *
                uInverseQuantizationScale;

            ivec2 source = clamp(site + uRedSite, ivec2(0), uImageSize - ivec2(1));
            vec4 color = texelFetch(uAccumulated, source, 0);
            float weight = clamp(uBlendBias + color.a * uBlendScale, 0.0, 1.0);
            vec2 uv = (vec2(source) + 0.5) / vec2(uImageSize);
            vec4 shading = texture(uLensShading, uv);
            vec3 accumulated = max(color.rgb, vec3(0.0)) *
                vec3(shading.r, 0.5 * (shading.g + shading.b), shading.a);
            const vec3 luma = vec3(1742.0, 5859.0, 591.0) * (1.0 / 8192.0);
            demosaiced = clamp(demosaiced, 0.0, 1.0);
            float nativeY = dot(demosaiced, luma);
            float accumulatedY = dot(accumulated, luma);
            float y = mix(accumulatedY, nativeY, weight);
            y = adaptiveY27026(source, color, shading, y, accumulatedY);
            // Iris 27019: protect a neutral edge only when the co-sited merged RGB
            // independently supports the same near-neutral chromaticity throughout
            // its immediate neighbourhood. The continuous donor resolve can invent
            // large R/G/B deviations at diagonal one-pixel steps; do not alter its
            // luminance, or substitute a broad low-frequency chroma guide.
            float sourcePeak = max(accumulated.r, max(accumulated.g, accumulated.b));
            float sourceFloor = min(accumulated.r, min(accumulated.g, accumulated.b));
            float nativePeak = max(demosaiced.r, max(demosaiced.g, demosaiced.b));
            float nativeFloor = min(demosaiced.r, min(demosaiced.g, demosaiced.b));
            if (nativeY > 0.0 && accumulatedY > 0.0001 && sourcePeak < 0.995 &&
                color.a > 0.0 && sourcePeak - sourceFloor <= 0.006 * sourcePeak &&
                nativePeak - nativeFloor > 0.015 * nativePeak) {
                bool neutralSupport = true;
                for (int dy = -1; dy <= 1; ++dy) {
                    for (int dx = -1; dx <= 1; ++dx) {
                        ivec2 q = clamp(source + ivec2(dx, dy), ivec2(0), uImageSize - 1);
                        vec4 merged = texelFetch(uAccumulated, q, 0);
                        vec4 ls = texture(uLensShading, (vec2(q) + 0.5) / vec2(uImageSize));
                        vec3 value = max(merged.rgb, vec3(0.0)) * vec3(ls.r, 0.5 * (ls.g + ls.b), ls.a);
                        float hi = max(value.r, max(value.g, value.b));
                        float lo = min(value.r, min(value.g, value.b));
                        neutralSupport = neutralSupport && merged.a > 0.0 && hi < 0.995 &&
                            hi - lo <= 0.006 * max(hi, 0.0001);
                    }
                }
                if (neutralSupport) demosaiced = accumulated * (nativeY / accumulatedY);
            }
            vec3 camera = demosaiced * uFinalGains;
            if (nativeY > 0.0) {
                float peak = max(camera.r, max(camera.g, camera.b));
                camera *= min(y / nativeY, 1.0 / peak);
            } else {
                camera = accumulated * uFinalGains * (1.0 - weight);
            }
            vec3 resolved = clamp(camera, 0.0, 1.0);
            oResolved = uvec4(uvec3(round(resolved * 65535.0)), 65535u);
        }
    """.trimIndent()

    val wideConvert27040 = convertToInt.replace("clamp(shaded, 0.0, 1.0)", "clamp(shaded, 0.0, 32.0)")
    val wideGreen27040 = GlesMgcGreenDemosaicShaders.sabreGreenAtColor
        .replace("return v & 0xffff;", "return v;").replace("32767.0", "1047552.0")
    val wideResolve27040 = resolveOutput
        .replace("32767.0", "1047552.0")
        .replace("out highp uvec4 oResolved", "out highp vec4 oResolved")
        .replace("demosaiced = clamp(demosaiced, 0.0, 1.0);", """// Retain original range when no measured local radiance extends it.
    float localCeiling=1.0;
    float cameraCeiling=1.0;
    for(int dy=-2;dy<=2;++dy) for(int dx=-2;dx<=2;++dx){
        ivec2 q=clamp(source+ivec2(dx,dy),ivec2(0),uImageSize-1);
        vec4 ls=texture(uLensShading,(vec2(q)+0.5)/vec2(uImageSize));
        vec3 measured=max(texelFetch(uAccumulated,q,0).rgb,vec3(0.0))*vec3(ls.r,0.5*(ls.g+ls.b),ls.a);
        vec3 cam=measured*uFinalGains;
        localCeiling=max(localCeiling,max(measured.r,max(measured.g,measured.b)));
        cameraCeiling=max(cameraCeiling,max(cam.r,max(cam.g,cam.b)));
    }
    localCeiling=min(localCeiling,32.0);
    cameraCeiling=min(cameraCeiling,32.0);
    demosaiced=clamp(demosaiced,0.0,localCeiling);""".trimIndent())
        .replace("1.0 / peak", "cameraCeiling / peak")
        .replace("clamp(camera, 0.0, 1.0)", "clamp(camera, 0.0, cameraCeiling)")
        .replace("oResolved = uvec4(uvec3(round(resolved * 65535.0)), 65535u);", "oResolved = vec4(round(resolved * 65535.0)/65535.0, 1.0);")


    // f5267c3 native-CFA ultrashort Resolve, adapted to Iris's physical RAW grid.
    // Input gains describe the donor's own exposure, not the reference ratio.
    // Keep the experimental SHORT's actual LSC headroom; the donor's new global
    // neutral-white clamp was not established as an improvement by the RAW replay.
    val nativeShortConvert27057 = """
        ${header.prependIndent("        ").trimStart()}
        uniform highp usampler2D uRaw;
        uniform ivec2 uImageSize,uRedSite;
        uniform highp sampler2D uLensShading;
        uniform vec4 uRawGains,uRawBlackTerms;
        uniform float uQuantizationScale,uMaxShadedValue;
        layout(location=0) out highp ivec4 oConverted;
        int clampToPhase(int coordinate,int extent){
            int phase=coordinate&1;
            if(phase>=extent)return extent-1;
            return clamp(coordinate,phase,phase+2*((extent-1-phase)/2));
        }
        float rawCodeToFloat(uint code){return uintBitsToFloat(0x4B000000u|code)-8388608.0;}
        void main(){
            ivec2 virtualSite=ivec2(gl_FragCoord.xy)-ivec2($PLANE_PADDING);
            ivec2 rawSite=virtualSite+uRedSite;
            ivec2 source=ivec2(clampToPhase(rawSite.x,uImageSize.x),clampToPhase(rawSite.y,uImageSize.y));
            int color=(virtualSite.x&1)+(virtualSite.y&1);
            int channel=color==0?0:(color==2?3:1+(virtualSite.y&1));
            float value=rawCodeToFloat(texelFetch(uRaw,source,0).r)*uRawGains[channel]+uRawBlackTerms[channel];
            vec4 shade=texture(uLensShading,(vec2(source)+.5)/vec2(uImageSize));
            float scaled=clamp(value*shade[channel],0.,uMaxShadedValue)*uQuantizationScale;
            oConverted=ivec4(int(clamp(roundEven(scaled),0.,32767.)),0,0,0);
        }
    """.trimIndent()

    // Native CFA reconstruction is completed once, BEFORE registration. Output
    // is physical (not virtual RGGB) sensor-grid camera RGB, with shading and
    // the calculation WB undone once. No tone mapping or creative clamp here.
    val nativeShortResolve27057 = """
        ${header.prependIndent("        ").trimStart()}
        uniform highp isampler2D uConverted,uGreen;
        uniform highp sampler2D uNativeValidity;
        uniform ivec2 uImageSize,uPlaneSize,uRedSite;
        uniform float uInverseQuantizationScale,uMaxShadedValue;
        uniform vec3 uFinalGains;
        layout(location=0) out highp vec4 oResolved;
        ${sabreOps.prependIndent("        ").trimStart()}
        int converted(int u,int v){return planeAt(uConverted,uPlaneSize,u,v);}
        int green(int u,int v){return planeAt(uGreen,uPlaneSize,u,v);}
        ${sabreChromaOps.prependIndent("        ").trimStart()}
        void main(){
            ivec2 site=ivec2(gl_FragCoord.xy)-uRedSite;
            int u=site.x,v=site.y;
            int color=(u&1)+(v&1);
            vec3 rgb=vec3(color==0?converted(u,v):chroma(u,v,false),green(u,v),color==2?converted(u,v):chroma(u,v,true));
            vec3 camera=clamp(rgb*uInverseQuantizationScale,0.,uMaxShadedValue)*uFinalGains;
            float valid=texelFetch(uNativeValidity,ivec2(gl_FragCoord.xy)/2,0).r;
            oResolved=vec4(camera,valid);
        }
    """.trimIndent()

    // RGB warp uses the admitted Iris projective field. A single physical
    // support mask governs all channels. No Bayer warping, re-demosaic or
    // clamped/mirrored out-of-frame radiance in the observed donor.
    val nativeShortGather27057 = """
        #version 310 es
        precision highp float;precision highp int;precision highp sampler2D;
        uniform highp sampler2D uNativeShort,uFlow,uRejection,uContinuousDemand;
        uniform int uShortIndex27057;
        uniform ivec2 uOutputSize;
        uniform vec4 uFlowScaleOffset,uFrameBorderPadded;
        uniform float uShortRatio;
        layout(location = 0) out vec4 oColorAndRWeight;
        layout(location = 1) out vec2 oWeightsGb;
        void main() {
            oColorAndRWeight=vec4(0.);oWeightsGb=vec2(0.);
            vec2 referenceUv = gl_FragCoord.xy / vec2(uOutputSize);
            ivec2 sz=textureSize(uRejection,0);
            // Geometry/physical admission stays nearest (never interpolate invalid
            // evidence into a positive observation). Bento demand is the only
            // continuous, linearly sampled blend scope.
            float admission=texelFetch(uRejection,clamp(ivec2(referenceUv*vec2(sz)),ivec2(0),sz-1),0).r;
            float scope=clamp(texture(uContinuousDemand,referenceUv).r,0.,1.);
            // Confidence weights observed donors relative to one another;
            // physical highlight ownership is the reference scope alone.
            float weight=admission*scope;
            if(!(weight>0.))return;
            vec4 flow=texture(uFlow,referenceUv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
            vec2 donorUv=referenceUv+flow.xy;
            vec2 margin=max(uFrameBorderPadded.xy,2./vec2(uOutputSize));
            if(any(isnan(flow))||any(isinf(flow))||any(lessThan(donorUv,margin))||any(greaterThan(donorUv,vec2(1.)-margin)))return;
            vec4 sampleRgb=texture(uNativeShort,donorUv);
            // All contributing native reconstruction taps must be observed.
            if(sampleRgb.a<1.0)return;
            vec3 camera=sampleRgb.rgb*uShortRatio;
            if(any(isnan(camera))||any(isinf(camera))||any(lessThan(camera,vec3(0.))))return;
            oColorAndRWeight=vec4(camera*weight,weight);
            // The two channels record qualified physical coverage, independent
            // of the donor's photometric confidence in the RGB accumulator.
            oWeightsGb=uShortIndex27057==0?vec2(scope,0.):vec2(0.,scope);
        }
    """.trimIndent()

    // Chroma depends on +/-1 green, green on +/-2 RAW. At RAW/2 use the
    // conservative enclosing five-by-five quad footprint; never mark an
    // interpolated censored native stencil as an observed RGB sample.
    val nativeShortValidity27057 = """
        #version 310 es
        precision highp float;precision highp int;precision highp sampler2D;
        uniform sampler2D uExtractedBayer;
        uniform vec4 uPhaseClipEnd;
        layout(location=0) out float oValid;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),hi=textureSize(uExtractedBayer,0)-1;
            vec4 top=vec4(0.);
            for(int j=-2;j<=2;j++)for(int i=-2;i<=2;i++)
                top=max(top,texelFetch(uExtractedBayer,clamp(p+ivec2(i,j),ivec2(0),hi),0));
            oValid=all(lessThan(top,uPhaseClipEnd))?1.:0.;
        }
    """.trimIndent()

    // Only a separately reconstructed, physically admitted SHORT layer is
    // blended with a separately resolved NORMAL+LONG base. Zero weight is an
    // exact copy. This prevents the old combined CFA Resolve from reconstructing
    // an already reconstructed SHORT a second time.
    val nativeShortComposite27057 = """
        #version 310 es
        precision highp float;precision highp int;precision highp sampler2D;
        uniform sampler2D uBase,uShortLayer;
        uniform ivec2 uRedSite;
        layout(location=0) out vec4 oColor;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);
            ivec2 physical=min(p+uRedSite,textureSize(uShortLayer,0)-1);
            vec4 base=texelFetch(uBase,p,0),s=texelFetch(uShortLayer,physical,0);
            if(!(s.a>0.)||any(isnan(s))||any(isinf(s))){oColor=base;return;}
            oColor=vec4(mix(base.rgb,s.rgb,clamp(s.a,0.,1.)),base.a);
        }
    """.trimIndent()
}
