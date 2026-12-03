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
        // RGGB gains of the lens shading map; a 1x1 map of ones when the capture has none.
        uniform highp sampler2D uLensShading;
        layout(location = 0) out highp uvec4 oResolved;

        ${sabreOps.prependIndent("        ").trimStart()}

        // Converted value; only read at R/B sites, where pass 2 kept it.
        int converted(int u, int v) { return planeAt(uConverted, uPlaneSize, u, v); }
        int green(int u, int v) { return planeAt(uGreen, uPlaneSize, u, v); }

        ${sabreChromaOps.prependIndent("        ").trimStart()}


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
}
