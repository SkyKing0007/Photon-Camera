from pathlib import Path
import sys
root=Path(sys.argv[1]); d=root/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
p=d/'Iris26998GlesMgcRawSpatialStacker.kt'; s=p.read_text()
def replace(a,b):
 global s
 assert s.count(a)==1,(s.count(a),a[:120]);s=s.replace(a,b)
replace('''            val calibratedNoise27025 = calibrateNormalNoise27025(frames, resolvedNoiseModels)
            val normalNoise27025 = calibratedNoise27025 ?: resolvedNoiseModels.first().model''','''            val noiseCalibration27026 = calibrateNormalNoise27026(frames, resolvedNoiseModels)
            val calibratedNoise27025 = correctedNoise27026(resolvedNoiseModels.first(), noiseCalibration27026)
            val normalNoise27025 = calibratedNoise27025 ?: resolvedNoiseModels.first().model''')
replace('''            // Validated temporal variance supersedes the single-frame spatial fit. Keep the
            // entire 27024 fallback (including its conservative floor) if no correction qualifies.
            val empiricalReference27024=if(calibratedNoise27025==null)
                referenceNoiseFloor27024(referenceExtracted,zeroFlow,referenceCalibration.blackLevels,
                    normalNoise27025,extractedWidth,extractedHeight) else null''','''            // Keep the 27024 propagated chroma floor even after a valid temporal correction.
            // noiseFrame27024 takes a coefficient-wise maximum, not a second multiplication.
            val empiricalReference27024=referenceNoiseFloor27024(referenceExtracted,zeroFlow,referenceCalibration.blackLevels,
                    normalNoise27025,extractedWidth,extractedHeight)''')
replace('''                val calibration = calibrationForFrame(frame, exposureScale, kernelTuning, calibratedNoise27025)''','''                val correction = noiseCalibration27026.takeIf {
                    frame.sensitivityIso == frames.first().sensitivityIso && frame.exposureTimeNs == frames.first().exposureTimeNs
                }
                val calibration = calibrationForFrame(frame, exposureScale, kernelTuning,
                    correctedNoise27026(resolvedNoiseModels[index], correction))''')
# Preserve Iris's measured-signal SNR domain; the 18% Ark reference is not
# interchangeable with Iris kernel/FinishRaw tuning tables. Log it for comparison.
replace('''            val referenceCalibration = calibrationForFrame(
                frame = frames.first(),
                exposureScale = 1f,
                kernelTuning = kernelTuning,
                noiseOverride27020 = calibratedNoise27025,
            )
            val noiseFrames''','''            val referenceCalibration = calibrationForFrame(
                frame = frames.first(),
                exposureScale = 1f,
                kernelTuning = kernelTuning,
                noiseOverride27020 = calibratedNoise27025,
            )
            if (calibratedNoise27025 != null) {
                val v18 = noiseVarianceAtSignal(0.18f, calibratedNoise27025.normalizedShotNoiseForShader(cfaPattern),
                    calibratedNoise27025.normalizedReadNoiseForShader(cfaPattern))
                val snr18 = if (v18 > 0f) 0.18f / sqrt(v18) else 0f
                PLog.i(SABRE_TAG, "27026 calibrated SNR scene=${kernelTuning.referenceSnr} reference18=$snr18")
                DngCaptureDiagnostics.put("noise27026.snr18", snr18)
            }
            val noiseFrames''')
