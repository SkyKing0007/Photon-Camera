package com.hinnka.mycamera.processor.experimentc.original129.processor

import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesMgcGreenDemosaicShaders.PLANE_PADDING

/**
 * Estimates chromaticity from the calibrated CFA on the Bayer-quad grid.
 *
 * Both separable passes place the four phases at the same spatial centre. A clipped
 * quad is excluded as a unit where nearby quads provide enough observations. The
 * resulting chromaticity supplies samples for which the narrow demosaic stencil has
 * weak colour support. Evidence of a sustained colour edge or line retains the
 * original reconstruction. Luminance comes from the original reconstruction.
 */
internal object GlesMgcRawChromaReconstructionShaders {
    private val footprint = """
        // Gaussian sigma 2 in RAW pixels, evaluated at offsets 2k ± 0.5 for the two
        // phases. Each column is normalized independently about the same quad centre.
        const vec2 PHASE_WEIGHT[7] = vec2[7](
            vec2(0.0020298717, 0.0090972540),
            vec2(0.0317525365, 0.0863123430),
            vec2(0.1827232316, 0.3012596786),
            vec2(0.3868250844, 0.3868250844),
            vec2(0.3012596786, 0.1827232316),
            vec2(0.0863123430, 0.0317525365),
            vec2(0.0090972540, 0.0020298717)
        );

        int mirrorQuad(int index, int extent) {
            int period = 2 * extent;
            int lifted = index < 0 ? index + period * ((period - 1 - index) / period) : index;
            int folded = lifted % period;
            return folded < extent ? folded : period - 1 - folded;
        }
    """.trimIndent()

    private const val lumaWeights = "vec3(1742.0, 5859.0, 591.0) * (1.0 / 8192.0)"

    val horizontal = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp isampler2D uConverted;
        uniform ivec2 uRawSize;
        uniform ivec4 uSaturationThreshold;
        layout(location = 0) out vec4 oAll;
        layout(location = 1) out vec4 oValid;
        layout(location = 2) out vec4 oSupport;

