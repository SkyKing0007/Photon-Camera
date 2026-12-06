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
    private val gainTableHashes=HashSet<String>()
    private var handedOff=false
    // Normalized sensor-coordinate diagnostic regions. Exact rectangular readbacks
    // (not resized images), plus whole-frame low-resolution confidence/flow maps.
    private var regions=listOf(0.5f to 0.5f,0.25f to 0.25f,0.75f to 0.75f)
    fun referenceRegions(source:ByteBuffer,w:Int,h:Int,white:Int){
        try{
            if(w<=0||h<=0||white<=0)return
            val b=source.duplicate().order(ByteOrder.nativeOrder());val start=b.position()
            if(w.toLong()*h*2!=b.remaining().toLong())return
            val candidates=ArrayList<Triple<Int,Float,Float>>()
            // One high-end and one low-end witness in each of 8x6 spatial bins.
            // Step by complete CFA quads; the median of four rejects isolated hot pixels.
            var dark=Int.MAX_VALUE;var darkPoint=0.5f to 0.5f
            for(by in 0 until 6)for(bx in 0 until 8){
                var best=-1;var px=0;var py=0
                val x0=(bx*w/8) and -2;val y0=(by*h/6) and -2
                val x1=minOf(w-1,(bx+1)*w/8);val y1=minOf(h-1,(by+1)*h/6)
                for(y in y0 until y1 step 16)for(x in x0 until x1 step 16){
                    val i=start+2*(y*w+x);val a=b.getShort(i).toInt() and 65535;val c=b.getShort(i+2).toInt() and 65535
                    val d=b.getShort(i+2*w).toInt() and 65535;val e=b.getShort(i+2*w+2).toInt() and 65535
                    val peak=maxOf(minOf(a,c),minOf(d,e),minOf(a,d),minOf(c,e))
                    if(peak>best){best=peak;px=x;py=y}
                    val mean=(a+c+d+e)/4
                    if(mean<dark){dark=mean;darkPoint=(x+1f)/w to (y+1f)/h}
                }
                if(best>=0)candidates.add(Triple(best,(px+1f)/w,(py+1f)/h))
            }
            val selected=ArrayList<Pair<Float,Float>>()
            for(v in candidates.sortedByDescending{it.first}){
                if(selected.size>=4)break
                val q=v.second to v.third
                if(selected.none{kotlin.math.abs(it.first-q.first)<0.07f&&kotlin.math.abs(it.second-q.second)<0.07f})selected.add(q)
            }
            selected.add(darkPoint);selected.add(0.5f to 0.5f)
            regions=selected.distinct()
            text("diagnostic_regions","sensor ${w}x$h white=$white exact ROI centers=${regions.joinToString()} ; rendering geometry in each entry, orientation may differ from final rotated JPEG")
        }catch(e:Exception){manifest.add("SKIPPED\treference_regions\t${e.message}")}
    }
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
        if(name!="exact_pre_jpeg_sdr" && name!="gainmap_before_watermark")return
        // Full gain-map if small. The final SDR bitmap is already 8-bit; retain exact
        // pixels from bounded crops, avoiding a full-frame copy/extra encoding.
        if(value.byteCount<=2*1024*1024){
            stage(name,value.byteCount.toLong(),"bitmap ${value.config} ${value.width}x${value.height} rowBytes=${value.rowBytes} native=${ByteOrder.nativeOrder()} colorSpace=${value.colorSpace}"){out->
                val b=ByteBuffer.allocate(value.byteCount);value.copyPixelsToBuffer(b);out.write(b.array())
            };return
        }
        if(value.config!=Bitmap.Config.ARGB_8888){manifest.add("SKIPPED\t$name\tfull bitmap exceeds diagnostic limit; exact GPU stages retained");return}
        val size=minOf(192,value.width,value.height);if(size<=0)return
        // For final rotated/cropped raster, use fixed distributed output coordinates.
        val points=listOf(0.15f to 0.15f,0.85f to 0.15f,0.5f to 0.5f,0.15f to 0.85f,0.85f to 0.85f)
        for((i,q) in points.withIndex()){
            val x=(q.first*value.width-size/2).toInt().coerceIn(0,value.width-size)
            val y=(q.second*value.height-size/2).toInt().coerceIn(0,value.height-size)
            stage("${name}_roi$i",size.toLong()*size*4,"ARGB8888 integer LE exact ROI x=$x y=$y ${size}x$size full=${value.width}x${value.height} top-down"){out->
                val pix=IntArray(size*size);value.getPixels(pix,0,size,x,y,size,size)
                val b=ByteBuffer.allocate(pix.size*4).order(ByteOrder.LITTLE_ENDIAN);b.asIntBuffer().put(pix);out.write(b.array())
            }
        }
    }
    fun file(name:String,value:File)=stage(name,value.length(),"original file bytes"){out->value.inputStream().use{it.copyTo(out)}}
    fun gainTable(name:String,map:DngProfileGainTableMap?){
        if(map==null || !map.isValid)return
        try{
            val encoded=map.encodeProfileGainTableMap2(ByteOrder.LITTLE_ENDIAN)
            val hash=java.security.MessageDigest.getInstance("SHA-256").digest(encoded).joinToString(""){"%02x".format(it.toInt() and 255)}
            if(gainTableHashes.add(hash))buffer(name,ByteBuffer.wrap(encoded),"DNG PGTM2 float32 LE sha256=$hash")
            else manifest.add("REUSED\t$name\tsha256=$hash")
        }
        catch(e:Exception){manifest.add("SKIPPED	$name	${e.message}")}
        catch(e:OutOfMemoryError){manifest.add("SKIPPED	$name	memory limit")}
    }
    fun capture(name:String,texture:Int,width:Int,height:Int,format:Int=GLES30.GL_RGBA,type:Int=GLES30.GL_HALF_FLOAT,bpp:Int=8,
                originX:Int=0,originY:Int=0,spanW:Int=width,spanH:Int=height,fullW:Int=width,fullH:Int=height){
        if(texture==0 || width<=0 || height<=0)return
        val auxMap=name.startsWith("aux_") && (name.endsWith("_flow")||name.endsWith("_support")||name.endsWith("_short_observation")||name.endsWith("_accepted_weight")||name.endsWith("_quarantined_weight"))
        val stageRaster=name in setOf("normal_gain_scene","short_scene","aux_evidence","01_resolved","02_denoised","03_chroma_cleanup","04_post_auxiliary_resolve","short_resolved_feathered_rgba") ||
            name.startsWith("profile_rgb_before_pgtm_")||name.startsWith("pgtm_adobe_fused_")||name.startsWith("encoded_before_sharpen_")
        if(!auxMap&&!stageRaster&&name!="normal_coverage")return
        if(width.toLong()*height*bpp<=8L*1024*1024 && (auxMap||name=="normal_coverage")){
            captureRegion(name,texture,width,height,0,0,width,height,format,type,bpp,originX,originY,spanW,spanH,fullW,fullH);return
        }
        val rw=minOf(192,width);val rh=minOf(192,height)
        val points=regions.mapNotNull{q->
            val gx=q.first*fullW;val gy=q.second*fullH
            if(gx<originX||gy<originY||gx>=originX+spanW||gy>=originY+spanH)null
            else ((gx-originX)*width/maxOf(1,spanW)-rw/2).toInt().coerceIn(0,width-rw) to
                 ((gy-originY)*height/maxOf(1,spanH)-rh/2).toInt().coerceIn(0,height-rh)
        }.distinct()
        // Some tiles contain no selected region; do not read large duplicate rasters.
        for((i,q) in points.withIndex())captureRegion("${name}_roi$i",texture,width,height,q.first,q.second,rw,rh,format,type,bpp,originX,originY,spanW,spanH,fullW,fullH)
    }
    private fun captureRegion(name:String,texture:Int,fullTextureW:Int,fullTextureH:Int,x:Int,y:Int,width:Int,height:Int,format:Int,type:Int,bpp:Int,
                              originX:Int,originY:Int,spanW:Int,spanH:Int,fullW:Int,fullH:Int){
        stage(name,width.toLong()*height*bpp,"GL ROI ${width}x${height} x=$x y=$y texture=${fullTextureW}x$fullTextureH span=$spanW,$spanH origin=$originX,$originY full=${fullW}x$fullH format=$format type=$type bpp=$bpp bottom-up native=${ByteOrder.nativeOrder()}"){out->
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
                for(row in 0 until height step rows){val count=minOf(rows,height-row);val n=width*count*bpp;b.clear();GLES30.glReadPixels(x,y+row,width,count,format,type,b)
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
            File(dir,"manifest.txt").writeText("schema=27031-v1\nreference and all auxiliary RAW16; full metadata; exact selected lossless ROI and whole auxiliary maps; not full burst or full intermediate rasters\nentries: filename,bytes,layout\n"+manifest.joinToString("\n"))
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
        private const val MAX_BYTES=512L*1024*1024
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
            val id="27031-${System.currentTimeMillis()}-${UUID.randomUUID()}"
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
                Iris27024StageDump(context.applicationContext,dir,"diagnostics/$id.zip",serviceRequested)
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