a=s.index('    private fun calibrateNormalNoise27025(');b=s.index('    private fun createBayerKernelTuning(',a)
s=s[:a]+'''    private fun correctedNoise27026(model: ResolvedRawNoiseModel,
        measurement: Iris27026NoiseCalibration.Result?): RawNoiseModel? {
        if (measurement == null || !measurement.corrected || model.source != RawNoiseModelSource.CAMERA2_PER_FRAME) return null
        val shot = model.model.normalizedShotNoiseForShader(cfaPattern)
        val read = model.model.normalizedReadNoiseForShader(cfaPattern)
        return RawNoiseModel.fromCanonicalBayerChannels(
            FloatArray(4) { shot[it] * measurement.primary.toFloat() },
            FloatArray(4) { read[it] * (measurement.primary * measurement.readBoost).toFloat() })
    }

    /** Two independent, same-exposure NORMAL frames; no six-frame or four-phase fit.
     * Match only physical domains required by the variance equation. Flat-block and HH
     * evidence decide the uplift. All other frames retain their own metadata coefficients.
     */
    private fun calibrateNormalNoise27026(frames: List<RawStackFrame>,
        models: List<ResolvedRawNoiseModel>): Iris27026NoiseCalibration.Result? {
        fun keep(reason: String): Iris27026NoiseCalibration.Result? {
            PLog.i(SABRE_TAG, "27026 noise profile_kept reason=$reason")
            DngCaptureDiagnostics.put("noise27026.reason", reason)
            return null
        }
        if (noiseProfileSelection !is RawNoiseProfileSelection.Camera2 || frames.size < 2 ||
            models.size != frames.size || models.first().source != RawNoiseModelSource.CAMERA2_PER_FRAME)
            return keep("ineligible_reference_or_count")
        val ref = frames.first()
        if (ref.sensitivityIso <= 0 || ref.exposureTimeNs <= 0L || ref.sensorTimestampNs <= 0L ||
            ref.role != RawBurstFrameRole.NORMAL || !ref.exposureProduct.isFinite() || ref.exposureProduct <= 0.0)
            return keep("invalid_reference_metadata")
        val alt = frames.drop(1).firstOrNull {
            it.role == RawBurstFrameRole.NORMAL && it.sensitivityIso == ref.sensitivityIso &&
                it.exposureTimeNs == ref.exposureTimeNs && it.sensorTimestampNs > 0L &&
                it.sensorTimestampNs != ref.sensorTimestampNs && it.image.width == ref.image.width &&
                it.image.height == ref.image.height
        } ?: return keep("no_compatible_normal_pair")
        val green = canonicalChannelAtPhase(if (cfaPattern == 0 || cfaPattern == 3) 1 else 0)
        val model = models.first().model
        val shot = model.normalizedShotNoiseForShader(cfaPattern)[green].toDouble()
        val read = model.normalizedReadNoiseForShader(cfaPattern)[green].toDouble()
        if (shot <= 0.0 || read <= 0.0) return keep("invalid_green_model")
        return try {
            val a = ref.image.planes.single(); val b = alt.image.planes.single()
            if (a.pixelStride != RAW_BYTES_PER_PIXEL || b.pixelStride != RAW_BYTES_PER_PIXEL)
                return keep("unsupported_raw_stride")
            val start = System.nanoTime()
            val measured = Iris27026NoiseCalibration.measure(
                Iris27026NoiseCalibration.Plane(a.buffer, a.rowStride, canonicalBlackLevelForFrame(ref)[green]),
                Iris27026NoiseCalibration.Plane(b.buffer, b.rowStride, canonicalBlackLevelForFrame(alt)[green]),
                sourceBounds.left, sourceBounds.top, width, height, cfaPattern, sensorWhiteLevel)
            val result = Iris27026NoiseCalibration.decide(measured, shot, read)
            PLog.i(SABRE_TAG, "27026 noise pair=${ref.frameNumber}/${alt.frameNumber} iso=${ref.sensitivityIso} " +
                "elapsed=${elapsedMs(start)}ms result=$result")
            DngCaptureDiagnostics.put("noise27026.result", result.toString())
            result
        } catch (failure: Exception) {
            PLog.w(SABRE_TAG, "27026 RAW noise measurement unavailable: ${failure.message}")
            keep("measurement_unavailable")
        }
    }

'''+s[b:]
# Preserve old resolve for uncalibrated images and actual GAIN fusion. The NORMAL
# base of a SHORT capture is still unscaled and independent of the SHORT layer. Use the existing weighted
# support textures (camera-domain variance coefficients) instead of approximating support from
# planned frame count. No extra full-resolution texture or pass.
replace('''                releaseTexturesFromExcept(0,intArrayOf(scene27020,evidence27020,shortScene27020,lensShadingTexture))''','''                val retainedSupport27026 = normalSupport27024?.takeIf {
                    noiseCalibration27026?.corrected == true && gainCount27020 == 0 &&
                        !it.failed && it.frames == frames.size
                }?.current ?: intArrayOf()
                releaseTexturesFromExcept(0,intArrayOf(scene27020,evidence27020,shortScene27020,lensShadingTexture) + retainedSupport27026)''')
