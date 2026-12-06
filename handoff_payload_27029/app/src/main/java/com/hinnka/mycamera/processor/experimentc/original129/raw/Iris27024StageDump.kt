package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.GLES30
import android.os.Process
import android.os.SystemClock
import com.hinnka.mycamera.processor.experimentc.original129.utils.DngCaptureDiagnostics
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager
import com.particlesdevs.photoncamera.util.SimpleStorageHelper
import kotlinx.coroutines.asContextElement
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/** One opt-in capture-private, lossless archive. Stage bytes are collected before their owners
 * release them; expensive compression/publication is deferred until the JPEG has been published.
 * No diagnostic failure changes the photograph. One reservation bounds scratch and worker load. */
internal class Iris27024StageDump private constructor(
    private val context: Context, private val dir: File, private val path: String,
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
            File(dir,"manifest.txt").writeText("schema=27029-v1\nentries: filename,bytes,layout\n"+manifest.joinToString("\n"))
            worker.execute{compress()};handedOff=true
            PLog.i("Iris27028Dump","Queued after JPEG publication $path bytes=$bytes stages=$sequence")
        }catch(e:Exception){PLog.w("Iris27028Dump","Queue failed: ${e.message}")}
        catch(e:OutOfMemoryError){PLog.w("Iris27028Dump","Queue failed: memory limit")}
    }
    fun discardUnlessQueued(){if(!handedOff){try{dir.deleteRecursively()}finally{reserved.set(false)}}}
    private fun compress(){
        val archive=File(dir.parentFile,"${dir.name}.tar.zst.part")
        var handle=0L;var uri:android.net.Uri?=null
        val deadline=SystemClock.elapsedRealtime()+ARCHIVE_TIMEOUT_MS
        var phase="compress"
        var done=0L
        var lastReport=0L
        var phaseBytes=bytes
        fun progress(force:Boolean=false){
            val now=SystemClock.elapsedRealtime()
            if(force || now-lastReport>=5000L){
                PLog.i("Iris27028Dump","$phase $path bytes=$done/$phaseBytes activeCaptures=${busy.get()}")
                lastReport=now
            }
        }
        fun checkpoint(){waitIdle(deadline);progress()}
        try{
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            check(dir.usableSpace>=bytes+RESERVE_BYTES){"archive scratch limit"}
            val files=checkNotNull(dir.listFiles()).sortedBy{it.name}
            phaseBytes=files.sumOf{it.length()}
            progress(true);checkpoint()
            handle=Iris27028ArchiveNative.open(archive.absolutePath);check(handle!=0L){"Zstandard backend unavailable"}
            val chunk=ByteArray(1024*1024);val direct=ByteBuffer.allocateDirect(chunk.size)
            for(f in files){
                checkpoint();check(Iris27028ArchiveNative.begin(handle,f.name,f.length())){"archive header ${f.name}"}
                f.inputStream().use{input->while(true){checkpoint();val n=input.read(chunk);if(n<0)break;direct.clear();direct.put(chunk,0,n);check(Iris27028ArchiveNative.write(handle,direct,n)){"archive write ${f.name}"};done+=n}}
                check(Iris27028ArchiveNative.end(handle)){"archive entry ${f.name}"}
            }
            check(done==phaseBytes){"archive input size mismatch"}
            checkpoint();val ok=Iris27028ArchiveNative.close(handle);handle=0;check(ok){"archive close"}
            progress(true)
            phase="publish";done=0L;phaseBytes=archive.length();progress(true)
            checkpoint();uri=checkNotNull(SimpleStorageHelper.getOrCreateIrisFileUri(context,path,"application/zstd",false)){"diagnostic storage URI unavailable"}
            checkNotNull(context.contentResolver.openOutputStream(uri,"w")){"diagnostic storage stream unavailable"}.use{out->archive.inputStream().use{input->while(true){checkpoint();val n=input.read(chunk);if(n<0)break;out.write(chunk,0,n);done+=n}}}
            check(done==phaseBytes){"archive publication size mismatch"}
            PLog.i("Iris27028Dump","Saved $path bytes=${archive.length()}")
        }catch(e:Throwable){uri?.let{runCatching{context.contentResolver.delete(it,null,null)}};PLog.w("Iris27028Dump","Archive failed phase=$phase bytes=$done/$phaseBytes: ${e.message}")}
        finally{
            try{if(handle!=0L)runCatching{Iris27028ArchiveNative.close(handle)};archive.delete();dir.deleteRecursively()}
            finally{reserved.set(false)}
        }
    }
    companion object{
        const val KEY="pref_iris_27024_intermediate_dump"
        private const val MAX_BYTES=4L*1024*1024*1024
        private const val RESERVE_BYTES=512L*1024*1024
        // Cooperative bounds at chunk boundaries; a blocked provider or native
        // call itself cannot be interrupted safely. Never wait forever on busy.
        private const val ARCHIVE_TIMEOUT_MS=600_000L
        private const val BUSY_TIMEOUT_MS=120_000L
        private val active=ThreadLocal<Iris27024StageDump?>()
        private val reserved=AtomicBoolean(false)
        private val busy=AtomicInteger(0)
        private val worker=Executors.newSingleThreadExecutor()
        fun current()=active.get()
        fun captureStarted(){busy.incrementAndGet()}
        fun captureEnded(){busy.decrementAndGet()}
        private fun waitIdle(deadline:Long){
            val stop=minOf(deadline,SystemClock.elapsedRealtime()+BUSY_TIMEOUT_MS)
            while(busy.get()>0){
                check(SystemClock.elapsedRealtime()<stop){"capture busy timeout"}
                Thread.sleep(100)
            }
            check(SystemClock.elapsedRealtime()<deadline){"archive deadline"}
        }
        fun open(context:Context):Iris27024StageDump?{
            val app=context.applicationContext as? PhotonCamera ?:return null
            if(!runCatching{app.settingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)}.getOrDefault(false))return null
            if(!reserved.compareAndSet(false,true)){PLog.w("Iris27028Dump","Previous archive still active; diagnostic capture skipped");return null}
            return try{
                val root=File(context.cacheDir,"iris27028_diagnostics");root.mkdirs()
                root.listFiles()?.forEach{it.deleteRecursively()}
                val id="27029-${System.currentTimeMillis()}-${UUID.randomUUID()}"
                val dir=File(root,id);check(dir.mkdir() && dir.usableSpace>RESERVE_BYTES)
                Iris27024StageDump(context.applicationContext,dir,"diagnostics/$id.tar.zst")
            }catch(e:Exception){reserved.set(false);PLog.w("Iris27028Dump","Storage unavailable: ${e.message}");null}
            catch(e:OutOfMemoryError){reserved.set(false);PLog.w("Iris27028Dump","Storage unavailable: memory limit");null}
        }
    }
}
private object Iris27028ArchiveNative {
    init { System.loadLibrary("dngCreator") }
    external fun open(path:String):Long
    external fun begin(handle:Long,name:String,size:Long):Boolean
    external fun write(handle:Long,buffer:ByteBuffer,count:Int):Boolean
    external fun end(handle:Long):Boolean
    external fun close(handle:Long):Boolean
}
