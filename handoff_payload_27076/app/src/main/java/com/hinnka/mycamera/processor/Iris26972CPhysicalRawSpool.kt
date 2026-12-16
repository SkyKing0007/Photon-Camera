package com.hinnka.mycamera.processor

import android.graphics.ImageFormat
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract
import com.particlesdevs.photoncamera.processing.experimentc.Iris26980CExactExposureGroup
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import kotlin.math.max

/**
 * C-only bounded Camera2 RAW_SENSOR rendezvous. Motion copies directly into an
 * explicitly owned native RAW16 buffer; Night retains its existing disk lease. Images close in the callback; the matching
 * TotalCaptureResult can arrive before OR after the Image. The complete
 * reference-first immutable burst is validated before allocating any GL work.
 *
 * Neither ownership route changes the sensor samples or the donor processing.
 * No ImageReader buffer survives its callback. Device memory pressure remains a device test.
 */
internal class Iris26972CPhysicalRawSpool private constructor(
    private val cameraManager: CameraManager,
    private val logicalCameraId: String,
    private val physicalCameraId: String,
    private var shutter: Iris26972CContract.Plan,
    private val scratch: File,
    private val maxBytes: Long,
    private val memoryReservation: Long,
    private val frozenDesiredExposureProduct: Double,
    private val shutterTimeMillis: Long,
    private val shutterWb27063: CaptureResult?,
    private val allowSnapshotIsoRounding27074: Boolean,
    private val snapshotReferenceSs27074: Long,
    private val snapshotReferenceIso27074: Int,
) : AutoCloseable {
    private val name = "26989 C private RAW16 Camera2 rendezvous"
    private data class Raw(
        val timestamp: Long,
        val path: File?,
        val memory: Iris26989CRawMemory?,
        val width: Int,
        val height: Int,
        // The file stores a tightly packed crop. Preserve its original sensor
        // geometry so a shifted Bayer or lens-shading domain never silently
        // enters a different frame's reference pyramid.
        val sensorWidth: Int,
        val sensorHeight: Int,
        val sensorCropLeft: Int,
        val sensorCropTop: Int,
        val byteLength: Long,
        val sha256: ByteArray?,
        val preOwned27063: Iris27063CPreviewRaw? = null,
    )
    private data class Completed(
        val metadata: Iris26972CPhysicalRawMetadata.Frozen,
        val total: TotalCaptureResult,
    )
    private val raws = LinkedHashMap<Long, Raw>()
    private val results = LinkedHashMap<Long, Completed>()
    private val frameNumbers = HashSet<Long>()
    private var usedBytes = 0L
    private var closed = false
    private var processedOnce = false
    private var poisoned = false
    private var auxiliary27020: Iris27020CAuxiliaryRawSpool? = null
    private var freshHdrReference27047 = false
    private var hdrSnapshot27061=false
    private var snapshotNormalEndTs27061=0L
    private var snapshotNormalEndFrame27061=-1L
    private fun referenceFirst27061(values:Collection<Completed>):List<Completed> = values.sortedWith(compareBy<Completed> { if(it.metadata.sensorTimestampNs==shutter.referenceTimestampNs)0 else 1 }.thenBy { it.metadata.frameNumber })

    @Synchronized
    internal fun hasCompletePhysicalBurst(): Boolean = !closed && !processedOnce &&
        !poisoned && raws.size == shutter.frameCount &&
        results.size == shutter.frameCount && raws.keys == results.keys

    /** Called only after Camera2 sequence completion, never while new requests
     * may be submitted. No unmatched RAW, duplicate, mixed physical/exposure or
     * poisoned spool is allowed to enter an ordinary reconstruction. */
    @Synchronized
    internal fun sealAvailablePhysicalBurst(requireAllAccepted: Boolean): Iris26972CContract.Plan? {
        if (closed || processedOnce || poisoned || raws.size < (if(hdrSnapshot27061)1 else 2) ||
            !results.keys.containsAll(raws.keys) || (requireAllAccepted && raws.keys != results.keys)) return null
        val available=results.values.filter { raws.containsKey(it.metadata.sensorTimestampNs) }
        val paired = if(hdrSnapshot27061)referenceFirst27061(available) else available.sortedBy { it.metadata.frameNumber }
        if (paired.size != raws.size || (freshHdrReference27047 &&
            paired.first().metadata.sensorTimestampNs != shutter.referenceTimestampNs)) return null
        val actual = if(hdrSnapshot27061) Iris26972CContract.sealSnapshot27061(physicalCameraId,paired.size,shutter.referenceTimestampNs)
            else Iris26972CContract.freeze(physicalCameraId, paired.size, shutter.night, paired.first().metadata.sensorTimestampNs)
        // The only missing members are result-only tickets, which never owned RAW bytes.
        results.keys.retainAll(raws.keys)
        shutter = actual
        check(hasCompletePhysicalBurst())
        return actual
    }

    /** Admit an already paired, privately owned pre-shutter RAW, without copying twice. */
    @Synchronized internal fun offerPreRaw27063(raw: Iris27063CPreviewRaw) {
        try {
            check(!closed && !processedOnce && !poisoned && !shutter.night && raws.size<shutter.frameCount)
            require(results.containsKey(raw.timestamp) && !raws.containsKey(raw.timestamp))
            val ref=raws.values.firstOrNull()
            require(ref==null || (ref.width==raw.packedWidth && ref.height==raw.packedHeight &&
                ref.sensorWidth==raw.width && ref.sensorHeight==raw.height &&
                ref.sensorCropLeft==raw.cropLeft && ref.sensorCropTop==raw.cropTop))
            require(raw.byteCount<=maxBytes-usedBytes && raw.readOnly().remaining().toLong()==raw.byteCount)
            raws[raw.timestamp]=Raw(raw.timestamp,null,null,raw.packedWidth,raw.packedHeight,
                raw.width,raw.height,raw.cropLeft,raw.cropTop,raw.byteCount,null,raw)
            usedBytes+=raw.byteCount
        } catch(failure:Throwable) {
            poisoned=true
            try { raw.close() } catch(cleanup:Throwable) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }

    /**
     * Camera2 ImageReader entry. Releases Image on EVERY path, including if
     * the TotalCaptureResult is not yet available. No Image, Plane, HAL buffer
     * or mutable ByteBuffer escapes into a cross-callback queue.
     */
    @Synchronized
    internal fun offerRaw(image: Image) {
        var pendingMemory: Iris26989CRawMemory? = null
        var partial: File? = null
        var finished: File? = null
        var primary: Throwable? = null
        try {
            check(!closed && !processedOnce && !poisoned && raws.size < shutter.frameCount) {
                "$name image after frame budget/completion"
            }
            require(image.format == ImageFormat.RAW_SENSOR && image.planes.size == 1 &&
                image.timestamp > 0L && !raws.containsKey(image.timestamp)) {
                "$name requires unique real RAW_SENSOR Image"
            }
            val src = image.planes.single()
            val crop = image.cropRect
            val input = Iris26972CDonorSabreGpuRawIngress.Plane(
                src.buffer,image.width,image.height,src.rowStride,src.pixelStride,
                crop.left,crop.top,crop.width(),crop.height())
            Iris26972CDonorSabreGpuRawIngress.validate(input)
            val width = crop.width()
            val height = crop.height()
            val referenceShape = raws.values.firstOrNull()
            require(referenceShape == null ||
                (referenceShape.width == width && referenceShape.height == height &&
                    referenceShape.sensorWidth == image.width &&
                    referenceShape.sensorHeight == image.height &&
                    referenceShape.sensorCropLeft == crop.left &&
                    referenceShape.sensorCropTop == crop.top)) {
                "$name inconsistent RAW16 sensor crop or Bayer origin"
            }
            val byteCount = width.toLong() * height * 2L
            require(byteCount in 512L..Int.MAX_VALUE.toLong() &&
                byteCount <= maxBytes - usedBytes &&
                (!shutter.night || scratch.usableSpace > byteCount + MIN_FREE_BYTES)) {
                "$name insufficient bounded RAW ownership capacity"
            }
            if (!shutter.night) {
                val allocation = com.hinnka.mycamera.processor.experimentc.original129.utils.DirectBufferAllocator
                pendingMemory = Iris26989CRawMemory.copy(src.buffer, src.rowStride,
                    crop.left, crop.top, width, height, allocation::allocateNative, allocation::freeNative)
                raws[image.timestamp] = Raw(image.timestamp, null, pendingMemory, width, height,
                    image.width, image.height, crop.left, crop.top, byteCount, null)
                pendingMemory = null // sole ownership transferred to this shutter
                usedBytes += byteCount
                return
            }
            // Preserve the separate C Night disk-backed route exactly.
            partial = File.createTempFile(".iris26972c_raw_", ".part", scratch)
            val digest = MessageDigest.getInstance("SHA-256")
            val staging = ByteArray(minOf(width*2,256*1024))
            val buffer = src.buffer.duplicate().order(ByteOrder.nativeOrder())
            val start = src.buffer.position().toLong() +
                crop.top.toLong()*src.rowStride + crop.left.toLong()*2L
            FileOutputStream(partial).use { stream ->
                for (y in 0 until height) {
                    var position = start + y.toLong()*src.rowStride
                    var remaining = width*2
                    while (remaining > 0) {
                        val n = minOf(remaining,staging.size)
                        buffer.position(position.toInt())
                        buffer.get(staging,0,n)
                        stream.write(staging,0,n)
                        digest.update(staging,0,n)
                        position += n
                        remaining -= n
                    }
                }
                stream.fd.sync()
            }
            require(partial.length() == byteCount) { "$name truncated staging write" }
            finished = File(scratch,partial.name.removeSuffix(".part")+".raw16")
            check(!finished.exists() && partial.renameTo(finished)) {
                "$name failed atomic RAW staging"
            }
            partial = null
            raws[image.timestamp] = Raw(image.timestamp,finished,null,width,height,
                image.width,image.height,crop.left,crop.top,
                byteCount,digest.digest())
            finished = null
            usedBytes += byteCount
        } catch (failure: Throwable) {
            poisoned = true
            primary = failure
            throw failure
        } finally {
            // A failed Camera2 Image.close cannot mask an earlier RAW error.
            // Treat either error as terminal for this shutter's provenance.
            try { image.close() } catch (failure: Throwable) {
                poisoned = true
                if (primary != null) primary.addSuppressed(failure) else throw failure
            } finally {
                try { pendingMemory?.close() } finally {
                    partial?.delete()
                    finished?.delete()
                }
            }
        }
    }

    /**
     * CameraCaptureSession.CaptureCallback entry: actual per-physical result,
     * never a synthetic or preview-derived result. May arrive before RAW.
     */
    @Synchronized
    internal fun offerTotal(total: TotalCaptureResult) {
        try {
            check(!closed && !processedOnce && !poisoned && results.size < shutter.frameCount) {
                "$name Camera2 result after frame budget/completion"
            }
            val metadata = Iris26972CPhysicalRawMetadata.freezeFromTotal(
                cameraManager,logicalCameraId,physicalCameraId,total)
            require(!results.containsKey(metadata.sensorTimestampNs) &&
                !frameNumbers.contains(metadata.frameNumber)) {
                "$name repeated actual Camera2 sensor timestamp/frame number"
            }
            val reference = results.values.firstOrNull()?.metadata
            require(if(allowSnapshotIsoRounding27074) Iris26980CExactExposureGroup.normalPairMatches(
                snapshotReferenceSs27074,snapshotReferenceIso27074,metadata.exposureTimeNs,metadata.sensitivityIso,true)
            else reference == null || Iris26980CExactExposureGroup.normalPairMatches(
                reference.exposureTimeNs,reference.sensitivityIso,metadata.exposureTimeNs,metadata.sensitivityIso,false)) {
                "$name actual physical shutter/ISO changed within the NORMAL group"
            }
            frameNumbers.add(metadata.frameNumber)
            results[metadata.sensorTimestampNs] = Completed(metadata,total)
        } catch (failure: Throwable) {
            poisoned = true
            throw failure
        }
    }

    /** Synchronous convenience, with both Camera2 owners already paired. */
    internal fun append(image: Image,total: TotalCaptureResult) {
        val metadata = try {
            Iris26972CPhysicalRawMetadata.freezeFromTotal(
                cameraManager,logicalCameraId,physicalCameraId,total)
        } catch(failure:Throwable) {
            poisoned = true
            try { image.close() } catch(closeError: Throwable) { failure.addSuppressed(closeError) }
            throw failure
        }
        if(metadata.sensorTimestampNs != image.timestamp) {
            poisoned = true
            val failure = IllegalArgumentException("$name Image/TotalCaptureResult timestamp mismatch")
            try { image.close() } catch(closeError: Throwable) { failure.addSuppressed(closeError) }
            throw failure
        }
        offerRaw(image)
        offerTotal(total)
    }

    /**
     * Full preflight before EGL: verify every staged file SHA against the
     * original Image, exact TotalCaptureResult correspondence, reference-first
     * frame-number order, same physical CFA/crop/exposure and noise validity.
     */
    @Synchronized
    internal fun <T> withFrozenBurst(block: (
        Iris26972CDonorSabreGpuBurst.Plan,
        Iris26972CCamera2Calibration.Frozen,
        Iris26972CPhysicalLensShading.Frozen,
        Iris26975CDonorExif.Frozen,
    ) -> T): T {
        check(hasCompletePhysicalBurst()) {
            "$name incomplete/ambiguous physical RAW/result rendezvous"
        }
        processedOnce = true
        val ordered = if(hdrSnapshot27061)referenceFirst27061(results.values) else results.values.sortedBy { it.metadata.frameNumber }
        val base = ordered.first().metadata
        require(base.sensorTimestampNs == shutter.referenceTimestampNs &&
            ordered.all { it.metadata.cfaPattern == base.cfaPattern &&
                it.metadata.sensorWhiteLevel == base.sensorWhiteLevel &&
                kotlin.math.abs(it.metadata.exposureProduct/base.exposureProduct-1.0)<=0.01 }) {
            "$name reference must be FIRST frame, normal-only same sensor/exposure"
        }
        val planes = ArrayList<Iris26972CDonorSabreGpuRawIngress.Plane>(ordered.size)
        val referenceRaw = checkNotNull(raws[base.sensorTimestampNs])
        for (frame in ordered) {
            val raw = checkNotNull(raws[frame.metadata.sensorTimestampNs])
            require(raw.width == referenceRaw.width && raw.height == referenceRaw.height &&
                raw.sensorWidth == referenceRaw.sensorWidth &&
                raw.sensorHeight == referenceRaw.sensorHeight &&
                raw.sensorCropLeft == referenceRaw.sensorCropLeft &&
                raw.sensorCropTop == referenceRaw.sensorCropTop) {
                "$name physical RAW sensor crop moved across shutter burst"
            }
            val mapping = ownedSource(raw)
            planes += Iris26972CDonorSabreGpuRawIngress.Plane(mapping,
                raw.width,raw.height,raw.width*2,2,0,0,raw.width,raw.height)
        }
        val measured=Iris26972CMeasuredRawSnr.measure(base,planes.first())
        val snr=measured.referenceSnr
        val frames=ordered.indices.map { i ->
            ordered[i].metadata.toBurstFrame(base,planes[i],snr,ordered.size)
        }
        val wb=base.copyCanonicalWbForAudit()
        val scale=max((16384f/(base.sensorWhiteLevel+1f)).toInt(),1)
        val white=base.sensorWhiteLevel.toLong()*scale
        require(white in 1..32767) { "$name MGC Resolve white overflow" }
        val burst=Iris26972CDonorSabreGpuBurst.Plan(frames,
            shutter.referenceTimestampNs,Iris26972CDonorSabreGpuResolve.Plan(
                base.cfaPattern,frames.size,snr,frozenDesiredExposureProduct,
                base.exposureProduct,
                white.toInt(),floatArrayOf(1f/wb[0],1f,1f/wb[3]),0),
            referencePhysical=base, measuredReferenceSignal=measured.referenceSignal)
        Iris26972CDonorSabreGpuBurst.validate(burst,metadataOnly=true)
        Iris26972CContract.validateBurst(shutter,
            frames.map {Iris26972CContract.Role.valueOf(it.role.name)},
            frames.map {it.sensorTimestampNs},frames.map {it.exposureProduct})
        val firstTotal=ordered.first().total
        val color=Iris26972CCamera2Calibration.freezeFromTotalCaptureResult(
            cameraManager,logicalCameraId,physicalCameraId,firstTotal,
            shutter.referenceTimestampNs,floatArrayOf(1f/wb[0],1f,1f/wb[3]))
        val lens=Iris26972CPhysicalLensShading.freezeFromTotal(logicalCameraId,
            physicalCameraId,firstTotal,shutter.referenceTimestampNs)
        color.colorPlan(burst.rawWidth,burst.rawHeight,burst)
        lens.requireMatches(physicalCameraId,shutter.referenceTimestampNs)
        val exif = Iris26975CDonorExif.freeze(cameraManager,logicalCameraId,
            physicalCameraId,firstTotal,base,shutterTimeMillis)
        return block(burst,color,lens,exif)
    }

    /** Only invoked after NORMAL sequence acknowledgement. Preserve the pinned
     * reference and seal the existing paired subset, not an inferred RAW. */
    @Synchronized
    internal fun sealHdrNormal27062(): Iris26972CContract.Plan? {
        if(closed || processedOnce || poisoned || shutter.night ||
            !raws.containsKey(shutter.referenceTimestampNs) ||
            !results.containsKey(shutter.referenceTimestampNs) ||
            !results.keys.containsAll(raws.keys))return null
        hdrSnapshot27061=true
        return sealAvailablePhysicalBurst(requireAllAccepted=false)
    }

    /** Reserve the auxiliary lease only after NORMAL collection has sealed. */
    @Synchronized
    internal fun hasFreshHdrReference27047():Boolean = !closed && !processedOnce && !poisoned &&
        !shutter.night && raws.isNotEmpty() && raws.keys==results.keys &&
        raws.containsKey(shutter.referenceTimestampNs) && results.containsKey(shutter.referenceTimestampNs)

    @Synchronized
    internal fun createAuxiliary27020(memoryBudget:Long,pendingLimit:Int,snapshot27061:Boolean=false):Iris27020CAuxiliaryRawSpool? {
        check(hasFreshHdrReference27047() && !freshHdrReference27047 && auxiliary27020==null)
        freshHdrReference27047=true
        hdrSnapshot27061=snapshot27061
        val ordered=results.values.sortedBy { it.metadata.frameNumber }
        val refCapture=checkNotNull(results[shutter.referenceTimestampNs])
        val ref=refCapture.metadata
        val last=ordered.last().metadata
        snapshotNormalEndTs27061=last.sensorTimestampNs;snapshotNormalEndFrame27061=last.frameNumber
        val raw=checkNotNull(raws[ref.sensorTimestampNs])
        val refTotal=refCapture.total
        val refPhysical=if(logicalCameraId==physicalCameraId)refTotal else checkNotNull(refTotal.physicalCameraResults[physicalCameraId])
        val aux=Iris27020CAuxiliaryRawSpool.create(cameraManager,logicalCameraId,physicalCameraId,ref,refPhysical,
            last.sensorTimestampNs,last.frameNumber,raw.sensorWidth,raw.sensorHeight,raw.sensorCropLeft,raw.sensorCropTop,
            raw.width,raw.height,ownedSource(raw),shutter.frameCount,maxBytes,memoryBudget,pendingLimit)
        auxiliary27020=aux
        return aux
    }

    /**
     * ORIGINAL bjzhou RAW ingress. This intentionally bypasses the custom
     * Iris26972CDonorSabreGpuBurst.Plan and its custom RAW color/develop path.
     * The donor gets untouched RAW16 plus original per-frame Camera2 metadata.
     * No A/B image-processing class is referenced by this handoff.
     */
    @Synchronized
    internal fun <T> withOriginalDonorRawBurst(
        block: (com.hinnka.mycamera.processor.experimentc.Iris26975COriginalRawBurst) -> T,
    ): T {
        check(hasCompletePhysicalBurst()) {
            "$name incomplete/ambiguous original donor RAW/result rendezvous"
        }
        processedOnce = true
        val ordered = if(hdrSnapshot27061)referenceFirst27061(results.values) else results.values.sortedBy { it.metadata.frameNumber }
        val reference = ordered.first().metadata
        require(reference.sensorTimestampNs == shutter.referenceTimestampNs &&
            ordered.size == shutter.frameCount &&
            ordered.all { it.metadata.physicalCameraId == physicalCameraId &&
                it.metadata.cfaPattern == reference.cfaPattern &&
                it.metadata.sensorWhiteLevel == reference.sensorWhiteLevel &&
                kotlin.math.abs(it.metadata.exposureProduct / reference.exposureProduct - 1.0) <= 0.01 }) {
            "$name original donor reference/sensor/exposure differs"
        }
        val firstRaw = checkNotNull(raws[reference.sensorTimestampNs])
        val rawFrames = ordered.map { capture ->
            val raw = checkNotNull(raws[capture.metadata.sensorTimestampNs])
            require(raw.sensorWidth == firstRaw.sensorWidth &&
                raw.sensorHeight == firstRaw.sensorHeight &&
                raw.width == firstRaw.width && raw.height == firstRaw.height &&
                raw.sensorCropLeft == firstRaw.sensorCropLeft &&
                raw.sensorCropTop == firstRaw.sensorCropTop) {
                "$name donor raw geometry changed after shutter"
            }
            val source = ownedSource(raw)
            com.hinnka.mycamera.processor.experimentc.Iris26975COriginalRawBurst.Frame(
                metadata = capture.metadata,
                totalCaptureResult = capture.total,
                physicalCaptureResult = if (logicalCameraId == physicalCameraId) capture.total else
                    checkNotNull(capture.total.physicalCameraResults[physicalCameraId]) {
                        "$name missing exact physical donor capture result"
                    },
                sensorWidth = raw.sensorWidth,
                sensorHeight = raw.sensorHeight,
                cropLeft = raw.sensorCropLeft,
                cropTop = raw.sensorCropTop,
                rawWidth = raw.width,
                rawHeight = raw.height,
                raw16 = source,
            )
        }
        val burst = com.hinnka.mycamera.processor.experimentc
            .Iris26975COriginalRawBurst.create(physicalCameraId, shutter.referenceTimestampNs, rawFrames,
                auxiliary27020?.seal() ?: emptyList(), auxiliary27020?.audit27021() ?: "planned=0",
                hdrSnapshot27061,snapshotNormalEndTs27061,snapshotNormalEndFrame27061,shutterWb27063)
        // The gallery validates inside its already-open diagnostic lease.
        return block(burst)
    }

    /** The owner stays live until the synchronous donor transaction returns. */
    private fun ownedSource(raw: Raw): ByteBuffer {
        raw.preOwned27063?.let { return it.readOnly().also { b -> require(b.remaining().toLong()==raw.byteLength) } }
        raw.memory?.let { lease ->
            check(!shutter.night && raw.path == null && raw.sha256 == null)
            return lease.readOnly().also { require(it.remaining().toLong() == raw.byteLength) }
        }
        check(shutter.night)
        val path = checkNotNull(raw.path)
        val digest = MessageDigest.getInstance("SHA-256")
        val staging = ByteArray(256 * 1024)
        FileInputStream(path).use { input ->
            while (true) {
                val n = input.read(staging)
                if (n < 0) break
                if (n > 0) digest.update(staging, 0, n)
            }
        }
        require(path.length() == raw.byteLength && checkNotNull(raw.sha256).contentEquals(digest.digest())) {
            "$name Night RAW source changed after acquisition"
        }
        return FileInputStream(path).channel.use { channel ->
            channel.map(FileChannel.MapMode.READ_ONLY, 0L, raw.byteLength)
        }
    }

    @Synchronized
    override fun close() {
        if(closed) return
        closed=true
        var cause:Throwable?=null
        try { auxiliary27020?.close() } catch(failure:Throwable){cause=failure}
        auxiliary27020=null
        for(raw in raws.values) {
            try {
                if(raw.preOwned27063!=null) raw.preOwned27063.close()
                else if (raw.memory != null) raw.memory.close()
                else check(checkNotNull(raw.path).delete()) { "$name failed secure private-file deletion" }
            }
            catch(failure:Throwable) {
                if(cause==null) cause=failure else cause.addSuppressed(failure)
            }
        }
        raws.clear()
        results.clear()
        frameNumbers.clear()
        if (memoryReservation > 0L) {
            try { Iris26989CRawMemory.release(memoryReservation) }
            catch (failure: Throwable) {
                if (cause == null) cause = failure else cause.addSuppressed(failure)
            }
        }
        if(cause!=null)throw cause
    }

    internal companion object {
        private const val MIN_FREE_BYTES=128L*1024L*1024L
        private const val MAX_BURST_BYTES=8L*1024L*1024L*1024L
        fun create(manager:CameraManager,logicalCameraId:String,
            physicalCameraId:String,shutter:Iris26972CContract.Plan,
            scratchDirectory:File,desiredExposureProduct:Double,
            shutterTimeMillis:Long,
            diskLimitBytes:Long=MAX_BURST_BYTES,
            memoryBudgetBytes:Long=0L,preOwnedBytes27063:Long=0L,shutterWb27063:CaptureResult?=null,
            allowSnapshotIsoRounding27074:Boolean=false,snapshotReferenceSs27074:Long=0L,snapshotReferenceIso27074:Int=0):
                Iris26972CPhysicalRawSpool {
            require(logicalCameraId.isNotBlank() && physicalCameraId.isNotBlank() &&
                shutter.physicalLensId==physicalCameraId &&
                desiredExposureProduct.isFinite() && desiredExposureProduct > 0.0 &&
                shutterTimeMillis > 0L &&
                shutter.frameCount in 2..Iris26972CContract.MAX_NORMAL_FRAMES && scratchDirectory.isDirectory &&
                scratchDirectory.canWrite() &&
                diskLimitBytes in 1024L..MAX_BURST_BYTES) {
                "26972 C invalid frozen shutter, camera or scratch directory"
            }
            require(!allowSnapshotIsoRounding27074 || (!shutter.night && snapshotReferenceSs27074>0L && snapshotReferenceIso27074>0))
            require(preOwnedBytes27063 in 0L..diskLimitBytes && (!shutter.night || preOwnedBytes27063==0L))
            val reservation = if (shutter.night) 0L else diskLimitBytes-preOwnedBytes27063
            if (reservation > 0L) Iris26989CRawMemory.reserve(reservation, memoryBudgetBytes)
            try {
                return Iris26972CPhysicalRawSpool(manager,logicalCameraId,
                    physicalCameraId,shutter,scratchDirectory,diskLimitBytes,reservation,
                    desiredExposureProduct,shutterTimeMillis,shutterWb27063,allowSnapshotIsoRounding27074 && !shutter.night,snapshotReferenceSs27074,snapshotReferenceIso27074)
            } catch (failure: Throwable) {
                if (reservation > 0L) Iris26989CRawMemory.release(reservation)
                throw failure
            }
        }
    }
}
