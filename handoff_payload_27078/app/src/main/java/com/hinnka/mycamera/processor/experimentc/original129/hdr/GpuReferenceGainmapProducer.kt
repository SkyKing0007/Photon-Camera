package com.hinnka.mycamera.processor.experimentc.original129.hdr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Build
import androidx.annotation.RequiresApi
import com.hinnka.mycamera.processor.experimentc.Iris26978CFinalOutput
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27028SdrPolicy
import com.hinnka.mycamera.processor.experimentc.original129.raw.Iris27024StageDump
import com.hinnka.mycamera.processor.experimentc.original129.utils.LargeDirectBuffer
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.Executors
import kotlin.system.measureTimeMillis

class GpuReferenceGainmapProducer : GainmapProducer {
    private val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "GpuReferenceGainmapProducer-GL").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var rawLumaResidualProgram = 0
    private var photoTone27003Program = 0
    private var vertexBuffer: FloatBuffer? = null
    private var texCoordBuffer: FloatBuffer? = null
    private var indexBuffer: ShortBuffer? = null
    private var isInitialized = false
    // Dispatcher-confined, capture-owned texture lease. A stale identity never matches.
    private var cachedScene27038: Bitmap? = null
    private var cachedSceneTexture27038 = 0
    private var cachedHdrShoulder27042: FloatArray? = null
    private fun clearScene27038() {
        if(cachedSceneTexture27038!=0)GLES30.glDeleteTextures(1,intArrayOf(cachedSceneTexture27038),0)
        cachedSceneTexture27038=0;cachedScene27038=null;cachedHdrShoulder27042=null
    }
    internal suspend fun releaseCaptureScene27038(scene:Bitmap?) = withContext(dispatcher+NonCancellable) {
        if(scene!=null && cachedScene27038===scene)clearScene27038()
    }
    private fun takeScene27038(scene:Bitmap):Int {
        if(cachedScene27038!==scene || cachedSceneTexture27038==0)return uploadBitmapTexture(scene)
        val texture=cachedSceneTexture27038
        cachedSceneTexture27038=0;cachedScene27038=null;cachedHdrShoulder27042=null
        PLog.i(TAG,"27038 reused capture scene GPU texture")
        return texture
    }

    /** Photo-only FP16 encoded input; continuous tone, color and gamut before the sole SDR
     * byte conversion. Retain the original high-precision bitmap for HDR headroom rebasing.
     * The LUT entries are floating point and interpolated; no CPU pixel loop or extra blur.
     */
    internal data class PhotoTone27016(val bitmap: Bitmap, val hdrBalance: Float)

    // Plan only from the current capture's 8 + 16n display samples.
    private fun adaptive27078(samples: ByteBuffer, iso: Int, exposureNs: Long): FloatArray {
        fun smooth(lo: Double, hi: Double, value: Double): Double {
            val t = ((value-lo)/(hi-lo)).coerceIn(0.0,1.0)
            return t*t*(3.0-2.0*t)
        }
        val codes = DoubleArray(samples.capacity()/4)
        var bright = 0.0
        for (i in codes.indices) {
            val j = i*4
            val v = ((samples.get(j).toInt() and 255) + (samples.get(j+1).toInt() and 255) +
                (samples.get(j+2).toInt() and 255))/3.0
            codes[i] = v
            bright += smooth(209.0,241.0,v)
        }
        codes.sort()
        val broad = smooth(.018,.045,bright/codes.size)
        val mid = smooth(100.0,126.0,(codes[(codes.size-1)/2]+codes[codes.size/2])*.5)
        val x = intArrayOf(0,12,30,55,85,125,165,195,222,240,255)
        val a = intArrayOf(0,7,21,43,68,95,145,179,214,235,255)
        val b = intArrayOf(0,8,23,49,71,90,135,166,199,228,255)
        val c = intArrayOf(0,7,21,44,66,93,126,154,180,207,255)
        val y = DoubleArray(x.size) { (1.0-broad)*(a[it]+(b[it]-a[it])*mid)+broad*c[it] }
        // Monotone cubic Hermite interpolation. All three anchor curves increase strictly.
        val h = DoubleArray(10) { (x[it+1]-x[it]).toDouble() }
        val s = DoubleArray(10) { (y[it+1]-y[it])/h[it] }
        val d = DoubleArray(11)
        fun end(i: Int,j: Int) = (((2*h[i]+h[j])*s[i]-h[i]*s[j])/(h[i]+h[j])).coerceAtLeast(0.0)
        d[0]=end(0,1)
        d[10]=end(9,8)
        for (i in 1..9) {
            val left=2*h[i]+h[i-1]
            val right=h[i]+2*h[i-1]
            d[i]=(left+right)/(left/s[i-1]+right/s[i])
        }
        val values=FloatArray(41)
        fun rounded(v:Double, scale:Double)=(Math.rint(v*scale)/scale).toFloat()
        for(i in 0..9) {
            val t=(d[i]+d[i+1]-2*s[i])/h[i]
            values[4*i]=rounded(t/h[i],1e11)
            values[4*i+1]=rounded((s[i]-d[i])/h[i]-t,1e9)
            values[4*i+2]=rounded(d[i],1e9)
            values[4*i+3]=rounded(y[i],1e7)
        }
        values[40]=rounded(smooth(6.0,12.0,kotlin.math.log2(1e11/(iso.toDouble()*exposureNs))),1e9)
        return values
    }

    internal suspend fun recalibratePhoto27003(source: Bitmap, iso27078: Int, exposureNs27078: Long, legacyTone: FloatArray, saturation27005: Float, naturalStrength27012: Float, captureScene27032: Bitmap? = null, hasShort27037: Boolean = false): PhotoTone27016 = withContext(dispatcher) {
        require(Iris26978CFinalOutput.isHighPrecisionEncodedSdr27011(source) &&
            legacyTone.size == 256 && legacyTone.all { it.isFinite() && it in 0f..1f })
        require(saturation27005.isFinite() && saturation27005 in 0f..2f)
        require(naturalStrength27012.isFinite() && naturalStrength27012 in 0f..1f)
        check(ensureInitialized()) { "27003 tone EGL initialization failed" }
        clearScene27038()
        if (photoTone27003Program == 0) {
            val vs = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
            try { photoTone27003Program = linkProgram(vs, PHOTO_TONE_27003_FRAGMENT_SHADER, "photoTone27003") }
            finally { if (vs != 0) GLES30.glDeleteShader(vs) }
        }
        check(photoTone27003Program != 0) { "27003 tone program unavailable" }
        val width = source.width
        val height = source.height
        var inputTexture = 0
        var captureTexture27032 = 0
        var extra27078: RenderTarget? = null
        var target: RenderTarget? = null
        var output: Bitmap? = null
        var hdrBalance27016 = 0f
        var hdrShoulder27042: FloatArray? = null
        try {
            inputTexture = uploadBitmapTexture(source)
            val scene27032 = captureScene27032?.takeIf { !it.isRecycled && it.width == width && it.height == height &&
                it.config == Bitmap.Config.RGBA_F16 && it.colorSpace?.id == ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB).id }
            if (scene27032 != null) {
                try { captureTexture27032 = uploadBitmapTexture(scene27032) }
                catch (failure: OutOfMemoryError) { PLog.w(TAG,"27032 scene texture memory unavailable") }
                catch (failure: Exception) { PLog.w(TAG,"27032 scene texture unavailable: ${failure.message}") }
            }
            GLES30.glUseProgram(photoTone27003Program)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureHighlight27032"),0)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uSceneShoulder27042"),0)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureProbe27032"),0)

            val mode27078=GLES30.glGetUniformLocation(photoTone27003Program,"uMode27078")
            val guideUnit27078=GLES30.glGetUniformLocation(photoTone27003Program,"uGuide")
            GLES30.glUniform1i(mode27078,0)
            GLES30.glUniform1i(guideUnit27078,0)
            fun bindToneInputs(curve: FloatArray, saturation: Float) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTexture)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program, "uPhoto"), 0)
                GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program, "uLegacyTone[0]"), 64, curve, 0)
                GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program, "uSaturation27005"), saturation)
                GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program, "uNaturalStrength27012"), naturalStrength27012)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,if(captureTexture27032 != 0) captureTexture27032 else inputTexture)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureScene27032"),1)

            }
            // Measure the actual old rendering on a tiny stratified grid, in the
            // existing owned EGL context. The sample is NOT a source for output
            // pixels and never feeds a spatial mask, denoiser or blur.
            val dither = GLES30.glIsEnabled(GLES30.GL_DITHER)
            GLES30.glDisable(GLES30.GL_DITHER)
            try {
                val sampleBytes = if (naturalStrength27012 > 0f) {
                    val sample = createRenderTarget(96,96)
                    try {
                        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,sample.framebufferId)
                        check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE)
                        GLES30.glViewport(0,0,96,96)
                        bindToneInputs(Iris26978CFinalOutput.photoToneCurve27011(0f),1f)
                        GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uMeasure27013"),1)
                        drawQuad(photoTone27003Program); checkGlError("27013 reference sample draw")
                        val bytes=ByteBuffer.allocateDirect(96*96*4)
                        GLES30.glReadPixels(0,0,96,96,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,bytes)
                        checkGlError("27013 reference sample readback")
                        bytes.position(0); ByteArray(96*96*4).also { bytes.get(it) }
                    } finally { sample.release() }
                } else null
                val plan=Iris26978CFinalOutput.planTone27013(sampleBytes,naturalStrength27012,legacyTone)
                hdrBalance27016 = plan.hdrBalance27016
                PLog.d(TAG,"27016 adaptive tone ${plan.evidence}")
                val guide27078 = createRenderTarget(width,height)
                var destination = guide27078
                target=destination
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,destination.framebufferId)
                check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE)
                GLES30.glViewport(0,0,width,height)
                bindToneInputs(legacyTone,saturation27005)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uMeasure27013"),0)
                GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uAdaptive27013"),if(plan.weight>0f) 1 else 0)
                GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program,"uHdrBalance27016"),hdrBalance27016)
                GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uBase27013[0]"),64,plan.baseline,0)
                GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uTarget27013[0]"),64,plan.target,0)
                val capturePlan27032 = if (captureTexture27032 != 0) {
                    var probe: RenderTarget? = null
                    try {
                        val sampleSize=256
                        val sample=createRenderTarget(sampleSize,sampleSize,float27032=true)
                        probe=sample
                        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,sample.framebufferId)
                        check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE)
                        GLES30.glViewport(0,0,sampleSize,sampleSize)
                        bindToneInputs(legacyTone,saturation27005)
                        val dump27037=Iris27024StageDump.current()
                        fun probe27037(mode:Int): Iris27028SdrPolicy.CaptureHighlight27032? {
                            GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureProbe27032"),mode)
                            drawQuad(photoTone27003Program);checkGlError("27032 final tone probe $mode")
                            val bytes=ByteBuffer.allocateDirect(sampleSize*sampleSize*16).order(ByteOrder.nativeOrder())
                            GLES30.glReadPixels(0,0,sampleSize,sampleSize,GLES30.GL_RGBA,GLES30.GL_FLOAT,bytes)
                            checkGlError("27032 final tone probe read $mode")
                            val data=FloatArray(sampleSize*sampleSize*4)
                            bytes.position(0);bytes.asFloatBuffer().get(data)
                            dump27037?.floats("replay_sdr_probe27037_mode$mode",data,"GPU probe float32 LE 256x256 RGBA: radiance (censored=-1-lowerBound; invalid=-1), encoded code, peak, residual fallback",finalReplay=true)
                            if(mode==1){
                                hdrShoulder27042=Iris27028SdrPolicy.planHdrShoulder27042(data)
                                // Keep existing compact diagnostic region selector's sentinel convention.
                                hdrShoulder27042?.let{dump27037?.floats("hdr_shoulder27042",it,finalReplay=true)}
                            }
                            return Iris27028SdrPolicy.planCaptureHighlight27032(data){ reason ->
                                PLog.i(TAG,"27037 SDR plan mode=$mode: $reason")
                                dump27037?.text("sdr_plan27037_mode$mode",reason,finalReplay=true)
                            }
                        }
                        // A small physical highlight can fall between the regular probe's
                        // sample centers. Only if the normal plan is unavailable, search each
                        // native cell for one already-accepted SHORT witness. Do NOT lower
                        // brightness/range/support gates, or use censored samples as radiance.
                        val primary27037=probe27037(1)
                        if(primary27037!=null || !hasShort27037 || width>sampleSize*32 || height>sampleSize*32)primary27037
                        else probe27037(2)
                    } catch (failure: Exception) { PLog.w(TAG,"27032 final highlight probe unavailable: ${failure.message}");null }
                    finally {
                        GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureProbe27032"),0)
                        probe?.release()
                        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,destination.framebufferId)
                        GLES30.glViewport(0,0,width,height)
                        bindToneInputs(legacyTone,saturation27005)
                    }
                } else null
                if(capturePlan27032 != null) {
                    GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureX27032"),1,capturePlan27032.x,0)
                    GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureY27032"),1,capturePlan27032.y,0)
                    GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureSlope27032"),1,capturePlan27032.slopes,0)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uCaptureHighlight27032"),1)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(photoTone27003Program,"uSceneShoulder27042"),if(capturePlan27032.sceneShoulder27042)1 else 0)
                }
                PLog.i(TAG,"27032 independent final tone active=${capturePlan27032 != null} radiance=${capturePlan27032?.x?.contentToString()}")
                drawQuad(photoTone27003Program); checkGlError("27013 unified tone draw")
                if (iso27078>0 && exposureNs27078>0L && width>=9 && height>=9) {
                    val sw=(width+7)/16
                    val sh=(height+7)/16
                    val bytes=ByteBuffer.allocateDirect(sw*sh*4)
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
                    GLES30.glUniform1i(guideUnit27078,2)
                    val small=createRenderTarget(sw,sh)
                    try {
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,guide27078.textureId)
                        GLES30.glUniform1i(mode27078,1)
                        GLES30.glViewport(0,0,sw,sh)
                        drawQuad(photoTone27003Program)
                        GLES30.glReadPixels(0,0,sw,sh,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,bytes)
                        checkGlError("27078 display sample")
                    } finally { small.release() }
                    val fit=adaptive27078(bytes,iso27078,exposureNs27078)
                    val corrected=createRenderTarget(width,height)
                    extra27078=corrected
                    GLES30.glViewport(0,0,width,height)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,guide27078.textureId)
                    GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uCurve27078[0]"),10,fit,0)
                    GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program,"uLight27078"),fit[40])
                    GLES30.glUniform1i(mode27078,2)
                    drawQuad(photoTone27003Program)
                    checkGlError("27078 adaptive Photo")
                    destination=corrected
                    GLES30.glUniform1i(mode27078,0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    PLog.i(TAG,"27078 adaptive Photo iso=$iso27078 exposureNs=$exposureNs27078 light=${fit[40]}")
                }
                Iris27024StageDump.current()?.let { dump ->
                    dump.text("replay_final_tone_contract27037", "width=$width height=$height adaptive=${if(plan.weight>0f)1 else 0} hdrBalance=$hdrBalance27016 saturation=$saturation27005 natural=$naturalStrength27012 highlight=${if(capturePlan27032!=null)1 else 0} scene=${if(captureTexture27032!=0)1 else 0} sceneShoulder27042=${if(capturePlan27032?.sceneShoulder27042==true)1 else 0}",finalReplay=true)
                    dump.floats("replay_final_tone_legacy27037",legacyTone,finalReplay=true)
                    dump.floats("replay_final_tone_base27037",plan.baseline,finalReplay=true)
                    dump.floats("replay_final_tone_target27037",plan.target,finalReplay=true)
                    capturePlan27032?.let { cp ->
                        dump.floats("replay_final_tone_curve27037",cp.x+cp.y+cp.slopes,finalReplay=true)
                    }
                    dump.replayFinalTonePatches27037("tone_input",inputTexture,width,height)
                    if(captureTexture27032!=0)dump.replayFinalTonePatches27037("tone_scene",captureTexture27032,width,height)
                    dump.replayFinalTonePatches27037("tone_output",destination.textureId,width,height,GLES30.GL_UNSIGNED_BYTE,4)
                }
            } finally { if(dither) GLES30.glEnable(GLES30.GL_DITHER) }
            val rgba = LargeDirectBuffer.allocate(width.toLong()*height.toLong()*4L, "27003 GPU SDR tone readback")
                ?: error("27003 GPU SDR readback allocation failed")
            try {
                GLES30.glReadPixels(0,0,width,height,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,rgba)
                checkGlError("27003 tone readback")
                rgba.position(0)
                val result = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888,false,ColorSpace.get(ColorSpace.Named.SRGB))
                output = result
                result.copyPixelsFromBuffer(rgba)
                output = null
                if(captureTexture27032!=0 && scene27032!=null){
                    cachedScene27038=scene27032;cachedSceneTexture27038=captureTexture27032;cachedHdrShoulder27042=hdrShoulder27042
                    captureTexture27032=0
                }
                PhotoTone27016(result,hdrBalance27016)
            } finally { LargeDirectBuffer.free(rgba) }
        } finally {
            output?.recycle()
            extra27078?.release()
            target?.release()
            if (inputTexture != 0) GLES30.glDeleteTextures(1,intArrayOf(inputTexture),0)
            if (captureTexture27032 != 0) GLES30.glDeleteTextures(1,intArrayOf(captureTexture27032),0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
        }
    }

    override suspend fun build(source: GainmapSourceSet, strength: Float): GainmapResult? = withContext(dispatcher) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return@withContext null
        if (source.sourceKind != SourceKind.RAW) return@withContext null
        val config = RAW_CONFIG
        val hdrBuffer = source.hdrReference ?: return@withContext null
        val hdrReference = hdrBuffer.bitmap
        val sdrBase = source.sdrBase
        if (sdrBase.width <= 0 || sdrBase.height <= 0) {
            return@withContext null
        }
        if (hdrReference.width <= 0 || hdrReference.height <= 0) {
            return@withContext null
        }
        if (hdrBuffer.encoding != HdrBufferEncoding.LINEAR_SRGB) {
            PLog.e(
                TAG,
                "Rejecting RAW gainmap input: expected=${HdrBufferEncoding.LINEAR_SRGB}, actual=${hdrBuffer.encoding}"
            )
            return@withContext null
        }
        val lutLuminanceGainMap = source.lutLuminanceGainMap
        val expectedColorSpace = ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB)
        val hdrColorSpace = hdrReference.colorSpace
        if (hdrReference.config != Bitmap.Config.RGBA_F16 || hdrColorSpace?.id != expectedColorSpace.id) {
            PLog.e(
                TAG,
                "Rejecting RAW HDR reference bitmap: config=${hdrReference.config}, colorSpace=$hdrColorSpace"
            )
            return@withContext null
        }
        if (sdrBase.colorSpace?.isSrgb != true) {
            PLog.e(TAG, "Rejecting RAW SDR base outside sRGB: colorSpace=${sdrBase.colorSpace}")
            return@withContext null
        }
        if (lutLuminanceGainMap?.encoding != LuminanceGainMapEncoding.LINEAR_RATIO ||
            lutLuminanceGainMap.bitmap.config != Bitmap.Config.RGBA_F16 ||
            lutLuminanceGainMap.bitmap.colorSpace?.id != expectedColorSpace.id
        ) {
            PLog.e(
                TAG,
                "Rejecting RAW LUT luminance sidecar: " +
                    "encoding=${lutLuminanceGainMap?.encoding}, " +
                    "config=${lutLuminanceGainMap?.bitmap?.config}, " +
                    "colorSpace=${lutLuminanceGainMap?.bitmap?.colorSpace}"
            )
            return@withContext null
        }
        if (!ensureInitialized()) return@withContext null

        var result: GainmapResult? = null
        val elapsed = measureTimeMillis {
            result = runCatching {
                renderRawLumaResidualGainmap(source, sdrBase, hdrReference, config, strength)
            }.onFailure {
                PLog.e(TAG, "GPU gainmap failed for ${source.sourceKind}", it)
            }.getOrNull()
        }
        PLog.d(TAG, "GPU gainmap build took ${elapsed}ms, source=${source.sourceKind}, lutTransfer=full_reference, gainPolicy=${if (source.preToneSdr27001 != null) "C27017_final_base_highlight_only" else "C26992_highlight_only"}, success=${result != null}")
        result
    }

    /**
     * Computes the new linear-light RAW residual while keeping the LUT-rendered SDR RGB as the
     * playback color base. A single luminance gain is therefore encoded for all three channels.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun renderRawLumaResidualGainmap(
        source: GainmapSourceSet,
        sdrBase: Bitmap,
        hdrReference: Bitmap,
        config: Config,
        strength: Float,
    ): GainmapResult? {
        val width = downsampleDimension(sdrBase.width, config.downsample)
        val height = downsampleDimension(sdrBase.height, config.downsample)
        // This metadata describes when the encoded content gain has been fully applied. It is
        // not the current panel's capability; Android supplies that capability at playback.
        var fullHdrRatio = if(source.preToneSdr27001!=null)4f else config.maxGainRatio

        val lutLuminanceGainMap = source.lutLuminanceGainMap?.bitmap ?: return null
        if (hdrReference.width != sdrBase.width || hdrReference.height != sdrBase.height ||
            lutLuminanceGainMap.width != width || lutLuminanceGainMap.height != height
        ) {
            PLog.e(
                TAG,
                "RAW residual inputs must be pixel-aligned: " +
                    "lutGain=${lutLuminanceGainMap.width}x${lutLuminanceGainMap.height}, " +
                    "gainmap=${width}x$height, " +
                    "sdr=${sdrBase.width}x${sdrBase.height}, " +
                    "hdr=${hdrReference.width}x${hdrReference.height}"
            )
            return null
        }

        val preTone = source.preToneSdr27001
        if (preTone != null && (preTone.isRecycled || preTone.width != sdrBase.width ||
                preTone.height != sdrBase.height || !Iris26978CFinalOutput.isHighPrecisionEncodedSdr27011(preTone))) return null
        val lutLuminanceGainUpload = prepareUploadBitmap(lutLuminanceGainMap)
        val sdrUpload = prepareUploadBitmap(sdrBase)
        val hdrUpload = prepareUploadBitmap(hdrReference)
        val lutLuminanceGainTexture = uploadBitmapTexture(lutLuminanceGainUpload.bitmap)
        val sdrTexture = uploadBitmapTexture(sdrUpload.bitmap)
        val hdrTexture = uploadBitmapTexture(hdrUpload.bitmap)
        val target = createRenderTarget(width, height)
        var sceneTexture27034=0
        var ratioGrid27036: RenderTarget? = null
        var hdrShoulder27042: FloatArray? = null
        try {
            val sceneExposure27035=source.captureSceneExposureGain27035?.takeIf { it.isFinite() && it>0f }
            val scene27034=source.captureScene27034?.takeIf { preTone!=null && sceneExposure27035!=null && !it.isRecycled &&
                it.width==sdrBase.width && it.height==sdrBase.height && it.config==Bitmap.Config.RGBA_F16 &&
                it.colorSpace?.id==ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB).id && !it.isPremultiplied }
            if(scene27034!=null){
                try {
                    hdrShoulder27042=cachedHdrShoulder27042?.takeIf { cachedScene27038===scene27034 }
                    sceneTexture27034=takeScene27038(scene27034)
                    // 27049: use the existing capture-global observed peak, or a small
                    // observed-only gain calibration probe when no censored-white plan exists.
                    // Never use a per-pixel exposure or censor threshold to select gain.
                    if(hdrShoulder27042==null) {
                        val calibration=createRenderTarget(256,256,float27032=true)
                        try {
                            renderRawLumaResidualPass(calibration,lutLuminanceGainTexture,sdrTexture,hdrTexture,true,
                                config.minGainRatio,config.maxGainRatio,strength,sceneTexture27034,true,
                                checkNotNull(sceneExposure27035),null,probe27049=true)
                            val bytes=ByteBuffer.allocateDirect(256*256*16).order(ByteOrder.nativeOrder())
                            GLES30.glReadPixels(0,0,256,256,GLES30.GL_RGBA,GLES30.GL_FLOAT,bytes)
                            checkGlError("27049 observed HDR calibration")
                            bytes.position(0)
                            val values=bytes.asFloatBuffer()
                            val observed=ArrayList<Float>()
                            for(i in 0 until 256*256) {
                                val x=values.get(i*4)
                                if(x.isFinite() && x>0f)observed.add(x)
                            }
                            observed.sort()
                            // Same physical scene units as the inherited shoulder; use
                            // the upper observed percentile, not an isolated maximum.
                            val peak=if(observed.size>=64) observed[(.999f*observed.lastIndex).toInt()] else 0f
                            hdrShoulder27042=floatArrayOf(0f,0f,peak,1f)
                        } finally { calibration.release() }
                    }
                    val probe=createRenderTarget(width,height,float27032=true)
                    ratioGrid27036=probe
                    renderRawLumaResidualPass(probe,lutLuminanceGainTexture,sdrTexture,hdrTexture,true,
                        config.minGainRatio,config.maxGainRatio,strength,sceneTexture27034,true,checkNotNull(sceneExposure27035),hdrShoulder27042)
                    // Reuse the exact measured ratio grid. A GPU maximum reduction reads
                    // one float texel, rather than downloading the entire RGBA32F grid.
                    val capacityFloor27043=if(preTone!=null)4f else config.maxGainRatio
                    fullHdrRatio=try { reduceGainCapacity27036(probe,capacityFloor27043) }
                    catch(failure:Exception) {
                        PLog.w(TAG,"27036 GPU gain reduction unavailable: ${failure.message}")
                        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,probe.framebufferId)
                        measureGainCapacity27034(width,height,capacityFloor27043)
                    }
                } catch(failure:Exception){
                    PLog.w(TAG,"27034 adaptive HDR unavailable: ${failure.message}")
                    if(sceneTexture27034!=0)GLES30.glDeleteTextures(1,intArrayOf(sceneTexture27034),0)
                    sceneTexture27034=0;fullHdrRatio=if(preTone!=null)4f else config.maxGainRatio
                } catch(failure:OutOfMemoryError){
                    PLog.w(TAG,"27034 adaptive HDR memory unavailable")
                    if(sceneTexture27034!=0)GLES30.glDeleteTextures(1,intArrayOf(sceneTexture27034),0)
                    sceneTexture27034=0;fullHdrRatio=if(preTone!=null)4f else config.maxGainRatio
                }
            }
            PLog.i(TAG,"27034 adaptive HDR active=${sceneTexture27034!=0} fullRatio=$fullHdrRatio")
            val cachedRatio27036=ratioGrid27036?.takeIf { sceneTexture27034!=0 }
            val encodedCached27036=if(cachedRatio27036!=null) {
                try {
                    renderRatioGrid27036(target,cachedRatio27036,3,config.minGainRatio,fullHdrRatio)
                    true
                } catch(failure:Exception) {
                    PLog.w(TAG,"27036 cached gain encoding unavailable: ${failure.message}")
                    false
                }
            } else false
            if(!encodedCached27036) renderRawLumaResidualPass(
                target = target,
                lutLuminanceGainTexture = lutLuminanceGainTexture,
                sdrTexture = sdrTexture,
                hdrTexture = hdrTexture,
                correctedPhotoBase = preTone != null,
                minGainRatio = config.minGainRatio,
                maxGainRatio = fullHdrRatio,
                strength = strength,
                sceneTexture27034 = sceneTexture27034,
                sceneExposure27035 = sceneExposure27035 ?: 1f,
                hdrShoulder27042 = hdrShoulder27042,
            )
            Iris27024StageDump.current()?.let { dump ->
                dump.text("replay_gain_contract27037","width=$width height=$height cached=${if(encodedCached27036)1 else 0} minRatio=${config.minGainRatio} maxRatio=$fullHdrRatio strength=$strength sceneExposure=${sceneExposure27035 ?: 1f} hdrShoulder27042=${hdrShoulder27042?.joinToString(",") ?: "off"}",finalReplay=true)
                if(encodedCached27036 && cachedRatio27036!=null){
                    dump.replayFinalGainPatches27037("gain_ratio",cachedRatio27036.textureId,width,height,GLES30.GL_FLOAT,16)
                    dump.gainFootprint27074(sdrBase.width,sdrBase.height,width,height)
                    dump.replayFinalGainPatches27037("gain_output",target.textureId,width,height,GLES30.GL_UNSIGNED_BYTE,4)
                }
            }
            val gainmapBitmap = readAlphaBitmap(width, height) ?: return null
            val gainmap = Gainmap(gainmapBitmap).apply {
                setRatioMin(config.minGainRatio, config.minGainRatio, config.minGainRatio)
                setRatioMax(fullHdrRatio, fullHdrRatio, fullHdrRatio)
                setGamma(1.0f, 1.0f, 1.0f)
                setEpsilonSdr(EPSILON, EPSILON, EPSILON)
                setEpsilonHdr(EPSILON, EPSILON, EPSILON)
                setMinDisplayRatioForHdrTransition(config.minDisplayRatioForHdrTransition)
                setDisplayRatioForFullHdr(fullHdrRatio)
            }
            return GainmapResult(gainmap, source.sourceKind, source.confidence)
        } finally {
            GLES30.glDeleteTextures(1, intArrayOf(lutLuminanceGainTexture), 0)
            GLES30.glDeleteTextures(1, intArrayOf(sdrTexture), 0)
            GLES30.glDeleteTextures(1, intArrayOf(hdrTexture), 0)
            target.release()
            ratioGrid27036?.release()
            if(sceneTexture27034!=0)GLES30.glDeleteTextures(1,intArrayOf(sceneTexture27034),0)
            lutLuminanceGainUpload.recycleIfTemporary()
            sdrUpload.recycleIfTemporary()
            hdrUpload.recycleIfTemporary()
        }
    }

    // Same full-grid maximum as the inherited CPU scan, without a sparse estimate.
    // Render and read in framebuffer coordinates so orientation is unchanged.
    private fun reduceGainCapacity27036(grid:RenderTarget,floor:Float):Float {
        var current=grid
        try {
            while(current.width>1 || current.height>1) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
                val next=createRenderTarget(downsampleDimension(current.width,4),downsampleDimension(current.height,4),float27032=true)
                try { renderRatioGrid27036(next,current,2,1f,128f) }
                catch(failure:Throwable) { next.release();throw failure }
                if(current!==grid)current.release()
                current=next
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,current.framebufferId)
            val pixel=ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0,0,1,1,GLES30.GL_RGBA,GLES30.GL_FLOAT,pixel)
            checkGlError("27036 reduced gain maximum")
            val peak=pixel.getFloat(0)
            check(peak.isFinite() && peak in 1f..128f)
            return maxOf(floor,peak)
        } finally { if(current!==grid)current.release() }
    }

    private fun renderRatioGrid27036(target:RenderTarget,source:RenderTarget,mode:Int,minRatio:Float,maxRatio:Float) {
        GLES30.glUseProgram(rawLumaResidualProgram)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,target.framebufferId)
        check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE)
        GLES30.glViewport(0,0,target.width,target.height)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,source.textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uRatioGrid27036"),4)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uMeasure27034"),mode)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uMinGainRatio"),minRatio)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uMaxGainRatio"),maxRatio)
        try { drawQuad(rawLumaResidualProgram);checkGlError("27036 cached gain grid mode=$mode") }
        finally { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0) }
    }

    // Scan the actual encoded grid, not a sparse percentile or unrelated sensor maximum.
    // Bound to 7 EV; the matching shader never emits higher values.
    private fun measureGainCapacity27034(width:Int,height:Int,floor:Float):Float {
        val data=LargeDirectBuffer.allocate(width.toLong()*height*16L,"27034 adaptive gainmap readback")
            ?: error("27034 adaptive gainmap readback unavailable")
        try {
            data.order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0,0,width,height,GLES30.GL_RGBA,GLES30.GL_FLOAT,data)
            checkGlError("27034 gain measurement")
            data.position(0);val values=data.asFloatBuffer()
            var peak=floor
            for(i in 0 until width*height){
                val ratio=values.get(i*4)
                check(ratio.isFinite() && ratio in 1f..128f)
                peak=maxOf(peak,ratio)
            }
            return peak
        } finally { LargeDirectBuffer.free(data) }
    }

    private fun renderRawLumaResidualPass(
        target: RenderTarget,
        lutLuminanceGainTexture: Int,
        sdrTexture: Int,
        hdrTexture: Int,
        correctedPhotoBase: Boolean,
        minGainRatio: Float,
        maxGainRatio: Float,
        strength: Float,
        sceneTexture27034: Int = 0,
        measure27034: Boolean = false,
        sceneExposure27035: Float = 1f,
        hdrShoulder27042: FloatArray? = null,
        probe27049: Boolean = false,
    ) {
        GLES30.glUseProgram(rawLumaResidualProgram)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebufferId)
        GLES30.glViewport(0, 0, target.width, target.height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, lutLuminanceGainTexture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uLutLuminanceGainTexture"), 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sdrTexture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uSdrTexture"), 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, hdrTexture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uHdrTexture"), 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,if(sceneTexture27034!=0)sceneTexture27034 else hdrTexture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uScene27034"),3)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uAdaptive27034"),if(sceneTexture27034!=0)1 else 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uMapSize27034"),target.width.toFloat(),target.height.toFloat())
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uMeasure27034"),if(probe27049)4 else if(measure27034)1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uRecordFootprint27074"),if(measure27034 && !probe27049 && Iris27024StageDump.current()!=null)1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uRatioGrid27036"),2)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uSceneExposure27035"),sceneExposure27035)
        GLES30.glUniform4fv(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uHdrShoulder27042"),1,hdrShoulder27042 ?: FloatArray(4),0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uRetune27001"), if (correctedPhotoBase) 1 else 0)
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(rawLumaResidualProgram, "uMinGainRatio"),
            minGainRatio,
        )
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(rawLumaResidualProgram, "uMaxGainRatio"),
            maxGainRatio,
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uOffset"), EPSILON)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(rawLumaResidualProgram, "uStrength"), strength)
        drawQuad(rawLumaResidualProgram)
        checkGlError("renderRawLumaResidualPass")
    }

    private fun downsampleDimension(value: Int, downsample: Int): Int {
        val safeDownsample = downsample.coerceAtLeast(1)
        return ((value + safeDownsample - 1) / safeDownsample).coerceAtLeast(1)
    }

    private fun readAlphaBitmap(width: Int, height: Int): Bitmap? {
        val rgba = LargeDirectBuffer.allocate(width.toLong() * height.toLong() * 4L, "gainmap alpha readback")
            ?: return null
        try {
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, rgba)
            checkGlError("readAlphaBitmap")
            rgba.position(0)

            val alpha = ByteArray(width * height)
            for (y in 0 until height) {
                val srcRow = height - 1 - y
                val srcOffset = srcRow * width * 4
                val dstOffset = y * width
                for (x in 0 until width) {
                    alpha[dstOffset + x] = rgba.get(srcOffset + x * 4)
                }
            }
            return Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).also {
                it.copyPixelsFromBuffer(ByteBuffer.wrap(alpha))
            }
        } finally {
            LargeDirectBuffer.free(rgba)
        }
    }

    private fun uploadBitmapTexture(bitmap: Bitmap): Int {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        try {
            if (bitmap.config == Bitmap.Config.RGBA_F16) {
                uploadHalfFloatBitmap(bitmap)
            } else {
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            }
            checkGlError("uploadBitmapTexture")
            return textures[0]
        } catch (failure: Throwable) {
            GLES30.glDeleteTextures(1, textures, 0)
            throw failure
        }
    }

    private fun uploadHalfFloatBitmap(bitmap: Bitmap) {
        val byteCount = bitmap.byteCount.toLong()
        val buffer = LargeDirectBuffer.allocate(byteCount, "gainmap RGBA_F16 upload")
            ?: throw OutOfMemoryError("Failed to allocate ${byteCount}B for RGBA_F16 upload")
        val unpack = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_UNPACK_ROW_LENGTH, unpack, 0)
        try {
            require(bitmap.rowBytes % 8 == 0 && bitmap.rowBytes / 8 >= bitmap.width)
            bitmap.copyPixelsToBuffer(buffer)
            buffer.position(0)
            // F16 Bitmap rows may include padding; preserve native row geometry.
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ROW_LENGTH, bitmap.rowBytes / 8)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA16F,
                bitmap.width,
                bitmap.height,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_HALF_FLOAT,
                buffer
            )
        } finally {
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ROW_LENGTH, unpack[0])
            LargeDirectBuffer.free(buffer)
        }
    }

    private fun prepareUploadBitmap(bitmap: Bitmap): UploadBitmap {
        if (!bitmap.isRecycled && (bitmap.config == Bitmap.Config.ARGB_8888 || bitmap.config == Bitmap.Config.RGBA_F16)) {
            return UploadBitmap(bitmap, isTemporary = false)
        }
        bitmap.copy(Bitmap.Config.ARGB_8888, false)?.let {
            return UploadBitmap(it, isTemporary = true)
        }

        val converted = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(converted).drawBitmap(bitmap, 0f, 0f, null)
        return UploadBitmap(converted, isTemporary = true)
    }

    private fun createRenderTarget(width: Int, height: Int, float27032: Boolean = false): RenderTarget {
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            if(float27032) GLES30.GL_RGBA32F else GLES30.GL_RGBA8,
            width,
            height,
            0,
            GLES30.GL_RGBA,
            if(float27032) GLES30.GL_FLOAT else GLES30.GL_UNSIGNED_BYTE,
            null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val framebuffers = IntArray(1)
        GLES30.glGenFramebuffers(1, framebuffers, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffers[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            textures[0],
            0
        )
        checkGlError("createRenderTarget")
        return RenderTarget(width, height, textures[0], framebuffers[0])
    }

    private fun ensureInitialized(): Boolean {
        if (isInitialized) return true
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false
        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)) return false
        val eglConfig = configs[0] ?: return false
        eglContext = EGL14.eglCreateContext(
            eglDisplay,
            eglConfig,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
            0
        )
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false
        eglSurface = EGL14.eglCreatePbufferSurface(
            eglDisplay,
            eglConfig,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
            0
        )
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false

        initBuffers()
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        rawLumaResidualProgram = linkProgram(
            vertexShader,
            RAW_LUMA_RESIDUAL_FRAGMENT_SHADER,
            "rawLumaResidual",
        )
        GLES30.glDeleteShader(vertexShader)
        isInitialized = rawLumaResidualProgram != 0
        return isInitialized
    }

    private fun initBuffers() {
        vertexBuffer = ByteBuffer.allocateDirect(VERTICES.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(VERTICES)
            position(0)
        }
        texCoordBuffer = ByteBuffer.allocateDirect(TEX_COORDS.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(TEX_COORDS)
            position(0)
        }
        indexBuffer = ByteBuffer.allocateDirect(DRAW_ORDER.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(DRAW_ORDER)
            position(0)
        }
    }

    private fun drawQuad(program: Int) {
        val positionHandle = GLES30.glGetAttribLocation(program, "aPosition")
        val texCoordHandle = GLES30.glGetAttribLocation(program, "aTexCoord")
        vertexBuffer?.let {
            it.position(0)
            GLES30.glEnableVertexAttribArray(positionHandle)
            GLES30.glVertexAttribPointer(positionHandle, 2, GLES30.GL_FLOAT, false, 0, it)
        }
        texCoordBuffer?.let {
            it.position(0)
            GLES30.glEnableVertexAttribArray(texCoordHandle)
            GLES30.glVertexAttribPointer(texCoordHandle, 2, GLES30.GL_FLOAT, false, 0, it)
        }
        indexBuffer?.let {
            it.position(0)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, DRAW_ORDER.size, GLES30.GL_UNSIGNED_SHORT, it)
        }
        if (positionHandle >= 0) GLES30.glDisableVertexAttribArray(positionHandle)
        if (texCoordHandle >= 0) GLES30.glDisableVertexAttribArray(texCoordHandle)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            PLog.e(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun linkProgram(vertexShader: Int, fragmentSource: String, name: String): Int {
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (vertexShader == 0 || fragmentShader == 0) return 0
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(fragmentShader)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            PLog.e(TAG, "$name link failed: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun checkGlError(label: String) {
        val error = GLES30.glGetError()
        if (error != GLES30.GL_NO_ERROR) {
            throw IllegalStateException("$label GL error: 0x${Integer.toHexString(error)}")
        }
    }

    private data class Config(
        val minGainRatio: Float,
        val maxGainRatio: Float,
        val minDisplayRatioForHdrTransition: Float = 1.0f,
        val downsample: Int,
    )

    private data class RenderTarget(
        val width: Int,
        val height: Int,
        val textureId: Int,
        val framebufferId: Int,
    ) {
        fun release() {
            GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
            GLES30.glDeleteFramebuffers(1, intArrayOf(framebufferId), 0)
        }
    }

    private data class UploadBitmap(
        val bitmap: Bitmap,
        val isTemporary: Boolean,
    ) {
        fun recycleIfTemporary() {
            if (isTemporary && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    companion object {
        private const val TAG = "GpuReferenceGainmapProducer"
        private const val RAW_DOWNSAMPLE = RawGainmapMath.DOWNSAMPLE
        private const val RAW_MIN_GAIN_RATIO = RawGainmapMath.MIN_GAIN_RATIO
        private const val RAW_MAX_GAIN_RATIO = RawGainmapMath.MAX_GAIN_RATIO
        private const val EPSILON = RawGainmapMath.OFFSET
        private val RAW_CONFIG = Config(
            minGainRatio = RAW_MIN_GAIN_RATIO,
            maxGainRatio = RAW_MAX_GAIN_RATIO,
            downsample = RAW_DOWNSAMPLE,
        )
        private val VERTICES = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        private val TEX_COORDS = floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f)
        private val DRAW_ORDER = shortArrayOf(0, 1, 2, 1, 3, 2)

        private val VERTEX_SHADER = """
            #version 300 es
            in vec2 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vTexCoord = aTexCoord;
            }
        """.trimIndent()

        private val PHOTO_TONE_27003_FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;
            precision highp int;
            precision highp sampler2D;
            in vec2 vTexCoord;
            out vec4 fragColor;
            uniform sampler2D uPhoto;
            const float uStrength27053=1.0;
            const float uJoin27053=0.28;
            uniform float uNaturalStrength27012;
            uniform int uMeasure27013;
            uniform int uAdaptive27013;
            uniform float uHdrBalance27016;
            uniform vec4 uBase27013[64];
            uniform vec4 uTarget27013[64];
            uniform vec4 uLegacyTone[64];
            uniform float uSaturation27005;
            const float X[15] = float[15](0.0,0.025,0.05,0.10,0.15,0.20,0.30,0.40,0.50,0.60,0.70,0.80,0.90,0.95,1.0);
            const float Y[15] = float[15](0.0,0.03529411926865578,0.06765545904636383,0.1349755823612213,0.19531956315040588,0.25849008560180664,0.37837374210357666,0.49663978815078735,0.6053968667984009,0.701880156993866,0.7922705411911011,0.8754631876945496,0.9493629336357117,0.9764705300331116,1.0);
            const float S[15] = float[15](1.4704203605651858,1.3505665345056095,1.3170384396570447,1.272828962078989,1.234498198426148,1.2338722104732869,1.1906935753766288,1.133124186233352,1.022531857559813,0.9333750939208901,0.8664228582110888,0.7827133249556245,0.6149538074979168,0.5038422808450691,0.4348081350326527);
            float decodeTone(float x) {
                return x <= 0.04045 ? x / 12.92 : pow((x + 0.055) / 1.055, 2.4);
            }
            float encodeTone(float x) {
                return x <= 0.0031308 ? 12.92*x : 1.055*pow(x, 1.0/2.4)-0.055;
            }
            float desiredTone(float luma) {
                float q = clamp(encodeTone(luma),0.0,1.0);
                int seg=0;
                for (int i=1;i<14;i++) { if(q>X[i]) seg=i; }
                float h=X[seg+1]-X[seg];
                float t=(q-X[seg])/h;
                float t2=t*t;
                float t3=t2*t;
                float y=(2.0*t3-3.0*t2+1.0)*Y[seg]+(t3-2.0*t2+t)*h*S[seg]+(-2.0*t3+3.0*t2)*Y[seg+1]+(t3-t2)*h*S[seg+1];
                return decodeTone(clamp(y,0.0,1.0));
            }
            float legacyCode(int code) { return uLegacyTone[code/4][code%4]; }
            float continuousTone27011(float value) {
                float pos=clamp(value,0.0,1.0)*255.0;
                int lo=int(floor(pos));
                return mix(legacyCode(lo),legacyCode(min(lo+1,255)),fract(pos));
            }
            vec3 decodeRgb27011(vec3 v) {
                return vec3(decodeTone(v.r),decodeTone(v.g),decodeTone(v.b));
            }
            // 27005: one common reference rendering, distinct from the user slider.
            // Gentle endpoint-preserving contrast contraction and luma-preserving chroma.
            // Limit chroma to the actual RGB gamut; never clip channels independently.
            vec3 limitChroma27005(float lum, vec3 delta, float amount) {
                float scale=amount;
                for(int i=0;i<3;i++) {
                    if(delta[i]>0.0) scale=min(scale,(1.0-lum)/delta[i]);
                    if(delta[i]<0.0) scale=min(scale,-lum/delta[i]);
                }
                return clamp(vec3(lum)+max(scale,0.0)*delta,0.0,1.0);
            }
            vec3 softChroma27010(float lum, vec3 delta, float knee) {
                float extent = max(max(delta.r,max(delta.g,delta.b))/max(1.0-lum,1e-6),
                    -min(delta.r,min(delta.g,delta.b))/max(lum,1e-6));
                if (extent > knee) {
                    float span = 1.0-knee;
                    float d = extent-knee;
                    delta *= (knee+span*d/(span+d))/extent;
                }
                return vec3(lum)+delta;
            }
            vec3 referenceRender27005(vec3 rgb) {
                const vec3 w=vec3(0.2126,0.7152,0.0722);
                float spread=max(rgb.r,max(rgb.g,rgb.b))-min(rgb.r,min(rgb.g,rgb.b));
                // Only strongly chromatic orange gets a small yellowward reference correction.
                // Red, neutral, skin-like low-chroma and already yellow colors stay protected.
                vec3 encoded=vec3(encodeTone(rgb.r),encodeTone(rgb.g),encodeTone(rgb.b));
                float warmSpan=max(encoded.r-encoded.b,0.0);
                float warmHue=(encoded.g-encoded.b)/max(warmSpan,1e-6);
                float warmWeight=smoothstep(0.18,0.40,warmHue)*(1.0-smoothstep(0.72,0.93,warmHue))*smoothstep(0.45,0.78,spread);
                encoded.g=min(1.0,encoded.g+0.055*warmSpan*warmWeight);
                rgb.g=decodeTone(encoded.g);
                float lum=dot(rgb,w);
                // Tiny additional warm hue rotation only under strong chroma pressure.
                // Preserve luminance of the established tone; avoid adding highlight exposure.
                float pressure=smoothstep(0.60,0.94,max(encoded.r,max(encoded.g,encoded.b)))
                    * smoothstep(0.55,0.90,warmSpan/max(encoded.r,1e-6));
                float addedGreen=decodeTone(min(1.0,encoded.g+0.025*warmSpan*warmWeight*pressure))-rgb.g;
                rgb += vec3(0.0,addedGreen,0.0)-vec3(w.g*addedGreen);
                float q=encodeTone(lum);
                float target=decodeTone(clamp(q+0.05*q*(1.0-q)*(0.5-q),0.0,1.0));
                vec3 delta=rgb-vec3(lum);
                // Preserve moderate colors; compress only the high-pressure boundary.
                // 0.86 upper-gamut knee is calibrated against supplied SDR foliage pairs;
                // low-luminance colors retain a wider safe region.
                // Restore only the shadow chroma discarded by the legacy reference.
                // The user saturation control and the existing gamut limiter still own the output.
                float shadowColor27014=uMeasure27013==1 ? 0.0 : 1.0-smoothstep(0.06,0.30,target);
                float referenceChroma=1.0-0.09*smoothstep(0.003,0.04,spread)*(1.0-smoothstep(0.15,0.75,spread));
                if(shadowColor27014>0.0) referenceChroma=mix(referenceChroma,1.0,shadowColor27014);
                float knee=mix(0.985,0.86,smoothstep(0.06,0.30,target));
                vec3 natural=softChroma27010(target,delta*referenceChroma,knee);
                // The slider remains independent. Zero is neutral and high values approach
                // the gamut continuously instead of hitting a hard plateau at the boundary.
                return softChroma27010(target,(natural-vec3(target))*uSaturation27005,0.985);
            }
            // Reference-calibrated encoded-luminance shoulder, applied in linear RGB
            // before the only byte quantization. One common positive scale preserves
            // hue and linear channel ratios. No spatial mask, noise filter, or black offset.
            vec3 naturalTone27012(vec3 rgb, bool neutralInput) {
                if (uNaturalStrength27012 <= 0.0) return rgb;
                float lum=dot(rgb,vec3(0.2126,0.7152,0.0722));
                float q=encodeTone(lum);
                // Do not alter the existing deepest shadow toe, including saturated
                // colors whose maximum channel can exceed the luminance.
                if (q <= 0.045 || q >= 0.94) return rgb;
                float onset=smoothstep(0.045,0.20,q);
                float shadowWeight=1.0-smoothstep(0.23,0.62,q);
                float midWeight=1.0-smoothstep(0.46,0.94,q);
                float target=q*(1.0-uNaturalStrength27012*onset*(0.19*shadowWeight+0.12*midWeight));
                float targetLinear=decodeTone(target);
                if (neutralInput) return vec3(targetLinear);
                return rgb*(targetLinear/lum);
            }
            // The combined final target is defined in the original encoded source
            // luminance domain. Preserve the reference chroma and its relative
            // luma calibration instead of running another contrast curve over it.
            float baseCode27013(int code) { return uBase27013[code/4][code%4]; }
            float targetCode27013(int code) { return uTarget27013[code/4][code%4]; }
            vec3 unifiedTone27013(vec3 rgb,float sourceLuma,bool neutralInput) {
                if(uAdaptive27013==0) return rgb;
                const vec3 w=vec3(0.2126,0.7152,0.0722);
                float lum=dot(rgb,w);
                float q=encodeTone(lum);
                if(q<=0.045 || q>=0.94) return rgb;
                float pos=clamp(encodeTone(sourceLuma),0.0,1.0)*255.0;
                int lo=int(floor(pos)); int hi=min(lo+1,255); float t=fract(pos);
                float baseY=decodeTone(mix(baseCode27013(lo),baseCode27013(hi),t));
                float targetY=decodeTone(mix(targetCode27013(lo),targetCode27013(hi),t));
                if(baseY<=0.0) return rgb;
                if(neutralInput) return vec3(clamp(lum*(targetY/baseY),0.0,1.0));
                // Continuous guard where the existing chromatic reference's luma
                // differs from the neutral reference. Keep the weak toe and top
                // shoulder, and keep RGB ratios except where gamut requires a limit.
                float gate=smoothstep(0.045,0.075,q)*(1.0-smoothstep(0.90,0.94,q));
                float scale=mix(1.0,targetY/baseY,gate);
                float outY=min(lum*scale,1.0);
                vec3 delta=(rgb-vec3(lum))*scale;
                return limitChroma27005(outY,delta,1.0);
            }
            // 27017: separate midtone exposure from white and color. No scene gate
            // for highlight endpoint or high-chroma protection; no spatial mask.
            vec3 balanceHdr27016(vec3 rgb, out vec3 yellowCandidate27033) {
                yellowCandidate27033=rgb;
                const vec3 w=vec3(0.2126,0.7152,0.0722);
                float lum=dot(rgb,w);
                if (lum<=0.0) return rgb;
                float q=encodeTone(lum);
                float lift=0.050*smoothstep(0.10,0.30,q)*(1.0-smoothstep(0.42,0.78,q));
                float target=decodeTone(clamp(q+uHdrBalance27016*lift,0.0,1.0));
                vec3 encoded=vec3(encodeTone(rgb.r),encodeTone(rgb.g),encodeTone(rgb.b));
                float warmSpan=max(encoded.r-encoded.b,0.0);
                float warmHue=(encoded.g-encoded.b)/max(warmSpan,1e-6);
                float warm=smoothstep(0.10,0.30,warmHue)*(1.0-smoothstep(0.94,1.10,warmHue));
                float chroma=smoothstep(0.18,0.55,warmSpan)*smoothstep(0.12,0.35,q);
                float restraint=1.0-0.18*warm*chroma;
                // Only near-neutral, high-luma signals approach display white.
                // Retain true colored lights until their luminance reaches white.
                float whiteFade=smoothstep(0.90,1.0,q);
                vec3 delta=(rgb-vec3(lum))*(target/lum);
                vec3 legacy=limitChroma27005(target,delta,restraint*(1.0-whiteFade));
                yellowCandidate27033=legacy;
                // Restore only existing chroma suppression in the orange-shifted yellow
                // sector. No extra hue rotation, luma/tone change, or cool-color change.
                // Fade out before orange, green, neutral, shadow and highlight endpoints.
                float yellowRestore27033=smoothstep(.55,.73,warmHue)*(1.0-smoothstep(.93,1.0,warmHue))
                    *smoothstep(.20,.40,warmSpan)*smoothstep(.25,.40,q)*(1.0-smoothstep(.78,.90,q));
                if(yellowRestore27033>0.0){
                    float restored=mix(restraint,1.0,yellowRestore27033);
                    yellowCandidate27033=limitChroma27005(target,delta,restored*(1.0-whiteFade));
                }
                return legacy;
            }
            // 27034: preserve measured incoming warm chromaticity through the final
            // per-channel tone transform. Solve in encoded RGB at the existing
            // linear output luminance; use only the in-gamut portion of that ray.
            // Default saturation only; no change to the user-controlled look.
            vec3 preserveWarm27034(vec3 old, vec3 source) {
                const vec3 w=vec3(.2126,.7152,.0722);
                if(abs(uSaturation27005-1.0)>0.0001) return old;
                float peak=max(source.r,max(source.g,source.b));
                float span=peak-min(source.r,min(source.g,source.b));
                if(peak<=0.0 || span<=0.0 || source.b>min(source.r,source.g)) return old;
                float hue=source.r>=source.g?(source.g-source.b)/span:2.0-(source.r-source.b)/span;
                float sat=span/peak;
                float y=dot(old,w);
                float q=encodeTone(y);
                float gate=smoothstep(.22,.42,hue)*(1.0-smoothstep(1.02,1.16,hue))
                    *smoothstep(.48,.78,sat)*smoothstep(.12,.25,q)
                    *(1.0-smoothstep(.76,.91,q));
                // Preserve the actual warm hue ray through the gamut shoulder;
                // no arbitrary desaturation of true orange or yellow midtones.
                // The ray-to-white solution below holds final luminance fixed.
                float warmShoulder=smoothstep(.10,.22,hue)*(1.0-smoothstep(1.02,1.16,hue))
                    *smoothstep(.18,.50,sat)*smoothstep(.76,.88,q);
                gate=max(gate,warmShoulder);
                if(gate<=0.0) return old;
                vec3 shape=source/peak;
                float maxY=dot(decodeRgb27011(shape),w);
                float lo=0.0,hi=1.0;
                vec3 ray;
                if(y<=maxY) {
                    for(int i=0;i<12;i++) {
                        float m=(lo+hi)*.5;
                        if(dot(decodeRgb27011(shape*m),w)<y) lo=m; else hi=m;
                    }
                    ray=decodeRgb27011(shape*(lo+hi)*.5);
                } else {
                    // At the gamut boundary, retain hue while allowing only the
                    // minimum necessary saturation loss toward display white.
                    for(int i=0;i<12;i++) {
                        float m=(lo+hi)*.5;
                        if(dot(decodeRgb27011(mix(shape,vec3(1),m)),w)<y) lo=m; else hi=m;
                    }
                    ray=decodeRgb27011(mix(shape,vec3(1),(lo+hi)*.5));
                }
                // Remove numerical solve error without changing hue materially.
                ray=limitChroma27005(y,(ray-vec3(dot(ray,w))),1.0);
                return mix(old,ray,gate);
            }
            uniform sampler2D uCaptureScene27032;
            uniform int uCaptureHighlight27032;
            uniform int uCaptureProbe27032;
            uniform vec4 uCaptureX27032;
            uniform vec4 uCaptureY27032;
            uniform vec4 uCaptureSlope27032;
            uniform int uSceneShoulder27042;
            float captureSegment27032(float x,float a,float b,float ya,float yb,float ma,float mb) {
                float h=b-a;float t=clamp((x-a)/h,0.0,1.0);float t2=t*t;float t3=t2*t;
                return (2.0*t3-3.0*t2+1.0)*ya+(t3-2.0*t2+t)*h*ma+(-2.0*t3+3.0*t2)*yb+(t3-t2)*h*mb;
            }
            float captureCurve27032(float x){
                vec4 a=uCaptureX27032,b=uCaptureY27032,m=uCaptureSlope27032;
                if(uSceneShoulder27042!=0 && x<a.z){
                    float z=log(max(x,1e-12)),z0=log(a.x),z1=log(a.y),z2=log(a.z);
                    float s0=(b.y-b.x)/(z1-z0),s1=(b.z-b.y)/(z2-z1);
                    float m1=2.0*s0*s1/max(s0+s1,1e-6),m2=min(m.z*a.z,3.0*s1);
                    if(z<=z0)return max(0.0,b.x+(z-z0)*s0);
                    if(z<=z1)return captureSegment27032(z,z0,z1,b.x,b.y,s0,m1);
                    return captureSegment27032(z,z1,z2,b.y,b.z,m1,m2);
                }
                if(x<=a.x)return b.x;
                if(x<=a.y)return captureSegment27032(x,a.x,a.y,b.x,b.y,m.x,m.y);
                if(x<=a.z)return captureSegment27032(x,a.y,a.z,b.y,b.z,m.y,m.z);
                if(x<=a.w)return captureSegment27032(x,a.z,a.w,b.z,b.w,m.z,m.w);
                // Value/slope-continuous asymptote above the measured bright tail.
                float rest=1.0-b.w;
                return 1.0-rest/(1.0+max(x-a.w,0.0)*m.w/max(rest,1e-6));
            }
            vec3 captureFinish27032(vec3 old,vec3 scene){
                const vec3 w=vec3(.2126,.7152,.0722);
                if(any(isnan(scene))||any(isinf(scene))) return old;
                float x=max(dot(scene,w),0.0),y=dot(old,w);
                if(x<=0.0)return old;
                float o=encodeTone(y),sharedY=captureCurve27032(x);
                float a=smoothstep(uCaptureX27032.x,uCaptureX27032.y,x),d=o-sharedY;
                float lumaJoin27043=uSceneShoulder27042!=0?smoothstep(log(uCaptureX27032.x*.70),log(uCaptureX27032.y),log(x)):a;
                const float width=.012;
                if(lumaJoin27043==0.0 && (uSceneShoulder27042!=0 || d<=-width))return old;
                float v=clamp((d+width)/(2.0*width),0.0,1.0);
                float limited=d<=-width?o:(d>=width?sharedY:o-width*v*v);
                float target=uSceneShoulder27042!=0?mix(o,sharedY,lumaJoin27043):mix(limited,sharedY,a),yp=decodeTone(target);
                vec3 oldDelta=(old-vec3(y))*(yp/max(y,1e-9));
                vec3 newDelta=(scene-vec3(x))*(yp/max(x,1e-9))*uSaturation27005;
                vec3 delta=mix(oldDelta,newDelta,a)*(1.0-smoothstep(.96,1.0,target));
                return softChroma27010(yp,delta,.97);
            }
            uniform highp sampler2D uGuide;
            uniform int uMode27078;
            uniform vec4 uCurve27078[10];
            uniform float uLight27078;
            float irisTone(float v) {
                const float nodes[11]=float[11](0.,12.,30.,55.,85.,125.,165.,195.,222.,240.,255.);
                for(int n=0;n<10;n++) {
                    if(v<=nodes[n+1]) {
                        float d=v-nodes[n];
                        vec4 k=uCurve27078[n];
                        return ((k.x*d+k.y)*d+k.z)*d+k.w;
                    }
                }
                return 255.;
            }
            void main() {
                if(uMode27078==1) {
                    fragColor=texelFetch(uGuide,ivec2(gl_FragCoord.xy)*16+ivec2(8),0);
                    return;
                }
                ivec2 size=textureSize(uPhoto,0);
                // Bitmap upload row zero and readback row zero are both native top row.
                ivec2 p=clamp(ivec2(vec2(vTexCoord.x,1.0-vTexCoord.y)*vec2(size)),ivec2(0),size-ivec2(1));
                if(uCaptureProbe27032==2){
                    const int grid27037=256;
                    ivec2 cell27037=clamp(ivec2(gl_FragCoord.xy),ivec2(0),ivec2(grid27037-1));
                    ivec2 first27037=(cell27037*size)/grid27037;
                    ivec2 end27037=min(size,((cell27037+1)*size)/grid27037);
                    ivec2 best27037=ivec2(-1);int distance27037=2147483647;
                    for(int j=first27037.y;j<end27037.y;j++)for(int i=first27037.x;i<end27037.x;i++){
                        ivec2 q=ivec2(i,j);
                        vec4 witness=texelFetch(uCaptureScene27032,q,0);
                        uint word=packHalf2x16(vec2(witness.a,0.0))&65535u;
                        // Require >= 1/2 measured SHORT recovery, finite observation and
                        // the existing unresolved clip veto. No new acceptance or RGB repair.
                        if((word&61440u)!=8192u||((word>>6)&63u)<32u||(word&63u)>=60u||
                            any(isnan(witness))||any(isinf(witness)))continue;
                        ivec2 delta=q-p;int dist=delta.x*delta.x+delta.y*delta.y;
                        if(dist<distance27037){distance27037=dist;best27037=q;}
                    }
                    if(best27037.x<0){fragColor=vec4(-1.0,0.0,0.0,1.0);return;}
                    p=best27037;
                }
                vec4 src=texelFetch(uPhoto,p,0);
                vec3 encoded=clamp(src.rgb,0.0,1.0);
                vec3 sourceLinear=decodeRgb27011(encoded);
                const vec3 weights=vec3(0.2126,0.7152,0.0722);
                float sourceLuma=dot(sourceLinear,weights);
                if(sourceLuma<=0.0) { fragColor=uCaptureProbe27032!=0?vec4(-1.0,0.0,0.0,1.0):vec4(0.0,0.0,0.0,src.a); return; }
                vec3 mapped=vec3(continuousTone27011(encoded.r),continuousTone27011(encoded.g),continuousTone27011(encoded.b));
                vec3 mappedLinear=decodeRgb27011(mapped);
                // At the toe, apply a shared luminance gain instead of independently rounding
                // weak RGB channels. Preserve their direction; blend back to the established
                // 27010 channel curve in ordinary tones. No noise or spatial mask is generated.
                float toeWeight=1.0-smoothstep(0.025,0.12,max(encoded.r,max(encoded.g,encoded.b)));
                float toeTarget=decodeTone(continuousTone27011(encodeTone(sourceLuma)));
                vec3 linearRgb=mix(mappedLinear,sourceLinear*(toeTarget/sourceLuma),toeWeight);
                float peak=max(linearRgb.r,max(linearRgb.g,linearRgb.b));
                float luma=dot(linearRgb,weights);
                if(peak<=0.0 || luma<=0.0) { fragColor=uCaptureProbe27032!=0?vec4(-1.0,0.0,0.0,1.0):vec4(0.0,0.0,0.0,src.a); return; }
                float gain=max(1.0,min(desiredTone(luma)/luma,1.0/peak));
                vec3 referenceRgb=clamp(referenceRender27005(linearRgb*gain),0.0,1.0);
                bool neutralInput=encoded.r==encoded.g && encoded.g==encoded.b;
                vec3 rgb=uMeasure27013==1 ? naturalTone27012(referenceRgb,neutralInput) :
                    unifiedTone27013(referenceRgb,sourceLuma,neutralInput);
                bool shadowEligible27053=true;
                float whiteEvidence27076=0.0;
                float measuredRecovery27076=0.0;
                vec3 yellowCandidate27033=rgb;
                bool protectCapture27033=false;
                if (uMeasure27013==0) rgb=balanceHdr27016(rgb,yellowCandidate27033);
                if(uMeasure27013==0 && (uCaptureProbe27032!=0 || uCaptureHighlight27032!=0)) {
                    vec4 sceneData=texelFetch(uCaptureScene27032,p,0);
                    vec3 scene=sceneData.rgb;
                    uint evidence27036=packHalf2x16(vec2(sceneData.a,0.0))&65535u;
                    uint sceneTag27038=evidence27036&61440u;
                    bool finiteScene27038=(sceneTag27038==8192u||sceneTag27038==12288u||sceneTag27038==16384u) &&
                        !any(isnan(sceneData))&&!any(isinf(sceneData));
                    bool observed27036=finiteScene27038&&sceneTag27038==8192u;
                    float fallback=float(evidence27036&63u)/63.0;
                    // Keep the identical ordinary SDR finish as the baseline, including
                    // the existing warm correction. A valid NORMAL scene can supply the
                    // highlight curve without SHORT, but must never restyle midtones.
                    vec3 legacy27036=preserveWarm27034(yellowCandidate27033,encoded);
                    float code27036=encodeTone(dot(legacy27036,weights));
                    // Censored lower bounds do not establish a darker highlight.
                    // Use the continuous unrecovered clipping coverage, not its
                    // partial/terminal classification, and only at bright legacy codes.
                    if(finiteScene27038){
                        whiteEvidence27076=fallback*smoothstep(.92,.975,code27036);
                        measuredRecovery27076=float((evidence27036>>6u)&63u)/63.0;
                    }
                    float peak27036=encodeTone(max(legacy27036.r,max(legacy27036.g,legacy27036.b)));
                    if(uCaptureProbe27032!=0) {
                        float sceneY=dot(scene,weights);
                        // The fitter uses valid observations only. Censored samples do
                        // not establish the scene's highlight contrast or range.
                        fragColor=vec4(observed27036?sceneY:(finiteScene27038&&sceneY>0.0?-1.0-sceneY:-1.0),code27036,peak27036,fallback);
                        return;
                    }
                    float highlight27036=max(smoothstep(.76,.90,code27036),
                        smoothstep(.76,.82,code27036)*smoothstep(.95,.985,peak27036));
                    rgb=legacy27036;
                    float sceneJoin27042=smoothstep(uCaptureX27032.x,uCaptureX27032.y,max(dot(scene,weights),0.0));
                    if(uSceneShoulder27042!=0)highlight27036=dot(scene,weights)>uCaptureX27032.x*.70?1.0:0.0;
                    if (uSceneShoulder27042!=0 && finiteScene27038) {
                        float x=dot(scene,weights);
                        vec4 X=uCaptureX27032, Y=uCaptureY27032;
                        float rel=x/X.x;
                        float w=smoothstep(.11,.30,rel)*smoothstep(.30,.46,code27036);
                        if(w>0.0){
                            float z=log(rel), span=log(X.z/X.x);
                            float mid=Y.x+.009;
                            float sec=(Y.z-mid)/span;
                            float slope=min(.185,1.18*sec);
                            float target=z<=0.0?mid*exp(z*slope/mid):
                                (z<span?captureSegment27032(z,0.,span,mid,Y.z,slope,min(2.*sec,uCaptureSlope27032.z*X.z)):captureCurve27032(x));
                            float lum=decodeTone(target);
                            vec3 c=scene/x-vec3(1.);
                            float blue=max(c.b,0.);
                            float amount=blue*blue/(.20+blue*blue);
                            vec3 chroma=c*uSaturation27005*1.40;
                            chroma+=vec3(.072,-.071,.51)*blue*amount*uSaturation27005;
                            chroma-=vec3(dot(chroma,weights));
                            // Reduce weak color casts close to clipped white. Keep saturated colors.
                            float energy=dot(c,c);
                            float fragile=.11/(.11+energy);
                            chroma*=1.-smoothstep(.68,.99,target)*(.18+.76*fragile)*smoothstep(-.14,.14,c.r-c.g);
                            float hi=max(max(chroma.r,chroma.g),chroma.b)*lum/max(1.0-lum,1e-6);
                            float lo=-min(min(chroma.r,chroma.g),chroma.b);
                            float roll=pow(1.+pow(max(hi,0.),4.)+pow(max(lo,0.),4.),-.25);
                            vec3 display=lum*(vec3(1.)+chroma*roll);
                            rgb=mix(legacy27036,display,w);
                            shadowEligible27053=true;
                        }
                    } else if(finiteScene27038 && highlight27036>0.0) {
                        shadowEligible27053=false;
                        vec3 rendered27036=captureFinish27032(legacy27036,scene);
                        // A single observed-scene luminance shoulder. Clipping risk
                        // retains conservative chroma at the SAME rendered luminance;
                        // it cannot blend the SDR brightness back toward legacy white.
                        float oldY27036=dot(legacy27036,weights),newY27036=dot(rendered27036,weights);
                        vec3 oldDelta27036=(legacy27036-vec3(oldY27036))*(newY27036/max(oldY27036,1e-9));
                        // Approach neutral display white continuously; preserve the
                        // established warm-color direction when the scene is censored.
                        oldDelta27036*=1.0-smoothstep(.96,1.0,encodeTone(newY27036));
                        vec3 conservative27036=softChroma27010(newY27036,oldDelta27036,.97);
                        rgb=mix(legacy27036,mix(rendered27036,conservative27036,fallback*(uSceneShoulder27042!=0?sceneJoin27042:1.0)),highlight27036);
                    }
                    // One scene shoulder; no second confidence/hue-dependent white lift.
                    protectCapture27033=true;
                }
                if(uMeasure27013==0&&!protectCapture27033) {
                    rgb=yellowCandidate27033;
                    rgb=preserveWarm27034(rgb,encoded);
                }
                if (shadowEligible27053 && uMeasure27013==0 && uCaptureProbe27032==0) {
                 float p27053=max(rgb.r,max(rgb.g,rgb.b));
                 float q27053=encodeTone(p27053);
                 if(q27053>0.0 && q27053<uJoin27053){
                   float t=1.0-q27053/uJoin27053;
                   float lifted=q27053*(1.0+uStrength27053*t*t);
                   rgb*=decodeTone(lifted)/p27053;
                   float sourcePeak27053=max(sourceLinear.r,max(sourceLinear.g,sourceLinear.b));
                   float colorTrust27053=smoothstep(0.02,0.07,encodeTone(sourcePeak27053));
                   float colorWeight27053=t*t*colorTrust27053;
                   vec3 sourceDirection27053=sourceLinear*(dot(rgb,weights)/sourceLuma);
                   vec3 colorDelta27053=sourceDirection27053-rgb;
                   float ceiling27053=decodeTone(uJoin27053);
                   for(int c27053=0;c27053<3;c27053++){if(colorDelta27053[c27053]>0.0)colorWeight27053=min(colorWeight27053,max(0.0,(ceiling27053-rgb[c27053])/colorDelta27053[c27053]));}
                   rgb+=colorWeight27053*colorDelta27053;

                 }
                }
                // Single continuous display-white shoulder for observed and censored
                // radiance. Avoid a discontinuity caused by switching clipping tags.
                // Keep the probe and all lower luminances unchanged.
                if(uMeasure27013==0 && uCaptureProbe27032==0) {
                    float whiteCode27076=encodeTone(dot(rgb,weights));
                    rgb=mix(rgb,vec3(1.),max(whiteEvidence27076,(1.0-measuredRecovery27076)*smoothstep(.960,.987,whiteCode27076)));
                }
                fragColor=vec4(encodeTone(rgb.r),encodeTone(rgb.g),encodeTone(rgb.b),src.a);
                if(uMode27078==2 && uMeasure27013==0 && uCaptureProbe27032==0){
                  vec3 v=fragColor.rgb*255.;
                  vec3 l=vec3(.24,.68,.08);
                  float y=dot(v,l);
                  vec3 guide=vec3(0.);
                  float total=0.;
                  if(y<125.) {
                    for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){
                      vec3 q=texture(uGuide,(vec2(p)+.5+vec2(i,j)*2.6)/vec2(size)).rgb*255.;
                      float diff=dot(q,l)-y;
                      float weight=1./(1.+diff*diff*.003+float(i*i+j*j)*.10);
                      guide+=q*weight;
                      total+=weight;
                    }
                    guide/=max(total,.00001);
                  } else guide=v;
                  vec3 key=mix(guide,v,smoothstep(76.,125.,y));
                  float d=key.r-key.b;
                  float h=(key.g-key.b)/max(d,1.);
                  float warm=smoothstep(5.,21.,d)*smoothstep(-.06,.22,h)*(1.-smoothstep(.55,.81,h));
                  float shade=warm*(1.-smoothstep(46.,118.,y));
                  float z=irisTone(y)+shade*(17.*smoothstep(3.,35.,y));
                  float cool=smoothstep(5.,32.,v.b-max(v.r,v.g))*smoothstep(75.,155.,y);
                  float k=pow(max(z,0.)/max(y,.001),.67);
                  k*=1.-.31*cool-.075*warm*smoothstep(62.,128.,y);
                  vec3 diffC=v-vec3(y);
                  vec3 localC=guide-vec3(dot(guide,l));
                  float weak=1.-smoothstep(8.,37.,length(localC-diffC));
                  vec3 delta=mix(diffC,localC,.54*weak*(1.-smoothstep(38.,105.,y)))*k;
                  vec3 tint=vec3(1.,-1.,3.3)*warm*smoothstep(50.,125.,y)*min(1.,d/50.);
                  delta+=tint-vec3(dot(tint,l));
                  float room=min(z/max(.0001,-min(delta.r,min(delta.g,delta.b))),(255.-z)/max(.0001,max(delta.r,max(delta.g,delta.b))));
                  
                  float daylight=uLight27078;
                  float w=mix(1.,.29*smoothstep(19.,88.,y)*(1.-smoothstep(110.,182.,y)),daylight);
                  vec3 applied=clamp((vec3(z)+delta*min(1.,room))/255.,0.,1.);
                  fragColor.rgb=mix(fragColor.rgb,applied,w);
                }
            }
        """.trimIndent()

        /**
         * Transfer the LUT's luminance ratio onto the complete linear-sRGB HDR reference.
         * With sidecar = (SDR_after + offset) / (SDR_before + offset), the encoded gain is
         * (HDR_before + offset) / (SDR_before + offset). LUT rendering changes the playback
         * base. The C-private highlight-only policy then limits the added headroom
         * with continuous knees and a positive, bounded luminance gain.
         */
        private val RAW_LUMA_RESIDUAL_FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;
            precision highp int;
            precision highp sampler2D;
            in vec2 vTexCoord;
            out vec4 fragColor;
            uniform sampler2D uLutLuminanceGainTexture;
            uniform sampler2D uSdrTexture;
            uniform sampler2D uHdrTexture;
            uniform int uRetune27001;
            uniform sampler2D uScene27034;
            uniform int uAdaptive27034;
            uniform vec2 uMapSize27034;
            uniform int uRecordFootprint27074;
            uniform int uMeasure27034;
            uniform highp sampler2D uRatioGrid27036;
            uniform float uSceneExposure27035;
            uniform vec4 uHdrShoulder27042;
            uniform float uMinGainRatio;
            uniform float uMaxGainRatio;
            uniform float uOffset;
            uniform float uStrength;

            float srgbToLinear(float value) {
                float safeValue = max(value, 0.0);
                return safeValue <= 0.04045
                    ? safeValue / 12.92
                    : pow((safeValue + 0.055) / 1.055, 2.4);
            }

            vec3 srgbToLinear(vec3 value) {
                return vec3(
                    srgbToLinear(value.r),
                    srgbToLinear(value.g),
                    srgbToLinear(value.b)
                );
            }

            void main() {
                if(uMeasure27034==4){
                    ivec2 size=textureSize(uScene27034,0);
                    ivec2 at=clamp(ivec2(vTexCoord*vec2(size)),ivec2(0),size-1);
                    vec4 scene=texelFetch(uScene27034,at,0);
                    uint tag=packHalf2x16(vec2(scene.a,0.0))&61440u;
                    float x=tag==8192u&&!any(isnan(scene))&&!any(isinf(scene))
                        ?max(dot(scene.rgb,vec3(0.2126,0.7152,0.0722)),0.0):0.0;
                    fragColor=vec4(x,0.0,0.0,1.0);return;
                }
                if(uMeasure27034==2){
                    ivec2 origin=ivec2(gl_FragCoord.xy)*4;
                    ivec2 size=textureSize(uRatioGrid27036,0);
                    float peak=1.0; bool invalid=false;
                    for(int j=0;j<4;j++)for(int i=0;i<4;i++){
                        ivec2 at=origin+ivec2(i,j);
                        if(any(greaterThanEqual(at,size)))continue;
                        float v=texelFetch(uRatioGrid27036,at,0).r;
                        if(isnan(v)||isinf(v)||v<1.0||v>128.0)invalid=true;
                        else peak=max(peak,v);
                    }
                    fragColor=vec4(vec3(invalid?0.0:peak),1.0);return;
                }
                if(uMeasure27034==3){
                    float ratio=texelFetch(uRatioGrid27036,ivec2(gl_FragCoord.xy),0).r;
                    float normalized=(log2(ratio)-log2(uMinGainRatio))/(log2(uMaxGainRatio)-log2(uMinGainRatio));
                    fragColor=vec4(vec3(clamp(normalized,0.0,1.0)),1.0);return;
                }
                vec3 sdrLinear = srgbToLinear(texture(uSdrTexture, vTexCoord).rgb);
                vec3 hdrLinear = max(texture(uHdrTexture, vTexCoord).rgb, vec3(0.0));
                const vec3 LINEAR_SRGB_LUMA = vec3(0.2126, 0.7152, 0.0722);
                float sdrLuma = max(dot(sdrLinear, LINEAR_SRGB_LUMA), 0.0);
                float hdrLuma = max(dot(hdrLinear, LINEAR_SRGB_LUMA), 0.0);
                float lutLumaGain = max(
                    texture(uLutLuminanceGainTexture, vTexCoord).r,
                    0.0
                );
                float targetHdrLuma = max(
                    (hdrLuma + uOffset) * lutLumaGain - uOffset,
                    0.0
                );
                // Only genuine linear HDR headroom above reference white.
                // Continuous SDR and HDR knees keep shadows/midtones at unity
                // and avoid a hard gain boundary across gradual illumination.
                float excess = max(targetHdrLuma - 1.0, 0.0);
                float highlightWeight = smoothstep(0.40, 0.80, sdrLuma);
                float headroomWeight = smoothstep(0.0, 0.50, excess);
                float normalizedStrength = clamp(uStrength, 0.25, 2.0);
                float capacity = (uAdaptive27034!=0 ? 2.0 : uMaxGainRatio) - 1.0;
                float weightedExcess = excess / (sdrLuma + uOffset) * normalizedStrength;
                float boundedBoost = capacity * weightedExcess /
                    (capacity * (1.0 + normalizedStrength) + weightedExcess);
                float footprintCode27074=255.0;
                float strengthRatio = 1.0 + highlightWeight * headroomWeight * boundedBoost;
                // Photo uses only its scene carrier. If the carrier failed, do not
                // synthesize HDR from the encoded SDR or a legacy reference.
                if(uRetune27001!=0)strengthRatio=1.0;
                if(uAdaptive27034!=0){
                    // 27049: one monotonic display curve over the exact final SDR
                    // luminance. The amplitude is calibrated ONCE from observed scene
                    // radiance, not by pixelwise validity or exposure selection.
                    // This preserves SDR ordering and chromaticity; zero gain at black,
                    // smooth brightness pop, and the inherited physical 4x envelope.
                    float peak27049=uHdrShoulder27042.z*uSceneExposure27035;
                    float excess27049=(uHdrShoulder27042.w>0.5 && !isnan(peak27049) && !isinf(peak27049))
                        ?max(peak27049-1.0,0.0):0.0;
                    // Limit the HDR shoulder slope: retain shadow behavior, avoid
                    // magnifying small encoded SDR steps in smooth bright surfaces.
                    float peakEv27049=log2(1.0+1.5*(excess27049/(3.0+excess27049)));
                    ivec2 dims=textureSize(uSdrTexture,0);
                    ivec2 first=clamp(ivec2(floor((vTexCoord-0.5/uMapSize27034)*vec2(dims)+0.0001)),ivec2(0),dims-1);
                    ivec2 last=clamp(ivec2(ceil((vTexCoord+0.5/uMapSize27034)*vec2(dims)-0.0001))-1,ivec2(0),dims-1);
                    if(uRecordFootprint27074!=0){
                        ivec2 cell=ivec2(int(gl_FragCoord.x),int(uMapSize27034.y)-1-int(gl_FragCoord.y));
                        ivec2 idealFirst=cell*dims/ivec2(uMapSize27034);
                        ivec2 idealLast=((cell+1)*dims+ivec2(uMapSize27034)-1)/ivec2(uMapSize27034)-1;
                        ivec4 d=ivec4(first-idealFirst,last-idealLast)+1;
                        footprintCode27074=float((any(lessThan(d,ivec4(0)))||any(greaterThan(d,ivec4(2))))?255:(d.x+4*d.y+16*d.z+64*d.w));
                    }

                    float sumEv=0.0,count=0.0;
                    if(all(lessThanEqual(last-first,ivec2(7)))){
                        for(int j=0;j<8;j++)for(int i=0;i<8;i++){
                            ivec2 at=first+ivec2(i,j);
                            if(any(greaterThan(at,last)))continue;
                            vec3 base=srgbToLinear(texelFetch(uSdrTexture,at,0).rgb);
                            float y=clamp(dot(base,LINEAR_SRGB_LUMA),0.0,1.0);
                            sumEv+=peakEv27049*(3.0*y*y*y/(1.0+2.0*y*y))*min(normalizedStrength,1.0);
                            count+=1.0;
                        }
                    }
                    strengthRatio=exp2(count>0.0?sumEv/count:0.0);
                }
                if(isnan(strengthRatio)||isinf(strengthRatio))strengthRatio=1.0;
                if(uMeasure27034!=0){fragColor=vec4(vec3(strengthRatio),uRecordFootprint27074!=0?footprintCode27074:1.0);return;}
                float gainEv = log2(strengthRatio);
                float minGainEv = log2(uMinGainRatio);
                float maxGainEv = log2(uMaxGainRatio);
                float normalized = (gainEv - minGainEv) / (maxGainEv - minGainEv);
                fragColor = vec4(vec3(clamp(normalized, 0.0, 1.0)), 1.0);
            }
        """.trimIndent()

    }
}

internal object Iris27046HdrCurve {
    private fun median(v: List<Float>): Double {
        val s=v.sorted();val k=s.size/2
        return if(s.size%2==0)(s[k-1].toDouble()+s[k].toDouble())*.5 else s[k].toDouble()
    }
    // Each input is (final SDR linear luminance, calibrated scene luminance, observed flag, 1).
    fun fit(samples: FloatArray): FloatArray {
        require(samples.size%4==0)
        val ys=Array(24){ArrayList<Float>()};val es=Array(24){ArrayList<Float>()}
        for(i in samples.indices step 4){
            val y=samples[i];val x=samples[i+1]
            if(samples[i+2]<.5f||!y.isFinite()||!x.isFinite()||x<0f||y<.02f||y>=.98f)continue
            val k=((y.toDouble()-.02)/.04).toInt().coerceIn(0,23)
            val target=4.0*x/(3.0+x)
            val ev=(kotlin.math.ln((maxOf(target,y.toDouble())+.0001)/(y+.0001))/kotlin.math.ln(2.0)).coerceIn(0.0,2.0)
            ys[k].add(y);es[k].add(ev.toFloat())
        }
        val bins=ys.indices.filter{ys[it].size>100}
        // Insufficient physical evidence: unity rather than fabricate a bright island.
        if(bins.size<3)return floatArrayOf(0f,1f)
        val y=bins.map{median(ys[it])};val e=bins.map{median(es[it])}
        var best=Double.POSITIVE_INFINITY;var amp=0.0;var power=1.0
        for(j in 0..200){
            val p=1.0+j*.01;val basis=y.map{java.lang.Math.pow(it,p)}
            var lo=0.0;var hi=2.0
            repeat(32){
                val a=(lo+hi)*.5
                val slope=basis.indices.sumOf { k -> val d=a*basis[k]-e[k];basis[k]*d/kotlin.math.sqrt(1.0+(d/.15)*(d/.15)) }
                if(slope>0.0)hi=a else lo=a
            }
            val a=(lo+hi)*.5
            val cost=basis.indices.sumOf { k -> val d=(a*basis[k]-e[k])/.15;kotlin.math.sqrt(1.0+d*d)-1.0 }
            if(cost<best){best=cost;amp=a;power=p}
        }
        return floatArrayOf(amp.toFloat(),power.toFloat())
    }
}
