package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.hinnka.mycamera.processor.experimentc.original129.processor.RawStackFrame
import com.hinnka.mycamera.processor.experimentc.original129.processor.RawBurstFrameRole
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
    private val context: Context, private val dir: File, private val path: String,
) {
    private val manifest=ArrayList<String>()
    private var bytes=0L
    private var replayRawBytes27036=0L
    private var sequence=0
    private val gainTableWitnesses=java.util.IdentityHashMap<DngProfileGainTableMap,String>()
    private var handedOff=false
    // Normalized sensor-coordinate diagnostic regions. Exact rectangular readbacks
    // (not resized images), plus whole-frame low-resolution confidence/flow maps.
    private var regions=listOf(0.5f to 0.5f,0.25f to 0.25f,0.75f to 0.75f)
    fun referenceRegions(source:ByteBuffer,w:Int,h:Int,white:Int,originX:Int=0,originY:Int=0,spanW:Int=w,spanH:Int=h){
        try{
            if(w<=0||h<=0||white<=0||originX<0||originY<0||spanW<2||spanH<2||originX+spanW>w||originY+spanH>h)return
            val b=source.duplicate().order(ByteOrder.nativeOrder());val start=b.position()
            if(w.toLong()*h*2!=b.remaining().toLong())return
            val candidates=ArrayList<Triple<Int,Float,Float>>()
            // One high-end and one low-end witness in each of 8x6 spatial bins.
            // Step by complete CFA quads; the median of four rejects isolated hot pixels.
            var dark=Int.MAX_VALUE;var darkPoint=0.5f to 0.5f
            for(by in 0 until 6)for(bx in 0 until 8){
                var best=-1;var px=0;var py=0
                val x0=(bx*spanW/8) and -2;val y0=(by*spanH/6) and -2
                val x1=minOf(spanW-1,(bx+1)*spanW/8);val y1=minOf(spanH-1,(by+1)*spanH/6)
                for(y in y0 until y1 step 16)for(x in x0 until x1 step 16){
                    val i=start+2*((originY+y)*w+originX+x);val a=b.getShort(i).toInt() and 65535;val c=b.getShort(i+2).toInt() and 65535
                    val d=b.getShort(i+2*w).toInt() and 65535;val e=b.getShort(i+2*w+2).toInt() and 65535
                    val peak=maxOf(minOf(a,c),minOf(d,e),minOf(a,d),minOf(c,e))
                    if(peak>best){best=peak;px=x;py=y}
                    val mean=(a+c+d+e)/4
                    if(mean<dark){dark=mean;darkPoint=(x+1f)/spanW to (y+1f)/spanH}
                }
                if(best>=0)candidates.add(Triple(best,(px+1f)/spanW,(py+1f)/spanH))
            }
            val selected=ArrayList<Pair<Float,Float>>()
            for(v in candidates.sortedByDescending{it.first}){
                if(selected.size>=2)break
                val q=v.second to v.third
                if(selected.none{kotlin.math.abs(it.first-q.first)<0.07f&&kotlin.math.abs(it.second-q.second)<0.07f})selected.add(q)
            }
            selected.add(darkPoint);selected.add(0.5f to 0.5f)
            regions=selected.distinct()
            text("diagnostic_regions","sensor ${w}x$h selectedCrop=$originX,$originY,$spanW,$spanH white=$white exact ROI centers=${regions.joinToString()} ; rendering geometry in each entry, orientation may differ from final rotated JPEG")
        }catch(e:Exception){manifest.add("SKIPPED\treference_regions\t${e.message}")}
    }
    fun rawRegions(name:String,source:ByteBuffer,w:Int,h:Int,layout:String,originX:Int=0,originY:Int=0,spanW:Int=w,spanH:Int=h){
        val b=source.duplicate().order(ByteOrder.nativeOrder());val start=b.position()
        if(w<2||h<2||w.toLong()*h*2!=b.remaining().toLong()){
            manifest.add("SKIPPED\t$name\tRAW layout mismatch");return
        }
        require(originX>=0&&originY>=0&&spanW>=2&&spanH>=2&&originX+spanW<=w&&originY+spanH<=h)
        val rw=minOf(spanW,192) and -2;val rh=minOf(spanH,192) and -2
        for((i,q) in regions.withIndex()){
            val x=originX+(((q.first*spanW-rw/2).toInt().coerceIn(0,spanW-rw)) and -2)
            val y=originY+(((q.second*spanH-rh/2).toInt().coerceIn(0,spanH-rh)) and -2)
            stage("${name}_roi$i",rw.toLong()*rh*2,"RAW16 native packed ROI x=$x y=$y ${rw}x$rh full=${w}x$h $layout"){out->
                val row=ByteArray(rw*2)
                for(j in 0 until rh){b.position(start+2*((y+j)*w+x));b.get(row);out.write(row)}
            }
        }
    }
    /** Capture the exact selected RAW reference and auxiliary inputs before any consumer closes them.
     * Full RAW replay data is opt-in only, bounded separately from the existing stage budget.
     * A complete group is requested only if it fits; actual write failures are marked explicitly. */
    fun selectedRaw27036(frames:List<RawStackFrame>,bounds:Rect,white:Int){
        try {
            val ref=frames.first();require(ref.role==RawBurstFrameRole.NORMAL)
            val selected=frames.filter{it===ref||it.role!=RawBurstFrameRole.NORMAL}
            require(bounds.left>=0&&bounds.top>=0&&bounds.width()>=2&&bounds.height()>=2)
            val planes=selected.map { f ->
                val image=f.image;val p=image.planes.single();val b=p.buffer.duplicate().order(ByteOrder.nativeOrder())
                require(bounds.right<=image.width&&bounds.bottom<=image.height&&p.pixelStride==2&&p.rowStride==image.width*2&&b.remaining().toLong()==image.width.toLong()*image.height*2)
                b
            }
            val w=ref.image.width;val h=ref.image.height
            text("selected_reference27036","frame=${ref.frameNumber} timestamp=${ref.sensorTimestampNs} sourceBounds=${bounds.left},${bounds.top},${bounds.width()},${bounds.height()} auxCount=${selected.size-1}")
            referenceRegions(planes.first(),w,h,white,bounds.left,bounds.top,bounds.width(),bounds.height())
            val total=planes.sumOf{it.remaining().toLong()}
            val full=selected.size>1&&total<=MAX_REPLAY_RAW_BYTES27036-replayRawBytes27036&&dir.usableSpace>=total+MAX_BYTES+RESERVE_BYTES
            var complete=full
            for((i,f) in selected.withIndex()){
                val b=planes[i];val name="selected_raw_${i}_${f.frameNumber}"
                val layout="role=${f.role} timestamp=${f.sensorTimestampNs} ssNs=${f.exposureTimeNs} iso=${f.sensitivityIso} exposureProduct=${f.exposureProduct} sourceBounds=${bounds.left},${bounds.top},${bounds.width()},${bounds.height()}"
                rawRegions(name,b,f.image.width,f.image.height,layout,bounds.left,bounds.top,bounds.width(),bounds.height())
                if(full){
                    val before=replayRawBytes27036
                    val copy=b.duplicate()
                    stage("${name}_full",copy.remaining().toLong(),"RAW16 native full=${f.image.width}x${f.image.height} $layout",replayRaw27036=true){out->
                        val chunk=ByteArray(256*1024);while(copy.hasRemaining()){val n=minOf(copy.remaining(),chunk.size);copy.get(chunk,0,n);out.write(chunk,0,n)}
                    }
                    if(replayRawBytes27036-before!=b.remaining().toLong())complete=false
                }
            }
            text("selected_raw_replay_status27036","fullRawGroupComplete=$complete requested=$full frames=${selected.size} totalBytes=$total capBytes=$MAX_REPLAY_RAW_BYTES27036; stage maps remain bounded ROIs")
        }catch(e:Exception){manifest.add("SKIPPED\tselected_raw27036\t${e.message}")}
        catch(e:OutOfMemoryError){manifest.add("SKIPPED\tselected_raw27036\tmemory limit")}
    }
    fun coroutineContext():CoroutineContext = active.asContextElement(this)+DngCaptureDiagnostics.context(dir.name)
    private fun stage(name:String, size:Long, layout:String, replayRaw27036:Boolean=false, writer:(OutputStream)->Unit) {
        val filename="%04d_%s.bin".format(java.util.Locale.ROOT,++sequence,name.replace(Regex("[^A-Za-z0-9_.-]"),"_"))
        val file=File(dir,filename)
        try {
            check(size>=0 && (if(replayRaw27036)replayRawBytes27036+size<=MAX_REPLAY_RAW_BYTES27036 else bytes+size<=MAX_BYTES-(if(layout=="UTF-8"||name=="capture_log")0L else 1024L*1024)) && dir.usableSpace>=size+RESERVE_BYTES) { "scratch limit" }
            file.outputStream().buffered(256*1024).use(writer)
            check(file.length()==size) { "incomplete stage" }
            if(replayRaw27036)replayRawBytes27036+=size else bytes+=size;manifest.add("$filename	$size	$layout")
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
            val previous=gainTableWitnesses[map]
            if(previous!=null){manifest.add("REUSED\t$name\t$previous");return}
            gainTableWitnesses[map]=name
            val points=linkedSetOf<Int>()
            for(q in regions){
                val x=((q.first-map.mapOriginH)/map.mapSpacingH).coerceIn(0.0,(map.mapPointsH-1).toDouble()).toInt()
                val y=((q.second-map.mapOriginV)/map.mapSpacingV).coerceIn(0.0,(map.mapPointsV-1).toDouble()).toInt()
                for(j in y..minOf(y+1,map.mapPointsV-1))for(i in x..minOf(x+1,map.mapPointsH-1))points.add(j*map.mapPointsH+i)
            }
            text("${name}_geometry","PGTM row witnesses only, not full table; V=${map.mapPointsV} H=${map.mapPointsH} N=${map.mapPointsN} origin=${map.mapOriginH},${map.mapOriginV} spacing=${map.mapSpacingH},${map.mapSpacingV} weights=${map.mapInputWeights.contentToString()} gamma=${map.gamma} sourceTag=${map.sourceTag} rows=${points.joinToString()}")
            for(row in points)floats("${name}_row$row",map.gains.copyOfRange(row*map.mapPointsN,(row+1)*map.mapPointsN),"PGTM float32 LE exact knot values row=$row N=${map.mapPointsN}")
        }
        catch(e:Exception){manifest.add("SKIPPED	$name	${e.message}")}
        catch(e:OutOfMemoryError){manifest.add("SKIPPED	$name	memory limit")}
    }
    fun capture(name:String,texture:Int,width:Int,height:Int,format:Int=GLES30.GL_RGBA,type:Int=GLES30.GL_HALF_FLOAT,bpp:Int=8,
                originX:Int=0,originY:Int=0,spanW:Int=width,spanH:Int=height,fullW:Int=width,fullH:Int=height){
        if(texture==0 || width<=0 || height<=0)return
        val auxMap=name.startsWith("aux_") && (name.endsWith("_flow")||name.endsWith("_support")||name.endsWith("_short_observation")||name.endsWith("_accepted_weight")||name.endsWith("_quarantined_weight"))
        val stageRaster=name in setOf("normal_gain_scene","normal_only_color27036","normal_only_gb27036","gain_accum_color27036","gain_accum_gb27036","short_scene","aux_evidence","01_resolved","02_denoised","03_chroma_cleanup","04_post_auxiliary_resolve","short_resolved_feathered_rgba") ||
            name.startsWith("profile_rgb_before_pgtm_")||name.startsWith("pgtm_adobe_fused_")||name.startsWith("encoded_before_sharpen_")
        if(!auxMap&&!stageRaster&&name!="normal_coverage")return
        if(width.toLong()*height*bpp<=(if(auxMap&&name.endsWith("_flow"))1024L*1024 else 256L*1024) && (auxMap||name=="normal_coverage")){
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
            File(dir,"manifest.txt").writeText("schema=27036-v1\nactual selected processing reference/auxiliary RAW16 ROIs and opt-in bounded full RAW group when available; full metadata; exact stage ROIs, gain-table row witnesses and bounded small maps; no full gain tables or full intermediate rasters\nentries: filename,bytes,layout\n"+manifest.joinToString("\n"))
            // Commit the private staging directory only after actual JPEG publication.
            // The service can recover this marker after a process restart.
            val marker=File(dir,".ready.tmp")
            marker.outputStream().use{it.write(dir.name.toByteArray(Charsets.UTF_8));it.fd.sync()}
            check(marker.renameTo(File(dir,".ready"))){"diagnostic ready marker"}
            handedOff=true
            finishStaging(dir.name)
            if(!Iris27030DiagnosticArchiveService.request(context,dir.name)){
                noteArchiveFailure(context,dir.name,"service start after JPEG failed")
                release(dir.name)
            }
            PLog.i("Iris27028Dump","Queued after JPEG publication $path bytes=$bytes stages=$sequence")
        }catch(e:Exception){PLog.w("Iris27028Dump","Queue failed: ${e.message}")}
        catch(e:OutOfMemoryError){PLog.w("Iris27028Dump","Queue failed: memory limit")}
    }
    fun discardUnlessQueued(){if(!handedOff){try{dir.deleteRecursively()}finally{finishStaging(dir.name);release(dir.name)}}}
    companion object{
        const val KEY="pref_iris_27024_intermediate_dump"
        private const val MAX_BYTES=44L*1024*1024
        private const val MAX_REPLAY_RAW_BYTES27036=192L*1024*1024
        internal const val RESERVE_BYTES=512L*1024*1024
        private val active=ThreadLocal<Iris27024StageDump?>()
        private val reserved=AtomicReference<String?>(null)
        private val staging=AtomicReference<String?>(null)
        private val archiveOwner=AtomicReference<Any?>(null)
        private val ownershipLock=Any()
        private val busy=AtomicInteger(0)
        fun current()=active.get()
        fun captureStarted(){busy.incrementAndGet()}
        fun captureEnded(){busy.decrementAndGet()}
        internal fun activeCaptures()=busy.get()
        internal fun claimArchive(context:Context,id:String,owner:Any):Boolean=synchronized(ownershipLock){
            val dir=File(root(context),id)
            if(archiveOwner.get()!=null || (staging.get()!=null&&staging.get()!=id) ||
                (reserved.get()!=null&&reserved.get()!=id) || File(dir,".failed").isFile ||
                (staging.get()!=id&&!File(dir,".ready").isFile))return@synchronized false
            reserved.set(id)
            archiveOwner.set(owner)
            true
        }
        internal fun releaseArchive(id:String,owner:Any)=synchronized(ownershipLock){
            if(archiveOwner.compareAndSet(owner,null)&&staging.get()!=id&&reserved.get()==id)reserved.set(null)
            Unit
        }
        internal fun release(id:String)=synchronized(ownershipLock){
            if(staging.get()!=id&&archiveOwner.get()==null&&reserved.get()==id)reserved.set(null)
            Unit
        }
        private fun finishStaging(id:String)=synchronized(ownershipLock){if(staging.get()==id)staging.set(null);Unit}
        internal fun root(context:Context)=File(context.noBackupFilesDir,"iris27030_diagnostics")
        // A permanently failing provider must not block all later captures. Keep the
        // latest failed staging directory for inspection; do not silently retry forever.
        private const val MAX_ARCHIVE_ATTEMPTS=2
        internal fun pending(context:Context)=root(context).listFiles()?.filter{
            it.isDirectory&&File(it,".ready").isFile&&!File(it,".failed").isFile
        }?.minByOrNull{it.lastModified()}
        internal fun noteArchiveFailure(context:Context,id:String,reason:String,owner:Any?=null)=synchronized(ownershipLock){
            // A denied duplicate start is not a failed archive if its worker owns it.
            if(archiveOwner.get()!==owner)return@synchronized
            val dir=File(root(context),id)
            if(!File(dir,".ready").isFile||File(dir,".failed").isFile)return@synchronized
            try{
                val attempts=File(dir,".attempts")
                val count=(runCatching{attempts.readText().trim().toInt()}.getOrDefault(0).coerceIn(0,MAX_ARCHIVE_ATTEMPTS)+1)
                val next=File(dir,".attempts.tmp")
                next.outputStream().use{it.write(count.toString().toByteArray(Charsets.UTF_8));it.fd.sync()}
                check(next.renameTo(attempts)){"archive attempt marker"}
                if(count>=MAX_ARCHIVE_ATTEMPTS){
                    val failed=File(dir,".failed")
                    failed.outputStream().use{it.write(reason.take(512).toByteArray(Charsets.UTF_8));it.fd.sync()}
                    PLog.w("Iris27028Dump","Archive $id isolated after $count attempts: $reason")
                }else PLog.w("Iris27028Dump","Archive $id retry $count/$MAX_ARCHIVE_ATTEMPTS: $reason")
            }catch(e:Exception){PLog.w("Iris27028Dump","Archive failure marker unavailable: ${e.message}")}
            Unit
        }
        internal fun resumePending(context:Context){
            val dir=synchronized(ownershipLock){
                if(staging.get()!=null||archiveOwner.get()!=null)return
                val job=pending(context)
                // An accepted but never delivered service intent has no live worker.
                // Reclaim it (or clear a stale reservation) on the next camera resume.
                reserved.set(job?.name)
                job
            }?:return
            if(!Iris27030DiagnosticArchiveService.request(context,dir.name)){
                noteArchiveFailure(context,dir.name,"pending service start failed")
                release(dir.name)
            }
        }
        fun open(context:Context):Iris27024StageDump?{
            val app=context.applicationContext as? PhotonCamera ?:return null
            if(!runCatching{app.settingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)}.getOrDefault(false))return null
            val id="27036-${System.currentTimeMillis()}-${UUID.randomUUID()}"
            val blocked=synchronized(ownershipLock){
                when {
                    staging.get()!=null||archiveOwner.get()!=null -> "active"
                    pending(context)!=null -> "pending"
                    else -> {reserved.set(id);staging.set(id);null}
                }
            }
            if(blocked!=null){
                if(blocked=="pending")resumePending(context)
                PLog.w("Iris27028Dump","Previous archive $blocked; diagnostic capture skipped")
                return null
            }
            return try{
                val root=root(context);root.mkdirs()
                // No ready job exists and this capture owns the only reservation.
                // Remove incomplete old captures/temporary archives, never a committed job.
                root.listFiles()?.filter{!File(it,".ready").isFile&&!File(it,".failed").isFile}?.forEach{it.deleteRecursively()}
                // Preserve one failed staged archive for diagnosis without unbounded scratch growth.
                root.listFiles()?.filter{it.isDirectory&&File(it,".failed").isFile}
                    ?.sortedByDescending{File(it,".failed").lastModified()}?.drop(1)?.forEach{
                        PLog.w("Iris27028Dump","Removing older isolated archive ${it.name}");it.deleteRecursively()
                    }
                val dir=File(root,id);check(dir.mkdir() && dir.usableSpace>RESERVE_BYTES)
                // Establish foreground-service ownership while the camera is visible.
                // The service cannot compress until the JPEG-ready marker exists.
                Iris27030DiagnosticArchiveService.request(context,id)
                Iris27024StageDump(context.applicationContext,dir,"diagnostics/$id.zip")
            }catch(e:Exception){finishStaging(id);release(id);PLog.w("Iris27028Dump","Storage unavailable: ${e.message}");null}
            catch(e:OutOfMemoryError){finishStaging(id);release(id);PLog.w("Iris27028Dump","Storage unavailable: memory limit");null}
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
