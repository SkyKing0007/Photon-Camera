#!/usr/bin/env python3
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
# Build actual matrix functions from the protected donor and actual new host class using typed Android API stubs.
s=(P/'DngSdkColorSpec.kt').read_text();start=s.index('    fun multiplyMatrix3x3(');end=s.index('    private fun prepareProfile(',start)
with tempfile.TemporaryDirectory() as td:
 t=Path(td)
 (t/'Matrix.kt').write_text('package com.hinnka.mycamera.processor.experimentc.original129.raw\nimport kotlin.math.abs\nobject DngSdkColorSpec {\n'+s[start:end]+'}\n')
 (t/'GLES.kt').write_text("""package android.opengl
object GLES30 {
 const val GL_FRAMEBUFFER=1; const val GL_TEXTURE0=2; const val GL_TEXTURE_2D=3; const val GL_BLEND=4; const val GL_SCISSOR_TEST=5; const val GL_DEPTH_TEST=6; const val GL_NO_ERROR=0
 fun glUseProgram(p:Int){}; fun glUniformMatrix3fv(l:Int,c:Int,t:Boolean,m:FloatArray,o:Int){}; fun glUniform1i(l:Int,v:Int){}; fun glGetUniformLocation(p:Int,n:String)=0
 fun glDisable(c:Int){}; fun glBindFramebuffer(t:Int,f:Int){}; fun glViewport(x:Int,y:Int,w:Int,h:Int){}; fun glActiveTexture(t:Int){}; fun glBindTexture(t:Int,n:Int){}; fun glGetError()=0; fun glDeleteProgram(p:Int){}
}
object GLES31 {const val GL_SHADER_IMAGE_ACCESS_BARRIER_BIT=1;const val GL_TEXTURE_FETCH_BARRIER_BIT=2;const val GL_FRAMEBUFFER_BARRIER_BIT=4;fun glMemoryBarrier(b:Int){}}
""")
 (t/'Host.kt').write_text("""package com.hinnka.mycamera.processor.experimentc.original129.raw
class RawFullscreenQuad { fun createProgram(s:String,n:String)=1;fun draw(p:Int){} }
object MgcGlesSurfaces {fun framebuffer(s:String,vararg t:Int)=1;fun deleteFramebuffers(vararg t:Int){} }
fun main(){
 val m=floatArrayOf(2.1354272f,-.02289757f,.39714703f,-.044594362f,1.0738722f,-.10221676f,-.12581718f,-.5473115f,2.8499625f)
 val i=checkNotNull(DngSdkColorSpec.invertMatrix3x3(m));val z=DngSdkColorSpec.multiplyMatrix3x3(m,i)
 check(z.indices.all{kotlin.math.abs(z[it]-(if(it%4==0)1f else 0f))<1e-5f})
 Iris27018ChromaCleanup.render(RawFullscreenQuad(),1,2,1,32,32,m)
 Iris27018ChromaCleanup.render(RawFullscreenQuad(),1,2,3,32,32,m)
 check(runCatching{Iris27018ChromaCleanup.render(RawFullscreenQuad(),1,1,3,32,32,m)}.isFailure)
 check(runCatching{Iris27018ChromaCleanup.render(RawFullscreenQuad(),1,2,3,32,32,FloatArray(9))}.isFailure)
 println("PASS actual Kotlin chroma host, real matrix/inverse, owned texture reuse and disjoint pass guards (typed GLES stubs, not Android)")
}
""")
 subprocess.run(['kotlinc','-nowarn',str(t/'Matrix.kt'),str(t/'GLES.kt'),str(t/'Host.kt'),str(P/'Iris27018ChromaCleanup.kt'),'-include-runtime','-d',str(t/'test.jar')],check=True);subprocess.run(['java','-jar',str(t/'test.jar')],check=True)
