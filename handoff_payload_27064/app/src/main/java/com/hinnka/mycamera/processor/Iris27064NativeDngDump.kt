package com.hinnka.mycamera.processor

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import com.hinnka.mycamera.processor.experimentc.Iris26975COriginalRawBurst
import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Opt-in native DNG validation path, independent of the legacy archive reservation.
 * Never passes HAL Images or spool buffers into the background writer. */
internal class Iris27064NativeDngDump private constructor(
    private val context: Context,
    private val lease: Iris27064DngDumpCore.Lease,
    private val characteristics: CameraCharacteristics,
    private val records: List<Record>,
    private val manifest: JSONObject,
    private val orientation: Int,
) {
    private data class Record(val name: String, val file: File, val sha: String,
                              val size: Size, val result: CaptureResult)
    @Volatile private var transferred = false
    fun diagnosticContext() = com.hinnka.mycamera.processor.experimentc.original129.utils.DngCaptureDiagnostics.context(lease.id)
    fun captureLog(bytes: ByteArray) {
        runCatching { manifest.put("capture_log",bytes.toString(Charsets.UTF_8)) }.onFailure { Log.e(TAG,"capture log",it) }
    }
    fun mergeAudit(text: String) { runCatching { manifest.put("fusion_audit", text) }.onFailure { Log.e(TAG,"fusion audit",it) } }
    fun renderingAudit(text: String) { runCatching { manifest.put("rendering_audit", text) }.onFailure { Log.e(TAG,"render audit",it) } }
    fun publish(jpeg: Uri) {
        if (transferred) return
        try {
            // Use the actual committed provider name, not a predicted display name.
            val resolver = context.contentResolver
            val actualName = resolver.query(jpeg, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: error("committed JPEG name unavailable")
            require(actualName.matches(Regex("[A-Za-z0-9][A-Za-z0-9_. ()-]*\\.jpg", RegexOption.IGNORE_CASE)))
            manifest.put("jpeg", actualName).put("jpeg_uri", jpeg.toString())
            transferred = true
            try { worker.execute {
                var published = false
                try { archive(jpeg, actualName); published = true }
                catch (t: Throwable) { Log.e(TAG,"DNG archive failed ${lease.id}; sealed ZIP retained for next process recovery if available",t) }
                finally { runCatching { lease.release(!published) }.onFailure { Log.e(TAG,"DNG cleanup failed ${lease.id}",it) } }
            } } catch (t: Throwable) { transferred = false; throw t }
        } catch (t: Throwable) { Log.e(TAG,"DNG archive not queued ${lease.id}",t) }
    }
    fun discardUnlessTransferred() {
        if (!transferred) runCatching { lease.close() }.onFailure { Log.e(TAG,"DNG cleanup failed ${lease.id}",it) }
    }
    @android.annotation.TargetApi(29)
    private fun archive(jpeg: Uri, actualName: String) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        val resolver = context.contentResolver
        val jpegHash = checkNotNull(resolver.openInputStream(jpeg)).use(Iris27064DngDumpCore::sha)
        manifest.put("jpeg_sha256", jpegHash)
        val partial = File(lease.directory,"archive.partial")
        FileOutputStream(partial).use { file ->
            // Finish/flush ZIP before syncing; do not close the file until after sync.
            val zip = ZipOutputStream(file.buffered(256 * 1024))
            try {
                    zip.setLevel(3)
                    for (record in records) {
                        // The original physical result and physical characteristics are retained,
                        // not the shutter-time AWB or a synthetic normalized capture result.
                        check(record.file.inputStream().use(Iris27064DngDumpCore::sha) == record.sha)
                        zip.putNextEntry(ZipEntry(record.name))
                        DngCreator(characteristics,record.result).use { dng ->
                            dng.setOrientation(orientation)
                            dng.setDescription("capture_id=${lease.id} witness=${record.name} raw_sha256=${record.sha}")
                            val rawDigest = MessageDigest.getInstance("SHA-256")
                            DigestInputStream(record.file.inputStream().buffered(256 * 1024),rawDigest).use { raw ->
                                dng.writeInputStream(zip,record.size,raw,0L)
                                check(raw.read() == -1 && Iris27064DngDumpCore.hex(rawDigest.digest()) == record.sha) { "native input did not consume exact staged sensor samples" }
                            }
                        }
                        zip.closeEntry()
                    }
                    zip.putNextEntry(ZipEntry("manifest.json")); zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8)); zip.closeEntry()
                zip.finish(); zip.flush(); file.fd.sync()
            } finally { zip.close() }
        }
        val ready = Iris27064DngDumpCore.sealArchive(lease.directory,
            actualName.substringBeforeLast('.') + "_" + lease.id + ".zip",partial)
        publishReady(context,ready)
        Log.i(TAG,"DNG diagnostic saved id=${lease.id} jpeg=$actualName")
    }
    companion object {
        private const val TAG = "Iris27064DngDump"
        const val KEY = "pref_iris_27064_native_dng_trial"
        private val worker = Executors.newSingleThreadExecutor()
        private const val PATH = "Download/Iris/diagnostics/"
        private var recoveryScheduled = false
        // This app has a single process. Snapshot abandoned leases before the
        // first new reservation; never enumerate/delete live capture leases.
        @Synchronized private fun recoverOnce(context: Context, root: File) {
            if (recoveryScheduled) return
            val abandoned = Iris27064DngDumpCore.orphanDirectories(root)
            worker.execute {
                for (dir in abandoned) {
                    try {
                        val ready = Iris27064DngDumpCore.readReady(dir)
                        if (ready != null) {
                            publishReady(context,ready)
                            Log.i(TAG,"Recovered completed diagnostic ${dir.name}")
                        } else Log.e(TAG,"Interrupted before native ZIP seal: ${dir.name}; cannot recover volatile Camera2 metadata")
                        check(dir.deleteRecursively())
                    } catch (t: Throwable) { Log.e(TAG,"Diagnostic recovery retained ${dir.name}",t) }
                }
            }
            recoveryScheduled = true
        }
        @android.annotation.TargetApi(29)
        private fun publishReady(context: Context, ready: Iris27064DngDumpCore.Ready) {
            val resolver = context.contentResolver
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME}=?"
            val args = arrayOf(ready.name,PATH,context.packageName)
            var existing: Uri? = null
            var pending = false
            // Include our own pending rows, allowing idempotent retry after a
            // process death between provider insert/write/commit/cleanup.
            @Suppress("DEPRECATION")
            val query = MediaStore.setIncludePending(collection)
            checkNotNull(resolver.query(query,arrayOf(MediaStore.MediaColumns._ID,MediaStore.MediaColumns.IS_PENDING),selection,args,null)).use { c ->
                if (c.moveToFirst()) {
                    existing = android.content.ContentUris.withAppendedId(collection,c.getLong(0))
                    pending = c.getInt(1) != 0
                    check(!c.moveToNext()) { "ambiguous diagnostic archive identity" }
                }
            }
            fun providerMatches(uri: Uri): Boolean = checkNotNull(resolver.openInputStream(uri)).use(Iris27064DngDumpCore::sha) == ready.sha
            if (existing != null && !pending) {
                check(providerMatches(checkNotNull(existing))) { "existing committed diagnostic differs; not overwritten" }
                return
            }
            val target = existing ?: checkNotNull(resolver.insert(collection,ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME,ready.name)
                put(MediaStore.MediaColumns.MIME_TYPE,"application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH,PATH)
                put(MediaStore.MediaColumns.IS_PENDING,1)
            }))
            try {
                checkNotNull(resolver.query(target,arrayOf(MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.IS_PENDING),null,null,null)).use { c ->
                    check(c.moveToFirst()) { "provider diagnostic row unavailable" }
                    if (c.getString(0)!=ready.name) {
                        if (existing==null && c.getInt(1)==1) resolver.delete(target,null,null)
                        error("provider renamed diagnostic archive")
                    }
                }
                // Truncate any partial write left by an interrupted process.
                checkNotNull(resolver.openOutputStream(target,"wt")).use { output ->
                    ready.file.inputStream().use { it.copyTo(output,256*1024) }
                }
                check(providerMatches(target)) { "archive provider readback mismatch" }
                val commit = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) }
                check(resolver.update(target,commit,null,null)==1)
            } catch (t: Throwable) {
                // Keep the local sealed ZIP for retry; do not delete a row whose
                // commit status may have changed across a provider exception.
                throw t
            }
        }
        fun enabled(context: Context): Boolean = runCatching {
            val app = context.applicationContext as? PhotonCamera ?: return false
            app.settingsManager.getBoolean(SettingsManager.SCOPE_GLOBAL,KEY,false)
        }.getOrDefault(false)
        private fun awb(result: CaptureResult): JSONObject = JSONObject()
            .put("timestamp_ns",result.get(CaptureResult.SENSOR_TIMESTAMP))
            .put("frame",result.frameNumber)
            .put("gains",result.get(CaptureResult.COLOR_CORRECTION_GAINS)?.toString())
            .put("neutral",result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)?.let { JSONArray(it.map { r -> r.toString() }) })
            .put("ccm",result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)?.toString())
            .put("awb_mode",result.get(CaptureResult.CONTROL_AWB_MODE))
            .put("awb_state",result.get(CaptureResult.CONTROL_AWB_STATE))
        private fun json(values: FloatArray) = JSONArray(values.map { it.toDouble() })
        private fun validateGeometry(ch: CameraCharacteristics, f: Iris26975COriginalRawBurst.Frame) {
            val raw = Size(f.rawWidth,f.rawHeight)
            val full = ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val active = ch.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
            // Android's DngCreator derives the DNG geometry from sensor metadata.
            // Arbitrarily cropped mosaics must not be labelled calibrated full-frame DNGs.
            check(f.cropLeft == 0 && f.cropTop == 0 && f.rawWidth == f.sensorWidth && f.rawHeight == f.sensorHeight &&
                (raw == full || (active != null && raw.width == active.width() && raw.height == active.height()))) {
                "unsupported native DNG sensor geometry: $raw full=$full active=$active crop=${f.cropLeft},${f.cropTop}"
            }
        }
        fun stage(context: Context, burst: Iris26975COriginalRawBurst, displayName: String,
                  shutterMillis: Long, rotationDegrees: Int, settings: JSONObject): Iris27064NativeDngDump? {
            val app = context.applicationContext as? PhotonCamera ?: return null
            if (!enabled(context)) return null
            var lease: Iris27064DngDumpCore.Lease? = null
            try {
                check(Build.VERSION.SDK_INT >= 29) { "native diagnostic ZIP needs pending MediaStore rows" }
                val normal = Iris27064DngDumpCore.selectNormal(burst.frames.map { it.metadata.sensorTimestampNs },burst.referenceTimestampNs)
                val chosen = normal.map { it to burst.frames[it] } + burst.auxiliaryFrames27020.mapIndexed { i,f -> (burst.frames.size+i) to f }
                val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val ch = manager.getCameraCharacteristics(burst.physicalCameraId)
                chosen.forEach { validateGeometry(ch,it.second) }
                val root = File(app.noBackupFilesDir,"iris27064_native_dng_trial")
                recoverOnce(app,root)
                val held = Iris27064DngDumpCore.Lease.open(root,chosen.sumOf { it.second.rawByteCount.toLong() })
                lease = held
                val orientation = when(rotationDegrees) { 0 -> 1; 90 -> 6; 180 -> 3; 270 -> 8; else -> error("orientation") }
                val descriptions = JSONArray()
                val records = chosen.map { (index,f) ->
                    val m = f.metadata; val r = f.physicalCaptureResult
                    val role = f.auxiliaryRole27020?.name ?: "NORMAL"
                    val name = "${role}_${m.frameNumber}"
                    val (file,sha) = held.stage(name,f.raw16(),f.rawByteCount)
                    val noise = m.copyCanonicalNoiseForAudit()
                    descriptions.put(JSONObject().put("name","$name.dng").put("role",role).put("original_index",index)
                        .put("timestamp_ns",m.sensorTimestampNs).put("frame",m.frameNumber).put("exposure_ns",m.exposureTimeNs)
                        .put("iso",m.sensitivityIso).put("minimum_iso",m.minimumSensitivityIso).put("maximum_analog_iso",m.maximumAnalogSensitivityIso).put("physical_camera_id",m.physicalCameraId).put("raw_sha256",sha)
                        .put("width",f.rawWidth).put("height",f.rawHeight).put("sensor_width",f.sensorWidth).put("sensor_height",f.sensorHeight)
                        .put("crop_left",f.cropLeft).put("crop_top",f.cropTop).put("packed_row_stride_bytes",f.rawWidth*2)
                        .put("cfa",m.cfaPattern).put("white",m.sensorWhiteLevel).put("black_canonical",json(m.copyCanonicalBlackForAudit()))
                        .put("dynamic_black",r.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)?.let(::json))
                        .put("dynamic_white",r.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL))
                        .put("wb_canonical",json(m.copyCanonicalWbForAudit())).put("awb",awb(r))
                        .put("shot_noise",json(noise.first)).put("read_noise",json(noise.second))
                        .put("focus_diopters",m.focusDistanceDiopters.takeIf { it.isFinite() }?.toDouble())
                        .put("lens_state",m.lensState).put("rolling_shutter_ns",m.rollingShutterSkewNs)
                        .put("scaler_crop",r.get(CaptureResult.SCALER_CROP_REGION)?.toString())
                        .put("lens_shading",r.get(CaptureResult.STATISTICS_LENS_SHADING_CORRECTION_MAP)?.let { map ->
                            JSONObject().put("columns",map.columnCount).put("rows",map.rowCount)
                                .put("gains",json(FloatArray(map.gainFactorCount).also { map.copyGainFactors(it,0) }))
                        }))
                    Record("$name.dng",file,sha,Size(f.rawWidth,f.rawHeight),r)
                }
                val data = JSONObject().put("schema","iris27064_native_dng_trial_v1").put("capture_id",held.id)
                    .put("expected_jpeg",displayName).put("shutter_time_ms",shutterMillis).put("physical_camera_id",burst.physicalCameraId)
                    .put("reference_timestamp_ns",burst.referenceTimestampNs).put("reference_frame",burst.reference.metadata.frameNumber)
                    .put("normal_delivered",burst.frames.size).put("normal_witnesses",normal.size)
                    .put("aux_delivered",burst.auxiliaryFrames27020.size).put("aux_capture_audit",burst.auxiliaryAudit27021)
                    .put("coverage_limitation","Three NORMAL witnesses maximum; all pre-fusion admitted auxiliaries including fusion rejects; acquisition-rejected or missing pairs are not available in this trial.")
                    .put("sensor_orientation",ch.get(CameraCharacteristics.SENSOR_ORIENTATION)).put("dng_orientation",orientation)
                    .put("pixel_array",ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.toString())
                    .put("active_array",ch.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)?.toString())
                    .put("lsc_already_applied",ch.get(CameraCharacteristics.SENSOR_INFO_LENS_SHADING_APPLIED))
                    .put("shutter_wb_source",if(burst.shutterWb27063==null) "NORMAL_FALLBACK" else "PHYSICAL_SHUTTER_PREVIEW")
                    .put("shutter_wb",awb(burst.shutterWb27063 ?: burst.reference.physicalCaptureResult))
                    .put("settings",settings).put("frames",descriptions)
                return Iris27064NativeDngDump(app,held,ch,records,data,orientation)
            } catch (t: Throwable) {
                runCatching { lease?.close() }; Log.e(TAG,"DNG diagnostic stage failed for $displayName",t); return null
            }
        }
    }
}