        ${footprint.prependIndent("        ").trimStart()}

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec4 allSum = vec4(0.0);
            vec4 validSum = vec4(0.0);
            vec4 validWeight = vec4(0.0);
            for (int k = 0; k < 7; ++k) {
                int x = mirrorQuad(q.x + k - 3, uRawSize.x / 2);
                ivec2 p = 2 * ivec2(x, q.y) + ivec2($PLANE_PADDING);
                ivec4 cfa = ivec4(
                    texelFetch(uConverted, p, 0).r,
                    texelFetch(uConverted, p + ivec2(1, 0), 0).r,
                    texelFetch(uConverted, p + ivec2(0, 1), 0).r,
                    texelFetch(uConverted, p + ivec2(1, 1), 0).r
                );
                vec4 weights = PHASE_WEIGHT[k].xyxy;
                vec4 signal = max(vec4(cfa), 0.0) * (1.0 / 16384.0);
                allSum += weights * signal;
                if (all(lessThan(cfa, uSaturationThreshold))) {
                    validSum += weights * signal;
                    validWeight += weights;
                }
            }
            oAll = allSum;
            oValid = validSum;
            oSupport = validWeight;
        }
    """.trimIndent()

    val vertical = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uHorizontalAll;
        uniform highp sampler2D uHorizontalValid;
        uniform highp sampler2D uHorizontalSupport;
        uniform ivec2 uQuadSize;
        layout(location = 0) out vec4 oColor;

        ${footprint.prependIndent("        ").trimStart()}

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec4 allSum = vec4(0.0);
            vec4 validSum = vec4(0.0);
            vec4 support = vec4(0.0);
            for (int k = 0; k < 7; ++k) {
                ivec2 p = ivec2(q.x, mirrorQuad(q.y + k - 3, uQuadSize.y));
                vec4 weights = PHASE_WEIGHT[k].xxyy;
                allSum += weights * texelFetch(uHorizontalAll, p, 0);
                validSum += weights * texelFetch(uHorizontalValid, p, 0);
                support += weights * texelFetch(uHorizontalSupport, p, 0);
            }
            // When the unclipped neighbourhood is sparse, its colour estimate lacks
            // support. Transition continuously to the estimate using the whole footprint.
            vec4 validAmount = clamp((support - 0.25) / 0.4, 0.0, 1.0);
            vec4 phase = mix(allSum, validSum / max(support, 1.0e-6), validAmount);
            oColor = vec4(phase.r, 0.5 * (phase.g + phase.b), phase.a, 0.0);
        }
    """.trimIndent()

    val sabreQuads = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uAccumulated;
        uniform ivec2 uRawSize;
        uniform ivec2 uRedSite;
        uniform vec3 uSaturationThreshold;
        layout(location = 0) out vec4 oQuadRgb;

        vec3 rgbAt(ivec2 p) {
            return texelFetch(uAccumulated, min(p, uRawSize - 1), 0).rgb;
        }

        void main() {
            ivec2 p = 2 * ivec2(gl_FragCoord.xy) + uRedSite;
            vec3 topLeft = rgbAt(p);
            vec3 topRight = rgbAt(p + ivec2(1, 0));
            vec3 bottomLeft = rgbAt(p + ivec2(0, 1));
            vec3 bottomRight = rgbAt(p + 1);
            vec3 peak = max(max(topLeft, topRight), max(bottomLeft, bottomRight));
            bool unclipped = all(lessThan(peak, uSaturationThreshold));
            // Using the same samples for every channel preserves neutral detail at any CFA phase.
            vec3 mean = 0.25 * (topLeft + topRight + bottomLeft + bottomRight);
            oQuadRgb = vec4(mean, unclipped ? 1.0 : 0.0);
        }
    """.trimIndent()

    val sabreHorizontal = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uQuadRgb;
        uniform ivec2 uRawSize;
        layout(location = 0) out vec4 oAll;
        layout(location = 1) out vec4 oValid;
        layout(location = 2) out vec4 oSupport;

        ${footprint.prependIndent("        ").trimStart()}

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec4 allSum = vec4(0.0);
            vec4 validSum = vec4(0.0);
            vec4 validWeight = vec4(0.0);
            for (int k = 0; k < 7; ++k) {
                int x = mirrorQuad(q.x + k - 3, uRawSize.x / 2);
                vec4 quad = texelFetch(uQuadRgb, ivec2(x, q.y), 0);
                vec4 weights = vec4(0.5 * (PHASE_WEIGHT[k].x + PHASE_WEIGHT[k].y));
                vec4 signal = quad.rggb;
                bool unclipped = quad.a > 0.5;
                allSum += weights * signal;
                if (unclipped) {
                    validSum += weights * signal;
                    validWeight += weights;
                }
            }
            oAll = allSum;
            oValid = validSum;
            oSupport = validWeight;
        }
    """.trimIndent()

    val sabreVertical = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uHorizontalAll;
        uniform highp sampler2D uHorizontalValid;
        uniform highp sampler2D uHorizontalSupport;
        uniform ivec2 uQuadSize;
        layout(location = 0) out vec4 oColor;

        ${footprint.prependIndent("        ").trimStart()}

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec4 allSum = vec4(0.0);
            vec4 validSum = vec4(0.0);
            vec4 support = vec4(0.0);
            for (int k = 0; k < 7; ++k) {
                ivec2 p = ivec2(q.x, mirrorQuad(q.y + k - 3, uQuadSize.y));
                vec4 weights = vec4(0.5 * (PHASE_WEIGHT[k].x + PHASE_WEIGHT[k].y));
                allSum += weights * texelFetch(uHorizontalAll, p, 0);
                validSum += weights * texelFetch(uHorizontalValid, p, 0);
                support += weights * texelFetch(uHorizontalSupport, p, 0);
            }
            // Sabre is in its WB calculation basis here (neutral = equal RGB).
            // A clipped footprint is not a color measurement. Use only valid quads;
            // as support vanishes, converge to neutral at the measured local luminance.
            // Retain confidence separately; a clipped guide cannot certify a color edge.
            const vec3 LUMA = vec3(1742.0, 5859.0, 591.0) / 8192.0;
            vec3 allRgb = max(vec3(allSum.r, 0.5 * (allSum.g + allSum.b), allSum.a), 0.0);
            float confidence = clamp(min(min(support.r, support.g), min(support.b, support.a)), 0.0, 1.0);
            vec4 phase = validSum / max(support, 1.0e-6);
            vec3 validRgb = max(vec3(phase.r, 0.5 * (phase.g + phase.b), phase.a), 0.0);
            float y = dot(allRgb, LUMA);
            vec3 chroma = validRgb / max(dot(validRgb, LUMA), 1.0e-6);
            float trust = smoothstep(0.015, 0.18, confidence);
            vec3 guide = mix(vec3(1.0), chroma, trust) * y;
            oColor = vec4(guide, confidence);
        }
    """.trimIndent()

    val classify = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uColor;
        uniform ivec2 uQuadSize;
        layout(location = 0) out vec4 oChroma;

        const vec3 LUMA = $lumaWeights;
        const ivec2 DIRECTION[4] = ivec2[4](
            ivec2(2, 0), ivec2(2, 2), ivec2(0, 2), ivec2(-2, 2)
        );

        vec3 chromaticity(ivec2 coord) {
            ivec2 p = clamp(coord, ivec2(0), uQuadSize - ivec2(1));
            vec3 rgb = texelFetch(uColor, p, 0).rgb;
            float y = dot(rgb, LUMA);
            return y > 1.0e-6 ? rgb / y : vec3(1.0);
        }

        float colorDistance(vec3 a, vec3 b) {
            vec3 delta = abs(a - b);
            return max(max(delta.r, delta.g), delta.b);
        }

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec3 centre = chromaticity(q);
            vec3 negative[4];
            vec3 positive[4];
            float evidence = 0.0;
            for (int i = 0; i < 4; ++i) {
                ivec2 d = DIRECTION[i];
                negative[i] = chromaticity(q - d);
                positive[i] = chromaticity(q + d);
                float sideDrift = max(
                    colorDistance(negative[i], chromaticity(q - 2 * d)),
                    colorDistance(positive[i], chromaticity(q + 2 * d))
                );
                // A colour step is supported by a consistent colour on each side.
                evidence = max(evidence, colorDistance(negative[i], positive[i]) - 2.5 * sideDrift);
            }
            for (int i = 0; i < 4; ++i) {
                vec3 deltaNegative = centre - negative[i];
                vec3 deltaPositive = centre - positive[i];
                if (dot(deltaNegative, deltaPositive) <= 0.0) continue;
                int tangent = (i + 2) % 4;
                float crossLine = min(
                    colorDistance(centre, negative[i]),
                    colorDistance(centre, positive[i])
                );
                float alongLine = max(
                    colorDistance(centre, negative[tangent]),
                    colorDistance(centre, positive[tangent])
                );
                // A thin coloured line has the same contrast polarity on both sides
                // and a stable colour along its tangent.
                evidence = max(evidence, 1.7 * crossLine - 2.5 * alongLine);
            }
            oChroma = vec4(centre, evidence);
        }
    """.trimIndent()

    val sabreClassify27014 = """
        #version 310 es
        precision highp float;
        precision highp int;
        uniform highp sampler2D uColor;
        uniform ivec2 uQuadSize;
        layout(location = 0) out vec4 oChroma;

        const vec3 LUMA = $lumaWeights;
        const ivec2 DIRECTION[4] = ivec2[4](
            ivec2(2, 0), ivec2(2, 2), ivec2(0, 2), ivec2(-2, 2)
        );

        vec3 chromaticity(ivec2 coord) {
            ivec2 p = clamp(coord, ivec2(0), uQuadSize - ivec2(1));
            vec3 rgb = texelFetch(uColor, p, 0).rgb;
            float y = dot(rgb, LUMA);
            return y > 1.0e-6 ? rgb / y : vec3(1.0);
        }

        float colorDistance(vec3 a, vec3 b) {
            vec3 delta = abs(a - b);
            return max(max(delta.r, delta.g), delta.b);
        }

        void main() {
            ivec2 q = ivec2(gl_FragCoord.xy);
            vec3 centre = chromaticity(q);
            vec3 negative[4];
            vec3 positive[4];
            float evidence = 0.0;
            for (int i = 0; i < 4; ++i) {
                ivec2 d = DIRECTION[i];
                negative[i] = chromaticity(q - d);
                positive[i] = chromaticity(q + d);
                float sideDrift = max(
                    colorDistance(negative[i], chromaticity(q - 2 * d)),
                    colorDistance(positive[i], chromaticity(q + 2 * d))
                );
                // A colour step is supported by a consistent colour on each side.
                evidence = max(evidence, colorDistance(negative[i], positive[i]) - 2.5 * sideDrift);
            }
            for (int i = 0; i < 4; ++i) {
                vec3 deltaNegative = centre - negative[i];
                vec3 deltaPositive = centre - positive[i];
                if (dot(deltaNegative, deltaPositive) <= 0.0) continue;
                int tangent = (i + 2) % 4;
                float crossLine = min(
                    colorDistance(centre, negative[i]),
                    colorDistance(centre, positive[i])
                );
                float alongLine = max(
                    colorDistance(centre, negative[tangent]),
                    colorDistance(centre, positive[tangent])
                );
                // A thin coloured line has the same contrast polarity on both sides
                // and a stable colour along its tangent.
                evidence = max(evidence, 1.7 * crossLine - 2.5 * alongLine);
                // A 1-quad line is attenuated by the separable guide kernel's
                // centre coefficient (0.3868250844). Compensate only the evidence,
                // not the colour itself, and only where the tangent and both
                // flanks support a coherent line rather than an isolated impulse.
                ivec2 d = DIRECTION[i];
                float flankDrift = max(
                    colorDistance(negative[i], chromaticity(q - 2 * d)),
                    colorDistance(positive[i], chromaticity(q + 2 * d))
                );
                float flankMismatch = colorDistance(negative[i], positive[i]);
                // A true line has the known residual Gaussian response at +/-2.
                float expectedFlank = crossLine * (0.05903243975 / (0.3868250844 - 0.05903243975));
                float uncertainty = max(max(alongLine, max(flankDrift - expectedFlank, 0.0)), flankMismatch);
                float lineSignal = max(crossLine - 2.5 * uncertainty, 0.0);
                float rawLuma = dot(texelFetch(uColor, q, 0).rgb, LUMA);
                float shadow = 1.0 - smoothstep(0.01, 0.04, rawLuma);
                float supported = smoothstep(0.025, 0.05, lineSignal);
                float correction = lineSignal * (1.0 / 0.3868250844 - 1.0);
                evidence = max(evidence, 1.7 * crossLine - 2.5 * alongLine
                    + shadow * supported * correction);

            }
            // Do not certify a repeating color reversal as a coherent edge when
            // the underlying same-footprint RAW observations lack unclipped support.
            float support = texelFetch(uColor, q, 0).a;
            float validEvidence = smoothstep(0.28, 0.80, support);
            float reversal = 0.0;
            for (int i = 0; i < 4; ++i) {
                ivec2 d = DIRECTION[i];
                vec3 a = centre - negative[i];
                vec3 b = negative[i] - chromaticity(q - 2*d);
                vec3 c = centre - positive[i];
                vec3 e = positive[i] - chromaticity(q + 2*d);
                float left = max(-dot(a,b), 0.0);
                float right = max(-dot(c,e), 0.0);
                reversal = max(reversal, min(left,right));
            }
            float uncertainRepeat = (1.0 - smoothstep(0.70, 0.98, support)) *
                smoothstep(0.002, 0.04, reversal);
            oChroma = vec4(centre, evidence * validEvidence * (1.0-uncertainRepeat));
        }
    """.trimIndent()

    val reconstruct = """
        vec3 reconstructSourceChroma(vec3 rgb, vec4 guide) {
            const vec3 luma = $lumaWeights;
            float y = dot(rgb, luma);
            float guideY = dot(guide.rgb, luma);
            // Filtering and half-float storage can change the guide's unit luminance.
            vec3 reconstructed = guide.rgb * (y / max(guideY, 1.0e-6));
            float retainOriginal = smoothstep(0.05, 0.15, guide.a);
            return mix(reconstructed, rgb, retainOriginal);
        }
    """.trimIndent()
}
