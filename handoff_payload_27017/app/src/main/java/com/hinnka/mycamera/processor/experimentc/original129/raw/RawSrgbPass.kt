package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.opengl.GLES30
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog

/** Encodes a linear RGB texture to sRGB. */
internal class RawSrgbPass(
    private val quad: RawFullscreenQuad,
) {
    data class Input(
        val textureId: Int,
        val targetFramebufferId: Int,
        val targetTextureId: Int,
        val width: Int,
        val height: Int,
        val naturalHighlight27009: Boolean = false,
    )

    data class Output(val textureId: Int, val width: Int, val height: Int)

    private var program = 0

    fun render(input: Input): Output? {
        val activeProgram = getOrCreateProgram()
        if (activeProgram == 0) {
            PLog.e(TAG, "Unable to create RAW sRGB program")
            return null
        }
        GLES30.glUseProgram(activeProgram)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, input.targetFramebufferId)
        GLES30.glViewport(0, 0, input.width, input.height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, input.textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uInputTexture"), 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(activeProgram, "uNaturalHighlight27009"),
            if (input.naturalHighlight27009) 1 else 0)
        quad.bindIdentityTextureMatrix(activeProgram)
        quad.draw(activeProgram)
        RawGlesProgram.logErrors("RawSrgbPass.render")
        return Output(input.targetTextureId, input.width, input.height)
    }

    fun release() {
        if (program != 0) {
            GLES30.glDeleteProgram(program)
            program = 0
        }
    }

    private fun getOrCreateProgram(): Int {
        if (program == 0) program = quad.createProgram(FRAGMENT_SHADER, "rawSrgb")
        return program
    }

    companion object {
        private const val TAG = "RawSrgbPass"

        val FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;
            precision highp sampler2D;

            in vec2 vTexCoord;
            out vec4 fragColor;

            uniform sampler2D uInputTexture;
            uniform int uNaturalHighlight27009;

            // Pointwise gamut compression before the SDR clamp. Keep the luminance
            // axis and RGB chroma direction rather than clipping channels independently.
            vec3 naturalHighlight27009(vec3 color) {
                const vec3 weights = vec3(0.2126, 0.7152, 0.0722);
                float y = dot(color, weights);
                if (y <= 0.0) return vec3(0.0);
                float yp = y;
                // 27017: the Adobe shoulder has already mapped scene highlights.
                // Do not compress them a second time toward an asymptotic grey.
                // Match unit slope at the knee and smoothly join real SDR white.
                if (y >= 1.0) return vec3(1.0);
                if (y > 0.90) {
                    float t = (y - 0.90) / 0.10;
                    yp = 0.90 + 0.10 * (t + t*t*(1.0-t));
                }
                vec3 delta = (color - vec3(y)) * (yp / y);
                delta *= 1.0 - smoothstep(0.86, 1.0, y);
                float upper = max(max(delta.r, delta.g), delta.b);
                float lower = -min(min(delta.r, delta.g), delta.b);
                float extent = max(upper / max(1.0 - yp, 0.000001), lower / max(yp, 0.000001));
                float knee = mix(0.985, 0.94, smoothstep(0.08, 0.35, yp));
                if (extent > knee) {
                    float width = 1.0 - knee;
                    float over = extent - knee;
                    float compressed = knee + width * over / (width + over);
                    delta *= compressed / extent;
                }
                return vec3(yp) + delta;
            }

            vec3 linearToSrgb(vec3 color) {
                vec3 clampedColor = max(color, vec3(0.0));
                vec3 low = clampedColor * 12.92;
                vec3 high = 1.055 * pow(clampedColor, vec3(1.0 / 2.4)) - 0.055;
                bvec3 useHigh = greaterThan(clampedColor, vec3(0.0031308));
                return vec3(
                    useHigh.r ? high.r : low.r,
                    useHigh.g ? high.g : low.g,
                    useHigh.b ? high.b : low.b
                );
            }

            void main() {
                vec3 color = texture(uInputTexture, vTexCoord).rgb;
                if (uNaturalHighlight27009 != 0) color = naturalHighlight27009(color);
                // Retain the former UNORM target's SDR range without its 8-bit quantization.
                fragColor = vec4(clamp(linearToSrgb(color), 0.0, 1.0), 1.0);
            }
        """.trimIndent()
    }
}