replace('''            val normalResolveStart27020 = textures.size
            renderSabreResolve(''','''            val normalResolveStart27020 = textures.size
            val resolveSupport27026 = normalSupport27024?.takeIf {
                noiseCalibration27026?.corrected == true && gainCount27020 == 0 &&
                    !it.failed && it.frames == frames.size && it.current.all { texture -> texture in textures }
            }
            PLog.i(SABRE_TAG, "27026 reconstruction adaptive=${resolveSupport27026 != null} frames=${frames.size}")
            DngCaptureDiagnostics.put("noise27026.reconstruction", resolveSupport27026 != null)
            renderSabreResolve(''')
replace('''                    demosaicWhiteLevel * sabreResolveParameters.demosaicSharpness,
            )
            PLog.i(''','''                    demosaicWhiteLevel * sabreResolveParameters.demosaicSharpness,
                adaptiveSupport27026 = resolveSupport27026,
                normalFrameCount27026 = frames.size,
            )
            PLog.i(''')
replace('''        demosaicQuantizationScale: Float,
    ) {
        require(demosaicQuantizationScale''','''        demosaicQuantizationScale: Float,
        adaptiveSupport27026: SabreNoiseSupport27024? = null,
        normalFrameCount27026: Int = 1,
    ) {
        require(demosaicQuantizationScale''')
replace('''        uniform3f(program, "uFinalGains", gains[0], gains[1], gains[2])
        draw(program, width, height, intArrayOf(output))''','''        uniform3f(program, "uFinalGains", gains[0], gains[1], gains[2])
        uniform1i(program, "uAdaptive27026", if (adaptiveSupport27026 != null) 1 else 0)
        uniform1f(program, "uNormalFrames27026", normalFrameCount27026.toFloat())
        // Even disabled sampler uniforms are bound to legal, non-conflicting sampler units.
        bindTexture(program, "uWeights27026", 4, adaptiveSupport27026?.current?.get(0) ?: accumulatedColor)
        bindTexture(program, "uRead27026", 5, adaptiveSupport27026?.current?.get(1) ?: accumulatedColor)
        bindTexture(program, "uShot27026", 6, adaptiveSupport27026?.current?.get(2) ?: accumulatedColor)
        draw(program, width, height, intArrayOf(output))''')
p.write_text(s)
p=d/'Iris26998GlesMgcSabreResolveShaders.kt';s=p.read_text()
replace('''        uniform vec3 uFinalGains;
        // RGGB''','''        uniform vec3 uFinalGains;
        uniform bool uAdaptive27026;
        uniform float uNormalFrames27026;
        uniform highp sampler2D uWeights27026;
        uniform highp sampler2D uRead27026;
        uniform highp sampler2D uShot27026;
        // RGGB''')
replace('''        ${sabreChromaOps.prependIndent("        ").trimStart()}


        void main()''','''        ${sabreChromaOps.prependIndent("        ").trimStart()}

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

        void main()''')
replace('''            float y = mix(accumulatedY, nativeY, weight);''','''            float y = mix(accumulatedY, nativeY, weight);
            y = adaptiveY27026(source, color, shading, y, accumulatedY);''')
p.write_text(s)
p=root/'app/version.properties'; assert 'VERSION_BUILD=27025' in p.read_text();p.write_text(p.read_text().replace('0.9727025','0.9727026').replace('VERSION_BUILD=27025','VERSION_BUILD=27026'))
