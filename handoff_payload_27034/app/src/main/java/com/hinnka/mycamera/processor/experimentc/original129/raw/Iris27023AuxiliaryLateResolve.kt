package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.opengl.GLES30
import android.opengl.GLES31

/** C Photo-only experimental capture-private RGB carrier; not a persistent DNG representation. */
internal object Iris27023AuxiliaryLateResolve {
    val shader = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalFiltered; uniform sampler2D uShortLayer;
        uniform sampler2D uClipFallback27032;
        uniform float uNormalizationScale; layout(location=0) out uvec4 oColor;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);
        vec3 n=texelFetch(uNormalFiltered,p,0).rgb;
        vec4 h=texelFetch(uShortLayer,p,0);
        vec3 normal=n*uNormalizationScale;
        // Do not evaluate rejected RGB; even NaN*0 could poison a normal fallback.
        vec3 blended=normal;
        bool accepted27034=h.a>0.001 && !any(isnan(h)) && !any(isinf(h));
        if(accepted27034)blended=mix(normal,h.rgb,clamp(h.a,0.,1.));
        // Alpha is capture-private provenance, not image opacity. The linear RGB
        // decode restores opaque alpha; only the final scene carrier reads this field.
        float fallback=texelFetch(uClipFallback27032,p,0).r;
        ivec2 size=textureSize(uClipFallback27032,0);
        for(int d=1;d<=6 && fallback<1.;d++){
            float w=1.-smoothstep(0.,7.,float(d));
            float nearFallback=max(texelFetch(uClipFallback27032,clamp(p+ivec2(0,d),ivec2(0),size-1),0).r,
                texelFetch(uClipFallback27032,clamp(p-ivec2(0,d),ivec2(0),size-1),0).r);
            fallback=max(fallback,w*nearFallback);
        }
        vec4 v=clamp(vec4(blended,fallback),0.,1.);
        // Preserve every positive fallback half-bit exactly. Negative values are
        // reserved for independently accepted SHORT; no ordinary RGB reader uses alpha.
        if(fallback==0.0 && accepted27034)v.a=-clamp(h.a,0.,1.);
        uint rg=packHalf2x16(v.rg),ba=packHalf2x16(v.ba);
        oColor=uvec4(rg&65535u,rg>>16,ba&65535u,ba>>16);}
    """.trimIndent()
    fun render(quad: RawFullscreenQuad, normal: Int, shortLayer: Int, clipFallback27032: Int, target: Int, width: Int, height: Int, scale: Float) {
        require(clipFallback27032 != 0 && clipFallback27032 != target && normal != 0 && shortLayer != 0 && target != 0 && normal != target && shortLayer != target && scale.isFinite() && scale > 0f && scale < 1f)
        val program=quad.createProgram(shader,"27023 auxiliary late resolve")
        check(program!=0)
        var framebuffer=0
        try {
            GLES31.glMemoryBarrier(GLES31.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT or GLES31.GL_FRAMEBUFFER_BARRIER_BIT or GLES31.GL_TEXTURE_FETCH_BARRIER_BIT)
            framebuffer=MgcGlesSurfaces.framebuffer("27023 late resolve",target)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,framebuffer)
            GLES30.glViewport(0,0,width,height)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            GLES30.glUseProgram(program)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,normal)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uNormalFiltered"),0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,shortLayer)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uShortLayer"),1)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,clipFallback27032)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uClipFallback27032"),2)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uNormalizationScale"),scale)
            quad.draw(program)
            GLES31.glMemoryBarrier(GLES31.GL_FRAMEBUFFER_BARRIER_BIT or GLES31.GL_TEXTURE_FETCH_BARRIER_BIT or GLES31.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT)
            val error=GLES30.glGetError()
            check(error==GLES30.GL_NO_ERROR) { "27023 late resolve failed 0x${error.toString(16)}" }
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE2);GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1);GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
            GLES30.glUseProgram(0)
            MgcGlesSurfaces.deleteFramebuffers(framebuffer)
            GLES30.glDeleteProgram(program)
        }
    }
}
