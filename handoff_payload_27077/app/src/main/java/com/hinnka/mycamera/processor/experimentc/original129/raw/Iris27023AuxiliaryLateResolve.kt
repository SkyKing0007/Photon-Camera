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
        vec2 fallbackPair=texelFetch(uClipFallback27032,p,0).rg;
        float fallback=fallbackPair.r;
        ivec2 size=textureSize(uClipFallback27032,0);
        for(int d=1;d<=6 && fallback<1.;d++){
            float w=1.-smoothstep(0.,7.,float(d));
            float nearFallback=max(texelFetch(uClipFallback27032,clamp(p+ivec2(0,d),ivec2(0),size-1),0).r,
                texelFetch(uClipFallback27032,clamp(p-ivec2(0,d),ivec2(0),size-1),0).r);
            fallback=max(fallback,w*nearFallback);
        }
        vec3 v=clamp(blended,0.,1.);
        // Keep both recovery and unresolved clipping in the capture-private word.
        // Unrecovered pixels retain the exact legacy nonnegative half-float fallback.
        // Recovered pixels carry a marker, 7-bit accepted alpha and 8-bit residual
        // fallback. Quantize fallback conservatively upward; retain the local veto.
        uint evidence=packHalf2x16(vec2(fallback,0.0))&65535u;
        if(accepted27034){
            float accepted=clamp(h.a,0.,1.);
            // Preserve the local veto and the attenuated neighborhood risk, for
            // chroma confidence only. It must never select another luminance curve.
            float residual=max(fallbackPair.g,fallback*(1.-accepted));
            uint qa=uint(clamp(ceil(accepted*127.0),1.0,127.0));
            uint qf=uint(clamp(ceil(residual*255.0),0.0,255.0));
            evidence=32768u|(qa<<8)|qf;
        }
        uint rg=packHalf2x16(v.rg),b=packHalf2x16(vec2(v.b,0.0));
        oColor=uvec4(rg&65535u,rg>>16,b&65535u,evidence);}
    """.trimIndent()
    val encodeUnified27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalFiltered,uShortLayer,uClipFallback27032;
        uniform float uNormalizationScale;uniform int uRedSite27040;
        layout(location=0) out uvec4 oColor;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(uShortLayer,0);
            vec4 e=texelFetch(uShortLayer,clamp(p+ivec2(uRedSite27040&1,uRedSite27040>>1),ivec2(0),sz-1),0);
            float accepted=clamp(e.g,0.,1.);float residual=smoothstep(.95,.98,e.b)*(1.-accepted);
            uint evidence=packHalf2x16(vec2(residual,0.))&65535u;
            if(accepted>0.)evidence=32768u|(uint(clamp(ceil(accepted*127.),1.,127.))<<8)|uint(clamp(ceil(residual*255.),0.,255.));
            // 0x4000..0x407e: fully clipped NORMAL with unresolved display
            // coverage. Low seven bits carry only measured SHORT ownership.
            // 0x4000 remains the exact legacy fully unresolved marker.
            if(e.a>=1. && accepted<1.)evidence=16384u|uint(clamp(floor(accepted*127.),0.,126.));
            vec3 v=clamp(texelFetch(uNormalFiltered,p,0).rgb*uNormalizationScale,0.,1.);
            uint rg=packHalf2x16(v.rg),b=packHalf2x16(vec2(v.b,0.));
            oColor=uvec4(rg&65535u,rg>>16,b&65535u,evidence);
        }
    """.trimIndent()
    fun render(quad: RawFullscreenQuad, normal: Int, shortLayer: Int, clipFallback27032: Int, target: Int, width: Int, height: Int, scale: Float, unified27040: Boolean = false, redSite27040: Int = 0) {
        require(clipFallback27032 != 0 && clipFallback27032 != target && normal != 0 && shortLayer != 0 && target != 0 && normal != target && shortLayer != target && scale.isFinite() && scale > 0f && scale < 1f)
        val program=quad.createProgram(if(unified27040)encodeUnified27040 else shader,"27023 auxiliary carrier")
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
            if(unified27040) GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uRedSite27040"),redSite27040)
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
