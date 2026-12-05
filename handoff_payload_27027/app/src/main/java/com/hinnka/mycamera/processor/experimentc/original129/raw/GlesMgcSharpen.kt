package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.opengl.GLES30
import com.hinnka.mycamera.processor.experimentc.original129.processor.Iris27027SharpenSupport
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs [GlesMgcSharpenShaders] (MGC V24 SharpenTo16Bit) from an encoded RGBA16F texture into an
 * RGBA16F target, entirely on the GPU. Scratch planes are kept across frames of equal size.
 */
internal class GlesMgcSharpen {
    private val quad = RawFullscreenQuad()
    private var lumaProgram = 0
    private var level1Program = 0
    private var level2Program = 0
    private var outputProgram = 0
    private var width = 0
    private var height = 0
    private var lumaTexture = 0
    private var level1Texture = 0
    private var level2Texture = 0
    private var lumaFramebuffer = 0
    private var level1Framebuffer = 0
    private var level2Framebuffer = 0
    private var outputFramebuffer = 0

    fun render(source: Int, target: Int, width: Int, height: Int, curves: FloatArray, attenuation: Float,
               support27027: Iris27027SharpenSupport? = null) {
        require(width > 0 && height > 0 && source != 0 && target != 0)
        require(attenuation.isFinite() && attenuation >= 0f)
        val uniforms = KernelUniforms(curves, attenuation, support27027)
        ensurePrograms()
        ensurePlanes(width, height)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, outputFramebuffer)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, target, 0)
        check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            "MGC sharpen target framebuffer is incomplete"
        }
        val level1Padding = GlesMgcSharpenShaders.LEVEL1_PADDING
        val level2Padding = GlesMgcSharpenShaders.LEVEL2_PADDING

        begin(lumaProgram, lumaFramebuffer, width, height)
        bindTexture(lumaProgram, "uSource", 0, source)
        quad.draw(lumaProgram)

        begin(level1Program, level1Framebuffer, width + 2 * level1Padding, height + 2 * level1Padding)
        bindTexture(level1Program, "uLuma", 0, lumaTexture)
        GLES30.glUniform2i(GLES30.glGetUniformLocation(level1Program, "uImageMax"), width - 1, height - 1)
        quad.draw(level1Program)

        begin(level2Program, level2Framebuffer, width + 2 * level2Padding, height + 2 * level2Padding)
        bindTexture(level2Program, "uLevel1", 0, level1Texture)
        quad.draw(level2Program)

        val program = outputProgram
        begin(program, outputFramebuffer, width, height)
        bindTexture(program, "uSource", 0, source)
        bindTexture(program, "uLuma", 1, lumaTexture)
        bindTexture(program, "uLevel1", 2, level1Texture)
        bindTexture(program, "uLevel2", 3, level2Texture)
        GLES30.glUniform2i(GLES30.glGetUniformLocation(program, "uImageMax"), width - 1, height - 1)
        uniforms.bind(program)
        uniforms.drawWithSupport27027(program, width, height, lumaTexture) { quad.draw(program) }

        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, 0, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        for (unit in 3 downTo 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        }
        val error = GLES30.glGetError()
        check(error == GLES30.GL_NO_ERROR) { "MGC sharpen GLES passes failed: 0x${Integer.toHexString(error)}" }
    }

    private fun begin(program: Int, framebuffer: Int, viewportWidth: Int, viewportHeight: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES30.glUseProgram(program)
        quad.bindIdentityTextureMatrix(program)
    }

    private fun bindTexture(program: Int, name: String, unit: Int, texture: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, name), unit)
    }

    private fun ensurePrograms() {
        if (outputProgram != 0) return
        try {
            lumaProgram = link(GlesMgcSharpenShaders.lumaShader, "MgcSharpenLuma")
            level1Program = link(GlesMgcSharpenShaders.level1Shader, "MgcSharpenLevel1")
            level2Program = link(GlesMgcSharpenShaders.level2Shader, "MgcSharpenLevel2")
            outputProgram = link(GlesMgcSharpenShaders.outputShader, "MgcSharpenOutput")
        } catch (error: Throwable) {
            releasePrograms()
            throw error
        }
    }

    private fun link(source: String, name: String): Int =
        quad.createProgram(source, name).also { check(it != 0) { "Failed to link $name" } }

    private fun ensurePlanes(width: Int, height: Int) {
        if (width == this.width && height == this.height && lumaTexture != 0) return
        releaseBuffers()
        try {
            val level1Padding = 2 * GlesMgcSharpenShaders.LEVEL1_PADDING
            val level2Padding = 2 * GlesMgcSharpenShaders.LEVEL2_PADDING
            lumaTexture = MgcGlesSurfaces.texture(GLES30.GL_R32F, width, height, "MGC sharpen luma")
            level1Texture = MgcGlesSurfaces.texture(GLES30.GL_R32F, width + level1Padding,
                height + level1Padding, "MGC sharpen level1")
            level2Texture = MgcGlesSurfaces.texture(GLES30.GL_R32F, width + level2Padding,
                height + level2Padding, "MGC sharpen level2")
            lumaFramebuffer = MgcGlesSurfaces.framebuffer("MGC sharpen luma", lumaTexture)
            level1Framebuffer = MgcGlesSurfaces.framebuffer("MGC sharpen level1", level1Texture)
            level2Framebuffer = MgcGlesSurfaces.framebuffer("MGC sharpen level2", level2Texture)
            outputFramebuffer = IntArray(1).also { GLES30.glGenFramebuffers(1, it, 0) }[0]
            this.width = width
            this.height = height
        } catch (error: Throwable) {
            releaseBuffers()
            throw error
        }
    }

    fun releaseBuffers() {
        MgcGlesSurfaces.deleteFramebuffers(lumaFramebuffer, level1Framebuffer, level2Framebuffer, outputFramebuffer)
        MgcGlesSurfaces.deleteTextures(lumaTexture, level1Texture, level2Texture)
        lumaFramebuffer = 0; level1Framebuffer = 0; level2Framebuffer = 0; outputFramebuffer = 0
        lumaTexture = 0; level1Texture = 0; level2Texture = 0
        width = 0; height = 0
    }

    private fun releasePrograms() {
        for (program in intArrayOf(lumaProgram, level1Program, level2Program, outputProgram)) {
            if (program != 0) GLES30.glDeleteProgram(program)
        }
        lumaProgram = 0; level1Program = 0; level2Program = 0; outputProgram = 0
    }

    fun release() {
        releaseBuffers()
        releasePrograms()
    }

    /**
     * The band curves and overshoot scales of the kernel. Curves use [MgcSharpenCurveBuilder]'s
     * [point, frequency, coordinate] layout on the encoded [0, 1] scale: per band five strictly
     * increasing knots and their responses. Each of the four segments becomes its start knot,
     * the response there and its slope.
     */
    class KernelUniforms(curves: FloatArray, attenuation: Float,
                         private val support27027: Iris27027SharpenSupport? = null) {
        private val knots = FloatArray(12)
        private val values = FloatArray(12)
        private val slopes = FloatArray(12)
        private val lowerScale = 1f - attenuation
        private val upperScale = 1f + attenuation

        private val photo27015 = curves.size == 84
        private val response27015 = FloatArray(18 * 4)
        private val slopes27015 = FloatArray(17 * 3)
        init {
            require(curves.size == 30 || photo27015)
            val legacyOffset = if (photo27015) 54 else 0
            if (photo27015) {
                val x = MgcSharpenCurveBuilder.contrastKnots27015
                for (i in x.indices) {
                    response27015[4 * i] = x[i]
                    for (band in 0..2) {
                        val delta = curves[3 * i + band]
                        require(delta.isFinite() && x[i] + delta >= 0f)
                        response27015[4 * i + band + 1] = delta
                        if (i < x.lastIndex) slopes27015[3 * i + band] =
                            (curves[3 * (i + 1) + band] - delta) / (x[i + 1] - x[i])
                    }
                }
            }
            for (band in 0..2) {
                for (k in 0..3) {
                    val x0 = curves[legacyOffset + 5 * band + k]
                    val x1 = curves[legacyOffset + 5 * band + k + 1]
                    val y0 = curves[legacyOffset + 15 + 5 * band + k]
                    val y1 = curves[legacyOffset + 15 + 5 * band + k + 1]
                    require(x1 > x0) { "Sharpen knots must increase: band=$band segment=$k" }
                    knots[band * 4 + k] = x0
                    values[band * 4 + k] = y0
                    slopes[band * 4 + k] = (y1 - y0) / (x1 - x0)
                }
            }
        }

        /** Use a tiny existing-readback map, no additional full-resolution pass or readback. */
        fun drawWithSupport27027(program: Int, width: Int, height: Int, fallback: Int, draw: () -> Unit) {
            val support = support27027?.takeIf { photo27015 && it.sourceWidth == width && it.sourceHeight == height }
            var texture = 0
            var enabled = false
            GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
            try {
                if (support != null) {
                    // An optional confidence map must not convert a valid capture into a failure.
                    // Preserve prior GL errors and context-loss failures; only recover this allocation.
                    val priorError = GLES30.glGetError()
                    check(priorError == GLES30.GL_NO_ERROR) { "27027 preceding GLES error: 0x${Integer.toHexString(priorError)}" }
                    try {
                        texture = MgcGlesSurfaces.texture(GLES30.GL_R32F, support.width, support.height, "27027 sharpening support")
                        val values = support.values()
                        val buffer = ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES)
                            .order(ByteOrder.nativeOrder()).asFloatBuffer()
                        buffer.put(values).position(0)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, support.width, support.height,
                            GLES30.GL_RED, GLES30.GL_FLOAT, buffer)
                        val uploadError = GLES30.glGetError()
                        check(uploadError != 0x0507) { "27027 sharpening support context lost" }
                        enabled = uploadError == GLES30.GL_NO_ERROR
                    } catch (error: IllegalStateException) {
                        if (error.message?.contains("27027 sharpening support texture") != true ||
                            error.message?.endsWith("0x507") == true) throw error
                    }
                }
                if (!enabled) GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallback)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uAdaptive27027"), if (enabled) 1 else 0)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uSupport27027"), 4)
                GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uNativeSize27027"), width.toFloat(), height.toFloat())
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                draw()
            } finally {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                MgcGlesSurfaces.deleteTextures(texture)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            }
        }

        /** Sets the [GlesMgcSharpenShaders.kernel] uniforms of the current [program]. */
        fun bind(program: Int) {
            fun location(name: String) = GLES30.glGetUniformLocation(program, name)
            GLES30.glUniform1fv(location("uKnots"), knots.size, knots, 0)
            GLES30.glUniform1fv(location("uValues"), values.size, values, 0)
            GLES30.glUniform1fv(location("uSlopes"), slopes.size, slopes, 0)
            GLES30.glUniform1i(location("uPhotoContrast27015"), if (photo27015) 1 else 0)
            if (photo27015) {
                GLES30.glUniform4fv(location("uSharpenResponse"), 18, response27015, 0)
                GLES30.glUniform3fv(location("uSharpenSlope"), 17, slopes27015, 0)
            }
            GLES30.glUniform1f(location("uLowerScale"), lowerScale)
            GLES30.glUniform1f(location("uUpperScale"), upperScale)
        }
    }
}
