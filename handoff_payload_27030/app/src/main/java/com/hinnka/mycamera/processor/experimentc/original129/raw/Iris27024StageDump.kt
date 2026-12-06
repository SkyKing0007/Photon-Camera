package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.GLES30
import com.hinnka.mycamera.processor.experimentc.original129.utils.DngCaptureDiagnostics
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager
import kotlinx.coroutines.asContextElement
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/** One opt-in capture-private, lossless archive. Stage bytes are collected before their owners
 * release them; expensive compression/publication is deferred until the JPEG has been published.
 * No diagnostic failure changes the photograph. One reservation bounds scratch and worker load. */
internal class Iris27024StageDump private constructor(
    private val context: Context, private val dir: File, private val path: String, private val serviceRequested: Boolean,
) {
    private val manifest=ArrayList<String>()
    private var bytes=0L
    private var sequence=0
    private var handedOff=false
    fun coroutineContext():CoroutineContext = active.asContextElement(this)+DngCaptureDiagnostics.context(dir.name)
    private fun stage(name:String, size:Long, layout:String, writer:(OutputStream)->Unit) {
        val filename="%04d_%s.bin".format(java.util.Locale.ROOT,++sequence,name.replace(Regex("[^A-Za-z0-9_.-]"),"_"))
        val file=File(dir,filename)
        try {
            check(size>=0 && bytes+size<=MAX_BYTES && dir.usableSpace>=size+RESERVE_BYTES) { "scratch limit" }
            file.outputStream().buffered(256*1024).use(writer)
            check(file.length()==size) { "incomplete stage" }
            bytes+=size;manifest.add("$filename	$size	$layout")
        }catch(e:Exception){file.delete();manifest.add("SKIPPED	$name	${e.message}")}
        catch(e:OutOfMemoryError){file.delete();manifest.add("SKIPPED	$name	memory limit")}
    }
    fun buffer(name:String,source:ByteBuffer,layout:String){
        val b=source.duplicate();stage(name,b.remaining().toLong(),layout){out->
            val chunk=ByteArray(256*1024);while(b.hasRemaining()){val n=minOf(b.remaining(),chunk.size);b.get(chunk,0,n);out.write(chunk,0,n)}
        }
    }
    fun text(name:String,value:String)=buffer(name,ByteBuffer.wrap(value.toByteArray(Charsets.UTF_8)),"UTF-8")
    fun floats(name:String,values:FloatArray?,layout:String="float32 LE"){
        if(values==null)return
        stage(name,values.size*4L,layout){out->
            val b=ByteBuffer.allocate(256*1024).order(ByteOrder.LITTLE_ENDIAN)
            for(v in values){if(b.remaining()<4){out.write(b.array(),0,b.position());b.clear()};b.putFloat(v)}
            out.write(b.array(),0,b.position())
        }
    }
    fun bitmap(name:String,value:Bitmap){
        val size=value.byteCount
        stage(name,size.toLong(),"bitmap ${value.config} ${value.width}x${value.height} rowBytes=${value.rowBytes} native=${ByteOrder.nativeOrder()} colorSpace=${value.colorSpace}") { out ->
            check(size<=128*1024*1024) { "bitmap readback limit" }
            val b=ByteBuffer.allocate(size);value.copyPixelsToBuffer(b);out.write(b.array())
        }
    }
    fun file(name:String,value:File)=stage(name,value.length(),"original file bytes"){out->value.inputStream().use{it.copyTo(out)}}
    fun gainTable(name:String,map:DngProfileGainTableMap?){
        if(map==null || !map.isValid)return
        try{buffer(name,ByteBuffer.wrap(map.encodeProfileGainTableMap2(ByteOrder.LITTLE_ENDIAN)),"DNG PGTM2 float32 LE")}
        catch(e:Exception){manifest.add("SKIPPED	$name	${e.message}")}
        catch(e:OutOfMemoryError){manifest.add("SKIPPED	$name	memory limit")}
    }
    fun capture(name:String,texture:Int,width:Int,height:Int,format:Int=GLES30.GL_RGBA,type:Int=GLES30.GL_HALF_FLOAT,bpp:Int=8){
        if(texture==0 || width<=0 || height<=0)return
        stage(name,width.toLong()*height*bpp,"GL ${width}x${height} format=$format type=$type bpp=$bpp bottom-up native=${ByteOrder.nativeOrder()}"){out->
            val gl=GLES30.GL_READ_FRAMEBUFFER
            val names=intArrayOf(GLES30.GL_READ_FRAMEBUFFER_BINDING,GLES30.GL_PIXEL_PACK_BUFFER_BINDING,GLES30.GL_PACK_ALIGNMENT,GLES30.GL_PACK_ROW_LENGTH,GLES30.GL_PACK_SKIP_PIXELS,GLES30.GL_PACK_SKIP_ROWS)
            val state=IntArray(names.size);val fbo=IntArray(1)
            for(i in names.indices)GLES30.glGetIntegerv(names[i],state,i)
            try{
                GLES30.glGenFramebuffers(1,fbo,0);check(fbo[0]!=0)
                GLES30.glBindFramebuffer(gl,fbo[0]);GLES30.glFramebufferTexture2D(gl,GLES30.GL_COLOR_ATTACHMENT0,GLES30.GL_TEXTURE_2D,texture,0)
                GLES30.glReadBuffer(GLES30.GL_COLOR_ATTACHMENT0)
                check(GLES30.glCheckFramebufferStatus(gl)==GLES30.GL_FRAMEBUFFER_COMPLETE)
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER,0)
                GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT,1)
                for(i in 3 until names.size)GLES30.glPixelStorei(names[i],0)
                val rows=minOf(128,height,maxOf(1,(4*1024*1024)/(width*bpp)));val b=ByteBuffer.allocateDirect(width*rows*bpp).order(ByteOrder.nativeOrder());val chunk=ByteArray(b.capacity())
                for(y in 0 until height step rows){val count=minOf(rows,height-y);val n=width*count*bpp;b.clear();GLES30.glReadPixels(0,y,width,count,format,type,b)
                    val error=GLES30.glGetError();check(error==GLES30.GL_NO_ERROR){"read error 0x${error.toString(16)}"};b.position(0);b.get(chunk,0,n);out.write(chunk,0,n)}
            }finally{
                GLES30.glBindFramebuffer(gl,state[0]);GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER,state[1]);for(i in 2 until names.size)GLES30.glPixelStorei(names[i],state[i]);if(fbo[0]!=0)GLES30.glDeleteFramebuffers(1,fbo,0)
            }
        }
        // Context loss is a genuine renderer failure, not a diagnostic storage failure.
        if(EGL14.eglGetCurrentContext()==EGL14.EGL_NO_CONTEXT)error("diagnostic GL context lost")
    }
    fun finish(){
        if(handedOff)return
        try{
            buffer("capture_log",ByteBuffer.wrap(DngCaptureDiagnostics.makerNote(extraFacts = emptyMap())),"Photon capture log")
            File(dir,"manifest.txt").writeText("schema=27030-v1\nentries: filename,bytes,layout\n"+manifest.joinToString("\n"))
            // Commit the private staging directory only after actual JPEG publication.
            // The service can recover this marker after a process restart.
            val marker=File(dir,".ready.tmp")
            marker.outputStream().use{it.write(dir.name.toByteArray(Charsets.UTF_8));it.fd.sync()}
            check(marker.renameTo(File(dir,".ready"))){"diagnostic ready marker"}
            handedOff=true
            if(!Iris27030DiagnosticArchiveService.request(context,dir.name)&&!serviceRequested)release(dir.name)
            PLog.i("Iris27028Dump","Queued after JPEG publication $path bytes=$bytes stages=$sequence")
        }catch(e:Exception){PLog.w("Iris27028Dump","Queue failed: ${e.message}")}
        catch(e:OutOfMemoryError){PLog.w("Iris27028Dump","Queue failed: memory limit")}
    }
    fun discardUnlessQueued(){if(!handedOff){try{dir.deleteRecursively()}finally{release(dir.name)}}}
    companion object{
        const val KEY="pref_iris_27024_intermediate_dump"
        private const val MAX_BYTES=4L*1024*1024*1024
        internal const val RESERVE_BYTES=512L*1024*1024
        private val active=ThreadLocal<Iris27024StageDump?>()
        private val reserved=AtomicReference<String?>(null)
        private val busy=AtomicInteger(0)
        fun current()=active.get()
        fun captureStarted(){busy.incrementAndGet()}
        fun captureEnded(){busy.decrementAndGet()}
        internal fun activeCaptures()=busy.get()
        internal fun claim(id:String)=reserved.get()==id||reserved.compareAndSet(null,id)
        internal fun release(id:String){reserved.compareAndSet(id,null)}
        internal fun root(context:Context)=File(context.noBackupFilesDir,"iris27030_diagnostics")
        internal fun pending(context:Context)=root(context).listFiles()?.filter{it.isDirectory&&File(it,".ready").isFile}?.minByOrNull{it.lastModified()}
        internal fun resumePending(context:Context){
            if(reserved.get()!=null)return
            val dir=pending(context)?:return
            if(!claim(dir.name))return
            if(!Iris27030DiagnosticArchiveService.request(context,dir.name))release(dir.name)
        }
        fun open(context:Context):Iris27024StageDump?{
            val app=context.applicationContext as? PhotonCamera ?:return null
            if(!runCatching{app.settingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)}.getOrDefault(false))return null
            val id="27030-${System.currentTimeMillis()}-${UUID.randomUUID()}"
            if(reserved.get()!=null){PLog.w("Iris27028Dump","Previous archive still active; diagnostic capture skipped");return null}
            if(pending(context)!=null){resumePending(context);PLog.w("Iris27028Dump","Previous durable archive pending; new diagnostic capture skipped");return null}
            if(!reserved.compareAndSet(null,id))return null
            return try{
                val root=root(context);root.mkdirs()
                // No ready job exists and this capture owns the only reservation.
                // Remove incomplete old captures/temporary archives, never a committed job.
                root.listFiles()?.filter{!File(it,".ready").isFile}?.forEach{it.deleteRecursively()}
                val dir=File(root,id);check(dir.mkdir() && dir.usableSpace>RESERVE_BYTES)
                // Establish foreground-service ownership while the camera is visible.
                // The service cannot compress until the JPEG-ready marker exists.
                val serviceRequested=Iris27030DiagnosticArchiveService.request(context,id)
                Iris27024StageDump(context.applicationContext,dir,"diagnostics/$id.tar.zst",serviceRequested)
            }catch(e:Exception){release(id);PLog.w("Iris27028Dump","Storage unavailable: ${e.message}");null}
            catch(e:OutOfMemoryError){release(id);PLog.w("Iris27028Dump","Storage unavailable: memory limit");null}
        }
    }
}
internal object Iris27028ArchiveNative {
    init { System.loadLibrary("dngCreator") }
    external fun open(path:String):Long
    external fun begin(handle:Long,name:String,size:Long):Boolean
    external fun write(handle:Long,buffer:ByteBuffer,count:Int):Boolean
    external fun end(handle:Long):Boolean
    external fun close(handle:Long):Boolean
}
