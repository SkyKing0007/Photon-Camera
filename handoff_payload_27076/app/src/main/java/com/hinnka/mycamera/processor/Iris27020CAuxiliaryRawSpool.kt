package com.hinnka.mycamera.processor

import android.graphics.ImageFormat
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import com.particlesdevs.photoncamera.util.Log
import com.hinnka.mycamera.processor.experimentc.Iris26975COriginalRawBurst
import com.particlesdevs.photoncamera.processing.experimentc.Iris26976CRawTicketJoin
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy as Policy
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryRendezvous

/** Independent optional lease, never allowed to poison or consume the NORMAL spool.
 * Created only after all selected NORMAL results and RAWs have been paired.
 * The Camera2 owner must prove immutable request identity before calling start/total. */
internal class Iris27020CAuxiliaryRawSpool private constructor(
    val plan: Policy.Plan,
    private val manager: CameraManager,
    private val logicalId: String,
    private val physicalId: String,
    private val reference: Iris26972CPhysicalRawMetadata.Frozen,
    private val referenceResult: CaptureResult,
    private val sceneEvidence27022: Policy.Evidence,
    private val lastNormalTimestamp: Long,
    private val lastNormalFrame: Long,
    private val sensorWidth: Int,
    private val sensorHeight: Int,
    private val left: Int,
    private val top: Int,
    private val width: Int,
    private val height: Int,
    pendingLimit: Int,
    private val reservedBytes: Long,
) : AutoCloseable {
    private data class Total(val metadata: Iris26972CPhysicalRawMetadata.Frozen,val total:TotalCaptureResult)
    private val joined=Iris27020CAuxiliaryRendezvous<Iris26989CRawMemory,Total>(plan) { it.close() }
    private val tickets=Iris26976CRawTicketJoin<Image>(maxOf(2,plan.auxiliary.size),maxOf(1,pendingLimit),{ it.close() },false)
    private var sealed=false
    private var closed=false
    private var frames:List<Iris26975COriginalRawBurst.Frame> = emptyList()
    private val outcomes27021=java.util.IdentityHashMap<Policy.Request,String>()
    private var sealedAudit27021=""
    private fun record27021(request:Policy.Request,reason:String) {
        val index=plan.auxiliary.indexOf(request)
        outcomes27021[request]=reason
        Log.i(TAG,"27021 aux ticket=$index role=${request.role} requestedSs=${request.shutterNs} requestedIso=${request.iso} $reason")
    }
    @Synchronized fun audit27021():String=sealedAudit27021
    fun referenceFocus27022():Float=reference.focusDistanceDiopters
    @Synchronized fun started(request:Policy.Request,ts:Long,number:Long) {
        if(closed||sealed)return
        if(ts<=lastNormalTimestamp||number<=lastNormalFrame||!joined.start(request,ts,number)) {
            record27021(request,"start_rejected ts=$ts frame=$number");joined.reject(request);return
        }
        try { tickets.start(ts)?.let(::stage) } catch(t:RuntimeException) { record27021(request,"start_join_failure");joined.reject(request);Log.w(TAG,"aux start rejected",t) }
    }
    @Synchronized fun total(request:Policy.Request,total:TotalCaptureResult) {
        if(closed||sealed)return
        try {
            val m=Iris26972CPhysicalRawMetadata.freezeFromTotal(manager,logicalId,physicalId,total)
            val physical=if(logicalId==physicalId)total else checkNotNull(total.physicalCameraResults[physicalId])
            val white=physical.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL)
            val cropMatches=physical.get(CaptureResult.SCALER_CROP_REGION)==referenceResult.get(CaptureResult.SCALER_CROP_REGION)
            val zoomMatches=android.os.Build.VERSION.SDK_INT<30 || physical.get(CaptureResult.CONTROL_ZOOM_RATIO)==referenceResult.get(CaptureResult.CONTROL_ZOOM_RATIO)
            val focusMatches=(!reference.focusDistanceDiopters.isFinite()&&!m.focusDistanceDiopters.isFinite())||
                (reference.focusDistanceDiopters.isFinite()&&m.focusDistanceDiopters.isFinite()&&kotlin.math.abs(reference.focusDistanceDiopters-m.focusDistanceDiopters)<=.05f)
            val benefitQuads27022=if(request.role==Policy.Role.SHADOW_GAIN)
                Policy.beneficialShadowQuads27062(noise(reference),noise(m),sceneEvidence27022,m.exposureProduct/reference.exposureProduct) else -1
            val reason=when {
                !cropMatches -> "crop"
                !zoomMatches -> "zoom"
                !focusMatches -> "focus"
                m.sensorTimestampNs<=lastNormalTimestamp || m.frameNumber<=lastNormalFrame -> "normal_overlap"
                m.physicalCameraId!=physicalId || m.cfaPattern!=reference.cfaPattern -> "sensor_identity"
                m.sensorWhiteLevel!=reference.sensorWhiteLevel || (white!=null && white!=reference.sensorWhiteLevel) -> "white_level"
                m.sensorTimestampNs!=physical.get(CaptureResult.SENSOR_TIMESTAMP) || m.exposureTimeNs!=physical.get(CaptureResult.SENSOR_EXPOSURE_TIME) || m.sensitivityIso!=physical.get(CaptureResult.SENSOR_SENSITIVITY) -> "physical_metadata"
                !com.particlesdevs.photoncamera.processing.experimentc.Iris26980CExactExposureGroup.withinAnalogLimit(
                    m.sensitivityIso,reference.maximumAnalogSensitivityIso) -> "actual_analog_iso"
                !Policy.actualMatches(plan,request,m.exposureTimeNs,m.sensitivityIso) -> "actual_exposure"
                else -> "ok"
            }
            val accepted=joined.total(request,m.sensorTimestampNs,m.frameNumber,m.exposureTimeNs,m.sensitivityIso,Total(m,total),reason=="ok")
            record27021(request,"actualSs=${m.exposureTimeNs} actualIso=${m.sensitivityIso} refFocus=${reference.focusDistanceDiopters} actualFocus=${m.focusDistanceDiopters} gainBeneficialQuads=$benefitQuads27022/${sceneEvidence27022.sampledQuads} result="+(if(accepted) "metadata_accepted" else if(reason=="ok") "ticket_mismatch" else reason))
            if(!accepted)joined.reject(request)
        } catch(t:RuntimeException) { record27021(request,"physical_calibration_failure");joined.reject(request);Log.w(TAG,"aux physical calibration rejected",t) }
    }
    @Synchronized fun reject(request:Policy.Request){if(!closed&&!sealed){record27021(request,"HAL_capture_failure");joined.reject(request)}}
    @Synchronized fun raw(image:Image) {
        if(closed||sealed){image.close();return}
        val ts=image.timestamp
        if(ts<=lastNormalTimestamp){image.close();return}
        tickets.image(ts,image)?.let(::stage)
    }
    private fun stage(image:Image) {
        val ts=image.timestamp
        var lease:Iris26989CRawMemory?=null
        try {
            if(!joined.owns(ts))return
            val crop=image.cropRect
            require(image.format==ImageFormat.RAW_SENSOR&&image.planes.size==1&&image.width==sensorWidth&&image.height==sensorHeight&&
                crop.left==left&&crop.top==top&&crop.width()==width&&crop.height()==height)
            val p=image.planes.single();require(p.pixelStride==2)
            val a=com.hinnka.mycamera.processor.experimentc.original129.utils.DirectBufferAllocator
            lease=Iris26989CRawMemory.copy(p.buffer,p.rowStride,left,top,width,height,a::allocateNative,a::freeNative)
            val owned=lease;lease=null;joined.raw(ts,owned)
        } catch(t:RuntimeException) { joined.rejectTimestamp(ts);Log.w(TAG,"aux RAW rejected",t) }
        finally { try{lease?.close()}finally{image.close()} }
    }
    @Synchronized fun allResolved():Boolean = joined.allResolved()
    @Synchronized fun seal():List<Iris26975COriginalRawBurst.Frame> {
        if(sealed)return frames
        check(!closed);sealed=true;tickets.close()
        sealedAudit27021=joined.audit27021()+" outcomes="+plan.auxiliary.mapIndexed{index,r->"$index:${outcomes27021[r]?:"no_result"}"}.joinToString(";")
        frames=joined.seal().map { p ->
            Iris26975COriginalRawBurst.Frame(p.metadata.metadata,p.metadata.total,
                if(logicalId==physicalId)p.metadata.total else checkNotNull(p.metadata.total.physicalCameraResults[physicalId]),
                sensorWidth,sensorHeight,left,top,width,height,p.raw.readOnly(),p.request.role)
        }
        Log.i(TAG,"IRIS_27021_AUX_CAPTURED accepted=${frames.size} planned=${plan.auxiliary.size} $sealedAudit27021")
        return frames
    }
    @Synchronized override fun close() {
        if(closed)return;closed=true
        try{tickets.close()}finally{try{joined.close()}finally{Iris26989CRawMemory.release(reservedBytes)}}
    }
    companion object {
        private const val TAG="Iris27020Aux"
        private fun noise(m:Iris26972CPhysicalRawMetadata.Frozen):Policy.Noise {
            val (shot,read)=m.copyCanonicalNoiseForAudit()
            return Policy.Noise(m.sensitivityIso,DoubleArray(4){shot[it].toDouble()},DoubleArray(4){read[it].toDouble()})
        }
        internal fun create(manager:CameraManager,logicalId:String,physicalId:String,reference:Iris26972CPhysicalRawMetadata.Frozen,
            referenceResult:CaptureResult,lastTs:Long,lastFrame:Long,sensorWidth:Int,sensorHeight:Int,left:Int,top:Int,width:Int,height:Int,
            raw:java.nio.ByteBuffer,normalCount:Int,normalBytes:Long,budget:Long,pendingLimit:Int):Iris27020CAuxiliaryRawSpool? {
            val perFrame=width.toLong()*height*2L
            // The optional GPU arena overlaps the existing NORMAL arena; reserve spare
            // physical memory before adding any RAW leases. This never reduces NORMAL count.
            val pixels=width.toLong()*height
            if(pixels>13_000_000L)return null
            val gpuHeadroom=pixels*56L + 64L*1024L*1024L
            val slots=minOf(5,((budget-normalBytes-gpuHeadroom).coerceAtLeast(0L)/perFrame).toInt())
            if(slots<=0)return null
            val phase=when(reference.cfaPattern){0->intArrayOf(0,1,2,3);1->intArrayOf(1,0,3,2);2->intArrayOf(2,3,0,1);else->intArrayOf(3,2,1,0)}
            val black=reference.copyCanonicalBlackForAudit()
            val evidence=Policy.measure(raw,width*2,0,0,width,height,reference.sensorWhiteLevel,FloatArray(4){black[phase[it]]})
            val characteristics=manager.getCameraCharacteristics(physicalId)
            val ssRange=characteristics.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) ?: return null
            val isoRange=characteristics.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) ?: return null
            val minIso=isoRange.lower
            val maxAnalog27074=minOf(isoRange.upper,reference.maximumAnalogSensitivityIso)
            if(maxAnalog27074<minIso)return null
            val flicker=when(referenceResult.get(CaptureResult.STATISTICS_SCENE_FLICKER)) {
                CaptureResult.STATISTICS_SCENE_FLICKER_50HZ -> 10_000_000L
                CaptureResult.STATISTICS_SCENE_FLICKER_60HZ -> 8_333_333L
                else -> when(referenceResult.get(CaptureResult.CONTROL_AE_ANTIBANDING_MODE)) {
                    CaptureResult.CONTROL_AE_ANTIBANDING_MODE_50HZ -> 10_000_000L
                    CaptureResult.CONTROL_AE_ANTIBANDING_MODE_60HZ -> 8_333_333L
                    else -> 0L
                }
            }
            val plan=Policy.planSnapshot27062(reference.exposureTimeNs,reference.sensitivityIso,normalCount,ssRange.lower,ssRange.upper,
                minIso,maxAnalog27074,slots,flicker,evidence,noise(reference))
            if(plan.auxiliary.isEmpty())return null
            val reserved=perFrame*plan.auxiliary.size
            Iris26989CRawMemory.reserve(reserved,budget)
            try {
                return Iris27020CAuxiliaryRawSpool(plan,manager,logicalId,physicalId,reference,referenceResult,evidence,lastTs,lastFrame,sensorWidth,sensorHeight,left,top,width,height,pendingLimit,reserved)
            } catch(t:Throwable){Iris26989CRawMemory.release(reserved);throw t}
        }
    }
}
