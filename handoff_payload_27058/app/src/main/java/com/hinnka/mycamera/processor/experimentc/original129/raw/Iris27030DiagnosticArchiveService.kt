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
import android.net.Uri
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import com.particlesdevs.photoncamera.util.SimpleStorageHelper
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors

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
                Iris27024StageDump.noteArchiveFailure(this,id,"foreground start failed: ${e.message}")
                Iris27024StageDump.release(id)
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
                Iris27024StageDump.noteArchiveFailure(this,id,"service setup failed: ${e.message}",owner)
                PLog.w(TAG,"Diagnostic service failed: ${e.message}")
            }
            finally{
                // Release cross-instance ownership even if this Service has been destroyed.
                // UI/service bookkeeping stays on the main thread.
                Iris27024StageDump.releaseArchive(id,owner)
                main.post{
                    jobs.remove(id)
                    if(jobs.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelfResult(lastStart)}
                }
            }
        }}catch(e:java.util.concurrent.RejectedExecutionException){
            jobs.remove(id)
            Iris27024StageDump.noteArchiveFailure(this,id,"archive executor rejected",owner)
            Iris27024StageDump.releaseArchive(id,owner)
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
        val path="diagnostics/$id.zip"
        val deadline=SystemClock.elapsedRealtime()+ARCHIVE_TIMEOUT_MS
        var uri:Uri?=null;var phase="staging";var done=0L;var total=0L;var lastReport=0L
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
                if(!dir.isDirectory||Iris27024StageDump.activeCaptures()==0)return
                Thread.sleep(150)
            }
            if(File(dir,".failed").isFile)return
            check(ready.readText()==id&&File(dir,"manifest.txt").isFile){"invalid staged manifest"}
            checkpoint()
            val files=checkNotNull(dir.listFiles()).filter{it.isFile&&!it.name.startsWith(".")}.sortedBy{it.name}
            check(files.isNotEmpty());total=files.sumOf{it.length()}
            // Capture has terminated (published or explicitly failed) and released GPU ownership.
            // Stream a standard ZIP directly to the chosen Iris folder; no second
            // on-device archive scratch copy. Low-level lossless DEFLATE supports streaming
            // entry CRC/size without a separate pre-read of every lossless payload.
            phase="Writing ZIP";progress(true);checkpoint()
            val target=checkNotNull(SimpleStorageHelper.getOrCreateIrisFileUri(this,path,"application/zip",true)){"diagnostic storage URI unavailable"}
            uri=target
            val digest=MessageDigest.getInstance("SHA-256")
            val chunk=ByteArray(1024*1024)
            var written=0L
            checkNotNull(contentResolver.openOutputStream(target,"w")){"diagnostic storage stream unavailable"}.use{provider->
                val counter=object:FilterOutputStream(provider){
                    override fun write(b:Int){out.write(b);written++}
                    override fun write(b:ByteArray,off:Int,len:Int){out.write(b,off,len);written+=len}
                }
                ZipOutputStream(DigestOutputStream(counter,digest).buffered(256*1024)).use{zip->
                    zip.setLevel(1)
                    for(f in files){
                        checkpoint()
                        val fullRawWitness27058 = f.name.contains("_selected_raw_") && f.name.endsWith("_full.bin")
                        zip.setLevel(if(fullRawWitness27058)6 else 1)
                        zip.putNextEntry(ZipEntry(f.name))
                        f.inputStream().use{input->while(true){checkpoint();val n=input.read(chunk);if(n<0)break;zip.write(chunk,0,n);done+=n}}
                        zip.closeEntry()
                    }
                    check(done==total){"archive input size mismatch"};zip.finish()
                }
            }
            check(written>0){"empty published ZIP"};val expected=digest.digest();total=written
            // Provider close alone is not publication proof: read actual persisted bytes.
            phase="Verifying";done=0;progress(true)
            val actual=MessageDigest.getInstance("SHA-256")
            checkNotNull(contentResolver.openInputStream(target)){"diagnostic archive cannot be read"}.use{input->while(true){checkpoint();val n=input.read(chunk);if(n<0)break;actual.update(chunk,0,n);done+=n}}
            check(done==total&&actual.digest().contentEquals(expected)){"published archive integrity"}
            committed=true;PLog.i(TAG,"Saved $path bytes=$total uri=$target");progress(true)
        }catch(e:Throwable){
            uri?.let{runCatching{contentResolver.delete(it,null,null)}}
            Iris27024StageDump.noteArchiveFailure(this,id,"$phase bytes=$done/$total: ${e.message}",owner)
            PLog.w(TAG,"Archive retained phase=$phase bytes=$done/$total: ${e.message}")
        }finally{
            // Retain ready stage files until verified publication. A failed/partial URI is removed above.
            if(committed||(!ready.isFile&&Iris27024StageDump.activeCaptures()==0))dir.deleteRecursively()
            if(wake.isHeld)wake.release()
        }
    }
    companion object{
        private const val TAG="Iris27028Dump"
        private const val EXTRA="iris_diagnostic_job"
        private const val CHANNEL="iris_diagnostic_archive"
        private const val NOTIFICATION_ID=27030
        private const val ARCHIVE_TIMEOUT_MS=600_000L
        private const val BUSY_TIMEOUT_MS=120_000L
        private val ID=Regex("(?:2703[0123456789]|2704[0123456])-[0-9]+-[0-9a-f-]{36}")
        internal fun request(context:Context,id:String):Boolean = try{
            context.startForegroundService(Intent(context,Iris27030DiagnosticArchiveService::class.java).putExtra(EXTRA,id));true
        }catch(e:Exception){PLog.w(TAG,"Archive service start deferred until camera resume: ${e.message}");false}
        @JvmStatic fun resumePending(context:Context){Iris27024StageDump.resumePending(context)}
    }
}
