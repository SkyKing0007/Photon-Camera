package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.graphics.Rect
import android.opengl.GLES30
import android.opengl.GLES31
import com.hinnka.mycamera.processor.experimentc.original129.processor.GlesComputeWorkGroup

/** Approved replay's log-gain cap in the spatial map domain, not RGB filtering. */
internal class Iris27064SpatialPgtmGuard {
    private val guide = RawGlesTexture()
    private val corrected = RawGlesTexture()
    private val transfer = RawFloatTextureTransfer()
    private var guideProgram = 0
    private var guardProgram = 0
    fun correct(source: Int, bounds: Rect, gain: Int, w: Int, h: Int): FloatArray? {
        if (source == 0 || gain == 0 || bounds.isEmpty || w <= 0 || h <= 0) return null
        if (guideProgram == 0) guideProgram = RawGlesProgram.compileCompute(GUIDE_SHADER,"27064 PGTM profile guide")
        if (guardProgram == 0) guardProgram = RawGlesProgram.compileCompute(GUARD_SHADER,"27064 PGTM spatial cap")
        if (guideProgram == 0 || guardProgram == 0 || !guide.ensure(w,h,GLES30.GL_R32F) ||
            !corrected.ensure(w,h,GLES30.GL_RGBA32F)) return null
        GLES31.glUseProgram(guideProgram)
        bind(guideProgram,"uProfile",0,source)
        GLES31.glUniform4i(uniform(guideProgram,"uBounds"),bounds.left,bounds.top,bounds.right,bounds.bottom)
        GLES31.glUniform2i(uniform(guideProgram,"uSize"),w,h)
        dispatch27064(guide.id,GLES30.GL_R32F,w,h)
        GLES31.glUseProgram(guardProgram)
        bind(guardProgram,"uGuide",0,guide.id);bind(guardProgram,"uGain",1,gain)
        GLES31.glUniform2i(uniform(guardProgram,"uSize"),w,h)
        dispatch27064(corrected.id,GLES30.GL_RGBA32F,w,h)
        if (!checkGl("27064 PGTM spatial cap")) return null
        var result: FloatArray? = null
        transfer.read(corrected.id,w,h,label="27064 SDR PGTM",writable=false) { bytes ->
            val f = bytes.asFloatBuffer()
            if (f[3] == 1f) result = FloatArray(w*h) { f[it*4] }
        }
        return result
    }
    private fun dispatch27064(t:Int,format:Int,w:Int,h:Int) {
        GLES31.glBindImageTexture(0,t,0,false,0,GLES31.GL_WRITE_ONLY,format)
        GLES31.glDispatchCompute(GlesComputeWorkGroup.imageGroupCount(w),GlesComputeWorkGroup.imageGroupCount(h),1)
        GLES31.glMemoryBarrier(GLES31.GL_TEXTURE_FETCH_BARRIER_BIT or GLES31.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT or GLES31.GL_FRAMEBUFFER_BARRIER_BIT)
        GLES31.glBindImageTexture(0,0,0,false,0,GLES31.GL_WRITE_ONLY,format)
    }
    fun release() {
        transfer.release();guide.release();corrected.release()
        if(guideProgram!=0)GLES31.glDeleteProgram(guideProgram)
        if(guardProgram!=0)GLES31.glDeleteProgram(guardProgram)
        guideProgram=0;guardProgram=0
    }
    companion object {
        val GUIDE_SHADER = """
            #version 310 es
            precision highp float;precision highp int;
            layout(local_size_x=8,local_size_y=8) in;
            layout(r32f,binding=0) writeonly uniform highp image2D uOut;
            uniform highp sampler2D uProfile;
            uniform ivec4 uBounds;uniform ivec2 uSize;
            void main(){
                ivec2 p=ivec2(gl_GlobalInvocationID.xy);if(any(greaterThanEqual(p,uSize)))return;
                ivec2 extent=uBounds.zw-uBounds.xy;
                ivec2 a=uBounds.xy+(p*extent)/uSize;
                ivec2 b=min(uBounds.zw,max(a+1,uBounds.xy+((p+1)*extent)/uSize));
                vec3 sum=vec3(0.);for(int y=a.y;y<b.y;y++)for(int x=a.x;x<b.x;x++)sum+=texelFetch(uProfile,ivec2(x,y),0).rgb;
                float y=dot(sum/float((b.x-a.x)*(b.y-a.y)),vec3(.2880402,.7118741,.0000857));
                imageStore(uOut,p,vec4(log2(max(y,1e-6)),0.,0.,1.));
            }
        """.trimIndent()
        val GUARD_SHADER = """
            #version 310 es
            precision highp float;precision highp int;
            layout(local_size_x=8,local_size_y=8) in;
            layout(rgba32f,binding=0) writeonly uniform highp image2D uOut;
            uniform highp sampler2D uGuide,uGain;uniform ivec2 uSize;
            bool inside(ivec2 p){return all(greaterThanEqual(p,ivec2(0)))&&all(lessThan(p,uSize));}
            float l(ivec2 p){return texelFetch(uGuide,p,0).r;}
            float g(ivec2 p){return log2(max(texelFetch(uGain,p,0).r,1e-20));}
            void main(){
                ivec2 p=ivec2(gl_GlobalInvocationID.xy);if(!inside(p))return;
                vec4 original=texelFetch(uGain,p,0);float L=l(p),G=g(p),C=G;
                const ivec2 dirs[4]=ivec2[4](ivec2(1,0),ivec2(0,1),ivec2(1,1),ivec2(-1,1));
                for(int i=0;i<4;i++)for(int r=1;r<=8;r++){
                    ivec2 b=p+dirs[i]*r,c=p-dirs[i]*r;if(!inside(b)||!inside(c))continue;
                    float d=min(l(b)-L,l(c)-L);float t=smoothstep(.5,1.5,d);
                    float anchor=max(0.,max(g(b),g(c)));C=min(C,G-t*max(G-anchor,0.));
                }
                for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++){
                    int r2=x*x+y*y;if(r2==0||r2>16)continue;ivec2 b=p+ivec2(x,y);if(!inside(b))continue;
                    float t=smoothstep(.75,2.,l(b)-L);float s=exp(-.5*float(r2)/9.);
                    C=min(C,G-t*s*max(G-max(g(b),0.),0.));
                }
                float result=min(original.r,exp2(C));imageStore(uOut,p,vec4(result,original.gba));
            }
        """.trimIndent()
    }
}
