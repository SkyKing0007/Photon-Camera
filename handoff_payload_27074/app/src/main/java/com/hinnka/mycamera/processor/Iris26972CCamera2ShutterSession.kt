package com.hinnka.mycamera.processor

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.util.Log
import com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract
import com.particlesdevs.photoncamera.processing.experimentc.Iris26975COutputGeometry
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Independent C-only Camera2 shutter callbacks. No A/B processing,
 * legacy JPEG owner, synthetic RAW or YUV fallback is used.
 *
 * A shutter may own exact timestamp/physical-result pairs transferred from the
 * existing bounded pre-shutter RAW ring. Their reference timestamp freezes
 * the donor burst; otherwise the first new C CaptureStarted is the reference.
 * Only exact real Camera2 image/result pairs are admitted.
 * Every unmatched queued preview RAW Image is promptly closed. Image/result
 * callbacks can arrive in either order and are joined by physical timestamp.
 * All failures produce a terminal callback; no partial/black gallery row.
 */
class Iris26972CCamera2ShutterSession @JvmOverloads constructor(
    context: Context,
    private val manager: CameraManager,
    private val logicalId: String,
    private val physicalId: String,
    private val selectedLensId: String,
    private val frameCount: Int,
    private val night: Boolean,
    rawReader: ImageReader,
    private val orientationDegrees: Int,
    private val shutterMillis: Long,
    private val terminal: Terminal,
    private val preShutterImages: List<Iris27063CPreviewRaw> = emptyList(),
    private val preShutterTotals: List<TotalCaptureResult> = emptyList(),
    private val outputGeometry: Iris26975COutputGeometry? = null,
    // Actual Iris-selected SS*ISO, before Camera2 HAL rounds the request.
    // Never substitute preview AE / a guessed desired product.
    private val desiredExposureProduct: Double = Double.NaN,
    private val previewTicket: com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket,
    private val captureExposureCompensationEv: Float,
    private val donorGeometry: com.hinnka.mycamera.processor.experimentc.Iris26977CPhysicalGeometry.Frozen,
    private val rawSaver: Int = 0,
    private val hdrSnapshot27061: Boolean = false,
    private val shutterWb27063: CaptureResult? = null,
    private val diagnosticAtShutter27070: Boolean = false,
    private val analogIsoLimit27074: Int = 0,
) : AutoCloseable {
    fun interface Terminal {
        fun onTerminal(uri: Uri?, error: String?)
    }

    private val displayName = com.particlesdevs.photoncamera.processing.ImagePath.generateNewFileName("IMG") + ".jpg"
    private val component = "26972 C independent Camera2 shutter"
    private val traceTag = "Iris26974C"
    private val applicationContext = context.applicationContext
    private val diagnosticId27070 = if(!night&&rawSaver!=2&&diagnosticAtShutter27070) "27070-$shutterMillis-${java.util.UUID.randomUUID()}" else null
    private var diagnosticAdmitted27070=false
    fun armDiagnostics27070(){
        diagnosticId27070?.let{check(com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump.reserve27070(applicationContext,it)){"previous diagnostic capture owns shutter"};diagnosticAdmitted27070=true}
    }
    private val offDng = if (rawSaver != 0) Iris26986COffDng.freeze(applicationContext,
        manager.getCameraCharacteristics(physicalId), rawSaver) else null
    // Freeze only the C OFF JPEG overlay preference at shutter ownership. DNG-only does not read it.
    private val frozenWatermark = rawSaver != 2 &&
        com.particlesdevs.photoncamera.settings.PreferenceKeys.isShowWatermarkOn()
    private val frozenDenoise1291 = if (!night && rawSaver != 2) com.particlesdevs.photoncamera.settings
        .Iris26998CDenoiseSettings.freeze(applicationContext, selectedLensId) else null
    private val frozenSharpenBands = com.particlesdevs.photoncamera.settings
        .Iris26982CSharpenSettings.freezeSelectedLens(applicationContext, selectedLensId, physicalId)
    private val frozenMasterSharpening = if (!night && rawSaver != 2) com.particlesdevs.photoncamera.settings
        .Iris26982CSharpenSettings.freezeMaster(applicationContext, selectedLensId, physicalId) else 0.20f
    private val frozenContrast27003 = if (!night && rawSaver != 2) com.particlesdevs.photoncamera.settings
        .Iris26982CSharpenSettings.freezeContrast(applicationContext, selectedLensId, physicalId) else floatArrayOf(1f,1f,1f)
    private val frozenShadows27001 = if (!night && rawSaver != 2) com.particlesdevs.photoncamera.processing.processor
        .IrisMotionSettings.currentCOffShadow27001() else 0f
    private val frozenSaturation27005 = if (!night && rawSaver != 2) com.particlesdevs.photoncamera.processing.processor
        .IrisMotionSettings.currentCOffSaturation27005() else 1f
    // Never share a scratch directory between live/closing C sessions. A previous
    // Camera2 GL worker may still be cancelling when a new camera opens.
    private val privateRoot = File(applicationContext.cacheDir, "iris26972c-private")
    private val privateDirectory = File(privateRoot, "session-${UUID.randomUUID()}")
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Iris26972C-Camera2-GL").apply { isDaemon = true }
    }
    private val maxAttempts = frameCount * 3
    private val starts = LongArray(maxAttempts)
    private val startedFrameNumbers = LongArray(maxAttempts)
    private val uniqueStartedFrameNumbers = HashSet<Long>()
    private val results = BooleanArray(maxAttempts)
    private val captured = HashSet<Long>()
    private val rawTickets = com.particlesdevs.photoncamera.processing.experimentc.Iris26976CRawTicketJoin<Image>(
        frameCount, max(1, rawReader.maxImages - 2), { image ->
        try { image.close() } catch (_: Throwable) { /* best effort release; no foreign RAW admission */ }
    }, true)
    // Images arriving before their TotalCaptureResult are held only until the
    // exact physical pair has been checked; no rejected RAW is written to disk.
    private val pendingRaw = LinkedHashMap<Long, Image>()
    private val acceptedTimestamps = HashSet<Long>()
    private val rejectedTimestamps = HashSet<Long>()
    private val pendingRawLimit = max(1, rawReader.maxImages - 3)
    private val icc: ByteArray
    private val preOwnedBytes27063=preShutterImages.sumOf { it.byteCount }
    private val rawByteBudget: Long
    private val rawMemoryBudget: Long
    private var sequenceReady = night // preserve the independent Night completion policy
    private var sequenceEnded = false // partial only after Camera2 sequence completion
    private var readyListener: Runnable? = null
    private var auxiliaryLauncher27020: java.util.function.Consumer<List<com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request>>? = null
    private var auxiliary27020: Iris27020CAuxiliaryRawSpool? = null
    private var auxiliaryDecided27020=false
    private var auxiliarySequenceEnded27020=false
    private var auxiliaryDrainExpired27020=false
    private var hdrReferenceSequenceEnded27047=false
    private var normalSealed27062=false
    private var auxiliaryRawActive27047=false
    private var resumeNormals27047:Runnable?=null
    private val snapshotReference27061:Long = if(hdrSnapshot27061)preShutterTotals.lastOrNull()?.get(CaptureResult.SENSOR_TIMESTAMP) ?: 0L else 0L
    private var hdrNormalPhysical27047:CaptureResult?=if(snapshotReference27061>0L) preShutterTotals.last().let { if(physicalId==logicalId)it else it.physicalCameraResults[physicalId] } else null
    private val allowSnapshotIsoRounding27074 = hdrSnapshot27061 && !night && rawSaver==0 && analogIsoLimit27074>0
    private val exactGroup = com.particlesdevs.photoncamera.processing.experimentc.Iris26980CExactExposureGroup(frameCount,allowSnapshotIsoRounding27074).also { group ->
        if(allowSnapshotIsoRounding27074 && snapshotReference27061>0L) {
            val anchor=checkNotNull(hdrNormalPhysical27047)
            require(anchor.get(CaptureResult.SENSOR_TIMESTAMP)==snapshotReference27061)
            group.pinSnapshotReference(checkNotNull(anchor.get(CaptureResult.SENSOR_EXPOSURE_TIME)),
                checkNotNull(anchor.get(CaptureResult.SENSOR_SENSITIVITY)))
        }
    }
    private var consumedPre27061=0
    private var preStaged27061=false
    private var hdrFocusOnlyRejected27050=false
    private var hdrOtherRejected27050=false
    private var nextStart = 0
    private var nextResult = 0
    private var nextTotalAttempt = 0
    private var shutter: Iris26972CContract.Plan? = null
    private var spool: Iris26972CPhysicalRawSpool? = null
    @Volatile private var state = State.COLLECTING
    @Volatile private var terminalSent = false
    @Volatile private var processingStarted27003Ms = 0L
    // C may have a 100% pre-shutter burst. Never queue its worker before
    // CaptureController installs the independent terminal/sequence fence.
    private var activated = false
    @Volatile private var cancelled = false
    @Volatile private var processingDeadlineExpired = false

    private enum class State { COLLECTING, PROCESSING, FINISHED }

    private fun motion27010(stage: String, details: String, terminal: Boolean = false) {
        com.particlesdevs.photoncamera.util.MotionTrace.experimentC(
            shutterMillis, physicalId, stage, details, terminal)
    }

    init {
        require(frameCount in 2..Iris26972CContract.MAX_NORMAL_FRAMES && logicalId.isNotBlank() &&
            physicalId.isNotBlank() && rawReader.imageFormat == ImageFormat.RAW_SENSOR &&
            rawReader.width in 16..16384 && rawReader.height in 16..16384 &&
            orientationDegrees in listOf(0, 90, 180, 270) && shutterMillis > 0L &&
            desiredExposureProduct.isFinite() && desiredExposureProduct > 0.0 &&
            outputGeometry != null && outputGeometry.rawWidth == rawReader.width &&
            outputGeometry.rawHeight == rawReader.height &&
            outputGeometry.rotation == orientationDegrees) {
            "$component missing real RAW_SENSOR session or frozen capture parameters"
        }
        // Only the first C session in a process can reclaim abandoned scratch
        // from a previous *dead process*. Reclaiming on every session could
        // delete files still in use by an earlier cancelled GPU worker.
        reclaimPreviousProcessWorkspace(privateRoot)
        val required = frameCount.toLong() * rawReader.width * rawReader.height * 2L
        require(required in 1024L..MAX_PRIVATE_BYTES)
        rawByteBudget = required
        rawMemoryBudget = if (night) 0L else {
            val manager = checkNotNull(applicationContext.getSystemService(android.app.ActivityManager::class.java))
            val info = android.app.ActivityManager.MemoryInfo(); manager.getMemoryInfo(info)
            val budget = minOf(MAX_PRIVATE_BYTES, (info.availMem - info.threshold - 256L * 1024L * 1024L + preOwnedBytes27063).coerceAtLeast(0L))
            require(!info.lowMemory && required <= budget) { "$component insufficient available native RAW memory" }
            budget
        }
        require(applicationContext.cacheDir.usableSpace >=
            (if (night) required else 0L) + FREE_SPACE_RESERVE) {
            "$component insufficient output scratch; cancel before exposure"
        }
        require(privateDirectory.mkdir() && privateDirectory.isDirectory &&
            privateDirectory.canWrite()) { "$component no writable isolated private spool" }
        icc = applicationContext.assets.open("iris26972c/sRGB.icc").use { it.readBytes() }
        require(icc.size == 588 && MessageDigest.getInstance("SHA-256")
            .digest(icc).joinToString("") { "%02x".format(it.toInt() and 255) } == ICC_SHA256) {
            "$component missing pinned sRGB ICC; no mislabelled JPEG"
        }
        motion27010("BEGIN", "requested=$frameCount night=$night rawSaver=$rawSaver " +
            "pre=${preShutterImages.size} exposureProduct=$desiredExposureProduct " +
            "ev=$captureExposureCompensationEv size=${rawReader.width}x${rawReader.height}")
        // Already-paired private RAW leases transfer to this shutter. Unstaged
        // leases close on failure; staged leases remain owned by the spool.
        if (!hdrSnapshot27061) stagePreShutter27061()
    }

    private fun closeUnstaged27061(){
        while(consumedPre27061<preShutterImages.size){
            try{preShutterImages[consumedPre27061].close()}catch(_:Throwable){}
            consumedPre27061++
        }
    }

    @Synchronized
    fun stageSnapshot27061():Boolean {
        if(!hdrSnapshot27061 || state!=State.COLLECTING || cancelled)return false
        return try { stagePreShutter27061(); isCollecting() }
        catch(error:Throwable){fail("snapshot RAW staging: ${error.message}");false}
    }

    private fun stagePreShutter27061() {
        check(!preStaged27061);preStaged27061=true
        try {
            require(preShutterImages.size == preShutterTotals.size &&
                preShutterImages.size <= frameCount) {
                "$component invalid pre-shutter RAW/TotalCaptureResult transfer"
            }
            for (index in preShutterImages.indices) {
                val image = preShutterImages[index]
                val total = preShutterTotals[index]
                // C must not accept a historical RAW merely because its
                // timestamp and physical lens match. Reject inherited A/B
                // preview requests with NR/EDGE not provably OFF. This mirrors
                // the controller's early ZSL filter, but makes this isolated
                // Camera2 session fail closed if another caller omits it.
                val cSourceRequest = total.request
                require(cSourceRequest != null &&
                    com.particlesdevs.photoncamera.processing.experimentc
                        .Iris26975COffModePolicy.acceptZslRequest(
                            cSourceRequest.get(CaptureRequest.NOISE_REDUCTION_MODE),
                            cSourceRequest.get(CaptureRequest.EDGE_MODE))) {
                    "$component ZSL RAW producer did not prove HAL NR/EDGE OFF"
                }
                val timestamp = total.get(CaptureResult.SENSOR_TIMESTAMP)
                require(timestamp != null && timestamp > 0L &&
                    timestamp == image.timestamp && total.frameNumber >= 0L &&
                    (index == 0 || timestamp > starts[index - 1])) {
                    "$component stale, unordered or mismatched ZSL RAW/result"
                }
                onStarted(index, timestamp, total.frameNumber)
                check(isCollecting()) { "$component pre-shutter start refused" }
                check(onTotal(index, total)) // physical metadata and lens IDs checked by spool
                check(isCollecting()) { "$component pre-shutter result refused" }
                rawTickets.markOwned(timestamp)
                consumedPre27061 = index + 1
                checkNotNull(spool).offerPreRaw27063(image) // transfer existing private lease, no HAL buffer
                motion27010("RAW_STAGED", "ts=$timestamp preOwned=true")
                maybeProcess()
                check(isCollecting()) { "$component pre-shutter RAW refused" }
            }
            if (consumedPre27061 > 0) Log.i(traceTag,
                "IRIS_26975_C_PRE_SHUTTER_ADMITTED pre=" + consumedPre27061 + "/" + frameCount + " reference="+snapshotReference27061)
        } catch (failure: Throwable) {
            closeUnstaged27061()
            if(hdrSnapshot27061)throw failure
            closeRawTickets()
            try { spool?.close() } catch (cleanup: Throwable) { failure.addSuppressed(cleanup) }
            try { cleanSessionWorkspace() } catch (cleanup: Throwable) { failure.addSuppressed(cleanup) }
            worker.shutdown()
            motion27010("CONSTRUCTOR_FAILURE", "${failure.javaClass.simpleName}: ${failure.message}", true)
            throw failure
        }
    }

    /** Called only for a C-tagged request from this captureBurst, in submit order. */
    @Synchronized
    fun onStarted(index: Int, timestampNs: Long, frameNumber: Long) {
        if (state != State.COLLECTING || cancelled) return
        try {
            require(index == nextStart && index in 0 until maxAttempts &&
                timestampNs > 0L && frameNumber >= 0L &&
                (index == 0 || (timestampNs > starts[index - 1] &&
                    frameNumber > startedFrameNumbers[index - 1])) &&
                captured.add(timestampNs) && uniqueStartedFrameNumbers.add(frameNumber)) {
                "$component duplicate/out-of-order started frame"
            }
            starts[index] = timestampNs
            startedFrameNumbers[index] = frameNumber
            nextStart++
            if (nextStart == 1 || nextStart == frameCount || nextStart % 5 == 0)
                Log.i(traceTag, "IRIS_26974_C_STARTED " + nextStart + "/" + frameCount)
            // Only a tagged start can promote a provisional Image into the spool.
            rawTickets.start(timestampNs)?.let { acceptOrHoldRaw(it) }
        } catch (error: Throwable) {
            fail("capture start: ${error.message}")
        }
    }

    /** Exact tagged TotalCaptureResult; do not borrow preview metadata. */
    @Synchronized
    fun onTotal(index: Int, total: TotalCaptureResult): Boolean {
        if (state != State.COLLECTING || cancelled) return false
        try {
            val ts = total.get(CaptureResult.SENSOR_TIMESTAMP)
            require(index == nextTotalAttempt && index in 0 until nextStart && !results[index] &&
                ts != null && ts == starts[index] &&
                total.frameNumber == startedFrameNumbers[index]) {
                "$component duplicate/missing/wrong physical total-result timestamp/frame number"
            }
            val physical = if (physicalId == logicalId) total else total.physicalCameraResults[physicalId]
            val actualTime = physical?.get(CaptureResult.SENSOR_EXPOSURE_TIME)
            val actualIso = physical?.get(CaptureResult.SENSOR_SENSITIVITY)
            require(physical != null && actualTime != null && actualIso != null &&
                actualTime > 0 && actualIso > 0 && physical.get(CaptureResult.SENSOR_TIMESTAMP) == ts) {
                "$component missing exact physical exposure result"
            }
            results[index] = true
            nextTotalAttempt++
            val hdrReference=hdrNormalPhysical27047
            val geometryMatches=if(resumeNormals27047==null || hdrReference==null)true else {
                val cropMatches=physical.get(CaptureResult.SCALER_CROP_REGION)==hdrReference.get(CaptureResult.SCALER_CROP_REGION)
                val zoomMatches=android.os.Build.VERSION.SDK_INT<30 || physical.get(CaptureResult.CONTROL_ZOOM_RATIO)==hdrReference.get(CaptureResult.CONTROL_ZOOM_RATIO)
                val a=physical.get(CaptureResult.LENS_FOCUS_DISTANCE);val b=hdrReference.get(CaptureResult.LENS_FOCUS_DISTANCE)
                val focusMatches=if(a==null || b==null)a==b else a.isFinite()&&b.isFinite()&&kotlin.math.abs(a-b)<=.05f
                if(!(cropMatches&&zoomMatches&&focusMatches)) {
                    // Keep the exact existing geometry gate. Only an observed finite, focus-only
                    // mismatch with exact physical exposure authorizes failure-only focus recovery.
                    if(cropMatches&&zoomMatches&&!focusMatches&&a!=null&&b!=null&&a.isFinite()&&b.isFinite()&&
                        a>=0f&&b>=0f&&com.particlesdevs.photoncamera.processing.experimentc.Iris26980CExactExposureGroup.normalPairMatches(
                            exactGroup.shutter(),exactGroup.iso(),actualTime,actualIso,allowSnapshotIsoRounding27074))
                        hdrFocusOnlyRejected27050=true
                    else hdrOtherRejected27050=true
                    motion27010("HDR_GEOMETRY_REJECT", "index=$index cropMatch=$cropMatches zoomMatch=$zoomMatches focusMatch=$focusMatches actualFocus=$a referenceFocus=$b actualCrop=${physical.get(CaptureResult.SCALER_CROP_REGION)} referenceCrop=${hdrReference.get(CaptureResult.SCALER_CROP_REGION)} actualZoom=${if(android.os.Build.VERSION.SDK_INT>=30)physical.get(CaptureResult.CONTROL_ZOOM_RATIO) else null} referenceZoom=${if(android.os.Build.VERSION.SDK_INT>=30)hdrReference.get(CaptureResult.CONTROL_ZOOM_RATIO) else null}")
                }
                cropMatches&&zoomMatches&&focusMatches
            }
            val withinAnalog27074 = !allowSnapshotIsoRounding27074 ||
                com.particlesdevs.photoncamera.processing.experimentc.Iris26980CExactExposureGroup.withinAnalogLimit(actualIso,analogIsoLimit27074)
            if (!geometryMatches || !withinAnalog27074 || !exactGroup.admit(actualTime, actualIso)) {
                if(geometryMatches && hdrReference!=null)hdrOtherRejected27050=true
                rejectedTimestamps.add(ts)
                rawTickets.reject(ts)
                pendingRaw.remove(ts)?.close()
                Log.w(traceTag, "IRIS_26980_C_EXPOSURE_ATTEMPT_REJECT index=$index actual=$actualTime/$actualIso expected=${exactGroup.shutter()}/${exactGroup.iso()}")
                motion27010("EXPOSURE_REJECT", "index=$index ts=$ts ss=$actualTime iso=$actualIso expected=${exactGroup.shutter()}/${exactGroup.iso()}")
                return false
            }
            if (exactGroup.accepted() == 1) {
                if(resumeNormals27047!=null && snapshotReference27061==0L)hdrNormalPhysical27047=physical
                shutter = Iris26972CContract.freeze(physicalId, frameCount, night, if(snapshotReference27061>0L)snapshotReference27061 else ts)
                spool = Iris26972CPhysicalRawSpool.create(manager, logicalId, physicalId,
                    checkNotNull(shutter), privateDirectory, desiredExposureProduct, shutterMillis,
                    if (night) MAX_PRIVATE_BYTES else rawByteBudget, rawMemoryBudget,
                    preOwnedBytes27063, shutterWb27063, allowSnapshotIsoRounding27074, exactGroup.shutter(), exactGroup.iso())
            }
            checkNotNull(spool).offerTotal(total)
            acceptedTimestamps.add(ts)
            nextResult++
            check(nextResult == exactGroup.accepted())
            motion27010("FRAME_META", "index=$index ts=$ts frame=${total.frameNumber} ssNs=$actualTime iso=$actualIso accepted=$nextResult")
            pendingRaw.remove(ts)?.let { stageProvenRaw(it) }
            if (nextResult == 1 || nextResult == frameCount || nextResult % 5 == 0)
                Log.i(traceTag, "IRIS_26974_C_RESULTS " + nextResult + "/" + frameCount)
            maybeProcess()
            return true
        } catch (error: Throwable) {
            fail("exact physical result: ${error.message}")
            return false
        }
    }

    // Recovery is only for the stranded pilot; an accepted tail keeps the 27049 path.
    @Synchronized fun needsHdrFocusRetry27050(): Boolean =
        state==State.COLLECTING && !cancelled && resumeNormals27047!=null && nextResult==1 && hdrFocusOnlyRejected27050 && !hdrOtherRejected27050

    @Synchronized
    fun onNormalFailed27061(index:Int,frameNumber:Long){
        if(state!=State.COLLECTING||cancelled||!hdrSnapshot27061)return
        try {
            require(index==nextTotalAttempt&&index in 0 until nextStart&&!results[index]&&startedFrameNumbers[index]==frameNumber)
            val ts=starts[index];results[index]=true;nextTotalAttempt++;rejectedTimestamps.add(ts);rawTickets.reject(ts);pendingRaw.remove(ts)?.close()
            motion27010("NORMAL_HAL_REJECT", "index=$index frame=$frameNumber ts=$ts")
        }catch(error:Throwable){fail("normal failure ticket: ${error.message}")}
    }
    @Synchronized fun hdrNormalFocus27061():Float=hdrNormalPhysical27047?.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: Float.NaN
    @Synchronized fun acceptedResultCount(): Int = nextResult
    @Synchronized fun remainingResultSlots(): Int = if(state==State.COLLECTING) frameCount-nextResult else 0
    @Synchronized fun attemptsRemaining(): Int = maxAttempts-nextStart

    /** Takes ownership of Image on every path, including unexpected preview RAWs. */
    @Synchronized
    fun onRaw(image: Image) {
        if (state != State.COLLECTING || cancelled) {
            try { image.close() } catch (_: Throwable) { }
            return
        }
        if (auxiliaryRawActive27047) {
            try { val aux=auxiliary27020; if(aux==null)image.close() else aux.raw(image) } catch(error:Throwable) {
                Log.w(traceTag,"IRIS_27020_AUX_RAW_FAILURE",error)
            }
            maybeFinishAuxiliary27020()
            return
        }
        if(normalSealed27062){image.close();return}
        val timestamp = try { image.timestamp } catch (error: Throwable) {
            try { image.close() } catch (_: Throwable) { }
            fail("RAW_SENSOR timestamp unavailable: ${error.message}")
            return
        }
        try {
            rawTickets.image(timestamp, image)?.let { acceptOrHoldRaw(it) }
            rawTickets.trimPending(max(0,pendingRawLimit-pendingRaw.size))
        } catch (error: Throwable) {
            fail("RAW_SENSOR ticket join: ${error.message}")
        }
    }

    private fun acceptOrHoldRaw(image: Image) {
        val ts=image.timestamp
        if (rejectedTimestamps.contains(ts)) { image.close(); return }
        if (acceptedTimestamps.contains(ts)) { stageProvenRaw(image); return }
        if (pendingRaw.size>=pendingRawLimit || pendingRaw.containsKey(ts)) {
            image.close()
            fail("C proved RAW awaiting physical result exceeded bounded leases")
            return
        }
        pendingRaw[ts]=image
        rawTickets.trimPending(max(0,pendingRawLimit-pendingRaw.size))
    }
    private fun closeRawTickets() {
        rawTickets.close()
        pendingRaw.values.forEach { try { it.close() } catch (_: Throwable) {} }
        pendingRaw.clear()
    }
    // No unknown, duplicate or late preview RAW can consume the exact frame budget.
    private fun stageProvenRaw(image: Image) {
        try {
            val sourceTimestamp = image.timestamp
            checkNotNull(spool).offerRaw(image) // always closes the Image
            Log.i(traceTag, "IRIS_26976_C_PROVEN_RAW_STAGED timestamp=" + sourceTimestamp)
            motion27010("RAW_STAGED", "ts=$sourceTimestamp")
            maybeProcess()
        } catch (error: Throwable) {
            fail("RAW_SENSOR Image delivery/ownership: ${error.message}")
        }
    }

    @Synchronized
    fun onCaptureFailed(reason: String) = fail("Camera2 failure: $reason")

    /** This is a deliberate bounded callback deadline, not a silent no-image state. */
    @Synchronized
    fun timeout() {
        if (state != State.COLLECTING) return
        if (sequenceEnded) {
            val actual = spool?.sealAvailablePhysicalBurst(requireAllAccepted = false)
            if (actual != null) {
                shutter = actual
                auxiliaryDrainExpired27020=true
                Log.i(traceTag,"IRIS_26996_C_PARTIAL_AFTER_RAW_DEADLINE paired=${actual.frameCount} target=$frameCount")
                maybeProcess()
                if (state != State.COLLECTING) return
            }
        }
        fail("RAW/result timeout starts=$nextStart totals=$nextResult / $frameCount")
    }

    @Synchronized
    fun isCollecting(): Boolean = state == State.COLLECTING

    // Read without waiting for a stalled RAW callback or GPU worker monitor.
    fun recoveryPhase27003(): Int = when {
        terminalSent -> 2 // cleanup complete; terminal delivery may still be queued
        state == State.PROCESSING -> 1
        else -> 0
    }
    fun processingExpired27003(nowMs: Long): Boolean =
        state == State.PROCESSING && processingStarted27003Ms > 0L &&
            nowMs - processingStarted27003Ms >= PROCESSING_DEADLINE_MS
    fun fenceCancellation27003() { cancelled = true }

    @Synchronized
    fun setReadyListener(listener: Runnable) {
        check(!activated && readyListener == null)
        readyListener = listener
    }

    @Synchronized
    fun setHdrAuxiliaryLauncher27047(launcher:java.util.function.Consumer<List<com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request>>,resumeNormals:Runnable) {
        check(!activated && !night && rawSaver==0 && auxiliaryLauncher27020==null && (hdrSnapshot27061 || preShutterImages.isEmpty()))
        auxiliaryLauncher27020=launcher
        resumeNormals27047=resumeNormals
    }
    @Synchronized
    fun onHdrReferenceSequenceEnded27047(){
        if(state!=State.COLLECTING||cancelled)return
        check(resumeNormals27047!=null&&!hdrReferenceSequenceEnded27047&&!sequenceEnded)
        hdrReferenceSequenceEnded27047=true
        maybeProcess()
    }
    // No NORMAL requests remain after sequence acknowledgement. A result-only
    // ticket can be discarded after the bounded drain, never the pinned RAW.
    @Synchronized
    fun onNormalDrainDeadline27062(){
        if(state!=State.COLLECTING||cancelled||!hdrReferenceSequenceEnded27047||auxiliaryDecided27020)return
        val actual=spool?.sealHdrNormal27062()
        if(actual==null){fail("HDR NORMAL drain: pinned physical RAW unavailable");return}
        shutter=actual
        Log.i(traceTag,"IRIS_27062_NORMAL_DRAIN_SEALED paired=${actual.frameCount} target=$frameCount")
        maybeProcess()
    }
    @Synchronized
    fun auxiliaryReferenceFocus27022():Float=auxiliary27020?.referenceFocus27022() ?: Float.NaN

    fun onAuxStarted27020(request:com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request,ts:Long,number:Long) {
        if(state==State.COLLECTING&&!cancelled)auxiliary27020?.started(request,ts,number)
    }
    @Synchronized
    fun onAuxTotal27020(request:com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request,total:TotalCaptureResult) {
        if(state==State.COLLECTING&&!cancelled)auxiliary27020?.total(request,total)
        maybeFinishAuxiliary27020()
    }
    @Synchronized
    fun onAuxFailed27020(request:com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request) {
        auxiliary27020?.reject(request)
        maybeFinishAuxiliary27020()
    }
    @Synchronized
    fun onAuxSequenceEnded27020() {
        auxiliarySequenceEnded27020=true
        maybeFinishAuxiliary27020()
    }
    @Synchronized
    fun onAuxDrainDeadline27020() {
        auxiliaryDrainExpired27020=true
        maybeFinishAuxiliary27020()
    }
    private fun maybeFinishAuxiliary27020() {
        if(state!=State.COLLECTING||cancelled||!auxiliaryRawActive27047||!auxiliarySequenceEnded27020)return
        val aux=auxiliary27020
        if(!auxiliaryDrainExpired27020&&aux!=null&&!aux.allResolved())return
        aux?.seal()
        auxiliaryRawActive27047=false
        // NORMAL collection is sealed; late images cannot reopen that epoch.
        try { checkNotNull(resumeNormals27047).run() }
        catch(error:Throwable){fail("HDR NORMAL continuation dispatch: ${error.message}")}
    }

    @Synchronized
    fun onSequenceReady() {
        if (state != State.COLLECTING) return
        check(!sequenceEnded)
        sequenceEnded = true
        sequenceReady = true
        maybeProcess()
    }

    @Synchronized
    fun activate() {
        check(!activated && state != State.FINISHED) { "C owner activated twice or after failure" }
        activated = true
        maybeProcess()
    }

    @Synchronized
    private fun maybeProcess() {
        if (!activated || state != State.COLLECTING || cancelled) return
        val active = spool ?: return
        // Run once after the contiguous NORMAL epoch is acknowledged and paired.
        if(resumeNormals27047!=null&&!auxiliaryDecided27020){
            if(!hdrReferenceSequenceEnded27047||!active.hasFreshHdrReference27047())return
            val actual=active.sealHdrNormal27062() ?: return
            shutter=actual
            normalSealed27062=true
            closeRawTickets()
            auxiliaryDecided27020=true
            auxiliaryRawActive27047=true
            try { auxiliary27020=active.createAuxiliary27020(rawMemoryBudget,pendingRawLimit,hdrSnapshot27061) }
            catch(error:Throwable){Log.w(traceTag,"IRIS_27047_AUX_PLAN_SKIPPED",error)}
            try { checkNotNull(auxiliaryLauncher27020).accept(auxiliary27020?.plan?.auxiliary ?: emptyList()) }
            catch(error:Throwable){fail("HDR auxiliary launch dispatch: ${error.message}")}
            return
        }
        if(!sequenceReady || auxiliaryRawActive27047)return
        if (!active.hasCompletePhysicalBurst()) {
            if (!sequenceEnded) return
            val actual = active.sealAvailablePhysicalBurst(requireAllAccepted = true) ?: return
            shutter = actual
            Log.i(traceTag,"IRIS_26996_C_PARTIAL_PAIRED_BURST paired=${actual.frameCount} target=$frameCount")
        }
        val actualCount = checkNotNull(shutter).frameCount
        check(actualCount in (if(hdrSnapshot27061)1 else 2)..frameCount)
        closeRawTickets()
        try { if (!night) checkNotNull(readyListener).run() } catch (failure: Throwable) {
            fail("C complete-burst callback: ${failure.message}")
            return
        }
        processingStarted27003Ms = android.os.SystemClock.elapsedRealtime()
        state = State.PROCESSING
        Log.i(traceTag, "IRIS_26974_C_FULL_BURST_PROCESSING_START frames=$actualCount target=$frameCount")
        motion27010("PROCESSING_BEGIN", "frames=$actualCount target=$frameCount")
        val processingWatchdog = Thread({
            try { Thread.sleep(PROCESSING_DEADLINE_MS) } catch (_: InterruptedException) { return@Thread }
            synchronized(this) {
                if (state == State.PROCESSING) {
                    processingDeadlineExpired = true
                    cancelled = true
                    // Do not release the GPU/spool or admit another C owner until the worker exits.
                    Log.e(traceTag,"IRIS_26975_C_PROCESSING_DEADLINE publicationCancelled=true ownerRetained=true")
                    motion27010("PROCESSING_DEADLINE", "publicationCancelled=true ownerRetained=true")
                }
            }
        },"Iris26975C-ProcessingDeadline").apply { isDaemon = true }
        processingWatchdog.start()
        try {
            worker.execute {
                var uri: Uri? = null
                var publication: Iris26972CCaptureToGallery.Publication? = null
                var reason: String? = null
                try {
                    // Nobody publishes without both independent production gates.
                    check(Iris26972CContract.CONTROLLED_DEVICE_TRIAL_ENABLED) {
                        "$component production/device-compile gate is not enabled"
                    }
                    check(!cancelled) { "$component camera closed during C GPU dispatch" }
                    publication = run {
                        val frozen = checkNotNull(shutter)
                        val name = displayName
                        val finish = Iris26972CStreamingFinish.Plan(
                            File(privateDirectory, "iris26972c_${UUID.randomUUID()}.jpg"),
                            privateDirectory, physicalId, orientationDegrees, icc, 1.0f,
                            checkNotNull(outputGeometry),
                            Iris26975CDonorLutSelection.freeze())
                        Iris26972CCaptureToGallery.executeSpool(applicationContext,
                            active, frozen, finish, name, shutterMillis,
                            if (rawSaver == 2) null else previewTicket.await(1500L), captureExposureCompensationEv, donorGeometry,
                            frozenSharpenBands, offDng, rawSaver, frozenWatermark, frozenDenoise1291,
                            frozenMasterSharpening, frozenShadows27001, frozenContrast27003, frozenSaturation27005, diagnosticId27070?.takeIf{diagnosticAdmitted27070}, if(diagnosticAdmitted27070)runCatching{manager.getCameraCharacteristics(physicalId)}.getOrNull() else null, orientationDegrees) { !cancelled }
                    }
                    uri = publication?.primary
                    check(uri != null) { "$component no authenticated requested MediaStore commit" }
                } catch (failure: Throwable) {
                    reason = "C RAW processing failed: ${failure.javaClass.simpleName}: ${failure.message}"
                    com.particlesdevs.photoncamera.util.Log.e(traceTag, reason, failure)
                } finally {
                    previewTicket.close()
                    try { active.close() } catch (cleanup: Throwable) {
                        reason = (reason ?: "C RAW cleanup failed") + "; ${cleanup.message}"
                        val committed = uri
                        if (committed != null) try {
                            checkNotNull(publication).revoke(applicationContext)
                        } catch (revoke: Throwable) {
                            reason += "; C row revocation failed: ${revoke.message}"
                        }
                        uri = null
                    }
                    try { cleanSessionWorkspace() } catch (cleanup: Throwable) {
                        reason = (reason ?: "C private workspace cleanup failed") +
                            "; ${cleanup.message}"
                        // No successful photograph may be announced after a
                        // private source deletion failure. Revoke below.
                        if (uri != null) {
                            try {
                                checkNotNull(publication).revoke(applicationContext)
                            } catch (revoke: Throwable) {
                                reason += "; C row revocation failed: ${revoke.message}"
                            }
                            uri = null
                        }
                    }
                    Log.i(traceTag, "IRIS_26974_C_GPU_FINISH " +
                        "success=" + (uri != null) + " failure=" + (reason ?: "none"))
                    try { synchronized(this) {
                        // This lock serializes Camera2 close with the terminal
                        // commit. If close wins, the committed C-only row is
                        // revoked before any success notification is delivered.
                        if (cancelled) {
                            val row = uri
                            if (row != null) try {
                                checkNotNull(publication).revoke(applicationContext)
                            } catch (revoke: Throwable) {
                                reason = "C cancelled row could not be revoked: ${revoke.message}"
                            }
                            uri = null
                            if (reason == null) reason = "$component camera closed during processing"
                        }
                        if (processingDeadlineExpired) reason = "$component donor processing deadline exceeded; no gallery commit"
                        state = State.FINISHED
                        processingWatchdog.interrupt()
                        deliver(uri, reason)
                    } } finally {
                        // Now the terminal photograph cannot be revoked by a competing camera close.
                        try{publication?.finishDiagnostics27070(uri!=null,displayName)}
                        catch(e:Exception){Log.w(traceTag,"Diagnostic terminal failed",e)}
                        catch(e:OutOfMemoryError){Log.w(traceTag,"Diagnostic terminal memory limit",e)}
                        finally{
                            if(diagnosticAdmitted27070)diagnosticId27070?.let{com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump.endCapture27070(applicationContext,it,com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump.durableFor27070(applicationContext,it))}
                            worker.shutdown()
                        }
                    }
                }
            }
        } catch (error: Throwable) {
            processingWatchdog.interrupt()
            state = State.COLLECTING // no worker owns the spool if execute() rejects
            fail("C GPU dispatch rejected: ${error.message}")
        }
    }

    @Synchronized
    private fun fail(reason: String) {
        if (state == State.FINISHED) return
        if (state == State.PROCESSING) {
            cancelled = true // worker owns spool; publication must now abort
            return
        }
        state = State.FINISHED
        previewTicket.close()
        closeUnstaged27061()
        closeRawTickets()
        Log.e(traceTag, "IRIS_26974_C_TERMINAL_FAILURE " + reason)
        var terminalReason = reason
        try { spool?.close() } catch (cleanup: Throwable) {
            terminalReason += "; C private RAW deletion failed: ${cleanup.message}"
        }
        try { cleanSessionWorkspace() } catch (cleanup: Throwable) {
            terminalReason += "; C private workspace deletion failed: ${cleanup.message}"
        }
        worker.shutdown()
        if(diagnosticAdmitted27070)diagnosticId27070?.let{com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump.endCapture27070(applicationContext,it,false)}
        deliver(null, terminalReason)
    }

    @Synchronized
    private fun deliver(uri: Uri?, error: String?) {
        if (terminalSent) return
        terminalSent = true
        val elapsed = if (processingStarted27003Ms > 0L)
            android.os.SystemClock.elapsedRealtime() - processingStarted27003Ms else 0L
        motion27010("TERMINAL", "saved=${uri != null} processingMs=$elapsed failure=${error ?: "none"}", true)
        terminal.onTerminal(uri, error)
    }

    @Synchronized
    override fun close() {
        // Do not close the RAW owner while a GPU worker owns its memory or mapped files.
        // Instead fence publication and let that worker release every resource.
        cancelled = true
        fail("camera/session closed before complete C image")
    }

    /** Delete only this session's exclusive scratch, never the shared root. */
    private fun cleanSessionWorkspace() {
        if (!privateDirectory.exists()) return
        require(!isSymbolicLink(privateDirectory) &&
            privateDirectory.parentFile?.canonicalFile == privateRoot.canonicalFile) {
            "$component unsafe private workspace location"
        }
        removeWithoutFollowingSymlinks(privateDirectory)
    }

    companion object {
        // One janitor pass per PROCESS. New sessions may overlap cancelled GL
        // workers, so never remove an earlier session directory in this process.
        private val reclaimLock = Any()
        private var reclaimedThisProcess = false
        private fun reclaimPreviousProcessWorkspace(root: File) = synchronized(reclaimLock) {
            if (reclaimedThisProcess) return@synchronized
            require((root.isDirectory || root.mkdir()) && !isSymbolicLink(root) &&
                root.isDirectory && root.canWrite()) {
                "26972 C invalid or symbolic private workspace root"
            }
            val entries = root.listFiles()
                ?: throw IllegalStateException("26972 C cannot inspect old RAW scratch")
            for (entry in entries) {
                // Older C checkpoints placed only these names directly in the
                // root. New checkpoints use session-UUID directories.
                val cOwned = entry.name.startsWith("session-") ||
                    entry.name.startsWith(".iris26972c_") ||
                    entry.name.startsWith("iris26972c_")
                require(cOwned) { "26972 C foreign file in private workspace; no deletion" }
                removeWithoutFollowingSymlinks(entry)
            }
            reclaimedThisProcess = true
        }
        /** java.io-only symlink detection; usable on every legacy Iris API. */
        private fun isSymbolicLink(file: File): Boolean {
            val parent = file.absoluteFile.parentFile?.canonicalFile
                ?: throw IllegalStateException("26972 C private workspace has no parent")
            val last = File(parent, file.name)
            return last.canonicalPath != last.absolutePath
        }
        private fun removeWithoutFollowingSymlinks(file: File) {
            // Do not recurse into a symlink even when it points at a directory;
            // Android's old API levels need no java.nio.file walker.
            if (!isSymbolicLink(file) && file.isDirectory) {
                val children = file.listFiles()
                    ?: throw IllegalStateException("26972 C cannot enumerate private scratch")
                for (child in children) removeWithoutFollowingSymlinks(child)
            }
            check(file.delete()) {
                "26972 C private scratch deletion refused: ${file.name}"
            }
        }
        private const val PROCESSING_DEADLINE_MS = 180_000L
        private const val MAX_PRIVATE_BYTES = 8L * 1024 * 1024 * 1024
        private const val FREE_SPACE_RESERVE = 128L * 1024 * 1024
        private const val ICC_SHA256 = "78e7ab7ab641965ccafce2b4fdd481c8b90ae15c8c4e9afef649aa9c7b1633c8"
    }
}
