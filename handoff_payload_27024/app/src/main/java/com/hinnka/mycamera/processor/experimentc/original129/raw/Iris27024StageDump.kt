package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import android.net.Uri
import android.opengl.EGL14
import android.opengl.GLES30
import com.hinnka.mycamera.processor.experimentc.original129.utils.DngCaptureDiagnostics
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager
import com.particlesdevs.photoncamera.util.SimpleStorageHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Opt-in exact native-resolution intermediate RGB, no gamma/tone/8-bit conversion.
 * Bounded stripes, capture-private stream, no storage or GPU work when disabled.
 * Diagnostic IO/unsupported read format cannot change the saved photograph. */
internal class Iris27024StageDump private constructor(
    private val context: Context, private val uri: Uri, private val path: String,
    private val stream: ZipOutputStream, private val width: Int, private val height: Int,
) {
    private var failed=false
    private var closed=false
    private var stages=0

    fun capture(name: String, texture: Int) {
        if(failed||closed)return
        val gl=GLES30.GL_READ_FRAMEBUFFER
        val stateNames=intArrayOf(GLES30.GL_READ_FRAMEBUFFER_BINDING,GLES30.GL_PIXEL_PACK_BUFFER_BINDING,
            GLES30.GL_PACK_ALIGNMENT,GLES30.GL_PACK_ROW_LENGTH,GLES30.GL_PACK_SKIP_PIXELS,GLES30.GL_PACK_SKIP_ROWS)
        val state=IntArray(stateNames.size)
        val fbo=IntArray(1)
        for(i in stateNames.indices)GLES30.glGetIntegerv(stateNames[i],state,i)
        try{
            require(texture!=0)
            GLES30.glGenFramebuffers(1,fbo,0);check(fbo[0]!=0)
            GLES30.glBindFramebuffer(gl,fbo[0])
            GLES30.glFramebufferTexture2D(gl,GLES30.GL_COLOR_ATTACHMENT0,GLES30.GL_TEXTURE_2D,texture,0)
            GLES30.glReadBuffer(GLES30.GL_COLOR_ATTACHMENT0)
            check(GLES30.glCheckFramebufferStatus(gl)==GLES30.GL_FRAMEBUFFER_COMPLETE)
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER,0)
            GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT,1)
            GLES30.glPixelStorei(GLES30.GL_PACK_ROW_LENGTH,0)
            GLES30.glPixelStorei(GLES30.GL_PACK_SKIP_PIXELS,0)
            GLES30.glPixelStorei(GLES30.GL_PACK_SKIP_ROWS,0)
            val rows=minOf(32,height)
            val bytes=ByteBuffer.allocateDirect(width*rows*8).order(ByteOrder.nativeOrder())
            val out=ByteArray(bytes.capacity())
            stream.putNextEntry(ZipEntry("$name.rgba16f"))
            for(y in 0 until height step rows){
                val count=minOf(rows,height-y);val n=width*count*8
                bytes.clear()
                GLES30.glReadPixels(0,y,width,count,GLES30.GL_RGBA,GLES30.GL_HALF_FLOAT,bytes)
                val error=GLES30.glGetError();check(error==GLES30.GL_NO_ERROR){"read error 0x${error.toString(16)}"}
                bytes.position(0);bytes.get(out,0,n);stream.write(out,0,n)
            }
            stream.closeEntry();stages++
        }catch(e:Exception){
            if(e.message?.contains("0x507")==true||EGL14.eglGetCurrentContext()==EGL14.EGL_NO_CONTEXT)throw e
            failed=true;PLog.w("Iris27024Dump","Diagnostic read/write skipped: ${e.message}")
            repeat(8){ val error=GLES30.glGetError(); if(error==0x507)throw IllegalStateException("diagnostic GL context lost 0x507") }
        }finally{
            GLES30.glBindFramebuffer(gl,state[0]);GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER,state[1])
            for(i in 2 until state.size)GLES30.glPixelStorei(stateNames[i],state[i])
            if(fbo[0]!=0)GLES30.glDeleteFramebuffers(1,fbo,0)
        }
    }
    fun finish(photoCompleted:Boolean){
        if(closed)return
        closed=true
        try{
            if(!failed&&photoCompleted&&stages>0){
                stream.putNextEntry(ZipEntry("layout.txt"))
                stream.write(("width=$width\nheight=$height\nformat=IEEE754 binary16 RGBA, byteOrder=${ByteOrder.nativeOrder()}\n"+
                    "rowOrder=GL bottom to top\ncolorDomain=unencoded linear camera RGB, reference exposure\n"+
                    "stages=01_resolved,02_denoised,03_chroma_cleanup\nactualStages=$stages\n").toByteArray(Charsets.UTF_8))
                stream.closeEntry()
            }
            stream.close()
            if(!failed&&photoCompleted&&stages>0)DngCaptureDiagnostics.put("27024.intermediateDump",path)
            else failed=true
        }catch(e:Exception){failed=true;PLog.w("Iris27024Dump","Diagnostic close skipped: ${e.message}")}
        if(failed)runCatching{context.contentResolver.delete(uri,null,null)}
    }
    companion object {
        const val KEY="pref_iris_27024_intermediate_dump"
        fun open(context:Context,width:Int,height:Int):Iris27024StageDump? {
            val app=context.applicationContext as? PhotonCamera ?: return null
            val enabled=runCatching{app.settingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)}.getOrDefault(false)
            if(!enabled)return null
            if(width<=0||height<=0||width.toLong()*height>16_000_000L)return null
            val path="diagnostics/27024-${System.currentTimeMillis()}-${UUID.randomUUID()}.zip"
            var uri:Uri?=null
            return try{
                val target=checkNotNull(SimpleStorageHelper.getOrCreateIrisFileUri(context,path,"application/zip",false))
                uri=target
                val stream=ZipOutputStream(checkNotNull(context.contentResolver.openOutputStream(target,"w")))
                stream.setLevel(Deflater.BEST_SPEED)
                Iris27024StageDump(context,target,path,stream,width,height)
            }catch(e:Exception){
                uri?.let{runCatching{context.contentResolver.delete(it,null,null)}}
                PLog.w("Iris27024Dump","Diagnostic storage unavailable: ${e.message}");null
            }
        }
    }
}
