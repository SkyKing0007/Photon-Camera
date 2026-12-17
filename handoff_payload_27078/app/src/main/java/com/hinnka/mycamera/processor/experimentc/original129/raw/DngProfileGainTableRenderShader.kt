package com.hinnka.mycamera.processor.experimentc.original129.raw

/** Shared DNG SDK-style ProfileGainTableMap renderer used before exposure preparation. */
internal object DngProfileGainTableRenderShader {
    val GLSL = """
        uniform sampler2D uProfileGainTableMap;
        uniform int uProfileGainEnabled;
        uniform int uPgtmEdgeGuard27058;
        uniform ivec3 uProfileGainTableSize;
        uniform vec4 uProfileGainGrid;
        uniform vec4 uProfileGainWeights0;
        uniform float uProfileGainWeightMax;
        uniform float uProfileGainGamma;
        uniform float uProfileGainBaselineGain;
        uniform vec2 uGlobalUvOrigin;
        uniform vec2 uGlobalUvScale;

        float profileGainTableValue(int tableX, int tableY, float tableIndex) {
            if (uProfileGainTableSize.z == 1 && all(equal(textureSize(uProfileGainTableMap, 0), uProfileGainTableSize.xy))) {
                return texelFetch(uProfileGainTableMap, ivec2(tableX, tableY), 0).r;
            }
            int pointCount = max(uProfileGainTableSize.z, 1);
            float clampedIndex = clamp(tableIndex, 0.0, float(pointCount - 1));
            int i0 = int(floor(clampedIndex));
            int i1 = min(i0 + 1, pointCount - 1);
            float amount = clampedIndex - float(i0);
            int row = tableY * max(uProfileGainTableSize.x, 1) + tableX;
            float gain0 = texelFetch(uProfileGainTableMap, ivec2(i0, row), 0).r;
            float gain1 = texelFetch(uProfileGainTableMap, ivec2(i1, row), 0).r;
            return mix(gain0, gain1, amount);
        }

        float profileGainTableLinearInput(vec3 profileRgb) {
            float rgbMin = min(profileRgb.r, min(profileRgb.g, profileRgb.b));
            float rgbMax = max(profileRgb.r, max(profileRgb.g, profileRgb.b));
            float weighted = dot(vec4(profileRgb, rgbMin), uProfileGainWeights0) +
                rgbMax * uProfileGainWeightMax;
            return max(weighted * uProfileGainBaselineGain, 0.0);
        }

        float profileGainTableInput(vec3 profileRgb) {
            // dng_render applies PGTM before its exposure ramp and scales the five-element
            // MapInputWeights result by TotalBaselineExposure to preserve post-exposure lookup.
            return pow(clamp(profileGainTableLinearInput(profileRgb), 0.0, 1.0),
                uProfileGainGamma);
        }

        float profileGainTableGainAtUv27058(float normalizedInput, vec2 globalUv) {
            if (uProfileGainEnabled == 0) return 1.0;
            int mapH = max(uProfileGainTableSize.x, 1);
            int mapV = max(uProfileGainTableSize.y, 1);
            vec2 spacing = max(uProfileGainGrid.zw, vec2(1e-8));
            vec2 position = (globalUv - uProfileGainGrid.xy) / spacing;
            position = clamp(position, vec2(0.0), vec2(float(mapH - 1), float(mapV - 1)));
            int x0 = int(floor(position.x));
            int y0 = int(floor(position.y));
            int x1 = min(x0 + 1, mapH - 1);
            int y1 = min(y0 + 1, mapV - 1);
            float tx = position.x - float(x0);
            float ty = position.y - float(y0);
            // Match Adobe DNG SDK RefBaselineProfileGainTableMap exactly: weightScaled =
            // weight * tableSize, followed by clamping integer indices to tableSize - 1.
            float tableIndex = clamp(normalizedInput, 0.0, 1.0) *
                float(max(uProfileGainTableSize.z, 1));
            float gain00 = profileGainTableValue(x0, y0, tableIndex);
            float gain10 = profileGainTableValue(x1, y0, tableIndex);
            float gain01 = profileGainTableValue(x0, y1, tableIndex);
            float gain11 = profileGainTableValue(x1, y1, tableIndex);
            return max(mix(mix(gain00, gain10, tx), mix(gain01, gain11, tx), ty), 0.0);
        }

        float profileGainTableGainAtInput(float normalizedInput) {
            return profileGainTableGainAtUv27058(normalizedInput,
                uGlobalUvOrigin + vTexCoord * uGlobalUvScale);
        }

        // C Photo SDR only. The existing per-cell monotonic table does not prevent
        // a different spatial gain from reversing the order of adjacent bright pixels.
        // Use the measured lower-luminance neighbour's original mapped luminance as
        // a scalar lower bound. Never change chromaticity, blur RGB or modify the HDR
        // coordinate extension. Texture coordinates also work for windowed rendering.
        vec3 applyProfileGainTableMap(vec3 profileRgb) {
            if (uProfileGainEnabled == 0) return profileRgb;
            float gain = profileGainTableGainAtInput(profileGainTableInput(profileRgb));
            if (uPgtmEdgeGuard27058 == 0) return profileRgb * gain;
            // The SDR spatial-only Google LTM field has already been converted
            // to a broad exposure field. Do not reintroduce an edge-dependent
            // maximum of neighboring mapped luminance. Other PGTM modes retain
            // their original guard and HDR coordinate extension is unchanged.
            if (uProfileGainTableSize.z == 1 && min(uProfileGainTableSize.x,uProfileGainTableSize.y) >= 32 &&
                all(equal(uProfileGainWeights0,vec4(0.,1.,0.,0.))) && uProfileGainWeightMax == 0.)
                return profileRgb * gain;
            const vec3 profileLuma27058 = vec3(0.2880402, 0.7118741, 0.0000857);
            float centerY = dot(profileRgb, profileLuma27058);
            if (!(centerY > 1e-8 && centerY * uProfileExposureLinearGain > 0.025))
                return profileRgb * gain;
            ivec2 inputSize27058 = textureSize(uInputTexture, 0);
            ivec2 hi = inputSize27058 - ivec2(1);
            ivec2 p = clamp(ivec2(vTexCoord * vec2(inputSize27058)), ivec2(0), hi);
            float targetY = centerY * gain;
            for (int j = -4; j <= 4; ++j) for (int i = -4; i <= 4; ++i) {
                if (i*i + j*j > 16 || (i == 0 && j == 0)) continue;
                ivec2 q = clamp(p + ivec2(i,j), ivec2(0), hi);
                vec3 other = texelFetch(uInputTexture, q, 0).rgb;
                float otherY = dot(other, profileLuma27058);
                if (!(otherY > 0.0 && otherY < centerY * 0.95 && otherY >= centerY * 0.25)) continue;
                vec2 quv = uGlobalUvOrigin + (vec2(q) + 0.5) / vec2(inputSize27058) * uGlobalUvScale;
                float lowerY = otherY * profileGainTableGainAtUv27058(profileGainTableInput(other), quv);
                targetY = max(targetY, lowerY);
            }
            return profileRgb * (targetY / centerY);
        }

        vec3 applyProfileGainTableMapWithLinearHighlights(
            vec3 profileRgb,
            float linearStart,
            float exposureGain,
            float sceneExposureGain
        ) {
            if (uProfileGainEnabled == 0) return profileRgb;
            // The N axis is an arbitrary weighted lookup coordinate. HDRNet stores short-
            // exposure values there, independently of render exposure. Test the shoulder in
            // profile RGB at the HDR scene exposure, then map its anchors back onto N along
            // this pixel's RGB ray. SDR preparation retains its own render exposure.
            float linearInput = max(max(profileRgb.r, profileRgb.g), profileRgb.b) * sceneExposureGain;
            float tableLinearInput = profileGainTableLinearInput(profileRgb);
            float tableInput = pow(clamp(tableLinearInput, 0.0, 1.0), uProfileGainGamma);
            float shoulderLinearInput = clamp(linearStart, 0.0, 1.0);
            if (linearInput <= shoulderLinearInput) {
                return profileRgb * profileGainTableGainAtInput(tableInput);
            }

            float tableInputScale = tableLinearInput / linearInput;
            float shoulderTableInput = pow(
                clamp(shoulderLinearInput * tableInputScale, 0.0, 1.0), uProfileGainGamma);
            float shoulderGain = profileGainTableGainAtInput(shoulderTableInput);
            float shoulderOutput = shoulderLinearInput * shoulderGain;
            float whiteTableInput = pow(clamp(tableInputScale, 0.0, 1.0), uProfileGainGamma);
            float mappedWhiteGain = profileGainTableGainAtInput(whiteTableInput);
            // PGTM gains are applied before render exposure. Reconstruct the captured long
            // exposure, not sensor white: undo the pending render gain in this multiplier.
            float recoveryWhiteGain = sceneExposureGain / exposureGain;
            float whiteGain = max(max(shoulderGain, mappedWhiteGain), recoveryWhiteGain);
            float recoverySlope = (whiteGain - shoulderOutput) /
                max(1.0 - shoulderLinearInput, 0.000001);
            float extendedOutput = linearInput <= 1.0
                ? shoulderOutput + recoverySlope * (linearInput - shoulderLinearInput)
                : linearInput * whiteGain;
            float extendedGain = extendedOutput / max(linearInput, 0.000001);
            return profileRgb * max(extendedGain, 0.0);
        }
    """.trimIndent()
}
