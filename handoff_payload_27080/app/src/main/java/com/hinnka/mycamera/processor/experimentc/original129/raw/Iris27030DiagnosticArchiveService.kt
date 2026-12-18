package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.particlesdevs.photoncamera.util.SimpleStorageHelper
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.DigestInputStream
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import org.json.JSONObject
import java.util.zip.ZipInputStream

/** Capture-private durable archive owner, independent of Activity/shutter lifecycle.
 * One staged capture; normal process eviction is recoverable by redelivery or next resume.
 * Android force-stop is not bypassed. No camera or GPU work occurs in this service. */
class Iris27030DiagnosticArchiveService : Service() {
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    private val jobs=HashSet<String>() // main-thread ownership
    private var lastStart=0
    @Volatile private var stopping=false
    private val notifications get()=checkNotNull(getSystemService(NotificationManager::class.java))
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        notifications.createNotificationChannel(NotificationChannel(CHANNEL,"Iris diagnostic archives",NotificationManager.IMPORTANCE_LOW))
    }
    private fun notification(text:String,done:Long=0,total:Long=0):Notification = Notification.Builder(this,CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("Iris Camera diagnostics")
        .setContentText(text).setOnlyAlertOnce(true).setOngoing(true)
        .setProgress(100,if(total>0)(done*100/total).coerceIn(0,100).toInt() else 0,total<=0)
        .build()
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        lastStart=startId
        val id=intent?.getStringExtra(EXTRA)?:Iris27024StageDump.pending(this)?.name
        try{startForeground(NOTIFICATION_ID,notification("Preparing diagnostic archive"))}
        catch(e:Exception){
            if(id!=null&&ID.matches(id)){
                Iris27024StageDump.foregroundStartFailed27070(this,id,"foreground start failed: ${e.message}")
            }
            PLog.w(TAG,"Foreground start failed: ${e.message}");stopSelfResult(startId);return START_NOT_STICKY
        }
        if(id==null||!ID.matches(id)){
            if(jobs.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(startId)}
            return START_NOT_STICKY
        }
        if(jobs.contains(id))return START_REDELIVER_INTENT
        val owner=Any()
        if(!Iris27024StageDump.claimArchive(this,id,owner)){
            if(jobs.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(startId)}
            return START_NOT_STICKY
        }
        if(jobs.add(id))try{worker.execute{
            try{archive(id,owner)}catch(e:Throwable){
                if(!stopping)fail(id,"service setup failed: ${e.message}")
                PLog.w(TAG,"Diagnostic service failed: ${e.message}")
            }
            finally{
                // Release cross-instance ownership even if this Service has been destroyed.
                // UI/service bookkeeping stays on the main thread.
                Iris27024StageDump.releaseArchive(this,id,owner)
                main.post{
                    jobs.remove(id)
                    if(jobs.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(lastStart)}
                    // If ready appeared just as the prior worker was releasing, a duplicate
                    // start may have been ignored. Reconcile after removing the old token.
                    Iris27024StageDump.recoverReleased27070(applicationContext,id)
                }
            }
        }}catch(e:java.util.concurrent.RejectedExecutionException){
            jobs.remove(id)
            Iris27024StageDump.releaseArchive(this,id,owner)
            Iris27024StageDump.foregroundStartFailed27070(this,id,"archive executor rejected")
            if(jobs.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(startId)}
            return START_NOT_STICKY
        }
        return START_REDELIVER_INTENT
    }
    // Drain any submitted runnable so its ownership-finally always executes.
    // checkRunning() observes stopping before any further provider work.
    override fun onDestroy(){stopping=true;worker.shutdown();super.onDestroy()}
    override fun onTimeout(startId:Int,fgsType:Int){stopping=true;worker.shutdown();stopSelf()}
    private fun archive(id:String,owner:Any){
        val dir=File(Iris27024StageDump.root(this),id);val ready=File(dir,".ready")
        val path="diagnostics/$id.zip";val partial="diagnostics/$id.incomplete.zip"
        val deadline=SystemClock.elapsedRealtime()+ARCHIVE_TIMEOUT_MS
        var phase="staging";var done=0L;var total=0L;var lastReport=0L
        var committed=false
        val power=checkNotNull(getSystemService(PowerManager::class.java))
        val wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"IrisCamera:DiagnosticArchive")
        fun checkRunning(){check(!stopping&&!Thread.currentThread().isInterrupted&&SystemClock.elapsedRealtime()<deadline){"diagnostic deadline/interrupted"}}
        fun progress(force:Boolean=false){
            val now=SystemClock.elapsedRealtime()
            if(force||now-lastReport>=5000L){
                PLog.i(TAG,"$phase $path bytes=$done/$total activeCaptures=${Iris27024StageDump.activeCaptures()}")
                runCatching{notifications.notify(NOTIFICATION_ID,notification("$phase diagnostics",done,total))};lastReport=now
            }
        }
        fun checkpoint(){
            val stop=minOf(deadline,SystemClock.elapsedRealtime()+BUSY_TIMEOUT_MS)
            while(Iris27024StageDump.activeCaptures()>0){checkRunning();check(SystemClock.elapsedRealtime()<stop){"capture busy timeout"};Thread.sleep(100)}
            checkRunning();progress()
        }
        try{
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            wake.acquire(ARCHIVE_TIMEOUT_MS+1000L)
            while(!ready.isFile){
                checkRunning()
                // A restarted process has no in-flight capture. Never package incomplete data.
                if(!dir.isDirectory||!Iris27024StageDump.captureOwns27070(id))return
                Thread.sleep(150)
            }
            check(ready.readText()==id&&File(dir,"replay.json").isFile){"invalid staged manifest"}
            // The marker is published only after capture terminal. Wait for that owner
            // to release even if a service redelivery observed the rename first.
            while(Iris27024StageDump.captureOwns27070(id)){checkRunning();Thread.sleep(100)}
            checkpoint()
            val storage=File(dir,".destination").readText()
            val manifest=JSONObject(File(dir,"replay.json").readText());check(manifest.getString("captureId")==id)
            val oldFinal=SimpleStorageHelper.findDiagnosticArchive(this,storage,path)
            val digestFile=File(dir,".zipsha")
            if(oldFinal!=null){
                check(digestFile.isFile){"existing final ZIP has no commit digest"}
                val actual=checkNotNull(contentResolver.openInputStream(oldFinal)).use{Iris27070ArchiveIntegrity.sha256(it){checkpoint()}}
                check(actual==digestFile.readText()){ "existing final ZIP digest mismatch" };cleanupPartial27070(this,id,storage);committed=true;return
            }
            cleanupPartial27070(this,id,storage)
            val raw=manifest.getJSONArray("raw");val rasters=manifest.getJSONArray("pipelineEntries")
            val names=linkedSetOf<String>();val dngs=ArrayList<File>()
            check(raw.length() in 1..8);val timestamps=HashSet<Long>();var refs=0;var normals=0
            val dngTasks=ArrayList<Callable<File>>()
            for(i in 0 until raw.length()){
                val e=raw.getJSONObject(i);check(e.getString("captureId")==id&&timestamps.add(e.getLong("timestampNs")))
                if(e.getBoolean("reference"))refs++;if(e.getString("role")=="NORMAL")normals++
                val input=File(dir,e.getString("rawFile"));val tags=File(dir,e.getString("tagFile"));val output=File(dir,e.getString("name"));check(listOf(input,tags,output).all{it.parentFile==dir})
                check(names.add(output.name))
                val rawHash=e.getString("rawSha256")
                dngTasks.add(Callable<File>{
                    checkRunning()
                    check(Iris27070ArchiveIntegrity.sha256(input){checkRunning()}==rawHash)
                    Iris27070LosslessDng.encode(input,tags,output){checkRunning()}
                    output
                })
            }
            check(refs==1&&normals==minOf(3,manifest.getInt("normalCaptured"))&&raw.length()-normals==manifest.getInt("auxDeliveredToSpool"))
            // Independent strip encoders are bounded to two workers. All workers are joined
            // before archive admission, failure cleanup or capture ownership release.
            phase="Compressing lossless DNGs (${dngTasks.size})";progress(true);checkpoint()
            val encoders=Executors.newFixedThreadPool(minOf(2,dngTasks.size))
            try{for(future in encoders.invokeAll(dngTasks))dngs.add(future.get())}
            finally{
                encoders.shutdownNow()
                var interrupted=false
                while(!encoders.isTerminated){try{encoders.awaitTermination(1,TimeUnit.SECONDS)}catch(e:InterruptedException){interrupted=true}}
                if(interrupted)Thread.currentThread().interrupt()
            }
            val stageFiles=ArrayList<File>();val stageHashes=HashMap<File,String>();var offset=0L
            val logicalNames=HashSet<String>();val canonical=HashMap<String,Triple<Long,Long,String>>()
            for(i in 0 until rasters.length()){
                val e=rasters.getJSONObject(i);val f=File(dir,e.getString("name"));check(f.parentFile==dir&&logicalNames.add(f.name))
                val spec=Triple(e.getLong("offset"),e.getLong("length"),e.getString("sha256"))
                if(e.has("aliasOf")){check(canonical[e.getString("aliasOf")]==spec&&!f.exists()){ "invalid stage alias" };continue}
                check(spec.first==offset&&f.length()==spec.second&&f.isFile)
                // Verify the bytes in the same read that supplies the ZIP, not a separate full raster pass.
                stageHashes[f]=spec.third;offset+=f.length();stageFiles.add(f);canonical[f.name]=spec
            }
            check(offset==manifest.getLong("pipelineBytes")&&offset>0L)
            val support=listOf(File(dir,"replay.json"),File(dir,"diagnostics.txt"),File(dir,"output.jpg"))
            check(Iris27070ArchiveIntegrity.sha256(support[1])==manifest.getString("diagnosticsSha256")&&Iris27070ArchiveIntegrity.sha256(support[2])==manifest.getString("outputSha256"))
            check(JSONObject(support[1].readText()).getString("captureId")==id)
            // Keep the original capture manifest and small replay settings, but never pack
            // the capture-specific full-resolution intermediate stream into the upload ZIP.
            // The original scratch files remain owned until the same verified publication barrier.
            val small=ArrayList<Pair<String,File>>()
            val smallHashes=HashMap<String,String>()
            val omitted=org.json.JSONArray();val included=org.json.JSONArray()
            for(i in 0 until rasters.length()){
                val e=rasters.getJSONObject(i);val name=e.getString("name");val layout=e.getString("layout")
                val keep=name.endsWith("_replay_gain_footprint27074.bin") || layout=="UTF-8" ||
                    (e.getLong("length")<=262144 && listOf("GL ROI","ARGB8888","bitmap","original file bytes").none{layout.startsWith(it)})
                if(keep){
                    val backing=File(dir,e.optString("aliasOf",name));check(backing in stageFiles)
                    check(backing.length()==e.getLong("length"))
                    small.add(name to backing);smallHashes[name]=e.getString("sha256");included.put(name)
                }else omitted.put(name)
            }
            // Missing optional device evidence is explicitly recorded, not represented as a
            // successful exact replay. Keep the actual RAW/JPEG capture even on unsupported routes.
            val missingEvidence=org.json.JSONArray()
            for(suffix in listOf("replay_render_controls27074","replay_ltm_controls27074","replay_gain_footprint27074","replay_gain_footprint27074_identity")){
                if(small.count{it.first.endsWith("_${suffix}.bin")}!=1)missingEvidence.put(suffix)
            }
            val lightBytes=JSONObject().put("schema",1).put("captureId",id)
                .put("includedSettings",included).put("omittedStages",omitted)
                .put("missingDeviceEvidence",missingEvidence).put("renderingCertified",false).toString().toByteArray(Charsets.UTF_8)
            total=(dngs+support).sumOf{it.length()}+small.sumOf{it.second.length()}+lightBytes.size;done=0
            phase="Writing ZIP";progress(true);checkpoint()
            val target=checkNotNull(SimpleStorageHelper.createDiagnosticArchive(this,storage,partial))
            Iris27024StageDump.durableText27070(File(dir,".partialUri"),target.toString())
            val digest=MessageDigest.getInstance("SHA-256");val chunk=ByteArray(1024*1024)
            checkNotNull(contentResolver.openOutputStream(target,"wt")).use{provider->
                ZipOutputStream(DigestOutputStream(provider,digest).buffered(256*1024)).use{zip->
                    fun copy(f:File,expectedHash:String?=null){
                        val checkDigest=if(expectedHash!=null)MessageDigest.getInstance("SHA-256") else null
                        f.inputStream().use{input->while(true){checkpoint();val n=input.read(chunk);if(n<0)break;checkDigest?.update(chunk,0,n);zip.write(chunk,0,n);done+=n}}
                        if(checkDigest!=null)check(checkDigest.digest().joinToString(""){"%02x".format(it)}==expectedHash){"stage hash mismatch ${f.name}"}
                    }
                    // DNG SOF3 and JPEG are already compressed: use uncompressed DEFLATE blocks
                    // (standard ZIP CRC/data descriptors), not expensive nested compression.
                    zip.setLevel(Deflater.NO_COMPRESSION)
                    for(f in dngs){zip.putNextEntry(ZipEntry(f.name));copy(f);zip.closeEntry()}
                    zip.setLevel(1)
                    for((name,f) in small){zip.putNextEntry(ZipEntry("settings/$name"));copy(f,checkNotNull(smallHashes[name]));zip.closeEntry()}
                    zip.putNextEntry(ZipEntry("lightweight.json"));zip.write(lightBytes);done+=lightBytes.size;zip.closeEntry()
                    for(f in support){zip.setLevel(if(f.name=="output.jpg")Deflater.NO_COMPRESSION else Deflater.BEST_SPEED);zip.putNextEntry(ZipEntry(f.name));copy(f);zip.closeEntry()}
                    check(done==total);zip.finish()
                }
            }
            val expected=digest.digest().joinToString(""){"%02x".format(it)}
            phase="Verifying ZIP";done=0;progress(true)
            val expectedNames=names+setOf("replay.json","diagnostics.txt","output.jpg")+
                small.map{"settings/${it.first}"}+"lightweight.json";val seen=HashSet<String>()
            // One provider read verifies both compressed-byte SHA and every entry CRC.
            // Drain the central directory/tail too; ZipInputStream may stop before it.
            val readDigest=MessageDigest.getInstance("SHA-256")
            checkNotNull(contentResolver.openInputStream(target)).use{input->
                val sealedInput=DigestInputStream(input.buffered(256*1024),readDigest)
                ZipInputStream(sealedInput).use{zip->
                    while(true){val entry=zip.nextEntry?:break;check(entry.name in expectedNames&&seen.add(entry.name));while(true){checkpoint();if(zip.read(chunk)<0)break};zip.closeEntry()}
                    while(true){checkpoint();if(sealedInput.read(chunk)<0)break}
                }
            };check(seen==expectedNames)
            check(readDigest.digest().joinToString(""){"%02x".format(it)}==expected){"partial ZIP digest mismatch"}
            Iris27024StageDump.durableText27070(digestFile,expected)
            val published=SimpleStorageHelper.publishDiagnosticArchive(this,storage,target,path)
            check(checkNotNull(contentResolver.openInputStream(published)).use{Iris27070ArchiveIntegrity.sha256(it){checkpoint()}}==expected)
            committed=true;PLog.i(TAG,"Saved $path capture=$id");progress(true)
        }catch(e:Throwable){
            // Do not delete a possibly committed final ZIP after an interruption.
            // Its sealed digest is reconciled before any future partial is created.
            if(stopping){PLog.w(TAG,"Archive deferred capture=$id phase=$phase: ${e.message}")}
            else fail(id,"$phase bytes=$done/$total: ${e.message}")
        }finally{
            // Retain ready stage files until verified publication. A failed/partial URI is removed above.
            if(committed||(!ready.isFile&&!Iris27024StageDump.captureOwns27070(id)))Iris27024StageDump.retireScratch27070(dir)
            if(wake.isHeld)wake.release()
        }
    }
    private fun fail(id:String,reason:String){
        if(!Iris27024StageDump.captureOwns27070(id)){
            cleanupFailed27070(this,id)
            Iris27024StageDump.reportFailure27070(this,id,reason)
            runCatching{notifications.notify(NOTIFICATION_ID+1,Notification.Builder(this,CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Iris diagnostic dump failed")
                .setContentText(reason.take(180)).setAutoCancel(true).build())}
        }
    }
    companion object{
        internal fun cleanupPartial27070(context:Context,id:String,storage:String){
            val dir=File(Iris27024StageDump.root(context),id)
            val named=SimpleStorageHelper.findDiagnosticArchive(context,storage,"diagnostics/$id.incomplete.zip")
            if(named!=null)check(context.contentResolver.delete(named,null,null)>0){"partial archive deletion failed"}
            // The durable destination permits recovery even if death occurred between
            // provider insertion and URI journaling. The final path is never removed here.
            File(dir,".partialUri").delete()
        }
        internal fun cleanupFailed27070(context:Context,id:String){
            require(ID.matches(id));val dir=File(Iris27024StageDump.root(context),id)
            // Only exact capture-owned names in the frozen destination may be deleted.
            // Keep a tiny tombstone on provider failures; it will not block later captures.
            val storage=runCatching{File(dir,".destination").readText()}.getOrNull()
            val expected=runCatching{File(dir,".zipsha").takeIf{it.isFile}?.readText()}.getOrNull()
            val cleanup=runCatching{if(storage!=null)cleanupOwned27070(context,id,storage,expected)}
            if(cleanup.isSuccess){Iris27024StageDump.retireScratch27070(dir);return}
            // A revoked provider grant cannot be repaired by the application. Persist
            // only the destination, ID and commit digest; drop all capture bytes.
            val journal=File(Iris27024StageDump.root(context),"cleanup-$id")
            if(storage!=null)runCatching{Iris27024StageDump.durableText27070(journal,JSONObject().put("destination",storage).put("digest",expected?:"").toString())}
            Iris27024StageDump.retireScratch27070(dir)
            PLog.w(TAG,"$id provider cleanup deferred: ${cleanup.exceptionOrNull()?.message}")
        }
        private fun cleanupOwned27070(context:Context,id:String,storage:String,expected:String?){
            cleanupPartial27070(context,id,storage)
            val final=SimpleStorageHelper.findDiagnosticArchive(context,storage,"diagnostics/$id.zip")
            if(final!=null){
                val valid=!expected.isNullOrEmpty()&&checkNotNull(context.contentResolver.openInputStream(final)).use{Iris27070ArchiveIntegrity.sha256(it){}}==expected
                if(!valid)check(context.contentResolver.delete(final,null,null)>0){"invalid final archive deletion failed"}
            }
        }
        internal fun retryCleanup27070(context:Context){
            Iris27024StageDump.root(context).listFiles()?.filter{it.isFile&&it.name.startsWith("cleanup-")}.orEmpty().forEach{file->
                val id=file.name.removePrefix("cleanup-")
                if(ID.matches(id))runCatching{val j=JSONObject(file.readText());cleanupOwned27070(context,id,j.getString("destination"),j.optString("digest"));file.delete()}
            }
        }
        private const val TAG="Iris27028Dump"
        private const val EXTRA="iris_diagnostic_job"
        private const val CHANNEL="iris_diagnostic_archive"
        private const val NOTIFICATION_ID=27030
        private const val ARCHIVE_TIMEOUT_MS=1_800_000L
        private const val BUSY_TIMEOUT_MS=120_000L
        private val ID=Regex("27070-[0-9]+-[0-9a-f-]{36}")
        internal fun request(context:Context,id:String):Boolean = try{
            context.startForegroundService(Intent(context,Iris27030DiagnosticArchiveService::class.java).putExtra(EXTRA,id));true
        }catch(e:Exception){PLog.w(TAG,"Archive service start deferred until camera resume: ${e.message}");false}
        @JvmStatic fun resumePending(context:Context){Iris27024StageDump.resumePending(context)}
    }
}
