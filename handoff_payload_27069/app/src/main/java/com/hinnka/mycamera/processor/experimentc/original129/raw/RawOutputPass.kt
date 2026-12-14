package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.graphics.Rect
import android.opengl.GLES30
import android.opengl.Matrix
import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesLanczosResampling
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog

/** Crops/rotates finalized color; optional Lanczos-3 scaling runs after GuidedUpsample/sharpen. */
internal class RawOutputPass(
    private val quad: RawFullscreenQuad,
) {
    data class Input(
        val textureId: Int,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val rotation: Int,
        val bounds: Rect,
        val targetFramebufferId: Int,
        val targetTextureId: Int,
        val targetWidth: Int = bounds.width(),
        val targetHeight: Int = bounds.height(),
        /** When present, [textureId] contains HDR ratios applied to this finalized sRGB base. */
        val hdrSdrBaseTextureId: Int? = null,
        val geometry: RawOutputGeometry? = null,
        val outputRegion: RawTileRect? = null,
        val sourceOriginX: Int = 0,
        val sourceOriginY: Int = 0,
        val captureSceneTransform27032: FloatArray? = null,
        val captureClipSource27032: Int = 0,
        val captureNormalMask27035: Int = 0,
    )

    data class Output(val textureId: Int, val width: Int, val height: Int)

    private var program = 0

    fun initialize(): Boolean = getOrCreateProgram() != 0

    fun render(input: Input): Output? {
        val activeProgram = getOrCreateProgram()
        if (activeProgram == 0) {
            PLog.e(TAG, "Unable to create RAW output program")
            return null
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, input.targetFramebufferId)
        GLES30.glViewport(0, 0, input.targetWidth, input.targetHeight)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(activeProgram)

        val isSwapped = input.rotation == 90 || input.rotation == 270
        val cropWidth = if (isSwapped) input.bounds.height().toFloat() else input.bounds.width().toFloat()
        val cropHeight = if (isSwapped) input.bounds.width().toFloat() else input.bounds.height().toFloat()
        val cropCenterX = if (isSwapped) {
            input.bounds.top + input.bounds.height() / 2f
        } else {
            input.bounds.centerX().toFloat()
        }
        val cropCenterY = if (isSwapped) {
            input.bounds.left + input.bounds.width() / 2f
        } else {
            input.bounds.centerY().toFloat()
        }
        val textureMatrix = FloatArray(16)
        Matrix.setIdentityM(textureMatrix, 0)
        Matrix.translateM(
            textureMatrix,
            0,
            cropCenterX / input.sourceWidth,
            cropCenterY / input.sourceHeight,
            0f,
        )
        Matrix.scaleM(
            textureMatrix,
            0,
            cropWidth / input.sourceWidth,
            cropHeight / input.sourceHeight,
            1f,
        )
        Matrix.rotateM(textureMatrix, 0, -input.rotation.toFloat(), 0f, 0f, 1f)
        Matrix.translateM(textureMatrix, 0, -0.5f, -0.5f, 0f)
        val samplingMatrix = input.geometry?.textureMatrix(
            input.sourceWidth, input.sourceHeight, input.sourceOriginX, input.sourceOriginY,
            input.outputRegion ?: input.geometry.fullRegion,
        ) ?: textureMatrix
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(activeProgram, "uTexMatrix"),
            1,
            false,
            samplingMatrix,
            0,
        )
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, input.textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uTexture"), 0)
        bindHdrBase(activeProgram, input.hdrSdrBaseTextureId, input.textureId)
        val sceneTransform = input.captureSceneTransform27032
        require((sceneTransform != null) == (input.captureClipSource27032 != 0))
        require(sceneTransform == null || input.geometry != null)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,input.captureClipSource27032)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uCaptureClipSource27032"),2)
        require(sceneTransform == null || (sceneTransform.size == 9 && sceneTransform.all { it.isFinite() } && input.hdrSdrBaseTextureId == null))
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uCaptureScene27032"), if (sceneTransform != null) 1 else 0)
        require(input.captureNormalMask27035==0 || sceneTransform!=null)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,input.captureNormalMask27035)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uNormalClip27035"),3)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uNormalScene27035"),if(input.captureNormalMask27035!=0)1 else 0)
        if (sceneTransform != null) GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(activeProgram, "uCaptureMatrix27032"), 1, false,
            floatArrayOf(sceneTransform[0],sceneTransform[3],sceneTransform[6],sceneTransform[1],sceneTransform[4],sceneTransform[7],sceneTransform[2],sceneTransform[5],sceneTransform[8]),0)
        GLES30.glUniform1i(
            GLES30.glGetUniformLocation(activeProgram, "uResample"),
            if (input.geometry?.resample == true) 1 else 0,
        )
        GLES30.glUniform1i(
            GLES30.glGetUniformLocation(activeProgram, "uNativeGrid"),
            if (input.geometry != null && !input.geometry.resample) 1 else 0,
        )
        quad.draw(activeProgram)
        RawGlesProgram.logErrors("RawOutputPass.render")
        return Output(input.targetTextureId, input.targetWidth, input.targetHeight)
    }

    fun copy(
        textureId: Int,
        targetFramebufferId: Int,
        targetTextureId: Int,
        width: Int,
        height: Int,
    ): Output? {
        val activeProgram = getOrCreateProgram()
        if (activeProgram == 0) return null
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targetFramebufferId)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(activeProgram)
        quad.bindIdentityTextureMatrix(activeProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uTexture"), 0)
        bindHdrBase(activeProgram, null, textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uCaptureScene27032"),0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uNormalScene27035"),0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uNormalClip27035"),3)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram,"uCaptureClipSource27032"),2)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uResample"), 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uNativeGrid"), 1)
        quad.draw(activeProgram)
        RawGlesProgram.logErrors("RawOutputPass.copy")
        return Output(targetTextureId, width, height)
    }

    private fun bindHdrBase(program: Int, sdrBaseTextureId: Int?, sourceTextureId: Int) {
        require(sdrBaseTextureId == null || sdrBaseTextureId != 0)
        GLES30.glUniform1i(
            GLES30.glGetUniformLocation(program, "uApplyHdrGain"),
            if (sdrBaseTextureId != null) 1 else 0,
        )
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sdrBaseTextureId ?: sourceTextureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uSdrBase"), 1)
    }

    fun release() {
        if (program != 0) {
            GLES30.glDeleteProgram(program)
            program = 0
        }
    }

    private fun getOrCreateProgram(): Int {
        if (program == 0) program = quad.createProgram(FRAGMENT_SHADER, "rawOutput")
        return program
    }

    companion object {
        private const val TAG = "RawOutputPass"

        val FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;
            precision highp int;
            precision highp sampler2D;

            in vec2 vTexCoord;
            out vec4 fragColor;

            uniform sampler2D uTexture;
            uniform sampler2D uSdrBase;
            uniform int uApplyHdrGain;
            uniform int uResample;
            uniform int uNativeGrid;
            uniform int uCaptureScene27032;
            uniform mat3 uCaptureMatrix27032;
            uniform highp usampler2D uCaptureClipSource27032;
            uniform sampler2D uNormalClip27035;
            uniform int uNormalScene27035;
            vec3 captureRawRgbAt27032(ivec2 p) {
                ivec2 dim=textureSize(uCaptureClipSource27032,0);
                uvec4 v=texelFetch(uCaptureClipSource27032,clamp(p,ivec2(0),dim-1),0);
                if(uNormalScene27035!=0)return vec3(v.rgb)/65535.0;
                return vec3(unpackHalf2x16(v.r|(v.g<<16)),unpackHalf2x16(v.b).x);
            }
            float fallbackAt27032(ivec2 p) {
                ivec2 dim=textureSize(uCaptureClipSource27032,0);
                if(uNormalScene27035!=0){
                    ivec2 q=clamp(p,ivec2(0),dim-1)/2;
                    return texelFetch(uNormalClip27035,clamp(q,ivec2(0),textureSize(uNormalClip27035,0)-1),0).r;
                }
                uint bits=texelFetch(uCaptureClipSource27032,clamp(p,ivec2(0),dim-1),0).a;
                return (bits&65408u)==16384u?1.0-float(bits&127u)/127.0:((bits&32768u)!=0u?float(bits&255u)/255.0:clamp(unpackHalf2x16(bits).x,0.0,1.0));
            }
            // Continuous, conservative footprint. At a native pixel its own veto is
            // retained; adjacent evidence can only protect more legacy white, not admit SHORT.
            // Use bilinear support, never negative-lobe Lanczos, for scalar provenance.
            float clipFallback27032(vec2 uv) {
                vec2 pos=uv*vec2(textureSize(uCaptureClipSource27032,0))-0.5;
                ivec2 p=ivec2(floor(pos));vec2 t=fract(pos);
                float value=mix(mix(fallbackAt27032(p),fallbackAt27032(p+ivec2(1,0)),t.x),
                    mix(fallbackAt27032(p+ivec2(0,1)),fallbackAt27032(p+ivec2(1,1)),t.x),t.y);
                return value;
            }

            // Full sensor clipping is distinct from one-channel clipping. Carry
            // its coverage through the same native/resampled display geometry.
            float terminalClipAt27060(ivec2 p) {
                ivec2 sz=textureSize(uCaptureClipSource27032,0);
                p=clamp(p,ivec2(0),sz-1);
                if(uNormalScene27035!=0){
                    ivec2 q=clamp(p/2,ivec2(0),textureSize(uNormalClip27035,0)-1);
                    return texelFetch(uNormalClip27035,q,0).b;
                }
                uint bits=texelFetch(uCaptureClipSource27032,p,0).a;
                return (bits&65408u)==16384u?1.-float(bits&127u)/127.:0.;
            }
            float terminalClipFootprint27060(vec2 uv) {
                vec2 pos=uv*vec2(textureSize(uCaptureClipSource27032,0))-.5;
                ivec2 p=ivec2(floor(pos));vec2 t=fract(pos);
                return mix(mix(terminalClipAt27060(p),terminalClipAt27060(p+ivec2(1,0)),t.x),
                    mix(terminalClipAt27060(p+ivec2(0,1)),terminalClipAt27060(p+ivec2(1,1)),t.x),t.y);
            }
            float censoredAt27038(ivec2 p) {
                if(uNormalScene27035==0)return fallbackAt27032(p);
                ivec2 sz=textureSize(uCaptureClipSource27032,0);
                ivec2 q=clamp(p,ivec2(0),sz-1)/2;
                return texelFetch(uNormalClip27035,clamp(q,ivec2(0),textureSize(uNormalClip27035,0)-1),0).g;
            }
            float censoredFootprint27038(vec2 uv) {
                vec2 pos=uv*vec2(textureSize(uCaptureClipSource27032,0))-0.5;
                ivec2 p=ivec2(floor(pos));vec2 t=fract(pos);
                float c=0.0;
                for(int j=0;j<2;j++)for(int i=0;i<2;i++){
                    float weight=(i==0?1.0-t.x:t.x)*(j==0?1.0-t.y:t.y);
                    if(weight>0.00001)c=max(c,censoredAt27038(p+ivec2(i,j)));
                }
                return c;
            }
            float acceptedAt27034(ivec2 p) {
                ivec2 dim=textureSize(uCaptureClipSource27032,0);
                uint bits=texelFetch(uCaptureClipSource27032,clamp(p,ivec2(0),dim-1),0).a;
                if(uNormalScene27035!=0)return 0.;
                if((bits&65408u)==16384u)return float(bits&127u)/127.;
                return (bits&32768u)!=0u?float((bits>>8)&127u)/127.0:0.0;
            }
            float acceptedFootprint27034(vec2 uv) {
                vec2 pos=uv*vec2(textureSize(uCaptureClipSource27032,0))-0.5;
                ivec2 p=ivec2(floor(pos));vec2 t=fract(pos);
                // Require all nonzero contributors, not a bright neighbor's confidence.
                float a=1.0;
                for(int j=0;j<2;j++)for(int i=0;i<2;i++){
                    float weight=(i==0?1.0-t.x:t.x)*(j==0?1.0-t.y:t.y);
                    if(weight>0.00001)a=min(a,acceptedAt27034(p+ivec2(i,j)));
                }
                return a;
            }

            vec3 lanczosSource(ivec2 p) {
                if(uCaptureScene27032!=0)return captureRawRgbAt27032(p);
                ivec2 size = textureSize(uTexture, 0);
                p = clamp(p, ivec2(0), size - ivec2(1));
                if (uApplyHdrGain != 0) return texelFetch(uSdrBase, p, 0).rgb;
                return texelFetch(uTexture, p, 0).rgb;
            }

            ${GlesLanczosResampling.sampleRgb.prependIndent("            ")}

            vec3 srgbToLinear(vec3 color) {
                return mix(
                    color / 12.92,
                    pow((color + 0.055) / 1.055, vec3(2.4)),
                    step(vec3(0.04045), color)
                );
            }

            void main() {
                if(uCaptureScene27032!=0){
                    // Capture-only source bypasses the NORMAL camera-white clamp in
                    // LinearRcdPass. The input is the actual post-denoise, post-SHORT
                    // half-bit RGB, with the same camera->profile->sRGB matrix and
                    // exact crop/rotation geometry, before any tone compression.
                    ivec2 size=textureSize(uCaptureClipSource27032,0);
                    vec2 pos=vTexCoord*vec2(size);
                    vec3 raw=uResample!=0?sampleLanczosRgb(pos-0.5):captureRawRgbAt27032(ivec2(pos));
                    ivec2 nativePixel27036=ivec2(pos);
                    float fallback27034=uResample!=0?clipFallback27032(vTexCoord):fallbackAt27032(nativePixel27036);
                    // Independent evidence transport: 6-bit accepted SHORT, 6-bit residual
                    // clipping risk, and validity of the observed scene signal. No opacity,
                    // no signed precedence, no inference of unobserved radiance from a mask.
                    vec3 scene27036=uCaptureMatrix27032*raw;
                    float observedY27036=dot(scene27036,vec3(.2126,.7152,.0722));
                    bool valid27036=!any(isnan(raw))&&!any(isinf(raw))&&
                        !any(isnan(scene27036))&&!any(isinf(scene27036))&&
                        all(greaterThanEqual(raw,vec3(0.0)))&&
                        all(lessThanEqual(raw,vec3(1.0)))&&
                        all(lessThanEqual(abs(scene27036),vec3(65504.0)))&&observedY27036>=0.0;
                    float accepted27036=uResample!=0?acceptedFootprint27034(vTexCoord):acceptedAt27034(nativePixel27036);
                    uint acceptedCode27036=uint(clamp(ceil(accepted27036*63.0),0.0,63.0));
                    uint residualCode27036=uint(clamp(ceil(fallback27034*63.0),0.0,63.0));
                    // 0x2000 measured; 0x3000 finite censored lower bound; 0x1000 invalid.
                    // Preserve lower-bound RGB so neither SDR nor HDR jumps to a competing
                    // rendering branch at a confidence boundary. Never fit contrast to it.
                    float censor27038=uResample!=0?censoredFootprint27038(vTexCoord):censoredAt27038(nativePixel27036);
                    bool lowerBound27038=uNormalScene27035!=0?censor27038>=0.95:censor27038>0.0;
                    uint word27036=(valid27036?(lowerBound27038?12288u:8192u):4096u)|(acceptedCode27036<<6)|residualCode27036;
                    float terminal27060=uResample!=0?terminalClipFootprint27060(vTexCoord):terminalClipAt27060(nativePixel27036);
                    if(valid27036 && terminal27060>0.){
                        // 0x4000: display clipping coverage, excluded from scene fitting.
                        word27036=16384u|(acceptedCode27036<<6)|uint(clamp(round(terminal27060*63.),0.,63.));
                    }
                    fragColor=vec4(valid27036?scene27036:vec3(0.0),unpackHalf2x16(word27036).x);return;
                }
                vec4 source = texture(uTexture, vTexCoord);
                vec3 sdr = uApplyHdrGain != 0 ? texture(uSdrBase, vTexCoord).rgb : source.rgb;
                if (uNativeGrid != 0) {
                    // A 1x rotated crop is an exact pixel copy, with no bilinear filtering.
                    ivec2 p = clamp(ivec2(vTexCoord * vec2(textureSize(uTexture, 0))),
                        ivec2(0), textureSize(uTexture, 0) - ivec2(1));
                    source = texelFetch(uTexture, p, 0);
                    sdr = uApplyHdrGain != 0 ? texelFetch(uSdrBase, p, 0).rgb : source.rgb;
                }
                float hdrGain = source.r;
                if (uResample != 0) {
                    sdr = sampleLanczosRgb(vTexCoord * vec2(textureSize(uTexture, 0)) - vec2(0.5));
                    sdr = clamp(sdr, 0.0, 1.0);
                    source = vec4(sdr, 1.0);
                }
                if (uApplyHdrGain != 0) {
                    // Use exactly the same reconstructed SDR as the display branch. The smooth
                    // HDR ratio stays bilinear; sharpening/Lanczos must not ring that gain field.
                    source = vec4(srgbToLinear(sdr) * hdrGain, 1.0);
                }
                fragColor = source;
            }
        """.trimIndent()
    }
}
