package com.particlesdevs.photoncamera.capture;
/*
 * Copyright 2020 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.HardwareBuffer;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.ColorSpaceTransform;
import android.hardware.camera2.params.MeteringRectangle;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.CamcorderProfile;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import com.particlesdevs.photoncamera.util.Allocator;
import com.particlesdevs.photoncamera.util.Log;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.util.SparseIntArray;
import android.view.Display;
import android.view.Surface;
import android.view.TextureView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.particlesdevs.photoncamera.R;
import com.particlesdevs.photoncamera.api.Camera2ApiAutoFix;
import com.particlesdevs.photoncamera.api.CameraEventsListener;
import com.particlesdevs.photoncamera.api.CameraManager2;
import com.particlesdevs.photoncamera.api.CameraMode;
import com.particlesdevs.photoncamera.api.CameraReflectionApi;
import com.particlesdevs.photoncamera.api.Settings;
import com.particlesdevs.photoncamera.api.VendorTagUtils;
import com.particlesdevs.photoncamera.app.PhotonCamera;
import com.particlesdevs.photoncamera.control.GyroBurst;
import com.particlesdevs.photoncamera.control.IrisZoomController;
import com.particlesdevs.photoncamera.control.TouchFocus;
import com.particlesdevs.photoncamera.debugclient.DebugSender;
import com.particlesdevs.photoncamera.manual.ParamController;
import com.particlesdevs.photoncamera.processing.ImageSaver;
import com.particlesdevs.photoncamera.processing.IrisNightBatch;
import com.particlesdevs.photoncamera.processing.processor.IrisNightProcessor;
import com.particlesdevs.photoncamera.processing.processor.IrisNightNeuralEnhancer;
import com.particlesdevs.photoncamera.processing.processor.IrisMotionSettings;
import com.particlesdevs.photoncamera.processing.parameters.ExposureIndex;
import com.particlesdevs.photoncamera.processing.parameters.FrameNumberSelector;
import com.particlesdevs.photoncamera.processing.parameters.IsoExpoSelector;
import com.particlesdevs.photoncamera.processing.parameters.IrisNightExposureSelector;
import com.particlesdevs.photoncamera.processing.parameters.IrisNightFrameSelector;
import com.particlesdevs.photoncamera.processing.parameters.ResolutionSolution;
import com.particlesdevs.photoncamera.settings.PreferenceKeys;
import com.particlesdevs.photoncamera.spektra.SpektraModeController;
import com.unspektrawesome.preview.VulkanRawPreviewView;
import com.particlesdevs.photoncamera.ui.camera.CameraFragment;
import com.particlesdevs.photoncamera.ui.camera.viewmodel.TimerFrameCountViewModel;
import com.particlesdevs.photoncamera.ui.camera.views.viewfinder.AutoFitPreviewView;
import com.particlesdevs.photoncamera.ui.camera.views.viewfinder.GLPreview;
import com.particlesdevs.photoncamera.ui.camera.views.viewfinder.Iris26983DirectPreviewView;
import com.particlesdevs.photoncamera.util.log.Logger;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.TestOnly;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import android.media.Image;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import com.particlesdevs.photoncamera.processing.ImageFrame;
import com.particlesdevs.photoncamera.processing.MotionBatch;
import com.particlesdevs.photoncamera.processing.MotionMetrics;
import com.particlesdevs.photoncamera.processing.ImageSaverSelector;
import com.particlesdevs.photoncamera.processing.SaverImplementation;

import static android.hardware.camera2.CameraMetadata.CONTROL_AE_MODE_ON;
import static android.hardware.camera2.CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO;
import static android.hardware.camera2.CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON;
import static android.hardware.camera2.CameraMetadata.FLASH_MODE_TORCH;
import static android.hardware.camera2.CaptureRequest.COLOR_CORRECTION_MODE;
import static android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE;
import static android.hardware.camera2.CaptureRequest.CONTROL_AE_REGIONS;
import static android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE;
import static android.hardware.camera2.CaptureRequest.CONTROL_AF_REGIONS;
import static android.hardware.camera2.CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE;
import static android.hardware.camera2.CaptureRequest.FLASH_MODE;

/**
 * Class responsible for image capture and sending images for subsequent processing
 * <p>
 * All relevant events are notified to cameraEventsListener
 * <p>
 * Constructor {@link CaptureController#CaptureController(Activity, ExecutorService, CameraEventsListener)}
 */
public class CaptureController implements MediaRecorder.OnInfoListener {
    public static final int RAW_FORMAT = ImageFormat.RAW_SENSOR;
    public static final int YUV_FORMAT = ImageFormat.YUV_420_888;
    private static final String TAG = CaptureController.class.getSimpleName();
    public List<Future<?>> taskResults = new ArrayList<>();
    private final ExecutorService processExecutor;
    private static final java.util.concurrent.atomic.AtomicBoolean mMotion26715IdlePrewarmScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private final SpektraModeController spektraModeController;
    /**
     * Camera state: Showing camera preview.
     */
    private static final int STATE_PREVIEW = 0;
    /**
     * Camera state: Waiting for the focus to be locked.
     */
    private static final int STATE_WAITING_LOCK = 1;
    /**
     * Camera state: Waiting for the exposure to be precapture state.
     */
    private static final int STATE_WAITING_PRECAPTURE = 2;
    /**
     * Camera state: Waiting for the exposure state to be something other than precapture.
     */
    private static final int STATE_WAITING_NON_PRECAPTURE = 3;
    /**
     * Camera state: Picture was taken.
     */
    private static final int STATE_PICTURE_TAKEN = 4;
    private static final int STATE_CLOSED = 5;
    /**
     * Max preview width that is guaranteed by Camera2 API
     */
    private static final int MAX_PREVIEW_WIDTH = 1920;
    /**
     * Max preview height that is guaranteed by Camera2 API
     */
    private static final int MAX_PREVIEW_HEIGHT = 1080;
    /**
     * Timeout for the pre-capture sequence.
     */
    private static final long PRECAPTURE_TIMEOUT_MS = 100;
    private static final int SENSOR_ORIENTATION_DEFAULT_DEGREES = 90;
    private static final int SENSOR_ORIENTATION_INVERSE_DEGREES = 270;
    /**
     * Conversion from screen rotation to JPEG orientation.
     */
    private static final SparseIntArray ORIENTATIONS = new SparseIntArray();
    private static final SparseIntArray DEFAULT_ORIENTATIONS = new SparseIntArray();
    private static final SparseIntArray INVERSE_ORIENTATIONS = new SparseIntArray();

    private boolean useMaximumResolutionKey = false;

    static {
        ORIENTATIONS.append(Surface.ROTATION_0, 90);
        ORIENTATIONS.append(Surface.ROTATION_90, 0);
        ORIENTATIONS.append(Surface.ROTATION_180, 270);
        ORIENTATIONS.append(Surface.ROTATION_270, 180);
    }

    static {
        DEFAULT_ORIENTATIONS.append(Surface.ROTATION_0, 90);
        DEFAULT_ORIENTATIONS.append(Surface.ROTATION_90, 0);
        DEFAULT_ORIENTATIONS.append(Surface.ROTATION_180, 270);
        DEFAULT_ORIENTATIONS.append(Surface.ROTATION_270, 180);
    }

    static {
        INVERSE_ORIENTATIONS.append(Surface.ROTATION_0, 270);
        INVERSE_ORIENTATIONS.append(Surface.ROTATION_90, 180);
        INVERSE_ORIENTATIONS.append(Surface.ROTATION_180, 90);
        INVERSE_ORIENTATIONS.append(Surface.ROTATION_270, 0);
    }

    private Map<String, CameraCharacteristics> mCameraCharacteristicsMap = new HashMap<>();
    public static CameraCharacteristics mCameraCharacteristics;
    public static CaptureResult mCaptureResult;
    public static CaptureRequest mCaptureRequest;

    public static CaptureResult mPreviewCaptureResult;
    public static CaptureRequest mPreviewCaptureRequest;
    public static int mPreviewTargetFormat = ImageFormat.JPEG;
    public boolean isDualSession = false;
    private static int mTargetFormat = RAW_FORMAT;
    private final ParamController paramController;
    public TouchFocus mTouchFocus;

    public final boolean mFlashEnabled = false;
    private CameraEventsListener cameraEventsListener;
    /**
     * A {@link Semaphore} to prevent the app from exiting before closing the camera.
     */
    private final Semaphore mCameraOpenCloseLock = new Semaphore(1);
    private CameraManager mCameraManager;
    private CameraManager2 mCameraManager2;
    private Activity activity;
    public long mPreviewExposureTime;
    /**
     * ID of the current {@link CameraDevice}.
     */
    public int mPreviewIso;
    public Rational[] mPreviewTemp;
    public ColorSpaceTransform mColorSpaceTransform;
    /**
     * A reference to the opened {@link CameraDevice}.
     */
    public CameraDevice mCameraDevice;
    /*A {@link Handler} for running tasks in the background.*/
    public Handler mBackgroundHandler;
    /*An {@link ImageReader} that handles still image capture.*/
    public ImageReader mImageReaderPreview;
    public ImageReader mImageReaderRaw;
    /*{@link CaptureRequest.Builder} for the camera preview*/
    public CaptureRequest.Builder mPreviewRequestBuilder;
    /* IRIS_26974_V3_PREVIEW_TARGET_OWNERSHIP
     * Android CaptureRequest has no public target-enumeration API. Track RAW
     * target presence only when creating this original preview builder. Never
     * infer membership from a rebuilt request or mutate A/B target topology. */
    private CaptureRequest.Builder mIris26974PreviewTargetOwner;
    private boolean mIris26974PreviewRawTargetAdded;
    public CaptureRequest mPreviewInputRequest;
    /**
     * The current state of camera state for taking pictures.
     */
    public int mState = STATE_PREVIEW;
    /**
     * Orientation of the camera sensor
     */
    public int mSensorOrientation;
    public int cameraRotation;
    public boolean onUnlimited = false;
    public boolean unlimitedStarted = false;
    public boolean mFlashed = false;
    public ArrayList<GyroBurst> BurstShakiness;
    /**
     * This a callback object for the {@link ImageReader}. "onImageAvailable" will be called when a
     * still image is ready to be saved.
     */
    public ImageSaver mImageSaver;
    public HashMap<Long, Double> mExposures = new HashMap<>();

    private final ArrayDeque<Image> mZslRingBuffer = new ArrayDeque<>();
    private final Object mZslBufferLock = new Object();
    private volatile boolean mZslCapturing = false;
    private final HashMap<Long, TotalCaptureResult> mZslResultMap = new HashMap<>();
    private static final int MAX_ZSL_RESULT_METADATA = 48;
    /* IRIS_26975_V4_C_PRIVATE_ZSL
     * The camera's RAW ImageReader remains the single HAL source, but no C Image or
     * paired capture metadata enters B's ring or reconstruction. Selection owns
     * this second bounded rolling RAW lease set and its own result lookups.
     */
    private final ArrayDeque<Image> mIris26975CZslRingBuffer = new ArrayDeque<>();
    private final HashMap<Long, TotalCaptureResult> mIris26975CZslResultMap = new HashMap<>();
    // Bound receipt freshness independently of the asynchronous metering witness.
    private final HashMap<Long, Long> mIris27062ZslResultArrivalNs = new HashMap<>();
    // Protected by mZslBufferLock; admission freezes the ring and its metadata together.
    private boolean mIris27062SnapshotPinned;
    private volatile boolean mIris26975CZslPreviewSelected = false;
    // Immutable request ownership is recorded before submission. No hidden Camera2 APIs.
    private volatile CaptureRequest mIris26975CProvenRawPreviewRequest;
    private volatile CameraCaptureSession mIris26975CProvenRawPreviewSession;
    private volatile ImageReader mIris26975CProvenRawPreviewReader;
    private volatile CaptureRequest mIris26975CProvenMeterRequest;
    private volatile CameraCaptureSession mIris26975CProvenMeterSession;
    private volatile TotalCaptureResult mIris26975CLatestMeterResult;
    // 26996: last positive physical result survives an exposure-only request transition.
    // Session, RAW reader, lens, mode, request geometry and age are revalidated at use.
    private static final class Iris26996CConfirmedMeter {
        final CameraCaptureSession session;
        final ImageReader reader;
        final String lens;
        final boolean motion;
        final TotalCaptureResult total;
        final long observedMs;
        Iris26996CConfirmedMeter(CameraCaptureSession session, ImageReader reader, String lens,
                boolean motion, TotalCaptureResult total) {
            this.session=session; this.reader=reader; this.lens=lens; this.motion=motion;
            this.total=total; this.observedMs=android.os.SystemClock.elapsedRealtime();
        }
    }
    private volatile Iris26996CConfirmedMeter mIris26996CConfirmedMeter;

    private CaptureResult iris26996CPhysicalMeter(TotalCaptureResult total) {
        if(total==null || mCameraDevice==null || physicalID==null || total.getRequest()==null) return null;
        CaptureResult physical=physicalID.equals(mCameraDevice.getId()) ? total : total.getPhysicalCameraResults().get(physicalID);
        Long ts=total.get(CaptureResult.SENSOR_TIMESTAMP);
        if(physical==null || ts==null || ts<=0L || !java.util.Objects.equals(ts,physical.get(CaptureResult.SENSOR_TIMESTAMP))) return null;
        Long ss=physical.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso=physical.get(CaptureResult.SENSOR_SENSITIVITY);
        return ss!=null && ss>0L && iso!=null && iso>0 ? physical : null;
    }
    private static boolean iris26996CSameRequestGeometry(CaptureRequest a,CaptureRequest b) {
        if(a==null || b==null) return false;
        if(!java.util.Objects.equals(a.get(CaptureRequest.SCALER_CROP_REGION),b.get(CaptureRequest.SCALER_CROP_REGION)) ||
                !java.util.Objects.equals(a.get(CaptureRequest.CONTROL_AF_MODE),b.get(CaptureRequest.CONTROL_AF_MODE)) ||
                !java.util.Objects.equals(a.get(CaptureRequest.LENS_FOCUS_DISTANCE),b.get(CaptureRequest.LENS_FOCUS_DISTANCE))) return false;
        if(android.os.Build.VERSION.SDK_INT>=30 && !java.util.Objects.equals(a.get(CaptureRequest.CONTROL_ZOOM_RATIO),b.get(CaptureRequest.CONTROL_ZOOM_RATIO))) return false;
        return android.os.Build.VERSION.SDK_INT<31 || java.util.Objects.equals(a.get(CaptureRequest.SENSOR_PIXEL_MODE),b.get(CaptureRequest.SENSOR_PIXEL_MODE));
    }
    private TotalCaptureResult iris26996CConfirmedAtShutter(boolean night) {
        Iris26996CConfirmedMeter witness=mIris26996CConfirmedMeter;
        CaptureRequest current=mIris26975CProvenMeterRequest;
        if(witness==null || witness.session!=mCaptureSession || witness.reader!=mImageReaderRaw ||
                !java.util.Objects.equals(witness.lens,physicalID) || witness.motion==night ||
                mIris26975CProvenMeterSession!=mCaptureSession || current==null ||
                android.os.SystemClock.elapsedRealtime()-witness.observedMs>2000L ||
                !iris26996CSameRequestGeometry(witness.total.getRequest(),current) ||
                iris26996CPhysicalMeter(witness.total)==null) return null;
        if(!night && iris27006CAutomatic()) {
            if(witness.total.getRequest()!=current || android.os.SystemClock.elapsedRealtime()-witness.observedMs>750L) return null;
            // Prefer a near-current exact RAW witness of the same exposure/crop/focus.
            // Continuous AE need not wait for a stable manual group at shutter.
            final boolean snapshot27061=PhotonCamera.getSettings().rawSaver==0;
            final CaptureResult measured=iris26996CPhysicalMeter(witness.total);
            final Long ts=measured==null?null:measured.get(CaptureResult.SENSOR_TIMESTAMP);
            if(ts!=null) synchronized(mZslBufferLock) {
                TotalCaptureResult best=null;long bestTs=0L;
                for(Image image:mIris26975CZslRingBuffer) {
                    long sampleTs=image.getTimestamp();
                    if(sampleTs<=bestTs || sampleTs>ts || ts-sampleTs>150_000_000L) continue;
                    TotalCaptureResult total=mIris26975CZslResultMap.get(sampleTs);
                    final CaptureResult sample=iris26976CPhysicalPreview(total);
                    if(sample==null || total.getRequest()!=current ||
                            !java.util.Objects.equals(sample.get(CaptureResult.SENSOR_TIMESTAMP),sampleTs) ||
                            sample.get(CaptureResult.SENSOR_EXPOSURE_TIME)==null || sample.get(CaptureResult.SENSOR_EXPOSURE_TIME)<=0L ||
                            sample.get(CaptureResult.SENSOR_SENSITIVITY)==null || sample.get(CaptureResult.SENSOR_SENSITIVITY)<=0 ||
                            !com.particlesdevs.photoncamera.processing.experimentc.Iris26975COffModePolicy.acceptZslRequest(
                                total.getRequest().get(CaptureRequest.NOISE_REDUCTION_MODE),total.getRequest().get(CaptureRequest.EDGE_MODE)) ||
                            !java.util.Objects.equals(sample.get(CaptureResult.SCALER_CROP_REGION),measured.get(CaptureResult.SCALER_CROP_REGION)) ||
                            (!snapshot27061 && (!java.util.Objects.equals(sample.get(CaptureResult.LENS_FOCUS_DISTANCE),measured.get(CaptureResult.LENS_FOCUS_DISTANCE)) ||
                                !java.util.Objects.equals(sample.get(CaptureResult.SENSOR_EXPOSURE_TIME),measured.get(CaptureResult.SENSOR_EXPOSURE_TIME)) ||
                                !java.util.Objects.equals(sample.get(CaptureResult.SENSOR_SENSITIVITY),measured.get(CaptureResult.SENSOR_SENSITIVITY)))) ||
                            (android.os.Build.VERSION.SDK_INT>=30 && !java.util.Objects.equals(sample.get(CaptureResult.CONTROL_ZOOM_RATIO),measured.get(CaptureResult.CONTROL_ZOOM_RATIO)))) continue;
                    best=total;bestTs=sampleTs;
                }
                if(best!=null) return best;
            }
        }
        return witness.total;
    }
    private static final class Iris26997COnMeter {
        final Iris26996CConfirmedMeter witness;
        final long generation;
        Iris26997COnMeter(Iris26996CConfirmedMeter witness,long generation) {
            this.witness=witness; this.generation=generation;
        }
    }
    private volatile Iris26997COnMeter mIris26997COnMeter;
    private CaptureResult iris26997COnPhysicalMeter(TotalCaptureResult total) {
        if(total==null || mCameraDevice==null || physicalID==null || total.getRequest()==null) return null;
        // The already-proven C ON physical RAW owner accepts explicit active-physical
        // metadata on logical devices, or the direct physical device's own result.
        CaptureResult exact=iris26985PhysicalResult(total,physicalID);
        Long ts=total.get(CaptureResult.SENSOR_TIMESTAMP);
        if(exact==null || ts==null || ts<=0L) return null;
        Long ns=exact.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso=exact.get(CaptureResult.SENSOR_SENSITIVITY);
        return ns!=null && ns>0L && iso!=null && iso>0 ? exact : null;
    }
    private TotalCaptureResult iris26997COnConfirmedAtShutter() {
        final Iris26997COnMeter cached=mIris26997COnMeter;
        final CaptureRequest current=mPreviewInputRequest;
        if(cached==null || current==null || cached.generation!=mIris26548CameraHealthGeneration) return null;
        final Iris26996CConfirmedMeter witness=cached.witness;
        if(witness.session!=mCaptureSession || witness.reader!=mImageReaderRaw ||
                !Objects.equals(witness.lens,physicalID) ||
                !Iris26983COnCaptureSafety.usableWitnessAge(android.os.SystemClock.elapsedRealtime()-witness.observedMs) ||
                !iris26996CSameRequestGeometry(witness.total.getRequest(),current) ||
                iris26997COnPhysicalMeter(witness.total)==null) return null;
        return witness.total;
    }
    private boolean iris26997COnCanTopUpWithoutRing() {
        // A full RAW-capable live session is still mandatory; only the prebuffer
        // readiness condition is optional. Preview-only recovery is never bypassed.
        return iris26983COnSelected() && mImageReaderRaw!=null && !iris26555PreviewOnlyRecoveryActive();
    }
    private volatile CaptureRequest mIris26976CLockedPreviewRequest;
    private volatile boolean mIris26976CCaptureAdmission;
    private volatile boolean mIris26980CWaitingForLock;
    private boolean mIris26979CTouchUpdate; // guarded by mZslBufferLock
    private MeteringRectangle[] mIris26980CTouchRegion; // guarded by mZslBufferLock
    private String mIris26980CTouchLens;
    private com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket mIris26980CReference;
    private CaptureRequest mIris26980CReferenceRequest;
    private long mIris26980CReferenceTs, mIris26980CReferenceLastProof;
    private float mIris26980CReferenceMean;
    // 26988: display continuity has its own synchronized state, never the B owner.
    private final com.particlesdevs.photoncamera.processing.experimentc.Iris26988CPreviewContinuity
            mIris26988CPreview = new com.particlesdevs.photoncamera.processing.experimentc.Iris26988CPreviewContinuity();
    private boolean mIris26988CKeepTapAnchor; // only during the exact accepted protection request
    public CaptureRequest iris26988CDisplaySampleOwner(long timestampNs) {
        final CaptureRequest owner=mIris26975CProvenRawPreviewRequest;
        // 27006: no frozen display anchor or readback for continuously metered C auto.
        if (mIris26975CZslPreviewSelected && iris27006CAutomatic()) return null;
        return mIris26975CZslPreviewSelected && iris26975CSelectedForMotion() &&
                mIris26988CPreview.wantsSample(owner,timestampNs)?owner:null;
    }
    public void iris26988CDisplaySample(CaptureRequest owner,long timestampNs,float level) {
        if(owner==mIris26975CProvenRawPreviewRequest && mIris26975CZslPreviewSelected && iris26975CSelectedForMotion())
            mIris26988CPreview.sample(owner,timestampNs,level);
    }
    /** NaN means not C OFF auto. The renderer must retain its original A/B owner. */
    public float iris26988CDisplayGain(long timestampNs) {
        if(!mIris26975CZslPreviewSelected || !iris26975CSelectedForMotion()) return Float.NaN;
        if (iris27006CAutomatic()) return 1f; // neutral; do not restore stale brightness or compensate twice
        return mIris26988CPreview.gain(mIris26975CProvenRawPreviewRequest,timestampNs);
    }
    // All epoch reference operations are serialized by mZslBufferLock.
    private void iris26980CClearReferenceLocked() {
        if(mIris26980CReference!=null) mIris26980CReference.close();
        mIris26980CReference=null;
        mIris26980CReferenceRequest=null;
        mIris26980CReferenceTs=mIris26980CReferenceLastProof=0L;
        mIris26980CReferenceMean=0f;
    }
    public void iris26980CSetTouchRegion(MeteringRectangle[] region) {
        if (!iris26975CSelectedForMotion()) return;
        synchronized (mZslBufferLock) {
            mIris26980CTouchRegion=region==null?null:region.clone();
            mIris26980CTouchLens=region==null?null:physicalID;
            mIris26988CPreview.reset(); // each genuine tap/reset starts a new brightness anchor
            iris26980CClearReferenceLocked();
            mIris26979CTracking.clearProtection();
        }
    }

    /** Capture-resume is not a new user tap. Keep its current absolute protection target. */
    public void iris26981CResumeTouchRegion(MeteringRectangle[] region) {
        if (!iris26975CSelectedForMotion()) return;
        synchronized (mZslBufferLock) {
            if (!java.util.Objects.equals(mIris26980CTouchLens,physicalID) ||
                    !java.util.Arrays.equals(mIris26980CTouchRegion,region)) iris26980CSetTouchRegion(region);
        }
    }

    /** Shared touch UI calls this only to fence C's background exposure tracker while
     * it updates the builder and submits the AF/AE region request. A/B are untouched. */
    public boolean iris26979CBeginTouchMetering() {
        if (!iris26975CSelectedForMotion()) return false;
        synchronized (mZslBufferLock) { mIris26979CTouchUpdate=true; }
        return true;
    }
    public void iris26979CEndTouchMetering(boolean cOwner) {
        if (cOwner) synchronized (mZslBufferLock) { mIris26979CTouchUpdate=false; }
    }
    private com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket mIris26977CPendingPreview; // guarded by mZslBufferLock
    private long mIris26976CAdmissionGeneration; // guarded by mZslBufferLock
    private final com.particlesdevs.photoncamera.processing.experimentc.Iris26981CExposureTracking
            mIris26979CTracking = new com.particlesdevs.photoncamera.processing.experimentc.Iris26981CExposureTracking();

    private void iris26975CRecordPreviewRequest(CameraCaptureSession session,
            CaptureRequest.Builder builder, CaptureRequest request) {
        synchronized (mZslBufferLock) {
            if (mIris26975CProvenRawPreviewRequest != request) {
                iris26975CClearOwnZslLocked();
                iris26980CClearReferenceLocked();
                mIris26979CTracking.resetRequest();
                mIris26976CLockedPreviewRequest = null;
            }
            mIris26975CProvenMeterRequest = null;
            mIris26975CLatestMeterResult = null;
            mIris26975CProvenRawPreviewRequest = null;
            if (mIris26975CPreviewHalOffActive && iris26975CSelectedForCapture() &&
                    mIris26974PreviewTargetOwner == builder) {
                mIris26975CProvenMeterSession = session;
                mIris26975CProvenMeterRequest = request;
            }
            if (mIris26975CZslPreviewSelected && iris26975CSelectedForMotion() &&
                    mIris26974PreviewTargetOwner == builder && mIris26974PreviewRawTargetAdded &&
                    mImageReaderRaw != null) {
                mIris26975CProvenRawPreviewSession = session;
                mIris26975CProvenRawPreviewReader = mImageReaderRaw;
                mIris26975CProvenRawPreviewRequest = request;
                if(iris27006CAutomatic()) mIris26988CPreview.reset();
                else if(java.util.Objects.equals(request.get(CaptureRequest.CONTROL_AE_MODE),CaptureRequest.CONTROL_AE_MODE_ON))
                    mIris26988CPreview.beginAuto(request,mIris26988CKeepTapAnchor);
                else if(!mIris26988CPreview.owns(request)) mIris26988CPreview.reset();
            } else mIris26988CPreview.reset();
        }
    }
    private Integer mIris26975COriginalAntibanding = null;
    private Integer mIris26975CFactoryPreviewAntibanding = null;
    private Integer mIris26975COriginalAeMode, mIris26975COriginalIso, mIris26975COriginalComp, mIris26975COriginalPriority;
    private Boolean mIris26975COriginalAeLock;
    private Long mIris26975COriginalShutter, mIris26975COriginalDuration;

    private void iris26975CClearOwnZslLocked() {
        while (!mIris26975CZslRingBuffer.isEmpty()) {
            final Image held = mIris26975CZslRingBuffer.pollFirst();
            if (held != null) held.close();
        }
        mIris26975CZslResultMap.clear();
        mIris27062ZslResultArrivalNs.clear();
    }

    /** Physical result must belong to this exact immutable C preview request. */
    private CaptureResult iris26976CPhysicalPreview(TotalCaptureResult total) {
        if (total == null || total.getRequest() != mIris26975CProvenRawPreviewRequest ||
                mCameraDevice == null || physicalID == null) return null;
        CaptureResult physical = physicalID.equals(mCameraDevice.getId()) ? total :
                total.getPhysicalCameraResults().get(physicalID);
        if (physical == null || !java.util.Objects.equals(total.get(CaptureResult.SENSOR_TIMESTAMP),
                physical.get(CaptureResult.SENSOR_TIMESTAMP))) return null;
        Long ss=physical.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso=physical.get(CaptureResult.SENSOR_SENSITIVITY);
        return ss!=null && ss>0L && iso!=null && iso>0 ? physical : null;
    }

    /** Called with mZslBufferLock held. The newest paired RAW defines the
     * same-SS/ISO epoch; an older result cannot roll its exposure backwards. */
    private TotalCaptureResult iris26976CTrimOwnRingLocked(ImageReader reader) {
        TotalCaptureResult newest=null;
        CaptureResult newestPhysical=null;
        long newestTs=0L;
        for (Image image : mIris26975CZslRingBuffer) {
            final long ts=image.getTimestamp();
            final TotalCaptureResult total=mIris26975CZslResultMap.get(ts);
            final CaptureResult physical=iris26976CPhysicalPreview(total);
            if (physical!=null && ts>newestTs && java.util.Objects.equals(physical.get(CaptureResult.SENSOR_TIMESTAMP),ts)) {
                newest=total; newestPhysical=physical; newestTs=ts;
            }
        }
        final java.util.Iterator<Image> it=mIris26975CZslRingBuffer.iterator();
        while(it.hasNext()) {
            final Image image=it.next(); final long ts=image.getTimestamp();
            final TotalCaptureResult total=mIris26975CZslResultMap.get(ts);
            final CaptureResult physical=iris26976CPhysicalPreview(total);
            boolean invalid=total!=null && physical==null;
            if (newestPhysical!=null && physical!=null) {
                invalid = invalid || !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                        newestPhysical.get(CaptureResult.SENSOR_EXPOSURE_TIME)) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_SENSITIVITY),
                        newestPhysical.get(CaptureResult.SENSOR_SENSITIVITY)) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SCALER_CROP_REGION),
                        newestPhysical.get(CaptureResult.SCALER_CROP_REGION));
            }
            // Result callbacks can arrive after a newer paired Image. Keep the
            // bounded provisional leases below until their own result or eviction.
            if (invalid) {
                it.remove(); image.close(); mIris26975CZslResultMap.remove(ts);
                mIris27062ZslResultArrivalNs.remove(ts);
            }
        }
        final int count=Math.max(2,Math.min(30,PhotonCamera.getSettings().frameCount));
        final int target=Math.max(0,Math.min(count,reader.getMaxImages()-3));
        java.util.ArrayList<Image> matched=new java.util.ArrayList<>(), pending=new java.util.ArrayList<>();
        for(Image image:mIris26975CZslRingBuffer) {
            if(iris26976CPhysicalPreview(mIris26975CZslResultMap.get(image.getTimestamp()))!=null) matched.add(image);
            else pending.add(image);
        }
        matched.sort(java.util.Comparator.comparingLong(Image::getTimestamp));
        pending.sort(java.util.Comparator.comparingLong(Image::getTimestamp));
        // Keep at most N proved RAWs plus one provisional lease (two HAL slots free).
        for(int i=0;i<matched.size()-target;i++) {
            Image old=matched.get(i); mIris26975CZslRingBuffer.remove(old);
            mIris26975CZslResultMap.remove(old.getTimestamp());
            mIris27062ZslResultArrivalNs.remove(old.getTimestamp()); old.close();
        }
        int pendingLimit=Math.max(0,Math.min(reader.getMaxImages()-2-Math.min(matched.size(),target),
                Math.max(1,target-Math.min(matched.size(),target)+1)));
        for(int i=0;i<pending.size()-pendingLimit;i++) {
            Image old=pending.get(i); mIris26975CZslRingBuffer.remove(old);
            mIris26975CZslResultMap.remove(old.getTimestamp());
            mIris27062ZslResultArrivalNs.remove(old.getTimestamp()); old.close();
        }
        if(newest!=null) {
            mIris26548FirstZslRaw=true;
            if (!mIris26976CCaptureAdmission && mIris26972CShutterSession == null && iris26975CSelectedForCapture())
                com.hinnka.mycamera.processor.experimentc.Iris26977CDonorPrewarm.schedule(
                    PhotonCamera.getApplicationContextStatic(), reader.getWidth(), reader.getHeight());
        }
        return newest;
    }

    private boolean iris27006CAutomatic() {
        return iris26975CSelectedForMotion() && (getParamController()==null ||
                (getParamController().getCurrentExposureValue()==0.0 &&
                 getParamController().getCurrentISOValue()==0.0));
    }

    /** Submit outside the RAW ring lock: rebuild acquires builder then ring.
     * A queued bias change must never cross a lens, session, request or shutter boundary. */
    private void iris27006QueueAeUpdate(CaptureRequest witness) {
        final Handler handler=mBackgroundHandler;
        final CameraCaptureSession session=mCaptureSession;
        final ImageReader reader=mImageReaderRaw;
        final String lens=physicalID;
        if(handler==null || session==null || reader==null) return;
        handler.post(() -> {
            synchronized(mZslBufferLock) {
                if(handler!=mBackgroundHandler || session!=mCaptureSession || reader!=mImageReaderRaw ||
                        witness!=mIris26975CProvenRawPreviewRequest || !java.util.Objects.equals(lens,physicalID) ||
                        mIris26976CCaptureAdmission || mIris26972CShutterSession!=null || mIris26979CTouchUpdate ||
                        !iris27006CAutomatic()) return;
            }
            rebuildPreviewBuilder(true);
        });
    }

    /** 27006: the live camera remains in unlocked HAL AE. RAW evidence adjusts
     * only bounded AE compensation, never the preview shutter/ISO or AE mode.
     * SS/ISO optimization is performed once at the independent still admission.
     * No scene-change gate, no brightness-anchor gain, no periodic AE reset. */
    private void iris26976CAdvanceEpoch(TotalCaptureResult paired) {
        if (paired==null || !iris27006CAutomatic() || mIris26976CCaptureAdmission ||
                mIris26972CShutterSession!=null || mZslCapturing || mCameraDevice==null ||
                mBackgroundHandler==null || mCaptureSession==null || mPreviewRequestBuilder==null) return;
        synchronized (mZslBufferLock) {
            if(mIris26976CCaptureAdmission || mIris26972CShutterSession!=null || mIris26979CTouchUpdate ||
                    paired.getRequest()!=mIris26975CProvenRawPreviewRequest ||
                    mIris26975CProvenRawPreviewSession!=mCaptureSession ||
                    !iris27006CAutomatic()) return;
            final CaptureResult physical=iris26976CPhysicalPreview(paired);
            if(physical==null) return;
            final Long ts=physical.get(CaptureResult.SENSOR_TIMESTAMP);
            final Long ss=physical.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            final Integer iso=physical.get(CaptureResult.SENSOR_SENSITIVITY);
            if(ts==null || ss==null || iso==null || ss<=0 || iso<=0) return;
            try {
                mIris26979CTracking.selectLens(physicalID);
                if(!java.util.Objects.equals(paired.getRequest().get(CaptureRequest.CONTROL_AE_MODE),CaptureRequest.CONTROL_AE_MODE_ON)) return;
                final android.util.Range<Integer> compRange=mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
                final android.util.Rational compStep=mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
                if(compRange==null || compStep==null || compStep.floatValue()<=0f) return;
                final int userComp=getParamController()==null?0:getParamController().EV;
                final int baseComp=Math.max(compRange.getLower(),Math.min(compRange.getUpper(),userComp));
                final float step=compStep.floatValue();
                mIris26979CTracking.selectUserComp(baseComp);
                final Integer requestedComp=paired.getRequest().get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
                final Integer observedComp=paired.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
                if(requestedComp==null || (observedComp!=null && !requestedComp.equals(observedComp))) return;
                final int target=mIris26979CTracking.compensation(userComp,compRange.getLower(),compRange.getUpper(),step);
                if(requestedComp!=target) { iris27006QueueAeUpdate(paired.getRequest()); return; }
                if(mIris26980CTouchRegion!=null && !java.util.Arrays.equals(paired.getRequest().get(CaptureRequest.CONTROL_AE_REGIONS),mIris26980CTouchRegion)) return;
                if(!mIris26979CTracking.shouldSampleLive27006(ts)) return;
                final CameraCharacteristics chars=mCameraManager.getCameraCharacteristics(physicalID);
                final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement meter=
                        iris26975CMeterOwnRawAtShutter(chars,physical,ss,iso);
                if(meter==null) return; // missing data never resets or freezes HAL AE
                final Integer ae=physical.get(CaptureResult.CONTROL_AE_STATE);
                final Integer logicalAe=paired.get(CaptureResult.CONTROL_AE_STATE);
                final boolean searching=(ae!=null && (ae==1||ae==5)) || (logicalAe!=null && (logicalAe==1||logicalAe==5));
                if(mIris26979CTracking.observeLive27006(ts,meter.protectionEv,meter.highlightSignal,meter.clippedFraction,
                        requestedComp,step,baseComp,compRange.getLower(),compRange.getUpper(),searching)) {
                    Log.i(TAG,"IRIS_27006_C_LIVE_AE comp="+requestedComp+" next="+
                            mIris26979CTracking.compensation(userComp,compRange.getLower(),compRange.getUpper(),step)+
                            " high="+meter.highlightSignal+" clipped="+meter.clippedFraction+" searching="+searching);
                    iris27006QueueAeUpdate(paired.getRequest());
                }
            } catch (CameraAccessException | RuntimeException failure) {
                Log.w(TAG,"IRIS_27006_C_LIVE_METER_UNAVAILABLE; retain continuous HAL AE",failure);
            }
        }
    }

    private long mMotionUnifiedExposureNs = 0L;
    private int mMotionUnifiedIso = 0;
    private long mMotionUnifiedGeneration = 0L;
    private int mMotionUnifiedSettledFrames = 0;
        // IRIS_26344_ACTUAL_EXPOSURE_GENERATION
    private long mMotionActualCandidateExposureNs = 0L;
    private int mMotionActualCandidateIso = 0;
    private int mMotionActualCandidateFrames = 0;
    private static final int MOTION_ACTUAL_GENERATION_CONFIRM_FRAMES = 6;
    private int mMotionAeProbeFrames = 0;
private long mMotionUnifiedLastUpdateMs = 0L;
    private static final long MOTION_UNIFIED_UPDATE_MIN_MS = 450L;

    // Keep preview AE active long enough to measure the scene, then enter
    // one confirmed shutter zone. Zone 0 remains automatic.
    private int mMotionAeWarmupFrames = 0;
    private boolean mMotionManualLadderActive = false;
    private boolean mMotionAeProbeActive = false;
    // IRIS_26341_MOTION_THREE_STATE_PREVIEW
    private int mMotionManualFrames = 0;
    private int mMotionCandidateZone = 0;
    private int mMotionCandidateFrames = 0;
    private int mMotionActiveZone = 0;
    // IRIS_26345_FAST_BOUNDED_METERING
    private static final int MOTION_AE_WARMUP_FRAMES = 6;
    private static final int MOTION_ZONE_CONFIRM_FRAMES = 4;
    private static final int MOTION_MANUAL_RESAMPLE_FRAMES = 45;
    private static final int MOTION_AE_PROBE_MAX_FRAMES = 24;
    private static final long MOTION_ZONE_30_ENERGY = 12_000_000_000L;
    private static final long MOTION_ZONE_20_ENERGY = 22_000_000_000L;
    private static final long MOTION_ZONE_15_ENERGY = 36_000_000_000L;

    private static final int MOTION_ZONE_30_MIN_AE_ISO = 1000;
    private static final int MOTION_ZONE_20_MIN_AE_ISO = 1600;
    private static final int MOTION_ZONE_15_MIN_AE_ISO = 2400;

    private long mMotionLastLoggedRequestedExposureNs = Long.MIN_VALUE;
    private long mMotionLastLoggedActualExposureNs = Long.MIN_VALUE;
    private int mMotionLastLoggedRequestedIso = Integer.MIN_VALUE;
    private int mMotionLastLoggedActualIso = Integer.MIN_VALUE;
    private String mMotionLastLadderDecision = "";

    /* IRIS_26412_MOTION_V2_EXPOSURE_AUTHORITY */
    private boolean mMotionV2AeBaseReady = false;
    private int mMotionV2AeBaseSteps = 0;
    private int mMotionV2AeAppliedSteps = Integer.MIN_VALUE;
    private long mMotionV2AeLastUpdateMs = 0L;

    private long mMotionDiagnosticShotId = 0L;

    /* IRIS_26593_TOTAL_FRAME_COMPLETION_STATE
     * The rolling ring supplies shutter-frozen NORMALs first; while this plan is active, matching
     * post-shutter NORMALs may top up only the missing exact NORMAL count. HDR auxiliaries occupy
     * reserved slider slots and reconstruction cannot start before the exact total is complete.
     */
    private boolean mMotionTopUpActive = false;
    private long mMotionTopUpStartMs = 0L;
    private int mMotionTopUpTargetFrames = 0;
    private int mMotionTopUpMinimumFrames = 0;
    private static final long MOTION_TOP_UP_POLL_MS = 25L;
    /* IRIS_26593_MOTION_TOTAL_FRAME_SLIDER_OWNER
     * Motion's slider is the exact total physical capture budget: NORMAL + required SHORT +
     * required LONG. The shared preference remains 1..50 for Night, while Motion is capped at 30.
     * At least one NORMAL is always retained because Sabre's body/reference cannot be replaced by
     * an auxiliary exposure. SHORT has priority over LONG when a tiny total budget cannot hold both.
     */
    private static final int MOTION_26593_MAX_TOTAL_FRAMES = 30;
    private static final long MOTION_26593_MIN_CAPTURE_COMPLETION_MS = 1400L;
    private static final long MOTION_26593_MAX_CAPTURE_COMPLETION_MS = 3500L;
    /* IRIS_26724_RETRYABLE_LOGICAL_CAPTURE_SLOTS
     * Per-attempt watchdogs never extend the existing generation deadline. They only retire one
     * stalled Camera2 attempt early enough for the same immutable logical slot to be retried. */
    private static final long MOTION_26724_NORMAL_ATTEMPT_WATCHDOG_MS = 900L;
    private static final long MOTION_26724_LONG_ATTEMPT_WATCHDOG_MS = 1400L;
    private static final long MOTION_26724_RETRY_BACKOFF_MS = 80L;
    /* IRIS_26752_CAPTURE_TRANSACTION_RACE_FIX
     * ImageReader may deliver a still RAW a few milliseconds before Camera2 publishes the exact
     * onCaptureStarted sensor timestamp that owns it. Keep only a tiny bounded staging window;
     * exact timestamp equality is still mandatory before the RAW can satisfy a logical slot. */
    private static final long MOTION_26752_EARLY_NORMAL_RAW_STAGING_MS = 150L;
    private static final int MOTION_26752_EARLY_NORMAL_RAW_LIMIT = 4;
    private static final long MOTION_26593_AUX_COMPLETION_MS = 1200L;

    private static int iris26556RequestedMotionFrames() {
        return Math.max(1, Math.min(PhotonCamera.getSettings().frameCount,
                MOTION_26593_MAX_TOTAL_FRAMES));
    }
    /* IRIS_26593_QUICK_OPEN_TOP_UP
     * RAW buffering starts with the session. A shutter press does not require a full prebuffer:
     * the exact frozen NORMAL exposure group can continue filling only until normalTargetFrames.
     */
    private static final long MOTION_VERY_DARK_ENERGY_THRESHOLD = 30_000_000_000L;

    private final ImageReader.OnImageAvailableListener mOnYuvImageAvailableListener
            = new ImageReader.OnImageAvailableListener() {
        @Override
        public void onImageAvailable(ImageReader reader) {
            //mImageSaver.mImage = reader.acquireNextImage();
            //mImageSaver.initProcess(reader);
//            Message msg = new Message();
//            msg.obj = reader;
//            mImageSaver.processingHandler.sendMessage(msg);
            //processExecutor.execute(() -> mImageSaver.initProcess(reader));
            mImageSaver.initProcess(reader);
        }
    };
    /* IRIS_26972_C_EXCLUSIVE_CAMERA2_CAPTURE_OWNER
     * Stored C is still gated OFF. The independent real Camera2 burst path is
     * physically separate from the A/B ZSL ring and Night ImageSaver. An active
     * C session owns every RAW Image until it finishes or fails explicitly. */
    private volatile com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession
            mIris26972CShutterSession;
    private volatile com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession mIris26978CUiOwner;
    public boolean iris26978CIsUiBusy() { return mIris26978CUiOwner != null; }
    private synchronized void iris26978CArmUi(com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner) {
        if (mIris26972CShutterSession != owner || mIris26978CUiOwner != null)
            throw new IllegalStateException("C UI owner changed before capture start");
        mIris26978CUiOwner = owner;
        CaptureController.isProcessing = true;
    }
    private synchronized boolean iris26978CFinishUi(com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner) {
        if (owner == null || mIris26978CUiOwner != owner) return false;
        mIris26978CUiOwner = null;
        CaptureController.isProcessing = false;
        return true;
    }
    /* IRIS_26974_C_RAW_CALLBACK_IO_ISOLATION: physically independent RAW ImageReader handler.
     * The original Camera2 capture handler remains free to deliver callback/sequence/timeout
     * events while each C RAW16 image is transferred to its bounded owner. */
    private volatile android.os.HandlerThread mIris26974CRawCallbackThread;
    private volatile ImageReader mIris27003RetiredCReader;
    private final java.util.LinkedHashSet<Long> mIris26972CRetiredSensorTimestamps =
            new java.util.LinkedHashSet<>();

    private static final class Iris26972CFrameTag {
        final com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner;
        final int index;
        Iris26972CFrameTag(
                com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner, int index) {
            this.owner = owner;
            this.index = index;
        }
    }

    private void iris26972CRetireSensorTimestamp(long timestamp) {
        synchronized (mIris26972CRetiredSensorTimestamps) {
            if (timestamp <= 0L) return;
            mIris26972CRetiredSensorTimestamps.add(timestamp);
            while (mIris26972CRetiredSensorTimestamps.size() > 256) {
                java.util.Iterator<Long> iter = mIris26972CRetiredSensorTimestamps.iterator();
                iter.next(); iter.remove();
            }
        }
    }

    private boolean iris26972CIsRetiredRaw(long timestamp) {
        synchronized (mIris26972CRetiredSensorTimestamps) {
            return mIris26972CRetiredSensorTimestamps.contains(timestamp);
        }
    }

    private final ImageReader.OnImageAvailableListener mOnRawImageAvailableListener
            = new ImageReader.OnImageAvailableListener() {

        @Override
        public void onImageAvailable(ImageReader reader) {
            if (reader == mIris27003RetiredCReader) {
                try { Image stale; while ((stale=reader.acquireNextImage())!=null) stale.close(); }
                catch (IllegalStateException ignored) {}
                return;
            }
            /* IRIS_26972_C_RAW_READER_EXCLUSIVE_RENDEZVOUS
             * Own/close every RAW while C is active, before either Motion's
             * ring or Night's ImageSaver sees it. Drain ALL queued images.
             * Never route C RAW to A/B if a callback fails. */
            final com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession c =
                    mIris26972CShutterSession;
            if (c != null) {
                if (reader != mImageReaderRaw) {
                    // A callback queued by a retired reader cannot own this C burst.
                    try { Image stale; while ((stale = reader.acquireNextImage()) != null) stale.close(); }
                    catch (IllegalStateException ignored) { }
                    return;
                }
                while (true) {
                    Image image;
                    try { image = reader.acquireNextImage(); }
                    catch (IllegalStateException error) {
                        c.onCaptureFailed("RAW reader exhausted: " + error.getMessage());
                        break;
                    }
                    if (image == null) break;
                    c.onRaw(image); // C owns and closes on every path.
                }
                return;
            }
            //dequeueAndSaveImage(mRawResultQueue, mRawImageReader);
            //mImageSaver.mImage = reader.acquireNextImage();
//            Message msg = new Message();
//            msg.obj = reader;
//            mImageSaver.processingHandler.sendMessage(msg);
            if (isZslMode()) {
                /* IRIS_26598_MOTION_HAL_QUEUE_DRAIN_OWNER
                 * ImageReader callbacks are notifications that one OR MORE RAWs may be queued.
                 * Drain every currently available Motion RAW synchronously. This is the Motion
                 * equivalent of the already-proven Night drain-all rule and prevents coalesced
                 * Camera2 notifications from stranding exact NORMAL top-up tail frames.
                 */
                int iris26598Drained = 0;
                while (true) {
                    Image img;
                    try {
                        img = reader.acquireNextImage();
                    } catch (IllegalStateException acquireError) {
                        Log.w(TAG, "IRIS_26598_MOTION_RAW_DRAIN_ACQUIRE_FAILED drained="
                                + iris26598Drained + " reason="
                                + acquireError.getClass().getSimpleName()
                                + " message=" + String.valueOf(acquireError.getMessage())
                                + " readerMaxImages=" + reader.getMaxImages()
                                + " ownedRing=" + mZslRingBuffer.size()
                                + " captureActive=" + mZslCapturing);
                        break;
                    }
                    if (img == null) break;
                    if (iris26972CIsRetiredRaw(img.getTimestamp())) {
                        Log.w(TAG, "IRIS_26972_C_LATE_RAW_DISCARDED timestamp=" + img.getTimestamp());
                        img.close();
                        continue;
                    }
                    iris26598Drained++;

                    /* IRIS_26975_V4_C_PRIVATE_ZSL_INGRESS
                     * Independent C does not run B's RAW quality sampler,
                     * B's optional GPU ZSL, short/long ticket logic, or B's ring.
                     * Preserve its exact real RAW leases, bounded by the selected
                     * 2..30 count and ImageReader acquisition headroom.
                     */
                    if (iris26975CSelectedForMotion()) {
                        TotalCaptureResult cPaired = null;
                        synchronized (mZslBufferLock) {
                            if (mIris26975CZslPreviewSelected && reader == mImageReaderRaw &&
                                    !mZslCapturing && (!mIris26976CCaptureAdmission || mIris26980CWaitingForLock)) {
                                mIris26975CZslRingBuffer.addLast(img);
                                cPaired=iris26976CTrimOwnRingLocked(reader);
                            } else {
                                img.close();
                            }
                        }
                        iris26976CAdvanceEpoch(cPaired);
                        continue;
                    }

                    /* IRIS_26489_SHORT_RAW_CALLBACK_BEFORE_RING_DRAIN
                     * Stage a copied candidate before the historical capture-state early-close can
                     * discard the one short RAW whose TotalCaptureResult has not arrived yet.
                     */

                    /* IRIS_26505_LONG_RAW_EXACT_CALLBACK_OWNERSHIP
                     * The intentional Long-A request is physically outside the normal ZSL
                     * exposure group. CaptureStarted/Image timestamp equality owns the role.
                     * Copy/stage before any capture-state close just like Short-A.
                     */
                    Motion26505LongTicket iris26505LongTicket = mMotion26505CaptureLongTicket;
                    final long iris26505RawTimestamp = img.getTimestamp();
                    final long iris26505ExpectedLongTimestamp = iris26505LongTicket == null
                            ? 0L : iris26505LongTicket.expectedTimestampNs();
                    final boolean iris26505ExactLongRawOwned = iris26505LongTicket != null
                            && iris26505ExpectedLongTimestamp > 0L
                            && iris26505RawTimestamp == iris26505ExpectedLongTimestamp;
                    boolean iris26505LongCandidateCopied =
                            stageMotion26505LongRawCandidate(iris26505LongTicket, img);
                    if (iris26505ExactLongRawOwned) {
                        Log.i(TAG, "IRIS_26505_LONG_RAW_EXACT_CALLBACK_OWNERSHIP"
                                + " rawTimestamp=" + iris26505RawTimestamp
                                + " expectedTimestamp=" + iris26505ExpectedLongTimestamp
                                + " stagedOrDelivered=" + iris26505LongCandidateCopied
                                + " slotSealed=" + iris26505LongTicket.slot.isSealed()
                                + " normalRingAdmission=false");
                        img.close();
                        continue;
                    }

                    Motion26486ShortTicket iris26489ShortTicket = mMotion26486CaptureShortTicket;
                    final long iris26490RawTimestamp = img.getTimestamp();
                    final long iris26490ExpectedShortTimestamp = iris26489ShortTicket == null
                            ? 0L : iris26489ShortTicket.expectedTimestampNs();
                    final boolean iris26490ExactShortRawOwned = iris26489ShortTicket != null
                            && iris26490ExpectedShortTimestamp > 0L
                            && iris26490RawTimestamp == iris26490ExpectedShortTimestamp;
                    boolean iris26489ShortCandidateCopied =
                            stageMotion26489ShortRawCandidate(iris26489ShortTicket, img);
                    /* IRIS_26490_EXACT_SHORT_RAW_NEVER_ENTERS_NORMAL_RING */
                    if (iris26490ExactShortRawOwned) {
                        Log.i(TAG, "IRIS_26490_SHORT_RAW_EXACT_CALLBACK_OWNERSHIP"
                                + " rawTimestamp=" + iris26490RawTimestamp
                                + " expectedTimestamp=" + iris26490ExpectedShortTimestamp
                                + " stagedOrDelivered=" + iris26489ShortCandidateCopied
                                + " slotSealed=" + iris26489ShortTicket.slot.isSealed()
                                + " normalRingAdmission=false");
                        img.close();
                        continue;
                    }

                    /* IRIS_26598_GENERATION_OWNED_NORMAL_RAW_INGRESS
                     * While an exact-total Motion generation is open, ordinary repeating-preview
                     * RAWs never enter or mutate that capture. Only an explicit NORMAL top-up
                     * ticket may own a post-shutter RAW, by exact Camera2 sensor timestamp.
                     */
                    if (mZslCapturing) {
                        Motion26593CapturePlan iris26598Plan = mMotion26593CapturePlan;
                        boolean iris26598SameGeneration = iris26598Plan != null
                                && iris26598Plan.cameraHealthGeneration == mIris26548CameraHealthGeneration
                                && Objects.equals(iris26598Plan.physicalCameraId,
                                        physicalID == null ? "" : physicalID);
                        if (iris26598SameGeneration
                                && iris26598Plan.expectsTopUpRaw(img.getTimestamp())) {
                            try {
                                Image.Plane iris26678Plane = img.getPlanes()[0];
                                java.nio.ByteBuffer iris26678Buffer = iris26678Plane.getBuffer().duplicate()
                                        .order(java.nio.ByteOrder.nativeOrder());
                                Integer iris26678White = mCameraCharacteristics == null ? null
                                        : mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
                                android.hardware.camera2.params.BlackLevelPattern iris26678Black =
                                        mCameraCharacteristics == null ? null
                                                : mCameraCharacteristics.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
                                if (iris26678White != null && iris26678White > 0 && iris26678Black != null) {
                                    sampleMotion26678RawFlickerEvidence(img, iris26678Buffer,
                                            iris26678Plane.getRowStride(), iris26678Plane.getPixelStride(),
                                            img.getWidth(), img.getHeight(), iris26678White, iris26678Black);
                                }
                            } catch (Throwable iris26678TopUpSampleFailure) {
                                Log.w(TAG, "IRIS_26678 topup flicker sampling skipped: "
                                        + iris26678TopUpSampleFailure.getClass().getSimpleName());
                            }
                        }
                        if (iris26598SameGeneration && iris26598Plan.expectsTopUpRaw(img.getTimestamp()))
                            iris26943StageOptionalGpuZsl(img);
                        if (iris26598SameGeneration && iris26598Plan.tryOwnTopUpRaw(img)) {
                            Log.i(TAG, "IRIS_26598_NORMAL_TOPUP_RAW_OWNED timestamp="
                                    + img.getTimestamp()
                                    + " readyNormals=" + iris26598Plan.normalReadyCount()
                                    + " normalTarget=" + iris26598Plan.normalTargetFrames
                                    + " repeatingRingAdmission=false");
                            continue;
                        }
                        /* IRIS_26752_EARLY_NORMAL_RAW_TIMESTAMP_STAGING
                         * Do not discard a still RAW solely because ImageReader won the callback
                         * ordering race against onCaptureStarted. The staged Image is unusable until
                         * a live ticket claims the exact same sensor timestamp; unrelated repeating
                         * RAWs simply expire/close and never enter the capture. */
                        if (iris26598SameGeneration && iris26598Plan.stageEarlyTopUpRaw(img)) {
                            iris26943StageOptionalGpuZsl(img);
                            final long iris26752EarlyTs = img.getTimestamp();
                            Log.i(TAG, "IRIS_26752_EARLY_NORMAL_RAW_STAGED timestamp="
                                    + iris26752EarlyTs
                                    + " exactTimestampOwnerPending=true"
                                    + " repeatingRingAdmission=false");
                            Handler iris26752Handler = mBackgroundHandler;
                            if (iris26752Handler != null) {
                                iris26752Handler.postDelayed(
                                        () -> iris26598Plan.expireStagedTopUpRaw(iris26752EarlyTs),
                                        MOTION_26752_EARLY_NORMAL_RAW_STAGING_MS);
                            }
                            continue;
                        }
                        if (iris26489ShortCandidateCopied) {
                            Log.d(TAG, "IRIS_26489_SHORT_RAW_SURVIVED_EARLY_CLOSE timestamp="
                                    + img.getTimestamp());
                        }
                        Log.d(TAG, "IRIS_26598_UNOWNED_CAPTURE_RAW_CLOSED timestamp="
                                + img.getTimestamp()
                                + " planPresent=" + (iris26598Plan != null)
                                + " repeatingRingAdmission=false");
                        img.close();
                        continue;
                    }

                    if (isMotion26598RetiredNormalTopUpTimestamp(img.getTimestamp())) {
                        Log.w(TAG, "IRIS_26598_LATE_NORMAL_TOPUP_RAW_REJECTED timestamp="
                                + img.getTimestamp() + " staleGeneration=true");
                        img.close();
                        continue;
                    }
                    TotalCaptureResult iris26598ExactIngressResult;
                    synchronized (mZslBufferLock) {
                        iris26598ExactIngressResult = mZslResultMap.get(img.getTimestamp());
                    }
                    Object iris26598IngressTag = iris26598ExactIngressResult == null
                            || iris26598ExactIngressResult.getRequest() == null ? null
                            : iris26598ExactIngressResult.getRequest().getTag();
                    if (iris26598IngressTag instanceof Motion26598NormalTopUpTag) {
                        Log.w(TAG, "IRIS_26598_LATE_NORMAL_TOPUP_RESULT_TAG_REJECTED timestamp="
                                + img.getTimestamp() + " staleGeneration=true");
                        img.close();
                        continue;
                    }

                    // Keep buffering during AE probe. Eligibility is decided from
                    // actual exposure/ISO groups at shutter time.
                    sampleMotion26380RawCaptureQuality(img);
                    iris26943StageOptionalGpuZsl(img);

                    synchronized (mZslBufferLock) {
                        mZslRingBuffer.addLast(img);
                        if (!mIris26548FirstZslRaw) {
                            mIris26548FirstZslRaw = true;
                            Log.i(TAG, "IRIS_26548_FIRST_ZSL_RAW generation="
                                    + mIris26548CameraHealthGeneration + " timestamp=" + img.getTimestamp());
                        }
                        int maxFrames = Math.min(
                                iris26556RequestedMotionFrames()
                                        + ((mMotion26480ShortRequested
                                                || mMotion26486ShortAcquisitions.get() > 0) ? 2 : 0),
                                MOTION_26593_MAX_TOTAL_FRAMES + 2);
                        while (mZslRingBuffer.size() > maxFrames) {
                            Image old = mZslRingBuffer.pollFirst();
                            if (old != null) old.close();
                        }
                    }
                }
                if (iris26598Drained > 1) {
                    Log.i(TAG, "IRIS_26598_MOTION_RAW_CALLBACK_DRAINED count=" + iris26598Drained);
                }
                return;
            }
            if (mIrisNight26540CaptureActive) {
                // IRIS_26554_NIGHT_HAL_QUEUE_DRAIN_OWNER
                // A callback is only a notification that one OR MORE RAWs may be queued. Drain
                // every currently available Camera2 Image synchronously so HALs that coalesce
                // notifications cannot strand tail frames. Exactly one copied SHORT reference is
                // retained in memory; every later RAW is spooled and its Camera2 Image closed.
                drainIrisNight26554AvailableRawImages(reader, "image-callback");
                return;
            }
            if (onUnlimited && !unlimitedStarted) {
                return;
            }

            //This code creates single frame bugs
            //taskResults.removeIf(Future::isDone); //remove already completed results
            //Future<?> result = processExecutor.submit(() -> mImageSaver.initProcess(reader));
            //taskResults.add(result);
            if(PhotonCamera.getSettings().frameCount != 1) {
                //taskResults.removeIf(Future::isDone); //remove already completed results
                //Future<?> result = processExecutor.submit(() -> mImageSaver.initProcess(reader));
                //taskResults.add(result);
                //processExecutor.execute(() -> mImageSaver.initProcess(reader));
                mImageSaver.initProcess(reader);
                //mBackgroundHandler.post(() -> mImageSaver.initProcess(reader));
                //AsyncTask.execute(() -> mImageSaver.initProcess(reader));
            }
            else {
                mBackgroundHandler.post(() -> mImageSaver.initProcess(reader));
                //mImageSaver.initProcess(reader);
                //processExecutor.execute(() -> mImageSaver.initProcess(reader));
            }
        }

    };
    private Range<Integer> FpsRangeAuto;
    private int[] mCameraAfModes;
    private int mPreviewWidth;
    private int mPreviewHeight;
    private ArrayList<CaptureRequest> captures;
    private CameraCaptureSession.CaptureCallback CaptureCallback;
    private File vid = null;
    public int mMeasuredFrameCnt;
    public static boolean isProcessing;
    /**
     * An {@link AutoFitPreviewView} for camera preview.
     */
    private GLPreview mTextureView;
    /**
     * A {@link CameraCaptureSession } for camera preview.
     */
    private CameraCaptureSession mCaptureSession;
    /**
     * MediaRecorder
     */
    private MediaRecorder mMediaRecorder;
    /**
     * Whether the app is recording video now
     */
    public boolean mIsRecordingVideo;
    private Size target;
    private float mFocus;
    public int mPreviewAFMode;
    public int mPreviewAEMode;
    public MeteringRectangle[] mPreviewMeteringAF;
    public MeteringRectangle[] mPreviewMeteringAE;
    /**
     * The {@link Size} of camera preview.
     */
    public Size mPreviewSize;
    public Size mBufferSize;
    /*An additional thread for running tasks that shouldn't block the UI.*/
    private HandlerThread mBackgroundThread;
    /**
     * Timer to use with pre-capture sequence to ensure a timely capture if 3A convergence is
     * taking too long.
     */
    private long mCaptureTimer;
    /**
     * Whether the current camera device supports Flash or not.
     */
    private boolean mFlashSupported;
    /**
     * Creates a new {@link CameraCaptureSession} for camera preview.
     */
    public static boolean burst = false;
    /**
     * A {@link CameraCaptureSession.CaptureCallback} that handles events related to JPEG capture.
     */
    public ProcessCallbacks debugCallback = new ProcessCallbacks();
    private final CameraCaptureSession.CaptureCallback mCaptureCallback = new CameraCaptureSession.CaptureCallback() {

        private void process(CaptureResult result) {
            debugCallback.process();
            switch (mState) {
                case STATE_PREVIEW:
                    previewProcess();
                    break;
                case STATE_WAITING_LOCK:
                    waitingLockProcess(result);
                    break;
                case STATE_WAITING_PRECAPTURE:
                    waitingPrecaptureProcess(result);
                    break;
                case STATE_WAITING_NON_PRECAPTURE:
                    waitingNonPrecaptureProcess(result);
                    break;
            }
        }

        private void previewProcess() {
            // We have nothing to do when the camera preview is working normally.
            //Log.v(TAG, "PREVIEW");
        }

        private void waitingLockProcess(CaptureResult result) {
            //Log.v(TAG, "WAITING_LOCK");
            Integer afState = result.get(CaptureResult.CONTROL_AF_STATE);
            // If we haven't finished the pre-capture sequence but have hit our maximum
            // wait timeout, too bad! Begin capture anyway.
            if (hitTimeoutLocked()) {
                Log.w(TAG, "Timed out waiting for pre-capture sequence to complete.");
                mState = STATE_PICTURE_TAKEN;
                captureStillPicture();
                // IRIS_26553_NIGHT_AF_TIMEOUT_SINGLE_DISPATCH
                // One Camera2 callback must never continue into a second captureStillPicture().
                return;
            }
            if (afState == null) {
                mState = STATE_PICTURE_TAKEN;
                captureStillPicture();
            } else if (CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED == afState ||
                    CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED == afState) {
                // CONTROL_AE_STATE can be null on some devices
                Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
                if (aeState == null ||
                        aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED) {
                    mState = STATE_PICTURE_TAKEN;
                    captureStillPicture();
                } else {
                    runPreCaptureSequence();
                }
            }
        }

        private void waitingPrecaptureProcess(CaptureResult result) {
            Log.v(TAG, "WAITING_PRECAPTURE");
            // CONTROL_AE_STATE can be null on some devices
            Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
            if (aeState == null ||
                    aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE ||
                    aeState == CaptureRequest.CONTROL_AE_STATE_FLASH_REQUIRED) {
                mState = STATE_WAITING_NON_PRECAPTURE;
            }
            if (paramController.isManualMode())
                mState = STATE_WAITING_NON_PRECAPTURE;
        }

        private void waitingNonPrecaptureProcess(CaptureResult result) {
            // CONTROL_AE_STATE can be null on some devices
            Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
            if (aeState == null || aeState != CaptureResult.CONTROL_AE_STATE_PRECAPTURE) {
                mState = STATE_PICTURE_TAKEN;
                captureStillPicture();
            }
        }

        @Override
        public void onCaptureProgressed(@NonNull CameraCaptureSession session,
                                        @NonNull CaptureRequest request,
                                        @NonNull CaptureResult partialResult) {

            process(partialResult);
        }

        private boolean shouldLogMotionExposure(
                Long requestedExposure,
                Long actualExposure,
                Integer requestedIso,
                Integer actualIso) {

            long reqExp = requestedExposure == null
                    ? Long.MIN_VALUE : requestedExposure;
            long actExp = actualExposure == null
                    ? Long.MIN_VALUE : actualExposure;
            int reqIso = requestedIso == null
                    ? Integer.MIN_VALUE : requestedIso;
            int actIso = actualIso == null
                    ? Integer.MIN_VALUE : actualIso;

            boolean first = mMotionLastLoggedActualExposureNs
                    == Long.MIN_VALUE;

            boolean requestChanged =
                    reqExp != mMotionLastLoggedRequestedExposureNs
                    || reqIso != mMotionLastLoggedRequestedIso;

            boolean actualExposureChanged = first;
            if (!first
                    && actExp > 0
                    && mMotionLastLoggedActualExposureNs > 0) {
                long high = Math.max(
                        actExp,
                        mMotionLastLoggedActualExposureNs);
                long low = Math.min(
                        actExp,
                        mMotionLastLoggedActualExposureNs);
                actualExposureChanged = high >= low + low / 4;
            }

            boolean actualIsoChanged = first;
            if (!first
                    && actIso > 0
                    && mMotionLastLoggedActualIso > 0) {
                int high = Math.max(
                        actIso,
                        mMotionLastLoggedActualIso);
                int low = Math.min(
                        actIso,
                        mMotionLastLoggedActualIso);
                actualIsoChanged = high >= low + low / 4;
            }

            if (!(first
                    || requestChanged
                    || actualExposureChanged
                    || actualIsoChanged)) {
                return false;
            }

            mMotionLastLoggedRequestedExposureNs = reqExp;
            mMotionLastLoggedActualExposureNs = actExp;
            mMotionLastLoggedRequestedIso = reqIso;
            mMotionLastLoggedActualIso = actIso;
            return true;
        }

        @Override
        public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                       @NonNull CaptureRequest request,
                                       @NonNull TotalCaptureResult result) {
            // Record before the exposure observer can replace the repeating request.
            if (session==mCaptureSession && request==mPreviewInputRequest && iris26983COnSelected() &&
                    mImageReaderRaw!=null && iris26997COnPhysicalMeter(result)!=null) {
                mIris26997COnMeter=new Iris26997COnMeter(new Iris26996CConfirmedMeter(session,
                        mImageReaderRaw,physicalID,true,result),mIris26548CameraHealthGeneration);
            }
            Object exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Object iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
            Object focus = result.get(CaptureResult.LENS_FOCUS_DISTANCE);
            Rational[] mTemp = result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT);
            if (exposure != null) mPreviewExposureTime = (long) exposure;
            if (iso != null) mPreviewIso = (int) iso;
            if (focus != null) mFocus = (float) focus;
            if (isZslMode() && !iris26975CSelectedForMotion()) {
                updateMotionUnifiedExposure(request, result);
                /*
                 * IRIS_26413_MOTION_V2_HAL_AE_STABLE_PREVIEW
                 *
                 * 26412 proved that a second continuously-running RAW-derived
                 * AE-compensation loop can fight the HAL AE controller and
                 * produce visible preview oscillation. Keep system/HAL AE as
                 * the live preview authority. V2 still uses actual RAW/result
                 * metadata for capture processing and JPEG normalization.
                 */
                /* updateMotionV2ExposureAuthority(result); intentionally dormant */
                /* updateMotion26368AdaptiveAeBias(result); intentionally dormant */
                /*
                 * IRIS_26680_SCENE_INDEPENDENT_STABLE_PREVIEW_OWNER
                 *
                 * HAL AE/AWB owns initial 3A convergence. Once the phone is physically stationary,
                 * latch the settled HAL state so TV content, subject motion and periodic lighting
                 * cannot keep rewriting global exposure/color. Sustained device motion releases
                 * the latch for a genuine new composition; the old RAW-reactive 26662 AE writer
                 * remains below only as dormant historical code.
                 */
                /* IRIS_26680_SCENE_INDEPENDENT_STABLE_PREVIEW_OWNER
                 * Retire the continuously RAW-reactive 26662 compensation writer from production.
                 * HAL 3A converges, then 26680 latches it until physical camera motion proves an
                 * actual reframe. TV/subject/flicker content is never an exposure/WB unlock signal. */
                /* IRIS_26909: Only Experiment B may own continuous shutter-first
                 * manual sensor timing. A retains the exact 26908 HAL policy.
                 * Once B owns a stable manual sensor pair, the historical
                 * HAL-only recipe observer must not interpret AE-OFF as a new
                 * failed convergence episode. The existing frozen HDR recipe
                 * and semantic navigation remain the capture safeguards. */
                if (!iris26983DispatchOwnsManualPreview()) {
                    updateMotion26680StablePreviewAuthority(result);
                }
                /* IRIS_26908: HAL remains the sole live metering/ISO owner.
                 * Only API36 HAL-supported exposure-time priority can reorder
                 * the existing live RAW ZSL shutter/ISO combination. There is
                 * NO AE-OFF/manual preview loop, FPS mutation, post-shutter wait
                 * or competing RAW histogram AE controller. */
                if (iris26983MatchedNormalPolicySelected()) {
                    iris26983DispatchObserveBContinuousShutterFirst(request, result);
                    /* IRIS_26910_DISPLAY_ONLY_DARK_B_PREVIEW
                     * Record a per-physical-frame preview gain, never write
                     * HAL metering/shutter or RAW/JPEG, only after real sensor
                     * manual ownership is proven by this result's request. */
                    iris26983DispatchRecordDarkBPreviewGain(request, result);
                    iris26983DispatchRecordPreviewStage(request, result);
                } else {
                    iris26908ObserveContinuousZslShutterPriority(result);
                }
                /* updateMotion26662GoogleReferenceExposureAuthority(result); intentionally dormant */
            }
            if (mTemp != null) mPreviewTemp = mTemp;
            if (mPreviewTemp == null) {
                mPreviewTemp = new Rational[3];
                for (int i = 0; i < mPreviewTemp.length; i++)
                    mPreviewTemp[i] = new Rational(101, 100);
            }
            mColorSpaceTransform = result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM);
            Integer state = result.get(CaptureResult.FLASH_STATE);
            mFlashed = state != null && state == CaptureResult.FLASH_STATE_PARTIAL || state == CaptureResult.FLASH_STATE_FIRED;
            mPreviewCaptureResult = result;
            mPreviewCaptureRequest = request;
            if (request == mIris26975CProvenMeterRequest && session == mIris26975CProvenMeterSession &&
                    session == mCaptureSession && iris26975CSelectedForCapture()) {
                mIris26975CLatestMeterResult = result;
                if (iris26996CPhysicalMeter(result)!=null && mImageReaderRaw!=null)
                    mIris26996CConfirmedMeter=new Iris26996CConfirmedMeter(session,mImageReaderRaw,physicalID,
                            iris26975CSelectedForMotion(),result);
            }
            /* Only a confirmed result from the currently installed new session
             * may authorize a front/rear preview handoff. A late old callback
             * cannot release the reused SurfaceTexture while it holds old frames. */
            if (session == mCaptureSession && mTextureView != null
                    && mTextureView.isFrontRearPreviewHandoffPending()) {
                Long iris26945NewFrameNs = result.get(CaptureResult.SENSOR_TIMESTAMP);
                if (iris26945NewFrameNs != null && iris26945NewFrameNs > 0L) {
                    /* IRIS_26947_SESSION_BOUND_PREVIEW_ROTATION
                     * Orientation was provisionally applied during camera setup,
                     * but on Activity resume the GL surface may be re-created and
                     * race that setup. Rebind the exact ACTIVE camera's sensor
                     * matrix and lens mirror BEFORE releasing the first new
                     * Camera2 timestamp. No capture, RAW, or rear ISP changes. */
                    IrisCameraRoute iris26947Route = mIrisSessionRoutes.get(session);
                    CameraCharacteristics iris26947Active = iris26947Route == null
                            ? null : mCameraCharacteristicsMap.get(iris26947Route.characteristicsId);
                    if (iris26947Active != null) {
                        Integer iris26947Sensor = iris26947Active.get(
                                CameraCharacteristics.SENSOR_ORIENTATION);
                        Integer iris26947Facing = iris26947Active.get(
                                CameraCharacteristics.LENS_FACING);
                        if (iris26947Sensor != null && iris26947Facing != null) {
                            if (iris26947Route.opticalInverted) {
                                mTextureView.setOrientation(iris27008Orientation(iris26947Sensor, iris26947Route) + 90);
                            } else {
                                mTextureView.setOrientation(iris26947Sensor + 90);
                            }
                            mTextureView.setMirror(iris26947Facing
                                    == CameraCharacteristics.LENS_FACING_FRONT);
                            mTextureView.confirmFrontRearPreviewResult(iris26945NewFrameNs);
                            Log.i(TAG, "IRIS_26947_SESSION_PREVIEW_ROTATION sensor="
                                    + iris26947Sensor + " facing=" + iris26947Facing
                                    + " resultNs=" + iris26945NewFrameNs);
                        }
                    }
                }
            }
            if (!mIris26548FirstCaptureResult) {
                mIris26548FirstCaptureResult = true;
                Long iris26548Timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
                Log.i(TAG, "IRIS_26548_FIRST_CAPTURE_RESULT generation="
                        + mIris26548CameraHealthGeneration + " timestamp=" + iris26548Timestamp);
                // IRIS_26555_JIN_PREWARM_AFTER_CAMERA_FLOW
                // Do not compete with Surface/session creation on fragile Camera2 HALs. Mode
                // changes restart the camera, so the first real Night result is the safe trigger.
                if (PhotonCamera.getSettings().selectedMode == CameraMode.NIGHT) {
                    IrisNightNeuralEnhancer.prewarmAsync();
                }
            }
            /* IRIS_26526_SESSION_BOUND_HAL_TELEMETRY
             * The callback session is immutable for this result. Never infer result
             * ownership from PreferenceKeys or mutable mCameraDevice. CaptureResult
             * cannot drive the live software preview crop.
             */
            IrisCameraRoute iris26527ResultRoute = mIrisSessionRoutes.get(session);
            String iris26527ResultOwner = iris26527ResultRoute == null
                    ? (session.getDevice() == null ? null : session.getDevice().getId())
                    : iris26527ResultRoute.provenOwnerId;
            CameraCharacteristics iris26527ResultCharacteristics = mCameraCharacteristics;
            if (iris26527ResultRoute != null) {
                CameraCharacteristics routeCharacteristics =
                        mCameraCharacteristicsMap.get(iris26527ResultRoute.characteristicsId);
                if (routeCharacteristics != null) iris26527ResultCharacteristics = routeCharacteristics;
            }
            IrisZoomController.CaptureZoomUpdate iris26527ZoomUpdate =
                    IrisZoomController.updateFromCaptureResult(
                            result, iris26527ResultCharacteristics, iris26527ResultOwner);
            if (iris26527ZoomUpdate.committedPending) {
                if (iris26527ZoomUpdate.chainedPendingOwnerCameraId != null) {
                    PreferenceKeys.setCameraID(iris26527ZoomUpdate.chainedPendingOwnerCameraId);
                    restartCameraForIrisHandoff(iris26527ZoomUpdate.chainedPendingOwnerCameraId);
                } else {
                    if (iris26527ZoomUpdate.previewRefreshRequired && mBackgroundHandler != null) {
                        mBackgroundHandler.post(CaptureController.this::applyIrisZoomNow);
                    }
                    if (iris26527ZoomUpdate.revealAllowed) {
                        iris26527RevealZoomCurtain(iris26527ResultOwner);
                    }
                }
            }
            Long sensorTimestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
            if (sensorTimestamp != null && PhotonCamera.getSettings().selectedMode == CameraMode.MOTION) {
                TotalCaptureResult cPaired=null;
                synchronized (mZslBufferLock) {
                    if (iris26975CSelectedForMotion()) {
                        if (mIris26975CZslPreviewSelected && session == mCaptureSession &&
                                mImageReaderRaw != null && request == mIris26975CProvenRawPreviewRequest &&
                                session == mIris26975CProvenRawPreviewSession &&
                                mImageReaderRaw == mIris26975CProvenRawPreviewReader) {
                            if (!mIris27062SnapshotPinned) {
                                mIris26975CZslResultMap.put(sensorTimestamp, result);
                                mIris27062ZslResultArrivalNs.put(sensorTimestamp, android.os.SystemClock.elapsedRealtimeNanos());
                                while (mIris26975CZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                                    Long oldest = Collections.min(mIris26975CZslResultMap.keySet());
                                    mIris26975CZslResultMap.remove(oldest);
                                    mIris27062ZslResultArrivalNs.remove(oldest);
                                }
                            }
                            if(!mIris26976CCaptureAdmission || mIris26980CWaitingForLock)
                                cPaired=iris26976CTrimOwnRingLocked(mImageReaderRaw);
                        }
                    } else {
                        mZslResultMap.put(sensorTimestamp, result);
                        while (mZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                            Long oldest = Collections.min(mZslResultMap.keySet());
                            mZslResultMap.remove(oldest);
                        }
                    }
                }
                iris26976CAdvanceEpoch(cPaired);
                if (!iris26975CSelectedForMotion()) {
                Long requestedExposure =
                        request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
                Long actualMotionExposure =
                        result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                Integer requestedMotionIso =
                        request.get(CaptureRequest.SENSOR_SENSITIVITY);
                Integer actualMotionIso =
                        result.get(CaptureResult.SENSOR_SENSITIVITY);

                if (shouldLogMotionExposure(
                        requestedExposure,
                        actualMotionExposure,
                        requestedMotionIso,
                        actualMotionIso)) {
                    Log.d(TAG, "MotionExposureChange camera=" + physicalID
                            + " timestamp=" + sensorTimestamp
                            + " requested=" + requestedExposure
                            + " actual=" + actualMotionExposure
                            + " requestedIso=" + requestedMotionIso
                            + " actualIso=" + actualMotionIso
                            + " generation=" + mMotionUnifiedGeneration
                            + " activeZone=" + mMotionActiveZone);
                }

                String diagnosticBase =
                        com.particlesdevs.photoncamera.processing.parameters
                                .IsoExpoSelector.lastMotionExposureDiagnostics;
                int previousUnified =
                        diagnosticBase.indexOf(";UnifiedGeneration=");
                if (previousUnified >= 0) {
                    diagnosticBase = diagnosticBase.substring(0, previousUnified);
                }
                com.particlesdevs.photoncamera.processing.parameters
                        .IsoExpoSelector.lastMotionExposureDiagnostics =
                        diagnosticBase
                        + ";UnifiedGeneration=" + mMotionUnifiedGeneration
                        + ";UnifiedSettledFrames=" + mMotionUnifiedSettledFrames
                        + ";UnifiedRequestedExposureNs="
                            + request.get(CaptureRequest.SENSOR_EXPOSURE_TIME)
                        + ";UnifiedRequestedIso="
                            + request.get(CaptureRequest.SENSOR_SENSITIVITY)
                        + ";UnifiedActualExposureNs="
                            + result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                        + ";UnifiedActualIso="
                            + result.get(CaptureResult.SENSOR_SENSITIVITY)
                        + ";PhysicalCameraId=" + physicalID
                        + ";ManualLadderActive=" + mMotionManualLadderActive
                        + ";AeWarmupFrames=" + mMotionAeWarmupFrames
                        + ";MotionCandidateZone=" + mMotionCandidateZone
                        + ";MotionCandidateFrames=" + mMotionCandidateFrames
                        + ";MotionActiveZone=" + mMotionActiveZone
                        + ";ManualFrames=" + mMotionManualFrames;
                }
            }
            process(result);
            cameraEventsListener.onPreviewCaptureCompleted(result);
            if(PreferenceKeys.getAfMode() == CaptureRequest.CONTROL_AF_MODE_AUTO && !burst && !mTouchFocus.isTouchFocus) {
                mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START);
                rebuildPreviewBuilderOneShot();
            }
        }

    };
    /**
     * {@link CameraDevice.StateCallback} is called when {@link CameraDevice} changes its state.
     */
    /* IRIS_26527_SESSION_BOUND_ROUTE_OWNER */
    private static final class IrisCameraRoute {
        final String requestedOwnerId;
        final String openedDeviceId;
        final String physicalOutputId;
        final String characteristicsId;
        final String provenOwnerId;
        final String mode;
        final boolean opticalInverted;

        IrisCameraRoute(String requestedOwnerId, String openedDeviceId, String physicalOutputId,
                        String characteristicsId, String provenOwnerId, String mode) {
            this.requestedOwnerId = requestedOwnerId;
            this.openedDeviceId = openedDeviceId;
            this.physicalOutputId = physicalOutputId;
            this.characteristicsId = characteristicsId;
            this.provenOwnerId = provenOwnerId;
            this.mode = mode;
            this.opticalInverted = com.particlesdevs.photoncamera.settings.Iris27008ExternalLensSettings.read(PhotonCamera.getApplicationContextStatic(), provenOwnerId);
        }

        @Override public String toString() {
            return "requested=" + requestedOwnerId + ",opened=" + openedDeviceId
                    + ",physicalOutput=" + physicalOutputId + ",characteristics="
                    + characteristicsId + ",provenOwner=" + provenOwnerId + ",mode=" + mode;
        }
    }

    private volatile IrisCameraRoute mIrisOpeningRoute = null;
    private volatile IrisCameraRoute mIrisActiveRoute = null;

    private static int iris27008Orientation(int sensor, IrisCameraRoute route) {
        return com.particlesdevs.photoncamera.settings.Iris27008ExternalLensSettings.orient(sensor, route != null && route.opticalInverted);
    }
    public boolean iris27008PreviewOpticallyInverted() {
        IrisCameraRoute route = mIrisActiveRoute;
        return route != null && route.opticalInverted;
    }
    public int iris27008PreviewSensorOrientation() {
        return iris27008Orientation(mSensorOrientation, mIrisActiveRoute);
    }
    /* IRIS_26548_CAMERA_SESSION_HEALTH_CONTRACT
     * A configured Camera2 object is not sufficient evidence of a usable camera. Track actual
     * session/result/preview/RAW flow so startup stalls become recoverable instead of a permanent
     * black viewfinder followed by an empty frozen Motion batch.
     */
    private volatile long mIris26548CameraHealthGeneration = 0L;
    private volatile boolean mIris26548SessionConfigured = false;
    private volatile boolean mIris26548RepeatingSubmitted = false;
    private volatile boolean mIris26548FirstCaptureResult = false;
    private volatile boolean mIris26548FirstZslRaw = false;
    private volatile int mIris26548ConsecutiveHealthRecoveries = 0;
    /* IRIS_26555_UNIVERSAL_PREVIEW_AND_RAW_CAPABILITY_STATE
     * No manufacturer/model gates. Healthy sessions retain the exact 26554 topology. A session
     * that reports configured + repeating but produces no CaptureResult/SurfaceTexture frame is
     * first rebuilt PREVIEW-ONLY. Once real preview flow is proven, the desired full topology is
     * retried exactly once. If that retry kills flow again, return to preview-only and stop there:
     * never loop the failing topology and never sacrifice a working viewfinder for RAW readiness.
     * Cameras without a usable RAW output keep preview alive but cannot enter Iris RAW Motion/Night.
     */
    private static final int IRIS_26555_RECOVERY_NONE = 0;
    private static final int IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP = 1;
    private static final int IRIS_26555_RECOVERY_FULL_TOPOLOGY_RETRY = 2;
    private static final int IRIS_26555_RECOVERY_PREVIEW_ONLY_FALLBACK = 3;
    private volatile int mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_NONE;
    private volatile boolean mIris26555RawStreamAvailable = true;
    private static final long IRIS_26548_POST_OPEN_HEALTH_TIMEOUT_MS = 3500L;
    private final Map<CameraCaptureSession, IrisCameraRoute> mIrisSessionRoutes =
            Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private volatile boolean mIrisZoomCurtainClosed = false;
    private volatile long mIrisZoomCurtainGeneration = 0L;
    private static final long IRIS_26527_CURTAIN_FAILSAFE_MS = 1600L;

    private final CameraDevice.StateCallback mStateCallback = new CameraDevice.StateCallback() {

        @Override
        public void onOpened(@NonNull CameraDevice cameraDevice) {
            // This method is called when the camera is opened.  We start camera preview here.
            mCameraOpenCloseLock.release();
            if (iris26684BlockLegacyCameraForSpektra("legacy_onOpened")) {
                Log.w(TAG, "IRIS_26684_SPEKTRA_CLOSE_RACED_LEGACY_OPEN camera=" + cameraDevice.getId());
                cameraDevice.close();
                mCameraDevice = null;
                return;
            }
            mCameraDevice = cameraDevice;
            Log.i(TAG, "IRIS_26548_CAMERA_ON_OPENED generation=" + mIris26548CameraHealthGeneration
                    + " camera=" + cameraDevice.getId());
            iris26548SchedulePostOpenHealthCheck(cameraDevice);
            IrisCameraRoute route = mIrisOpeningRoute;
            if (route != null && !route.openedDeviceId.equals(cameraDevice.getId())) {
                Log.e(TAG, "IRIS_26527_CAMERA_ROUTE_MISMATCH expected="
                        + route.openedDeviceId + " actual=" + cameraDevice.getId());
            }
            mImageSaver = new ImageSaver(cameraEventsListener);
            createCameraPreviewSession(false);
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice cameraDevice) {
            Log.e(TAG, "IRIS_26548_CAMERA_ON_DISCONNECTED generation="
                    + mIris26548CameraHealthGeneration + " camera=" + cameraDevice.getId());
            mCameraOpenCloseLock.release();
            cameraDevice.close();
            mCameraDevice = null;
        }

        @Override
        public void onError(@NonNull CameraDevice cameraDevice, int error) {
            Log.e(TAG, "IRIS_26548_CAMERA_ON_ERROR generation="
                    + mIris26548CameraHealthGeneration + " camera=" + cameraDevice.getId()
                    + " error=" + error);
            mCameraOpenCloseLock.release();
            cameraDevice.close();
            mCameraDevice = null;
            showToast("onError() : cameraDevice = [" + cameraDevice + "], error = [" + error + "]");
            Log.d(TAG, "onError() : cameraDevice = [" + cameraDevice + "], error = [" + error + "]");
        }
    };
    /**
     * {@link TextureView.SurfaceTextureListener} handles several lifecycle events on a
     * {@link TextureView}.
     */
    public final TextureView.SurfaceTextureListener mSurfaceTextureListener
            = new TextureView.SurfaceTextureListener() {

        @Override
        public void onSurfaceTextureAvailable(@NonNull SurfaceTexture texture, int width, int height) {
            try {
                if (iris26684BlockLegacyCameraForSpektra("surface_available")) return;
                mIris26548ConsecutiveHealthRecoveries = 0;
                mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_NONE;
                iris26548BeginCameraHealthGeneration("surface_available");
                Log.i(TAG, "IRIS_26548_PREVIEW_SURFACE_AVAILABLE width=" + width + " height=" + height);
                Log.i(TAG, "IRIS_26553_PREVIEW_DIAG_SURFACE_AVAILABLE manufacturer="
                        + Build.MANUFACTURER + " model=" + Build.MODEL
                        + " view=" + mTextureView.getWidth() + "x" + mTextureView.getHeight()
                        + " alpha=" + mTextureView.getAlpha() + " visibility=" + mTextureView.getVisibility()
                        + " surfaceTexture=" + System.identityHashCode(texture));
                /* IRIS_26527_SINGLE_ROUTE_AUTHORITY_SURFACE */
                IrisCameraRoute route = iris26527ResolveRoute(PhotonCamera.getSettings().mCameraID);
                mIrisOpeningRoute = route;
                iris26527ApplyRouteToLegacyFields(route);
                CameraCharacteristics chars = mCameraCharacteristics;
                if (chars == null) {
                    Log.e(TAG, "No characteristics for resolved route " + route);
                    showToast("No camera characteristics for selected lens");
                    return;
                }
                Size optimal = getPreviewOutputSize(getSafeDisplay(), chars,
                        PhotonCamera.getSettings().selectedMode);
                openCamera(optimal.getWidth(), optimal.getHeight());
            } catch (Exception e){
                Log.e(TAG,Log.getStackTraceString(e));
                showToast("Error onSurfaceTextureAvailable:"+e.getLocalizedMessage());
            }
        }

        @Override
        public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture texture, int width, int height) {
            Log.d(TAG, " CHANGED SIZE:" + width + ' ' + height);
            configureTransform(width, height);
        }

        @Override

        public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture texture) {
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(@NonNull SurfaceTexture texture) {
        }

    };
    /* IRIS_26715_IDLE_PIPELINE_PREWARM
     * Move first-use Sabre shader compile/link cost into low-priority camera idle time. This is
     * best-effort only: it never blocks shutter, never owns preview/capture state, and failure
     * leaves the exact 26714 processing path unchanged.
     */
    private void scheduleMotion26715IdlePipelinePrewarm() {
        if (iris26975CSelectedForCapture()) return;
        if (!isZslMode() || PhotonCamera.getSettings().selectedMode != CameraMode.MOTION
                || !mMotion26715IdlePrewarmScheduled.compareAndSet(false, true)) return;
        Thread worker = new Thread(() -> {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                // Allow the HAL preview/ring to establish before spending background GPU compile work.
                android.os.SystemClock.sleep(1400L);
                for (int attempt = 0; attempt < 12; attempt++) {
                    int iris26715Shakiness = 0;
                    try {
                        if (PhotonCamera.getGyro() != null) {
                            iris26715Shakiness = Math.max(0,
                                    PhotonCamera.getGyro().getFilteredShakiness());
                        }
                    } catch (Exception ignored) {}
                    final boolean iris26715CameraSettled = PhotonCamera.getGyro() == null
                            || iris26715Shakiness <= MOTION_26714_STATIONARY_SHAKINESS_THRESHOLD;
                    if (!mZslCapturing && !CaptureController.isProcessing && !burst
                            && iris26715CameraSettled
                            && mCameraDevice != null && mCaptureSession != null) {
                        /* IRIS_26868_B_IDLE_NO_SABRE_PREWARM
                         * This is an optimization hint from the current per-lens preference,
                         * never the shutter-frozen routing authority. B's native RAWR GPU
                         * device/pipelines are currently JNI-run owned, so warming a
                         * throwaway Vulkan device would provide no first-shot benefit.
                         * Until a persistent synchronization-safe native owner exists,
                         * deliberately skip idle GPU warming for B. A keeps the exact
                         * proven 26715 Sabre warmup; preview/ZSL are never stopped. */
                        final boolean iris26868BSelected =
                                com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                                        com.particlesdevs.photoncamera.app.PhotonCamera.getApplicationContextStatic(),
                                        physicalID,
                                        com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID())
                                == com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855;
                        if (iris26868BSelected || iris26975CSelectedForCapture() || iris26983COnSelected()) {
                            // A must remain free to prewarm after a B-to-A settings change.
                            mMotion26715IdlePrewarmScheduled.set(false);
                            Log.i(TAG, "IRIS_26868_IDLE_NATIVE_B_PREWARM skipped=no_persistent_native_device "
                                    + "sabrePrograms=false zslUntouched=true captureMathChanged=false");
                            return;
                        }
                        boolean success = com.particlesdevs.photoncamera.processing.processor
                                .PhotonMotionMgc1271Bridge.prewarmCapturePrograms();
                        Log.i(TAG, "IRIS_26715_IDLE_PIPELINE_PREWARM success=" + success
                                + " attempt=" + attempt + " captureMathChanged=false");
                        return;
                    }
                    android.os.SystemClock.sleep(350L);
                }
                Log.i(TAG, "IRIS_26715_IDLE_PIPELINE_PREWARM skipped=busy captureMathChanged=false");
                mMotion26715IdlePrewarmScheduled.set(false);
            } catch (Throwable t) {
                Log.w(TAG, "IRIS_26715_IDLE_PIPELINE_PREWARM failure="
                        + t.getClass().getSimpleName());
                mMotion26715IdlePrewarmScheduled.set(false);
            }
        }, "Iris26715IdlePrewarm");
        worker.start();
    }

    public CaptureController(Activity activity, ExecutorService processExecutor, CameraEventsListener cameraEventsListener,
            SpektraModeController.Host spektraHost) {
        if(PhotonCamera.getSettings().previewFormat != 0) {
            mPreviewTargetFormat = PhotonCamera.getSettings().previewFormat;
        } else {
            mPreviewTargetFormat = ImageFormat.JPEG;
        }
        this.activity = activity;
        this.cameraEventsListener = cameraEventsListener;
        this.mTextureView = activity.findViewById(R.id.texture);
        this.mCameraManager = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
        this.mCameraManager2 = new CameraManager2(mCameraManager, PhotonCamera.getInstance(activity).getSettingsManager());
        PreferenceKeys.addIds(mCameraManager2.getCameraIdList());

        this.processExecutor = processExecutor;
        this.spektraModeController = new SpektraModeController(activity, cameraEventsListener, spektraHost);
        this.paramController = new ParamController(this);

        this.fillInCameraCharacteristics();
    }

    /* IRIS_26608_CURRENT_FRAGMENT_PREVIEW_VIEW_AUTHORITY
     * The controller must bind to the GLPreview owned by the exact current Fragment view.
     * Activity.findViewById can resolve a stale sibling during overlapping Fragment teardown;
     * resumeCamera must never manufacture a detached GLPreview as a fallback. */
    public void bindPreviewTextureView(@NonNull GLPreview previewView) {
        this.mTextureView = previewView;
        Log.i(TAG, "IRIS_26608_PREVIEW_VIEW_BOUND identity="
                + System.identityHashCode(previewView)
                + " attached=" + previewView.isAttachedToWindow());
    }

    // IRIS_26681_SPEKTRA_PREVIEW_SURFACE_BINDING
    public void bindSpektraPreviewSurface(@NonNull VulkanRawPreviewView previewView,
            @NonNull LifecycleOwner lifecycleOwner) {
        spektraModeController.bindPreviewSurface(previewView, lifecycleOwner);
        Log.i(TAG, "IRIS_26687_SPEKTRA_PREVIEW_SURFACE_BOUND identity="
                + System.identityHashCode(previewView));
    }

    public SpektraModeController getSpektraModeController() { return spektraModeController; }

    public void shutdownSpektraMode() { spektraModeController.shutdown(); }

    public boolean isSpektraModeActive() {
        return getAuthoritativeCameraMode() == CameraMode.SPEKTRA;
    }

    // IRIS_26683_SINGLE_MODE_AUTHORITY
    // CAMERA_MODE is the durable authority; Settings.selectedMode and CameraFragment.mSelectedMode
    // are synchronized mirrors. Every camera-owner entry point resolves through this function so
    // a visual mode can never silently execute another capture owner again.
    public CameraMode getAuthoritativeCameraMode() {
        final CameraMode persisted = CameraMode.valueOf(PreferenceKeys.getCameraModeOrdinal());
        final CameraMode cached = PhotonCamera.getSettings().selectedMode;
        if (cached != persisted) {
            Log.e(TAG, "IRIS_26683_MODE_AUTHORITY_REPAIR cached=" + cached + " persisted=" + persisted);
            PhotonCamera.getSettings().selectedMode = persisted;
        }
        if (CameraFragment.mSelectedMode != persisted) CameraFragment.mSelectedMode = persisted;
        return persisted;
    }

    /** Spektra owns Camera2 exclusively; legacy Iris may remain a UI surface but never open a camera. */
    private boolean iris26684BlockLegacyCameraForSpektra(String entryPoint) {
        final CameraMode mode = getAuthoritativeCameraMode();
        final boolean ownerActive = spektraModeController != null && spektraModeController.isActive();
        if (mode == CameraMode.SPEKTRA || ownerActive) {
            Log.i(TAG, "IRIS_26684_SPEKTRA_LEGACY_CAMERA_BLOCK entry=" + entryPoint
                    + " mode=" + mode + " ownerActive=" + ownerActive
                    + " ownerState=" + (spektraModeController == null ? "null" : spektraModeController.debugStatus()));
            return true;
        }
        return false;
    }

    public void commitCameraModeForTransition(@NonNull CameraMode mode) {
        PreferenceKeys.setCameraModeOrdinal(mode.ordinal());
        PhotonCamera.getSettings().selectedMode = mode;
        CameraFragment.mSelectedMode = mode;
        final CameraMode persisted = CameraMode.valueOf(PreferenceKeys.getCameraModeOrdinal());
        if (persisted != mode || PhotonCamera.getSettings().selectedMode != mode) {
            throw new IllegalStateException("Camera mode authority commit failed: " + mode);
        }
        Log.i(TAG, "IRIS_26683_MODE_AUTHORITY_COMMITTED mode=" + mode);
    }

    /**
     * Fills in {@link CaptureController#mCameraCharacteristicsMap} that is used in
     * {@link CaptureController#UpdateCameraCharacteristics}.
     */
    private void fillInCameraCharacteristics() {
        try {
            String[] cameraIds = mCameraManager2.getCameraIdList();
            for (String cameraId : cameraIds) {
                String physicalID = cameraId;
                if(cameraId.contains("-")){
                    physicalID = cameraId.split("-")[1];
                }
                mCameraCharacteristicsMap.put(physicalID, mCameraManager.getCameraCharacteristics(physicalID));
            }
        } catch (CameraAccessException cameraAccessException) {
            // Should not be possible to get here but anyway
            cameraAccessException.printStackTrace();
            showToast("Failed to fetch camera characteristics: " + cameraAccessException.getLocalizedMessage());
        }

    }

    public ParamController getParamController() {
        return paramController;
    }

    public static int getTargetFormat() {
        return mTargetFormat;
    }

    public static void setTargetFormat(int targetFormat) {
        mTargetFormat = targetFormat;
    }

    /**
     * Given {@code choices} of {@code Size}s supported by a camera, choose the smallest one that
     * is at least as large as the respective texture view size, and that is at most as large as the
     * respective max size, and whose aspect ratio matches with the specified value. If such size
     * doesn't exist, choose the largest one that is at most as large as the respective max size,
     * and whose aspect ratio matches with the specified value.
     *
     * @param choices           The list of sizes that the camera supports for the intended output
     *                          class
     * @param textureViewWidth  The width of the texture view relative to sensor coordinate
     * @param textureViewHeight The height of the texture view relative to sensor coordinate
     * @param maxWidth          The maximum width that can be chosen
     * @param maxHeight         The maximum height that can be chosen
     * @param aspectRatio       The aspect ratio
     * @return The optimal {@code Size}, or an arbitrary one if none were big enough
     */
    private static Size chooseOptimalSize(Size[] choices, int textureViewWidth,
                                          int textureViewHeight, int maxWidth, int maxHeight, Size aspectRatio) {

        // Collect the supported resolutions that are at least as big as the preview Surface
        List<Size> bigEnough = new ArrayList<>();
        // Collect the supported resolutions that are smaller than the preview Surface
        List<Size> notBigEnough = new ArrayList<>();
        int targetWidth = aspectRatio.getWidth();
        int targetHeight = aspectRatio.getHeight();
        for (Size option : choices) {
            int width = option.getWidth();
            int height = option.getHeight();
            boolean isAspectRatioMatching = (height * targetWidth == width * targetHeight);

            if (width <= maxWidth && height <= maxHeight && isAspectRatioMatching) {
                if (width >= textureViewWidth && height >= textureViewHeight) {
                    bigEnough.add(option);
                } else {
                    notBigEnough.add(option);
                }
            }
        }

        // Pick the smallest of those big enough.
        // If there is no one big enough, pick the largest of those not big enough.
        if (!bigEnough.isEmpty()) {
            return Collections.min(bigEnough, new CompareSizesByArea());
        } else if (!notBigEnough.isEmpty()) {
            return Collections.max(notBigEnough, new CompareSizesByArea());
        } else {
            Log.e(TAG, "Couldn't find any suitable preview size");
            return choices[0];
        }
    }

    private Size getCameraOutputSize(Size[] sizes) {
        if (sizes != null) {
            if (sizes.length > 0) {
                Arrays.sort(sizes, new CompareSizesByArea());

                int largestSizeIdx = sizes.length - 1;
                int largestSizeArea = sizes[largestSizeIdx].getWidth() * sizes[largestSizeIdx].getHeight();

                if (largestSizeArea <= ResolutionSolution.highRes) {
                    target = sizes[largestSizeIdx];
                    return target;
                } else if (sizes.length > 1) {
                    target = sizes[largestSizeIdx - 1];
                    return target;
                }
            }
        }
        return null;
    }

    /**
     * For test method {@link CaptureController#getCameraOutputSize(Size[])}
     */
    @TestOnly
    private static Size getCameraOutputSizeTest(Size[] sizes) {
        if (sizes != null) {
            if (sizes.length > 0) {
                Arrays.sort(sizes, new CompareSizesByArea());

                int largestSizeIdx = sizes.length - 1;
                int largestSizeArea = sizes[largestSizeIdx].getWidth() * sizes[largestSizeIdx].getHeight();

                if (largestSizeArea <= ResolutionSolution.highRes) {
                    return sizes[largestSizeIdx];
                } else if (sizes.length > 1) {
                    return sizes[largestSizeIdx - 1];
                }
            }
        }
        return null;
    }

    private Size getCameraOutputSize(Size[] sizes, Size previewSize) {
        if (sizes == null || sizes.length == 0) return previewSize;

        Arrays.sort(sizes, new CompareSizesByArea());
        int largestSizeIdx = sizes.length - 1;
        int largestSizeArea = sizes[largestSizeIdx].getWidth() * sizes[largestSizeIdx].getHeight();

        if (PhotonCamera.getSettings().QuadBayer) {
            target = sizes[largestSizeIdx];
            Rect preCorrectionActiveArraySize = mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE);
            Rect activeArraySize = mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (preCorrectionActiveArraySize != null && activeArraySize != null) {
                double k = (double) (target.getHeight()) / activeArraySize.bottom;
                mul(preCorrectionActiveArraySize, k);
                mul(activeArraySize, k);
                CameraReflectionApi.set(mCameraCharacteristics, CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE, activeArraySize);
                CameraReflectionApi.set(mCameraCharacteristics, CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE, preCorrectionActiveArraySize);
            }
            return target;
        }

        int[] preferred = PhotonCamera.getSpecificSensor().selectedSensorSpecifics.preferredResolution;
        if (preferred != null && preferred.length >= 2) {
            for (Size size : sizes) {
                if (size.getWidth() == preferred[0] && size.getHeight() == preferred[1]) {
                    target = size;
                    return target;
                }
            }
        }

        if (largestSizeArea <= ResolutionSolution.highRes) {
            target = sizes[largestSizeIdx];
            return target;
        } else if (sizes.length > 1) {
            target = sizes[largestSizeIdx - 1];
            return target;
        }
        return previewSize;
    }

    /**
     * For test method {@link CaptureController#getCameraOutputSize(Size[], Size)}
     */
    @TestOnly
    private static Size getCameraOutputSizeTest(Size[] sizes, Size previewSize) {
        if (sizes == null || sizes.length == 0) return previewSize;

        Size temp = null;

        Arrays.sort(sizes, new CompareSizesByArea());
        int largestSizeIdx = sizes.length - 1;
        int largestSizeArea = sizes[largestSizeIdx].getWidth() * sizes[largestSizeIdx].getHeight();

        if (largestSizeArea <= ResolutionSolution.highRes || PhotonCamera.getSettings().QuadBayer) {
            temp = sizes[largestSizeIdx];
            if (PhotonCamera.getSettings().QuadBayer) {
                Rect preCorrectionActiveArraySize = mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE);
                Rect activeArraySize = mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);

                if (preCorrectionActiveArraySize != null && activeArraySize != null) {
                    double k = (double) (temp.getHeight()) / activeArraySize.bottom;
                    mulForTest(preCorrectionActiveArraySize, k);
                    mulForTest(activeArraySize, k);
                    CameraReflectionApi.set(mCameraCharacteristics, CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE, activeArraySize);
                    CameraReflectionApi.set(mCameraCharacteristics, CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE, preCorrectionActiveArraySize);
                }
            }
            return temp;
        } else if (sizes.length > 1) {
            temp = sizes[largestSizeIdx - 1];
            return temp;
        }
        return previewSize;
    }

    /**
     * Sets up member variables related to camera.
     *
     * @param width  The width of available size for camera preview
     * @param height The height of available size for camera preview
     */
    private void setUpCameraOutputs(int width, int height) {
        try {
            mPreviewWidth = width;
            mPreviewHeight = height;
            /* IRIS_26527_SINGLE_ROUTE_AUTHORITY_SETUP */
            IrisCameraRoute route = iris26527ResolveRoute(PhotonCamera.getSettings().mCameraID);
            mIrisOpeningRoute = route;
            iris26527ApplyRouteToLegacyFields(route);
            //Thread thr = new Thread(mImageSaver);
            //thr.start();
        } catch (Exception e) {
            // Currently an NPE is thrown when the Camera2API is used but not supported on the
            // device this code runs.
            Log.e(TAG, Log.getStackTraceString(e));
            showToast(activity.getString(R.string.camera_error));
            //cameraEventsListener.onError(R.string.camera_error);
        }
    }

    /**
     * Closes the current {@link CameraDevice}.
     */
    public void closeCamera() {
        iris26983RetireDirectPreview();
        com.hinnka.mycamera.processor.experimentc.Iris26977CDonorPrewarm.cancel();
        final boolean spektraSelected = getAuthoritativeCameraMode() == CameraMode.SPEKTRA;
        if (spektraModeController.isActive() || spektraSelected) {
            spektraModeController.exitForModeHandoff();
            Log.i(TAG, "IRIS_26687_SPEKTRA_CLOSE_DELEGATE selected=" + spektraSelected
                    + " retired=true");
            if (spektraSelected) return;
        }
        try {
            mCameraOpenCloseLock.acquire();
            final com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession c =
                    mIris26972CShutterSession;
            mIris26972CShutterSession = null;
            synchronized(mZslBufferLock) {
                ++mIris26976CAdmissionGeneration;
                if (mIris26977CPendingPreview != null && !mIris26977CPendingPreview.isTransferred()) mIris26977CPendingPreview.close();
                mIris26977CPendingPreview = null;
                mIris26976CCaptureAdmission=false;
                mIris27062SnapshotPinned=false;
                mIris26980CWaitingForLock=false;
                mIris26976CLockedPreviewRequest=null;
                mIris26979CTouchUpdate=false;
                mIris26988CPreview.reset();
                mIris26980CTouchRegion=null;
                iris26980CClearReferenceLocked();
                mIris26979CTracking.reset();
                iris26975CClearOwnZslLocked();
            }
            mIris26975CProvenMeterRequest = null;
            mIris26975CLatestMeterResult = null;
            mIris26996CConfirmedMeter = null;
            mIris26975CProvenRawPreviewRequest = null;
            if (c != null) {
                try {
                    if (iris26978CFinishUi(c)) {
                        try { cameraEventsListener.onCaptureSequenceCompleted(null); }
                        finally { cameraEventsListener.onProcessingFinished("Experiment C capture cancelled"); }
                    }
                } catch (RuntimeException uiError) {
                    Log.e(TAG, "IRIS_26978_C_CLOSE_UI", uiError);
                } finally { c.close(); }
            }
            final android.os.HandlerThread cRawThread = mIris26974CRawCallbackThread;
            mIris26974CRawCallbackThread = null;
            if (cRawThread != null) {
                // When teardown preserves the reader during other processing,
                // never leave its listener targeting a retired C thread.
                if (mImageReaderRaw != null && mImageReaderRaw != mIris27003RetiredCReader && mBackgroundHandler != null) {
                    try { mImageReaderRaw.setOnImageAvailableListener(
                            mOnRawImageAvailableListener, mBackgroundHandler); }
                    catch (IllegalStateException ignored) { /* reader already closed */ }
                }
                cRawThread.quitSafely();
                Log.i(TAG, "IRIS_26974_C_RAW_IO_THREAD_RELEASED reason=camera_close");
            }
            if (null != mCaptureSession) {
                mCaptureSession.close();
                mCaptureSession = null;
            }
            if (null != mCameraDevice) {
                mCameraDevice.close();
                mCameraDevice = null;
            }
            if (null != mImageReaderPreview) {
                if (!isProcessing) {
                    mImageReaderPreview.close();
                    mImageReaderPreview = null;
                }
                if (!isProcessing && mImageReaderRaw != null) {
                    mImageReaderRaw.close();
                    mImageReaderRaw = null;
                }
            }
            if (null != mMediaRecorder) {
                mMediaRecorder.release();
                mMediaRecorder = null;
            }
            if (surface != null) {
                surface.release();
                surface = null;
            }
            mState = STATE_CLOSED;
        } catch (InterruptedException e) {
            throw new RuntimeException("Interrupted while trying to lock camera closing.", e);
        } finally {
            mCameraOpenCloseLock.release();
        }
    }

    /**
     * Starts a background thread and its {@link Handler}.
     */
    public void startBackgroundThread() {
        if (mBackgroundThread == null) {
            mBackgroundThread = new HandlerThread("CameraBackground");
            mBackgroundThread.start();
            mBackgroundHandler = new Handler(mBackgroundThread.getLooper());
            Log.d(TAG, "startBackgroundThread() called from \"" + Thread.currentThread().getName() + "\" Thread");
        }
        //mBackgroundHandler.post(mImageSaver);
    }

    /**
     * Stops the background thread and its {@link Handler}.
     */
    public void stopBackgroundThread() {
        if (mBackgroundThread == null)
            return;
        mBackgroundThread.quitSafely();
        try {
            mBackgroundThread.join();
            mBackgroundThread = null;
            mBackgroundHandler = null;
            Log.d(TAG, "stopBackgroundThread() called from \"" + Thread.currentThread().getName() + "\" Thread");
        } catch (InterruptedException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

//    public void rebuildPreview() {
//        try {
////            mCaptureSession.stopRepeating();
//            mCaptureSession.setRepeatingRequest(mPreviewRequest, mCaptureCallback, mBackgroundHandler);
//        } catch (CameraAccessException e) {
//            Log.e(TAG, Log.getStackTraceString(e));
//        }
//    }

    private Range<Integer> getSelectedFpsRange() {
        switch (PhotonCamera.getSettings().fpsMode) {
            case 1: return new Range<>(24, 24);
            case 2: return new Range<>(30, 30);
            case 3: return new Range<>(60, 60);
            default: return FpsRangeAuto;
        }
    }

    private Range<Integer> chooseMotionUnifiedFpsRange(long exposureNs) {
        final int targetFps = exposureNs > 34_000_000L ? 15 : 30;
        Range<Integer>[] ranges = mCameraCharacteristics == null ? null
                : mCameraCharacteristics.get(
                        CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null || ranges.length == 0) {
            return new Range<>(targetFps, targetFps);
        }

        Range<Integer> containing = null;
        int containingScore = Integer.MAX_VALUE;
        for (Range<Integer> range : ranges) {
            int lower = range.getLower();
            int upper = range.getUpper();
            if (lower == targetFps && upper == targetFps) {
                return range;
            }
            if (lower <= targetFps && upper >= targetFps) {
                int score = (upper - lower) * 100
                        + Math.abs(upper - targetFps)
                        + Math.abs(lower - targetFps);
                if (score < containingScore) {
                    containing = range;
                    containingScore = score;
                }
            }
        }
        return containing == null
                ? new Range<>(targetFps, targetFps)
                : containing;
    }
    private void clearMotionUnifiedBuffer() {
        synchronized (mZslBufferLock) {
            while (!mZslRingBuffer.isEmpty()) {
                Image image = mZslRingBuffer.pollFirst();
                if (image != null) image.close();
            }
            mZslResultMap.clear();
            iris26975CClearOwnZslLocked();
        }
    }

    private boolean motionExposureMatches(TotalCaptureResult result) {
        if (result == null || mMotionUnifiedExposureNs <= 0L
                || mMotionUnifiedIso <= 0) return false;
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        if (exposure == null || iso == null) return false;
        /*
         * IRIS_26379_UNIFIED_EXPOSURE_EQUIVALENCE
         * One definition of "same actual exposure" for short Motion RAWs.
         */
        long exposureTolerance =
                iris26378MotionExposureToleranceNs(
                        mMotionUnifiedExposureNs,
                        exposure);
        int isoTolerance = Math.max(2, mMotionUnifiedIso / 10);
        return Math.abs(exposure - mMotionUnifiedExposureNs)
                        <= exposureTolerance
                && Math.abs(iso - mMotionUnifiedIso) <= isoTolerance;
    }

    /*
     * IRIS_26368_MOTION_ADAPTIVE_AE_BIAS
     *
     * System/HAL AE remains fully enabled. This helper never sets
     * SENSOR_EXPOSURE_TIME or SENSOR_SENSITIVITY.
     *
     * 26367 controls:
     * - good bright HDR control: ~2.72 ms / ISO 50 -> no intervention
     * - problematic direct-bright scenes: ~0.11-0.50 ms / ISO 50
     * - genuine low light: ~30-40 ms / ISO ~3200 -> no intervention
     */
    /*
     * IRIS_26377_BLACK_FLOOR_CAPTURE_BIAS
     *
     * Evidence-informed extension of 26368. System AE stays ON.
     * The goal is to acquire photons instead of digitally lifting RAW-floor
     * emptiness. This remains bounded and applies only through the existing
     * short-shutter + low-ISO confidence gates.
     */
    private static final float MOTION_26368_AE_MAX_EXTRA_EV = 0.80f;
    private static final long MOTION_26368_AE_FULL_NS = 600000L;
    private static final long MOTION_26368_AE_ZERO_NS = 2000000L;
    private static final int MOTION_26368_AE_FULL_ISO = 70;
    private static final int MOTION_26368_AE_ZERO_ISO = 220;
    /*
     * IRIS_26378_ACTUAL_READY_PREBUFFER
     *
     * Keep the 26377 +0.80 EV ceiling unchanged. Reduce only the response
     * latency so the continuously running RAW ring reaches the already
     * requested exposure state sooner after framing changes.
     */
    private static final int MOTION_26368_AE_CONFIRM_FRAMES = 6;
    private static final long MOTION_26368_AE_MIN_UPDATE_MS = 400L;

    private boolean mMotion26368AeBaseReady = false;
    private int mMotion26368AeBaseSteps = 0;
    private int mMotion26368AeAppliedExtraSteps = 0;
    private int mMotion26368AeCandidateExtraSteps = 0;
    private int mMotion26368AeCandidateFrames = 0;
    private long mMotion26368AeLastUpdateMs = 0L;

    /*
     * IRIS_26380_RAW_CAPTURE_QUALITY
     * Sparse evidence from the same live RAW stream Motion captures.
     */
    private volatile long mMotion26380RawSignalTimestampNs = 0L;
    private volatile float mMotion26380RawFloorFraction = Float.NaN;
    private volatile float mMotion26380RawShadowFraction = Float.NaN;
    private volatile float mMotion26380RawHighlightFraction = Float.NaN;
    private volatile float mMotion26380RawMeanSignal = Float.NaN;
    private volatile int mMotion26380RawSampleCount = 0;

    /* IRIS_26678_TIMESTAMP_OWNED_ROW_FLICKER_EVIDENCE
     * Equal Camera2 exposure metadata does not guarantee equal physical illumination under
     * mains/PWM lighting. Reuse the existing sparse RAW read-only path to fit only a coherent
     * row-periodic illumination component. The detector never writes HAL AE or preview requests.
     * Evidence is timestamp-owned so preview and the frozen NORMAL batch can consume only the
     * physical frame that produced it.
     */
    private static final int MOTION_26678_FLICKER_HISTORY = 64;
    private static final int MOTION_26678_FLICKER_BLOCKS = 4;
    private static final int MOTION_26678_FLICKER_MAX_ROWS = 48;
    private static final int MOTION_26678_FLICKER_MIN_ROWS = 18;
    private static final int MOTION_26678_FLICKER_MAX_HARMONIC = 6;
    private static final float MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE = 0.025f;
    private static final float MOTION_26678_FLICKER_BLOCK_MIN_LOG_AMPLITUDE = 0.012f;
    private static final float MOTION_26678_FLICKER_MAX_LOG_CORRECTION = 0.12f;
    private static final float MOTION_26678_FLICKER_PHASE_DRIFT_MIN = 0.003f;
    private static final float MOTION_26678_FLICKER_PHASE_DRIFT_MAX = 0.65f;
    private static final long MOTION_26678_PREVIEW_EVIDENCE_MAX_AGE_NS = 45_000_000L;
    private static final long MOTION_26678_MAX_EXPOSURE_NS = 10_500_000L;
    private final Object mMotion26678FlickerLock = new Object();
    private final long[] mMotion26678FlickerTimestampNs = new long[MOTION_26678_FLICKER_HISTORY];
    private final int[] mMotion26678FlickerHarmonic = new int[MOTION_26678_FLICKER_HISTORY];
    private final int[] mMotion26678FlickerCoherentBlocks = new int[MOTION_26678_FLICKER_HISTORY];
    private final float[] mMotion26678FlickerA = new float[MOTION_26678_FLICKER_HISTORY];
    private final float[] mMotion26678FlickerB = new float[MOTION_26678_FLICKER_HISTORY];
    private final float[] mMotion26678FlickerAmplitude = new float[MOTION_26678_FLICKER_HISTORY];
    private final float[] mMotion26678FlickerStrength = new float[MOTION_26678_FLICKER_HISTORY];
    /* Reused RAW-callback scratch: zero per-frame heap churn on the live preview stream. */
    private final double[][] mMotion26678BlockSums =
            new double[MOTION_26678_FLICKER_BLOCKS][MOTION_26678_FLICKER_MAX_ROWS];
    private final int[][] mMotion26678BlockCounts =
            new int[MOTION_26678_FLICKER_BLOCKS][MOTION_26678_FLICKER_MAX_ROWS];
    private final double[][] mMotion26678BlockProfiles =
            new double[MOTION_26678_FLICKER_BLOCKS][MOTION_26678_FLICKER_MAX_ROWS];
    private final boolean[] mMotion26678ValidBlock = new boolean[MOTION_26678_FLICKER_BLOCKS];
    private final double[] mMotion26678GlobalProfile = new double[MOTION_26678_FLICKER_MAX_ROWS];
    private final float[] mMotion26678FitScratch = new float[3];
    private int mMotion26678FlickerWriteIndex = 0;
    private long mMotion26678DetectorGeneration = Long.MIN_VALUE;
    private long mMotion26678DetectorExposureNs = 0L;
    private int mMotion26678DetectorIso = 0;
    private int mMotion26678PreviousHarmonic = 0;
    private float mMotion26678PreviousPhase = Float.NaN;
    private float mMotion26678PreviousAmplitude = 0.0f;
    private int mMotion26678PreviousPhaseDirection = 0;
    private int mMotion26678StableDriftFrames = 0;
    private volatile boolean mMotion26678FlickerActive = false;
    private volatile int mMotion26678ActiveHarmonic = 0;
    /* IRIS_26948_EXACT_B_ROW_FLICKER_FREQUENCY_AUTHORITY. Under detector lock.
     * Never turn a row harmonic into guessed 50/60Hz without actual Camera2
     * skew and repeated coherent RAW samples from this physical camera epoch. */
    private long mIris26948FlickerSampleTimestampNs = 0L;
    private double mIris26948FlickerSampleSpanFraction = Double.NaN;
    /* IRIS_26679_FLICKER_STATE_HYSTERESIS
     * 26678 could enter/exit on adjacent RAWs when one evidence frame narrowly missed coherence.
     * Require a stronger entry and four consecutive unsupported frames before exit. This changes
     * only observer state; shader math, HAL AE, capture exposure, and stored evidence stay 26678. */
    private static final int MOTION_26679_FLICKER_ENTER_DRIFT_FRAMES = 3;
    private static final int MOTION_26679_FLICKER_EXIT_MISS_FRAMES = 4;
    private int mMotion26679FlickerMissFrames = 0;

    /* IRIS_26723_INTELLIGENT_FLICKER_BATCH_GATE
     * 26720 correctly kept row-flicker correction out of RAW/preview pixels, but its later burst
     * attachment promoted every same-harmonic selected NORMAL to strength=1 once a single exact
     * frame became active. That could convert a brief detector activation into a whole-burst
     * confidence collapse. Correction is now OFF by default and becomes ACTIVE only when the
     * selected physical NORMAL burst itself proves sustained temporal phase drift. SUSPECT evidence
     * is diagnostic only. Active frames retain their measured detector strength; no frame is ever
     * retroactively promoted to full strength.
     */
    private static final int MOTION_26723_FLICKER_MIN_SELECTED_CANDIDATES = 3;
    private static final int MOTION_26723_FLICKER_MIN_SELECTED_ACTIVE_FRAMES = 2;
    private static final int MOTION_26723_FLICKER_MIN_PHASE_TRANSITIONS = 2;
    private volatile String mMotion26723FlickerBatchState = "OFF";
    private volatile int mMotion26723FlickerCandidateNormals = 0;
    private volatile int mMotion26723FlickerActiveMeasuredNormals = 0;
    private volatile int mMotion26723FlickerPhaseTransitions = 0;
    private volatile float mMotion26723FlickerAppliedStrengthMean = 0.0f;
    private volatile float mMotion26723FlickerAppliedStrengthMax = 0.0f;

    /* IRIS_26608_UNIVERSAL_HDR_DYNAMIC_RANGE_TRIGGER
     * SHORT is an HDR exposure, not only a near-sensor-white rescue. The live RAW sampler keeps
     * robust distribution statistics in the already-proven 3x3 dithered read-only sampler so
     * capture can recognize when one NORMAL exposure cannot safely span useful darker and brighter
     * structure. The decision is exposure-domain only: no cloud/window/bulb/reflection classifier
     * exists. Quantiles reject isolated hot pixels, while 2-phase CFA cell counts require real
     * spatial/sensor structure and successive preview RAWs cover sparse-lattice holes.
     */
    private volatile float mMotion26608RawP50 = Float.NaN;
    private volatile float mMotion26608RawP90 = Float.NaN;
    private volatile float mMotion26608RawP99 = Float.NaN;
    private volatile float mMotion26608RawP995 = Float.NaN;
    private volatile float mMotion26608RawDynamicRangeEv = Float.NaN;
    private volatile int mMotion26608StructuredBrightCells = 0;
    private volatile int mMotion26608StructuredStrongBrightCells = 0;
    private volatile float mMotion26608StructuredPeakSecond = Float.NaN;
    private volatile boolean mMotion26608BroadHdrConflict = false;
    private volatile boolean mMotion26608MixedHdrConflict = false;
    private volatile boolean mMotion26608CompactHdrConflict = false;
    private volatile boolean mMotion26608CurrentHdrConflict = false;
    private volatile long mMotion26608RecentHdrConflictTimestampNs = 0L;
    private static final long MOTION_26608_HDR_CONFLICT_HOLD_NS = 500_000_000L;
    private static final int MOTION_26608_HISTOGRAM_BINS = 128;

    /*
     * IRIS_26661_GOOGLE_HDR_REFERENCE_EXPOSURE_OWNER
     *
     * Google HDR+ deliberately keeps its short/reference burst highlight-safe. 26658 already
     * changed the merge roles (ZSL reference + one longer shadow/SNR exposure), but deliberately
     * left ZSL exposure policy untouched. 26661 completes that acquisition contract without
     * reviving the old post-shutter HIGHLIGHT_SHORT frame:
     *
     *   - HAL AE stays ON.
     *   - only a negative AE-compensation offset is allowed;
     *   - the target is driven by fresh sensor-normalized RAW evidence, never scene semantics;
     *   - the already-applied offset is mathematically removed from the next RAW guide before
     *     solving, preventing a successful protection step from making the controller undo itself;
     *   - increases settle faster than releases and updates are cadence-limited to avoid the
     *     26412 preview-oscillation regression.
     */
    private static final float MOTION_26661_REFERENCE_HEADROOM_TARGET = 0.72f;
    private static final float MOTION_26661_HDR_MIN_PROTECTION_EV = 0.35f;
    private static final float MOTION_26661_CLIP_MIN_PROTECTION_EV = 0.70f;
    private static final float MOTION_26661_MAX_PROTECTION_EV = 1.50f;
    private static final int MOTION_26661_INCREASE_CONFIRM_FRAMES = 4;
    private static final int MOTION_26661_RELEASE_CONFIRM_FRAMES = 10;
    private static final long MOTION_26661_MIN_UPDATE_MS = 650L;
    /* IRIS_26676_SINGLE_STEP_HDR_ATTACK_OWNER
     * Increase keeps the proven four-frame fresh-RAW confirmation, but after confirmation it
     * applies the full bounded target in one request. The 650 ms cadence remains release-only. */
    private static final int MOTION_26662_AE_BASELINE_CONFIRM_FRAMES = 6;
    private static final int MOTION_26662_PREVIEW_RESULT_HISTORY = 16;
    private boolean mMotion26661ReferenceBaseReady = false;
    private int mMotion26661ReferenceBaseSteps = 0;
    private int mMotion26661ReferenceAppliedProtectionSteps = 0;
    private int mMotion26661ReferenceCandidateProtectionSteps = 0;
    private int mMotion26661ReferenceCandidateFrames = 0;
    private long mMotion26661ReferenceLastUpdateMs = 0L;
    private volatile float mMotion26661ReferenceAppliedProtectionEv = 0.0f;
    private int mMotion26662AeBaselineStableFrames = 0;
    private final Object mMotion26662PreviewResultLock = new Object();
    private final long[] mMotion26662PreviewResultTimestampNs =
            new long[MOTION_26662_PREVIEW_RESULT_HISTORY];
    private final float[] mMotion26662PreviewResultProtectionEv =
            new float[MOTION_26662_PREVIEW_RESULT_HISTORY];
    private int mMotion26662PreviewResultWriteIndex = 0;

    /* IRIS_26680_SCENE_INDEPENDENT_STABLE_PREVIEW_OWNER
     * HAL AE/AWB may converge while the physical camera is being reframed, then Iris latches
     * those HAL decisions once the phone is physically stationary. Scene-content motion (TV,
     * people, foliage, periodic LEDs) is deliberately not an unlock signal. Only sustained device
     * motion can release the latch for a real reframe. No manual shutter/ISO authority is added. */
    private static final int MOTION_26680_STABLE_CONFIRM_FRAMES = 6;
    private static final int MOTION_26680_REFRAME_GYRO_THRESHOLD = 70;
    private static final int MOTION_26680_REFRAME_CONFIRM_FRAMES = 3;
    private static final double MOTION_26680_STABLE_ENERGY_EV = 0.20;
    private boolean mMotion26680PreviewLatched = false;
    private boolean mMotion26680AeLockApplied = false;
    private boolean mMotion26680AwbLockApplied = false;
    private int mMotion26680StableFrames = 0;
    private int mMotion26680StationaryFrames = 0;
    private int mMotion26680ReframeMotionFrames = 0;
    private double mMotion26680LastExposureEnergy = Double.NaN;
    private long mMotion26680LatchGeneration = -1L;

    /* IRIS_26705_NORMAL_AE_SHORT_HEADROOM_OWNER
     * HAL/user AE remains the sole NORMAL exposure owner. RAW highlight evidence is read-only and
     * may deepen only the isolated post-shutter HIGHLIGHT_SHORT. This owner never writes
     * CONTROL_AE_EXPOSURE_COMPENSATION, so highlight protection cannot darken or ratchet NORMAL. */
    private static final float MOTION_26705_SHORT_EXTRA_MAX_EV = 2.5f;

    /*
     * IRIS_26662_FRAME_MATCHED_PREVIEW_PROTECTION
     * Preview compensation must describe the exposure of the SurfaceTexture frame being drawn,
     * never the newly requested AE offset. Record the compensation reported by each completed
     * Camera2 result and resolve it by sensor timestamp. This removes the 26661 request/result
     * phase error that visibly flashed the viewfinder before the sensor exposure had changed.
     */
    private void recordMotion26662PreviewProtection(
            long sensorTimestampNs, float protectionEv) {
        if (sensorTimestampNs <= 0L) return;
        synchronized (mMotion26662PreviewResultLock) {
            int slot = mMotion26662PreviewResultWriteIndex % MOTION_26662_PREVIEW_RESULT_HISTORY;
            mMotion26662PreviewResultTimestampNs[slot] = sensorTimestampNs;
            mMotion26662PreviewResultProtectionEv[slot] = Math.max(-MOTION_26709_MAX_RELATIVE_EV,
                    Math.min(MOTION_26709_MAX_RELATIVE_EV, protectionEv));
            mMotion26662PreviewResultWriteIndex++;
        }
    }

    /* IRIS_26663_STABLE_PREVIEW_METADATA_HANDOFF
     * A SurfaceTexture frame can arrive before its TotalCaptureResult callback. Missing metadata is
     * not evidence for zero protection: return NaN so the renderer holds the last confirmed actual
     * result until an exact timestamp is available. Capture exposure ownership is unchanged. */
    public float getMotion26663ReferencePreviewProtectionEv(long sensorTimestampNs) {
        /* IRIS_26713_PREVIEW_EXPOSURE_ISOLATION
         * Iris capture exposure is forbidden from affecting the visible viewfinder. 26708-style
         * HAL/System-AE presentation is therefore hard unity regardless of capture recipe state. */
        if (!iris26910PreserveBManualExposure()) return 0.0f;
        synchronized (mMotion26662PreviewResultLock) {
            for (int i = 0; i < MOTION_26662_PREVIEW_RESULT_HISTORY; i++) {
                if (mMotion26662PreviewResultTimestampNs[i] == sensorTimestampNs) {
                    return mMotion26662PreviewResultProtectionEv[i];
                }
            }
        }
        return Float.NaN;  // late metadata: renderer holds its last verified value
    }

    /* IRIS_26496_SPATIALLY_PERSISTENT_HIGHLIGHT_TRIGGER
     * A global clipped-pixel percentage misses tiny but visually dominant LEDs,
     * chandelier rims, flowers and window glints. Keep the per-frame sampler cheap,
     * but dither its coarse lattice over a 3x3 sequence and remember recent coherent
     * clipping. A single hot pixel cannot trigger this literal-loss path: either at least two
     * sampled physical phases clip in the frame or one sampled 2x2 CFA quad contains
     * two clipped phases. 26608 adds a separate robust dynamic-range trigger; once acquired,
     * SHORT shares the common Sabre accumulator and remains protected by ordinary/source-clipped
     * weighting rather than receiving a private compositor.
     */
    private volatile int mMotion26496RawHighlightSampleCount = 0;
    private volatile int mMotion26496RawCoherentHighlightCells = 0;
    private volatile int mMotion26496RawPeakQuadHighlightPhases = 0;
    private volatile int mMotion26496RawDitherIndex = 0;
    private volatile long mMotion26496RecentHighlightEvidenceTimestampNs = 0L;
    private final java.util.concurrent.atomic.AtomicInteger mMotion26496SparseDitherCounter =
            new java.util.concurrent.atomic.AtomicInteger(0);

    /* IRIS_26708_READ_ONLY_NINE_PHASE_HIGHLIGHT_CLASSIFIER */
    private static final float MOTION_26708_SHORT_MODERATE_EV = 2.0f / 3.0f;
    private static final float MOTION_26708_SHORT_STRONG_EV = 4.0f / 3.0f;
    private static final long MOTION_26708_CLASS_FRESH_NS = 333_000_000L;
    private int mMotion26708PhaseExpected = 0, mMotion26708PhaseCount = 0;
    private long mMotion26708ClassifierGeneration = -1L;
    private double mMotion26708ClassifierExposureEnergy = Double.NaN;
    private int mMotion26708HighlightSamplesSum = 0, mMotion26708CoherentCellsSum = 0;
    private int mMotion26708PeakQuadMax = 0, mMotion26708BroadVotes = 0;
    private int mMotion26708MixedVotes = 0, mMotion26708CompactVotes = 0;
    private float mMotion26708P995Max = 0.0f;
    private volatile int mMotion26708PublishedClass = 0;
    private int mMotion26816LastLoggedReferenceClass = Integer.MIN_VALUE;
    private long mMotion26816LastLoggedReferenceGeneration = Long.MIN_VALUE;
    private volatile long mMotion26708PublishedTimestampNs = 0L, mMotion26708PublishedGeneration = -1L;
    private volatile double mMotion26708PublishedExposureEnergy = Double.NaN;

    private void motion26713CancelRecipe(@NonNull String reason) {
        mMotion26713ObservationPending = false;
        mMotion26713ObservationStartMs = 0L;
        mMotion26714ObservationStartSensorTimestampNs = 0L;
        mMotion26843FastProtectObservation = false;
        mMotion26713RecipeReady = false;
        mMotion26713RecipeExposureNs = 0L;
        mMotion26713RecipeIso = 0;
        mMotion26713RecipeEnergy = Double.NaN;
        mMotion26713RecipeOffsetEv = 0.0f;
        mMotion26713RecipeBaselineEnergy = Double.NaN;
        mMotion26713RecipeBaselineTimestampNs = 0L;
        mMotion26713RecipeGeneration = -1L;
        mMotion26713RecipeMotionFrames = 0;
        mMotion26709HalBaselineReady = false;
        mMotion26709ReferenceSettled = false;
        mMotion26710DecisionIssued = false;
        mMotion26710ManualReferenceActive = false;
        mMotion26710TargetExposureNs = 0L;
        mMotion26710TargetIso = 0;
        mMotion26710TargetEnergy = Double.NaN;
        mMotion26710TargetProtectionEv = 0.0f;
        mMotion26712TargetPhysicalOffsetEv = 0.0f;
        mMotion26709FrozenCaptureProtectionEv = 0.0f;
        mMotion26709HalBaselineEnergy = Double.NaN;
        mMotion26709HalBaselineExposureNs = 0L;
        mMotion26709HalBaselineIso = 0;
        mMotion26709LastConsumedMeterTimestampNs = 0L;
        mMotion26710HalBaselineHighlightFraction = Float.NaN;
        mMotion26710HalBaselineFloorFraction = Float.NaN;
        mMotion26710HalBaselineShadowFraction = Float.NaN;
        mMotion26710HalBaselineMeanSignal = Float.NaN;
        mMotion26680StableFrames = 0;
        mMotion26680StationaryFrames = 0;
        clearMotion26708HighlightClassifier("26713-" + reason);
        Log.i(TAG, "IRIS_26713_CAPTURE_RECIPE_INVALIDATED reason=" + reason
                + " previewMutation=false halAeContinuous=true");
    }

    private boolean motion26713ManualSensorAvailable() {
        if (mCameraCharacteristics == null) return false;
        int[] caps = mCameraCharacteristics.get(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (caps == null) return false;
        for (int c : caps) {
            if (c == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) return true;
        }
        return false;
    }

    private boolean motion26713ResultMatchesTarget(@NonNull TotalCaptureResult result,
            long targetExposureNs, int targetIso, boolean frozenExperimentB, boolean frozenCOn) {
        Long exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        if (exp == null || exp <= 0L || iso == null || iso <= 0
                || targetExposureNs <= 0L || targetIso <= 0) return false;
        /* IRIS_26915_B_EARLY_PAIR_MATCHES_FINAL
         * Early NORMAL ticket admission must agree with the later B temporal
         * group selector: equal shutter*ISO alone cannot approve 1/100s ISO1464
         * for a frozen 1/16.6s ISO240 burst. Reject immediately so the same
         * logical slot can follow its existing bounded retry and deadline.
         * A retains its original energy-only admission policy.
         */
        if (frozenCOn) return Iris26983COnCaptureSafety.frozenNormalPairMatches(
                exp,iso,targetExposureNs,targetIso,MOTION_26486_EXPOSURE_HALF_WINDOW_EV,frozenExperimentB);
        return Iris26910CaptureSafety.frozenNormalPairMatches(
                exp, iso, targetExposureNs, targetIso,
                MOTION_26486_EXPOSURE_HALF_WINDOW_EV,
                frozenExperimentB);
    }

    private void motion26713ClearRecipeAfterPhysicalBatch() {
        mMotion26713ObservationPending = false;
        mMotion26713ObservationStartMs = 0L;
        mMotion26714ObservationStartSensorTimestampNs = 0L;
        mMotion26843FastProtectObservation = false;
        mMotion26713RecipeReady = false;
        mMotion26713RecipeExposureNs = 0L;
        mMotion26713RecipeIso = 0;
        mMotion26713RecipeEnergy = Double.NaN;
        mMotion26713RecipeOffsetEv = 0.0f;
        mMotion26713RecipeBaselineEnergy = Double.NaN;
        mMotion26713RecipeBaselineTimestampNs = 0L;
        mMotion26713RecipeGeneration = -1L;
        mMotion26713RecipeMotionFrames = 0;
        mMotion26709HalBaselineReady = false;
        mMotion26709ReferenceSettled = false;
        mMotion26710DecisionIssued = false;
        mMotion26710ManualReferenceActive = false;
        mMotion26710TargetExposureNs = 0L;
        mMotion26710TargetIso = 0;
        mMotion26710TargetEnergy = Double.NaN;
        mMotion26710TargetProtectionEv = 0.0f;
        mMotion26712TargetPhysicalOffsetEv = 0.0f;
        mMotion26709FrozenCaptureProtectionEv = 0.0f;
        mMotion26709HalBaselineEnergy = Double.NaN;
        mMotion26709HalBaselineExposureNs = 0L;
        mMotion26709HalBaselineIso = 0;
        mMotion26709LastConsumedMeterTimestampNs = 0L;
        mMotion26710HalBaselineHighlightFraction = Float.NaN;
        mMotion26710HalBaselineFloorFraction = Float.NaN;
        mMotion26710HalBaselineShadowFraction = Float.NaN;
        mMotion26710HalBaselineMeanSignal = Float.NaN;
        mMotion26680StableFrames = 0;
        mMotion26680StationaryFrames = 0;
        clearMotion26708HighlightClassifier("26713-physical-batch-complete");
        Log.i(TAG, "IRIS_26713_PHYSICAL_CAPTURE_COMPLETE"
                + " previewWasNeverTakenOver=true halAeContinuous=true"
                + " processingIndependent=true");
    }

    /* IRIS_26713_CAPTURE_RECIPE_SOLVER / IRIS_26841_SINGLE_TARGET_HAL_HDR_PREVIEW
     * 26713 remains the sole scene/reference solver. 26841 may publish its final negative-only
     * target once through HAL AE compensation so the ZSL NORMAL ring converges before shutter.
     * No iterative/reactive preview exposure owner is active. */
    private static final float MOTION_26710_REFERENCE_HEADROOM_TARGET = 0.72f;
    private static final float MOTION_26710_HDR_MIN_PROTECTION_EV = 0.35f;
    private static final float MOTION_26710_CLIP_MIN_PROTECTION_EV = 0.70f;
    private static final float MOTION_26709_MAX_RELATIVE_EV = 1.50f;
    private static final float MOTION_26710_DECISION_DEADBAND_EV = 0.08f;
    private static final float MOTION_26710_TARGET_OBSERVED_TOLERANCE_EV = 0.10f;
    private static final int MOTION_26710_TARGET_OBSERVE_MAX_FRAMES = 8;
    private static final long MOTION_26709_METER_FRESH_NS = 450_000_000L;
    private boolean mMotion26709HalBaselineReady = false;
    private boolean mMotion26709ReferenceSettled = false;
    private boolean mMotion26709ReleasePending = false;
    private int mMotion26709HalBaseCompSteps = 0;
    private int mMotion26709TargetCompSteps = 0;
    private float mMotion26709AeStepEv = 0.0f;
    private double mMotion26709HalBaselineEnergy = Double.NaN;
    private long mMotion26709HalBaselineExposureNs = 0L;
    private int mMotion26709HalBaselineIso = 0;
    private long mMotion26709LastConsumedMeterTimestampNs = 0L;
    private boolean mMotion26710DecisionIssued = false;
    private boolean mMotion26710ManualReferenceActive = false;
    private long mMotion26710TargetExposureNs = 0L;
    private int mMotion26710TargetIso = 0;
    private double mMotion26710TargetEnergy = Double.NaN;
    private float mMotion26710TargetProtectionEv = 0.0f;
    private int mMotion26710TargetObserveFrames = 0;
    private float mMotion26710HalBaselineHighlightFraction = Float.NaN;
    private float mMotion26710HalBaselineFloorFraction = Float.NaN;
    private float mMotion26710HalBaselineShadowFraction = Float.NaN;
    private float mMotion26710HalBaselineMeanSignal = Float.NaN;
    private volatile float mMotion26709PublishedP995 = Float.NaN;
    private volatile int mMotion26709PublishedHighlightSamples = 0;
    private volatile int mMotion26709PublishedCoherentCells = 0;
    private volatile int mMotion26709PublishedBroadVotes = 0;
    private volatile int mMotion26709PublishedMixedVotes = 0;
    private volatile int mMotion26709PublishedCompactVotes = 0;
    private volatile float mMotion26709PublishedFloorFraction = Float.NaN;
    private volatile float mMotion26709PublishedShadowFraction = Float.NaN;
    private volatile float mMotion26709PublishedMeanSignal = Float.NaN;
    private volatile float mMotion26709FrozenCaptureProtectionEv = 0.0f;

    /* IRIS_26711_IMMUTABLE_REFERENCE_LIFECYCLE_OWNER
     * 26710 proved the one-shot exposure solve but still released on filtered shakiness and
     * stopped policing the request after the first matching result. 26711 makes the exposure
     * epoch an invariant: net camera pose / whole-frame structural replacement may release it;
     * transient hand shake, a returning hand jerk, subject/TV motion and luminance fluctuation
     * may not. Any post-lock Camera2 drift reasserts the SAME target, never recomputes it. */
    private static final float MOTION_26711_REFRAME_ANGLE_DEG = 7.0f;
    private static final int MOTION_26711_REFRAME_SETTLED_SHAKINESS = 48;
    private static final int MOTION_26711_REFRAME_SETTLED_FRAMES = 6;
    private static final int MOTION_26711_SCENE_TILES = 16;
    private static final float MOTION_26711_SCENE_TILE_CHANGE_EV = 0.70f;
    private static final int MOTION_26711_SCENE_CHANGED_TILES = 12;
    private static final int MOTION_26711_SCENE_CHANGE_CONFIRM_FRAMES = 18;
    private static final int MOTION_26711_LOCK_REASSERT_FRAMES = 2;
    private static final int MOTION_26711_POST_CAPTURE_HAL_CONFIRM_FRAMES = 3;
    private boolean mMotion26711LockPoseValid = false;
    private float mMotion26711LockYawDeg = 0.0f;
    private float mMotion26711LockPitchDeg = 0.0f;
    private float mMotion26711LockRollDeg = 0.0f;
    private int mMotion26711ReframeSettledFrames = 0;
    private volatile float[] mMotion26711LatestSceneSignature = null;
    private volatile long mMotion26711LatestSceneSignatureTimestampNs = 0L;
    private float[] mMotion26711LockedSceneSignature = null;
    private long mMotion26711LastSceneSignatureEvalTimestampNs = 0L;
    private int mMotion26711SceneChangeFrames = 0;
    private int mMotion26711LastSceneChangedTiles = 0;
    private int mMotion26711LockedResultMismatchFrames = 0;
    private volatile boolean mMotion26711PreviewTransitionHold = false;
    private boolean mMotion26711PostCaptureHalRestorePending = false;
    private int mMotion26711PostCaptureHalConfirmFrames = 0;

    /* IRIS_26712_HAL_VISIBLE_CAPTURE_HIDDEN_OWNER
     * The visible camera follows 26708 semantics: HAL/System AE owns navigation continuously.
     * Iris may take the shared repeating request only after a stable composition is established,
     * and that physical offset is presentation-cancelled. Intentional navigation releases the
     * hidden capture exposure while the movement is happening; subject/local motion cannot.
     */
    private static final float MOTION_26712_NAV_MIN_ANGLE_DEG = 2.75f;
    private static final float MOTION_26712_NAV_STRONG_ANGLE_DEG = 7.0f;
    private static final float MOTION_26712_NAV_RETURN_ANGLE_DEG = 1.25f;
    private static final int MOTION_26712_NAV_CONFIRM_FRAMES = 5;
    private static final long MOTION_26712_NAV_CONFIRM_MS = 150L;
    private static final int MOTION_26712_NAV_STRUCTURAL_TILES = 8;
    private static final int MOTION_26712_WHOLE_FRAME_TILES = 12;
    private static final int MOTION_26712_WHOLE_FRAME_CONFIRM_SAMPLES = 4;
    private static final float MOTION_26712_SCENE_TILE_CHANGE_EV = 0.55f;
    private static final float MOTION_26712_BRIGHTEN_MAX_EV = 0.75f;
    private static final float MOTION_26712_BRIGHTEN_MIN_EV = 0.18f;
    private int mMotion26712NavigationFrames = 0;
    private long mMotion26712NavigationStartMs = 0L;
    private float mMotion26712LastNetAngleDeg = 0.0f;
    private long mMotion26712LastSceneEvalTimestampNs = 0L;
    private int mMotion26712WholeFrameSamples = 0;
    private int mMotion26712LastChangedTiles = 0;
    private float mMotion26712LastMeanTileEv = 0.0f;
    private float mMotion26712TargetPhysicalOffsetEv = 0.0f;

    /* IRIS_26713_CAPTURE_DOMAIN_ONLY_EXPOSURE_OWNER
     * Live repeating preview is permanently HAL/System-AE owned. Iris only observes a stable HAL
     * scene and caches a capture recipe. The recipe may never write AE/ISO/shutter or preview gain.
     * At shutter, corrected NORMAL/LONG exposures are RAW-only still-capture transactions. */
    private static final long MOTION_26713_OBSERVATION_TIMEOUT_MS = 1200L;
    private static final float MOTION_26713_OBSERVATION_DRIFT_EV = 0.12f;
    private static final float MOTION_26713_RECIPE_INVALIDATE_EV = 0.22f;
    private static final int MOTION_26713_RECIPE_MOTION_FRAMES = 2;

    /* IRIS_26714_NORMALIZED_HANDHELD_HIGHLIGHT_RECIPE
     * Recipe confidence and scene identity are deliberately separate. Small hand tremor and
     * ordinary HAL AE settling may not erase highlight evidence. The read-only nine-phase RAW
     * meter is exposure-normalized to one packet reference and then to the current HAL baseline.
     * Only sustained pose/whole-frame semantic navigation invalidates a prepared scene recipe. */
    private static final float MOTION_26714_CLASSIFIER_PACKET_MAX_DRIFT_EV = 0.35f;
    private static final float MOTION_26714_METER_NORMALIZE_MAX_EV = 0.85f;
    private static final float MOTION_26714_FRACTION_DIRECT_MAX_EV = 0.20f;
    private static final int MOTION_26714_STATIONARY_SHAKINESS_THRESHOLD = 110;
    private static final long MOTION_26714_OBSERVATION_TIMEOUT_MS = 1600L;
    private static final long MOTION_26714_NEW_SCENE_METER_DELAY_NS = 120_000_000L;
    private long mMotion26714ObservationStartSensorTimestampNs = 0L;
    private boolean mMotion26713ObservationPending = false;
    private long mMotion26713ObservationStartMs = 0L;
    private boolean mMotion26713RecipeReady = false;
    private long mMotion26713RecipeExposureNs = 0L;
    private int mMotion26713RecipeIso = 0;
    private double mMotion26713RecipeEnergy = Double.NaN;
    private float mMotion26713RecipeOffsetEv = 0.0f;
    private double mMotion26713RecipeBaselineEnergy = Double.NaN;
    private long mMotion26713RecipeBaselineTimestampNs = 0L;
    private long mMotion26713RecipeGeneration = -1L;
    private int mMotion26713RecipeMotionFrames = 0;

    /* IRIS_26841_SINGLE_TARGET_HAL_HDR_PREVIEW
     * 26713 remains the only highlight/reference solver. 26841 publishes that already-solved
     * scene target to HAL exactly once as AE compensation, then holds it until semantic navigation
     * produces a materially different solved target. The dormant 26412/26368/26662 reactive
     * writers stay dormant: no iterative EV walking, no feedback staircase, no small-delta churn.
     * The user's pre-existing compensation is the immutable base for the camera-health generation. */
    private static final float MOTION_26841_PREVIEW_RETARGET_DEADBAND_EV = 0.30f;
    private boolean mMotion26841PreviewCompBaseReady = false;
    private int mMotion26841PreviewBaseCompSteps = 0;
    private int mMotion26841PreviewAppliedCompSteps = 0;
    private float mMotion26841PreviewAeStepEv = 0.0f;

    /* IRIS_26871_B_ONLY_EXPOSURE_SELECTION
     * Use the same persisted physical-lens B choice that is frozen at shutter.
     * Unknown/invalid selection fails CLOSED to the unchanged A policy.
     * This read does not own or mutate the repeating request. */
    private boolean iris26871BExposureSelected() {
        if (getAuthoritativeCameraMode() != CameraMode.MOTION) return false;
        try {
            return com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                    com.particlesdevs.photoncamera.app.PhotonCamera.getApplicationContextStatic(),
                    physicalID,
                    com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID())
                    == com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /* IRIS_26943_CAMERA_CALLBACK_OPTIONAL_GPU_RING: no fence polling,
     * Vulkan invocation or retained Camera2 Image on this thread. Requires
     * Android 13's explicit Camera2 sync fence; fail closed on older APIs.
     * Only normal Photo B SR OFF below physical-lens-relative 1.10x.
     */
    private void iris26943StageOptionalGpuZsl(Image img) {
        if (img == null || android.os.Build.VERSION.SDK_INT < 33 ||
                !iris26871BExposureSelected() ||
                PreferenceKeys.isIrisSuperResOn() || mIrisNight26540CaptureActive ||
                mIsRecordingVideo || mIris26548CameraHealthGeneration <= 0L)
            return;
        try {
            final IrisZoomController.ZoomSnapshot zoom = IrisZoomController.snapshot();
            if (zoom == null || !Float.isFinite(zoom.outputLocalZoom) ||
                    zoom.outputLocalZoom >= 1.10f ||
                    physicalID == null || physicalID.isEmpty() ||
                    (zoom.ownerCameraId != null && !zoom.ownerCameraId.isEmpty() &&
                     !zoom.ownerCameraId.equals(physicalID))) return;
            long hash=1469598103934665603L;
            for (int i=0;i<physicalID.length();++i)
                hash=(hash ^ (long)physicalID.charAt(i))*1099511628211L;
            if (hash==0L) hash=1L;
            android.hardware.HardwareBuffer buffer=img.getHardwareBuffer();
            if (buffer==null) return;
            try (android.hardware.SyncFence fence=img.getFence()) {
                // The public API does not expose an fd duplicate. Never
                // introspect hidden APIs or block the camera callback.
                // Unsignaled/unknown frames remain with original Camera2 ZSL.
                if (fence!=null && fence.isValid()) {
                    final long signaled=fence.getSignalTime();
                    if (signaled==android.hardware.SyncFence.SIGNAL_TIME_PENDING ||
                        signaled==android.hardware.SyncFence.SIGNAL_TIME_INVALID) return;
                }
                com.hinnka.mycamera.processor.GlesIris26864NativeRawr.tryZslGpuStage(
                    buffer,-1,img.getTimestamp(),hash,
                    mIris26548CameraHealthGeneration,img.getWidth(),img.getHeight());
            } finally { buffer.close(); }
        } catch (Throwable failure) {
            // Optional import may fail on unsupported HALs, native versions,
            // SDK levels, or AHardwareBuffer formats. Keep Camera2 untouched.
            Log.d(TAG,"IRIS_26943_OPTIONAL_GPU_INGRESS_UNAVAILABLE "+failure.getClass().getSimpleName());
        }
    }

    /* IRIS_26872_B_PREVIEW_ONLY_SCOPE: read-only route query on the GL thread.
     * Never alters HAL AE, shutter, JPEG, DNG, or the frozen RAW burst. */
    public boolean iris26872BPreviewStripeEligible() {
        return iris26983MatchedNormalPolicySelected() && !mIsRecordingVideo && isZslMode();
    }

    /* IRIS_26843_FAST_PROTECTIVE_HDR_ARM
     * This is timing-only. 26713/26841 still own the exact target magnitude. Fresh RAW evidence may
     * bypass the stationary/stable wait only when it proves that a MORE protective target than the
     * currently-held one is warranted. Brightening/release remains on the conservative stable path. */
    private boolean mMotion26843FastProtectObservation = false;

    private static final int MOTION_26496_MIN_HIGHLIGHT_SAMPLES = 2;
    private static final long MOTION_26496_HIGHLIGHT_EVIDENCE_HOLD_NS = 400_000_000L;

    /* IRIS_26382_CAPTURE_STATE_HANDOFF */
    private volatile long mMotion26382LastOpportunityCeilingNs = 0L;
    private volatile float mMotion26382LastRawNeed = 0.0f;

    /*
     * IRIS_26478_GOOGLE_STYLE_HIGHLIGHT_SAFE_EQUAL_EXPOSURE_BURST
     *
     * Photon-specific acquisition adaptation, not claimed as unpublished
     * Google production code. The published HDR+ principle is an equal-
     * exposure RAW burst exposed low enough to retain highlights.
     *
     * Use the existing 0.2% sparse-RAW highlight onset and request one stop
     * less AE exposure only AFTER shutter press. Old prebuffer frames are
     * cleared so reconstruction receives one actual exposure group.
     */
    private static final float MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER = 0.002f;
    private static final float MOTION_26478_HIGHLIGHT_PROTECTION_EV = 1.0f;
    private boolean mMotion26478HighlightSafeBiasApplied = false;
    private int mMotion26478HighlightSafeBaseSteps = 0;
    private int mMotion26478HighlightSafeTargetSteps = 0;


    /* IRIS_26480_BJZHOU_STYLE_SEPARATE_SHORT_HIGHLIGHT_V1
     * Architecture borrowed from bjzhou/PhotonCamera: one short frame is a
     * separate highlight-recovery observation, never a normal fusion frame.
     * Exposure role is determined from ACTUAL Camera2 exposure*ISO metadata.
     */
    /* IRIS_26495_PHYSICAL_SHORT_HEADROOM_2P5EV
     * One isolated auxiliary RAW is now 2.5 EV below the normal reference when
     * hardware permits. This changes only the evidence acquisition depth; normal
     * ZSL exposure, ISO, Wronski accumulation, display exposure, and tone remain
     * untouched. 2^2.5 = sqrt(32) = 5.656854249492381.
     */
    private static final float MOTION_26480_SHORT_PROTECTION_EV = 2.5f;
    private static final double MOTION_26480_SHORT_EXPOSURE_DIVISOR =
            5.656854249492381;
    private static final double MOTION_26480_SHORT_TARGET_RATIO =
            1.0 / MOTION_26480_SHORT_EXPOSURE_DIVISOR;
    private static final double MOTION_26480_SHORT_TOLERANCE_EV = 0.35;
    private static final double MOTION_26480_SHORT_RATIO_MIN =
            MOTION_26480_SHORT_TARGET_RATIO / Math.pow(2.0, MOTION_26480_SHORT_TOLERANCE_EV);
    private static final double MOTION_26480_SHORT_RATIO_MAX =
            MOTION_26480_SHORT_TARGET_RATIO * Math.pow(2.0, MOTION_26480_SHORT_TOLERANCE_EV);
    private static final String MOTION_26480_SHORT_TAG = "IRIS_26480_HIGHLIGHT_SHORT";
    private static final String MOTION_26593_NORMAL_TOPUP_TAG = "IRIS_26593_NORMAL_TOPUP";
    private volatile boolean mMotion26480ShortRequestCompleted = false;
    private boolean mMotion26480ShortRequested = false;
    private long mMotion26480ShortBaselineExposureNs = 0L;
    private int mMotion26480ShortBaselineIso = 0;
    private double mMotion26480ShortBaselineEnergy = 0.0;
    private volatile long mMotion26480ShortResultTimestampNs = 0L;
    private volatile long mMotion26480ShortActualExposureNs = 0L;
    private volatile int mMotion26480ShortActualIso = 0;
    private volatile double mMotion26480ShortActualEnergy = 0.0;

    private static float motion26368Clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float iris26608HistogramQuantile(
            @NonNull int[] histogram, long count, float quantile) {
        if (count <= 0L || histogram.length == 0) return Float.NaN;
        long target = Math.max(1L, (long) Math.ceil(
                Math.max(0.0f, Math.min(1.0f, quantile)) * count));
        long cumulative = 0L;
        for (int i = 0; i < histogram.length; ++i) {
            cumulative += histogram[i];
            if (cumulative >= target) {
                return (i + 0.5f) / histogram.length;
            }
        }
        return 1.0f;
    }

    private static float iris26608ContrastEv(float high, float body) {
        final float floor = 1.0f / 1024.0f;
        return (float) (Math.log((Math.max(high, 0.0f) + floor)
                / (Math.max(body, 0.0f) + floor)) / Math.log(2.0));
    }

    private static float motion26678WrapPhase(float phase) {
        final float twoPi = (float) (2.0 * Math.PI);
        while (phase > Math.PI) phase -= twoPi;
        while (phase < -Math.PI) phase += twoPi;
        return phase;
    }

    private static void motion26678RemoveLinearTrend(double[] values, int count) {
        if (values == null || count < 2) return;
        double center = (count - 1) * 0.5;
        double sumX2 = 0.0;
        double sumXV = 0.0;
        double mean = 0.0;
        for (int i = 0; i < count; i++) mean += values[i];
        mean /= count;
        for (int i = 0; i < count; i++) {
            double x = i - center;
            sumX2 += x * x;
            sumXV += x * (values[i] - mean);
        }
        double slope = sumX2 > 0.0 ? sumXV / sumX2 : 0.0;
        for (int i = 0; i < count; i++) values[i] -= mean + slope * (i - center);
    }

    private static void motion26678FitHarmonic(double[] values, int count, int harmonic,
            @NonNull float[] out) {
        double a = 0.0, b = 0.0;
        final double scale = 2.0 / Math.max(1, count);
        for (int i = 0; i < count; i++) {
            double phase = 2.0 * Math.PI * harmonic * (i + 0.5) / count;
            a += values[i] * Math.cos(phase);
            b += values[i] * Math.sin(phase);
        }
        a *= scale;
        b *= scale;
        out[0] = (float) a;
        out[1] = (float) b;
        out[2] = (float) Math.sqrt(a * a + b * b);
    }

    private void motion26678ResetDetectorLocked(long generation, long exposureNs, int iso) {
        java.util.Arrays.fill(mMotion26678FlickerTimestampNs, 0L);
        java.util.Arrays.fill(mMotion26678FlickerHarmonic, 0);
        java.util.Arrays.fill(mMotion26678FlickerCoherentBlocks, 0);
        java.util.Arrays.fill(mMotion26678FlickerA, 0.0f);
        java.util.Arrays.fill(mMotion26678FlickerB, 0.0f);
        java.util.Arrays.fill(mMotion26678FlickerAmplitude, 0.0f);
        java.util.Arrays.fill(mMotion26678FlickerStrength, 0.0f);
        mMotion26678FlickerWriteIndex = 0;
        mMotion26678DetectorGeneration = generation;
        mMotion26678DetectorExposureNs = exposureNs;
        mMotion26678DetectorIso = iso;
        mMotion26678PreviousHarmonic = 0;
        mMotion26678PreviousPhase = Float.NaN;
        mMotion26678PreviousAmplitude = 0.0f;
        mMotion26678PreviousPhaseDirection = 0;
        mMotion26678StableDriftFrames = 0;
        mMotion26678FlickerActive = false;
        mIris26948FlickerSampleTimestampNs = 0L;
        mIris26948FlickerSampleSpanFraction = Double.NaN;
        mMotion26678ActiveHarmonic = 0;
        mMotion26679FlickerMissFrames = 0;
    }

    private void motion26678StoreEvidenceLocked(long timestampNs, int harmonic,
            int coherentBlocks, float a, float b, float amplitude, float strength) {
        int slot = mMotion26678FlickerWriteIndex % MOTION_26678_FLICKER_HISTORY;
        mMotion26678FlickerTimestampNs[slot] = timestampNs;
        mMotion26678FlickerHarmonic[slot] = harmonic;
        mMotion26678FlickerCoherentBlocks[slot] = coherentBlocks;
        mMotion26678FlickerA[slot] = a;
        mMotion26678FlickerB[slot] = b;
        mMotion26678FlickerAmplitude[slot] = amplitude;
        mMotion26678FlickerStrength[slot] = strength;
        mMotion26678FlickerWriteIndex++;
    }

    /* IRIS_26678_RAW_ROW_FLICKER_OBSERVER
     * Four horizontal blocks must agree on the same row harmonic, and that harmonic must drift
     * consistently across physical frames. This rejects ordinary static walls/shelves/horizons:
     * static structure can have a row Fourier component, but it does not acquire coherent phase
     * motion across successive equal-exposure RAWs. No semantic scene labels are used. */
    private void sampleMotion26678RawFlickerEvidence(@NonNull Image image,
            @NonNull java.nio.ByteBuffer buffer, int rowStride, int pixelStride,
            int width, int height, int whiteLevel,
            @NonNull android.hardware.camera2.params.BlackLevelPattern blackPattern) {
        if (!isZslMode() || image.getTimestamp() <= 0L || pixelStride < 2
                || rowStride <= 0 || width < 32 || height < 32) return;
        try {
            int top = 2;
            int bottom = height - 2;
            // B RAW correction operates on the full physical sensor row lattice.
            // Keep the old aspect-cropped detector byte-for-byte for Experiment A.
            if (!iris26983MatchedNormalPolicySelected()
                    && PhotonCamera.getSettings().aspect169 && width > height) {
                int cropHeight = width * 9 / 16;
                if (cropHeight > 0 && cropHeight < height) {
                    int offset = (height - cropHeight) / 2;
                    offset -= offset % 2;
                    top = Math.max(2, offset + 2);
                    bottom = Math.min(height - 2, offset + cropHeight - 2);
                }
            }
            int usableHeight = bottom - top;
            if (usableHeight < 24) return;
            int stepX = Math.max(4, width / 48);
            int stepY = Math.max(4, usableHeight / 36);
            for (int block = 0; block < MOTION_26678_FLICKER_BLOCKS; block++) {
                java.util.Arrays.fill(mMotion26678BlockSums[block], 0.0);
                java.util.Arrays.fill(mMotion26678BlockCounts[block], 0);
                java.util.Arrays.fill(mMotion26678BlockProfiles[block], 0.0);
                mMotion26678ValidBlock[block] = false;
            }
            java.util.Arrays.fill(mMotion26678GlobalProfile, 0.0);
            int rows = 0;
            final double signalFloor = 1.0 / 1024.0;
            for (int y = top; y < bottom && rows < MOTION_26678_FLICKER_MAX_ROWS; y += stepY) {
                for (int x = 2; x < width - 2; x += stepX) {
                    int block = Math.min(MOTION_26678_FLICKER_BLOCKS - 1,
                            Math.max(0, x * MOTION_26678_FLICKER_BLOCKS / Math.max(1, width)));
                    double quad = 0.0;
                    int quadCount = 0;
                    for (int dy = 0; dy < 2; dy++) {
                        for (int dx = 0; dx < 2; dx++) {
                            int sx = x + dx, sy = y + dy;
                            int index = sy * rowStride + sx * pixelStride;
                            if (index < 0 || index + 1 >= buffer.limit()) continue;
                            int raw = buffer.getShort(index) & 0xffff;
                            int black = blackPattern.getOffsetForIndex(sx & 1, sy & 1);
                            int span = Math.max(1, whiteLevel - black);
                            float signal = motion26368Clamp01((raw - black) / (float) span);
                            quad += signal;
                            quadCount++;
                        }
                    }
                    if (quadCount > 0) {
                        double mean = quad / quadCount;
                        mMotion26678BlockSums[block][rows] += mean;
                        mMotion26678BlockCounts[block][rows]++;
                    }
                }
                rows++;
            }
            if (rows < MOTION_26678_FLICKER_MIN_ROWS) return;

            int validBlocks = 0;
            for (int block = 0; block < MOTION_26678_FLICKER_BLOCKS; block++) {
                double mean = 0.0;
                int validRows = 0;
                for (int row = 0; row < rows; row++) {
                    if (mMotion26678BlockCounts[block][row] <= 0) continue;
                    mMotion26678BlockProfiles[block][row] = Math.log(
                            mMotion26678BlockSums[block][row] / mMotion26678BlockCounts[block][row]
                                    + signalFloor);
                    mean += mMotion26678BlockProfiles[block][row];
                    validRows++;
                }
                if (validRows < MOTION_26678_FLICKER_MIN_ROWS) continue;
                mean /= validRows;
                for (int row = 0; row < rows; row++) mMotion26678BlockProfiles[block][row] -= mean;
                motion26678RemoveLinearTrend(mMotion26678BlockProfiles[block], rows);
                mMotion26678ValidBlock[block] = true;
                validBlocks++;
            }
            if (validBlocks < 3) return;

            for (int row = 0; row < rows; row++) {
                double sum = 0.0;
                int n = 0;
                for (int block = 0; block < MOTION_26678_FLICKER_BLOCKS; block++) {
                    if (!mMotion26678ValidBlock[block]) continue;
                    sum += mMotion26678BlockProfiles[block][row];
                    n++;
                }
                mMotion26678GlobalProfile[row] = n > 0 ? sum / n : 0.0;
            }
            motion26678RemoveLinearTrend(mMotion26678GlobalProfile, rows);

            int bestHarmonic = 0;
            float bestA = 0.0f, bestB = 0.0f, bestAmplitude = 0.0f;
            for (int harmonic = 1; harmonic <= MOTION_26678_FLICKER_MAX_HARMONIC; harmonic++) {
                motion26678FitHarmonic(mMotion26678GlobalProfile, rows, harmonic,
                        mMotion26678FitScratch);
                if (mMotion26678FitScratch[2] > bestAmplitude) {
                    bestHarmonic = harmonic;
                    bestA = mMotion26678FitScratch[0];
                    bestB = mMotion26678FitScratch[1];
                    bestAmplitude = mMotion26678FitScratch[2];
                }
            }
            if (bestHarmonic <= 0) return;
            float bestPhase = (float) Math.atan2(bestB, bestA);
            int coherentBlocks = 0;
            for (int block = 0; block < MOTION_26678_FLICKER_BLOCKS; block++) {
                if (!mMotion26678ValidBlock[block]) continue;
                motion26678FitHarmonic(mMotion26678BlockProfiles[block], rows, bestHarmonic,
                        mMotion26678FitScratch);
                if (mMotion26678FitScratch[2] < MOTION_26678_FLICKER_BLOCK_MIN_LOG_AMPLITUDE) continue;
                float phase = (float) Math.atan2(mMotion26678FitScratch[1], mMotion26678FitScratch[0]);
                if (Math.abs(motion26678WrapPhase(phase - bestPhase)) <= 0.75f) coherentBlocks++;
            }

            long exposureNs = mMotionUnifiedExposureNs;
            int iso = mMotionUnifiedIso;
            synchronized (mZslBufferLock) {
                TotalCaptureResult exact = mZslResultMap.get(image.getTimestamp());
                if (exact != null) {
                    Long e = exact.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer s = exact.get(CaptureResult.SENSOR_SENSITIVITY);
                    if (e != null && e > 0L) exposureNs = e;
                    if (s != null && s > 0) iso = s;
                }
            }
            final long generation = mIris26548CameraHealthGeneration;
            boolean stateChanged = false;
            boolean nowActive;
            float strength;
            synchronized (mMotion26678FlickerLock) {
                boolean generationChanged = generation != mMotion26678DetectorGeneration;
                boolean exposureChanged = false;
                if (!generationChanged && exposureNs > 0L && mMotion26678DetectorExposureNs > 0L) {
                    long tolerance = Math.max(100_000L, mMotion26678DetectorExposureNs / 8L);
                    int isoTolerance = Math.max(2, Math.max(1, mMotion26678DetectorIso) / 10);
                    exposureChanged = Math.abs(exposureNs - mMotion26678DetectorExposureNs) > tolerance
                            || (iso > 0 && mMotion26678DetectorIso > 0
                                    && Math.abs(iso - mMotion26678DetectorIso) > isoTolerance);
                }
                if (generationChanged || exposureChanged) {
                    motion26678ResetDetectorLocked(generation, exposureNs, iso);
                } else {
                    if (exposureNs > 0L) mMotion26678DetectorExposureNs = exposureNs;
                    if (iso > 0) mMotion26678DetectorIso = iso;
                }

                boolean risk = exposureNs <= 0L || exposureNs < MOTION_26678_MAX_EXPOSURE_NS;
                boolean coherent = risk
                        && bestAmplitude >= MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE
                        && coherentBlocks >= 3;
                if (coherent && mMotion26678PreviousHarmonic == bestHarmonic
                        && Float.isFinite(mMotion26678PreviousPhase)
                        && mMotion26678PreviousAmplitude >= MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE) {
                    float delta = motion26678WrapPhase(bestPhase - mMotion26678PreviousPhase);
                    float absDelta = Math.abs(delta);
                    int direction = delta > 0.0f ? 1 : (delta < 0.0f ? -1 : 0);
                    boolean drifting = absDelta >= MOTION_26678_FLICKER_PHASE_DRIFT_MIN
                            && absDelta <= MOTION_26678_FLICKER_PHASE_DRIFT_MAX;
                    boolean directionStable = mMotion26678PreviousPhaseDirection == 0
                            || direction == mMotion26678PreviousPhaseDirection;
                    if (drifting && direction != 0 && directionStable) {
                        mMotion26678StableDriftFrames++;
                        mMotion26678PreviousPhaseDirection = direction;
                    } else if (absDelta < MOTION_26678_FLICKER_PHASE_DRIFT_MIN) {
                        mMotion26678StableDriftFrames = Math.max(0,
                                mMotion26678StableDriftFrames - 1);
                    } else {
                        mMotion26678StableDriftFrames = 0;
                        mMotion26678PreviousPhaseDirection = 0;
                    }
                } else if (!coherent) {
                    mMotion26678StableDriftFrames = Math.max(0, mMotion26678StableDriftFrames - 1);
                    if (mMotion26678StableDriftFrames == 0) mMotion26678PreviousPhaseDirection = 0;
                }
                if (coherent) {
                    mMotion26678PreviousHarmonic = bestHarmonic;
                    mMotion26678PreviousPhase = bestPhase;
                    mMotion26678PreviousAmplitude = bestAmplitude;
                } else {
                    mMotion26678PreviousHarmonic = 0;
                    mMotion26678PreviousPhase = Float.NaN;
                    mMotion26678PreviousAmplitude = 0.0f;
                }
                boolean wasActive = mMotion26678FlickerActive;
                final int activeHarmonicBefore = mMotion26678ActiveHarmonic;
                final boolean supportsActive = coherent && activeHarmonicBefore > 0
                        && bestHarmonic == activeHarmonicBefore;
                if (!wasActive) {
                    nowActive = coherent
                            && mMotion26678StableDriftFrames >= MOTION_26679_FLICKER_ENTER_DRIFT_FRAMES;
                    if (nowActive) {
                        mMotion26678ActiveHarmonic = bestHarmonic;
                        mMotion26679FlickerMissFrames = 0;
                    } else {
                        mMotion26678ActiveHarmonic = 0;
                        mMotion26679FlickerMissFrames = 0;
                    }
                } else {
                    if (supportsActive) {
                        mMotion26679FlickerMissFrames = 0;
                    } else {
                        mMotion26679FlickerMissFrames++;
                    }
                    nowActive = mMotion26679FlickerMissFrames
                            < MOTION_26679_FLICKER_EXIT_MISS_FRAMES;
                    if (!nowActive) {
                        mMotion26678ActiveHarmonic = 0;
                        mMotion26679FlickerMissFrames = 0;
                    }
                }
                mMotion26678FlickerActive = nowActive;
                strength = nowActive && coherent
                        && bestHarmonic == mMotion26678ActiveHarmonic
                        ? Math.max(0.0f, Math.min(1.0f,
                                (mMotion26678StableDriftFrames - 1) / 3.0f))
                        : 0.0f;
                motion26678StoreEvidenceLocked(image.getTimestamp(), bestHarmonic,
                        coherentBlocks, bestA, bestB, bestAmplitude, strength);
                if (iris26983MatchedNormalPolicySelected()) {
                    mIris26948FlickerSampleTimestampNs = image.getTimestamp();
                    mIris26948FlickerSampleSpanFraction =
                            (rows - 1.0) * stepY / Math.max(1.0, height - 1.0);
                }
                stateChanged = wasActive != nowActive;
            }
            if (stateChanged) {
                Log.i(TAG, "IRIS_26678_ROW_FLICKER_STATE active=" + nowActive
                        + " timestamp=" + image.getTimestamp()
                        + " harmonic=" + bestHarmonic
                        + " amplitude=" + bestAmplitude
                        + " coherentBlocks=" + coherentBlocks
                        + " hysteresisMissFrames=" + mMotion26679FlickerMissFrames
                        + " exposureNs=" + exposureNs
                        + " iso=" + iso
                        + " halAeUnchanged=true");
            }
        } catch (Throwable t) {
            Log.w(TAG, "IRIS_26678 row flicker sampling skipped: "
                    + t.getClass().getSimpleName());
        }
    }

    private boolean motion26678FindEvidenceLocked(long timestampNs, boolean allowRecent,
            boolean retroactiveCaptureStrength, float[] out) {
        if (out == null || out.length < 4 || !mMotion26678FlickerActive
                || mMotion26678ActiveHarmonic <= 0) return false;
        int best = -1;
        long bestAge = Long.MAX_VALUE;
        for (int i = 0; i < MOTION_26678_FLICKER_HISTORY; i++) {
            long ts = mMotion26678FlickerTimestampNs[i];
            if (ts <= 0L) continue;
            if (ts == timestampNs) {
                best = i;
                bestAge = 0L;
                break;
            }
            if (!allowRecent) continue;
            long age = timestampNs - ts;
            if (age >= 0L && age <= MOTION_26678_PREVIEW_EVIDENCE_MAX_AGE_NS && age < bestAge) {
                best = i;
                bestAge = age;
            }
        }
        if (best < 0
                || mMotion26678FlickerHarmonic[best] != mMotion26678ActiveHarmonic
                || mMotion26678FlickerCoherentBlocks[best] < 3
                || mMotion26678FlickerAmplitude[best] < MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE) {
            return false;
        }
        out[0] = mMotion26678FlickerHarmonic[best];
        out[1] = mMotion26678FlickerA[best];
        out[2] = mMotion26678FlickerB[best];
        out[3] = retroactiveCaptureStrength ? 1.0f : mMotion26678FlickerStrength[best];
        return out[3] > 0.0f;
    }

    /* IRIS_26680_FLICKER_OBSERVER_ONLY_PREVIEW
     * 26679 device evidence proved that transient TV/LED/motion row evidence could drive visible
     * preview pulsation. Keep the 26678 detector for diagnostics, but never let it alter displayed
     * pixels. Physical anti-banding remains Camera2/HAL-owned. */
    public boolean getMotion26678PreviewFlicker(long sensorTimestampNs, @NonNull float[] out) {
        if (out != null && out.length >= 4) {
            out[0] = out[1] = out[2] = out[3] = 0.0f;
        }
        return false;
    }

    private float motion26678ExactFlickerPenalty(long timestampNs) {
        synchronized (mMotion26678FlickerLock) {
            if (!mMotion26678FlickerActive || mMotion26678ActiveHarmonic <= 0) return Float.NaN;
            for (int i = 0; i < MOTION_26678_FLICKER_HISTORY; i++) {
                if (mMotion26678FlickerTimestampNs[i] == timestampNs
                        && mMotion26678FlickerHarmonic[i] == mMotion26678ActiveHarmonic
                        && mMotion26678FlickerCoherentBlocks[i] >= 3) {
                    return mMotion26678FlickerAmplitude[i];
                }
            }
        }
        return Float.NaN;
    }

    /* IRIS_26680_FLICKER_OBSERVER_ONLY_CAPTURE
     * 26679 device evidence proved that synchronously rewriting every 4096x3072 NORMAL RAW could
     * stall processing for tens of seconds and imprint severe chroma/banding artifacts. The detector
     * remains diagnostic-only; NORMAL/SHORT/LONG source samples stay byte-physical and untouched. */
    private boolean applyMotion26678NormalRowFlickerCorrection(@NonNull ImageFrame frame) {
        return false;
    }

    /* IRIS_26720_CAPTURE_ROW_FLICKER_EVIDENCE
     * Every ordinary ZSL RAW and every exact NORMAL top-up is already sampled by the 26678
     * read-only detector before it can enter the frozen capture. Resolve that history by exact
     * sensor timestamp only; never borrow preview evidence from another physical frame.
     *
     * Detector activation has temporal hysteresis, so a burst may contain coherent matching-band
     * observations immediately before the detector's active bit rises. Once one selected NORMAL
     * proves an active harmonic, retroactively admit only exact selected NORMAL observations with
     * the same harmonic, >=3 coherent horizontal blocks and sufficient amplitude. This removes
     * dependence on detector state at the later drain/dispatch instant without inventing phase.
     */
    private boolean motion26720FindExactFrameFlickerEvidenceLocked(long timestampNs,
            @NonNull float[] out) {
        if (out.length < 6) return false;
        for (int i = 0; i < MOTION_26678_FLICKER_HISTORY; i++) {
            if (mMotion26678FlickerTimestampNs[i] != timestampNs) continue;
            out[0] = mMotion26678FlickerHarmonic[i];
            out[1] = mMotion26678FlickerA[i];
            out[2] = mMotion26678FlickerB[i];
            out[3] = mMotion26678FlickerAmplitude[i];
            out[4] = mMotion26678FlickerStrength[i];
            out[5] = mMotion26678FlickerCoherentBlocks[i];
            return mMotion26678FlickerHarmonic[i] > 0;
        }
        java.util.Arrays.fill(out, 0.0f);
        return false;
    }

    private static void motion26720ClearNormalRowFlickerEvidence(@NonNull ImageFrame frame) {
        frame.motionV2RowFlickerValid = false;
        frame.motionV2RowFlickerHarmonic = 0;
        frame.motionV2RowFlickerA = 0.0f;
        frame.motionV2RowFlickerB = 0.0f;
        frame.motionV2RowFlickerAmplitude = 0.0f;
        frame.motionV2RowFlickerStrength = 0.0f;
    }

    private int motion26720AttachNormalRowFlickerEvidence(@NonNull List<ImageFrame> frames) {
        mMotion26723FlickerBatchState = "OFF";
        mMotion26723FlickerCandidateNormals = 0;
        mMotion26723FlickerActiveMeasuredNormals = 0;
        mMotion26723FlickerPhaseTransitions = 0;
        mMotion26723FlickerAppliedStrengthMean = 0.0f;
        mMotion26723FlickerAppliedStrengthMax = 0.0f;
        if (frames.isEmpty()) return 0;
        synchronized (mMotion26678FlickerLock) {
            final int[] candidateByHarmonic =
                    new int[MOTION_26678_FLICKER_MAX_HARMONIC + 1];
            final int[] activeByHarmonic =
                    new int[MOTION_26678_FLICKER_MAX_HARMONIC + 1];
            final float[] evidence = new float[6];
            for (ImageFrame frame : frames) {
                if (frame == null) continue;
                if (!motion26720FindExactFrameFlickerEvidenceLocked(frame.timestamp, evidence)) continue;
                final int harmonic = Math.max(0, Math.round(evidence[0]));
                final boolean candidate = harmonic > 0
                        && harmonic <= MOTION_26678_FLICKER_MAX_HARMONIC
                        && evidence[5] >= 3.0f
                        && evidence[3] >= MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE;
                if (!candidate) continue;
                candidateByHarmonic[harmonic]++;
                if (evidence[4] > 0.0f) activeByHarmonic[harmonic]++;
            }

            int confirmedHarmonic = 0;
            for (int harmonic = 1; harmonic <= MOTION_26678_FLICKER_MAX_HARMONIC; harmonic++) {
                if (activeByHarmonic[harmonic] > activeByHarmonic[confirmedHarmonic]
                        || (activeByHarmonic[harmonic] == activeByHarmonic[confirmedHarmonic]
                                && candidateByHarmonic[harmonic] >
                                        candidateByHarmonic[confirmedHarmonic])) {
                    confirmedHarmonic = harmonic;
                }
            }
            if (confirmedHarmonic <= 0
                    || candidateByHarmonic[confirmedHarmonic] == 0) {
                int suspectHarmonic = 0;
                for (int harmonic = 1; harmonic <= MOTION_26678_FLICKER_MAX_HARMONIC; harmonic++) {
                    if (candidateByHarmonic[harmonic] > candidateByHarmonic[suspectHarmonic]) {
                        suspectHarmonic = harmonic;
                    }
                }
                mMotion26723FlickerCandidateNormals = suspectHarmonic > 0
                        ? candidateByHarmonic[suspectHarmonic] : 0;
                mMotion26723FlickerBatchState =
                        mMotion26723FlickerCandidateNormals >=
                                MOTION_26723_FLICKER_MIN_SELECTED_CANDIDATES
                                ? "SUSPECT" : "OFF";
                for (ImageFrame frame : frames) {
                    if (frame != null) motion26720ClearNormalRowFlickerEvidence(frame);
                }
                return 0;
            }

            final java.util.ArrayList<ImageFrame> ordered = new java.util.ArrayList<>(frames);
            ordered.sort((left, right) -> Long.compare(
                    left != null ? left.timestamp : Long.MIN_VALUE,
                    right != null ? right.timestamp : Long.MIN_VALUE));
            float previousPhase = Float.NaN;
            int driftDirection = 0;
            int currentTransitions = 0;
            int maxTransitions = 0;
            for (ImageFrame frame : ordered) {
                if (frame == null
                        || !motion26720FindExactFrameFlickerEvidenceLocked(frame.timestamp, evidence)) {
                    continue;
                }
                final int harmonic = Math.max(0, Math.round(evidence[0]));
                final boolean candidate = harmonic == confirmedHarmonic
                        && evidence[5] >= 3.0f
                        && evidence[3] >= MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE;
                if (!candidate) continue;
                final float phase = (float) Math.atan2(evidence[2], evidence[1]);
                if (Float.isFinite(previousPhase)) {
                    final float delta = motion26678WrapPhase(phase - previousPhase);
                    final float absDelta = Math.abs(delta);
                    final int direction = delta > 0.0f ? 1 : (delta < 0.0f ? -1 : 0);
                    final boolean drifting = direction != 0
                            && absDelta >= MOTION_26678_FLICKER_PHASE_DRIFT_MIN
                            && absDelta <= MOTION_26678_FLICKER_PHASE_DRIFT_MAX;
                    if (drifting && (driftDirection == 0 || direction == driftDirection)) {
                        currentTransitions++;
                        driftDirection = direction;
                        maxTransitions = Math.max(maxTransitions, currentTransitions);
                    } else if (drifting) {
                        currentTransitions = 1;
                        driftDirection = direction;
                        maxTransitions = Math.max(maxTransitions, currentTransitions);
                    } else {
                        currentTransitions = 0;
                        driftDirection = 0;
                    }
                }
                previousPhase = phase;
            }

            mMotion26723FlickerCandidateNormals = candidateByHarmonic[confirmedHarmonic];
            mMotion26723FlickerActiveMeasuredNormals = activeByHarmonic[confirmedHarmonic];
            mMotion26723FlickerPhaseTransitions = maxTransitions;
            final boolean batchActive =
                    mMotion26723FlickerCandidateNormals >=
                            MOTION_26723_FLICKER_MIN_SELECTED_CANDIDATES
                    && mMotion26723FlickerActiveMeasuredNormals >=
                            MOTION_26723_FLICKER_MIN_SELECTED_ACTIVE_FRAMES
                    && mMotion26723FlickerPhaseTransitions >=
                            MOTION_26723_FLICKER_MIN_PHASE_TRANSITIONS;
            if (!batchActive) {
                mMotion26723FlickerBatchState =
                        mMotion26723FlickerCandidateNormals >=
                                MOTION_26723_FLICKER_MIN_SELECTED_CANDIDATES
                                ? "SUSPECT" : "OFF";
                for (ImageFrame frame : frames) {
                    if (frame != null) motion26720ClearNormalRowFlickerEvidence(frame);
                }
                return 0;
            }

            mMotion26723FlickerBatchState = "ACTIVE";
            int attached = 0;
            float strengthSum = 0.0f;
            float strengthMax = 0.0f;
            for (ImageFrame frame : frames) {
                if (frame == null) continue;
                final boolean measured = motion26720FindExactFrameFlickerEvidenceLocked(
                        frame.timestamp, evidence);
                final boolean activeExact = measured
                        && Math.max(0, Math.round(evidence[0])) == confirmedHarmonic
                        && evidence[5] >= 3.0f
                        && evidence[3] >= MOTION_26678_FLICKER_MIN_LOG_AMPLITUDE
                        && evidence[4] > 0.0f;
                if (!activeExact) {
                    motion26720ClearNormalRowFlickerEvidence(frame);
                    continue;
                }
                final float appliedStrength = Math.max(0.0f, Math.min(1.0f, evidence[4]));
                frame.motionV2RowFlickerValid = true;
                frame.motionV2RowFlickerHarmonic = confirmedHarmonic;
                frame.motionV2RowFlickerA = evidence[1];
                frame.motionV2RowFlickerB = evidence[2];
                frame.motionV2RowFlickerAmplitude = Math.max(0.0f, evidence[3]);
                frame.motionV2RowFlickerStrength = appliedStrength;
                strengthSum += appliedStrength;
                strengthMax = Math.max(strengthMax, appliedStrength);
                attached++;
            }
            if (attached < MOTION_26723_FLICKER_MIN_SELECTED_ACTIVE_FRAMES) {
                mMotion26723FlickerBatchState = "SUSPECT";
                for (ImageFrame frame : frames) {
                    if (frame != null) motion26720ClearNormalRowFlickerEvidence(frame);
                }
                return 0;
            }
            mMotion26723FlickerAppliedStrengthMean = strengthSum / attached;
            mMotion26723FlickerAppliedStrengthMax = strengthMax;
            return attached;
        }
    }

    /* IRIS_26720_LEAST_FLICKERED_STRUCTURAL_REFERENCE
     * Keep 26719's newest-NORMAL structural reference unless the selected burst itself contains
     * confirmed exact-timestamp row-flicker evidence. Then choose the exact sampled NORMAL with
     * the lowest measured global row-harmonic amplitude (tie newest). A measured frame where the
     * confirmed band is absent therefore naturally wins over a dark-band observation.
     */
    private long motion26678ChooseStructuralReferenceTimestamp(@NonNull List<ImageFrame> frames) {
        if (frames.isEmpty()) return -1L;
        final long fallback = frames.get(frames.size() - 1).timestamp;
        int confirmedHarmonic = 0;
        for (ImageFrame frame : frames) {
            if (frame != null && frame.motionV2RowFlickerValid) {
                confirmedHarmonic = frame.motionV2RowFlickerHarmonic;
                break;
            }
        }
        if (confirmedHarmonic <= 0) return fallback;

        float bestPenalty = Float.POSITIVE_INFINITY;
        long bestTimestamp = -1L;
        final float[] evidence = new float[6];
        synchronized (mMotion26678FlickerLock) {
            for (ImageFrame frame : frames) {
                if (frame == null) continue;
                if (!motion26720FindExactFrameFlickerEvidenceLocked(frame.timestamp, evidence)) continue;
                final int harmonic = Math.max(0, Math.round(evidence[0]));
                final float penalty = harmonic == confirmedHarmonic
                        ? Math.max(0.0f, evidence[3]) : 0.0f;
                if (penalty < bestPenalty - 1.0e-6f
                        || (Math.abs(penalty - bestPenalty) <= 1.0e-6f
                                && frame.timestamp > bestTimestamp)) {
                    bestPenalty = penalty;
                    bestTimestamp = frame.timestamp;
                }
            }
        }
        return bestTimestamp > 0L ? bestTimestamp : fallback;
    }

    /*
     * IRIS_26380_SPARSE_RAW_SIGNAL_SAMPLER
     *
     * About 48 x 36 coarse cells, sampling a 2x2 CFA quad per cell.
     * This does not mutate or copy the RAW frame.
     */
    private void sampleMotion26380RawCaptureQuality(@NonNull Image image) {
        if (!isZslMode() || mCameraCharacteristics == null) {
            return;
        }

        try {
            Integer whiteLevel =
                    mCameraCharacteristics.get(
                            CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
            android.hardware.camera2.params.BlackLevelPattern blackPattern =
                    mCameraCharacteristics.get(
                            CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);

            if (whiteLevel == null
                    || whiteLevel <= 0
                    || blackPattern == null
                    || image.getPlanes() == null
                    || image.getPlanes().length == 0) {
                return;
            }

            Image.Plane plane = image.getPlanes()[0];
            java.nio.ByteBuffer buffer =
                    plane.getBuffer().duplicate()
                            .order(java.nio.ByteOrder.nativeOrder());

            int rowStride = plane.getRowStride();
            int pixelStride = plane.getPixelStride();
            int width = image.getWidth();
            int height = image.getHeight();

            if (rowStride <= 0
                    || pixelStride < 2
                    || width < 8
                    || height < 8) {
                return;
            }

            int stepX = Math.max(4, width / 48);
            int stepY = Math.max(4, height / 36);

            long count = 0L;
            long floorCount = 0L;
            long shadowCount = 0L;
            long highlightCount = 0L;
            double signalSum = 0.0;
            double[] iris26711TileSum = new double[MOTION_26711_SCENE_TILES];
            int[] iris26711TileCount = new int[MOTION_26711_SCENE_TILES];

            for (int y = 2; y < height - 2; y += stepY) {
                for (int x = 2; x < width - 2; x += stepX) {
                    for (int dy = 0; dy < 2; dy++) {
                        for (int dx = 0; dx < 2; dx++) {
                            int sx = x + dx;
                            int sy = y + dy;
                            int index = sy * rowStride + sx * pixelStride;

                            if (index < 0 || index + 1 >= buffer.limit()) {
                                continue;
                            }

                            int raw = buffer.getShort(index) & 0xffff;
                            int black =
                                    blackPattern.getOffsetForIndex(
                                            sx & 1,
                                            sy & 1);
                            int span = Math.max(1, whiteLevel - black);

                            float signal =
                                    motion26368Clamp01(
                                            (raw - black) / (float) span);

                            signalSum += signal;
                            count++;
                            int iris26711TileX = Math.min(3, Math.max(0, (sx * 4) / Math.max(1, width)));
                            int iris26711TileY = Math.min(3, Math.max(0, (sy * 4) / Math.max(1, height)));
                            int iris26711Tile = iris26711TileY * 4 + iris26711TileX;
                            iris26711TileSum[iris26711Tile] += signal;
                            iris26711TileCount[iris26711Tile]++;

                            if (signal <= 0.010f) floorCount++;
                            if (signal <= 0.040f) shadowCount++;
                            if (signal >= 0.980f) highlightCount++;
                        }
                    }
                }
            }

            if (count < 64L) {
                return;
            }

            mMotion26380RawSignalTimestampNs = image.getTimestamp();
            mMotion26380RawFloorFraction = floorCount / (float) count;
            mMotion26380RawShadowFraction = shadowCount / (float) count;
            mMotion26380RawHighlightFraction = highlightCount / (float) count;
            mMotion26380RawMeanSignal = (float) (signalSum / count);
            mMotion26380RawSampleCount =
                    (int) Math.min(Integer.MAX_VALUE, count);

            /* IRIS_26711_WHOLE_FRAME_SCENE_SIGNATURE
             * Exposure-normalized 4x4 RAW structure. Requiring 12/16 tiles to change makes TV,
             * people, foliage and row flicker local disturbances rather than exposure unlocks. */
            float iris26711GlobalMean = Math.max(0.010f, mMotion26380RawMeanSignal);
            float[] iris26711Signature = new float[MOTION_26711_SCENE_TILES];
            boolean iris26711SignatureComplete = true;
            for (int i = 0; i < MOTION_26711_SCENE_TILES; i++) {
                if (iris26711TileCount[i] <= 0) {
                    iris26711SignatureComplete = false;
                    break;
                }
                float tileMean = (float)(iris26711TileSum[i] / iris26711TileCount[i]);
                iris26711Signature[i] = Math.max(0.0f, Math.min(8.0f,
                        (tileMean + 0.010f) / (iris26711GlobalMean + 0.010f)));
            }
            if (iris26711SignatureComplete) {
                mMotion26711LatestSceneSignature = iris26711Signature;
                mMotion26711LatestSceneSignatureTimestampNs = image.getTimestamp();
            }

            /* Keep all 26380 AE/readiness statistics above byte-for-byte equivalent
             * to 26494. The 26496 small-highlight detector is a separate read-only
             * pass so it cannot perturb normal exposure authority. */
            sampleMotion26496SpatialHighlightEvidence(
                    image, buffer, rowStride, pixelStride, width, height,
                    whiteLevel, blackPattern);
            sampleMotion26678RawFlickerEvidence(
                    image, buffer, rowStride, pixelStride, width, height,
                    whiteLevel, blackPattern);

        } catch (Throwable throwable) {
            Log.w(
                    TAG,
                    "IRIS_26380 sparse RAW signal sampling skipped: "
                            + throwable.getClass().getSimpleName());
        }
    }


    private void sampleMotion26496SpatialHighlightEvidence(
            @NonNull Image image,
            @NonNull java.nio.ByteBuffer buffer,
            int rowStride,
            int pixelStride,
            int width,
            int height,
            int whiteLevel,
            @NonNull android.hardware.camera2.params.BlackLevelPattern blackPattern) {
        try {
            int stepX = Math.max(4, width / 48);
            int stepY = Math.max(4, height / 36);
            int ditherIndex = Math.floorMod(
                    mMotion26496SparseDitherCounter.getAndIncrement(), 9);
            int ditherX = (ditherIndex % 3) * Math.max(1, stepX / 3);
            int ditherY = (ditherIndex / 3) * Math.max(1, stepY / 3);
            int highlightSamples = 0;
            int coherentCells = 0;
            int peakQuadPhases = 0;
            int[] hdrHistogram = new int[MOTION_26608_HISTOGRAM_BINS];
            long hdrSampleCount = 0L;
            long hdrShadowCount = 0L;
            int structuredBrightCells = 0;
            int structuredStrongBrightCells = 0;
            float structuredPeakSecond = 0.0f;

            for (int y = 2 + ditherY; y < height - 2; y += stepY) {
                for (int x = 2 + ditherX; x < width - 2; x += stepX) {
                    int quadPhases = 0;
                    float cellFirst = 0.0f;
                    float cellSecond = 0.0f;
                    for (int dy = 0; dy < 2; ++dy) {
                        for (int dx = 0; dx < 2; ++dx) {
                            int sx = x + dx;
                            int sy = y + dy;
                            int index = sy * rowStride + sx * pixelStride;
                            if (index < 0 || index + 1 >= buffer.limit()) continue;
                            int raw = buffer.getShort(index) & 0xffff;
                            int black = blackPattern.getOffsetForIndex(sx & 1, sy & 1);
                            int span = Math.max(1, whiteLevel - black);
                            float signal = motion26368Clamp01((raw - black) / (float) span);
                            int hdrBin = Math.min(
                                    MOTION_26608_HISTOGRAM_BINS - 1,
                                    Math.max(0, (int) (signal * MOTION_26608_HISTOGRAM_BINS)));
                            hdrHistogram[hdrBin]++;
                            hdrSampleCount++;
                            if (signal <= 0.040f) hdrShadowCount++;
                            if (signal >= cellFirst) {
                                cellSecond = cellFirst;
                                cellFirst = signal;
                            } else if (signal > cellSecond) {
                                cellSecond = signal;
                            }
                            if (signal >= 0.980f) {
                                highlightSamples++;
                                quadPhases++;
                            }
                        }
                    }
                    peakQuadPhases = Math.max(peakQuadPhases, quadPhases);
                    if (quadPhases >= 2) coherentCells++;
                    structuredPeakSecond = Math.max(structuredPeakSecond, cellSecond);
                    if (cellSecond >= 0.18f) structuredBrightCells++;
                    if (cellSecond >= 0.32f) structuredStrongBrightCells++;
                }
            }

            float rawP50 = iris26608HistogramQuantile(hdrHistogram, hdrSampleCount, 0.50f);
            float rawP90 = iris26608HistogramQuantile(hdrHistogram, hdrSampleCount, 0.90f);
            float rawP99 = iris26608HistogramQuantile(hdrHistogram, hdrSampleCount, 0.99f);
            float rawP995 = iris26608HistogramQuantile(hdrHistogram, hdrSampleCount, 0.995f);
            float dynamicRangeEv = iris26608ContrastEv(rawP995, rawP50);
            float compactDynamicRangeEv = iris26608ContrastEv(structuredPeakSecond, rawP50);
            float shadowFraction = hdrSampleCount > 0L
                    ? hdrShadowCount / (float) hdrSampleCount : 0.0f;

            boolean broadDynamicConflict =
                    rawP90 >= 0.10f && rawP99 >= 0.18f
                            && dynamicRangeEv >= 1.50f
                            && structuredBrightCells >= 4;
            boolean mixedRangeConflict =
                    shadowFraction >= 0.05f && rawP99 >= 0.16f
                            && dynamicRangeEv >= 1.75f
                            && structuredBrightCells >= 2;
            boolean compactDynamicConflict =
                    structuredPeakSecond >= 0.25f
                            && compactDynamicRangeEv >= 2.25f
                            && structuredStrongBrightCells >= 2;
            boolean hdrConflict = broadDynamicConflict
                    || mixedRangeConflict || compactDynamicConflict;

            mMotion26608RawP50 = rawP50;
            mMotion26608RawP90 = rawP90;
            mMotion26608RawP99 = rawP99;
            mMotion26608RawP995 = rawP995;
            mMotion26608RawDynamicRangeEv = Math.max(dynamicRangeEv, compactDynamicRangeEv);
            mMotion26608StructuredBrightCells = structuredBrightCells;
            mMotion26608StructuredStrongBrightCells = structuredStrongBrightCells;
            mMotion26608StructuredPeakSecond = structuredPeakSecond;
            mMotion26608BroadHdrConflict = broadDynamicConflict;
            mMotion26608MixedHdrConflict = mixedRangeConflict;
            mMotion26608CompactHdrConflict = compactDynamicConflict;
            mMotion26608CurrentHdrConflict = hdrConflict;
            if (hdrConflict) {
                mMotion26608RecentHdrConflictTimestampNs = image.getTimestamp();
            }

            mMotion26496RawHighlightSampleCount = highlightSamples;
            mMotion26496RawCoherentHighlightCells = coherentCells;
            mMotion26496RawPeakQuadHighlightPhases = peakQuadPhases;
            mMotion26496RawDitherIndex = ditherIndex;
            accumulateMotion26708HighlightPhase(image.getTimestamp(), ditherIndex, highlightSamples,
                    coherentCells, peakQuadPhases, rawP995, broadDynamicConflict,
                    mixedRangeConflict, compactDynamicConflict);
            if (highlightSamples >= MOTION_26496_MIN_HIGHLIGHT_SAMPLES
                    || coherentCells > 0) {
                mMotion26496RecentHighlightEvidenceTimestampNs = image.getTimestamp();
            }
        } catch (Throwable throwable) {
            mMotion26608CurrentHdrConflict = false;
            Log.w(TAG, "IRIS_26496 spatial highlight sampler skipped: "
                    + throwable.getClass().getSimpleName());
        }
    }

    private void resetMotion26708PhaseAccumulator() {
        mMotion26708PhaseExpected = 0; mMotion26708PhaseCount = 0;
        mMotion26708ClassifierGeneration = mIris26548CameraHealthGeneration;
        mMotion26708ClassifierExposureEnergy = Double.NaN;
        mMotion26708HighlightSamplesSum = 0; mMotion26708CoherentCellsSum = 0;
        mMotion26708PeakQuadMax = 0; mMotion26708P995Max = 0.0f;
        mMotion26708BroadVotes = 0; mMotion26708MixedVotes = 0; mMotion26708CompactVotes = 0;
    }
    private void clearMotion26708HighlightClassifier(@NonNull String reason) {
        resetMotion26708PhaseAccumulator();
        mMotion26708PublishedClass = 0; mMotion26708PublishedTimestampNs = 0L;
        mMotion26708PublishedGeneration = -1L; mMotion26708PublishedExposureEnergy = Double.NaN;
        mMotion26709PublishedP995 = Float.NaN;
        mMotion26709PublishedHighlightSamples = 0;
        mMotion26709PublishedCoherentCells = 0;
        mMotion26709PublishedBroadVotes = 0;
        mMotion26709PublishedMixedVotes = 0;
        mMotion26709PublishedCompactVotes = 0;
        mMotion26709PublishedFloorFraction = Float.NaN;
        mMotion26709PublishedShadowFraction = Float.NaN;
        mMotion26709PublishedMeanSignal = Float.NaN;
        Log.i(TAG, "IRIS_26708_HIGHLIGHT_CLASSIFIER_INVALIDATED reason=" + reason
                + " generation=" + mIris26548CameraHealthGeneration);
    }
    private void accumulateMotion26708HighlightPhase(long timestampNs, int phase,
            int highlightSamples, int coherentCells, int peakQuadPhases, float rawP995,
            boolean broad, boolean mixed, boolean compact) {
        if (mZslCapturing || timestampNs <= 0L
                || !Double.isFinite(mMotion26680LastExposureEnergy) || mMotion26680LastExposureEnergy <= 0.0) return;
        final long generation = mIris26548CameraHealthGeneration; final double energy = mMotion26680LastExposureEnergy;
        boolean incompatible = mMotion26708ClassifierGeneration != generation
                || !Double.isFinite(mMotion26708ClassifierExposureEnergy)
                || Math.abs(Math.log(energy / mMotion26708ClassifierExposureEnergy) / Math.log(2.0))
                    > MOTION_26714_CLASSIFIER_PACKET_MAX_DRIFT_EV;
        if (mMotion26708PhaseCount == 0 || incompatible || phase != mMotion26708PhaseExpected) {
            resetMotion26708PhaseAccumulator(); mMotion26708ClassifierGeneration = generation;
            mMotion26708ClassifierExposureEnergy = energy; if (phase != 0) return;
        }
        mMotion26708HighlightSamplesSum += Math.max(0, highlightSamples);
        mMotion26708CoherentCellsSum += Math.max(0, coherentCells);
        mMotion26708PeakQuadMax = Math.max(mMotion26708PeakQuadMax, peakQuadPhases);
        final double iris26714PacketScale = mMotion26708ClassifierExposureEnergy / energy;
        final float iris26714NormalizedP995 = Float.isFinite(rawP995)
                ? Math.max(0.0f, Math.min(2.0f, (float)(rawP995 * iris26714PacketScale)))
                : Float.NaN;
        if (Float.isFinite(iris26714NormalizedP995))
            mMotion26708P995Max = Math.max(mMotion26708P995Max, iris26714NormalizedP995);
        if (broad) mMotion26708BroadVotes++; if (mixed) mMotion26708MixedVotes++; if (compact) mMotion26708CompactVotes++;
        mMotion26708PhaseCount++; mMotion26708PhaseExpected = (phase + 1) % 9; if (mMotion26708PhaseCount != 9) return;
        boolean any = mMotion26708HighlightSamplesSum >= MOTION_26496_MIN_HIGHLIGHT_SAMPLES
                || mMotion26708CoherentCellsSum > 0 || mMotion26708BroadVotes > 0
                || mMotion26708MixedVotes > 0 || mMotion26708CompactVotes > 0;
        boolean strong = (mMotion26708CompactVotes >= 2 && mMotion26708CoherentCellsSum >= 2 && mMotion26708PeakQuadMax >= 2)
                || (mMotion26708P995Max >= 0.90f && mMotion26708HighlightSamplesSum >= 9);
        mMotion26708PublishedClass = !any ? 0 : (strong ? 2 : 1);
        mMotion26708PublishedTimestampNs = timestampNs; mMotion26708PublishedGeneration = generation;
        /* P99.5 above is normalized to the packet's phase-0 energy, so publish that same
         * radiometric domain rather than the final phase's possibly different HAL energy. */
        mMotion26708PublishedExposureEnergy = mMotion26708ClassifierExposureEnergy;
        mMotion26709PublishedP995 = mMotion26708P995Max;
        mMotion26709PublishedHighlightSamples = mMotion26708HighlightSamplesSum;
        mMotion26709PublishedCoherentCells = mMotion26708CoherentCellsSum;
        mMotion26709PublishedBroadVotes = mMotion26708BroadVotes;
        mMotion26709PublishedMixedVotes = mMotion26708MixedVotes;
        mMotion26709PublishedCompactVotes = mMotion26708CompactVotes;
        mMotion26709PublishedFloorFraction = mMotion26380RawFloorFraction;
        mMotion26709PublishedShadowFraction = mMotion26380RawShadowFraction;
        mMotion26709PublishedMeanSignal = mMotion26380RawMeanSignal;
        if (mMotion26708PublishedClass != mMotion26816LastLoggedReferenceClass
                || generation != mMotion26816LastLoggedReferenceGeneration) {
            Log.i(TAG, "IRIS_26816_REFERENCE_METER_CHANGE class=" + mMotion26708PublishedClass
                    + " completePhases=9 generation=" + generation + " exposureEnergy=" + energy
                    + " highlightSamplesSum=" + mMotion26708HighlightSamplesSum + " coherentCellsSum=" + mMotion26708CoherentCellsSum
                    + " peakQuadMax=" + mMotion26708PeakQuadMax + " p995Max=" + mMotion26708P995Max
                    + " broadVotes=" + mMotion26708BroadVotes + " mixedVotes=" + mMotion26708MixedVotes
                    + " compactVotes=" + mMotion26708CompactVotes
                    + " packetReferenceEnergy=" + mMotion26708PublishedExposureEnergy
                    + " exposureNormalized26714=true signedAdaptiveReference=true"
                    + " previewPresentationFrameMatched=true");
            mMotion26816LastLoggedReferenceClass = mMotion26708PublishedClass;
            mMotion26816LastLoggedReferenceGeneration = generation;
        }
        resetMotion26708PhaseAccumulator();
    }
    private float motion26708FrozenShortProtectionEv(long shutterTimestampNs, long normalExposureNs, int normalIso) {
        if (shutterTimestampNs <= 0L || normalExposureNs <= 0L || normalIso <= 0
                || mMotion26708PublishedTimestampNs <= 0L || mMotion26708PublishedGeneration != mIris26548CameraHealthGeneration) return 0.0f;
        long ageNs = shutterTimestampNs - mMotion26708PublishedTimestampNs;
        if (ageNs < 0L || ageNs > MOTION_26708_CLASS_FRESH_NS) return 0.0f;
        double normalEnergy = (double) normalExposureNs * (double) normalIso;
        if (!Double.isFinite(mMotion26708PublishedExposureEnergy) || mMotion26708PublishedExposureEnergy <= 0.0) return 0.0f;
        double evDelta = Math.abs(Math.log(normalEnergy / mMotion26708PublishedExposureEnergy) / Math.log(2.0));
        if (evDelta > 0.02) return 0.0f;
        return mMotion26708PublishedClass == 2 ? MOTION_26708_SHORT_STRONG_EV
                : (mMotion26708PublishedClass == 1 ? MOTION_26708_SHORT_MODERATE_EV : 0.0f);
    }

    /* IRIS_26680_SCENE_INDEPENDENT_STABLE_PREVIEW_OWNER
     * HAL AE/AWB owns initial exposure/color convergence. Iris only latches a settled HAL state
     * against transient scene-content changes and releases it on sustained physical camera motion. */
    private void resetMotion26680StablePreviewAuthority(@NonNull String reason) {
        mMotion26680PreviewLatched = false;
        mMotion26680AeLockApplied = false;
        mMotion26680AwbLockApplied = false;
        mMotion26680StableFrames = 0;
        mMotion26680StationaryFrames = 0;
        mMotion26680ReframeMotionFrames = 0;
        mMotion26680LastExposureEnergy = Double.NaN;
        mMotion26680LatchGeneration = mIris26548CameraHealthGeneration;
        clearMotion26708HighlightClassifier(reason);
        mMotion26709HalBaselineReady = false;
        mMotion26709ReferenceSettled = false;
        mMotion26709ReleasePending = false;
        mMotion26709HalBaseCompSteps = 0;
        mMotion26709TargetCompSteps = 0;
        mMotion26709AeStepEv = 0.0f;
        mMotion26709HalBaselineEnergy = Double.NaN;
        mMotion26709HalBaselineExposureNs = 0L;
        mMotion26709HalBaselineIso = 0;
        mMotion26709LastConsumedMeterTimestampNs = 0L;
        mMotion26710DecisionIssued = false;
        mMotion26710ManualReferenceActive = false;
        mMotion26710TargetExposureNs = 0L;
        mMotion26710TargetIso = 0;
        mMotion26710TargetEnergy = Double.NaN;
        mMotion26710TargetProtectionEv = 0.0f;
        mMotion26710TargetObserveFrames = 0;
        mMotion26710HalBaselineHighlightFraction = Float.NaN;
        mMotion26710HalBaselineFloorFraction = Float.NaN;
        mMotion26710HalBaselineShadowFraction = Float.NaN;
        mMotion26710HalBaselineMeanSignal = Float.NaN;
        mMotion26709FrozenCaptureProtectionEv = 0.0f;
        mMotion26711LockPoseValid = false;
        mMotion26711ReframeSettledFrames = 0;
        mMotion26711LockedSceneSignature = null;
        mMotion26711LastSceneSignatureEvalTimestampNs = 0L;
        mMotion26711SceneChangeFrames = 0;
        mMotion26711LastSceneChangedTiles = 0;
        mMotion26711LockedResultMismatchFrames = 0;
        mMotion26711PreviewTransitionHold = false;
        mMotion26712NavigationFrames = 0;
        mMotion26712NavigationStartMs = 0L;
        mMotion26712LastNetAngleDeg = 0.0f;
        mMotion26712LastSceneEvalTimestampNs = 0L;
        mMotion26712WholeFrameSamples = 0;
        mMotion26712LastChangedTiles = 0;
        mMotion26712LastMeanTileEv = 0.0f;
        mMotion26712TargetPhysicalOffsetEv = 0.0f;
        mMotion26713ObservationPending = false;
        mMotion26713ObservationStartMs = 0L;
        mMotion26714ObservationStartSensorTimestampNs = 0L;
        mMotion26843FastProtectObservation = false;
        mMotion26713RecipeReady = false;
        mMotion26713RecipeExposureNs = 0L;
        mMotion26713RecipeIso = 0;
        mMotion26713RecipeEnergy = Double.NaN;
        mMotion26713RecipeOffsetEv = 0.0f;
        mMotion26713RecipeBaselineEnergy = Double.NaN;
        mMotion26713RecipeBaselineTimestampNs = 0L;
        mMotion26713RecipeGeneration = -1L;
        mMotion26713RecipeMotionFrames = 0;
        mMotion26841PreviewCompBaseReady = false;
        mMotion26841PreviewBaseCompSteps = 0;
        mMotion26841PreviewAppliedCompSteps = 0;
        mMotion26841PreviewAeStepEv = 0.0f;
        /* Post-capture HAL restore is a separate live-session transaction and is not cleared here. */
        /* IRIS_26705_NORMAL_AE_SHORT_HEADROOM_OWNER
         * No 26701 transaction survives: NORMAL compensation is never changed by HDR logic. */

        /* Retire any state belonging to the older continuously-reactive HDR reference owner. */
        mMotion26661ReferenceBaseReady = false;
        mMotion26661ReferenceBaseSteps = 0;
        mMotion26661ReferenceAppliedProtectionSteps = 0;
        mMotion26661ReferenceCandidateProtectionSteps = 0;
        mMotion26661ReferenceCandidateFrames = 0;
        mMotion26661ReferenceAppliedProtectionEv = 0.0f;
        mMotion26662AeBaselineStableFrames = 0;
        synchronized (mMotion26662PreviewResultLock) {
            java.util.Arrays.fill(mMotion26662PreviewResultTimestampNs, 0L);
            java.util.Arrays.fill(mMotion26662PreviewResultProtectionEv, 0.0f);
            mMotion26662PreviewResultWriteIndex = 0;
        }
        Log.i(TAG, "IRIS_26680_STABLE_PREVIEW_RESET generation="
                + mIris26548CameraHealthGeneration + " reason=" + reason);
    }

    /* IRIS_26705_ADAPTIVE_SHORT_ONLY_HEADROOM
     * Translate the same read-only RAW highlight evidence that previously darkened NORMAL into
     * extra headroom for the isolated SHORT only. Strong compact/coherent highlights receive up to
     * +2.5 EV beyond the inherited -2.5 EV SHORT, reproducing the useful highlight depth without
     * reducing NORMAL exposure/SNR. */
    private float motion26705ShortExtraProtectionEv(long sensorTs) {
        long rawAgeNs = mMotion26380RawSignalTimestampNs <= 0L
                ? Long.MAX_VALUE : Math.abs(sensorTs - mMotion26380RawSignalTimestampNs);
        if (sensorTs <= 0L || rawAgeNs > 180_000_000L
                || mMotion26380RawSampleCount < 64
                || !Float.isFinite(mMotion26380RawHighlightFraction)) {
            return 0.0f;
        }
        long highlightEvidenceAgeNs = mMotion26496RecentHighlightEvidenceTimestampNs <= 0L
                ? Long.MAX_VALUE
                : Math.abs(sensorTs - mMotion26496RecentHighlightEvidenceTimestampNs);
        long hdrAgeNs = mMotion26608RecentHdrConflictTimestampNs <= 0L
                ? Long.MAX_VALUE
                : Math.abs(sensorTs - mMotion26608RecentHdrConflictTimestampNs);
        boolean spatialHighlight = mMotion26496RawHighlightSampleCount
                >= MOTION_26496_MIN_HIGHLIGHT_SAMPLES
                || mMotion26496RawCoherentHighlightCells > 0
                || highlightEvidenceAgeNs <= MOTION_26496_HIGHLIGHT_EVIDENCE_HOLD_NS;
        boolean hdrConflict = mMotion26608CurrentHdrConflict
                || hdrAgeNs <= MOTION_26608_HDR_CONFLICT_HOLD_NS;
        if (!spatialHighlight && !hdrConflict) return 0.0f;

        float extraEv = 0.0f;
        if (mMotion26608BroadHdrConflict) extraEv = Math.max(extraEv, 0.75f);
        if (mMotion26608MixedHdrConflict) extraEv = Math.max(extraEv, 1.25f);
        if (mMotion26608CompactHdrConflict) extraEv = Math.max(extraEv, 1.75f);
        if (mMotion26496RawCoherentHighlightCells >= 2) extraEv = Math.max(extraEv, 1.25f);
        if (mMotion26496RawCoherentHighlightCells >= 4) extraEv = Math.max(extraEv, 2.0f);
        if (mMotion26496RawPeakQuadHighlightPhases >= 3) extraEv = Math.max(extraEv, 2.25f);

        if (Float.isFinite(mMotion26608RawP995)) {
            if (mMotion26608RawP995 >= 0.90f) extraEv = Math.max(extraEv, 2.5f);
            else if (mMotion26608RawP995 >= 0.72f) extraEv = Math.max(extraEv, 2.0f);
            else if (mMotion26608RawP995 >= 0.55f) extraEv = Math.max(extraEv, 1.5f);
            else if (mMotion26608RawP995 >= 0.35f && hdrConflict)
                extraEv = Math.max(extraEv, 1.0f);
        }
        if (mMotion26380RawHighlightFraction >= MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER) {
            float clipPressure = motion26368Clamp01(
                    (mMotion26380RawHighlightFraction - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER)
                            / (0.030f - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER));
            extraEv = Math.max(extraEv, 1.25f + 1.25f * clipPressure);
        }
        return Math.max(0.0f, Math.min(MOTION_26705_SHORT_EXTRA_MAX_EV, extraEv));
    }

    private static float motion26711AngleDistanceDeg(float a, float b) {
        float d = Math.abs(a - b) % 360.0f;
        return d > 180.0f ? 360.0f - d : d;
    }

    private void motion26711CaptureLockPoseAndScene() {
        try {
            if (PhotonCamera.getGyro() != null) {
                mMotion26711LockYawDeg = PhotonCamera.getGyro().getYaw();
                mMotion26711LockPitchDeg = PhotonCamera.getGyro().getPitch();
                mMotion26711LockRollDeg = PhotonCamera.getGyro().getRoll();
                mMotion26711LockPoseValid = true;
            }
        } catch (Exception ignored) {
            mMotion26711LockPoseValid = false;
        }
        float[] latest = mMotion26711LatestSceneSignature;
        mMotion26711LockedSceneSignature = latest == null ? null : latest.clone();
        mMotion26711LastSceneSignatureEvalTimestampNs = mMotion26711LatestSceneSignatureTimestampNs;
        mMotion26711ReframeSettledFrames = 0;
        mMotion26711SceneChangeFrames = 0;
        mMotion26711LastSceneChangedTiles = 0;
        mMotion26711LockedResultMismatchFrames = 0;
        mMotion26712NavigationFrames = 0;
        mMotion26712NavigationStartMs = 0L;
        mMotion26712LastNetAngleDeg = 0.0f;
        mMotion26712LastSceneEvalTimestampNs = mMotion26711LatestSceneSignatureTimestampNs;
        mMotion26712WholeFrameSamples = 0;
        mMotion26712LastChangedTiles = 0;
        mMotion26712LastMeanTileEv = 0.0f;
    }

    private boolean motion26711PoseReframeConfirmed(int shakiness) {
        if (!mMotion26711LockPoseValid || PhotonCamera.getGyro() == null) return false;
        try {
            float yaw = PhotonCamera.getGyro().getYaw();
            float pitch = PhotonCamera.getGyro().getPitch();
            float roll = PhotonCamera.getGyro().getRoll();
            float dy = motion26711AngleDistanceDeg(yaw, mMotion26711LockYawDeg);
            float dp = motion26711AngleDistanceDeg(pitch, mMotion26711LockPitchDeg);
            float dr = motion26711AngleDistanceDeg(roll, mMotion26711LockRollDeg);
            float netAngle = (float)Math.sqrt(dy * dy + dp * dp + 0.50f * dr * dr);
            if (netAngle >= MOTION_26711_REFRAME_ANGLE_DEG
                    && shakiness <= MOTION_26711_REFRAME_SETTLED_SHAKINESS) {
                mMotion26711ReframeSettledFrames++;
            } else if (netAngle < MOTION_26711_REFRAME_ANGLE_DEG * 0.70f) {
                /* Returning hand jerk: explicitly forget the candidate instead of unlocking. */
                mMotion26711ReframeSettledFrames = 0;
            } else if (shakiness > MOTION_26711_REFRAME_SETTLED_SHAKINESS) {
                /* Camera is still moving; do not call motion itself a new scene. */
                mMotion26711ReframeSettledFrames = 0;
            }
            return mMotion26711ReframeSettledFrames >= MOTION_26711_REFRAME_SETTLED_FRAMES;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean motion26711WholeFrameSceneReplacementConfirmed() {
        float[] base = mMotion26711LockedSceneSignature;
        float[] now = mMotion26711LatestSceneSignature;
        long ts = mMotion26711LatestSceneSignatureTimestampNs;
        if (base == null || now == null || base.length != MOTION_26711_SCENE_TILES
                || now.length != MOTION_26711_SCENE_TILES || ts <= 0L
                || ts == mMotion26711LastSceneSignatureEvalTimestampNs) return false;
        mMotion26711LastSceneSignatureEvalTimestampNs = ts;
        int changed = 0;
        double evSum = 0.0;
        for (int i = 0; i < MOTION_26711_SCENE_TILES; i++) {
            double a = Math.max(0.02, base[i]);
            double b = Math.max(0.02, now[i]);
            double ev = Math.abs(Math.log(b / a) / Math.log(2.0));
            evSum += ev;
            if (ev >= MOTION_26711_SCENE_TILE_CHANGE_EV) changed++;
        }
        mMotion26711LastSceneChangedTiles = changed;
        double meanEv = evSum / MOTION_26711_SCENE_TILES;
        if (changed >= MOTION_26711_SCENE_CHANGED_TILES && meanEv >= 0.65) {
            mMotion26711SceneChangeFrames++;
        } else {
            mMotion26711SceneChangeFrames = 0;
        }
        return mMotion26711SceneChangeFrames >= MOTION_26711_SCENE_CHANGE_CONFIRM_FRAMES;
    }

    /* IRIS_26712_SEMANTIC_NAVIGATION_RELEASE
     * Release capture exposure while intentional navigation is underway, not after the camera
     * becomes still. A real reframe is supported by sustained net pose travel and/or broad
     * exposure-normalized structural replacement. Local subject/TV/flicker motion cannot vote
     * enough tiles, and a hand jerk that returns toward the lock pose resets the candidate.
     */
    private boolean motion26712NavigationConfirmed() {
        if (!mMotion26711LockPoseValid || PhotonCamera.getGyro() == null) return false;
        final long nowMs = SystemClock.elapsedRealtime();
        float netAngle;
        try {
            float yaw = PhotonCamera.getGyro().getYaw();
            float pitch = PhotonCamera.getGyro().getPitch();
            float roll = PhotonCamera.getGyro().getRoll();
            float dy = motion26711AngleDistanceDeg(yaw, mMotion26711LockYawDeg);
            float dp = motion26711AngleDistanceDeg(pitch, mMotion26711LockPitchDeg);
            float dr = motion26711AngleDistanceDeg(roll, mMotion26711LockRollDeg);
            netAngle = (float)Math.sqrt(dy * dy + dp * dp + 0.50f * dr * dr);
        } catch (Exception e) {
            return false;
        }

        int changedTiles = mMotion26712LastChangedTiles;
        float meanTileEv = mMotion26712LastMeanTileEv;
        float[] base = mMotion26711LockedSceneSignature;
        float[] now = mMotion26711LatestSceneSignature;
        long sceneTs = mMotion26711LatestSceneSignatureTimestampNs;
        if (base != null && now != null && base.length == MOTION_26711_SCENE_TILES
                && now.length == MOTION_26711_SCENE_TILES && sceneTs > 0L
                && sceneTs != mMotion26712LastSceneEvalTimestampNs) {
            mMotion26712LastSceneEvalTimestampNs = sceneTs;
            int changed = 0;
            double evSum = 0.0;
            for (int i = 0; i < MOTION_26711_SCENE_TILES; i++) {
                double a = Math.max(0.02, base[i]);
                double b = Math.max(0.02, now[i]);
                double ev = Math.abs(Math.log(b / a) / Math.log(2.0));
                evSum += ev;
                if (ev >= MOTION_26712_SCENE_TILE_CHANGE_EV) changed++;
            }
            changedTiles = changed;
            meanTileEv = (float)(evSum / MOTION_26711_SCENE_TILES);
            mMotion26712LastChangedTiles = changedTiles;
            mMotion26712LastMeanTileEv = meanTileEv;
            if (changedTiles >= MOTION_26712_WHOLE_FRAME_TILES && meanTileEv >= 0.50f) {
                mMotion26712WholeFrameSamples++;
            } else {
                mMotion26712WholeFrameSamples = 0;
            }
        }

        if (netAngle <= MOTION_26712_NAV_RETURN_ANGLE_DEG) {
            mMotion26712NavigationFrames = 0;
            mMotion26712NavigationStartMs = 0L;
            mMotion26712LastNetAngleDeg = netAngle;
            return false;
        }

        boolean outward = netAngle + 0.20f >= mMotion26712LastNetAngleDeg;
        if (netAngle >= MOTION_26712_NAV_MIN_ANGLE_DEG && outward) {
            if (mMotion26712NavigationFrames == 0) mMotion26712NavigationStartMs = nowMs;
            mMotion26712NavigationFrames++;
        } else if (netAngle + 0.55f < mMotion26712LastNetAngleDeg) {
            mMotion26712NavigationFrames = 0;
            mMotion26712NavigationStartMs = 0L;
        }
        mMotion26712LastNetAngleDeg = netAngle;

        long candidateAgeMs = mMotion26712NavigationStartMs > 0L
                ? nowMs - mMotion26712NavigationStartMs : 0L;
        boolean sustainedTravel = mMotion26712NavigationFrames >= MOTION_26712_NAV_CONFIRM_FRAMES
                && candidateAgeMs >= MOTION_26712_NAV_CONFIRM_MS;
        boolean structuralSupport = changedTiles >= MOTION_26712_NAV_STRUCTURAL_TILES
                && meanTileEv >= 0.35f;
        boolean strongTravel = netAngle >= MOTION_26712_NAV_STRONG_ANGLE_DEG;
        boolean wholeFrameReplacement =
                mMotion26712WholeFrameSamples >= MOTION_26712_WHOLE_FRAME_CONFIRM_SAMPLES;

        if ((sustainedTravel && (strongTravel || structuralSupport)) || wholeFrameReplacement) {
            Log.i(TAG, "IRIS_26712_NAVIGATION_CONFIRMED"
                    + " netAngleDeg=" + netAngle
                    + " navigationFrames=" + mMotion26712NavigationFrames
                    + " candidateAgeMs=" + candidateAgeMs
                    + " changedTiles=" + changedTiles
                    + " meanTileEv=" + meanTileEv
                    + " wholeFrameSamples=" + mMotion26712WholeFrameSamples
                    + " localSubjectMotionCannotRelease=true");
            return true;
        }
        return false;
    }

    private boolean motion26711LockedManualRequestMatchesBuilder() {
        if (mPreviewRequestBuilder == null || !mMotion26710ManualReferenceActive
                || mMotion26710TargetExposureNs <= 0L || mMotion26710TargetIso <= 0) return false;
        Integer ae = mPreviewRequestBuilder.get(CaptureRequest.CONTROL_AE_MODE);
        Long exp = mPreviewRequestBuilder.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
        Integer iso = mPreviewRequestBuilder.get(CaptureRequest.SENSOR_SENSITIVITY);
        return ae != null && ae == CaptureRequest.CONTROL_AE_MODE_OFF
                && exp != null && exp == mMotion26710TargetExposureNs
                && iso != null && iso == mMotion26710TargetIso;
    }

    private void motion26711ReassertLockedManualReference(@NonNull String reason) {
        if (mPreviewRequestBuilder == null || mCaptureSession == null
                || !mMotion26710ManualReferenceActive
                || mMotion26710TargetExposureNs <= 0L || mMotion26710TargetIso <= 0) return;
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_OFF);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME,
                    mMotion26710TargetExposureNs);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY,
                    mMotion26710TargetIso);
            mMotion26711PreviewTransitionHold = true;
            rebuildPreviewBuilder();
            Log.w(TAG, "IRIS_26711_LOCK_REASSERT reason=" + reason
                    + " targetExposureNs=" + mMotion26710TargetExposureNs
                    + " targetIso=" + mMotion26710TargetIso
                    + " exposureRecompute=false sameFrozenTarget=true");
        } catch (IllegalArgumentException | IllegalStateException e) {
            Log.w(TAG, "IRIS_26711 lock reassert skipped: " + e.getClass().getSimpleName());
        }
    }

    public boolean shouldHoldMotion26711PreviewExposureTransition() {
        /* IRIS_26712_NO_VISIBLE_PREVIEW_FREEZE
         * 26712 never freezes the OES viewfinder for Iris exposure machinery. Every physical
         * result is presented continuously; exact timestamp-owned inverse exposure compensation
         * hides the capture offset instead. This preserves 26708-style motion/cadence. */
        return false;
    }

    private void motion26711ReleaseToHalAfterPhysicalCapture() {
        if (!isZslMode() || mPreviewRequestBuilder == null || mCaptureSession == null) return;
        try {
            /* IRIS_26712_POST_CAPTURE_HAL_LIVE_IMMEDIATE
             * Physical capture ownership ends at immutable-batch formation. Do not freeze the
             * viewfinder waiting for HAL convergence; return the repeating request to normal
             * AE/0EV immediately and let the visible preview follow HAL while processing runs. */
            mMotion26711PreviewTransitionHold = false;
            mMotion26711PostCaptureHalRestorePending = false;
            mMotion26711PostCaptureHalConfirmFrames = 0;
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            final int iris26841RestoreComp = mMotion26841PreviewCompBaseReady
                    ? mMotion26841PreviewAppliedCompSteps : 0;
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    iris26841RestoreComp);
            if (mMotion26680AwbLockApplied) {
                mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AWB_LOCK, false);
            }
            mMotion26710ManualReferenceActive = false;
            mMotion26680PreviewLatched = false;
            mMotion26680AeLockApplied = false;
            mMotion26680AwbLockApplied = false;
            mMotion26709HalBaselineReady = false;
            mMotion26709ReferenceSettled = false;
            mMotion26709ReleasePending = false;
            mMotion26709HalBaselineEnergy = Double.NaN;
            mMotion26709HalBaselineExposureNs = 0L;
            mMotion26709HalBaselineIso = 0;
            mMotion26709LastConsumedMeterTimestampNs = 0L;
            mMotion26710DecisionIssued = false;
            mMotion26710TargetExposureNs = 0L;
            mMotion26710TargetIso = 0;
            mMotion26710TargetEnergy = Double.NaN;
            mMotion26710TargetProtectionEv = 0.0f;
            mMotion26712TargetPhysicalOffsetEv = 0.0f;
            mMotion26680StableFrames = 0;
            mMotion26680StationaryFrames = 0;
            mMotion26711LockPoseValid = false;
            mMotion26711LockedSceneSignature = null;
            mMotion26712NavigationFrames = 0;
            mMotion26712NavigationStartMs = 0L;
            mMotion26712WholeFrameSamples = 0;
            rebuildPreviewBuilder();
            Log.i(TAG, "IRIS_26712_PHYSICAL_CAPTURE_COMPLETE_HAL_LIVE_IMMEDIATE"
                    + " aeMode=ON compensationSteps=" + iris26841RestoreComp
                    + " processingIndependent=true"
                    + " immutableBatchAlreadyFrozen=true waitForAeConvergence=false"
                    + " previewHold=false");
        } catch (IllegalArgumentException | IllegalStateException e) {
            mMotion26711PreviewTransitionHold = false;
            mMotion26711PostCaptureHalRestorePending = false;
            Log.w(TAG, "IRIS_26712 post-capture HAL release skipped: "
                    + e.getClass().getSimpleName());
        }
    }

    private boolean motion26711HandlePostCaptureHalRestore(@NonNull TotalCaptureResult result) {
        if (!mMotion26711PostCaptureHalRestorePending) return false;
        Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
        Integer comp = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
        boolean aeOn = aeMode != null && aeMode != CaptureResult.CONTROL_AE_MODE_OFF;
        boolean zeroEv = comp == null || comp == 0;
        boolean settled = aeState == null
                || aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED
                || aeState == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED
                || aeState == CaptureResult.CONTROL_AE_STATE_LOCKED;
        if (aeOn && zeroEv && settled) {
            mMotion26711PostCaptureHalConfirmFrames++;
        } else {
            mMotion26711PostCaptureHalConfirmFrames = 0;
        }
        if (mMotion26711PostCaptureHalConfirmFrames >= MOTION_26711_POST_CAPTURE_HAL_CONFIRM_FRAMES) {
            mMotion26711PostCaptureHalRestorePending = false;
            mMotion26711PreviewTransitionHold = false;
            mMotion26711PostCaptureHalConfirmFrames = 0;
            Log.i(TAG, "IRIS_26711_POST_CAPTURE_HAL_RESTORED"
                    + " aeMode=" + aeMode + " compSteps=" + comp
                    + " processingMayContinue=true previewReleased=true");
        }
        return true;
    }

    /* IRIS_26712_ONE_SHOT_HAL_REFERENCE_OWNER
     * Exact ownership contract:
     *   HAL AE/AWB navigates visibly -> stable scene -> one RAW decision -> one hidden manual target.
     * Adjusted RAWs are capture evidence only and can never rewrite NORMAL. Local subject/TV/flicker
     * motion cannot release the epoch; semantic navigation releases to HAL during movement. */
    private void updateMotion26680StablePreviewAuthority(@NonNull TotalCaptureResult result) {
        /* IRIS_26713_CAPTURE_RECIPE_OBSERVER / IRIS_26841_SINGLE_TARGET_HAL_HDR_PREVIEW
         * HAL remains the continuous AE/AWB owner. 26713 solves one scene target; 26841 may publish
         * that final target once as bounded compensation, never as iterative sensor control. */
        if (!isZslMode() || mZslCapturing || burst
                || mPreviewRequestBuilder == null || mCaptureSession == null
                || mCameraCharacteristics == null) return;
        if (mMotion26680LatchGeneration != mIris26548CameraHealthGeneration) {
            resetMotion26680StablePreviewAuthority("generation-change");
        }

        Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
        Integer awbState = result.get(CaptureResult.CONTROL_AWB_STATE);
        Long exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (aeMode == null || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                || exposureNs == null || exposureNs <= 0L || iso == null || iso <= 0
                || sensorTs == null || sensorTs <= 0L) return;

        /* Hard preview isolation: no capture-domain exposure ever reaches presentation. */
        recordMotion26662PreviewProtection(sensorTs, 0.0f);
        if (isProcessing) return;

        final double exposureEnergy = (double) exposureNs * (double) iso;
        final double priorEnergy = mMotion26680LastExposureEnergy;
        mMotion26680LastExposureEnergy = exposureEnergy;

        final android.util.Range<Integer> iris26841AeRange = mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        final android.util.Rational iris26841AeStep = mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        final Integer iris26841ResultComp = result.get(
                CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
        final Integer iris26841BuilderComp = mPreviewRequestBuilder.get(
                CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        final boolean iris26841AeCompAvailable = iris26841AeRange != null
                && iris26841AeStep != null && iris26841AeStep.floatValue() > 0.0f;
        final boolean iris26841CanPublishPreviewTarget = iris26841AeCompAvailable
                && motion26713ManualSensorAvailable();
        if (iris26841AeCompAvailable && !mMotion26841PreviewCompBaseReady) {
            final int initialSteps = iris26841BuilderComp != null
                    ? iris26841BuilderComp : (iris26841ResultComp != null ? iris26841ResultComp : 0);
            mMotion26841PreviewBaseCompSteps = Math.max(iris26841AeRange.getLower(),
                    Math.min(iris26841AeRange.getUpper(), initialSteps));
            mMotion26841PreviewAppliedCompSteps = mMotion26841PreviewBaseCompSteps;
            mMotion26841PreviewAeStepEv = iris26841AeStep.floatValue();
            mMotion26841PreviewCompBaseReady = true;
            Log.i(TAG, "IRIS_26841_PREVIEW_COMP_BASE"
                    + " baseSteps=" + mMotion26841PreviewBaseCompSteps
                    + " stepEv=" + mMotion26841PreviewAeStepEv
                    + " halAeRemainsOn=true");
        }
        int shakiness = 0;
        try {
            if (PhotonCamera.getGyro() != null) {
                shakiness = Math.max(0, PhotonCamera.getGyro().getFilteredShakiness());
            }
        } catch (Exception ignored) {}

        if (mMotion26713RecipeReady) {
            /* IRIS_26714_RECIPE_SCENE_CONTINUITY
             * A cached recipe is only scene identity + EV intent. HAL may continue to settle,
             * people/TV may move, and hand tremor may occur without invalidating it. A sustained
             * net reframe or broad whole-frame structural replacement is the invalidation owner. */
            if (!iris26983DispatchOwnsManualPreview() && motion26712NavigationConfirmed()) {
                motion26713CancelRecipe("semantic-navigation");
            }
            return;
        }

        if (mMotion26713ObservationPending) {
            final long nowMs = android.os.SystemClock.elapsedRealtime();
            final long ageMs = nowMs - mMotion26713ObservationStartMs;
            if (motion26712NavigationConfirmed() && !mMotion26843FastProtectObservation) {
                motion26713CancelRecipe("observation-semantic-navigation");
                return;
            }
            if (ageMs > MOTION_26714_OBSERVATION_TIMEOUT_MS) {
                motion26713CancelRecipe("observation-timeout-no-fresh-meter");
                return;
            }
            if (mMotion26708PublishedTimestampNs <= 0L
                    || mMotion26708PublishedGeneration != mIris26548CameraHealthGeneration
                    || !Float.isFinite(mMotion26709PublishedP995)
                    || mMotion26709PublishedP995 <= 0.0f) return;
            long meterAgeNs = Math.abs(sensorTs - mMotion26708PublishedTimestampNs);
            if (mMotion26714ObservationStartSensorTimestampNs > 0L
                    && mMotion26708PublishedTimestampNs
                        < mMotion26714ObservationStartSensorTimestampNs
                            + MOTION_26714_NEW_SCENE_METER_DELAY_NS) return;
            if (meterAgeNs > MOTION_26709_METER_FRESH_NS
                    || !Double.isFinite(mMotion26708PublishedExposureEnergy)
                    || mMotion26708PublishedExposureEnergy <= 0.0) return;
            double meterEvMismatchSigned = Math.log(
                    mMotion26709HalBaselineEnergy / mMotion26708PublishedExposureEnergy)
                    / Math.log(2.0);
            double meterEvMismatch = Math.abs(meterEvMismatchSigned);
            if (meterEvMismatch > MOTION_26714_METER_NORMALIZE_MAX_EV) return;
            final double iris26714MeterScale =
                    mMotion26709HalBaselineEnergy / mMotion26708PublishedExposureEnergy;
            final float iris26714NormalizedP995 = Math.max(0.0f, Math.min(2.0f,
                    (float)(mMotion26709PublishedP995 * iris26714MeterScale)));
            final boolean iris26714FractionsDirect =
                    meterEvMismatch <= MOTION_26714_FRACTION_DIRECT_MAX_EV;

            mMotion26709LastConsumedMeterTimestampNs = mMotion26708PublishedTimestampNs;
            mMotion26710HalBaselineHighlightFraction = iris26714FractionsDirect
                    ? mMotion26380RawHighlightFraction : Float.NaN;
            mMotion26710HalBaselineFloorFraction = iris26714FractionsDirect
                    ? mMotion26709PublishedFloorFraction : Float.NaN;
            mMotion26710HalBaselineShadowFraction = iris26714FractionsDirect
                    ? mMotion26709PublishedShadowFraction : Float.NaN;
            mMotion26710HalBaselineMeanSignal = Float.isFinite(mMotion26709PublishedMeanSignal)
                    ? Math.max(0.0f, Math.min(1.0f,
                        (float)(mMotion26709PublishedMeanSignal * iris26714MeterScale)))
                    : Float.NaN;

            final boolean broadOrMixedHdr = mMotion26709PublishedBroadVotes > 0
                    || mMotion26709PublishedMixedVotes > 0;
            final boolean coherentHighlight = mMotion26709PublishedCoherentCells > 0;
            final boolean meaningfulHdr = broadOrMixedHdr
                    || (mMotion26709PublishedCompactVotes >= 2 && coherentHighlight);

            /* 26841 solves against the immutable user/HAL base compensation, not against whatever
             * protection is already being held. This prevents scene A protection from becoming the
             * new zero point in scene B and removes the old feedback/ratchet failure mode. */
            final int iris26841ObservedCompSteps = iris26841ResultComp != null
                    ? iris26841ResultComp
                    : (iris26841BuilderComp != null ? iris26841BuilderComp
                            : mMotion26841PreviewAppliedCompSteps);
            final float iris26841HeldProtectionEv = mMotion26841PreviewCompBaseReady
                    ? Math.max(0.0f, (mMotion26841PreviewBaseCompSteps
                            - iris26841ObservedCompSteps) * mMotion26841PreviewAeStepEv)
                    : 0.0f;
            final float iris26841BaseNormalizedP995 = Math.max(0.0f, Math.min(4.0f,
                    (float)(iris26714NormalizedP995
                            * Math.pow(2.0, iris26841HeldProtectionEv))));

            /* IRIS_26871_B_SENSOR_CLIP_EXPOSURE
             * A keeps 26710's HDR headroom/floor policy byte-for-byte.
             * B stops subtracting EV solely because a bright scene exists.
             * Demand fresh normalized RAW evidence of a meaningful saturated
             * area or a high near-white percentile, then protect only the
             * necessary sensor headroom; never invent a manual preview owner. */
            final boolean iris26871BExposure = iris26983MatchedNormalPolicySelected();
            float requestedProtectionEv = 0.0f;
            if (meaningfulHdr) {
                float radiometricGuide = iris26841BaseNormalizedP995;
                final float headroomTarget = iris26871BExposure
                        ? 0.94f : MOTION_26710_REFERENCE_HEADROOM_TARGET;
                if (radiometricGuide > headroomTarget) {
                    requestedProtectionEv = (float)(Math.log(
                            radiometricGuide / headroomTarget) / Math.log(2.0));
                }
                if (!iris26871BExposure && broadOrMixedHdr && radiometricGuide >= 0.45f) {
                    requestedProtectionEv = Math.max(
                            requestedProtectionEv, MOTION_26710_HDR_MIN_PROTECTION_EV);
                }
                boolean broadClip = Float.isFinite(mMotion26710HalBaselineHighlightFraction)
                        && mMotion26710HalBaselineHighlightFraction
                            >= MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER;
                boolean meaningfulClip = iris26871BExposure
                        ? iris26714FractionsDirect && broadClip
                                && (broadOrMixedHdr || coherentHighlight)
                        : broadClip || (coherentHighlight && broadOrMixedHdr);
                if (meaningfulClip) {
                    float fraction = Float.isFinite(mMotion26710HalBaselineHighlightFraction)
                            ? mMotion26710HalBaselineHighlightFraction
                            : MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER;
                    float clipPressure = motion26368Clamp01(
                            (fraction - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER)
                                / (0.030f - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER));
                    requestedProtectionEv = Math.max(requestedProtectionEv,
                            (iris26871BExposure ? 0.35f : MOTION_26710_CLIP_MIN_PROTECTION_EV)
                                    + 0.45f * clipPressure);
                }
            }
            requestedProtectionEv = Math.max(0.0f,
                    Math.min(MOTION_26709_MAX_RELATIVE_EV, requestedProtectionEv));
            if (requestedProtectionEv < MOTION_26710_DECISION_DEADBAND_EV) {
                requestedProtectionEv = 0.0f;
            }

            int iris26841TargetCompSteps = iris26841ObservedCompSteps;
            if (mMotion26841PreviewCompBaseReady && iris26841CanPublishPreviewTarget
                    && iris26841AeRange != null && mMotion26841PreviewAeStepEv > 0.0f) {
                final int protectionSteps = Math.max(0,
                        Math.round(requestedProtectionEv / mMotion26841PreviewAeStepEv));
                iris26841TargetCompSteps = Math.max(iris26841AeRange.getLower(),
                        Math.min(iris26841AeRange.getUpper(),
                                mMotion26841PreviewBaseCompSteps - protectionSteps));
                final float retargetEv = Math.abs(iris26841TargetCompSteps
                        - mMotion26841PreviewAppliedCompSteps) * mMotion26841PreviewAeStepEv;
                if (retargetEv < MOTION_26841_PREVIEW_RETARGET_DEADBAND_EV) {
                    iris26841TargetCompSteps = mMotion26841PreviewAppliedCompSteps;
                }
            }
            final float iris26841TargetDeltaEv = mMotion26841PreviewCompBaseReady
                    ? (iris26841TargetCompSteps - iris26841ObservedCompSteps)
                            * mMotion26841PreviewAeStepEv
                    : 0.0f;
            float requestedPhysicalOffsetEv = Math.max(-MOTION_26709_MAX_RELATIVE_EV,
                    Math.min(MOTION_26709_MAX_RELATIVE_EV, iris26841TargetDeltaEv));

            /* Preserve the successful 26713 dark-scene capture-only brighten intent. 26841 never
             * publishes positive compensation beyond the user's base to the live preview. */
            if (requestedProtectionEv <= 0.0f
                    && iris26841TargetCompSteps == mMotion26841PreviewBaseCompSteps
                    && Math.abs(iris26841TargetDeltaEv)
                        < MOTION_26841_PREVIEW_RETARGET_DEADBAND_EV
                    && Float.isFinite(mMotion26710HalBaselineFloorFraction)
                    && Float.isFinite(mMotion26710HalBaselineShadowFraction)
                    && Float.isFinite(mMotion26710HalBaselineMeanSignal)
                    && Float.isFinite(mMotion26710HalBaselineHighlightFraction)
                    && mMotion26710HalBaselineHighlightFraction < 0.0015f
                    && iris26714FractionsDirect
                    && iris26841BaseNormalizedP995 < 0.50f) {
                float floorNeed = motion26368Clamp01(
                        (mMotion26710HalBaselineFloorFraction - 0.20f) / (0.55f - 0.20f));
                float shadowNeed = motion26368Clamp01(
                        (mMotion26710HalBaselineShadowFraction - 0.40f) / (0.78f - 0.40f));
                float meanNeed = 1.0f - motion26368Clamp01(
                        (mMotion26710HalBaselineMeanSignal - 0.045f) / (0.16f - 0.045f));
                float brightenNeed = Math.max(floorNeed, 0.75f * shadowNeed)
                        * (0.40f + 0.60f * meanNeed);
                float requestedBrightenEv = Math.min(MOTION_26712_BRIGHTEN_MAX_EV,
                        0.85f * brightenNeed);
                if (requestedBrightenEv >= MOTION_26712_BRIGHTEN_MIN_EV) {
                    requestedPhysicalOffsetEv = requestedBrightenEv;
                }
            }

            if (!motion26713ManualSensorAvailable()) {
                requestedPhysicalOffsetEv = 0.0f;
            }
            android.util.Range<Long> exposureRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            android.util.Range<Integer> sensitivityRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if (exposureRange == null || sensitivityRange == null) {
                requestedPhysicalOffsetEv = 0.0f;
            }

            long targetExposureNs = mMotion26709HalBaselineExposureNs;
            int targetIso = mMotion26709HalBaselineIso;
            if (Math.abs(requestedPhysicalOffsetEv) >= MOTION_26710_DECISION_DEADBAND_EV
                    && exposureRange != null && sensitivityRange != null) {
                final double targetEnergy = mMotion26709HalBaselineEnergy
                        * Math.pow(2.0, requestedPhysicalOffsetEv);
                if (requestedPhysicalOffsetEv < 0.0f) {
                    targetExposureNs = Math.max(exposureRange.getLower(),
                            Math.min(exposureRange.getUpper(), mMotion26709HalBaselineExposureNs));
                    targetIso = (int)Math.round(targetEnergy / Math.max(1.0, targetExposureNs));
                    targetIso = Math.max(sensitivityRange.getLower(),
                            Math.min(Math.min(sensitivityRange.getUpper(), mMotion26709HalBaselineIso),
                                    targetIso));
                    double preliminaryEnergy = (double)targetExposureNs * (double)targetIso;
                    if (preliminaryEnergy > targetEnergy * 1.015) {
                        targetIso = sensitivityRange.getLower();
                        targetExposureNs = Math.round(targetEnergy / Math.max(1, targetIso));
                        targetExposureNs = Math.max(exposureRange.getLower(),
                                Math.min(Math.min(exposureRange.getUpper(),
                                        mMotion26709HalBaselineExposureNs), targetExposureNs));
                    }
                } else {
                    long shutterCeilingNs = Math.max(mMotion26709HalBaselineExposureNs,
                            iris26381MotionOpportunityCeilingNs(result));
                    shutterCeilingNs = Math.max(exposureRange.getLower(),
                            Math.min(exposureRange.getUpper(), shutterCeilingNs));
                    targetIso = Math.max(sensitivityRange.getLower(),
                            Math.min(sensitivityRange.getUpper(), mMotion26709HalBaselineIso));
                    targetExposureNs = Math.round(targetEnergy / Math.max(1, targetIso));
                    targetExposureNs = Math.max(mMotion26709HalBaselineExposureNs,
                            Math.min(shutterCeilingNs, targetExposureNs));
                    double preliminaryEnergy = (double)targetExposureNs * (double)targetIso;
                    if (preliminaryEnergy < targetEnergy * 0.985) {
                        targetIso = (int)Math.ceil(targetEnergy / Math.max(1.0, targetExposureNs));
                        targetIso = Math.max(mMotion26709HalBaselineIso,
                                Math.min(sensitivityRange.getUpper(), targetIso));
                    }
                }
            }

            final double quantizedEnergy = (double)targetExposureNs * (double)targetIso;
            float quantizedOffsetEv = (float)(Math.log(
                    quantizedEnergy / mMotion26709HalBaselineEnergy) / Math.log(2.0));
            quantizedOffsetEv = Math.max(-MOTION_26709_MAX_RELATIVE_EV,
                    Math.min(MOTION_26712_BRIGHTEN_MAX_EV, quantizedOffsetEv));
            if (Math.abs(quantizedOffsetEv) < 0.03f) quantizedOffsetEv = 0.0f;

            mMotion26710TargetExposureNs = targetExposureNs;
            mMotion26710TargetIso = targetIso;
            mMotion26710TargetEnergy = quantizedEnergy;
            mMotion26710TargetProtectionEv = Math.max(0.0f, -quantizedOffsetEv);
            mMotion26712TargetPhysicalOffsetEv = quantizedOffsetEv;
            mMotion26710DecisionIssued = true;
            mMotion26709ReferenceSettled = true;
            mMotion26713ObservationPending = false;
            mMotion26713ObservationStartMs = 0L;
            mMotion26714ObservationStartSensorTimestampNs = 0L;
            mMotion26843FastProtectObservation = false;
            mMotion26713RecipeReady = true;
            mMotion26713RecipeExposureNs = targetExposureNs;
            mMotion26713RecipeIso = targetIso;
            mMotion26713RecipeEnergy = quantizedEnergy;
            mMotion26713RecipeOffsetEv = quantizedOffsetEv;
            mMotion26713RecipeBaselineEnergy = mMotion26709HalBaselineEnergy;
            mMotion26713RecipeBaselineTimestampNs = sensorTs;
            mMotion26713RecipeGeneration = mIris26548CameraHealthGeneration;
            mMotion26713RecipeMotionFrames = 0;
            motion26711CaptureLockPoseAndScene();

            if (mMotion26841PreviewCompBaseReady && iris26841CanPublishPreviewTarget
                    && iris26841AeRange != null
                    && iris26841TargetCompSteps != mMotion26841PreviewAppliedCompSteps) {
                try {
                    mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
                    mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                            CaptureRequest.CONTROL_AE_MODE_ON);
                    mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                            iris26841TargetCompSteps);
                    mMotion26841PreviewAppliedCompSteps = iris26841TargetCompSteps;
                    mMotion26709TargetCompSteps = iris26841TargetCompSteps;
                    mMotion26709HalBaseCompSteps = mMotion26841PreviewBaseCompSteps;
                    mMotion26709AeStepEv = mMotion26841PreviewAeStepEv;
                    rebuildPreviewBuilder();
                    Log.i(TAG, "IRIS_26841_SINGLE_TARGET_HAL_HDR_PREVIEW"
                            + " baseSteps=" + mMotion26841PreviewBaseCompSteps
                            + " observedSteps=" + iris26841ObservedCompSteps
                            + " targetSteps=" + iris26841TargetCompSteps
                            + " stepEv=" + mMotion26841PreviewAeStepEv
                            + " requestedProtectionEv=" + requestedProtectionEv
                            + " targetDeltaEv=" + requestedPhysicalOffsetEv
                            + " baseNormalizedP995=" + iris26841BaseNormalizedP995
                            + " oneRequestUpdate=true iterative=false staircase=false"
                            + " old26412Dormant=true old26368Dormant=true old26662Dormant=true"
                            + " semanticRetargetDeadbandEv="
                            + MOTION_26841_PREVIEW_RETARGET_DEADBAND_EV);
                } catch (IllegalArgumentException | IllegalStateException e) {
                    Log.w(TAG, "IRIS_26841 preview target skipped: "
                            + e.getClass().getSimpleName());
                }
            } else if (mMotion26841PreviewCompBaseReady) {
                mMotion26709TargetCompSteps = mMotion26841PreviewAppliedCompSteps;
                mMotion26709HalBaseCompSteps = mMotion26841PreviewBaseCompSteps;
                mMotion26709AeStepEv = mMotion26841PreviewAeStepEv;
            }
            Log.i(TAG, "IRIS_26713_CAPTURE_RECIPE_READY"
                    + " halExposureNs=" + mMotion26709HalBaselineExposureNs
                    + " halIso=" + mMotion26709HalBaselineIso
                    + " targetExposureNs=" + targetExposureNs
                    + " targetIso=" + targetIso
                    + " targetPhysicalOffsetEv=" + quantizedOffsetEv
                    + " targetProtectionEv=" + mMotion26710TargetProtectionEv
                    + " rawP995Published=" + mMotion26709PublishedP995
                    + " rawP995NormalizedToHal=" + iris26714NormalizedP995
                    + " meterEvMismatch=" + meterEvMismatch
                    + " meterNormalized=true semanticMotionOnlyInvalidation=true"
                    + " previewMutation=26841_SINGLE_TARGET repeatingAeMode=HAL_ON"
                    + " captureDomainOnly=false zslNormalTracksSolvedTarget=true"
                    + " adjustedRawCannotVoteAgain=true");
            return;
        }

        /* IRIS_26843_FAST_PROTECTIVE_HDR_ARM
         * Do not wait for six stationary/stable preview results when fresh RAW evidence already
         * proves that highlight protection must become STRONGER than the compensation currently
         * held. This never computes or applies a different EV target; it only starts the existing
         * 26713 observation earlier. Brightening/release cannot use this path. */
        if (mMotion26841PreviewCompBaseReady && iris26841CanPublishPreviewTarget
                && mMotion26708PublishedTimestampNs > 0L
                && mMotion26708PublishedGeneration == mIris26548CameraHealthGeneration
                && Float.isFinite(mMotion26709PublishedP995)
                && mMotion26709PublishedP995 > 0.0f
                && Double.isFinite(mMotion26708PublishedExposureEnergy)
                && mMotion26708PublishedExposureEnergy > 0.0) {
            final long iris26843MeterAgeNs = Math.abs(sensorTs - mMotion26708PublishedTimestampNs);
            final double iris26843MismatchEv = Math.abs(Math.log(
                    exposureEnergy / mMotion26708PublishedExposureEnergy) / Math.log(2.0));
            if (iris26843MeterAgeNs <= MOTION_26709_METER_FRESH_NS
                    && iris26843MismatchEv <= MOTION_26714_METER_NORMALIZE_MAX_EV) {
                final float iris26843NormalizedP995 = Math.max(0.0f, Math.min(2.0f,
                        (float)(mMotion26709PublishedP995
                                * (exposureEnergy / mMotion26708PublishedExposureEnergy))));
                final int iris26843ObservedCompSteps = iris26841ResultComp != null
                        ? iris26841ResultComp
                        : (iris26841BuilderComp != null ? iris26841BuilderComp
                                : mMotion26841PreviewAppliedCompSteps);
                final float iris26843HeldProtectionEv = Math.max(0.0f,
                        (mMotion26841PreviewBaseCompSteps - iris26843ObservedCompSteps)
                                * mMotion26841PreviewAeStepEv);
                final float iris26843BaseP995 = Math.max(0.0f, Math.min(4.0f,
                        (float)(iris26843NormalizedP995
                                * Math.pow(2.0, iris26843HeldProtectionEv))));
                final boolean iris26843BroadOrMixed = mMotion26709PublishedBroadVotes > 0
                        || mMotion26709PublishedMixedVotes > 0;
                final boolean iris26843Coherent = mMotion26709PublishedCoherentCells > 0;
                final boolean iris26843MeaningfulHdr = iris26843BroadOrMixed
                        || (mMotion26709PublishedCompactVotes >= 2 && iris26843Coherent);
                final boolean iris26871BExposure = iris26983MatchedNormalPolicySelected();
                final float iris26871HeadroomTarget = iris26871BExposure
                        ? 0.94f : MOTION_26710_REFERENCE_HEADROOM_TARGET;
                float iris26843ProvenProtectionEv = 0.0f;
                if (iris26843MeaningfulHdr
                        && iris26843BaseP995 > iris26871HeadroomTarget) {
                    iris26843ProvenProtectionEv = (float)(Math.log(
                            iris26843BaseP995 / iris26871HeadroomTarget)
                            / Math.log(2.0));
                }
                if (!iris26871BExposure && iris26843BroadOrMixed
                        && iris26843BaseP995 >= 0.45f) {
                    iris26843ProvenProtectionEv = Math.max(iris26843ProvenProtectionEv,
                            MOTION_26710_HDR_MIN_PROTECTION_EV);
                }
                final boolean iris26843FractionsDirect =
                        iris26843MismatchEv <= MOTION_26714_FRACTION_DIRECT_MAX_EV;
                if (iris26843FractionsDirect && iris26843MeaningfulHdr
                        && Float.isFinite(mMotion26380RawHighlightFraction)
                        && mMotion26380RawHighlightFraction
                            >= MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER
                        && (!iris26871BExposure
                                || (iris26843BroadOrMixed || iris26843Coherent))) {
                    float iris26843ClipPressure = motion26368Clamp01(
                            (mMotion26380RawHighlightFraction
                                    - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER)
                                    / (0.030f - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER));
                    iris26843ProvenProtectionEv = Math.max(iris26843ProvenProtectionEv,
                            (iris26871BExposure ? 0.35f : MOTION_26710_CLIP_MIN_PROTECTION_EV)
                                    + 0.45f * iris26843ClipPressure);
                }
                iris26843ProvenProtectionEv = Math.max(0.0f,
                        Math.min(MOTION_26709_MAX_RELATIVE_EV, iris26843ProvenProtectionEv));
                if (iris26843ProvenProtectionEv
                        >= iris26843HeldProtectionEv + MOTION_26841_PREVIEW_RETARGET_DEADBAND_EV) {
                    mMotion26709HalBaselineReady = true;
                    mMotion26709ReferenceSettled = false;
                    mMotion26709HalBaselineEnergy = exposureEnergy;
                    mMotion26709HalBaselineExposureNs = exposureNs;
                    mMotion26709HalBaselineIso = iso;
                    mMotion26709LastConsumedMeterTimestampNs = 0L;
                    mMotion26710DecisionIssued = false;
                    mMotion26710ManualReferenceActive = false;
                    mMotion26710TargetExposureNs = 0L;
                    mMotion26710TargetIso = 0;
                    mMotion26710TargetEnergy = Double.NaN;
                    mMotion26710TargetProtectionEv = 0.0f;
                    mMotion26712TargetPhysicalOffsetEv = 0.0f;
                    mMotion26713ObservationPending = true;
                    mMotion26713ObservationStartMs = android.os.SystemClock.elapsedRealtime();
                    // The fast arm itself is driven by a classifier publication that was produced
                    // after semantic-navigation invalidation.  Reuse that already-fresh packet
                    // instead of forcing another 120 ms/new nine-phase packet before the unchanged
                    // 26713 solver may run.  The normal stable-start path below keeps its timestamp
                    // gate unchanged.
                    mMotion26714ObservationStartSensorTimestampNs = 0L;
                    mMotion26843FastProtectObservation = true;
                    motion26711CaptureLockPoseAndScene();
                    Log.i(TAG, "IRIS_26843_FAST_PROTECTIVE_HDR_ARM"
                            + " exposureNs=" + exposureNs + " iso=" + iso
                            + " baseP995=" + iris26843BaseP995
                            + " heldProtectionEv=" + iris26843HeldProtectionEv
                            + " provenProtectionEv=" + iris26843ProvenProtectionEv
                            + " bypassStableFrames=true reuseFreshProofMeter=true targetMathChanged=false"
                            + " darkenOnly=true brightenStillStablePath=true"
                            + " zslRefillParallel=true postShutterCorrectedNormalPreserved=true");
                    return;
                }
            }
        }

        if (shakiness > MOTION_26714_STATIONARY_SHAKINESS_THRESHOLD) {
            mMotion26680StableFrames = 0;
            mMotion26680StationaryFrames = 0;
            return;
        }
        mMotion26680StationaryFrames++;
        boolean aeSettled = aeState != null
                && (aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED
                    || aeState == CaptureResult.CONTROL_AE_STATE_LOCKED
                    || aeState == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED);
        boolean awbSettled = awbState == null
                || awbState == CaptureResult.CONTROL_AWB_STATE_CONVERGED
                || awbState == CaptureResult.CONTROL_AWB_STATE_LOCKED;
        boolean energyStable = !Double.isFinite(priorEnergy) || priorEnergy <= 0.0
                || Math.abs(Math.log(exposureEnergy / priorEnergy) / Math.log(2.0))
                    <= MOTION_26680_STABLE_ENERGY_EV;
        if (aeSettled && awbSettled && energyStable) mMotion26680StableFrames++;
        else mMotion26680StableFrames = 0;
        if (mMotion26680StableFrames < MOTION_26680_STABLE_CONFIRM_FRAMES) return;

        mMotion26709HalBaselineReady = true;
        mMotion26709ReferenceSettled = false;
        mMotion26709HalBaselineEnergy = exposureEnergy;
        mMotion26709HalBaselineExposureNs = exposureNs;
        mMotion26709HalBaselineIso = iso;
        mMotion26709LastConsumedMeterTimestampNs = 0L;
        mMotion26710DecisionIssued = false;
        mMotion26710ManualReferenceActive = false;
        mMotion26710TargetExposureNs = 0L;
        mMotion26710TargetIso = 0;
        mMotion26710TargetEnergy = Double.NaN;
        mMotion26710TargetProtectionEv = 0.0f;
        mMotion26712TargetPhysicalOffsetEv = 0.0f;
        mMotion26713ObservationPending = true;
        mMotion26713ObservationStartMs = android.os.SystemClock.elapsedRealtime();
        mMotion26714ObservationStartSensorTimestampNs = sensorTs;
        mMotion26843FastProtectObservation = false;
        motion26711CaptureLockPoseAndScene();
        Log.i(TAG, "IRIS_26713_HAL_OBSERVATION_START"
                + " exposureNs=" + exposureNs + " iso=" + iso
                + " stableFrames=" + mMotion26680StableFrames
                + " stationaryFrames=" + mMotion26680StationaryFrames
                + " previewMutation=26841_PENDING_SINGLE_TARGET aeLock=false awbLock=false"
                + " systemAeContinuous=true captureRecipePending=true"
                + " continuousNinePhaseMeterPreserved=true semanticNavigationOwner=true"
                + " newSceneMeterDelayNs=" + MOTION_26714_NEW_SCENE_METER_DELAY_NS);
    }

    /*
     * IRIS_26662_GOOGLE_HDR_REFERENCE_EXPOSURE_OWNER
     *
     * Preserve 26661's Google-style negative-only ZSL reference protection, but fix the two
     * measured runtime regressions from the chandelier/plant set:
     *   1) do not engage until HAL AE reports a stable baseline for several results;
     *   2) solve protection magnitude from CURRENT sensor-normalized RAW p99.5 only. Coherent
     *      highlight/HDR structure may trigger protection, but a held structure flag may never be
     *      multiplied by the already-applied EV and ratchet the reference progressively darker.
     */
    private void updateMotion26662GoogleReferenceExposureAuthority(
            @NonNull TotalCaptureResult result) {
        if (!isZslMode() || mZslCapturing || burst || isProcessing
                || mPreviewRequestBuilder == null || mCaptureSession == null
                || mCameraCharacteristics == null) {
            return;
        }

        Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
        Long actualExposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (aeMode == null || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                || actualExposure == null || actualExposure <= 0L
                || actualIso == null || actualIso <= 0 || sensorTs == null) {
            return;
        }

        android.util.Range<Integer> aeRange = mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        android.util.Rational aeStep = mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        if (aeRange == null || aeStep == null || aeStep.floatValue() <= 0.0f) return;
        final float stepEv = aeStep.floatValue();

        Integer builderSteps = mPreviewRequestBuilder.get(
                CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        int currentBuilderSteps = builderSteps != null ? builderSteps : 0;

        if (!mMotion26661ReferenceBaseReady) {
            boolean aeSettled = aeState != null
                    && (aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED
                        || aeState == CaptureResult.CONTROL_AE_STATE_LOCKED
                        || aeState == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED);
            if (!aeSettled) {
                mMotion26662AeBaselineStableFrames = 0;
                return;
            }
            mMotion26662AeBaselineStableFrames++;
            if (mMotion26662AeBaselineStableFrames < MOTION_26662_AE_BASELINE_CONFIRM_FRAMES) {
                return;
            }
            mMotion26661ReferenceBaseSteps = Math.max(
                    aeRange.getLower(), Math.min(aeRange.getUpper(), currentBuilderSteps));
            mMotion26661ReferenceAppliedProtectionSteps = 0;
            mMotion26661ReferenceCandidateProtectionSteps = 0;
            mMotion26661ReferenceCandidateFrames = 0;
            mMotion26661ReferenceAppliedProtectionEv = 0.0f;
            mMotion26661ReferenceBaseReady = true;
        } else {
            int expectedBuilderSteps = mMotion26661ReferenceBaseSteps
                    - mMotion26661ReferenceAppliedProtectionSteps;
            if (currentBuilderSteps != expectedBuilderSteps) {
                mMotion26661ReferenceBaseSteps = Math.max(
                        aeRange.getLower(), Math.min(aeRange.getUpper(), currentBuilderSteps));
                mMotion26661ReferenceAppliedProtectionSteps = 0;
                mMotion26661ReferenceCandidateProtectionSteps = 0;
                mMotion26661ReferenceCandidateFrames = 0;
                mMotion26661ReferenceAppliedProtectionEv = 0.0f;
            }
        }

        Integer resultCompSteps = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
        int observedSteps = resultCompSteps != null ? resultCompSteps : currentBuilderSteps;
        int observedProtectionSteps = Math.max(
                0, mMotion26661ReferenceBaseSteps - observedSteps);
        float observedProtectionEv = observedProtectionSteps * stepEv;
        recordMotion26662PreviewProtection(sensorTs, observedProtectionEv);

        long rawAgeNs = mMotion26380RawSignalTimestampNs <= 0L
                ? Long.MAX_VALUE : Math.abs(sensorTs - mMotion26380RawSignalTimestampNs);
        boolean rawFresh = rawAgeNs <= 180_000_000L
                && mMotion26380RawSampleCount >= 64
                && Float.isFinite(mMotion26380RawHighlightFraction)
                && Float.isFinite(mMotion26608RawP995);
        if (!rawFresh) return;

        /* Current radiometry owns the requested EV. Never use the held structured-peak value as
         * a magnitude, because 26661 showed that a value held at 1.0 was multiplied by the
         * already-applied protection and ratcheted 0.33 -> 0.67 -> 1.0 -> 1.33 -> 1.5 EV even
         * while measured RAW p99.5 had fallen safely below the headroom target. */
        float radiometricGuide = Math.max(0.0f, mMotion26608RawP995);
        float unbiasedGuide = radiometricGuide
                * (float) Math.pow(2.0, observedProtectionEv);

        long hdrAgeNs = mMotion26608RecentHdrConflictTimestampNs <= 0L
                ? Long.MAX_VALUE
                : Math.abs(sensorTs - mMotion26608RecentHdrConflictTimestampNs);
        boolean hdrConflict = mMotion26608CurrentHdrConflict
                || hdrAgeNs <= MOTION_26608_HDR_CONFLICT_HOLD_NS;
        boolean currentCoherentClip = mMotion26496RawCoherentHighlightCells > 0;
        boolean broadClip = mMotion26380RawHighlightFraction
                >= MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER;
        boolean currentMeaningfulClip = broadClip
                || (currentCoherentClip && mMotion26608CurrentHdrConflict);

        float requestedProtectionEv = 0.0f;
        if (hdrConflict || currentMeaningfulClip) {
            if (unbiasedGuide > MOTION_26661_REFERENCE_HEADROOM_TARGET) {
                requestedProtectionEv = (float) (
                        Math.log(unbiasedGuide / MOTION_26661_REFERENCE_HEADROOM_TARGET)
                                / Math.log(2.0));
            }
            if (mMotion26608CurrentHdrConflict && unbiasedGuide >= 0.45f) {
                requestedProtectionEv = Math.max(
                        requestedProtectionEv, MOTION_26661_HDR_MIN_PROTECTION_EV);
            }
            if (currentMeaningfulClip) {
                float clipPressure = motion26368Clamp01(
                        (mMotion26380RawHighlightFraction
                                - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER)
                                / (0.030f - MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER));
                float clipFloor = MOTION_26661_CLIP_MIN_PROTECTION_EV
                        + 0.45f * clipPressure;
                requestedProtectionEv = Math.max(requestedProtectionEv, clipFloor);
            }
        }
        requestedProtectionEv = Math.max(
                0.0f, Math.min(MOTION_26661_MAX_PROTECTION_EV, requestedProtectionEv));

        int maximumProtectionSteps = Math.max(
                0, mMotion26661ReferenceBaseSteps - aeRange.getLower());
        int desiredProtectionSteps = Math.max(
                0, Math.min(
                        maximumProtectionSteps,
                        Math.round(requestedProtectionEv / stepEv)));

        if (desiredProtectionSteps != mMotion26661ReferenceCandidateProtectionSteps) {
            mMotion26661ReferenceCandidateProtectionSteps = desiredProtectionSteps;
            mMotion26661ReferenceCandidateFrames = 1;
        } else {
            mMotion26661ReferenceCandidateFrames++;
        }

        int requiredConfirmFrames = desiredProtectionSteps
                > mMotion26661ReferenceAppliedProtectionSteps
                ? MOTION_26661_INCREASE_CONFIRM_FRAMES
                : MOTION_26661_RELEASE_CONFIRM_FRAMES;
        if (mMotion26661ReferenceCandidateFrames < requiredConfirmFrames) return;

        final boolean iris26676ProtectionIncrease = desiredProtectionSteps
                > mMotion26661ReferenceAppliedProtectionSteps;
        long nowMs = android.os.SystemClock.elapsedRealtime();
        /* IRIS_26676_SINGLE_STEP_HDR_ATTACK_OWNER
         * Do not cadence-limit a confirmed increase. Large scene transitions therefore move
         * directly to the current solved highlight-safe target instead of walking in 1/3 EV
         * generations. Release retains the proven 650 ms hysteresis/cadence. */
        if (!iris26676ProtectionIncrease
                && nowMs - mMotion26661ReferenceLastUpdateMs < MOTION_26661_MIN_UPDATE_MS) return;
        if (desiredProtectionSteps == mMotion26661ReferenceAppliedProtectionSteps) {
            mMotion26661ReferenceAppliedProtectionEv =
                    mMotion26661ReferenceAppliedProtectionSteps * stepEv;
            return;
        }

        int delta = desiredProtectionSteps - mMotion26661ReferenceAppliedProtectionSteps;
        int nextProtectionSteps;
        if (iris26676ProtectionIncrease) {
            nextProtectionSteps = desiredProtectionSteps;
        } else {
            int boundedReleaseDelta = Math.max(-2, Math.min(0, delta));
            nextProtectionSteps = mMotion26661ReferenceAppliedProtectionSteps + boundedReleaseDelta;
        }
        int targetSteps = mMotion26661ReferenceBaseSteps - nextProtectionSteps;
        targetSteps = Math.max(aeRange.getLower(), Math.min(aeRange.getUpper(), targetSteps));

        try {
            mPreviewRequestBuilder.set(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, targetSteps);
            mMotion26661ReferenceAppliedProtectionSteps =
                    Math.max(0, mMotion26661ReferenceBaseSteps - targetSteps);
            mMotion26661ReferenceAppliedProtectionEv =
                    mMotion26661ReferenceAppliedProtectionSteps * stepEv;
            mMotion26661ReferenceLastUpdateMs = nowMs;
            mMotion26661ReferenceCandidateFrames = 0;
            rebuildPreviewBuilder();

            Log.i(TAG, "IRIS_26662_GOOGLE_REFERENCE_AE"
                    + " actualExposureNs=" + actualExposure
                    + " actualIso=" + actualIso
                    + " aeState=" + aeState
                    + " baselineStableFrames=" + mMotion26662AeBaselineStableFrames
                    + " rawAgeMs=" + rawAgeNs / 1_000_000L
                    + " rawP995=" + mMotion26608RawP995
                    + " structuredPeakSecondDiagnostic=" + mMotion26608StructuredPeakSecond
                    + " radiometricGuide=" + radiometricGuide
                    + " observedProtectionEv=" + observedProtectionEv
                    + " unbiasedGuide=" + unbiasedGuide
                    + " rawHighlightFraction=" + mMotion26380RawHighlightFraction
                    + " currentCoherentClip=" + currentCoherentClip
                    + " currentHdrConflict=" + mMotion26608CurrentHdrConflict
                    + " heldHdrConflict=" + hdrConflict
                    + " requestedProtectionEv=" + requestedProtectionEv
                    + " appliedProtectionEv=" + mMotion26661ReferenceAppliedProtectionEv
                    + " baseSteps=" + mMotion26661ReferenceBaseSteps
                    + " targetSteps=" + targetSteps
                    + " halAeRemainsOn=true negativeOnly=true"
                    + " heldStructureCannotOwnMagnitude=true"
                    + " postShutterHighlightShort=false"
                    + " iris26676Attack="
                    + (iris26676ProtectionIncrease ? "singleConfirmedTarget" : "releaseHysteresis")
                    + " increaseCadenceMs=0 releaseCadenceMs=" + MOTION_26661_MIN_UPDATE_MS);
        } catch (IllegalArgumentException | IllegalStateException e) {
            Log.w(TAG, "IRIS_26662 reference AE protection skipped: "
                    + e.getClass().getSimpleName());
        }
    }


    /* IRIS_26909_B_SHUTTER_FIRST_SINGLE_OWNER
     * Per-physical-lens B only. The 26908 API36 HAL-priority feature is not
     * advertised by the user's phone; a negotiated manual-sensor repeating
     * request is the only standard Camera2 way to control both shutter and ISO.
     * Initial HAL AE and 26713/26841 own exposure/highlight convergence.
     * After that stable handoff, B owns one repeating AE-OFF shutter/ISO pair.
     * The pair preserves actual exposure energy and cap <=1/10 s; no
     * gyroscope/focal-length restriction applies. Only semantic navigation
     * (not television or local moving subjects) restores HAL AE and rearms
     * the existing HDR recipe. No request is inserted at shutter press.
     * This preserves one RAW + preview repeating stream and avoids the old
     * 26412/26710 competing reactive writers and their visible flashing.
     */
    private volatile long mIris26909ManualGeneration = -1L;
    private volatile boolean mIris26909ManualActive = false;
    private boolean mIris26909ManualUnavailable = false;
    private volatile long mIris26909ManualShutterNs = 0L;
    private volatile int mIris26909ManualIso = 0;
    private volatile long mIris26909ManualFrameDurationNs = 0L;
    /* IRIS_26968_B_FLICKER_SAFE_START
     * HAL AUTO anti-banding owns preview/ZSL from first frame until a physical
     * 100/120-Hz period is positively identified. Avoid the old 39ms AE-OFF
     * allocation when 26948 correctly reports unknown period (0). */
    private boolean mIris26968UnverifiedBHoldLogged = false;
    /* IRIS_26970_B_LIVE_SENSOR_METERING.
     * Camera2 scene-flicker state is confirmed on successive HAL result frames;
     * row-stripe verification remains the stronger rolling-shutter authority.
     * Neither screen brightness nor tonemapped preview pixel values enter AE. */
    private int mIris26970LastHalFlicker = -1;
    private int mIris26970HalFlickerSamples = 0;
    private long mIris26970HalFlickerLastTs = 0L;
    private long mIris26970LockedPeriodNs = 0L;

    private volatile int mIris26909ManualSeen = 0;
    private int mIris26909ManualViolations = 0;
    private long mIris26909ManualRequestMs = 0L;
    private float mIris26909InitialHighlightFraction = Float.NaN;
    /* IRIS_26911_ACTUAL_SCENE_NAVIGATION_GUARD: semantic motion alone cannot
     * relaunch HAL AE in a low-light scene; only repeated fresh RAW exposure
     * evidence, with an independent full-well highlight emergency, can do so. */
    private float mIris26911InitialRawMean = Float.NaN;
    private int mIris26911SceneChangeEvidence = 0;
    private long mIris26911LastSceneEvidenceTs = 0L;
    private volatile long mIris26911ManualReleaseEpoch = 0L;
    private long mIris26909LastLoggedActualExposureNs = 0L;
    private int mIris26909LastLoggedActualIso = 0;

    private boolean iris26909OwnsManualPreview() {
        return mIris26909ManualActive
                && mIris26909ManualGeneration == mIris26548CameraHealthGeneration
                && isZslMode() && iris26871BExposureSelected();
    }

    private boolean iris26909UserManualExposure() {
        return getParamController() != null
                && (getParamController().getCurrentExposureValue() != 0.0
                    || getParamController().getCurrentISOValue() != 0.0);
    }

    /* IRIS_26911_B_EXACT_SHUTTER_ISO_FRAME_OWNER
     * A 70 ms x 3205 frame is NOT a 100 ms x 2244 frame even though they
     * contain essentially equal AE energy. Physical shutter and ISO must
     * match the current manual request before a ZSL NORMAL may be admitted. */
    private boolean iris26911ExactBManualFrame(@NonNull TotalCaptureResult result) {
        if (!iris26909OwnsManualPreview()) return false;
        CaptureRequest request = result.getRequest();
        if (request == null) return false;
        Integer reqAe = request.get(CaptureRequest.CONTROL_AE_MODE);
        Long reqExposure = request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
        Integer reqIso = request.get(CaptureRequest.SENSOR_SENSITIVITY);
        Long actualExposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Integer actualAe = result.get(CaptureResult.CONTROL_AE_MODE);
        return Iris26911Continuity.exactManualFrame(
                reqAe, reqExposure, reqIso, actualAe, actualExposure, actualIso,
                mIris26909ManualShutterNs, mIris26909ManualIso,
                CaptureRequest.CONTROL_AE_MODE_OFF);
    }

    /* Read-only exact timestamp stage for the existing tiny GL preview sampler.
     * Stage 1 = settled HAL AE, 2 = verified current B manual pair, 0 = unknown.
     * No new 3A owner or camera request is introduced. */
    private final long[] mIris26911PreviewStageTimestamps = new long[64];
    private final int[] mIris26911PreviewStages = new int[64];
    private int mIris26911PreviewStageWriteIndex = 0;
    private long mIris26911StageGeneration = -1L;
    private void iris26911RecordPreviewStage(@NonNull CaptureRequest request,
                                             @NonNull TotalCaptureResult result) {
        if (!iris26871BExposureSelected() || !isZslMode()) return;
        Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (ts == null || ts <= 0L) return;
        Integer mode = request.get(CaptureRequest.CONTROL_AE_MODE);
        int stage = mode != null && mode == CaptureRequest.CONTROL_AE_MODE_ON ? 1 :
                (iris26911ExactBManualFrame(result) ? 2 : 0);
        if (stage == 0) return;
        synchronized (mMotion26662PreviewResultLock) {
            if (mIris26911StageGeneration != mIris26548CameraHealthGeneration) {
                java.util.Arrays.fill(mIris26911PreviewStageTimestamps, 0L);
                java.util.Arrays.fill(mIris26911PreviewStages, 0);
                mIris26911StageGeneration = mIris26548CameraHealthGeneration;
                mIris26911PreviewStageWriteIndex = 0;
            }
            int index = mIris26911PreviewStageWriteIndex++ % mIris26911PreviewStages.length;
            mIris26911PreviewStageTimestamps[index] = ts;
            mIris26911PreviewStages[index] = stage;
        }
    }
    public int iris26911PreviewStage(long timestampNs) {
        if (iris26983COnSelected()) return iris26983COn11PreviewStage(timestampNs);
        if (!iris26872BPreviewStripeEligible() || timestampNs <= 0L) return 0;
        synchronized (mMotion26662PreviewResultLock) {
            if (mIris26911StageGeneration != mIris26548CameraHealthGeneration) return 0;
            for (int i = 0; i < mIris26911PreviewStages.length; i++) {
                if (mIris26911PreviewStageTimestamps[i] == timestampNs)
                    return mIris26911PreviewStages[i];
            }
        }
        return 0;
    }
    public long iris26911PreviewGeneration() {
        if (iris26983COnSelected()) return iris26983COn11PreviewGeneration();
        return (mIris26548CameraHealthGeneration << 20) +
                (mIris26911ManualReleaseEpoch & 0xFFFFFL);
    }
    public boolean iris26911DarkPreviewEvidence() {
        if (iris26983COnSelected()) return iris26983COn11DarkPreviewEvidence();
        return iris26872BPreviewStripeEligible() && !iris26909UserManualExposure()
                && mMotion26380RawSampleCount >= 64
                && Float.isFinite(mMotion26380RawMeanSignal)
                && mMotion26380RawMeanSignal >= 0f
                && mMotion26380RawMeanSignal < 0.15f
                && Float.isFinite(mMotion26380RawHighlightFraction)
                && mMotion26380RawHighlightFraction < 0.003f
                && mPreviewIso >= 500;
    }
    public float iris26911RawSceneMean() {
        if (iris26983COnSelected()) return iris26983COn11RawSceneMean(); return mMotion26380RawMeanSignal; }

    /* IRIS_26948_B_FLICKER_IDENTIFICATION_ONLY
     * The 26678 observer is read-only. Use at least three separate recent,
     * temporally ordered, same-harmonic coherent RAWs in the camera generation,
     * plus an exact current Camera2 rolling-skew measurement. An ACTIVE flag
     * alone does not identify 100/120Hz. Failure means no shutter snap.
     */
    private long iris26948BVerifiedPeriodNs(@NonNull TotalCaptureResult result) {
        if (!iris26871BExposureSelected() || !isZslMode()
                || iris26909UserManualExposure()) return 0L;
        Long skew = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (skew == null || timestamp == null || skew <= 0L || timestamp <= 0L) return 0L;
        synchronized (mMotion26678FlickerLock) {
            if (!mMotion26678FlickerActive || mMotion26678ActiveHarmonic <= 0
                    || mMotion26678DetectorGeneration != mIris26548CameraHealthGeneration
                    || mIris26948FlickerSampleTimestampNs <= 0L
                    || mIris26948FlickerSampleTimestampNs > timestamp
                    || timestamp - mIris26948FlickerSampleTimestampNs > 350_000_000L) return 0L;
            int matches = 0;
            long latest = Long.MAX_VALUE;
            for (int i = 0; i < MOTION_26678_FLICKER_HISTORY; i++) {
                long ts = mMotion26678FlickerTimestampNs[i];
                if (ts <= 0L || ts > timestamp || timestamp - ts > 350_000_000L
                        || mMotion26678FlickerHarmonic[i] != mMotion26678ActiveHarmonic
                        || mMotion26678FlickerCoherentBlocks[i] < 3
                        || mMotion26678FlickerStrength[i] <= 0.0f) continue;
                if (ts < latest) latest = ts;
                matches++;
            }
            if (matches < 3 || latest == Long.MAX_VALUE) return 0L;
            return Iris26909ShutterIsoMath.verifiedMainsPeriodNs(
                    mMotion26678ActiveHarmonic, skew, mIris26948FlickerSampleSpanFraction);
        }
    }

    private void iris26909PutBManualOnBuilder() {
        if (mPreviewRequestBuilder == null || !iris26909OwnsManualPreview()) return;
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF);
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, mIris26909ManualShutterNs);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, mIris26909ManualIso);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION,
                mIris26909ManualFrameDurationNs);
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, null);
    }

    private void iris26909ReleaseBManualToHal(@NonNull String reason, boolean disableForGeneration) {
        boolean wasActive = mIris26909ManualActive;
        mIris26909ManualActive = false;
        mIris26970LockedPeriodNs = 0L;
        if (wasActive) mIris26911ManualReleaseEpoch++;
        mIris26909ManualSeen = 0;
        mIris26911SceneChangeEvidence = 0;
        mIris26909ManualViolations = 0;
        if (disableForGeneration) mIris26909ManualUnavailable = true;
        if (!wasActive || mPreviewRequestBuilder == null || mCaptureSession == null) return;
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, null);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    getSelectedFpsRange());
            if (!rebuildPreviewBuilder()) {
                Log.e(TAG, "IRIS_26909_B_HAL_RESTORE_SUBMIT_FAILED reason=" + reason);
                return;
            }
            Log.i(TAG, "IRIS_26909_B_HAL_RESTORE reason=" + reason
                    + " disabledUntilCameraRestart=" + disableForGeneration
                    + " oldManualLoopDormant=true");
        } catch (IllegalArgumentException | IllegalStateException e) {
            Log.e(TAG, "IRIS_26909_B_HAL_RESTORE_ERROR reason=" + reason, e);
        }
    }

    private void iris26909ObserveBContinuousShutterFirst(@NonNull CaptureRequest request,
                                                          @NonNull TotalCaptureResult result) {
        if (!isZslMode() || !iris26871BExposureSelected()
                || mCameraCharacteristics == null || mPreviewRequestBuilder == null
                || mCaptureSession == null || mIsRecordingVideo) return;
        final long generation = mIris26548CameraHealthGeneration;
        if (mIris26909ManualGeneration != generation) {
            mIris26909ManualGeneration = generation;
            mIris26909ManualActive = false;
            mIris26909ManualUnavailable = false;
            mIris26909ManualShutterNs = 0L;
            mIris26909ManualIso = 0;
            mIris26909ManualSeen = 0;
            mIris26909ManualViolations = 0;
            mIris26909ManualFrameDurationNs = 0L;
            mIris26968UnverifiedBHoldLogged = false;
            mIris26970LastHalFlicker = -1;
            mIris26970HalFlickerSamples = 0;
            mIris26970HalFlickerLastTs = 0L;
            mIris26970LockedPeriodNs = 0L;

            mIris26909InitialHighlightFraction = Float.NaN;
            mIris26911InitialRawMean = Float.NaN;
            mIris26911SceneChangeEvidence = 0;
            mIris26911LastSceneEvidenceTs = 0L;
            mIris26909LastLoggedActualExposureNs = 0L;
            mIris26909LastLoggedActualIso = 0;
        }
        if (iris26909UserManualExposure()) {
            if (mIris26909ManualActive) {
                // The user's own ParamController already owns the request.
                mIris26909ManualActive = false;
                mIris26909ManualUnavailable = true;
                Log.i(TAG, "IRIS_26909_B_USER_MANUAL_OVERRIDE retainedUserExposure=true");
            }
            return;
        }
        if (mIris26909ManualUnavailable) return;
        // Observe physical preview capture results from camera startup, BEFORE
        // scene recipes or settled AE admission. A repeated/stale timestamp
        // must never fabricate three independent flicker detections.
        final Long flickerTimestamp26970=result.get(CaptureResult.SENSOR_TIMESTAMP);
        if(flickerTimestamp26970!=null && flickerTimestamp26970>0L &&
           flickerTimestamp26970!=mIris26970HalFlickerLastTs){
            mIris26970HalFlickerLastTs=flickerTimestamp26970;
            final Integer observed=result.get(CaptureResult.STATISTICS_SCENE_FLICKER);
            final int sceneFlicker=observed==null?-1:observed;
            if(sceneFlicker==mIris26970LastHalFlicker){
                mIris26970HalFlickerSamples=Math.min(12,mIris26970HalFlickerSamples+1);
            }else{
                mIris26970LastHalFlicker=sceneFlicker;
                mIris26970HalFlickerSamples=1;
            }
        }
        final Long actualShutterNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        final Integer actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        final Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        if (mIris26909ManualActive) {
            /* IRIS_26911_B_SCENE_CHANGE_REQUIRES_RAW_EVIDENCE
             * Gyro/semantic navigation is only a candidate, never permission to
             * abandon a valid B manual exposure in the same very dark scene.
             * Sustained RAW luminance change (or the independent full-well
             * guard below) permits actual new-scene re-metering. */
            if (!mZslCapturing && !burst && !isProcessing && mState == STATE_PREVIEW) {
                boolean navigation = motion26712NavigationConfirmed();
                Long resultTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
                boolean rawFresh = resultTs != null && mMotion26380RawSignalTimestampNs > 0L
                        && Math.abs(resultTs - mMotion26380RawSignalTimestampNs) <= 300_000_000L
                        && mMotion26380RawSampleCount >= 64;
                if (rawFresh && mMotion26380RawSignalTimestampNs > mIris26911LastSceneEvidenceTs) {
                    mIris26911LastSceneEvidenceTs = mMotion26380RawSignalTimestampNs;
                    if (Iris26909ShutterIsoMath.rawSceneRemeter26970(
                            mIris26911InitialRawMean, mMotion26380RawMeanSignal,
                            mMotion26380RawHighlightFraction, 3)) {
                        mIris26911SceneChangeEvidence++;
                    } else {
                        mIris26911SceneChangeEvidence = 0;
                    }
                } else if (!navigation) {
                    mIris26911SceneChangeEvidence = 0;
                }
                if (mIris26911SceneChangeEvidence >= 3) {
                    Log.i(TAG, "IRIS_26911_B_TRUE_SCENE_REFRAME rawMeanInitial="
                            + mIris26911InitialRawMean + " rawMeanNow="
                            + mMotion26380RawMeanSignal + " rawEvidence="
                            + mIris26911SceneChangeEvidence);
                    motion26713CancelRecipe("26911-b-confirmed-raw-scene-change");
                    iris26909ReleaseBManualToHal("confirmed_raw_scene_change", false);
                    return;
                }
            }
            // New, positively identified LED/mains flicker while manually
            // exposed requires returning to HAL metering. Unknown frequency
            // under an active stripe detector must NEVER be treated as none.
            final boolean halVerifiedFlicker26970 = mIris26970HalFlickerSamples >= 3 &&
                    (mIris26970LastHalFlicker ==
                     CaptureResult.STATISTICS_SCENE_FLICKER_50HZ ||
                     mIris26970LastHalFlicker ==
                     CaptureResult.STATISTICS_SCENE_FLICKER_60HZ);
            if (mMotion26678FlickerActive || halVerifiedFlicker26970) {
                long livePeriod = iris26948BVerifiedPeriodNs(result);
                if (livePeriod == 0L && halVerifiedFlicker26970) {
                    livePeriod = mIris26970LastHalFlicker ==
                        CaptureResult.STATISTICS_SCENE_FLICKER_50HZ
                        ? 10_000_000L : 8_333_333L;
                }
                if (livePeriod == 0L || mIris26970LockedPeriodNs == 0L ||
                        livePeriod != mIris26970LockedPeriodNs) {
                    motion26713CancelRecipe("26970-new-flicker-uncertain");
                    iris26909ReleaseBManualToHal("26970-new-flicker-uncertain", false);
                    return;
                }
            }
            // One-shot AF, SHORT/LONG or stale repeating results cannot audit
            // a new repeating request; only the exact manual repeating pair can.
            Long reqShutter = request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
            Integer reqIso = request.get(CaptureRequest.SENSOR_SENSITIVITY);
            Integer reqMode = request.get(CaptureRequest.CONTROL_AE_MODE);
            if (reqMode == null || reqMode != CaptureRequest.CONTROL_AE_MODE_OFF
                    || reqShutter == null || reqShutter != mIris26909ManualShutterNs
                    || reqIso == null || reqIso != mIris26909ManualIso) return;
            if (actualShutterNs == null || actualShutterNs <= 0L || actualIso == null
                    || actualIso <= 0 || aeMode == null) return;
            double shutterError = Math.abs(actualShutterNs / (double)mIris26909ManualShutterNs - 1.0);
            double isoError = Math.abs(actualIso / (double)mIris26909ManualIso - 1.0);
            boolean honored = aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                    && shutterError <= 0.08 && isoError <= 0.20;
            mIris26909ManualSeen++;
            if (honored) mIris26909ManualViolations = 0;
            else mIris26909ManualViolations++;
            if (mIris26909ManualSeen <= 4
                    || Math.abs(actualShutterNs - mIris26909LastLoggedActualExposureNs)
                        > mIris26909ManualShutterNs / 10L
                    || Math.abs(actualIso - mIris26909LastLoggedActualIso)
                        > mIris26909ManualIso / 5) {
                Log.i(TAG, "IRIS_26909_B_SENSOR_APPLIED"
                        + " requestedShutterNs=" + mIris26909ManualShutterNs
                        + " actualShutterNs=" + actualShutterNs
                        + " requestedIso=" + mIris26909ManualIso
                        + " actualIso=" + actualIso
                        + " actualFrameDurationNs=" + result.get(CaptureResult.SENSOR_FRAME_DURATION)
                        + " aeOff=" + (aeMode == CaptureResult.CONTROL_AE_MODE_OFF)
                        + " honored=" + honored
                        + " seen=" + mIris26909ManualSeen);
                mIris26909LastLoggedActualExposureNs = actualShutterNs;
                mIris26909LastLoggedActualIso = actualIso;
            }
            if (mIris26909ManualViolations >= 4) {
                iris26909ReleaseBManualToHal("hal_did_not_honor_manual_pair", true);
                motion26713CancelRecipe("26909-manual-rejected");
                return;
            }
            // The RAW full-well highlight envelope is checked only after a
            // settled real manual result, not against different exposure phases.
            Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
            if (honored && mIris26909ManualSeen >= 4 && sensorTs != null
                    && mMotion26380RawSignalTimestampNs > 0L
                    && Math.abs(sensorTs - mMotion26380RawSignalTimestampNs) < 300_000_000L
                    && Float.isFinite(mIris26909InitialHighlightFraction)
                    && Float.isFinite(mMotion26380RawHighlightFraction)
                    && mMotion26380RawHighlightFraction > Math.max(0.012f,
                            mIris26909InitialHighlightFraction * 3.0f + 0.008f)) {
                iris26909ReleaseBManualToHal("raw_highlight_full_well_guard", true);
                motion26713CancelRecipe("26909-highlight-guard");
            }
            return;
        }
        if (mZslCapturing || burst || isProcessing || mState != STATE_PREVIEW
                || !mMotion26713RecipeReady || mMotion26713ObservationPending
                || mMotion26713RecipeGeneration != generation
                || !motion26713ManualSensorAvailable() || request != mPreviewInputRequest)
            return;
        if (aeMode == null || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                || actualShutterNs == null || actualShutterNs <= 0L
                || actualIso == null || actualIso <= 0) return;
        Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
        if (aeState != null && aeState != CaptureResult.CONTROL_AE_STATE_CONVERGED
                && aeState != CaptureResult.CONTROL_AE_STATE_LOCKED
                && aeState != CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED) return;
        Integer resultComp = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
        Integer requestComp = request.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        Integer builderComp = mPreviewRequestBuilder.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        int expectedComp = builderComp == null ? 0 : builderComp;
        if ((resultComp != null && resultComp != expectedComp)
                || (requestComp != null && requestComp != expectedComp)) return;
        if (mMotion26380RawSignalTimestampNs <= 0L || mMotion26380RawSampleCount < 64
                || !Float.isFinite(mMotion26380RawHighlightFraction)) return;
        Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (sensorTs == null || Math.abs(sensorTs - mMotion26380RawSignalTimestampNs) > 300_000_000L)
            return;
        // The original physically clipped RAW highlight fraction remains
        // the guard: changing analog gain cannot recover filled wells.
        if (mMotion26380RawHighlightFraction > 0.015f) return;
        Range<Long> shutterRange = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        Range<Integer> isoRange = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        Long frameDurationMax = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
        if (shutterRange == null || isoRange == null || shutterRange.getLower() <= 0L) return;
        // Begin with settled HAL AE + AUTO antibanding. Its scene-flicker
        // metadata and Iris's independent RAW row-stripe observer are physical
        // exposure evidence. UI preview appearance and screen brightness are
        // NEVER a meter. Keep HAL in control when an observed stripe remains
        // unclassified, including incompatible LED PWM frequencies.
        if (mIris26970HalFlickerSamples < 3) return;
        long iris26948MeasuredPeriodNs = iris26948BVerifiedPeriodNs(result);
        // Camera2 enum 1=50 Hz mains (100 Hz illumination), 2=60 Hz
        // mains (120 Hz illumination). Never infer from geographic locale.
        if (iris26948MeasuredPeriodNs == 0L && mIris26970HalFlickerSamples >= 3) {
            if (mIris26970LastHalFlicker ==
                    CaptureResult.STATISTICS_SCENE_FLICKER_50HZ)
                iris26948MeasuredPeriodNs = 10_000_000L;
            if (mIris26970LastHalFlicker ==
                    CaptureResult.STATISTICS_SCENE_FLICKER_60HZ)
                iris26948MeasuredPeriodNs = 8_333_333L;
        }
        if (mMotion26678FlickerActive && iris26948MeasuredPeriodNs == 0L) {
            if (!mIris26968UnverifiedBHoldLogged) {
                mIris26968UnverifiedBHoldLogged = true;
                Log.i(TAG, "IRIS_26970_B_FLICKER_UNRESOLVED_HAL_AUTO"
                        + " stripeActive=true keepHalAe=true"
                        + " rawSceneMean=" + mMotion26380RawMeanSignal);
            }
            return;
        }
        // 26964: exposure remains anchored to converged, highlight-safe sensor
        // AE, NOT the software-brightened viewfinder. Read the active physical
        // camera's optical metadata; no Xiaomi/lens-name specific branches.
        double equivalentFocal26964 = Double.NaN;
        Float focal26964 = result.get(CaptureResult.LENS_FOCAL_LENGTH);
        android.util.SizeF size26964 = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        if (focal26964 != null && Float.isFinite(focal26964) && focal26964 > 0.0f
                && size26964 != null && size26964.getWidth() > 0.0f
                && size26964.getHeight() > 0.0f) {
            double diag26964 = Math.hypot(size26964.getWidth(), size26964.getHeight());
            equivalentFocal26964 = focal26964 * Math.hypot(36.0, 24.0) / diag26964;
        }
        Integer analogMax26964 = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_MAX_ANALOG_SENSITIVITY);
        int[] opticalModes26964 = mCameraCharacteristics.get(
                CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        boolean ois26964 = false;
        if (opticalModes26964 != null) {
            for (int mode26964 : opticalModes26964) {
                if (mode26964 == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) {
                    ois26964 = true;
                    break;
                }
            }
        }
        final boolean cameraMoving26964 = motion26712NavigationConfirmed();
        Iris26909ShutterIsoMath.Plan plan = Iris26909ShutterIsoMath.solve26970(
                actualShutterNs, actualIso, isoRange.getLower(), isoRange.getUpper(),
                shutterRange.getLower(), shutterRange.getUpper(),
                frameDurationMax == null ? 0L : frameDurationMax,
                equivalentFocal26964, ois26964, cameraMoving26964,
                mMotion26380RawMeanSignal, mMotion26380RawHighlightFraction,
                iris26948MeasuredPeriodNs);
        if (plan == null || !plan.shutterFirstUseful) return;
        // A confirmed 100/120 Hz period restricts the candidate set inside
        // solve26970. Unknown periods never invent a 50/60 Hz locale.
        if (iris26948MeasuredPeriodNs > 0L &&
                !Iris26909ShutterIsoMath.isVerifiedPeriodLockedBPlan26968(
                        plan, iris26948MeasuredPeriodNs)) return;

        // The actual physical HAL result (including 26841 highlight-safe EV)
        // is the sole brightness target. Never apply a second brightness boost.
        final Range<Integer> formerFps = mPreviewRequestBuilder.get(
                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE);
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_OFF);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, plan.shutterNs);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, plan.iso);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, plan.frameDurationNs);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, null);
            if (!rebuildPreviewBuilder()) throw new IllegalStateException("manual_repeating_rejected");
            mIris26909ManualActive = true;
            mIris26970LockedPeriodNs = iris26948MeasuredPeriodNs;
            mIris26909ManualShutterNs = plan.shutterNs;
            mIris26909ManualIso = plan.iso;
            mIris26909ManualFrameDurationNs = plan.frameDurationNs;
            mIris26909ManualRequestMs = android.os.SystemClock.elapsedRealtime();
            mIris26909InitialHighlightFraction = mMotion26380RawHighlightFraction;
            mIris26911InitialRawMean = mMotion26380RawMeanSignal;
            mIris26911SceneChangeEvidence = 0;
            mIris26911LastSceneEvidenceTs = 0L;
            Log.i(TAG, "IRIS_26909_B_SHUTTER_FIRST_ENGAGED"
                    + " requestedShutterNs=" + plan.shutterNs
                    + " requestedIso=" + plan.iso
                    + " originalShutterNs=" + actualShutterNs
                    + " originalIso=" + actualIso
                    + " targetEnergy=" + plan.targetEnergy
                    + " initialHighlightFraction=" + mIris26909InitialHighlightFraction
                    + " frameDurationNs=" + plan.frameDurationNs
                    + " sensorFpsCeiling=" + (1.0e9 / plan.frameDurationNs)
                    + " iris26948VerifiedMainsPeriodNs=" + iris26948MeasuredPeriodNs
                    + " iris26948SnappedToFullPeriods="
                    + (iris26948MeasuredPeriodNs > 0L
                        && plan.shutterNs % iris26948MeasuredPeriodNs == 0L)
                    + " allocator=26970_sensor_raw_1over14_scene_quality"
                    + " focalEquivalentMm=" + equivalentFocal26964
                    + " analogIsoMax=" + analogMax26964
                    + " oisAvailable=" + ois26964
                    + " cameraMotionHint=" + cameraMoving26964
                    + " oneStableAeOffRequest=true noPreviewSessionRebuild=true"
                    + " previewRawSameRepeating=true noHardMotionCeiling=true"
                    + " nightlyCaptureIndependent=true");
        } catch (IllegalArgumentException | IllegalStateException e) {
            mIris26909ManualUnavailable = true;
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, null);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, formerFps);
            rebuildPreviewBuilder();
            Log.w(TAG, "IRIS_26909_B_SHUTTER_FIRST_UNAVAILABLE reason="
                    + e.getClass().getSimpleName() + " fallbackHalAe=true");
        }
    }

    /* IRIS_26910_DARK_SCENE_DISPLAY_ONLY_METADATA
     * Match the displayed SurfaceTexture frame to the same physical Camera2
     * sensor timestamp. No 26713/26841 target or final JPEG gain is changed.
     * A low-light/no-clipping guard makes sunny windows and bright indoor scenes
     * mathematically neutral, while white-anchored main_fs keeps whites white. */
    private void iris26910RecordDarkBPreviewGain(@NonNull CaptureRequest request,
                                                  @NonNull TotalCaptureResult result) {
        if (!iris26910PreserveBManualExposure() || request == null) return;
        Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Integer mode = request.get(CaptureRequest.CONTROL_AE_MODE);
        if (timestamp == null || timestamp <= 0L || exposure == null || exposure <= 0L
                || iso == null || iso <= 0 || mode == null
                || mode != CaptureRequest.CONTROL_AE_MODE_OFF
                || request.get(CaptureRequest.SENSOR_EXPOSURE_TIME) == null
                || request.get(CaptureRequest.SENSOR_SENSITIVITY) == null
                || mIris26909ManualSeen < 2) return;
        float lift = Iris26910CaptureSafety.lowLightPreviewLiftEv(exposure, iso,
                mMotion26709PublishedP995, mMotion26380RawHighlightFraction);
        recordMotion26662PreviewProtection(timestamp, lift);
    }


    /* C ON independent manual preview/capture state, copied from the successful B owner. */
    private volatile long mIris26983COn09ManualGeneration = -1L;
    private volatile boolean mIris26983COn09ManualActive = false;
    private boolean mIris26983COn09ManualUnavailable = false;
    private volatile long mIris26983COn09ManualShutterNs = 0L;
    private volatile int mIris26983COn09ManualIso = 0;
    private volatile long mIris26983COn09ManualFrameDurationNs = 0L;
    /* IRIS_26983_C_ON_68_FLICKER_SAFE_START
     * HAL AUTO anti-banding owns preview/ZSL from first frame until a physical
     * 100/120-Hz period is positively identified. Avoid the old 39ms AE-OFF
     * allocation when 26948 correctly reports unknown period (0). */
    private boolean mIris26983COn68UnverifiedBHoldLogged = false;
    /* IRIS_26983_C_ON_70_LIVE_SENSOR_METERING.
     * Camera2 scene-flicker state is confirmed on successive HAL result frames;
     * row-stripe verification remains the stronger rolling-shutter authority.
     * Neither screen brightness nor tonemapped preview pixel values enter AE. */
    private int mIris26983COn70LastHalFlicker = -1;
    private int mIris26983COn70HalFlickerSamples = 0;
    private long mIris26983COn70HalFlickerLastTs = 0L;
    private long mIris26983COn70LockedPeriodNs = 0L;

    private volatile int mIris26983COn09ManualSeen = 0;
    private int mIris26983COn09ManualViolations = 0;
    private long mIris26983COn09ManualRequestMs = 0L;
    private float mIris26983COn09InitialHighlightFraction = Float.NaN;
    /* IRIS_26911_ACTUAL_SCENE_NAVIGATION_GUARD: semantic motion alone cannot
     * relaunch HAL AE in a low-light scene; only repeated fresh RAW exposure
     * evidence, with an independent full-well highlight emergency, can do so. */
    private float mIris26983COn11InitialRawMean = Float.NaN;
    private int mIris26983COn11SceneChangeEvidence = 0;
    private long mIris26983COn11LastSceneEvidenceTs = 0L;
    private volatile long mIris26983COn11ManualReleaseEpoch = 0L;
    private long mIris26983COn09LastLoggedActualExposureNs = 0L;
    private int mIris26983COn09LastLoggedActualIso = 0;

    private boolean iris26983COn09OwnsManualPreview() {
        return mIris26983COn09ManualActive
                && mIris26983COn09ManualGeneration == mIris26548CameraHealthGeneration
                && isZslMode() && iris26983COnSelected();
    }

    private boolean iris26983COn09UserManualExposure() {
        return getParamController() != null
                && (getParamController().getCurrentExposureValue() != 0.0
                    || getParamController().getCurrentISOValue() != 0.0);
    }

    /* IRIS_26983_C_ON_11_EXACT_SHUTTER_ISO_FRAME_OWNER
     * A 70 ms x 3205 frame is NOT a 100 ms x 2244 frame even though they
     * contain essentially equal AE energy. Physical shutter and ISO must
     * match the current manual request before a ZSL NORMAL may be admitted. */
    private boolean iris26983COn11ExactBManualFrame(@NonNull TotalCaptureResult result) {
        if (!iris26983COn09OwnsManualPreview()) return false;
        CaptureRequest request = result.getRequest();
        if (request == null) return false;
        Integer reqAe = request.get(CaptureRequest.CONTROL_AE_MODE);
        Long reqExposure = request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
        Integer reqIso = request.get(CaptureRequest.SENSOR_SENSITIVITY);
        Long actualExposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Integer actualAe = result.get(CaptureResult.CONTROL_AE_MODE);
        return Iris26983COnContinuity.exactManualFrame(
                reqAe, reqExposure, reqIso, actualAe, actualExposure, actualIso,
                mIris26983COn09ManualShutterNs, mIris26983COn09ManualIso,
                CaptureRequest.CONTROL_AE_MODE_OFF);
    }

    /* Read-only exact timestamp stage for the existing tiny GL preview sampler.
     * Stage 1 = settled HAL AE, 2 = verified current B manual pair, 0 = unknown.
     * No new 3A owner or camera request is introduced. */
    private final long[] mIris26983COn11PreviewStageTimestamps = new long[64];
    private final int[] mIris26983COn11PreviewStages = new int[64];
    private int mIris26983COn11PreviewStageWriteIndex = 0;
    private long mIris26983COn11StageGeneration = -1L;
    private void iris26983COn11RecordPreviewStage(@NonNull CaptureRequest request,
                                             @NonNull TotalCaptureResult result) {
        if (!iris26983COnSelected() || !isZslMode()) return;
        Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (ts == null || ts <= 0L) return;
        Integer mode = request.get(CaptureRequest.CONTROL_AE_MODE);
        int stage = mode != null && mode == CaptureRequest.CONTROL_AE_MODE_ON ? 1 :
                (iris26983COn11ExactBManualFrame(result) ? 2 : 0);
        if (stage == 0) return;
        synchronized (mMotion26662PreviewResultLock) {
            if (mIris26983COn11StageGeneration != mIris26548CameraHealthGeneration) {
                java.util.Arrays.fill(mIris26983COn11PreviewStageTimestamps, 0L);
                java.util.Arrays.fill(mIris26983COn11PreviewStages, 0);
                mIris26983COn11StageGeneration = mIris26548CameraHealthGeneration;
                mIris26983COn11PreviewStageWriteIndex = 0;
            }
            int index = mIris26983COn11PreviewStageWriteIndex++ % mIris26983COn11PreviewStages.length;
            mIris26983COn11PreviewStageTimestamps[index] = ts;
            mIris26983COn11PreviewStages[index] = stage;
        }
    }
    public int iris26983COn11PreviewStage(long timestampNs) {
        if (!iris26983COnPreviewEligible() || timestampNs <= 0L) return 0;
        synchronized (mMotion26662PreviewResultLock) {
            if (mIris26983COn11StageGeneration != mIris26548CameraHealthGeneration) return 0;
            for (int i = 0; i < mIris26983COn11PreviewStages.length; i++) {
                if (mIris26983COn11PreviewStageTimestamps[i] == timestampNs)
                    return mIris26983COn11PreviewStages[i];
            }
        }
        return 0;
    }
    public long iris26983COn11PreviewGeneration() {
        return (mIris26548CameraHealthGeneration << 20) +
                (mIris26983COn11ManualReleaseEpoch & 0xFFFFFL);
    }
    public boolean iris26983COn11DarkPreviewEvidence() {
        return iris26983COnPreviewEligible() && !iris26983COn09UserManualExposure()
                && mMotion26380RawSampleCount >= 64
                && Float.isFinite(mMotion26380RawMeanSignal)
                && mMotion26380RawMeanSignal >= 0f
                && mMotion26380RawMeanSignal < 0.15f
                && Float.isFinite(mMotion26380RawHighlightFraction)
                && mMotion26380RawHighlightFraction < 0.003f
                && mPreviewIso >= 500;
    }
    public float iris26983COn11RawSceneMean() { return mMotion26380RawMeanSignal; }

    /* IRIS_26983_C_ON_48_FLICKER_IDENTIFICATION_ONLY
     * The 26678 observer is read-only. Use at least three separate recent,
     * temporally ordered, same-harmonic coherent RAWs in the camera generation,
     * plus an exact current Camera2 rolling-skew measurement. An ACTIVE flag
     * alone does not identify 100/120Hz. Failure means no shutter snap.
     */
    private long iris26983COn48BVerifiedPeriodNs(@NonNull TotalCaptureResult result) {
        if (!iris26983COnSelected() || !isZslMode()
                || iris26983COn09UserManualExposure()) return 0L;
        Long skew = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (skew == null || timestamp == null || skew <= 0L || timestamp <= 0L) return 0L;
        synchronized (mMotion26678FlickerLock) {
            if (!mMotion26678FlickerActive || mMotion26678ActiveHarmonic <= 0
                    || mMotion26678DetectorGeneration != mIris26548CameraHealthGeneration
                    || mIris26948FlickerSampleTimestampNs <= 0L
                    || mIris26948FlickerSampleTimestampNs > timestamp
                    || timestamp - mIris26948FlickerSampleTimestampNs > 350_000_000L) return 0L;
            int matches = 0;
            long latest = Long.MAX_VALUE;
            for (int i = 0; i < MOTION_26678_FLICKER_HISTORY; i++) {
                long ts = mMotion26678FlickerTimestampNs[i];
                if (ts <= 0L || ts > timestamp || timestamp - ts > 350_000_000L
                        || mMotion26678FlickerHarmonic[i] != mMotion26678ActiveHarmonic
                        || mMotion26678FlickerCoherentBlocks[i] < 3
                        || mMotion26678FlickerStrength[i] <= 0.0f) continue;
                if (ts < latest) latest = ts;
                matches++;
            }
            if (matches < 3 || latest == Long.MAX_VALUE) return 0L;
            return Iris26983COnShutterIsoMath.verifiedMainsPeriodNs(
                    mMotion26678ActiveHarmonic, skew, mIris26948FlickerSampleSpanFraction);
        }
    }

    private void iris26983COn09PutBManualOnBuilder() {
        if (mPreviewRequestBuilder == null || !iris26983COn09OwnsManualPreview()) return;
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF);
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, mIris26983COn09ManualShutterNs);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, mIris26983COn09ManualIso);
        mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION,
                mIris26983COn09ManualFrameDurationNs);
        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, null);
    }

    private void iris26983COn09ReleaseBManualToHal(@NonNull String reason, boolean disableForGeneration) {
        boolean wasActive = mIris26983COn09ManualActive;
        mIris26983COn09ManualActive = false;
        mIris26983COn70LockedPeriodNs = 0L;
        if (wasActive) mIris26983COn11ManualReleaseEpoch++;
        mIris26983COn09ManualSeen = 0;
        mIris26983COn11SceneChangeEvidence = 0;
        mIris26983COn09ManualViolations = 0;
        if (disableForGeneration) mIris26983COn09ManualUnavailable = true;
        if (!wasActive || mPreviewRequestBuilder == null || mCaptureSession == null) return;
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, null);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    getSelectedFpsRange());
            if (!rebuildPreviewBuilder()) {
                Log.e(TAG, "IRIS_26983_C_ON_09_HAL_RESTORE_SUBMIT_FAILED reason=" + reason);
                return;
            }
            Log.i(TAG, "IRIS_26983_C_ON_09_HAL_RESTORE reason=" + reason
                    + " disabledUntilCameraRestart=" + disableForGeneration
                    + " oldManualLoopDormant=true");
        } catch (IllegalArgumentException | IllegalStateException e) {
            Log.e(TAG, "IRIS_26983_C_ON_09_HAL_RESTORE_ERROR reason=" + reason, e);
        }
    }

    private void iris26983COn09ObserveBContinuousShutterFirst(@NonNull CaptureRequest request,
                                                          @NonNull TotalCaptureResult result) {
        if (!isZslMode() || !iris26983COnSelected()
                || mCameraCharacteristics == null || mPreviewRequestBuilder == null
                || mCaptureSession == null || mIsRecordingVideo) return;
        final long generation = mIris26548CameraHealthGeneration;
        if (mIris26983COn09ManualGeneration != generation) {
            mIris26983COn09ManualGeneration = generation;
            mIris26983COn09ManualActive = false;
            mIris26983COn09ManualUnavailable = false;
            mIris26983COn09ManualShutterNs = 0L;
            mIris26983COn09ManualIso = 0;
            mIris26983COn09ManualSeen = 0;
            mIris26983COn09ManualViolations = 0;
            mIris26983COn09ManualFrameDurationNs = 0L;
            mIris26983COn68UnverifiedBHoldLogged = false;
            mIris26983COn70LastHalFlicker = -1;
            mIris26983COn70HalFlickerSamples = 0;
            mIris26983COn70HalFlickerLastTs = 0L;
            mIris26983COn70LockedPeriodNs = 0L;

            mIris26983COn09InitialHighlightFraction = Float.NaN;
            mIris26983COn11InitialRawMean = Float.NaN;
            mIris26983COn11SceneChangeEvidence = 0;
            mIris26983COn11LastSceneEvidenceTs = 0L;
            mIris26983COn09LastLoggedActualExposureNs = 0L;
            mIris26983COn09LastLoggedActualIso = 0;
        }
        if (iris26983COn09UserManualExposure()) {
            if (mIris26983COn09ManualActive) {
                // The user's own ParamController already owns the request.
                mIris26983COn09ManualActive = false;
                mIris26983COn09ManualUnavailable = true;
                Log.i(TAG, "IRIS_26983_C_ON_09_USER_MANUAL_OVERRIDE retainedUserExposure=true");
            }
            return;
        }
        if (mIris26983COn09ManualUnavailable) return;
        // Observe physical preview capture results from camera startup, BEFORE
        // scene recipes or settled AE admission. A repeated/stale timestamp
        // must never fabricate three independent flicker detections.
        final Long flickerTimestamp26970=result.get(CaptureResult.SENSOR_TIMESTAMP);
        if(flickerTimestamp26970!=null && flickerTimestamp26970>0L &&
           flickerTimestamp26970!=mIris26983COn70HalFlickerLastTs){
            mIris26983COn70HalFlickerLastTs=flickerTimestamp26970;
            final Integer observed=result.get(CaptureResult.STATISTICS_SCENE_FLICKER);
            final int sceneFlicker=observed==null?-1:observed;
            if(sceneFlicker==mIris26983COn70LastHalFlicker){
                mIris26983COn70HalFlickerSamples=Math.min(12,mIris26983COn70HalFlickerSamples+1);
            }else{
                mIris26983COn70LastHalFlicker=sceneFlicker;
                mIris26983COn70HalFlickerSamples=1;
            }
        }
        final Long actualShutterNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        final Integer actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        final Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        if (mIris26983COn09ManualActive) {
            /* IRIS_26983_C_ON_11_SCENE_CHANGE_REQUIRES_RAW_EVIDENCE
             * Gyro/semantic navigation is only a candidate, never permission to
             * abandon a valid B manual exposure in the same very dark scene.
             * Sustained RAW luminance change (or the independent full-well
             * guard below) permits actual new-scene re-metering. */
            if (!mZslCapturing && !burst && !isProcessing && mState == STATE_PREVIEW) {
                boolean navigation = motion26712NavigationConfirmed();
                Long resultTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
                boolean rawFresh = resultTs != null && mMotion26380RawSignalTimestampNs > 0L
                        && Math.abs(resultTs - mMotion26380RawSignalTimestampNs) <= 300_000_000L
                        && mMotion26380RawSampleCount >= 64;
                if (rawFresh && mMotion26380RawSignalTimestampNs > mIris26983COn11LastSceneEvidenceTs) {
                    mIris26983COn11LastSceneEvidenceTs = mMotion26380RawSignalTimestampNs;
                    if (Iris26983COnShutterIsoMath.rawSceneRemeter26970(
                            mIris26983COn11InitialRawMean, mMotion26380RawMeanSignal,
                            mMotion26380RawHighlightFraction, 3)) {
                        mIris26983COn11SceneChangeEvidence++;
                    } else {
                        mIris26983COn11SceneChangeEvidence = 0;
                    }
                } else if (!navigation) {
                    mIris26983COn11SceneChangeEvidence = 0;
                }
                if (mIris26983COn11SceneChangeEvidence >= 3) {
                    Log.i(TAG, "IRIS_26983_C_ON_11_TRUE_SCENE_REFRAME rawMeanInitial="
                            + mIris26983COn11InitialRawMean + " rawMeanNow="
                            + mMotion26380RawMeanSignal + " rawEvidence="
                            + mIris26983COn11SceneChangeEvidence);
                    motion26713CancelRecipe("26911-b-confirmed-raw-scene-change");
                    iris26983COn09ReleaseBManualToHal("confirmed_raw_scene_change", false);
                    return;
                }
            }
            // New, positively identified LED/mains flicker while manually
            // exposed requires returning to HAL metering. Unknown frequency
            // under an active stripe detector must NEVER be treated as none.
            final boolean halVerifiedFlicker26970 = mIris26983COn70HalFlickerSamples >= 3 &&
                    (mIris26983COn70LastHalFlicker ==
                     CaptureResult.STATISTICS_SCENE_FLICKER_50HZ ||
                     mIris26983COn70LastHalFlicker ==
                     CaptureResult.STATISTICS_SCENE_FLICKER_60HZ);
            if (mMotion26678FlickerActive || halVerifiedFlicker26970) {
                long livePeriod = iris26983COn48BVerifiedPeriodNs(result);
                if (livePeriod == 0L && halVerifiedFlicker26970) {
                    livePeriod = mIris26983COn70LastHalFlicker ==
                        CaptureResult.STATISTICS_SCENE_FLICKER_50HZ
                        ? 10_000_000L : 8_333_333L;
                }
                if (livePeriod == 0L || mIris26983COn70LockedPeriodNs == 0L ||
                        livePeriod != mIris26983COn70LockedPeriodNs) {
                    motion26713CancelRecipe("26970-new-flicker-uncertain");
                    iris26983COn09ReleaseBManualToHal("26970-new-flicker-uncertain", false);
                    return;
                }
            }
            // One-shot AF, SHORT/LONG or stale repeating results cannot audit
            // a new repeating request; only the exact manual repeating pair can.
            Long reqShutter = request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
            Integer reqIso = request.get(CaptureRequest.SENSOR_SENSITIVITY);
            Integer reqMode = request.get(CaptureRequest.CONTROL_AE_MODE);
            if (reqMode == null || reqMode != CaptureRequest.CONTROL_AE_MODE_OFF
                    || reqShutter == null || reqShutter != mIris26983COn09ManualShutterNs
                    || reqIso == null || reqIso != mIris26983COn09ManualIso) return;
            if (actualShutterNs == null || actualShutterNs <= 0L || actualIso == null
                    || actualIso <= 0 || aeMode == null) return;
            double shutterError = Math.abs(actualShutterNs / (double)mIris26983COn09ManualShutterNs - 1.0);
            double isoError = Math.abs(actualIso / (double)mIris26983COn09ManualIso - 1.0);
            boolean honored = aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                    && shutterError <= 0.08 && isoError <= 0.20;
            mIris26983COn09ManualSeen++;
            if (honored) mIris26983COn09ManualViolations = 0;
            else mIris26983COn09ManualViolations++;
            if (mIris26983COn09ManualSeen <= 4
                    || Math.abs(actualShutterNs - mIris26983COn09LastLoggedActualExposureNs)
                        > mIris26983COn09ManualShutterNs / 10L
                    || Math.abs(actualIso - mIris26983COn09LastLoggedActualIso)
                        > mIris26983COn09ManualIso / 5) {
                Log.i(TAG, "IRIS_26983_C_ON_09_SENSOR_APPLIED"
                        + " requestedShutterNs=" + mIris26983COn09ManualShutterNs
                        + " actualShutterNs=" + actualShutterNs
                        + " requestedIso=" + mIris26983COn09ManualIso
                        + " actualIso=" + actualIso
                        + " actualFrameDurationNs=" + result.get(CaptureResult.SENSOR_FRAME_DURATION)
                        + " aeOff=" + (aeMode == CaptureResult.CONTROL_AE_MODE_OFF)
                        + " honored=" + honored
                        + " seen=" + mIris26983COn09ManualSeen);
                mIris26983COn09LastLoggedActualExposureNs = actualShutterNs;
                mIris26983COn09LastLoggedActualIso = actualIso;
            }
            if (mIris26983COn09ManualViolations >= 4) {
                iris26983COn09ReleaseBManualToHal("hal_did_not_honor_manual_pair", true);
                motion26713CancelRecipe("26909-manual-rejected");
                return;
            }
            // The RAW full-well highlight envelope is checked only after a
            // settled real manual result, not against different exposure phases.
            Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
            if (honored && mIris26983COn09ManualSeen >= 4 && sensorTs != null
                    && mMotion26380RawSignalTimestampNs > 0L
                    && Math.abs(sensorTs - mMotion26380RawSignalTimestampNs) < 300_000_000L
                    && Float.isFinite(mIris26983COn09InitialHighlightFraction)
                    && Float.isFinite(mMotion26380RawHighlightFraction)
                    && mMotion26380RawHighlightFraction > Math.max(0.012f,
                            mIris26983COn09InitialHighlightFraction * 3.0f + 0.008f)) {
                iris26983COn09ReleaseBManualToHal("raw_highlight_full_well_guard", true);
                motion26713CancelRecipe("26909-highlight-guard");
            }
            return;
        }
        if (mZslCapturing || burst || isProcessing || mState != STATE_PREVIEW
                || !mMotion26713RecipeReady || mMotion26713ObservationPending
                || mMotion26713RecipeGeneration != generation
                || !motion26713ManualSensorAvailable() || request != mPreviewInputRequest)
            return;
        if (aeMode == null || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                || actualShutterNs == null || actualShutterNs <= 0L
                || actualIso == null || actualIso <= 0) return;
        Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
        if (aeState != null && aeState != CaptureResult.CONTROL_AE_STATE_CONVERGED
                && aeState != CaptureResult.CONTROL_AE_STATE_LOCKED
                && aeState != CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED) return;
        Integer resultComp = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION);
        Integer requestComp = request.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        Integer builderComp = mPreviewRequestBuilder.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        int expectedComp = builderComp == null ? 0 : builderComp;
        if ((resultComp != null && resultComp != expectedComp)
                || (requestComp != null && requestComp != expectedComp)) return;
        if (mMotion26380RawSignalTimestampNs <= 0L || mMotion26380RawSampleCount < 64
                || !Float.isFinite(mMotion26380RawHighlightFraction)) return;
        Long sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
        if (sensorTs == null || Math.abs(sensorTs - mMotion26380RawSignalTimestampNs) > 300_000_000L)
            return;
        // The original physically clipped RAW highlight fraction remains
        // the guard: changing analog gain cannot recover filled wells.
        if (mMotion26380RawHighlightFraction > 0.015f) return;
        Range<Long> shutterRange = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        Range<Integer> isoRange = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        Long frameDurationMax = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
        if (shutterRange == null || isoRange == null || shutterRange.getLower() <= 0L) return;
        // Begin with settled HAL AE + AUTO antibanding. Its scene-flicker
        // metadata and Iris's independent RAW row-stripe observer are physical
        // exposure evidence. UI preview appearance and screen brightness are
        // NEVER a meter. Keep HAL in control when an observed stripe remains
        // unclassified, including incompatible LED PWM frequencies.
        if (mIris26983COn70HalFlickerSamples < 3) return;
        long iris26948MeasuredPeriodNs = iris26983COn48BVerifiedPeriodNs(result);
        // Camera2 enum 1=50 Hz mains (100 Hz illumination), 2=60 Hz
        // mains (120 Hz illumination). Never infer from geographic locale.
        if (iris26948MeasuredPeriodNs == 0L && mIris26983COn70HalFlickerSamples >= 3) {
            if (mIris26983COn70LastHalFlicker ==
                    CaptureResult.STATISTICS_SCENE_FLICKER_50HZ)
                iris26948MeasuredPeriodNs = 10_000_000L;
            if (mIris26983COn70LastHalFlicker ==
                    CaptureResult.STATISTICS_SCENE_FLICKER_60HZ)
                iris26948MeasuredPeriodNs = 8_333_333L;
        }
        if (mMotion26678FlickerActive && iris26948MeasuredPeriodNs == 0L) {
            if (!mIris26983COn68UnverifiedBHoldLogged) {
                mIris26983COn68UnverifiedBHoldLogged = true;
                Log.i(TAG, "IRIS_26983_C_ON_70_FLICKER_UNRESOLVED_HAL_AUTO"
                        + " stripeActive=true keepHalAe=true"
                        + " rawSceneMean=" + mMotion26380RawMeanSignal);
            }
            return;
        }
        // 26964: exposure remains anchored to converged, highlight-safe sensor
        // AE, NOT the software-brightened viewfinder. Read the active physical
        // camera's optical metadata; no Xiaomi/lens-name specific branches.
        double equivalentFocal26964 = Double.NaN;
        Float focal26964 = result.get(CaptureResult.LENS_FOCAL_LENGTH);
        android.util.SizeF size26964 = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        if (focal26964 != null && Float.isFinite(focal26964) && focal26964 > 0.0f
                && size26964 != null && size26964.getWidth() > 0.0f
                && size26964.getHeight() > 0.0f) {
            double diag26964 = Math.hypot(size26964.getWidth(), size26964.getHeight());
            equivalentFocal26964 = focal26964 * Math.hypot(36.0, 24.0) / diag26964;
        }
        Integer analogMax26964 = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_MAX_ANALOG_SENSITIVITY);
        int[] opticalModes26964 = mCameraCharacteristics.get(
                CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        boolean ois26964 = false;
        if (opticalModes26964 != null) {
            for (int mode26964 : opticalModes26964) {
                if (mode26964 == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) {
                    ois26964 = true;
                    break;
                }
            }
        }
        final boolean cameraMoving26964 = motion26712NavigationConfirmed();
        Iris26983COnShutterIsoMath.Plan plan = Iris26983COnShutterIsoMath.solve26970(
                actualShutterNs, actualIso, isoRange.getLower(), isoRange.getUpper(),
                shutterRange.getLower(), shutterRange.getUpper(),
                frameDurationMax == null ? 0L : frameDurationMax,
                equivalentFocal26964, ois26964, cameraMoving26964,
                mMotion26380RawMeanSignal, mMotion26380RawHighlightFraction,
                iris26948MeasuredPeriodNs);
        if (plan == null || !plan.shutterFirstUseful) return;
        // A confirmed 100/120 Hz period restricts the candidate set inside
        // solve26970. Unknown periods never invent a 50/60 Hz locale.
        if (iris26948MeasuredPeriodNs > 0L &&
                !Iris26983COnShutterIsoMath.isVerifiedPeriodLockedCOnPlan26968(
                        plan, iris26948MeasuredPeriodNs)) return;

        // The actual physical HAL result (including 26841 highlight-safe EV)
        // is the sole brightness target. Never apply a second brightness boost.
        final Range<Integer> formerFps = mPreviewRequestBuilder.get(
                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE);
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_OFF);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, plan.shutterNs);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, plan.iso);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, plan.frameDurationNs);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, null);
            if (!rebuildPreviewBuilder()) throw new IllegalStateException("manual_repeating_rejected");
            mIris26983COn09ManualActive = true;
            mIris26983COn70LockedPeriodNs = iris26948MeasuredPeriodNs;
            mIris26983COn09ManualShutterNs = plan.shutterNs;
            mIris26983COn09ManualIso = plan.iso;
            mIris26983COn09ManualFrameDurationNs = plan.frameDurationNs;
            mIris26983COn09ManualRequestMs = android.os.SystemClock.elapsedRealtime();
            mIris26983COn09InitialHighlightFraction = mMotion26380RawHighlightFraction;
            mIris26983COn11InitialRawMean = mMotion26380RawMeanSignal;
            mIris26983COn11SceneChangeEvidence = 0;
            mIris26983COn11LastSceneEvidenceTs = 0L;
            Log.i(TAG, "IRIS_26983_C_ON_09_SHUTTER_FIRST_ENGAGED"
                    + " requestedShutterNs=" + plan.shutterNs
                    + " requestedIso=" + plan.iso
                    + " originalShutterNs=" + actualShutterNs
                    + " originalIso=" + actualIso
                    + " targetEnergy=" + plan.targetEnergy
                    + " initialHighlightFraction=" + mIris26983COn09InitialHighlightFraction
                    + " frameDurationNs=" + plan.frameDurationNs
                    + " sensorFpsCeiling=" + (1.0e9 / plan.frameDurationNs)
                    + " iris26948VerifiedMainsPeriodNs=" + iris26948MeasuredPeriodNs
                    + " iris26948SnappedToFullPeriods="
                    + (iris26948MeasuredPeriodNs > 0L
                        && plan.shutterNs % iris26948MeasuredPeriodNs == 0L)
                    + " allocator=26970_sensor_raw_1over14_scene_quality"
                    + " focalEquivalentMm=" + equivalentFocal26964
                    + " analogIsoMax=" + analogMax26964
                    + " oisAvailable=" + ois26964
                    + " cameraMotionHint=" + cameraMoving26964
                    + " oneStableAeOffRequest=true noPreviewSessionRebuild=true"
                    + " previewRawSameRepeating=true noHardMotionCeiling=true"
                    + " nightlyCaptureIndependent=true");
        } catch (IllegalArgumentException | IllegalStateException e) {
            mIris26983COn09ManualUnavailable = true;
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_FRAME_DURATION, null);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, formerFps);
            rebuildPreviewBuilder();
            Log.w(TAG, "IRIS_26983_C_ON_09_SHUTTER_FIRST_UNAVAILABLE reason="
                    + e.getClass().getSimpleName() + " fallbackHalAe=true");
        }
    }

    /* IRIS_26910_DARK_SCENE_DISPLAY_ONLY_METADATA
     * Match the displayed SurfaceTexture frame to the same physical Camera2
     * sensor timestamp. No 26713/26841 target or final JPEG gain is changed.
     * A low-light/no-clipping guard makes sunny windows and bright indoor scenes
     * mathematically neutral, while white-anchored main_fs keeps whites white. */
    private void iris26983COn10RecordDarkBPreviewGain(@NonNull CaptureRequest request,
                                                  @NonNull TotalCaptureResult result) {
        if (!iris26983COn10PreserveBManualExposure() || request == null) return;
        Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Integer mode = request.get(CaptureRequest.CONTROL_AE_MODE);
        if (timestamp == null || timestamp <= 0L || exposure == null || exposure <= 0L
                || iso == null || iso <= 0 || mode == null
                || mode != CaptureRequest.CONTROL_AE_MODE_OFF
                || request.get(CaptureRequest.SENSOR_EXPOSURE_TIME) == null
                || request.get(CaptureRequest.SENSOR_SENSITIVITY) == null
                || mIris26983COn09ManualSeen < 2) return;
        float lift = Iris26983COnCaptureSafety.lowLightPreviewLiftEv(exposure, iso,
                mMotion26709PublishedP995, mMotion26380RawHighlightFraction);
        recordMotion26662PreviewProtection(timestamp, lift);
    }


    private boolean iris26983COnSelected() {
        if (mIsRecordingVideo || !isZslMode() || getAuthoritativeCameraMode()!=CameraMode.MOTION ||
                !PreferenceKeys.isIrisSuperResOn()) return false;
        try { return com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                PhotonCamera.getApplicationContextStatic(),physicalID,PreferenceKeys.getCameraID()).id.equals("C"); }
        catch(RuntimeException ignored) { return false; }
    }
    private boolean iris26983COnPreviewEligible() { return iris26983COnSelected(); }
    private boolean iris26983MatchedNormalPolicySelected() {
        return iris26871BExposureSelected() || iris26983COnSelected();
    }
    private boolean iris26983COn10PreserveBManualExposure() {
        return iris26983COn09OwnsManualPreview() && !iris26983COn09UserManualExposure();
    }

    private boolean iris26983DispatchOwnsManualPreview() { return iris26983COnSelected() ? iris26983COn09OwnsManualPreview() : iris26909OwnsManualPreview(); }
    private boolean iris26983DispatchUserManualExposure() { return iris26983COnSelected() ? iris26983COn09UserManualExposure() : iris26909UserManualExposure(); }
    private boolean iris26983DispatchExactBManualFrame(@NonNull TotalCaptureResult result) { return iris26983COnSelected() ? iris26983COn11ExactBManualFrame(result) : iris26911ExactBManualFrame(result); }
    private void iris26983DispatchPutBManualOnBuilder() { if (iris26983COnSelected()) iris26983COn09PutBManualOnBuilder(); else iris26909PutBManualOnBuilder(); }
    private void iris26983DispatchObserveBContinuousShutterFirst(@NonNull CaptureRequest request, @NonNull TotalCaptureResult result) { if (iris26983COnSelected()) iris26983COn09ObserveBContinuousShutterFirst(request, result); else iris26909ObserveBContinuousShutterFirst(request, result); }
    private void iris26983DispatchRecordDarkBPreviewGain(@NonNull CaptureRequest request, @NonNull TotalCaptureResult result) { if (iris26983COnSelected()) iris26983COn10RecordDarkBPreviewGain(request, result); else iris26910RecordDarkBPreviewGain(request, result); }
    private void iris26983DispatchRecordPreviewStage(@NonNull CaptureRequest request, @NonNull TotalCaptureResult result) { if (iris26983COnSelected()) iris26983COn11RecordPreviewStage(request, result); else iris26911RecordPreviewStage(request, result); }
    /* IRIS_26908_SHUTTER_FIRST_CONTINUOUS_ZSL
     * Camera2 API36 priority is the only public HAL contract that leaves AE ON,
     * delegates ISO to HAL, and controls the shutter inside the SAME repeating
     * request producing both viewfinder and ZSL RAW. Do not switch to the old
     * 26710 preview AE-OFF loop: that path caused visible preview oscillation.
     * Unsupported modes are exact no-ops, not guessed HAL/vendor key hacks.
     */
    private long mIris26908PriorityGeneration = -1L;
    private long mIris26908PreferredShutterNs = 0L;
    private long mIris26908LastPriorityRequestMs = 0L;
    private int mIris26908PriorityViolationFrames = 0;
    private boolean mIris26908PriorityUnavailable = false;

    private void iris26908ObserveContinuousZslShutterPriority(
            @NonNull TotalCaptureResult result) {
        if (Build.VERSION.SDK_INT < 36 || !isZslMode()
                || PhotonCamera.getSettings().selectedMode != CameraMode.MOTION
                || mCameraCharacteristics == null || mPreviewRequestBuilder == null
                || mCaptureSession == null || isProcessing || mState != STATE_PREVIEW
                || mMotion26713ObservationPending || mMotion26713RecipeReady
                || mMotion26710ManualReferenceActive) return;
        if (mIris26908PriorityGeneration != mIris26548CameraHealthGeneration) {
            mIris26908PriorityGeneration = mIris26548CameraHealthGeneration;
            mIris26908PriorityUnavailable = false;
            mIris26908PreferredShutterNs = 0L;
            mIris26908PriorityViolationFrames = 0;
            mIris26908LastPriorityRequestMs = 0L;
        }
        if (mIris26908PriorityUnavailable) return;
        try {
            int[] modes = mCameraCharacteristics.get(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_PRIORITY_MODES);
            boolean supported = false;
            if (modes != null) for (int mode : modes) {
                if (mode == CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY)
                    supported = true;
            }
            if (!supported) {
                mIris26908PriorityUnavailable = true;
                Log.i(TAG, "IRIS_26908_ZSL_SHUTTER_PRIORITY_UNSUPPORTED halAePreserved=true");
                return;
            }
            Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
            Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
            Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
            Integer builderAe = mPreviewRequestBuilder.get(CaptureRequest.CONTROL_AE_MODE);
            if (aeMode == null || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                    || builderAe == null || builderAe == CaptureRequest.CONTROL_AE_MODE_OFF
                    || exposure == null || exposure <= 0L || iso == null || iso <= 0) return;
            // Explicit user manual exposure/ISO always has higher priority.
            if (getParamController() != null &&
                    (getParamController().getCurrentExposureValue() != 0.0
                    || getParamController().getCurrentISOValue() != 0.0)) return;
            Integer echoed = result.get(CaptureResult.CONTROL_AE_PRIORITY_MODE);
            if (mIris26908PreferredShutterNs > 0L && echoed != null
                    && echoed != CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY) {
                if (++mIris26908PriorityViolationFrames >= 3) {
                    iris26908DisablePriority("wrong_hal_echo");
                }
                return;
            }
            if (echoed != null) mIris26908PriorityViolationFrames = 0;
            // Never deliberately reduce the selected viewfinder FPS floor.
            Range<Integer> fps = getSelectedFpsRange();
            Range<Long> shutterRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            Range<Integer> isoRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if (fps == null || fps.getLower() <= 0 || shutterRange == null || isoRange == null)
                return;
            long motionCeiling = iris26381MotionOpportunityCeilingNs(result);
            Integer ab = result.get(CaptureResult.CONTROL_AE_ANTIBANDING_MODE);
            long period = ab != null && ab == CaptureResult.CONTROL_AE_ANTIBANDING_MODE_50HZ
                    ? 10_000_000L
                    : ab != null && ab == CaptureResult.CONTROL_AE_ANTIBANDING_MODE_60HZ
                    ? 8_333_333L : 0L;
            long choice = Iris26908ShutterFirst.choose(exposure, iso, isoRange.getLower(),
                    shutterRange.getLower(), shutterRange.getUpper(), fps.getLower(),
                    motionCeiling, period);
            if (choice <= 0L) return;
            final long now = android.os.SystemClock.elapsedRealtime();
            if (mIris26908PreferredShutterNs == 0L) {
                // Initial HAL 3A must settle. Not an extra shutter or exposure wait.
                if (aeState == null || aeState != CaptureResult.CONTROL_AE_STATE_CONVERGED) return;
            } else {
                if (now - mIris26908LastPriorityRequestMs < 1400L) return;
                double ev = Math.abs(Math.log(choice / (double)mIris26908PreferredShutterNs)
                        / Math.log(2.0));
                if (ev < 0.34) return;
            }
            // AE ON remains sole sensor-ISO owner. Do not force sensor frame
            // duration or change target FPS or the existing 26841 highlight EV.
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_PRIORITY_MODE,
                    CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, choice);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            rebuildPreviewBuilder();
            mIris26908PreferredShutterNs = choice;
            mIris26908LastPriorityRequestMs = now;
            Log.i(TAG, "IRIS_26908_ZSL_SHUTTER_FIRST"
                    + " requestedShutterNs=" + choice + " observedShutterNs=" + exposure
                    + " observedIso=" + iso + " fpsFloor=" + fps.getLower()
                    + " motionCapNs=" + motionCeiling + " isoOwner=HAL_AE_ON"
                    + " previewFpsUnchanged=true framePolicyUnchanged=true"
                    + " captureAtPress=false noManualPreviewLoop=true");
        } catch (IllegalArgumentException | IllegalStateException | LinkageError e) {
            iris26908DisablePriority("camera_priority_rejected_" + e.getClass().getSimpleName());
        }
    }

    private void iris26908DisablePriority(String reason) {
        mIris26908PriorityUnavailable = true;
        mIris26908PreferredShutterNs = 0L;
        if (Build.VERSION.SDK_INT >= 36 && mPreviewRequestBuilder != null
                && mCaptureSession != null) {
            try {
                mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_PRIORITY_MODE,
                        CameraMetadata.CONTROL_AE_PRIORITY_MODE_OFF);
                mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
                mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
                rebuildPreviewBuilder();
            } catch (IllegalArgumentException | IllegalStateException | LinkageError ignored) {
                // Never loop or block the viewfinder after a HAL failure.
            }
        }
        Log.w(TAG, "IRIS_26908_ZSL_SHUTTER_PRIORITY_DISABLED reason=" + reason
                + " restoredHalAe=true noPreviewStall=true");
    }

    private void iris26908RestorePriorityToLiveRequest() {
        if (Build.VERSION.SDK_INT < 36 || mIris26908PriorityUnavailable
                || mIris26908PreferredShutterNs <= 0L || mPreviewRequestBuilder == null) return;
        try {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_PRIORITY_MODE,
                    CameraMetadata.CONTROL_AE_PRIORITY_MODE_SENSOR_EXPOSURE_TIME_PRIORITY);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME,
                    mIris26908PreferredShutterNs);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
        } catch (IllegalArgumentException | IllegalStateException | LinkageError e) {
            mIris26908PriorityUnavailable = true;
            mIris26908PreferredShutterNs = 0L;
        }
    }

    /*
     * IRIS_26381_DYNAMIC_MOTION_SHUTTER_OPPORTUNITY
     * Public Camera2 only. Advisory to system AE; no direct shutter/ISO set.
     */
    private long iris26381MotionOpportunityCeilingNs(
            @NonNull TotalCaptureResult result) {
        final long absoluteDarkCeilingNs = 1_000_000_000L / 15L;
        final long fastFloorNs = 1_000_000_000L / 120L;
        double equivalent35mm = Double.NaN;

        try {
            Float focal = result.get(CaptureResult.LENS_FOCAL_LENGTH);
            android.util.SizeF sensor =
                    mCameraCharacteristics == null
                            ? null
                            : mCameraCharacteristics.get(
                                    CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            if (focal != null && focal > 0.0f
                    && sensor != null
                    && sensor.getWidth() > 0.0f
                    && sensor.getHeight() > 0.0f) {
                double sensorDiagonal =
                        Math.hypot(sensor.getWidth(), sensor.getHeight());
                if (sensorDiagonal > 0.0) {
                    equivalent35mm =
                            focal * Math.hypot(36.0, 24.0) / sensorDiagonal;
                }
            }
        } catch (Throwable ignored) {}

        long focalCeilingNs = absoluteDarkCeilingNs;
        if (Double.isFinite(equivalent35mm)
                && equivalent35mm >= 8.0
                && equivalent35mm <= 500.0) {
            double denominator =
                    Math.max(15.0, Math.min(80.0, equivalent35mm / 3.0));
            focalCeilingNs = (long)(1_000_000_000.0 / denominator);
            focalCeilingNs =
                    Math.min(
                            absoluteDarkCeilingNs,
                            Math.max(fastFloorNs, focalCeilingNs));
        }

        double cameraConfidence = 1.0;
        try {
            cameraConfidence =
                    com.particlesdevs.photoncamera.processing.MotionMetrics
                            .cameraMotionConfidence();
        } catch (Throwable ignored) {}
        cameraConfidence = Math.max(0.0, Math.min(1.0, cameraConfidence));

        long motionAwareCeilingNs =
                fastFloorNs
                        + (long)((focalCeilingNs - fastFloorNs)
                                * cameraConfidence);

        return Math.max(
                fastFloorNs,
                Math.min(absoluteDarkCeilingNs, motionAwareCeilingNs));
    }

    /*
     * IRIS_26412_MOTION_V2_EXPOSURE_AUTHORITY
     *
     * Keep HAL AE ON. V2 supplies only a slowly-changing compensation target
     * derived from actual RAW starvation, highlight safety, and the existing
     * focal/motion-aware shutter opportunity. No AE-off/manual shutter toggling.
     */
    private void updateMotionV2ExposureAuthority(
            @NonNull TotalCaptureResult result) {
        if (!isZslMode() || mZslCapturing || burst || isProcessing
                || mPreviewRequestBuilder == null || mCaptureSession == null
                || mCameraCharacteristics == null) return;

        Integer aeMode=result.get(CaptureResult.CONTROL_AE_MODE);
        Long actualExposure=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso=result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP);
        if(aeMode==null || aeMode==CaptureResult.CONTROL_AE_MODE_OFF
                || actualExposure==null || actualIso==null || ts==null
                || actualExposure<=0L || actualIso<=0) return;

        android.util.Range<Integer> range=mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        android.util.Rational step=mCameraCharacteristics.get(
                CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        if(range==null || step==null || step.floatValue()<=0.0f) return;

        Integer current=mPreviewRequestBuilder.get(
                CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
        if(!mMotionV2AeBaseReady){
            mMotionV2AeBaseSteps=current!=null?current:0;
            mMotionV2AeBaseSteps=Math.max(range.getLower(),Math.min(range.getUpper(),mMotionV2AeBaseSteps));
            mMotionV2AeBaseReady=true;
        }

        long age=Math.abs(ts-mMotion26380RawSignalTimestampNs);
        boolean fresh=age<=180_000_000L && mMotion26380RawSampleCount>=64
                && !Float.isNaN(mMotion26380RawFloorFraction)
                && !Float.isNaN(mMotion26380RawShadowFraction)
                && !Float.isNaN(mMotion26380RawHighlightFraction)
                && !Float.isNaN(mMotion26380RawMeanSignal);
        if(!fresh) return;

        float floorNeed=motion26368Clamp01((mMotion26380RawFloorFraction-0.10f)/(0.58f-0.10f));
        float shadowNeed=motion26368Clamp01((mMotion26380RawShadowFraction-0.24f)/(0.78f-0.24f));
        float meanNeed=1.0f-motion26368Clamp01((mMotion26380RawMeanSignal-0.035f)/(0.18f-0.035f));
        float rawNeed=Math.max(floorNeed,0.72f*shadowNeed)*(0.40f+0.60f*meanNeed);

        float highlightSafety=1.0f-0.75f*motion26368Clamp01(
                (mMotion26380RawHighlightFraction-0.008f)/(0.10f-0.008f));
        long shutterCeiling=iris26381MotionOpportunityCeilingNs(result);
        float shutterOpportunity=motion26368Clamp01(
                (shutterCeiling-actualExposure)/(float)Math.max(1L,shutterCeiling));
        float requestedExtraEv=1.65f*rawNeed*highlightSafety*(0.45f+0.55f*shutterOpportunity);
        requestedExtraEv=Math.max(0.0f,requestedExtraEv);

        int extraSteps=Math.round(requestedExtraEv/step.floatValue());
        int target=Math.max(range.getLower(),Math.min(range.getUpper(),mMotionV2AeBaseSteps+extraSteps));
        long now=android.os.SystemClock.elapsedRealtime();
        if(mMotionV2AeAppliedSteps!=Integer.MIN_VALUE
                && Math.abs(target-mMotionV2AeAppliedSteps)<1) return;
        if(now-mMotionV2AeLastUpdateMs<500L) return;

        try{
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,target);
            mMotionV2AeAppliedSteps=target;
            mMotionV2AeLastUpdateMs=now;
            rebuildPreviewBuilder();
            Log.i(TAG,"IRIS_26412_V2_EXPOSURE_PLAN"
                    +" actualExposureNs="+actualExposure+" actualIso="+actualIso
                    +" rawFloor="+mMotion26380RawFloorFraction
                    +" rawShadow="+mMotion26380RawShadowFraction
                    +" rawHighlight="+mMotion26380RawHighlightFraction
                    +" rawMean="+mMotion26380RawMeanSignal
                    +" shutterCeilingNs="+shutterCeiling
                    +" rawNeed="+rawNeed+" requestedExtraEv="+requestedExtraEv
                    +" compensationSteps="+target+" halAeRemainsOn=true");
        }catch(IllegalArgumentException|IllegalStateException e){
            Log.w(TAG,"IRIS_26412 V2 exposure authority skipped: "+e.getClass().getSimpleName());
        }
    }
    private void updateMotion26368AdaptiveAeBias(
            @NonNull TotalCaptureResult result) {
        if (PhotonCamera.getSettings().selectedMode != CameraMode.MOTION
                || mPreviewRequestBuilder == null
                || mCaptureSession == null
                || mCameraCharacteristics == null) {
            return;
        }

        Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
        Long actualExposure =
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso =
                result.get(CaptureResult.SENSOR_SENSITIVITY);

        if (aeMode == null
                || aeMode == CaptureResult.CONTROL_AE_MODE_OFF
                || actualExposure == null
                || actualIso == null
                || actualExposure <= 0L
                || actualIso <= 0) {
            return;
        }

        android.util.Range<Integer> aeRange =
                mCameraCharacteristics.get(
                        android.hardware.camera2.CameraCharacteristics
                                .CONTROL_AE_COMPENSATION_RANGE);
        android.util.Rational aeStep =
                mCameraCharacteristics.get(
                        android.hardware.camera2.CameraCharacteristics
                                .CONTROL_AE_COMPENSATION_STEP);

        if (aeRange == null
                || aeStep == null
                || aeRange.getUpper() <= 0
                || aeStep.floatValue() <= 0.0f) {
            return;
        }

        Integer currentSteps =
                mPreviewRequestBuilder.get(
                        CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);

        if (!mMotion26368AeBaseReady) {
            mMotion26368AeBaseSteps =
                    currentSteps != null ? currentSteps : 0;
            mMotion26368AeBaseSteps =
                    Math.max(
                            aeRange.getLower(),
                            Math.min(
                                    aeRange.getUpper(),
                                    mMotion26368AeBaseSteps));
            mMotion26368AeBaseReady = true;
        }

        float shutterConfidence =
                motion26368Clamp01(
                        (float) (MOTION_26368_AE_ZERO_NS
                                - actualExposure)
                                / (float) (MOTION_26368_AE_ZERO_NS
                                - MOTION_26368_AE_FULL_NS));

        float isoConfidence =
                motion26368Clamp01(
                        (float) (MOTION_26368_AE_ZERO_ISO
                                - actualIso)
                                / (float) (MOTION_26368_AE_ZERO_ISO
                                - MOTION_26368_AE_FULL_ISO));

        float brightSceneConfidence =
                shutterConfidence * isoConfidence;

        /*
         * IRIS_26380_SCENE_RELATIVE_EXPOSURE_NEED
         *
         * RAW signal is primary when fresh. ISO is only a soft modifier.
         */
        Long iris26380ResultTimestamp =
                result.get(CaptureResult.SENSOR_TIMESTAMP);

        long iris26380RawAgeNs =
                iris26380ResultTimestamp == null
                        || mMotion26380RawSignalTimestampNs <= 0L
                        ? Long.MAX_VALUE
                        : Math.abs(
                                iris26380ResultTimestamp
                                        - mMotion26380RawSignalTimestampNs);

        boolean iris26380RawFresh =
                iris26380RawAgeNs <= 150_000_000L
                        && !Float.isNaN(mMotion26380RawFloorFraction)
                        && !Float.isNaN(mMotion26380RawShadowFraction)
                        && !Float.isNaN(mMotion26380RawHighlightFraction)
                        && !Float.isNaN(mMotion26380RawMeanSignal)
                        && mMotion26380RawSampleCount >= 64;

        float iris26380FloorPressure =
                iris26380RawFresh
                        ? motion26368Clamp01(
                                (mMotion26380RawFloorFraction - 0.18f)
                                        / (0.55f - 0.18f))
                        : 0.0f;

        float iris26380ShadowPressure =
                iris26380RawFresh
                        ? motion26368Clamp01(
                                (mMotion26380RawShadowFraction - 0.35f)
                                        / (0.78f - 0.35f))
                        : 0.0f;

        float iris26380HighlightPressure =
                iris26380RawFresh
                        ? motion26368Clamp01(
                                (mMotion26380RawHighlightFraction - 0.002f)
                                        / (0.035f - 0.002f))
                        : 0.0f;

        float iris26380HighlightSafety =
                1.0f - iris26380HighlightPressure;

        float iris26380MeanDarkness =
                iris26380RawFresh
                        ? 1.0f
                                - motion26368Clamp01(
                                        (mMotion26380RawMeanSignal - 0.050f)
                                                / (0.220f - 0.050f))
                        : 0.0f;

        float iris26380RawNeed =
                iris26380RawFresh
                        ? Math.max(
                                iris26380FloorPressure,
                                0.70f * iris26380ShadowPressure)
                                * iris26380HighlightSafety
                                * (0.45f + 0.55f * iris26380MeanDarkness)
                        : 0.0f;

        /*
         * IRIS_26381_DYNAMIC_MOTION_SHUTTER_OPPORTUNITY
         * Replace 26380's fixed ~33 ms ceiling with a focal/camera-motion
         * aware ceiling that can approach the established 1/15 s dark limit.
         */
        long iris26381OpportunityCeilingNs =
                iris26381MotionOpportunityCeilingNs(result);
        mMotion26382LastOpportunityCeilingNs = iris26381OpportunityCeilingNs;

        float iris26380ShutterOpportunity =
                iris26381OpportunityCeilingNs <= 2_000_000L
                        ? 0.0f
                        : motion26368Clamp01(
                                (iris26381OpportunityCeilingNs
                                        - actualExposure)
                                        / (float)Math.max(
                                                1L,
                                                iris26381OpportunityCeilingNs
                                                        - 2_000_000L));

        /*
         * ISO is deliberately only a soft modifier.
         */
        float iris26380IsoModifier =
                0.72f + 0.28f * isoConfidence;

        /*
         * IRIS_26382_RAW_QUALITY_DRIVES_PRESSURE
         *
         * 26381 correctly found the legal shutter ceiling, but multiplied
         * severe RAW starvation by the remaining-distance fraction. That
         * made pressure collapse near the ceiling even when RAW quality had
         * not improved. Keep a bounded pressure floor while more legal
         * integration time exists; let RAW quality/highlights terminate it.
         */
        float iris26382OpportunityEligibility =
                iris26380ShutterOpportunity > 0.015f ? 1.0f : 0.0f;
        float iris26382SevereNeed =
                motion26368Clamp01((iris26380RawNeed - 0.45f) / 0.45f);
        float iris26382PressureShape =
                Math.max(
                        iris26380ShutterOpportunity,
                        iris26382OpportunityEligibility
                                * (0.55f + 0.25f * iris26382SevereNeed));

        float iris26380RawRequestedExtraEv =
                MOTION_26368_AE_MAX_EXTRA_EV
                        * iris26380RawNeed
                        * iris26382PressureShape
                        * iris26380IsoModifier;
        mMotion26382LastRawNeed = iris26380RawNeed;

        float iris26380MetadataFallbackEv =
                MOTION_26368_AE_MAX_EXTRA_EV
                        * brightSceneConfidence;

        float requestedExtraEv =
                iris26380RawFresh
                        ? iris26380RawRequestedExtraEv
                        : iris26380MetadataFallbackEv;

        int requestedExtraSteps =
                Math.max(
                        0,
                        Math.round(
                                requestedExtraEv
                                        / aeStep.floatValue()));

        int maximumExtraSteps =
                Math.max(
                        0,
                        aeRange.getUpper()
                                - mMotion26368AeBaseSteps);

        requestedExtraSteps =
                Math.min(
                        requestedExtraSteps,
                        maximumExtraSteps);

        if (requestedExtraSteps
                != mMotion26368AeCandidateExtraSteps) {
            mMotion26368AeCandidateExtraSteps =
                    requestedExtraSteps;
            mMotion26368AeCandidateFrames = 1;
        } else {
            mMotion26368AeCandidateFrames++;
        }

        if (mMotion26368AeCandidateFrames
                < MOTION_26368_AE_CONFIRM_FRAMES) {
            return;
        }

        if (requestedExtraSteps
                == mMotion26368AeAppliedExtraSteps) {
            return;
        }

        long nowMs = android.os.SystemClock.elapsedRealtime();
        if (nowMs - mMotion26368AeLastUpdateMs
                < MOTION_26368_AE_MIN_UPDATE_MS) {
            return;
        }

        int finalSteps =
                Math.max(
                        aeRange.getLower(),
                        Math.min(
                                aeRange.getUpper(),
                                mMotion26368AeBaseSteps
                                        + requestedExtraSteps));

        try {
            mPreviewRequestBuilder.set(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    finalSteps);

            mMotion26368AeAppliedExtraSteps =
                    requestedExtraSteps;
            mMotion26368AeLastUpdateMs = nowMs;

            rebuildPreviewBuilder();

            Log.i(
                    TAG,
                    "IRIS_26368_MOTION_ADAPTIVE_AE_BIAS"
                            + " exposureNs=" + actualExposure
                            + " iso=" + actualIso
                            + " shutterConfidence="
                            + shutterConfidence
                            + " isoConfidence="
                            + isoConfidence
                            + " brightSceneConfidence="
                            + brightSceneConfidence
                            + " iris26377BlackFloorCaptureBias=true"
                            + " iris26380RawFresh=" + iris26380RawFresh
                            + " iris26380RawAgeNs=" + iris26380RawAgeNs
                            + " iris26380FloorFraction="
                            + mMotion26380RawFloorFraction
                            + " iris26380ShadowFraction="
                            + mMotion26380RawShadowFraction
                            + " iris26380HighlightFraction="
                            + mMotion26380RawHighlightFraction
                            + " iris26380MeanSignal="
                            + mMotion26380RawMeanSignal
                            + " iris26380RawSamples="
                            + mMotion26380RawSampleCount
                            + " iris26380RawNeed=" + iris26380RawNeed
                            + " iris26380ShutterOpportunity="
                            + iris26380ShutterOpportunity
                            + " iris26381OpportunityCeilingNs="
                            + iris26381OpportunityCeilingNs
                            + " iris26380IsoModifier="
                            + iris26380IsoModifier
                            + " iris26380RawRequestedExtraEv="
                            + iris26380RawRequestedExtraEv
                            + " iris26382PressureShape="
                            + iris26382PressureShape
                            + " iris26382SevereNeed="
                            + iris26382SevereNeed
                            + " iris26380MetadataFallbackEv="
                            + iris26380MetadataFallbackEv
                            + " baseSteps="
                            + mMotion26368AeBaseSteps
                            + " extraSteps="
                            + requestedExtraSteps
                            + " finalSteps="
                            + finalSteps
                            + " stepEv="
                            + aeStep.floatValue()
                            + " appliedExtraEv="
                            + (requestedExtraSteps
                                    * aeStep.floatValue())
                            + " aeMode=" + aeMode);
        } catch (IllegalArgumentException
                | IllegalStateException exception) {
            Log.e(
                    TAG,
                    "IRIS_26368 AE compensation update failed: "
                            + Log.getStackTraceString(exception));
        }
    }

    private void restoreMotionPreviewAe() {
        /*
         * IRIS_26346_CONTINUOUS_AE_GROUPS
         *
         * Motion preview now remains under one continuous AE request. The old
         * implementation switched the repeating request from manual exposure
         * back to AE, rebuilt it, then switched back to manual. That request
         * oscillation was the source of the visible preview flash.
         *
         * Keep this private helper as a state reset for compatibility, but do
         * not mutate or resubmit the preview request here.
         */
        mMotionAeProbeActive = false;
        mMotionManualLadderActive = false;
        mMotionManualFrames = 0;
        mMotionAeWarmupFrames = 0;
        mMotionAeProbeFrames = 0;
        mMotionCandidateZone = 0;
        mMotionCandidateFrames = 0;
        mMotionActualCandidateExposureNs = 0L;
        mMotionActualCandidateIso = 0;
        mMotionActualCandidateFrames = 0;
        mMotionLastLadderDecision = "";
    }
    private int chooseMotionBrightnessZone(
            long exposureEnergy,
            int aeIso) {

        if (exposureEnergy >= MOTION_ZONE_15_ENERGY
                && aeIso >= MOTION_ZONE_15_MIN_AE_ISO) {
            return 3;
        }

        if (exposureEnergy >= MOTION_ZONE_30_ENERGY
                && aeIso >= MOTION_ZONE_30_MIN_AE_ISO) {
            return 2;
        }

        return 1;
    }
    private int chooseMotionGyroLimitZone(int gyroShakiness) {
        // Zone 3 (1/15) requires a very steady camera. Zone 2 (1/30) tolerates
        // moderate movement. Zone 1 (1/60) remains available for shaky scenes.
        if (gyroShakiness <= 35) return 3;
        if (gyroShakiness <= 180) return 2;
        return 1;
    }

    private void logMotionLadderDecision(
            int brightnessZone,
            int motionLimitZone,
            int desiredZone,
            long exposureEnergy,
            long actualExposure,
            int actualIso,
            int gyroShakiness,
            String reason) {

        String signature = brightnessZone
                + ":" + motionLimitZone
                + ":" + desiredZone
                + ":" + reason;

        if (signature.equals(mMotionLastLadderDecision)) {
            return;
        }

        mMotionLastLadderDecision = signature;

        Log.i(TAG, "MOTION_LADDER_DECISION"
                + " reason=" + reason
                + " brightnessZone=" + brightnessZone
                + " motionLimitZone=" + motionLimitZone
                + " desiredZone=" + desiredZone
                + " aeEnergy=" + exposureEnergy
                + " aeExposureNs=" + actualExposure
                + " aeIso=" + actualIso
                + " gyroShakiness=" + gyroShakiness
                + " candidateZone=" + mMotionCandidateZone
                + " candidateFrames=" + mMotionCandidateFrames);
    }

    private long exposureForMotionZone(
            int zone,
            Integer antibandingMode) {

        boolean fiftyHz = antibandingMode != null
                && antibandingMode
                == CaptureResult.CONTROL_AE_ANTIBANDING_MODE_50HZ;

        if (fiftyHz) {
            if (zone >= 3) return 1_000_000_000L / 20L;
            if (zone == 2) return 1_000_000_000L / 30L;
            return 1_000_000_000L / 60L;
        }

        if (zone >= 3) return 1_000_000_000L / 15L;
        if (zone == 2) return 1_000_000_000L / 30L;
        return 1_000_000_000L / 60L;
    }
    private void updateMotionUnifiedExposure(
            @NonNull CaptureRequest completedRequest,
            @NonNull TotalCaptureResult result) {

        if (!isZslMode()
                || mZslCapturing
                || burst
                || isProcessing) {
            return;
        }

        Long actualExposure =
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer actualIso =
                result.get(CaptureResult.SENSOR_SENSITIVITY);
        if (actualExposure == null || actualIso == null
                || actualExposure <= 0L || actualIso <= 0) {
            return;
        }

        /*
         * Continuous AE observer only. This callback records actual exposure
         * groups and never changes or resubmits the preview request.
         */
        mMotionAeProbeActive = false;
        mMotionManualLadderActive = false;
        mMotionManualFrames = 0;

        boolean sameCandidate = false;
        if (mMotionActualCandidateExposureNs > 0L
                && mMotionActualCandidateIso > 0) {
            long exposureTolerance = Math.max(
                    750_000L,
                    mMotionActualCandidateExposureNs / 12L);
            int isoTolerance = Math.max(
                    2,
                    mMotionActualCandidateIso / 10);

            sameCandidate =
                    Math.abs(actualExposure
                            - mMotionActualCandidateExposureNs)
                            <= exposureTolerance
                    && Math.abs(actualIso
                            - mMotionActualCandidateIso)
                            <= isoTolerance;
        }

        if (sameCandidate) {
            mMotionActualCandidateFrames++;
        } else {
            mMotionActualCandidateExposureNs = actualExposure;
            mMotionActualCandidateIso = actualIso;
            mMotionActualCandidateFrames = 1;
        }

        if (mMotionActualCandidateFrames
                >= MOTION_ACTUAL_GENERATION_CONFIRM_FRAMES) {
            boolean groupChanged =
                    mMotionUnifiedExposureNs <= 0L
                            || mMotionUnifiedIso <= 0
                            || Math.abs(actualExposure
                                    - mMotionUnifiedExposureNs)
                                    > Math.max(
                                            750_000L,
                                            actualExposure / 12L)
                            || Math.abs(actualIso
                                    - mMotionUnifiedIso)
                                    > Math.max(2, actualIso / 10);

            mMotionUnifiedExposureNs = actualExposure;
            mMotionUnifiedIso = actualIso;
            mMotionUnifiedSettledFrames =
                    mMotionActualCandidateFrames;

            if (groupChanged) {
                Log.i(TAG, "MOTION_CONTINUOUS_AE_GROUP"
                        + " exposureNs=" + actualExposure
                        + " iso=" + actualIso
                        + " stableFrames="
                        + mMotionActualCandidateFrames
                        + " ringCleared=false"
                        + " previewRebuilt=false");
                /* IRIS_26871_B_HAL_ANTIBANDING_OBSERVED
                 * This reports HAL's *actual* result, not just the AUTO request.
                 * Emit only on an existing confirmed AE-group transition. */
                if (iris26983MatchedNormalPolicySelected()) {
                    Integer observedAnti = result.get(
                            CaptureResult.CONTROL_AE_ANTIBANDING_MODE);
                    Log.i(TAG, "IRIS_26871_B_HAL_ANTIBANDING_OBSERVED"
                            + " result=" + observedAnti
                            + " exposureNs=" + actualExposure
                            + " iso=" + actualIso
                            + " stableFrames=" + mMotionActualCandidateFrames);
                }
            }
        }
    }

    /* IRIS_26526_CAMERA2_SINGLE_PREVIEW_AUTHORITY
     * Bind the request to the actual CameraCaptureSession device whenever possible,
     * not the mutable preference that merely requests a restart.
     */
    private void iris26524ApplyZoomToPreviewBuilder() {
        if (mPreviewRequestBuilder == null || mCameraCharacteristics == null) return;
        IrisCameraRoute irisRoute = mCaptureSession == null
                ? mIrisOpeningRoute : mIrisSessionRoutes.get(mCaptureSession);
        String iris26527ActiveOwner = irisRoute != null
                ? irisRoute.provenOwnerId
                : (mCameraDevice == null ? null : mCameraDevice.getId());
        float residual = IrisZoomController.applyToRequest(
                mPreviewRequestBuilder, mCameraCharacteristics, iris26527ActiveOwner);
        if (mTextureView != null) mTextureView.setSoftwareZoom(residual);
    }

    /** Snapshot actual configured Camera2 characteristics identity for the settings screen. */
    public String iris26983SettingsPhysicalId() {
        final IrisCameraRoute route = mIrisActiveRoute;
        final String requested = PreferenceKeys.getCameraID();
        if (route == null || requested == null || !requested.equals(route.requestedOwnerId)
                || route.characteristicsId == null || route.characteristicsId.isEmpty()) return null;
        return route.characteristicsId;
    }

    public void applyIrisZoomNow() {
        if (burst || mPreviewRequestBuilder == null || mCaptureSession == null) return;
        rebuildPreviewBuilder();
    }

    /* IRIS_26679_SESSION_SAFE_PREVIEW_MUTATION
     * Camera2 session teardown is asynchronous. Snapshot and validate all mutable owners before
     * sending AF/AE requests so lifecycle overlap is a normal false return, never an exception
     * path. Existing callers may ignore the return; TouchFocus consumes it for deferred reset. */
    public boolean iris26679PreviewSessionReadyForControl() {
        return mCameraDevice != null && mCaptureSession != null && mPreviewRequestBuilder != null
                && mBackgroundHandler != null && mIris26548SessionConfigured
                && mIris26548RepeatingSubmitted;
    }

    /* IRIS_26910_B_STABLE_EXPOSURE_ON_ALL_AF_REBUILDS
     * Focus region, torch, FPS and user-interface updates must not replace the
     * verified 26909 manual pair. One owner at the LAST request-build boundary
     * protects repeating and AF one-shots, even if a caller wrote AE_MODE_ON.
     * The capture recipe's still requests are separate builders and untouched. */
    public boolean iris26910PreserveBManualExposure() {
        return iris26983DispatchOwnsManualPreview() && !iris26983DispatchUserManualExposure();
    }
    private void iris26910GuardPreviewExposure() {
        if (!iris26975CSelectedForMotion() && iris26910PreserveBManualExposure()) iris26983DispatchPutBManualOnBuilder();
    }

    /* IRIS_26975_C_PREVIEW_ZSL_HAL_OFF
     * A historical pre-shutter RAW belongs to the immutable PREVIEW request,
     * not the later C still request. Set OFF at initial preview creation and
     * at BOTH preview-resubmission boundaries, exclusively while C is selected.
     * Save and restore the previous builder settings on leaving C; A/B keep
     * their own original HAL parameters and image processing unchanged.
     * Unsupported NR/EDGE OFF does not mutate the active preview builder;
     * the C shutter's existing strict physical HAL guard rejects that lens.
     */
    private boolean mIris26975CPreviewHalOffActive = false;
    private Integer mIris26975CPreviewOriginalNr = null;
    private Integer mIris26975CPreviewOriginalEdge = null;

    private boolean iris26975CSelectedForMotion() {
        return isZslMode() && getAuthoritativeCameraMode() == CameraMode.MOTION && iris26975CSelectedForCapture();
    }

    public boolean iris26975CSelectedForCapture() {
        boolean cSelected = false;
        final CameraMode mode = getAuthoritativeCameraMode();
        if (!mIsRecordingVideo && ((isZslMode() && mode == CameraMode.MOTION &&
                !PreferenceKeys.isIrisSuperResOn()) || mode == CameraMode.NIGHT) &&
                physicalID != null && !physicalID.isEmpty()) {
            try {
                cSelected = "C".equals(com.particlesdevs.photoncamera.settings
                        .Iris26856ABSettings.read(PhotonCamera.getApplicationContextStatic(),
                                physicalID, com.particlesdevs.photoncamera.settings
                                        .PreferenceKeys.getCameraID()).id);
            } catch (RuntimeException selectionError) {
                Log.w(TAG, "IRIS_26975_C_PREVIEW_POLICY_SELECTION_UNAVAILABLE",
                        selectionError);
            }
        }
        return cSelected;
    }

    private void iris26975CApplyPreviewHalOff() {
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        if (builder == null) return;
        final boolean cSelected = iris26975CSelectedForCapture();
        if (!cSelected) {
            synchronized (mZslBufferLock) {
                if (mIris26975CZslPreviewSelected) iris26975CClearOwnZslLocked();
                mIris26979CTracking.reset();
                mIris26988CPreview.reset();
                iris26980CClearReferenceLocked();
                mIris26980CTouchRegion=null;
                mIris26975CZslPreviewSelected = false;
                mIris26975CProvenMeterRequest = null;
                mIris26975CLatestMeterResult = null;
                mIris26996CConfirmedMeter = null;
            }
            if (mIris26975CPreviewHalOffActive) {
                builder.set(CaptureRequest.NOISE_REDUCTION_MODE,
                        mIris26975CPreviewOriginalNr);
                builder.set(CaptureRequest.EDGE_MODE,
                        mIris26975CPreviewOriginalEdge);
                builder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                        mIris26975COriginalAntibanding);
                builder.set(CaptureRequest.CONTROL_AE_MODE, mIris26975COriginalAeMode);
                builder.set(CaptureRequest.CONTROL_AE_LOCK, mIris26975COriginalAeLock);
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, mIris26975COriginalShutter);
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, mIris26975COriginalIso);
                builder.set(CaptureRequest.SENSOR_FRAME_DURATION, mIris26975COriginalDuration);
                builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, mIris26975COriginalComp);
                if (android.os.Build.VERSION.SDK_INT >= 36 && mCameraCharacteristics != null &&
                        mCameraCharacteristics.getAvailableCaptureRequestKeys() != null &&
                        mCameraCharacteristics.getAvailableCaptureRequestKeys().contains(CaptureRequest.CONTROL_AE_PRIORITY_MODE))
                    builder.set(CaptureRequest.CONTROL_AE_PRIORITY_MODE, mIris26975COriginalPriority);
                mIris26975CPreviewHalOffActive = false;
                // Reapply B's own policy only after C relinquishes this shared builder.
                iris26910GuardPreviewExposure();
                mIris26975CPreviewOriginalNr = null;
                mIris26975CPreviewOriginalEdge = null;
                mIris26975COriginalAntibanding = null;
            }
            return;
        }
        if (mCameraManager == null || mCameraDevice == null) return;
        try {
            final CameraCharacteristics physical =
                    mCameraManager.getCameraCharacteristics(physicalID);
            final CameraCharacteristics opened =
                    mCameraManager.getCameraCharacteristics(mCameraDevice.getId());
            if (!iris26975CModeSupported(physical,
                    CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES,
                    CaptureRequest.NOISE_REDUCTION_MODE_OFF) ||
                !iris26975CModeSupported(physical,
                    CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES,
                    CaptureRequest.EDGE_MODE_OFF) ||
                !iris26975CModeSupported(opened,
                    CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES,
                    CaptureRequest.NOISE_REDUCTION_MODE_OFF) ||
                !iris26975CModeSupported(opened,
                    CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES,
                    CaptureRequest.EDGE_MODE_OFF)) {
                Log.w(TAG, "IRIS_26975_C_PREVIEW_ZSL_OFF_UNSUPPORTED physical=" + physicalID);
                return;
            }
            if (!mIris26975CPreviewHalOffActive) {
                mIris26975CPreviewOriginalNr = builder.get(CaptureRequest.NOISE_REDUCTION_MODE);
                mIris26975CPreviewOriginalEdge = builder.get(CaptureRequest.EDGE_MODE);
                mIris26975COriginalAntibanding = builder.get(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE);
                mIris26975COriginalAeMode = builder.get(CaptureRequest.CONTROL_AE_MODE);
                mIris26975COriginalAeLock = builder.get(CaptureRequest.CONTROL_AE_LOCK);
                mIris26975COriginalShutter = builder.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
                mIris26975COriginalIso = builder.get(CaptureRequest.SENSOR_SENSITIVITY);
                mIris26975COriginalDuration = builder.get(CaptureRequest.SENSOR_FRAME_DURATION);
                mIris26975COriginalComp = builder.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
                if (android.os.Build.VERSION.SDK_INT >= 36)
                    mIris26975COriginalPriority = builder.get(CaptureRequest.CONTROL_AE_PRIORITY_MODE);
            }
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_OFF);
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF);
            // Pinned bjzhou Camera2Controller never writes ANTIBANDING_MODE.
            // Restore this builder's own PREVIEW template value, not B's forced AUTO.
            builder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                    mIris26975CFactoryPreviewAntibanding);
            // Donor full-auto preview uses HAL AE, not the A/B shutter-priority loop.
            final boolean manualInput = getParamController() != null &&
                    (getParamController().getCurrentExposureValue() != 0.0 ||
                     getParamController().getCurrentISOValue() != 0.0);
            if (!manualInput) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                builder.set(CaptureRequest.CONTROL_AE_LOCK, false);
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
                builder.set(CaptureRequest.SENSOR_FRAME_DURATION, null);
                final boolean cMotion=iris26975CSelectedForMotion();
                synchronized(mZslBufferLock) {
                    if(mIris26980CTouchRegion!=null && !java.util.Objects.equals(mIris26980CTouchLens,physicalID)) {
                        mIris26980CTouchRegion=null;
                        mIris26980CTouchLens=null;
                    }
                    if(cMotion && mIris26980CTouchRegion!=null) {
                        builder.set(CaptureRequest.CONTROL_AE_REGIONS,mIris26980CTouchRegion.clone());
                        builder.set(CaptureRequest.CONTROL_AF_REGIONS,mIris26980CTouchRegion.clone());
                    }
                }
                final CameraCharacteristics aeChars=cMotion?opened:physical;
                final android.util.Range<Integer> comp=aeChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
                final android.util.Rational step=aeChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
                if (comp != null) {
                    int userComp = getParamController() == null ? 0 : getParamController().EV;
                    final int target;
                    synchronized(mZslBufferLock) {
                        mIris26979CTracking.selectLens(physicalID);
                        final CaptureRequest previous=mIris26975CProvenRawPreviewRequest;
                        if(cMotion && previous!=null &&
                                (!java.util.Objects.equals(previous.get(CaptureRequest.SCALER_CROP_REGION),
                                        builder.get(CaptureRequest.SCALER_CROP_REGION)) ||
                                 (android.os.Build.VERSION.SDK_INT>=30 &&
                                  !java.util.Objects.equals(previous.get(CaptureRequest.CONTROL_ZOOM_RATIO),
                                        builder.get(CaptureRequest.CONTROL_ZOOM_RATIO))))) {
                            mIris26979CTracking.clearProtection();
                            iris26980CClearReferenceLocked();
                        }
                        mIris26979CTracking.selectUserComp(Math.max(comp.getLower(),Math.min(comp.getUpper(),userComp)));
                        target=cMotion?mIris26979CTracking.compensation(userComp,comp.getLower(),comp.getUpper(),step==null?0f:step.floatValue()):Math.max(comp.getLower(),Math.min(comp.getUpper(),userComp));
                    }
                    builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,target);
                }
            } else {
                synchronized(mZslBufferLock) { mIris26979CTracking.clearProtection(); }
                // Original donor caps manual PHOTO preview at 1/15s, while still capture uses
                // the full explicit user shutter. Do not alter the user's requested still value.
                final long userSs = Math.round(getParamController().getCurrentExposureValue());
                final int userIso = (int)Math.round(getParamController().getCurrentISOValue());
                final Long priorSs = builder.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
                final Integer priorIso = builder.get(CaptureRequest.SENSOR_SENSITIVITY);
                final android.util.Range<Long> ssRange = physical.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
                final android.util.Range<Integer> isoRange = physical.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
                if (ssRange != null && isoRange != null && (userSs > 0 || priorSs != null && priorSs > 0L) &&
                        (userIso > 0 || priorIso != null && priorIso > 0)) {
                    long stillSs = userSs > 0 ? userSs : priorSs;
                    int stillIso = userIso > 0 ? userIso : priorIso;
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
                    builder.set(CaptureRequest.CONTROL_AE_LOCK, false);
                    builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME,
                            Math.max(ssRange.getLower(),Math.min(ssRange.getUpper(),
                                    iris26975CSelectedForMotion()?stillSs:Math.min(stillSs,1_000_000_000L / 15L))));
                    builder.set(CaptureRequest.SENSOR_SENSITIVITY,
                            Math.max(isoRange.getLower(),Math.min(isoRange.getUpper(),stillIso)));
                    builder.set(CaptureRequest.SENSOR_FRAME_DURATION,null);
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= 36 && opened.getAvailableCaptureRequestKeys() != null &&
                    opened.getAvailableCaptureRequestKeys().contains(CaptureRequest.CONTROL_AE_PRIORITY_MODE)) {
                builder.set(CaptureRequest.CONTROL_AE_PRIORITY_MODE,
                        CameraMetadata.CONTROL_AE_PRIORITY_MODE_OFF);
            }
            mIris26975CPreviewHalOffActive = true;
            synchronized (mZslBufferLock) {
                if (!iris26975CSelectedForMotion()) {
                    if (mIris26975CZslPreviewSelected) iris26975CClearOwnZslLocked();
                    mIris26975CZslPreviewSelected = false;
                    return;
                }
                if (!mIris26975CZslPreviewSelected) {
                    iris26975CClearOwnZslLocked();
                    // The previous A/B rolling RAW leases must not co-own HAL
                    // ImageReader slots while C's private ring becomes active.
                    while (!mZslRingBuffer.isEmpty()) {
                        final Image held = mZslRingBuffer.pollFirst();
                        if (held != null) held.close();
                    }
                }
                mIris26975CZslPreviewSelected = true;
            }
        } catch (CameraAccessException | IllegalArgumentException lookupFailure) {
            Log.w(TAG, "IRIS_26975_C_PREVIEW_ZSL_OFF_CANNOT_APPLY", lookupFailure);
        }
    }

    private static boolean iris26975CModeSupported(CameraCharacteristics characteristics,
            CameraCharacteristics.Key<int[]> key, int required) {
        if (characteristics == null) return false;
        final int[] modes = characteristics.get(key);
        if (modes == null) return false;
        for (int mode : modes) if (mode == required) return true;
        return false;
    }

    public boolean rebuildPreviewBuilder() { return rebuildPreviewBuilder(false); }
    private boolean rebuildPreviewBuilder(boolean cInternalMeter) {
        if (burst) return false;
        if (iris26975CSelectedForCapture() && ((mIris26976CCaptureAdmission && !(cInternalMeter && mIris26980CWaitingForLock)) || mIris26972CShutterSession!=null)) return false;
        final CameraCaptureSession session = mCaptureSession;
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        final Handler handler = mBackgroundHandler;
        if (session == null || builder == null || handler == null) {
            Log.d(TAG, "IRIS_26679_PREVIEW_REBUILD_SKIPPED repeating=true session="
                    + (session != null) + " builder=" + (builder != null)
                    + " handler=" + (handler != null));
            return false;
        }
        try { synchronized(builder) {
//            session.stopRepeating();
            iris26524ApplyZoomToPreviewBuilder();
            iris26910GuardPreviewExposure();
            iris26975CApplyPreviewHalOff();
            final CaptureRequest next = builder.build();
            if (iris26975CSelectedForMotion()) {
                synchronized (mZslBufferLock) {
                    session.setRepeatingRequest(next, mCaptureCallback, handler);
                    mPreviewInputRequest=next;
                    iris26975CRecordPreviewRequest(session,builder,next);
                }
            } else {
                mPreviewInputRequest=next;
                iris26975CRecordPreviewRequest(session,builder,next);
                session.setRepeatingRequest(next,mCaptureCallback,handler);
            }
            return true;
        }} catch (IllegalStateException | IllegalArgumentException e) {
            Logger.warnShort(TAG, "Cannot rebuildPreviewBuilder()!", e);
            return false;
        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            return false;
        }
    }

    public boolean rebuildPreviewBuilderOneShot() {
        if (burst) return false;
        if (iris26975CSelectedForCapture() && (mIris26976CCaptureAdmission || mIris26972CShutterSession!=null)) return false;
        final CameraCaptureSession session = mCaptureSession;
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        final Handler handler = mBackgroundHandler;
        if (session == null || builder == null || handler == null) {
            Log.d(TAG, "IRIS_26679_PREVIEW_REBUILD_SKIPPED oneShot=true session="
                    + (session != null) + " builder=" + (builder != null)
                    + " handler=" + (handler != null));
            return false;
        }
        try {
            Log.d(TAG, "rebuildPreviewBuilderOneShot: " + session + " " + builder + " " + mCaptureCallback + " " + handler);
            iris26524ApplyZoomToPreviewBuilder();
            iris26910GuardPreviewExposure();
            iris26975CApplyPreviewHalOff();
            session.capture(builder.build(), mCaptureCallback, handler);
            return true;
        } catch (IllegalStateException | IllegalArgumentException e) {
            Logger.warnShort(TAG, "Cannot rebuildPreviewBuilderOneShot()!", e);
            return false;
        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            return false;
        }
    }

    /**
     * Configures the necessary {@link Matrix} transformation to `mTextureView`.
     * This method should be called after the camera preview size is determined in
     * setUpCameraOutputs and also the size of `mTextureView` is fixed.
     *
     * @param viewWidth  The width of `mTextureView`
     * @param viewHeight The height of `mTextureView`
     */
    private void configureTransform(int viewWidth, int viewHeight) {
        if (null == mTextureView || null == mPreviewSize) {
            return;
        }
        int rotation = PhotonCamera.getGravity().getRotation();//activity.getWindowManager().getDefaultDisplay().getRotation();
        Matrix matrix = new Matrix();
        RectF viewRect = new RectF(0, 0, viewWidth, viewHeight);
        RectF bufferRect = new RectF(0, 0, mPreviewSize.getHeight(), mPreviewSize.getWidth());
        float centerX = viewRect.centerX();
        float centerY = viewRect.centerY();
        /*
        if (Surface.ROTATION_90 == rotation || Surface.ROTATION_270 == rotation) {
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
            float scale = Math.max(
                    (float) viewHeight / mPreviewSize.getHeight(),
                    (float) viewWidth / mPreviewSize.getWidth());
            matrix.postScale(scale, scale, centerX, centerY);
            matrix.postRotate(90 * (rotation - 2), centerX, centerY);
        } else if (Surface.ROTATION_180 == rotation) {
            matrix.postRotate(180, centerX, centerY);
        }*/
        //mTextureView.setTransform(matrix);
        if (mIrisOpeningRoute != null && mIrisOpeningRoute.opticalInverted) {
            mTextureView.setOrientation(iris27008Orientation(mSensorOrientation, mIrisOpeningRoute) + 90);
        } else {
            mTextureView.setOrientation(mSensorOrientation+90);
        }
        updatePreviewMirror();
    }

    private void updatePreviewMirror() {
        if (mTextureView == null || mCameraCharacteristics == null) {
            return;
        }
        Integer facing = mCameraCharacteristics.get(CameraCharacteristics.LENS_FACING);
        boolean mirror = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
        mTextureView.setMirror(mirror);
    }

    private ArrayList<Size> getAllTargets(){
        CameraCharacteristics characteristics =  this.mCameraCharacteristicsMap.get(physicalID);
        StreamConfigurationMap map = characteristics.get(
                CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        ArrayList<Size> allTargets = new ArrayList<>();

        Size[] targetSizes = map.getOutputSizes(mTargetFormat);
        if(targetSizes != null)
            allTargets.addAll(Arrays.asList(targetSizes));
        if(PhotonCamera.getSettings().QuadBayer) {
            useMaximumResolutionKey = false;
            int[] capabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            if (capabilities != null) for (int capability : capabilities) {
                if (capability == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR) {
                    Size arraySize = null;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        arraySize = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION);
                    }
                    if(arraySize != null) {
                        useMaximumResolutionKey = true;
                        allTargets.add(arraySize);
                    }
                }
            }
            if(!useMaximumResolutionKey) {
                Size[] highResSizes = map.getHighResolutionOutputSizes(mTargetFormat);
                // Extend targetSizes with high resolution sizes
                if (highResSizes != null && highResSizes.length > 0) {
                    allTargets.addAll(Arrays.asList(highResSizes));
                }
                var keys = CameraReflectionApi.getCameraCharacteristicsKeys(characteristics, null, true);
                for (Object keyObj : keys) {
                    try {
                        if (keyObj instanceof CameraCharacteristics.Key<?>) {
                            CameraCharacteristics.Key<?> key = (CameraCharacteristics.Key<?>) keyObj;
                            if (key.getName().contains("StreamConfigurations")) {
                                Object res = characteristics.get(key);
                                int[] vals = (int[]) res;
                                for (int i = 0; i < vals.length; i += 4) {
                                    int format = vals[i];
                                    int width = vals[i + 1];
                                    int height = vals[i + 2];
                                    if (format == mTargetFormat) {
                                        allTargets.add(new Size(width, height));
                                        Log.d(TAG, "Added custom resolution(" + key.getName() + "):" + width + " " + height);
                                    }
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return allTargets;
    }
    private IrisCameraRoute iris26527ResolveRoute(String selectedId) {
        String requested = selectedId == null ? "" : selectedId;
        String logical = requested;
        String physical = requested;
        if (requested.contains("-")) {
            String[] ids = requested.split("-", 2);
            logical = ids[0];
            physical = ids[1];
        }
        boolean directListed = false;
        try {
            directListed = Arrays.asList(mCameraManager.getCameraIdList()).contains(physical);
        } catch (Throwable ignored) {}
        if (!requested.equals(physical) && directListed) {
            return new IrisCameraRoute(requested, physical, null, physical, requested,
                    "direct-physical");
        }
        if (!requested.equals(physical) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                CameraCharacteristics logicalChars = mCameraManager.getCameraCharacteristics(logical);
                if (logicalChars.getPhysicalCameraIds().contains(physical)) {
                    return new IrisCameraRoute(requested, logical, physical, physical, requested,
                            "logical+physical-output");
                }
            } catch (Throwable ignored) {}
            /* IRIS_26527_ADAPTIVE_LOGICAL_PHYSICAL_SEARCH
             * Some vendors expose the requested physical lens under a logical camera other than
             * the settings hint. Search Camera2's real public IDs before degrading to logical-only.
             */
            try {
                for (String candidateLogical : mCameraManager.getCameraIdList()) {
                    CameraCharacteristics candidateChars =
                            mCameraManager.getCameraCharacteristics(candidateLogical);
                    if (candidateChars.getPhysicalCameraIds().contains(physical)) {
                        return new IrisCameraRoute(requested, candidateLogical, physical,
                                physical, requested, "adaptive-logical+physical-output");
                    }
                }
            } catch (Throwable error) {
                Log.w(TAG, "IRIS_26527_ADAPTIVE_ROUTE_SEARCH_FAILED requested=" + requested
                        + " error=" + error.getClass().getSimpleName());
            }
        }
        String opened = requested.equals(physical) ? physical : logical;
        return new IrisCameraRoute(requested, opened, null, opened, opened, "logical-only");
    }

    private void iris26527ApplyRouteToLegacyFields(IrisCameraRoute route) {
        if (route == null) return;
        logicalID = route.openedDeviceId;
        physicalID = route.characteristicsId;
        UpdateCameraCharacteristics(route.characteristicsId);
    }

    public void restartCameraForIrisHandoff(String requestedOwnerId) {
        PreferenceKeys.setCameraID(requestedOwnerId);
        final long generation = ++mIrisZoomCurtainGeneration;
        /* IRIS_26528_OPTICAL_HANDOFF_UI_THREAD_RESTART
         * restartCamera() historically runs from CameraUIController / ScaleGestureDetector on
         * the main thread and directly touches UI-owned preview state. 26527 moved it onto
         * processExecutor behind the curtain, violating that contract and crashing at each
         * optical boundary. Always marshal the actual restart back to the Activity main thread.
         */
        Runnable restart = () -> activity.runOnUiThread(() -> {
            if (generation != mIrisZoomCurtainGeneration) return;
            Log.i(TAG, "IRIS_26528_OPTICAL_HANDOFF_UI_THREAD_RESTART generation="
                    + generation + " thread=" + Thread.currentThread().getName());
            restartCamera();
        });
        if (mTextureView == null) {
            restart.run();
            return;
        }
        activity.runOnUiThread(() -> {
            if (mIrisZoomCurtainClosed) {
                restart.run();
            } else {
                mIrisZoomCurtainClosed = true;
                mTextureView.animate().cancel();
                mTextureView.animate().alpha(0.0f).setDuration(90L)
                        .withEndAction(restart).start();
            }
            mTextureView.postDelayed(() -> {
                if (generation != mIrisZoomCurtainGeneration || !mIrisZoomCurtainClosed) return;
                Log.e(TAG, "IRIS_26527_ZOOM_CURTAIN_FAILSAFE generation=" + generation);
                IrisZoomController.abortPendingHandoff("curtain-timeout");
                mIrisZoomCurtainClosed = false;
                mTextureView.animate().cancel();
                mTextureView.setAlpha(1.0f);
                ++mIrisZoomCurtainGeneration;
            }, IRIS_26527_CURTAIN_FAILSAFE_MS);
        });
    }

    private void iris26527RevealZoomCurtain(String provenOwnerId) {
        if (!mIrisZoomCurtainClosed || mTextureView == null) return;
        final long generation = ++mIrisZoomCurtainGeneration;
        activity.runOnUiThread(() -> {
            if (generation != mIrisZoomCurtainGeneration) return;
            mIrisZoomCurtainClosed = false;
            mTextureView.animate().cancel();
            mTextureView.animate().alpha(1.0f).setDuration(90L).start();
            Log.i(TAG, "IRIS_26527_ZOOM_CURTAIN_REVEAL provenOwner=" + provenOwnerId);
        });
    }

    private void iris26548BeginCameraHealthGeneration(String reason) {
        iris26983RetireDirectPreview();
        mIris26548CameraHealthGeneration++;
        mIris26548SessionConfigured = false;
        mIris26548RepeatingSubmitted = false;
        mIris26548FirstCaptureResult = false;
        mIris26548FirstZslRaw = false;
        resetMotion26680StablePreviewAuthority(reason);
        synchronized (mMotion26678FlickerLock) {
            motion26678ResetDetectorLocked(mIris26548CameraHealthGeneration, 0L, 0);
        }
        Log.i(TAG, "IRIS_26548_CAMERA_START_REQUESTED generation="
                + mIris26548CameraHealthGeneration + " reason=" + reason);
    }

    private boolean iris26548MotionZslHasFrames() {
        synchronized (mZslBufferLock) {
            if (iris26975CSelectedForMotion()) return !mIris26975CZslRingBuffer.isEmpty();
            return !mZslRingBuffer.isEmpty();
        }
    }

    private boolean iris26555PreviewFlowHealthy() {
        return mIris26548SessionConfigured && mIris26548RepeatingSubmitted
                && mIris26548FirstCaptureResult && mTextureView != null
                && mTextureView.hasReceivedPreviewFrame();
    }

    private boolean iris26555MotionZslReady() {
        return PhotonCamera.getSettings().selectedMode != CameraMode.MOTION
                || !mIris26555RawStreamAvailable
                || (mIris26548FirstZslRaw && iris26548MotionZslHasFrames());
    }

    private boolean iris26555PreviewOnlyRecoveryActive() {
        return mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP
                || mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_PREVIEW_ONLY_FALLBACK;
    }

    private boolean iris26548CameraFlowHealthy() {
        if (!iris26555PreviewFlowHealthy()) return false;
        // Preview-only recovery intentionally has no RAW target. Its health proof is real
        // CaptureResult + real SurfaceTexture flow; RAW is evaluated only after full promotion.
        return iris26555PreviewOnlyRecoveryActive() || iris26555MotionZslReady();
    }

    private boolean iris26555CaptureOrProcessingOwnsCamera() {
        boolean nightOwned;
        synchronized (mIrisNight26540Lock) {
            nightOwned = mIrisNight26553ShutterDispatchPending || mIrisNight26540CaptureActive;
        }
        return CaptureController.isProcessing || mZslCapturing || burst
                || mState != STATE_PREVIEW || nightOwned;
    }

    private void iris26548SchedulePostOpenHealthCheck(@NonNull CameraDevice cameraDevice) {
        if (mBackgroundHandler == null) return;
        final long generation = mIris26548CameraHealthGeneration;
        mBackgroundHandler.postDelayed(() -> {
            if (generation != mIris26548CameraHealthGeneration
                    || mCameraDevice != cameraDevice) return;
            final boolean previewHealthy = iris26555PreviewFlowHealthy();
            final boolean motionZslReady = iris26555MotionZslReady();
            final boolean healthy = iris26548CameraFlowHealthy();
            Log.i(TAG, "IRIS_26548_CAMERA_HEALTH_CHECK generation=" + generation
                    + " healthy=" + healthy
                    + " sessionConfigured=" + mIris26548SessionConfigured
                    + " repeatingSubmitted=" + mIris26548RepeatingSubmitted
                    + " firstCaptureResult=" + mIris26548FirstCaptureResult
                    + " firstPreviewFrame=" + (mTextureView != null && mTextureView.hasReceivedPreviewFrame())
                    + " firstZslRaw=" + mIris26548FirstZslRaw
                    + " zslBuffered=" + iris26548MotionZslHasFrames()
                    + " recoveryCount=" + mIris26548ConsecutiveHealthRecoveries);
            Log.i(TAG, "IRIS_26553_PREVIEW_DIAG_HEALTH generation=" + generation
                    + " view=" + (mTextureView == null ? "null"
                    : (mTextureView.getWidth() + "x" + mTextureView.getHeight()
                    + ",alpha=" + mTextureView.getAlpha()
                    + ",visibility=" + mTextureView.getVisibility()))
                    + " outputSurfaceValid=" + (surface != null && surface.isValid())
                    + " device=" + (mCameraDevice == null ? "null" : mCameraDevice.getId())
                    + " activeRoute=" + mIrisActiveRoute);

            if (healthy) {
                if (mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP) {
                    iris26555PromoteProvenPreviewToFullTopology(cameraDevice, generation);
                    return;
                }
                if (mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_FULL_TOPOLOGY_RETRY) {
                    Log.i(TAG, "IRIS_26555_PREVIEW_RECOVERY_FULL_TOPOLOGY_PROVEN generation="
                            + generation + " rawReady=" + motionZslReady);
                    mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_NONE;
                }
                mIris26548ConsecutiveHealthRecoveries = 0;
                return;
            }

            // A live preview with a not-yet-populated Motion RAW ring is not a black-preview
            // failure. Keep the working session and let the shutter readiness guard wait for RAW.
            if (previewHealthy && !motionZslReady) {
                Log.w(TAG, "IRIS_26555_MOTION_ZSL_NOT_READY generation=" + generation
                        + " previewPreserved=true sessionRecovery=false");
                return;
            }

            if (iris26555CaptureOrProcessingOwnsCamera()) {
                Log.w(TAG, "IRIS_26555_CAMERA_RECOVERY_SUPPRESSED captureOrProcessingOwner=true"
                        + " generation=" + generation);
                return;
            }

            if (mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_FULL_TOPOLOGY_RETRY) {
                // The preview-only bootstrap proved the device/Surface path. If adding the normal
                // outputs kills flow again, preserve preview rather than repeating that topology.
                iris26555ReturnToPreviewOnlyFallback(cameraDevice, generation);
                return;
            }
            if (mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_PREVIEW_ONLY_FALLBACK) {
                Log.e(TAG, "IRIS_26555_PREVIEW_RECOVERY_TERMINAL generation=" + generation
                        + " previewOnlyFallbackSilent=true repeatedRecovery=false");
                return;
            }
            if (mIris26555PreviewRecoveryStage == IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP) {
                Log.e(TAG, "IRIS_26555_PREVIEW_RECOVERY_TERMINAL generation=" + generation
                        + " previewOnlyBootstrapSilent=true repeatedRecovery=false");
                return;
            }

            if (mIris26548ConsecutiveHealthRecoveries >= 1) {
                Log.e(TAG, "IRIS_26548_CAMERA_SESSION_STALLED recoverySuppressed=true generation="
                        + generation + " recoveryStage=" + mIris26555PreviewRecoveryStage);
                return;
            }

            final boolean previewFrameMissing = mTextureView == null
                    || !mTextureView.hasReceivedPreviewFrame();
            final boolean configuredButSilent = mIris26548SessionConfigured
                    && mIris26548RepeatingSubmitted
                    && (!mIris26548FirstCaptureResult || previewFrameMissing);
            mIris26548ConsecutiveHealthRecoveries++;
            if (configuredButSilent) {
                Log.e(TAG, "IRIS_26555_PREVIEW_SILENT_SESSION_RECOVERY generation=" + generation
                        + " recovery=preview_only_bootstrap"
                        + " missingResult=" + !mIris26548FirstCaptureResult
                        + " missingPreview=" + previewFrameMissing
                        + " manufacturerGate=false");
                iris26555RecoverConfiguredButSilentSession(cameraDevice, generation);
            } else {
                Log.e(TAG, "IRIS_26548_CAMERA_SESSION_STALLED recovery=single_restart generation="
                        + generation + " configured=" + mIris26548SessionConfigured
                        + " repeating=" + mIris26548RepeatingSubmitted);
                activity.runOnUiThread(() -> {
                    if (generation != mIris26548CameraHealthGeneration
                            || mCameraDevice != cameraDevice) return;
                    mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_NONE;
                    restartCamera();
                });
            }
        }, IRIS_26548_POST_OPEN_HEALTH_TIMEOUT_MS);
    }

    private void iris26555CloseSessionForRecovery() {
        CameraCaptureSession oldSession = mCaptureSession;
        mCaptureSession = null;
        if (oldSession == null) return;
        try { oldSession.stopRepeating(); } catch (Throwable ignored) {}
        try { oldSession.abortCaptures(); } catch (Throwable ignored) {}
        oldSession.close();
    }

    private void iris26555RecoverConfiguredButSilentSession(
            @NonNull CameraDevice cameraDevice, long failedGeneration) {
        if (mBackgroundHandler == null) return;
        mBackgroundHandler.post(() -> {
            if (failedGeneration != mIris26548CameraHealthGeneration
                    || mCameraDevice != cameraDevice) return;
            if (iris26555CaptureOrProcessingOwnsCamera()) {
                Log.w(TAG, "IRIS_26555_CAMERA_RECOVERY_SUPPRESSED captureOrProcessingOwner=true"
                        + " generation=" + failedGeneration + " phase=dispatch");
                return;
            }
            if (surface == null || !surface.isValid()) {
                Log.w(TAG, "IRIS_26555_CAMERA_RECOVERY_SUPPRESSED invalidPreviewSurface=true"
                        + " generation=" + failedGeneration);
                return;
            }
            try {
                iris26555CloseSessionForRecovery();
                mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP;
                iris26548BeginCameraHealthGeneration("configured_but_silent_preview_only_bootstrap");
                Log.i(TAG, "IRIS_26555_PREVIEW_RECOVERY_TOPOLOGY generation="
                        + mIris26548CameraHealthGeneration
                        + " stage=preview_only_bootstrap outputs=preview deviceReopened=false");
                createCameraPreviewSession(false);
                iris26548SchedulePostOpenHealthCheck(cameraDevice);
            } catch (Throwable recoveryFailure) {
                Log.e(TAG, "IRIS_26555_PREVIEW_SILENT_SESSION_RECOVERY_FAILED", recoveryFailure);
            }
        });
    }

    private void iris26555PromoteProvenPreviewToFullTopology(
            @NonNull CameraDevice cameraDevice, long provenGeneration) {
        if (mBackgroundHandler == null) return;
        mBackgroundHandler.post(() -> {
            if (provenGeneration != mIris26548CameraHealthGeneration
                    || mCameraDevice != cameraDevice
                    || mIris26555PreviewRecoveryStage != IRIS_26555_RECOVERY_PREVIEW_ONLY_BOOTSTRAP) return;
            if (iris26555CaptureOrProcessingOwnsCamera()) return;
            try {
                iris26555CloseSessionForRecovery();
                mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_FULL_TOPOLOGY_RETRY;
                iris26548BeginCameraHealthGeneration("preview_only_proven_full_topology_retry");
                Log.i(TAG, "IRIS_26555_PREVIEW_RECOVERY_TOPOLOGY generation="
                        + mIris26548CameraHealthGeneration
                        + " stage=full_topology_retry previewPreviouslyProven=true");
                createCameraPreviewSession(false);
                iris26548SchedulePostOpenHealthCheck(cameraDevice);
            } catch (Throwable promotionFailure) {
                Log.e(TAG, "IRIS_26555_PREVIEW_RECOVERY_PROMOTION_FAILED", promotionFailure);
            }
        });
    }

    private void iris26555ReturnToPreviewOnlyFallback(
            @NonNull CameraDevice cameraDevice, long failedGeneration) {
        if (mBackgroundHandler == null) return;
        mBackgroundHandler.post(() -> {
            if (failedGeneration != mIris26548CameraHealthGeneration
                    || mCameraDevice != cameraDevice
                    || mIris26555PreviewRecoveryStage != IRIS_26555_RECOVERY_FULL_TOPOLOGY_RETRY) return;
            if (iris26555CaptureOrProcessingOwnsCamera()) return;
            try {
                iris26555CloseSessionForRecovery();
                mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_PREVIEW_ONLY_FALLBACK;
                iris26548BeginCameraHealthGeneration("full_topology_retry_failed_preview_only_fallback");
                Log.e(TAG, "IRIS_26555_PREVIEW_RECOVERY_TOPOLOGY generation="
                        + mIris26548CameraHealthGeneration
                        + " stage=preview_only_fallback fullTopologySuppressed=true");
                createCameraPreviewSession(false);
                iris26548SchedulePostOpenHealthCheck(cameraDevice);
            } catch (Throwable fallbackFailure) {
                Log.e(TAG, "IRIS_26555_PREVIEW_RECOVERY_FALLBACK_FAILED", fallbackFailure);
            }
        });
    }

    /**
     * IRIS_26682_STRICT_MODE_OWNER_RETIREMENT
     *
     * Mode changes are ownership handoffs, not ordinary camera restarts. Retire the complete
     * departing owner while the old mode is still authoritative; only after this returns may the
     * UI commit the destination mode and open its camera route. Processing transitions are already
     * rejected by CameraUIViewImpl, so readers may be closed unconditionally here.
     */
    public void retireModeForTransition(@NonNull CameraMode previousMode,
            @NonNull CameraMode nextMode, @NonNull Runnable onRetired) {
        if (previousMode == nextMode) {
            onRetired.run();
            return;
        }

        if (previousMode == CameraMode.SPEKTRA) {
            spektraModeController.exitForModeHandoff(() -> {
                Log.i(TAG, "IRIS_26696_MODE_OWNER_RETIRED from=" + previousMode
                        + " to=" + nextMode + " owner=SPEKTRA deviceClosed=true");
                onRetired.run();
            });
            return;
        }
        if (spektraModeController.isActive()) {
            // A stale duplicate owner must be neutralized, but it must never suppress retirement
            // of the authoritative legacy source owner below.
            spektraModeController.exitForModeHandoff();
            Log.w(TAG, "IRIS_26687_STALE_SPEKTRA_OWNER_RETIRED authoritativeSource="
                    + previousMode + " destination=" + nextMode);
        }

        if (CaptureController.isProcessing) {
            throw new IllegalStateException("Mode handoff attempted while legacy processing owns camera state");
        }

        boolean lockAcquired = false;
        try {
            mCameraOpenCloseLock.acquire();
            lockAcquired = true;
            if (mIsRecordingVideo) this.VideoEnd();
            if (mCaptureSession != null) {
                try { mCaptureSession.stopRepeating(); } catch (Throwable ignored) {}
                try { mCaptureSession.abortCaptures(); } catch (Throwable ignored) {}
                mCaptureSession.close();
                mCaptureSession = null;
            }
            if (mCameraDevice != null) {
                mCameraDevice.close();
                mCameraDevice = null;
            }
            if (mImageReaderPreview != null) {
                mImageReaderPreview.close();
                mImageReaderPreview = null;
            }
            if (mImageReaderRaw != null) {
                mImageReaderRaw.close();
                mImageReaderRaw = null;
            }
            if (mMediaRecorder != null) {
                mMediaRecorder.release();
                mMediaRecorder = null;
            }
            mPreviewRequestBuilder = null;
            mPreviewInputRequest = null;
            if (surface != null) {
                surface.release();
                surface = null;
            }
            clearMotionUnifiedBuffer();
            onUnlimited = false;
            unlimitedStarted = false;
            mState = STATE_CLOSED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retiring camera mode owner", e);
        } finally {
            if (lockAcquired) mCameraOpenCloseLock.release();
        }

        // Join the departing CameraBackground after its Camera2 objects are closed. A new mode does
        // not open until the old handler has stopped, so queued callbacks cannot leak across modes.
        stopBackgroundThread();
        Log.i(TAG, "IRIS_26682_MODE_OWNER_RETIRED from=" + previousMode
                + " to=" + nextMode + " owner=IRIS_LEGACY retired=true");
        onRetired.run();
    }

    @SuppressLint("MissingPermission")
    public void restartCamera() {
        Log.d(TAG, "restartCamera() called from \"" + Thread.currentThread().getName() + "\" Thread");
        final CameraMode authoritativeMode = getAuthoritativeCameraMode();
        CameraFragment.mSelectedMode = authoritativeMode;
        final boolean spektraTarget = authoritativeMode == CameraMode.SPEKTRA;
        if (spektraModeController.isActive()) {
            spektraModeController.exitForModeHandoff();
            Log.i(TAG, "IRIS_26687_SPEKTRA_RESTART_RETIRED target=" + CameraFragment.mSelectedMode);
        }
        if (spektraTarget) {
            // Retire the legacy Camera2 owner with the same concrete objects it normally closes,
            // but do not continue into its route/open sequence. Spektra owns the replacement camera.
            boolean iris26681LegacyLockAcquired = false;
            try {
                mCameraOpenCloseLock.acquire();
                iris26681LegacyLockAcquired = true;
                if (mIsRecordingVideo) this.VideoEnd();
                if (mCaptureSession != null) { mCaptureSession.close(); mCaptureSession = null; }
                if (mCameraDevice != null) { mCameraDevice.close(); mCameraDevice = null; }
                if (mImageReaderPreview != null && !isProcessing) {
                    mImageReaderPreview.close(); mImageReaderPreview = null;
                }
                if (mImageReaderRaw != null && !isProcessing) {
                    mImageReaderRaw.close(); mImageReaderRaw = null;
                }
                if (mMediaRecorder != null) { mMediaRecorder.release(); mMediaRecorder = null; }
                mPreviewRequestBuilder = null;
                if (surface != null) { surface.release(); surface = null; }
                stopBackgroundThread();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.e(TAG, "IRIS_26681_SPEKTRA_LEGACY_RETIRE_INTERRUPTED", e);
                return;
            } finally {
                if (iris26681LegacyLockAcquired) mCameraOpenCloseLock.release();
            }
            Log.i(TAG, "IRIS_26687_SPEKTRA_RESTART_DELEGATE camera=" + PhotonCamera.getSettings().mCameraID);
            spektraModeController.restart(PhotonCamera.getSettings().mCameraID, PreferenceKeys.getAeMode());
            return;
        }
        /* IRIS_26945_FRONT_REAR_PREVIEW_SESSION_BARRIER
         * Scope narrowly to a FRONT<->REAR change. Rear lens-to-lens transitions
         * and all rear capture pipelines retain exactly their previous behavior.
         * Begin holding old SurfaceTexture frames BEFORE camera orientation is
         * changed, since the GL preview surface is shared across camera opens.
         */
        if (mCameraDevice != null && mCameraCharacteristics != null && mTextureView != null) {
            try {
                Integer departingFacing = mCameraCharacteristics.get(
                        CameraCharacteristics.LENS_FACING);
                IrisCameraRoute arrivingRoute = iris26527ResolveRoute(
                        PhotonCamera.getSettings().mCameraID);
                CameraCharacteristics arrivingCharacteristics =
                        mCameraCharacteristicsMap.get(arrivingRoute.characteristicsId);
                if (arrivingCharacteristics == null) {
                    arrivingCharacteristics = mCameraManager.getCameraCharacteristics(
                            arrivingRoute.characteristicsId);
                }
                Integer arrivingFacing = arrivingCharacteristics.get(
                        CameraCharacteristics.LENS_FACING);
                if (departingFacing != null && arrivingFacing != null
                        && ((departingFacing == CameraCharacteristics.LENS_FACING_FRONT)
                        != (arrivingFacing == CameraCharacteristics.LENS_FACING_FRONT))) {
                    mTextureView.beginFrontRearPreviewHandoff();
                }
            } catch (CameraAccessException e) {
                Log.w(TAG, "IRIS_26945_PREVIEW_ROUTE_LOOKUP_FAILED " + e.getMessage());
            }
        }
        try {
            mCameraOpenCloseLock.acquire();
            if (mIsRecordingVideo) {
                this.VideoEnd();
            }

            if (mCaptureSession != null) {
                mCaptureSession.close();
                mCaptureSession = null;
            }
            if (null != mCameraDevice) {
                mCameraDevice.close();
                mCameraDevice = null;
            }
            if (null != mImageReaderPreview) {
                if (!isProcessing) {
                    mImageReaderPreview.close();
                    mImageReaderPreview = null;
                }
                if (!isProcessing && mImageReaderRaw != null) {
                    mImageReaderRaw.close();
                    mImageReaderRaw = null;
                }
            }
            if (null != mMediaRecorder) {
                mMediaRecorder.release();
                mMediaRecorder = null;
            }
            if (null != mPreviewRequestBuilder) {
                mPreviewRequestBuilder = null;
            }
            if (surface != null) {
                surface.release();
                surface = null;
            }
            stopBackgroundThread();
            cameraEventsListener.onCameraRestarted();
        } catch (Exception e) {
            Log.e(TAG, Log.getStackTraceString(e));
            throw new RuntimeException("Interrupted while trying to lock camera restarting.", e);
        } finally {
            try {
                mCameraOpenCloseLock.release();
            } catch (Exception ignored) {
                showToast("Failed to release camera");
            }
        }
        IrisCameraRoute irisRoute = iris26527ResolveRoute(PhotonCamera.getSettings().mCameraID);
        mIrisOpeningRoute = irisRoute;
        iris26527ApplyRouteToLegacyFields(irisRoute);
        Log.i(TAG, "IRIS_26527_CAMERA_ROUTE_OPEN " + irisRoute);
        mIris26555PreviewRecoveryStage = IRIS_26555_RECOVERY_NONE;
        iris26548BeginCameraHealthGeneration("restart_camera");

        // IRIS_26527_ROUTE_RESTART_ORDER: prepare the complete route/output state before the
        // asynchronous onOpened callback can create a capture session.
        startBackgroundThread();
        Size optimal = getPreviewOutputSize(
                getSafeDisplay(), mCameraCharacteristics, CameraFragment.mSelectedMode);
        setUpCameraOutputs(optimal.getWidth(), optimal.getHeight());
        configureTransform(optimal.getWidth(), optimal.getHeight());
        irisRoute = mIrisOpeningRoute;
        if (iris26684BlockLegacyCameraForSpektra("restart_pre_hal")) return;
        try {
            if (!mCameraOpenCloseLock.tryAcquire(2500, TimeUnit.MILLISECONDS)) {
                throw new RuntimeException("Time out waiting to lock camera opening.");
            }
            Log.i(TAG, "IRIS_26548_CAMERA_OPEN_REQUESTED generation="
                    + mIris26548CameraHealthGeneration + " camera=" + irisRoute.openedDeviceId
                    + " restart=true");
            if (iris26684BlockLegacyCameraForSpektra("restart_locked_pre_hal")) {
                mCameraOpenCloseLock.release();
                return;
            }
            this.mCameraManager.openCamera(irisRoute.openedDeviceId, mStateCallback, mBackgroundHandler);
        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        } catch (InterruptedException e) {
            throw new RuntimeException("Interrupted while trying to restart camera.", e);
        }
    }
    private Size getAspect(CameraMode targetMode){
        Size aspectRatio;
        if (targetMode == CameraMode.VIDEO || targetMode == CameraMode.RAWVIDEO || PhotonCamera.getSettings().aspect169) {
            aspectRatio = new Size(9, 16);
        } else {
            aspectRatio = new Size(3, 4);
        }
        return aspectRatio;
    }

    private Display getSafeDisplay() {
        if (mTextureView != null) {
            Display d = mTextureView.getDisplay();
            if (d != null) return d;
        }
        //noinspection deprecation
        return activity.getWindowManager().getDefaultDisplay();
    }

    //Size for preview drawing
    private Size getTextureOutputSize(
            Display display,
            CameraMode targetMode
    ) {
        Size aspectRatio = getAspect(targetMode);
        Point displayPoint = new Point();
        display.getRealSize(displayPoint);
        int shortSide = Math.min(displayPoint.x, displayPoint.y);
        int longSide = shortSide * aspectRatio.getHeight() / aspectRatio.getWidth();

        return new Size(longSide, shortSide);
    }

    //Size for preview buffer
    private Size getPreviewOutputSize(
            Display display,
            CameraCharacteristics characteristics,
            CameraMode targetMode
    ) {
        Size aspectRatio = getAspect(targetMode);
        Point displayPoint = new Point();
        display.getRealSize(displayPoint);
        int shortSide = Math.min(displayPoint.x, displayPoint.y);
        int longSide = shortSide / aspectRatio.getWidth() * aspectRatio.getHeight();


        // If image format is provided, use it to determine supported sizes; else use target class
        StreamConfigurationMap config = characteristics.get(
                CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);

        Size[] allSizes = config.getOutputSizes(SurfaceTexture.class);

        Size retsize = null;
        for (Size size : allSizes) {
            int sizeShort = Math.min(size.getHeight(), size.getWidth());
            int sizeLong = Math.max(size.getHeight(), size.getWidth());
            if (sizeLong % aspectRatio.getHeight() == 0 &&
                    sizeShort == aspectRatio.getWidth() * sizeLong / aspectRatio.getHeight() &&
                    sizeShort * sizeLong <= ResolutionSolution.previewRes) {
                retsize = new Size(sizeShort, sizeLong);
                break;
            }
            /*if (sizeShort <= shortSide && sizeLong <= longSide) {
                retsize = new Size(sizeShort, sizeLong);
                break;
            }*/
        }
        if (retsize == null) {
            retsize = new Size(800, 600);
        }
        return retsize;
    }

    /**
     * Lock the focus as the first step for a still image capture.
     */
    private boolean lockFocus() {
        if (burst) return false;
        final CameraCaptureSession session = mCaptureSession;
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        final Handler handler = mBackgroundHandler;
        if (session == null || builder == null || handler == null) {
            Log.w(TAG, "IRIS_26679_LOCK_FOCUS_REJECTED session=" + (session != null)
                    + " builder=" + (builder != null) + " handler=" + (handler != null));
            mState = STATE_PREVIEW;
            return false;
        }
        startTimerLocked();
        builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START);
        mState = STATE_WAITING_LOCK;
        try {
            session.setRepeatingRequest(builder.build(), mCaptureCallback, handler);
            return true;
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) {
            Log.e(TAG, "IRIS_26679_LOCK_FOCUS_REQUEST_FAILED", e);
            mState = STATE_PREVIEW;
            return false;
        }
    }

    /**
     * Run the precapture sequence for capturing a still image. This method should be called when
     * we get a response in {@link #mCaptureCallback} from {@link #lockFocus()}.
     */
    private void runPreCaptureSequence() {
        if (burst) return;
        final CameraCaptureSession session = mCaptureSession;
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        final Handler handler = mBackgroundHandler;
        if (session == null || builder == null || handler == null) {
            Log.w(TAG, "IRIS_26679_PRECAPTURE_REQUEST_REJECTED session=" + (session != null)
                    + " builder=" + (builder != null) + " handler=" + (handler != null));
            mState = STATE_PREVIEW;
            iris26679RejectShutter("AE_PRECAPTURE_SESSION_UNAVAILABLE", "Camera is still preparing");
            return;
        }
        try {
            // This is how to tell the camera to trigger.
            builder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START);
            // Tell #mCaptureCallback to wait for the precapture sequence to be set.
            mState = STATE_WAITING_PRECAPTURE;
            session.capture(builder.build(), mCaptureCallback, handler);
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) {
            Log.e(TAG, "IRIS_26679_PRECAPTURE_REQUEST_FAILED " + Log.getStackTraceString(e));
            mState = STATE_PREVIEW;
            iris26679RejectShutter("AE_PRECAPTURE_SESSION_UNAVAILABLE", "Camera is still preparing");
        }
    }

    private String physicalID = "";
    private String logicalID = "";

    /**
     * Opens the camera specified by {@link Settings#mCameraID}.
     */
    public void openCamera(int width, int height) {
        if (iris26684BlockLegacyCameraForSpektra("openCamera_entry")) return;
        //Open camera in non ui thread
        processExecutor.execute(()->{
            if (iris26684BlockLegacyCameraForSpektra("openCamera_async")) return;
            CameraFragment.mSelectedMode = PhotonCamera.getSettings().selectedMode;
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                //requestCameraPermission();
                return;
            }
            processExecutor.execute(()-> {
                mMediaRecorder = new MediaRecorder();
            });
            cameraEventsListener.onOpenCamera(this.mCameraManager);
            setUpCameraOutputs(width, height);
            configureTransform(width, height);
            try {
                if (!mCameraOpenCloseLock.tryAcquire(1000, TimeUnit.MILLISECONDS)) {
                    throw new RuntimeException("Time out waiting to lock camera opening.");
                }
                IrisCameraRoute irisRoute =
                        iris26527ResolveRoute(PhotonCamera.getSettings().mCameraID);
                mIrisOpeningRoute = irisRoute;
                iris26527ApplyRouteToLegacyFields(irisRoute);
                Log.i(TAG, "IRIS_26527_CAMERA_ROUTE_OPEN " + irisRoute);
                Log.i(TAG, "IRIS_26548_CAMERA_OPEN_REQUESTED generation="
                        + mIris26548CameraHealthGeneration + " camera=" + irisRoute.openedDeviceId);
                if (iris26684BlockLegacyCameraForSpektra("openCamera_pre_hal")) {
                    mCameraOpenCloseLock.release();
                    return;
                }
                this.mCameraManager.openCamera(
                        irisRoute.openedDeviceId, mStateCallback, mBackgroundHandler);
            } catch (CameraAccessException e) {
                Log.e(TAG, Log.getStackTraceString(e));
            } catch (InterruptedException e) {
                throw new RuntimeException("Interrupted while trying to lock camera opening.", e);
            }
    });
    }
    public void UpdateCameraCharacteristics(String cameraId) {
        PhotonCamera.getSpecificSensor().selectSpecifics(
                Integer.parseInt(cameraId));
        CameraCharacteristics characteristics = this.mCameraCharacteristicsMap.get(cameraId);
        mCameraCharacteristics = characteristics;
        //Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);

        StreamConfigurationMap map = null;
        if (mCameraCharacteristics != null) {
            map = mCameraCharacteristics.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        }
        if (map == null) {
            return;
        }
        ArrayList<Size> allTargets = getAllTargets();
        Size[] iris26555RawSizes = null;
        Size[] iris26555HighRawSizes = null;
        try { iris26555RawSizes = map.getOutputSizes(ImageFormat.RAW_SENSOR); }
        catch (Throwable ignored) {}
        try { iris26555HighRawSizes = map.getHighResolutionOutputSizes(ImageFormat.RAW_SENSOR); }
        catch (Throwable ignored) {}
        mIris26555RawStreamAvailable = (iris26555RawSizes != null && iris26555RawSizes.length > 0)
                || (iris26555HighRawSizes != null && iris26555HighRawSizes.length > 0)
                || (mTargetFormat == RAW_FORMAT && !allTargets.isEmpty());
        Log.i(TAG, "IRIS_26555_RAW_CAPABILITY available=" + mIris26555RawStreamAvailable
                + " standard=" + (iris26555RawSizes == null ? 0 : iris26555RawSizes.length)
                + " highRes=" + (iris26555HighRawSizes == null ? 0 : iris26555HighRawSizes.length)
                + " targetFormat=" + mTargetFormat + " manufacturerGate=false");

        Size preview = getCameraOutputSize(map.getOutputSizes(mPreviewTargetFormat));

        int maxjpg = 3;
        if (mTargetFormat == mPreviewTargetFormat && isDualSession)
            maxjpg = PhotonCamera.getSettings().frameCount + 3;
        if (isZslMode()) {
            if (iris26975CSelectedForMotion())
                maxjpg = Math.max(2, Math.min(30, PhotonCamera.getSettings().frameCount)) + 3;
            else
                maxjpg = Math.min(iris26556RequestedMotionFrames() + 3,
                        MOTION_26593_MAX_TOTAL_FRAMES + 3);
        }
        Size target = allTargets.isEmpty()
                ? preview
                : getCameraOutputSize(allTargets.toArray(new Size[0]), preview);
        Size aspect = getAspect(PhotonCamera.getSettings().selectedMode);
        if(preview.getWidth() > preview.getHeight())
            preview = new Size(preview.getWidth(),preview.getWidth()*aspect.getWidth()/aspect.getHeight());
        else {
            preview = new Size(preview.getHeight()*aspect.getWidth()/aspect.getHeight(),preview.getHeight());
        }
        if(mImageReaderPreview != null)
            mImageReaderPreview.close();

        mImageReaderPreview = ImageReader.newInstance(preview.getWidth(), preview.getHeight(), mPreviewTargetFormat, maxjpg);
        mImageReaderPreview.setOnImageAvailableListener(mOnYuvImageAvailableListener, mBackgroundHandler);
            mBufferSize = getPreviewOutputSize(getSafeDisplay(),characteristics,PhotonCamera.getSettings().selectedMode);

        if (mImageReaderRaw != null) {
            mImageReaderRaw.close();
            mImageReaderRaw = null;
        }
        final boolean iris26555TargetOutputAvailable = !allTargets.isEmpty();
        if (iris26555TargetOutputAvailable) {
            final boolean iris26725GoogleCpuReadableMotionRaw =
                    isMotion26725GooglePixelCompatibilityRoute()
                            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            && (mTargetFormat == ImageFormat.RAW_SENSOR
                                || mTargetFormat == ImageFormat.RAW10
                                || mTargetFormat == ImageFormat.RAW12);
            if (iris26725GoogleCpuReadableMotionRaw) {
                try {
                    mImageReaderRaw = ImageReader.newInstance(
                            target.getWidth(), target.getHeight(), mTargetFormat, maxjpg,
                            HardwareBuffer.USAGE_CPU_READ_OFTEN);
                    Log.i(TAG, "IRIS_26725_GOOGLE_CPU_READABLE_RAW_READER"
                            + " format=" + mTargetFormat
                            + " width=" + target.getWidth()
                            + " height=" + target.getHeight()
                            + " maxImages=" + maxjpg
                            + " usage=USAGE_CPU_READ_OFTEN"
                            + " nonGoogleReaderUnchanged=true");
                } catch (IllegalArgumentException | UnsupportedOperationException e) {
                    Log.w(TAG, "IRIS_26725_GOOGLE_CPU_READABLE_RAW_READER_UNAVAILABLE"
                            + " reason=" + e.getClass().getSimpleName()
                            + " fallbackReaderOnly=true finalCpuPreflightStillRequired=true");
                    mImageReaderRaw = ImageReader.newInstance(
                            target.getWidth(), target.getHeight(), mTargetFormat, maxjpg, 0x00100000);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (PhotonCamera.getSettings().QuadBayer
                    || !(Build.BRAND.equalsIgnoreCase("oppo")
                    || Build.BRAND.equalsIgnoreCase("vivo")
                    || Build.BRAND.equalsIgnoreCase("oneplus")
                    || Build.BRAND.equalsIgnoreCase("realme")
                    || Build.BRAND.equalsIgnoreCase("iqoo")
                    || Build.BRAND.equalsIgnoreCase("nothing")
            ))) {
                mImageReaderRaw = ImageReader.newInstance(
                        target.getWidth(), target.getHeight(), mTargetFormat, maxjpg, 0x00100000);
            } else {
                mImageReaderRaw = ImageReader.newInstance(
                        target.getWidth(), target.getHeight(), mTargetFormat, maxjpg);
            }
            mImageReaderRaw.setOnImageAvailableListener(mOnRawImageAvailableListener, mBackgroundHandler);
        } else {
            Log.w(TAG, "IRIS_26555_TARGET_STREAM_UNAVAILABLE previewContinues=true targetFormat="
                    + mTargetFormat + " rawAvailable=" + mIris26555RawStreamAvailable);
        }
        // Find out if we need to swap dimension to get the preview size relative to sensor
        // coordinate.
        int displayRotation = PhotonCamera.getGravity().getRotation();
        mSensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
        Range<Integer>[] ranges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null) {
            ranges = new Range[1];
            ranges[0] = new Range<>(14, 30);
        }
        int minLower = Integer.MAX_VALUE;
        for (Range<Integer> range : ranges) {
            if (range.getLower() < minLower) {
                minLower = range.getLower();
            }
        }
        if (minLower == Integer.MAX_VALUE) minLower = 14;
        FpsRangeAuto = new Range<>(minLower, 30);

        /*boolean swappedDimensions = false;
        switch (displayRotation) {
            case 0:
            case 180:
                if (mSensorOrientation == 90 || mSensorOrientation == 270) {
                    swappedDimensions = true;
                }
                break;
            case 90:
            case 270:
                if (mSensorOrientation == 0 || mSensorOrientation == 180) {
                    swappedDimensions = true;
                }
                break;
            default:
                Log.e(TAG, "Display rotation is invalid: " + displayRotation);
        }*/

        mCameraAfModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);

        /*Point displaySize = new Point();
        activity.getWindowManager().getDefaultDisplay().getSize(displaySize);
        int rotatedPreviewWidth = mPreviewWidth;
        int rotatedPreviewHeight = mPreviewHeight;

        mPreviewWidth = Math.max(rotatedPreviewHeight, rotatedPreviewWidth);
        mPreviewHeight = Math.min(rotatedPreviewHeight, rotatedPreviewWidth);*/




        /*mPreviewSize = chooseOptimalSize(map.getOutputSizes(SurfaceTexture.class),
                rotatedPreviewWidth, rotatedPreviewHeight, maxPreviewWidth*2,
                maxPreviewHeight*2, target);*/
        //mPreviewSize = new Size(mPreviewWidth, mPreviewHeight);


        // Danger, W.R.! Attempting to use too large a preview size could  exceed the camera
        //        // bus' bandwidth limitation, resulting in gorgeous previews but the storage of
        //        // garbage capture data.



        // We fit the aspect ratio of TextureView to the size of preview we picked.
        /*
        int orientation = activity.getResources().getConfiguration().orientation;

        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            mTextureView.setAspectRatio(
                    mPreviewSize.getWidth(), mPreviewSize.getHeight());
            mTextureView.cameraSize = new Point(mPreviewSize.getWidth(), mPreviewSize.getHeight());
        } else {
            mTextureView.setAspectRatio(
                    mPreviewSize.getHeight(), mPreviewSize.getWidth());
            mTextureView.cameraSize = new Point(mPreviewSize.getHeight(), mPreviewSize.getWidth());
        }*/


        // Check if the flash is supported.
        Boolean available = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        mFlashSupported = available != null && available;
        Camera2ApiAutoFix.Init();
        if (mMediaRecorder == null) {
            mMediaRecorder = new MediaRecorder();
//            setUpMediaRecorder();
        }
        activity.runOnUiThread(() -> {
            //Preview drawing size changing
            mPreviewSize = getTextureOutputSize(getSafeDisplay(), PhotonCamera.getSettings().selectedMode);
            mTextureView.setAspectRatio(
                    mPreviewSize.getHeight(), mPreviewSize.getWidth());
            updatePreviewMirror();
            cameraEventsListener.onCharacteristicsUpdated(characteristics);
            if (PhotonCamera.getSettings().DebugData)
                showToast("preview:" + new Point(mPreviewWidth, mPreviewHeight));
        });
        //activity.runOnUiThread(() -> cameraEventsListener.onCharacteristicsUpdated(characteristics));
    }
    Surface surface;
    private static final class Iris26983LivePreview {
        final CameraCaptureSession session;
        final CaptureRequest.Builder builder;
        final long generation;
        final Iris26983DirectPreviewPlan plan;
        final Iris26983DirectPreviewView view;
        final GLPreview gl;
        final java.util.Set<Surface> targets=new java.util.HashSet<>();
        final Iris26983DirectPreviewFence fence=new Iris26983DirectPreviewFence();
        volatile Iris26983DirectPreviewFence.Ticket ticket;
        boolean restoring;
        Iris26983LivePreview(CameraCaptureSession session,CaptureRequest.Builder builder,long generation,
                Iris26983DirectPreviewPlan plan,Iris26983DirectPreviewView view,GLPreview gl) {
            this.session=session;this.builder=builder;this.generation=generation;this.plan=plan;this.view=view;this.gl=gl;
            targets.add(plan.gl);targets.add(plan.raw);fence.bind(session,generation,true);
        }
    }
    private volatile Iris26983LivePreview iris26983LivePreview;
    private Iris26983DirectPreviewView iris26983DirectView() {
        GLPreview gl=mTextureView;
        if(gl==null || !(gl.getParent() instanceof android.view.View))return null;
        return ((android.view.View)gl.getParent()).findViewById(R.id.iris26983_direct_preview);
    }
    public boolean iris26983PhotoSrOwner() {
        if(mIsRecordingVideo || getAuthoritativeCameraMode()!=CameraMode.MOTION || !isZslMode())return false;
        try {String id=com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                PhotonCamera.getApplicationContextStatic(),physicalID,PreferenceKeys.getCameraID()).id;
            return "B".equals(id)||"C".equals(id);
        } catch(RuntimeException ignored){return false;}
    }
    public boolean iris26983CanChangeSrOwner(){return !mZslCapturing&&!burst&&mMotion26486InFlightBatches.get()==0&&
            mIris26972CShutterSession==null&&!mIris26976CCaptureAdmission&&!Iris26935BOnSession.isActive()&&!iris26983PreviewTransitionActive();}
    private boolean iris26983PreviewTransitionActive(){Iris26983LivePreview p=iris26983LivePreview;return p!=null&&p.ticket!=null;}
    private boolean iris26983PreviewCurrent(Iris26983LivePreview p){return p!=null&&iris26983LivePreview==p&&
            mCaptureSession==p.session&&mPreviewRequestBuilder==p.builder&&mIris26548CameraHealthGeneration==p.generation;}
    private void iris26983RetireDirectPreview(){
        Iris26983LivePreview p=iris26983LivePreview;iris26983LivePreview=null;
        if(p!=null){p.fence.invalidate(p.session,p.generation);if(p.ticket!=null)p.view.hide(p.ticket.capture);p.gl.iris26983SetDirect(false);}
    }
    private boolean iris26983SubmitPreview(Iris26983LivePreview p,Iris26983DirectPreviewRequests.Targets targets){
        if(!iris26983PreviewCurrent(p))return false;
        try{synchronized(p.builder){
            mPreviewInputRequest=Iris26983DirectPreviewRequests.submit(p.session,p.builder,p.plan,targets,p.targets,mCaptureCallback,mBackgroundHandler);
            return true;
        }}catch(CameraAccessException|RuntimeException e){Log.w(TAG,"IRIS_26983_DIRECT_REQUEST_REJECTED targets="+targets,e);return false;}
    }
    private void iris26983StartDirectPreview(long token,String owner,long generation){
        Handler h=mBackgroundHandler;if(h==null)return;
        h.post(()->{
            Iris26983LivePreview p=iris26983LivePreview;
            if(!iris26983PreviewCurrent(p)||generation!=p.generation||!mIris26548FirstZslRaw||
                    Iris26935BOnSession.currentToken()!=token||!p.gl.iris26983DirectDisplayEligible()){
                Log.i(TAG,"IRIS_26983_DIRECT_PREVIEW active=false reason=session_or_geometry_unproven owner="+owner);return;
            }
            Iris26983DirectPreviewFence.Ticket t=p.fence.begin(p.session,generation,token,
                    "C".equals(owner)?Iris26983DirectPreviewFence.Owner.C:Iris26983DirectPreviewFence.Owner.B,true,true,true);
            if(t==null)return;p.ticket=t;p.restoring=false;
            p.view.arm(token,p.gl.iris26983LastDrawnTimestamp(),p.gl,new Iris26983DirectPreviewView.Callback(){
                @Override public void ready(long n,long ts){h.post(()->{
                    if(!iris26983PreviewCurrent(p)||p.ticket!=t||p.restoring||Iris26935BOnSession.currentToken()!=n)return;
                    if(iris26983SubmitPreview(p,Iris26983DirectPreviewRequests.Targets.DIRECT)&&p.fence.directPresented(p.session,t,true,true)){
                        p.gl.iris26983SetDirect(true);
                        Log.i(TAG,"IRIS_26983_DIRECT_PREVIEW active=true directIsp=true owner="+owner+" topology="+p.plan.topology+" rawTarget=true frameTs="+ts);
                    }else iris26983RestoreDirect(p,t,"direct_target_rejected");
                });}
                @Override public void failed(long n,String reason){h.post(()->{if(iris26983PreviewCurrent(p)&&p.ticket==t)iris26983RestoreDirect(p,t,reason);});}
            });
            if(!iris26983SubmitPreview(p,Iris26983DirectPreviewRequests.Targets.BOTH)){iris26983RestoreDirect(p,t,"warmup_request_rejected");return;}
            h.postDelayed(()->{if(iris26983PreviewCurrent(p)&&p.ticket==t&&p.fence.state()==Iris26983DirectPreviewFence.State.WARM_DIRECT)
                iris26983RestoreDirect(p,t,"warmup_timeout");},1800);
        });
    }
    private void iris26983FinishDirectPreview(long token){
        Handler h=mBackgroundHandler;if(h==null)return;h.post(()->{
            Iris26983LivePreview p=iris26983LivePreview;
            if(iris26983PreviewCurrent(p)&&p.ticket!=null&&p.ticket.capture==token)iris26983RestoreDirect(p,p.ticket,"processing_terminal");
        });
    }
    private void iris26983RestoreDirect(Iris26983LivePreview p,Iris26983DirectPreviewFence.Ticket t,String reason){
        if(!iris26983PreviewCurrent(p)||p.ticket!=t||p.restoring)return;p.restoring=true;
        p.view.cancelWarmup(t.capture);
        p.gl.iris26983SetDirect(false);
        if(p.fence.state()==Iris26983DirectPreviewFence.State.WARM_DIRECT){iris26983RestoreGlOnly(p,t,reason+"_warm_cancelled",false);return;}
        final long before=p.gl.iris26983LastDrawnTimestamp();
        if(iris26983SubmitPreview(p,Iris26983DirectPreviewRequests.Targets.BOTH)&&p.fence.beginRestore(p.session,t,true)){
            iris26983WaitForGl(p,t,before,android.os.SystemClock.uptimeMillis()+1800,reason);
        }else iris26983RestoreGlOnly(p,t,reason+"_both_rejected",false);
    }
    private void iris26983WaitForGl(Iris26983LivePreview p,Iris26983DirectPreviewFence.Ticket t,long before,long deadline,String reason){
        if(!iris26983PreviewCurrent(p)||p.ticket!=t)return;
        if(p.gl.iris26983LastDrawnTimestamp()>before){
            mBackgroundHandler.postDelayed(()->iris26983RestoreGlOnly(p,t,reason,true),34);
        }else if(android.os.SystemClock.uptimeMillis()>=deadline){
            iris26983RestoreGlOnly(p,t,reason+"_gl_timeout",false);
        }else mBackgroundHandler.postDelayed(()->iris26983WaitForGl(p,t,before,deadline,reason),32);
    }
    private void iris26983RestoreGlOnly(Iris26983LivePreview p,Iris26983DirectPreviewFence.Ticket t,String reason,boolean freshGl){
        if(!iris26983PreviewCurrent(p)||p.ticket!=t)return;
        boolean ok=iris26983SubmitPreview(p,Iris26983DirectPreviewRequests.Targets.GL);
        if(!ok){ // direct surface may be destroyed; original preview + RAW still valid
            try{synchronized(p.builder){p.builder.addTarget(p.plan.gl);p.builder.removeTarget(p.plan.direct);
                CaptureRequest next=p.builder.build();p.session.setRepeatingRequest(next,mCaptureCallback,mBackgroundHandler);
                mPreviewInputRequest=next;p.targets.remove(p.plan.direct);p.targets.add(p.plan.gl);ok=true;}
            }catch(CameraAccessException|RuntimeException e){Log.e(TAG,"IRIS_26983_DIRECT_RESTORE_FAILED "+Log.getStackTraceString(e));}
        }
        p.gl.iris26983SetDirect(false);p.view.hide(t.capture);
        if(ok){if(freshGl)p.fence.glPresented(p.session,t,true,true);else p.fence.abortToGl(p.session,t,true);p.ticket=null;p.restoring=false;}
        else {iris26983RetireDirectPreview();activity.runOnUiThread(()->{if(mIris26548CameraHealthGeneration==p.generation&&mCaptureSession==p.session)restartCamera();});}
        Log.i(TAG,"IRIS_26983_DIRECT_PREVIEW active=false glRestored="+ok+" freshGl="+freshGl+" reason="+reason+" owner="+t.owner);
    }

    public void createCameraPreviewSession(boolean isBurstSession) {
        try {
            Log.i(TAG, "IRIS_26548_PREVIEW_SESSION_CREATE_BEGIN generation="
                    + mIris26548CameraHealthGeneration + " burstSession=" + isBurstSession);
            SurfaceTexture texture = mTextureView.getSurfaceTexture();
            if (texture == null) {
                Log.w(TAG, "createCameraPreviewSession(): SurfaceTexture not ready, waiting for surface");
                mTextureView.setSurfaceTextureListener(mSurfaceTextureListener);
                return;
            }
            // We configure the size of default buffer to be the size of camera preview we want.
            Log.d(TAG, "createCameraPreviewSession() mTextureView:" + mTextureView);
            Log.d(TAG, "createCameraPreviewSession() Texture:" + texture);
            Log.d(TAG, "bufferSize:" + mBufferSize);
            Log.d(TAG, "previewSize:" + mPreviewSize);
            Log.d(TAG, "ID:" + PhotonCamera.getSettings().mCameraID + " deviceID:" + mCameraDevice.getId() + " logicalID:" + logicalID + " physicalID:" + physicalID);

            //Camera output
            texture.setDefaultBufferSize(mBufferSize.getHeight(), mBufferSize.getWidth());

            // This is the output Surface we need to start preview.
            if(surface == null)
                surface = new Surface(texture);
            // We set up a CaptureRequest.Builder with the output Surface.
            setCaptureRequestBuilder();

            // Here, we create a CameraCaptureSession for camera preview.
            List<Surface> surfaces = configureSurfaces(isBurstSession);
            Log.d(TAG, "createCameraPreviewSession() surfaces:" + Arrays.toString(surfaces.toArray()));
            final IrisCameraRoute irisSessionRoute = mIrisOpeningRoute != null
                    ? mIrisOpeningRoute
                    : iris26527ResolveRoute(PhotonCamera.getSettings().mCameraID);
            ArrayList<OutputConfiguration> outputConfigurations = new ArrayList<>();
            for (Surface surfacei : surfaces) {
                var config = new OutputConfiguration(surfacei);
                if (irisSessionRoute.physicalOutputId != null
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    config.setPhysicalCameraId(irisSessionRoute.physicalOutputId);
                }
                outputConfigurations.add(config);
            }
            Log.i(TAG, "IRIS_26527_SESSION_ROUTE_CONFIG " + irisSessionRoute);

            iris26983RetireDirectPreview();
            final CameraDevice directDevice=mCameraDevice;
            final long directGeneration=mIris26548CameraHealthGeneration;
            final CaptureRequest.Builder directBuilder=mPreviewRequestBuilder;
            final Iris26983DirectPreviewView directView=iris26983DirectView();
            final GLPreview directGl=mTextureView;
            final Iris26983DirectPreviewPlan[] directPlan={null};
            CameraCaptureSession.StateCallback stateCallback =
                    new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(@NonNull CameraCaptureSession cameraCaptureSession) {
                    Log.d(TAG, "CameraCaptureSession onConfigured():" + cameraCaptureSession);
                    // The camera is already closed
                    if (null == mCameraDevice || mCameraDevice!=directDevice || directGeneration!=mIris26548CameraHealthGeneration || directBuilder!=mPreviewRequestBuilder) {
                        cameraCaptureSession.close();return;
                    }
                    // When the session is ready, we start displaying the preview.
                    mCaptureSession = cameraCaptureSession;
                    /* IRIS_26534_SESSION_STATE_RECOVERY_OWNER
                     * A freshly configured live preview session is authoritative proof that the
                     * controller is no longer CLOSED. This prevents a failed Night transition from
                     * leaving Motion capture functional while the shutter/UI state remains stale.
                     */
                    mState = STATE_PREVIEW;
                    mIris26548SessionConfigured = true;
                    Log.i(TAG, "IRIS_26534_SESSION_STATE_RECOVERY state=STATE_PREVIEW sessionConfigured=true");
                    Log.i(TAG, "IRIS_26548_PREVIEW_SESSION_ON_CONFIGURED generation="
                            + mIris26548CameraHealthGeneration);
                    Log.i(TAG, "IRIS_26553_PREVIEW_DIAG_SESSION_CONFIGURED generation="
                            + mIris26548CameraHealthGeneration + " device="
                            + (mCameraDevice == null ? "null" : mCameraDevice.getId())
                            + " route=" + irisSessionRoute + " outputs=" + outputConfigurations.size()
                            + " previewSize=" + mPreviewSize + " bufferSize=" + mBufferSize
                            + " previewSurfaceValid=" + (surface != null && surface.isValid()));
                    mIrisSessionRoutes.put(cameraCaptureSession, irisSessionRoute);
                    final boolean iris27008WasInverted = iris27008PreviewOpticallyInverted();
                    mIrisActiveRoute = irisSessionRoute;
                    if (mTextureView != null && (irisSessionRoute.opticalInverted || iris27008WasInverted)) {
                        mTextureView.setOrientation(iris27008PreviewSensorOrientation() + 90);
                    }
                    Log.i(TAG, "IRIS_26527_SESSION_ROUTE_ACTIVE " + irisSessionRoute);
                    try {
                        // Auto focus should be continuous for camera preview.
                        //mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        // Flash is automatically enabled when necessary.
                        resetPreviewAEMode();
                        Camera2ApiAutoFix.applyPrev(mPreviewRequestBuilder);
                        try {
                            mPreviewRequestBuilder.set(CaptureRequest.STATISTICS_HOT_PIXEL_MAP_MODE, true);
                        } catch (IllegalArgumentException ignored26855) { /* optional HAL feature */ }
                        VendorTagUtils.builderSessionApply(mPreviewRequestBuilder, false, useMaximumResolutionKey, physicalID);
                        //if(isZslMode()){
                            try {
                                mPreviewRequestBuilder.set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON);
                            } catch (Exception e) {
                                Log.d(TAG, "Failed to set LENS_SHADING_MAP_MODE_ON for ZSL mode:" + Log.getStackTraceString(e));
                            }
                        //}
                        // Finally, we start displaying the camera preview.
                        mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                                getSelectedFpsRange());
                        iris26524ApplyZoomToPreviewBuilder();
                        mPreviewInputRequest = mPreviewRequestBuilder.build();
                        if (isBurstSession && isDualSession) {
                            switch (CameraFragment.mSelectedMode) {
                                case NIGHT:
                                case PHOTO:
                                case MOTION:
                                    mCaptureSession.captureBurst(captures, CaptureCallback, mBackgroundHandler);
                                    break;
                                case UNLIMITED:
                                case RAWVIDEO:
                                    mCaptureSession.setRepeatingBurst(captures, CaptureCallback, mBackgroundHandler);
                                    break;
                            }
                        } else {
                            //if(mSelectedMode != CameraMode.VIDEO)
                            iris26975CRecordPreviewRequest(mCaptureSession, mPreviewRequestBuilder, mPreviewInputRequest);
                            mCaptureSession.setRepeatingRequest(mPreviewInputRequest,
                                    mCaptureCallback, mBackgroundHandler);
                            mIris26548RepeatingSubmitted = true;
                            if(directPlan[0]!=null && mIris26974PreviewRawTargetAdded){
                                iris26983LivePreview=new Iris26983LivePreview(cameraCaptureSession,directBuilder,directGeneration,directPlan[0],directView,directGl);
                                Log.i(TAG,"IRIS_26983_DIRECT_PRECONFIGURED topology="+directPlan[0].topology+" deviceProofPending=true");
                            }
                            Log.i(TAG, "IRIS_26548_REPEATING_REQUEST_SUBMITTED generation="
                                    + mIris26548CameraHealthGeneration);
                            Log.i(TAG, "IRIS_26553_PREVIEW_DIAG_REPEATING generation="
                                    + mIris26548CameraHealthGeneration + " requestTag="
                                    + mPreviewInputRequest.getTag() + " afMode="
                                    + mPreviewInputRequest.get(CaptureRequest.CONTROL_AF_MODE) + " aeMode="
                                    + mPreviewInputRequest.get(CaptureRequest.CONTROL_AE_MODE) + " fps="
                                    + mPreviewInputRequest.get(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE));
                            unlockFocus();
                            /* IRIS_26679_SESSION_READY_REPLAY_POINT
                             * Session + repeating request now exist. Replay one deferred AF reset and
                             * wake a one-deep shutter intent; both still require their own stronger
                             * readiness checks before they can mutate/capture. */
                            if (mTouchFocus != null) mTouchFocus.onPreviewSessionReady();
                            scheduleMotion26598DeferredShutterReplay("session_configured");
                            scheduleMotion26715IdlePipelinePrewarm();
                            // C ON preview has its own Vulkan cache; never warm A/B or C OFF.
                            if (iris26983COnSelected() && mBackgroundHandler != null) {
                                mBackgroundHandler.postDelayed(() -> {
                                    try {
                                        java.util.function.BooleanSupplier idle = () ->
                                                mCameraDevice == directDevice && mCaptureSession == cameraCaptureSession &&
                                                mIris26548CameraHealthGeneration == directGeneration &&
                                                iris26983COnSelected() && iris26983CanChangeSrOwner() && !CaptureController.isProcessing;
                                        if (idle.getAsBoolean()) com.hinnka.mycamera.processor.GlesIris26983COnLkrBridge
                                                .prewarmAsync(PhotonCamera.getApplicationContextStatic(), idle);
                                    } catch (RuntimeException | LinkageError failure) {
                                        Log.w(TAG, "IRIS_26985_C_VULKAN_PREWARM skipped", failure);
                                    }
                                }, 1400L);
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, Log.getStackTraceString(e));
                    }
                    if (mIsRecordingVideo)
                        activity.runOnUiThread(() -> {
                            // Start recording
                            mMediaRecorder.start();
                        });
                }

                @Override
                public void onConfigureFailed(
                        @NonNull CameraCaptureSession cameraCaptureSession) {
                    mIrisSessionRoutes.remove(cameraCaptureSession);
                    if (mIrisActiveRoute == irisSessionRoute) mIrisActiveRoute = null;
                    if(directPlan[0]!=null&&mCameraDevice==directDevice&&mIris26548CameraHealthGeneration==directGeneration&&mPreviewRequestBuilder==directBuilder){
                        directPlan[0]=null;
                        try{Log.w(TAG,"IRIS_26983_DIRECT_CONFIGURE_REJECTED fallback=original");
                            directDevice.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,outputConfigurations,processExecutor,this));return;
                        }catch(CameraAccessException|RuntimeException e){Log.e(TAG,Log.getStackTraceString(e));}
                    }
                    showToast(activity.getString(R.string.session_on_configure_failed));
                    Log.d(TAG, "CameraCaptureSession onConfigureFailed()");
                }

                @Override
                public void onClosed(@NonNull CameraCaptureSession cameraCaptureSession) {
                    mIrisSessionRoutes.remove(cameraCaptureSession);
                    Iris26983LivePreview p=iris26983LivePreview;
                    if(p!=null&&p.session==cameraCaptureSession)iris26983RetireDirectPreview();
                    if (mCaptureSession == cameraCaptureSession) mCaptureSession = null;
                    if (mIrisActiveRoute == irisSessionRoute) mIrisActiveRoute = null;
                    super.onClosed(cameraCaptureSession);
                }
            };
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                SessionConfiguration configuration = new SessionConfiguration(
                        SessionConfiguration.SESSION_REGULAR,
                        outputConfigurations,
                        processExecutor,
                        stateCallback
                );
                if(!isBurstSession&&!isDualSession&&iris26983PhotoSrOwner()&&PreferenceKeys.isIrisSuperResOn()&&
                        !iris26555PreviewOnlyRecoveryActive()&&mIris26974PreviewRawTargetAdded&&directView!=null&&mImageReaderRaw!=null){
                    int w=mBufferSize.getHeight(),h=mBufferSize.getWidth();
                    Surface output=directView.configuredOutput(w,h);
                    directPlan[0]=Iris26983DirectPreviewPlan.query(directDevice,outputConfigurations,surface,output,mImageReaderRaw.getSurface(),
                            irisSessionRoute.physicalOutputId,w,h,w,h,true,processExecutor,stateCallback);
                }
                if(directPlan[0]!=null){
                    try{mCameraDevice.createCaptureSession(directPlan[0].configuration);}
                    catch(CameraAccessException|RuntimeException rejected){directPlan[0]=null;Log.w(TAG,"IRIS_26983_DIRECT_SESSION_REJECTED fallback=original",rejected);mCameraDevice.createCaptureSession(configuration);}
                }else{mCameraDevice.createCaptureSession(configuration);}
            } else {
                mCameraDevice.createCaptureSession(surfaces, stateCallback, mBackgroundHandler);
            }
        } catch (Exception e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    private Surface iris26555StillCaptureSurfaceOrNull() {
        if (isDualSession && mTargetFormat == mPreviewTargetFormat) {
            return mImageReaderPreview == null ? null : mImageReaderPreview.getSurface();
        }
        return mImageReaderRaw == null ? null : mImageReaderRaw.getSurface();
    }

    @NotNull
    private List<Surface> configureSurfaces(boolean isBurstSession) {
        List<Surface> surfaces;
        if (iris26555PreviewOnlyRecoveryActive() && !mIsRecordingVideo) {
            // The observed failure class already configured and accepted repeating with the normal
            // preview+RAW topology but delivered zero results/preview/RAW. The recovery must be
            // materially different: bootstrap Camera2 with the TextureView Surface only.
            surfaces = Collections.singletonList(surface);
        } else if (isDualSession) {
            surfaces = Arrays.asList(surface, mImageReaderPreview.getSurface());
            if (isBurstSession && mImageReaderRaw != null) {
                surfaces = Arrays.asList(mImageReaderPreview.getSurface(), mImageReaderRaw.getSurface());
            }
            if (mTargetFormat == mPreviewTargetFormat) {
                surfaces = Arrays.asList(surface, mImageReaderPreview.getSurface());
            }
        } else if (mImageReaderRaw == null) {
            // Capability-safe preview-only topology. No fake RAW/YUV substitution.
            surfaces = PhotonCamera.getSettings().previewFormat == 0
                    ? Collections.singletonList(surface)
                    : Arrays.asList(surface, mImageReaderPreview.getSurface());
        } else {
            if (Build.BRAND.equalsIgnoreCase("samsung")) {
                surfaces = Arrays.asList(surface, mImageReaderRaw.getSurface());
            } else {
                surfaces = Arrays.asList(surface, mImageReaderPreview.getSurface(), mImageReaderRaw.getSurface());
            }
            if (PhotonCamera.getSettings().previewFormat == 0) {
                surfaces = Arrays.asList(surface, mImageReaderRaw.getSurface());
            }
        }
        Log.i(TAG, "IRIS_26555_SESSION_TOPOLOGY generation=" + mIris26548CameraHealthGeneration
                + " recoveryStage=" + mIris26555PreviewRecoveryStage
                + " rawAvailable=" + mIris26555RawStreamAvailable
                + " outputs=" + surfaces.size());
        if (mIsRecordingVideo) {
            setUpMediaRecorder();
            surfaces = Arrays.asList(surface, mMediaRecorder.getSurface());
            mPreviewRequestBuilder.addTarget(mMediaRecorder.getSurface());
        }
        return surfaces;
    }

    private void setCaptureRequestBuilder() throws CameraAccessException {
        mPreviewRequestBuilder = null;
        if (mIsRecordingVideo) {
            mPreviewRequestBuilder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
        } else {
            mPreviewRequestBuilder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
        }

        mIris26975CProvenMeterRequest = null;
        mIris26975CLatestMeterResult = null;
        mIris26996CConfirmedMeter = null;
        mIris26975CFactoryPreviewAntibanding = mPreviewRequestBuilder.get(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE);
        // A new factory request is not the builder whose C-only HAL settings
        // were saved before camera/session reconfiguration.
        mIris26975CPreviewHalOffActive = false;
        mIris26975CPreviewOriginalNr = null;
        mIris26975CPreviewOriginalEdge = null;
        mPreviewRequestBuilder.addTarget(surface);
        mIris26974PreviewTargetOwner = mPreviewRequestBuilder;
        mIris26974PreviewRawTargetAdded = false;
        /* IRIS_26871_B_PREVIEW_HAL_ANTIBANDING
         * Set on the initial B-only preview + ZSL RAW request, not from per-frame
         * flicker feedback. HAL remains the sole shutter/ISO owner; no manual
         * flicker shutter, pixel correction or second exposure authority. */
        if (!mIsRecordingVideo && isZslMode() && iris26983MatchedNormalPolicySelected()
                && mCameraCharacteristics != null) {
            int[] modes = mCameraCharacteristics.get(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES);
            boolean supported = false;
            if (modes != null) for (int mode : modes) {
                if (mode == CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO) {
                    supported = true;
                    break;
                }
            }
            if (supported) {
                mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                        CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO);
                Log.i(TAG, "IRIS_26871_B_HAL_ANTIBANDING mode=AUTO"
                        + " previewAndZslSameRepeating=true manualShutter=false");
            }
        }
        synchronized (mZslBufferLock) {
            while (!mZslRingBuffer.isEmpty()) {
                Image img = mZslRingBuffer.pollFirst();
                if (img != null) img.close();
            }
        }
        // Drain any frames still queued in the RAW ImageReader to prevent them leaking
        // into the next non-ZSL capture's IMAGE_BUFFER
        if (mImageReaderRaw != null) {
            Image stale;
            try {
                while ((stale = mImageReaderRaw.acquireNextImage()) != null) stale.close();
            } catch (Exception ignored) {}
        }
        if (isZslMode() && mImageReaderRaw != null && mIris26555RawStreamAvailable
                && !iris26555PreviewOnlyRecoveryActive()) {
            mPreviewRequestBuilder.addTarget(mImageReaderRaw.getSurface());
            mIris26974PreviewRawTargetAdded = true;
        } else if (isZslMode() && iris26555PreviewOnlyRecoveryActive()) {
            Log.i(TAG, "IRIS_26555_ZSL_RAW_TARGET_SKIPPED recoveryStage="
                    + mIris26555PreviewRecoveryStage + " previewOnly=true");
        } else if (isZslMode() && !mIris26555RawStreamAvailable) {
            Log.w(TAG, "IRIS_26555_ZSL_RAW_TARGET_SKIPPED rawAvailable=false previewContinues=true");
        }
        iris26975CApplyPreviewHalOff();
        mPreviewMeteringAF = mPreviewRequestBuilder.get(CONTROL_AF_REGIONS);
        mPreviewAFMode = PreferenceKeys.getAfMode();
        if (mIsRecordingVideo) {
            mPreviewRequestBuilder.set(CONTROL_AF_MODE, CONTROL_AF_MODE_CONTINUOUS_VIDEO);
            mPreviewAFMode = CONTROL_AF_MODE_CONTINUOUS_VIDEO;
            if (PreferenceKeys.isEisPhotoOn()) {
                mPreviewRequestBuilder.set(CONTROL_VIDEO_STABILIZATION_MODE, CONTROL_VIDEO_STABILIZATION_MODE_ON);
            }
        }
        mPreviewMeteringAE = mPreviewRequestBuilder.get(CONTROL_AE_REGIONS);
        mPreviewAEMode = mPreviewRequestBuilder.get(CONTROL_AE_MODE);
    }

    private void showToast(String msg) {
        if (activity != null) {
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show());
        }
    }

    /* IRIS_26679_SHUTTER_TERMINAL_REJECTION
     * onTimerFinished() disables the shutter before entering this controller. Any path that
     * terminates before onCaptureStillPictureStarted() must therefore release the UI explicitly.
     * Deferred paths do not call this until their bounded retry becomes terminal. */
    private void iris26679RejectShutter(String reason, String userMessage) {
        Log.w(TAG, "IRIS_26679_SHUTTER_REJECTED reason=" + reason
                + " generation=" + mIris26548CameraHealthGeneration
                + " session=" + (mCaptureSession != null)
                + " builder=" + (mPreviewRequestBuilder != null)
                + " repeating=" + mIris26548RepeatingSubmitted
                + " firstResult=" + mIris26548FirstCaptureResult);
        if (userMessage != null && !userMessage.isEmpty()) showToast(userMessage);
        try {
            cameraEventsListener.onCaptureStillPictureRejected(reason);
        } catch (Exception uiError) {
            Log.e(TAG, "IRIS_26679_SHUTTER_REJECT_UI_FAILURE " + Log.getStackTraceString(uiError));
        }
    }

    private boolean iris26679MotionSessionReadyForShutter() {
        return mCameraDevice != null && mCaptureSession != null && mPreviewRequestBuilder != null
                && mBackgroundHandler != null && mIris26548SessionConfigured
                && mIris26548RepeatingSubmitted && mIris26548FirstCaptureResult;
    }

    /**
     * Initiate a still image capture.
     */
    public void takePicture() {
        final CameraMode iris26555Mode = getAuthoritativeCameraMode();
        if (iris26555Mode == CameraMode.SPEKTRA) {
            if (!spektraModeController.isShutterReady()) {
                Log.e(TAG, "IRIS_26687_SPEKTRA_SHUTTER_FAIL_CLOSED status="
                        + spektraModeController.debugStatus());
                iris26679RejectShutter("SPEKTRA_NOT_SHUTTER_READY",
                        "Spektra camera is still preparing");
                return;
            }
            Log.i(TAG, "IRIS_26687_SPEKTRA_SHUTTER_DELEGATE status=" + spektraModeController.debugStatus());
            if (!spektraModeController.takePicture()) {
                iris26679RejectShutter("SPEKTRA_CAPTURE_RACE_REJECTED",
                        "Spektra camera is still preparing");
            }
            return;
        }
        if (spektraModeController.isActive()) {
            Log.e(TAG, "IRIS_26683_MODE_OWNER_DIVERGENCE mode=" + iris26555Mode
                    + " spektraStatus=" + spektraModeController.debugStatus());
            iris26679RejectShutter("MODE_OWNER_DIVERGENCE",
                    "Camera mode is changing; try again");
            return;
        }
        if (!mIris26555RawStreamAvailable
                && (iris26555Mode == CameraMode.MOTION || iris26555Mode == CameraMode.NIGHT)) {
            Log.w(TAG, "IRIS_26555_RAW_MODE_UNAVAILABLE mode=" + iris26555Mode
                    + " previewAlive=true fakeYuvFallback=false");
            iris26679RejectShutter("RAW_MODE_UNAVAILABLE",
                    "RAW capture is not supported by this camera");
            return;
        }

        /* IRIS_26974_C_TRUE_INDEPENDENT_MOTION_SHUTTER_ENTRY
         * C captures fresh post-press RAW_SENSOR frames. It must not require
         * A/B's pre-shutter ZSL ring nor enter its deferred-shutter replay.
         * This is also the explicit busy rejection for the second C press.
         */
        if (iris26555Mode == CameraMode.MOTION && !PreferenceKeys.isIrisSuperResOn() &&
                "C".equals(com.particlesdevs.photoncamera.settings.Iris26856ABSettings
                    .read(PhotonCamera.getApplicationContextStatic(), physicalID,
                        com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID()).id)) {
            if (mIris26972CShutterSession != null) {
                iris26679RejectShutter("IRIS_26974_C_INDEPENDENT_BUSY",
                        "Experiment C is still capturing or processing");
                return;
            }
            iris26972CStartIndependentCamera2(false);
            return;
        }

        /* IRIS_26679_SCENE_INDEPENDENT_SHUTTER_ADMISSION
         * Lighting/content never decides whether the UI can become stranded. Motion shutter
         * intent is held one-deep while the same camera/mode regains a configured repeating
         * session and RAW ring; terminal timeout/camera-change releases the UI explicitly. */
        if (iris26555Mode == CameraMode.MOTION) {
            if (!iris26679MotionSessionReadyForShutter()) {
                latchMotion26598DeferredShutter("CAMERA_SESSION_REBUILD");
                scheduleMotion26598DeferredShutterReplay("camera_session_rebuild");
                Log.w(TAG, "IRIS_26679_MOTION_SHUTTER_DEFERRED sessionReady=false"
                        + " generation=" + mIris26548CameraHealthGeneration);
                return;
            }
            if (mIris26555RawStreamAvailable && !iris26997COnCanTopUpWithoutRing()
                    && (iris26555PreviewOnlyRecoveryActive() || !iris26555MotionZslReady())) {
                latchMotion26598DeferredShutter("RAW_BUFFER_PREPARING");
                scheduleMotion26598DeferredShutterReplay("raw_buffer_preparing");
                Log.w(TAG, "IRIS_26679_MOTION_SHUTTER_DEFERRED rawReady=false recoveryStage="
                        + mIris26555PreviewRecoveryStage + " firstZslRaw=" + mIris26548FirstZslRaw
                        + " zslBuffered=" + iris26548MotionZslHasFrames());
                return;
            }
        }

        /* IRIS_26547_NIGHT_REENTRY_GUARD
         * UI state is not a sufficient serialization primitive. Reject a second Night shutter at
         * the controller boundary while the prior Night capture/reconstruction still owns RAW/GL.
         */
        if (iris26555Mode == CameraMode.NIGHT && isProcessing) {
            Log.w(TAG, "IRIS_26547_NIGHT_REENTRY_REJECTED processing=true");
            iris26679RejectShutter("NIGHT_REENTRY_PROCESSING", null);
            return;
        }
        if (mPreviewRequestBuilder == null || mCaptureSession == null) {
            Log.w(TAG, "takePicture(): camera not ready, rejecting shutter press safely");
            iris26679RejectShutter("PREVIEW_SESSION_UNAVAILABLE", "Camera is still preparing");
            return;
        }
        if (isZslMode()) {
            captureStillPicture();
            return;
        }
        if (mCameraAfModes.length > 1) {
            if (!lockFocus()) {
                iris26679RejectShutter("AF_LOCK_SESSION_UNAVAILABLE", "Camera is still preparing");
            }
        } else {
            final CameraCaptureSession session = mCaptureSession;
            final CaptureRequest.Builder builder = mPreviewRequestBuilder;
            final Handler handler = mBackgroundHandler;
            if (session == null || builder == null || handler == null) {
                mState = STATE_PREVIEW;
                iris26679RejectShutter("NON_ZSL_SESSION_UNAVAILABLE", "Camera is still preparing");
                return;
            }
            try {
                mState = STATE_WAITING_NON_PRECAPTURE;
                session.setRepeatingRequest(builder.build(), mCaptureCallback, handler);
            } catch (CameraAccessException e) {
                Log.e(TAG, "Failed to start camera preview because it couldn't access camera", e);
                mState = STATE_PREVIEW;
                iris26679RejectShutter("NON_ZSL_CAMERA_ACCESS", "Camera is temporarily unavailable");
            } catch (IllegalStateException | IllegalArgumentException e) {
                Log.e(TAG, "Failed to start camera preview.", e);
                mState = STATE_PREVIEW;
                iris26679RejectShutter("NON_ZSL_SESSION_CLOSED", "Camera is temporarily unavailable");
            }
        }
    }

    /**
     * Unlock the focus. This method should be called when still image capture sequence is
     * finished.
     */
    public void unlockFocus() {
        try {
            /* IRIS_26523_PRESERVE_USER_AF_LOCK_ACROSS_CAPTURE */
            if (mTouchFocus != null && mTouchFocus.isFocusLocked()) {
                mState = STATE_PREVIEW;
                mTouchFocus.resumeLockedFocusAfterCapture();
                Log.d(TAG, "26523 unlockFocus preserved user long-press AF lock");
                return;
            }
            /* IRIS_26484_UNLOCK_FOCUS_NULL_BUILDER_GUARD */
            if (mPreviewRequestBuilder == null || mCaptureSession == null) {
                Log.w(TAG, "26484 unlockFocus skipped: builder/session unavailable");
                mState = STATE_PREVIEW;
                return;
            }
            // Reset the auto-focus trigger
            //mCaptureSession.stopRepeating();
            //mCaptureSession.abortCaptures();
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
                    CameraMetadata.CONTROL_AF_TRIGGER_CANCEL);
            rebuildPreviewBuilderOneShot();
            //mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
            //        CameraMetadata.CONTROL_AF_TRIGGER_START);
            //rebuildPreviewBuilderOneShot();
            reset3Aparams();
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
                    CameraMetadata.CONTROL_AF_TRIGGER_START);
            rebuildPreviewBuilderOneShot();
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
                    CameraMetadata.CONTROL_AF_TRIGGER_CANCEL);
            rebuildPreviewBuilderOneShot();
            paramController.setupPreview();
            /*mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
                    CameraMetadata.CONTROL_AF_TRIGGER_CANCEL);
            mCaptureSession.capture(mPreviewRequestBuilder.build(), mCaptureCallback,
                    mBackgroundHandler);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,
                    CameraMetadata.CONTROL_AF_TRIGGER_START);
            mCaptureSession.capture(mPreviewRequestBuilder.build(), mCaptureCallback,
                    mBackgroundHandler);*/
            // After this, the camera will go back to the normal state of preview.
            mState = STATE_PREVIEW;
            rebuildPreviewBuilder();
            //mCaptureSession.setRepeatingRequest(mPreviewRequest, mCaptureCallback,
            //        mBackgroundHandler);
        }catch(Exception e){
            Log.d(TAG, "unlockFocus:"+e);
        }
    }
    public CaptureRequest.Builder getDebugCaptureRequestBuilder(){
        final CaptureRequest.Builder captureBuilder;
        try {
            captureBuilder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            if (mTargetFormat != mPreviewTargetFormat)
                captureBuilder.addTarget(mImageReaderRaw.getSurface());
            else
                captureBuilder.addTarget(mImageReaderPreview.getSurface());
            return captureBuilder;
        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
        return null;
    }
    private void debugCapture(CaptureRequest.Builder builder){
        try {
            if (null == mCameraDevice) {
                return;
            }
            Camera2ApiAutoFix.applyEnergySaving();
            captures = new ArrayList<>();

            int frameCount = 1;
            cameraEventsListener.onFrameCountSet(frameCount);

            captures.add(builder.build());


            Log.d(TAG, "FrameCount:" + frameCount);

            Log.d(TAG, "CaptureStarted!");

            final long[] baseFrameNumber = {0};
            final int[] maxFrameCount = {frameCount};

            cameraEventsListener.onCaptureStillPictureStarted("CaptureStarted!");
            mMeasuredFrameCnt = 0;
            mImageSaver.implementation = new DebugSender(cameraEventsListener);

            cameraEventsListener.onBurstPrepared(null);
            this.CaptureCallback = new CameraCaptureSession.CaptureCallback() {

                @Override
                public void onCaptureStarted(@NonNull CameraCaptureSession session,
                                             @NonNull CaptureRequest request,
                                             long timestamp,
                                             long frameNumber) {

                    if (baseFrameNumber[0] == 0) {
                        baseFrameNumber[0] = frameNumber - 1L;
                        Log.v("BurstCounter", "CaptureStarted with FirstFrameNumber:" + frameNumber);
                    } else {
                        Log.v("BurstCounter", "CaptureStarted:" + frameNumber);
                    }
                    cameraEventsListener.onFrameCaptureStarted(null);
                }

                @Override
                public void onCaptureProgressed(@NonNull CameraCaptureSession session, @NonNull CaptureRequest request,
                                                @NonNull CaptureResult partialResult) {
                    //mCaptureResult = partialResult;
                }

                @Override
                public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                               @NonNull CaptureRequest request,
                                               @NonNull TotalCaptureResult result) {

                    int frameCount = (int) (result.getFrameNumber() - baseFrameNumber[0]);
                    Log.v("BurstCounter", "CaptureCompleted! FrameCount:" + frameCount);
                    long frametime = 100;
                    Object time = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    if(time != null) frametime = (long)time;
                    cameraEventsListener.onFrameCaptureCompleted(
                            new TimerFrameCountViewModel.FrameCntTime(frameCount, maxFrameCount[0], frametime));
                    mCaptureResult = result;
                }

                @Override
                public void onCaptureSequenceCompleted(@NonNull CameraCaptureSession session,
                                                       int sequenceId,
                                                       long lastFrameNumber) {

                    int finalFrameCount = (int) (lastFrameNumber - baseFrameNumber[0]);
                    Log.v("BurstCounter", "CaptureSequenceCompleted! FrameCount:" + finalFrameCount);
                    Log.v("BurstCounter", "CaptureSequenceCompleted! LastFrameNumber:" + lastFrameNumber);
                    Log.d(TAG, "SequenceCompleted");
                    mBackgroundHandler.postDelayed(() -> {
                        while(mImageSaver.implementation.IMAGE_BUFFER.size() > PhotonCamera.getSettings().frameCount/2) {
                            try {
                                Thread.sleep(1);
                            } catch (InterruptedException ignored) {}
                        }
                        cameraEventsListener.onCaptureSequenceCompleted(null);
                    }, 100);
                    mMeasuredFrameCnt = finalFrameCount;
                    burst = false;
                    //Surface texture related
                    activity.runOnUiThread(() -> UpdateCameraCharacteristics(physicalID));
                    if (!isDualSession)
                        unlockFocus();
                    else
                        createCameraPreviewSession(false);
                    taskResults.removeIf(Future::isDone); //remove already completed results
                    Future<?> result = processExecutor.submit(() -> mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, mCaptureRequest, new ArrayList<>(BurstShakiness), cameraRotation, mExposures));
                    taskResults.add(result);
                }
            };
            burst = true;
            Camera2ApiAutoFix.ApplyBurst();
            if (isDualSession)
                createCameraPreviewSession(true);
            else {
                mCaptureSession.captureBurst(captures, CaptureCallback, mBackgroundHandler);
            }

        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    public void runDebug(CaptureRequest.Builder builder){
        activity.runOnUiThread(() -> debugCapture(builder));
    }

    private boolean isZslMode() {
        return PhotonCamera.getSettings().selectedMode == CameraMode.MOTION
                && !isDualSession;
    }

    /* IRIS_26725_GOOGLE_PIXEL_RAW_CPU_COMPATIBILITY
     * Pixel 8/9 logs prove Camera2 metadata/RAW delivery succeeds while CPU plane access can throw.
     * Keep successful 26724 behavior byte-for-byte on non-Google devices and request/validate a
     * CPU-readable RAW carrier only for Google Motion. No RAW values or downstream IQ ownership change.
     */
    private boolean isMotion26725GooglePixelCompatibilityRoute() {
        return isZslMode()
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && "google".equalsIgnoreCase(Build.BRAND)
                && "google".equalsIgnoreCase(Build.MANUFACTURER);
    }

    private boolean motion26725ValidateGoogleRawImageForCpuCopy(
            Image image, @NonNull String role) {
        if (!isMotion26725GooglePixelCompatibilityRoute()) return true;
        try {
            if (image == null) throw new IllegalStateException("null_image");
            Image.Plane[] planes = image.getPlanes();
            if (planes == null || planes.length < 1 || planes[0] == null)
                throw new IllegalStateException("missing_plane0");
            Image.Plane plane = planes[0];
            java.nio.ByteBuffer buffer = plane.getBuffer();
            if (buffer == null) throw new IllegalStateException("null_plane_buffer");
            int rowStride = plane.getRowStride();
            int pixelStride = plane.getPixelStride();
            int width = image.getWidth();
            int height = image.getHeight();
            int capacity = buffer.capacity();
            if (width <= 0 || height <= 0 || rowStride <= 0 || capacity <= 0)
                throw new IllegalStateException("invalid_plane_geometry");
            if (!buffer.isDirect()) throw new IllegalStateException("non_direct_plane_buffer");
            long minRowBytes;
            if (image.getFormat() == ImageFormat.RAW10) {
                minRowBytes = ((long) width * 10L + 7L) / 8L;
            } else if (image.getFormat() == ImageFormat.RAW12) {
                minRowBytes = ((long) width * 12L + 7L) / 8L;
            } else {
                if (pixelStride <= 0) throw new IllegalStateException("invalid_pixel_stride");
                minRowBytes = (long) width * (long) pixelStride;
            }
            long minSpan = (long) (height - 1) * (long) rowStride + minRowBytes;
            if (minRowBytes <= 0L || minRowBytes > rowStride || minSpan > capacity)
                throw new IllegalStateException("plane_capacity_too_small");
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "IRIS_26725_GOOGLE_RAW_CPU_PLANE_REJECTED"
                    + " role=" + role
                    + " format=" + (image == null ? -1 : image.getFormat())
                    + " width=" + (image == null ? -1 : image.getWidth())
                    + " height=" + (image == null ? -1 : image.getHeight())
                    + " reason=" + t.getClass().getSimpleName()
                    + " processCrashPrevented=true", t);
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26725_GOOGLE_RAW_CPU_PLANE_REJECTED",
                    "role=" + role + " reason=" + t.getClass().getSimpleName()
                            + " processCrashPrevented=true");
            return false;
        }
    }

    /* IRIS_26481_EXACT_TIMESTAMP_METADATA_OWNERSHIP
     * RAW Image SENSOR_TIMESTAMP is frame identity. Never borrow Camera2
     * metadata from an adjacent ~33 ms frame: that makes exposure/noise/role
     * metadata belong to the wrong physical observation.
     */
    private TotalCaptureResult findNearestZslResult(long timestamp) {
        synchronized (mZslBufferLock) {
            TotalCaptureResult exact = mZslResultMap.get(timestamp);
            if (exact == null) {
                Log.w(TAG, "IRIS_26481_EXACT_TIMESTAMP_MISS"
                        + " rawTimestamp=" + timestamp
                        + " neighborFallback=false");
            }
            return exact;
        }
    }

    /*
     * IRIS_26478_GOOGLE_STYLE_HIGHLIGHT_SAFE_EQUAL_EXPOSURE_BURST
     * Shutter-time only; the continuous preview RAW-AE loop stays dormant.
     */

    private ImageFrame copyMotion26505LongFrame(
            Image img, TotalCaptureResult result) {
        if (img == null) return null;
        if (!motion26725ValidateGoogleRawImageForCpuCopy(img, "SHADOW_LONG")) return null;
        int rowStride = img.getPlanes()[0].getRowStride();
        int pixelStride = img.getPlanes()[0].getPixelStride();
        int width = (img.getFormat() == ImageFormat.RAW10)
                ? img.getWidth()
                : (pixelStride > 0 ? rowStride / pixelStride : img.getWidth());
        int height = img.getHeight();
        int bufCapacity = img.getPlanes()[0].getBuffer().capacity();
        int offset = 0;
        if (PhotonCamera.getSettings().aspect169 && width > height) {
            height = width * 9 / 16;
            int offsetH = (img.getHeight() - height) / 2;
            offsetH -= offsetH % 2;
            offset = rowStride * offsetH;
            bufCapacity = rowStride * height;
        }
        Allocator.binning = PhotonCamera.getSettings().binning;
        ImageFrame frame = new ImageFrame(
                img.getPlanes()[0].getBuffer(), img.getFormat(),
                width, rowStride, offset, bufCapacity);
        frame.timestamp = img.getTimestamp();
        frame.width = PhotonCamera.getSettings().binning ? width / 2 : width;
        frame.height = PhotonCamera.getSettings().binning ? height / 2 : height;
        frame.setMotionV2PlaneLayout(
                img.getFormat(), img.getWidth(), height, rowStride, pixelStride,
                PhotonCamera.getSettings().binning);
        populateMotion26480FrameMetadata(frame, result, false);
        frame.motionV2ShortHighlightFrame = false;
        frame.motionV2FrameRole = ImageFrame.MotionV2FrameRole.SHADOW_LONG;
        return frame;
    }

    private boolean tryDeliverMotion26505StagedLongRaw(
            Motion26505LongTicket ticket, TotalCaptureResult exactResult) {
        if (ticket == null || ticket.retired || ticket.failed || ticket.slot == null || ticket.slot.isSealed()
                || ticket.slot.hasFrame() || ticket.resultTimestampNs <= 0L) {
            if (ticket != null && ticket.slot != null && ticket.slot.isSealed()) {
                ticket.closeStaged();
            }
            return false;
        }
        ImageFrame staged = ticket.takeStaged(ticket.resultTimestampNs);
        if (staged == null) {
            Log.d(TAG, "IRIS_26505_LONG_STAGED_EXACT_MISS"
                    + " resultTimestamp=" + ticket.resultTimestampNs
                    + " staged=" + ticket.stagedCount()
                    + " nearestFallback=false");
            return false;
        }
        populateMotion26480FrameMetadata(staged, exactResult, false);
        staged.motionV2ShortHighlightFrame = false;
        staged.motionV2FrameRole = ImageFrame.MotionV2FrameRole.SHADOW_LONG;
        staged.motionV2ActualExposureNs = ticket.actualExposureNs;
        staged.motionV2ActualIso = ticket.actualIso;
        staged.motionV2ExposureEnergy = ticket.actualEnergy;
        boolean accepted = ticket.slot.offer(staged);
        ticket.closeStaged();
        if (accepted) {
            clearMotion26505LongTicket(ticket, "staged_exact_delivery");
        }
        Log.i(TAG, "IRIS_26505_LONG_STAGED_DELIVERY"
                + " accepted=" + accepted
                + " timestamp=" + ticket.resultTimestampNs
                + " exactTimestampEquality=true exactMetadata=true"
                + " commonSabreAdmission=SHADOW_LONG_DOWNSTREAM");
        return accepted;
    }

    private boolean stageMotion26505LongRawCandidate(
            Motion26505LongTicket ticket, Image img) {
        if (ticket == null || img == null || !ticket.requested || ticket.retired || ticket.failed
                || ticket.slot == null || ticket.slot.isSealed()
                || ticket.slot.hasFrame()) return false;
        long ts = img.getTimestamp();
        long identityTimestamp = ticket.expectedTimestampNs();
        /* IRIS_26505_LONG_STAGE_REQUIRES_CAPTURE_STARTED_IDENTITY
         * Do not even copy an unrelated normal/Short RAW while the Long request is
         * waiting for onCaptureStarted. A Long candidate exists only after Camera2
         * has published its exact sensor timestamp and this Image equals it.
         */
        if (identityTimestamp <= 0L || ts != identityTimestamp) return false;
        if (ticket.completed && ticket.resultTimestampNs <= 0L) return false;

        TotalCaptureResult exact;
        synchronized (mZslBufferLock) { exact = mZslResultMap.get(ts); }
        ImageFrame copy;
        try {
            copy = copyMotion26505LongFrame(img, exact);
        } catch (Throwable t) {
            Log.w(TAG, "IRIS_26505_LONG_STAGE_COPY_SKIPPED timestamp=" + ts
                    + " reason=" + t.getClass().getSimpleName());
            return false;
        }
        if (copy == null) return false;

        if (ticket.resultTimestampNs > 0L
                && copy.timestamp == ticket.resultTimestampNs
                && exact != null) {
            populateMotion26480FrameMetadata(copy, exact, false);
            copy.motionV2ShortHighlightFrame = false;
            copy.motionV2FrameRole = ImageFrame.MotionV2FrameRole.SHADOW_LONG;
            copy.motionV2ActualExposureNs = ticket.actualExposureNs;
            copy.motionV2ActualIso = ticket.actualIso;
            copy.motionV2ExposureEnergy = ticket.actualEnergy;
            boolean accepted = ticket.slot.offer(copy);
            ticket.closeStaged();
            if (accepted) clearMotion26505LongTicket(ticket, "raw_callback_direct_delivery");
            Log.i(TAG, "IRIS_26505_LONG_RAW_CALLBACK_DIRECT_DELIVERY"
                    + " accepted=" + accepted
                    + " timestamp=" + ts
                    + " exactTimestampEquality=true exactResultAlreadyKnown=true"
                    + " commonSabreAdmission=SHADOW_LONG_DOWNSTREAM");
            return true;
        }

        ticket.stage(copy);
        Log.d(TAG, "IRIS_26505_LONG_RAW_STAGED timestamp=" + ts
                + " staged=" + ticket.stagedCount()
                + " expectedTimestamp=" + ticket.expectedTimestampNs()
                + " awaitingExactResultTimestamp=" + (ticket.resultTimestampNs <= 0L)
                + " imageReaderObjectRetained=false");
        return true;
    }

    /* IRIS_26658_GOOGLE_HDR_BRACKET_LONG_CAPTURE
     * Keep the existing ZSL group as the highlight-safe reference and request one
     * separate longer RAW for shadow/SNR evidence. 26710 solves the LONG target from
     * the untouched HAL scene baseline, spending the bracket on real integration time
     * first up to ~1/15 s, then ISO only for residual EV. Actual CaptureResult metadata
     * decides admission; LONG remains isolated in ShadowAuxSlot.
     */
    private boolean applyMotion26505ExplicitLongCaptureIfUseful(
            @NonNull Motion26505LongTicket ticket,
            @NonNull TotalCaptureResult normalReferenceResult) {
        if (ticket == null || ticket.slot == null || !isZslMode()
                || mCaptureSession == null || mCameraDevice == null
                || mImageReaderRaw == null || mCameraCharacteristics == null
                || normalReferenceResult == null || mMotion26380RawSampleCount < 64) {
            return false;
        }
        Long baseExpObj = normalReferenceResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer baseIsoObj = normalReferenceResult.get(CaptureResult.SENSOR_SENSITIVITY);
        Long previewTs = normalReferenceResult.get(CaptureResult.SENSOR_TIMESTAMP);
        if (baseExpObj == null || baseExpObj <= 0L || baseIsoObj == null || baseIsoObj <= 0
                || previewTs == null) return false;
        long rawAgeNs = mMotion26380RawSignalTimestampNs <= 0L
                ? Long.MAX_VALUE : Math.abs(previewTs - mMotion26380RawSignalTimestampNs);
        if (rawAgeNs > 180_000_000L) return false;

        boolean manual = false;
        int[] caps = mCameraCharacteristics.get(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (caps != null) for (int c : caps) {
            if (c == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) {
                manual = true; break;
            }
        }
        if (!manual) return false;

        final long baseExp = baseExpObj;
        final int baseIso = baseIsoObj;
        ticket.baselineEnergy = ExposureIndex.time2sec(baseExp) * baseIso;
        if (!(ticket.baselineEnergy > 0.0)) return false;

        android.util.Range<Long> er = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        android.util.Range<Integer> sr = mCameraCharacteristics.get(
                CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        if (er == null || sr == null) return false;

        /* IRIS_26710_HAL_BASELINED_LONG_EXPOSURE_OWNER
         * LONG is solved from the untouched HAL scene epoch, not from the deliberately darkened
         * NORMAL. This prevents NORMAL highlight protection from dragging the shadow exposure down.
         * Motion opportunity is diagnostic only: user policy explicitly allows LONG motion blur
         * rather than starving static shadows/body radiance. */
        float longFloor = Float.isFinite(mMotion26710HalBaselineFloorFraction)
                ? mMotion26710HalBaselineFloorFraction
                : (Float.isFinite(mMotion26709PublishedFloorFraction)
                    ? mMotion26709PublishedFloorFraction : 0.10f);
        float longShadow = Float.isFinite(mMotion26710HalBaselineShadowFraction)
                ? mMotion26710HalBaselineShadowFraction
                : (Float.isFinite(mMotion26709PublishedShadowFraction)
                    ? mMotion26709PublishedShadowFraction : 0.24f);
        float longMean = Float.isFinite(mMotion26710HalBaselineMeanSignal)
                ? mMotion26710HalBaselineMeanSignal
                : (Float.isFinite(mMotion26709PublishedMeanSignal)
                    ? mMotion26709PublishedMeanSignal : 0.18f);
        float floorNeed = motion26368Clamp01((longFloor - 0.10f) / (0.58f - 0.10f));
        float shadowNeed = motion26368Clamp01((longShadow - 0.24f) / (0.78f - 0.24f));
        float meanNeed = 1.0f - motion26368Clamp01((longMean - 0.035f) / (0.18f - 0.035f));
        float rawNeed = Math.max(floorNeed, 0.72f * shadowNeed) * (0.40f + 0.60f * meanNeed);
        long shutterCeilingNs = iris26381MotionOpportunityCeilingNs(normalReferenceResult);
        float shutterOpportunity = motion26368Clamp01(
                (shutterCeilingNs - baseExp) / (float)Math.max(1L, shutterCeilingNs));
        double halBaselineEnergySecIso = Double.isFinite(mMotion26709HalBaselineEnergy)
                && mMotion26709HalBaselineEnergy > 0.0
                ? mMotion26709HalBaselineEnergy / 1_000_000_000.0 : ticket.baselineEnergy;
        double normalProtectionEv = Math.max(0.0, Math.log(
                Math.max(ticket.baselineEnergy, halBaselineEnergySecIso) / ticket.baselineEnergy)
                / Math.log(2.0));
        double longOverHalEv = MOTION_26710_LONG_MIN_OVER_HAL_EV
                + (MOTION_26710_LONG_MAX_OVER_HAL_EV - MOTION_26710_LONG_MIN_OVER_HAL_EV)
                    * rawNeed;
        /* IRIS_26712_LONG_STAYS_ABOVE_SIGNED_NORMAL
         * If the one-shot NORMAL was brightened above HAL, LONG must still remain a true longer
         * shadow/SNR exposure. Keep at least +0.50 EV above the signed NORMAL target while
         * preserving the established scene-driven HAL-relative ceiling. */
        double minLongOverHalForNormal = Math.max(MOTION_26710_LONG_MIN_OVER_HAL_EV,
                mMotion26712TargetPhysicalOffsetEv + 0.50);
        longOverHalEv = Math.max(minLongOverHalForNormal,
                Math.min(MOTION_26710_LONG_MAX_OVER_HAL_EV, longOverHalEv));
        double targetEnergy = halBaselineEnergySecIso * Math.pow(2.0, longOverHalEv);
        double adaptiveLongEv = Math.max(0.0,
                Math.log(targetEnergy / ticket.baselineEnergy) / Math.log(2.0));
        long maxLongExp = Math.min(er.getUpper(), MOTION_26658_LONG_MAX_EXPOSURE_NS);
        maxLongExp = Math.max(er.getLower(), maxLongExp);
        if (maxLongExp <= Math.round(baseExp * MOTION_26658_LONG_MIN_SHUTTER_RATIO)) {
            Log.i(TAG, "IRIS_26658_LONG_SKIPPED_NO_PHOTON_GAIN"
                    + " baseExposureNs=" + baseExp
                    + " maxLongExposureNs=" + maxLongExp
                    + " referenceRole=ADAPTIVE_EQUAL_EXPOSURE_NORMAL"
                    + " isoOnlyLongForbidden=true");
            return false;
        }
        long reqExp = Math.round(baseExp * Math.pow(2.0, adaptiveLongEv));
        reqExp = Math.max(er.getLower(), Math.min(maxLongExp, reqExp));
        if (!(reqExp > baseExp * MOTION_26658_LONG_MIN_SHUTTER_RATIO)) return false;

        int isoUpper = Math.min(sr.getUpper(),
                Math.max(baseIso, MOTION_26505_LONG_FALLBACK_MAX_ISO));
        int reqIso = (int)Math.round(targetEnergy
                / Math.max(ExposureIndex.time2sec(reqExp), 1.0e-12));
        reqIso = Math.max(sr.getLower(), Math.min(isoUpper, reqIso));
        long recomputedExp = Math.round(
                targetEnergy / Math.max(reqIso, 1) * 1_000_000_000.0);
        reqExp = Math.max(er.getLower(), Math.min(maxLongExp, recomputedExp));

        // IRIS_26709_R1_JAVAC_EFFECTIVELY_FINAL_LONG_EV -- freeze the completed
        // adaptive LONG solution before the asynchronous CaptureCallback captures it.
        final double adaptiveLongEvFinal = adaptiveLongEv;
        final double requestedEnergy = ExposureIndex.time2sec(reqExp) * reqIso;
        final double requestedRatio = requestedEnergy / ticket.baselineEnergy;
        final double requestedShutterRatio = reqExp / (double) baseExp;
        if (!(requestedEnergy > ticket.baselineEnergy * MOTION_26505_LONG_MIN_ACTUAL_RATIO)
                || !(requestedShutterRatio > MOTION_26658_LONG_MIN_SHUTTER_RATIO)) {
            Log.w(TAG, "IRIS_26505_LONG_REQUEST_NO_PHYSICAL_GAIN"
                    + " baselineEnergy=" + ticket.baselineEnergy
                    + " targetEnergy=" + targetEnergy
                    + " requestedEnergy=" + requestedEnergy
                    + " requestedRatio=" + requestedRatio
                    + " requestedExposureNs=" + reqExp
                    + " requestedIso=" + reqIso);
            return false;
        }

        final double tol = Math.pow(2.0, MOTION_26505_LONG_REQUEST_TOLERANCE_EV);
        final double requestedRatioMin = requestedRatio / tol;
        final double requestedRatioMax = requestedRatio * tol;
        final long requestedExp = reqExp;
        final int requestedIso = reqIso;
        ticket.baselineExposureNs = baseExp;
        ticket.requestedExposureNs = requestedExp;
        ticket.requestedIso = requestedIso;
        ticket.requestedRatioMin = requestedRatioMin;
        ticket.requestedRatioMax = requestedRatioMax;
        ticket.requestedShutterRatio = requestedShutterRatio;
        ticket.targetDeltaEv = adaptiveLongEvFinal;
        ticket.requestedAfMode = mPreviewAFMode;
        ticket.requestedFocusDistance = mFocus;
        ticket.requestedPhysicalCameraId = physicalID == null ? "" : physicalID;
        ticket.submittedElapsedMs = android.os.SystemClock.elapsedRealtime();
        ticket.requested = true;
        mMotion26505LongRequested = true;

        try {
            CaptureRequest.Builder b = mCameraDevice.createCaptureRequest(
                    CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(mImageReaderRaw.getSurface());
            b.setTag(MOTION_26505_LONG_TAG);
            if (ticket.requestedAfMode >= 0) b.set(CaptureRequest.CONTROL_AF_MODE, ticket.requestedAfMode);
            if (Float.isFinite(ticket.requestedFocusDistance) && ticket.requestedFocusDistance >= 0.0f) {
                try { b.set(CaptureRequest.LENS_FOCUS_DISTANCE, ticket.requestedFocusDistance); }
                catch (IllegalArgumentException ignored) {}
            }
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, requestedExp);
            b.set(CaptureRequest.SENSOR_SENSITIVITY, requestedIso);
            try { VendorTagUtils.builderSessionApply(
                    b, true, useMaximumResolutionKey, ticket.requestedPhysicalCameraId); }
            catch (Throwable e) {
                Log.w(TAG, "IRIS_26505 long vendor tags skipped "
                        + e.getClass().getSimpleName());
            }

            mCaptureSession.capture(b.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, long timestamp, long frameNumber) {
                    if (ticket.retired) return;
                    ticket.captureStartedTimestampNs = timestamp;
                    ticket.captureStartedFrameNumber = frameNumber;
                    Log.i(TAG, "IRIS_26505_LONG_CAPTURE_STARTED_IDENTITY"
                            + " sensorTimestamp=" + timestamp
                            + " frameNumber=" + frameNumber
                            + " exactImageTimestampContract=true");
                }
                @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, @NonNull TotalCaptureResult result) {
                    Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
                    Long exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
                    if (ticket.retired) { ticket.closeStaged(); return; }
                    if (ts != null) {
                        synchronized (mZslBufferLock) {
                            mZslResultMap.put(ts, result);
                            while (mZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                                Long oldest = Collections.min(mZslResultMap.keySet());
                                mZslResultMap.remove(oldest);
                            }
                        }
                    }
                    ticket.completed = true;
                    if (ts == null || exp == null || exp <= 0L || iso == null || iso <= 0) {
                        ticket.failed = true;
                        ticket.failureReason = "MISSING_ACTUAL_METADATA";
                        ticket.closeStaged();
                        clearMotion26505LongTicket(ticket, "missing_actual_metadata");
                        return;
                    }
                    double energy = ExposureIndex.time2sec(exp) * iso;
                    double ratio = energy / ticket.baselineEnergy;
                    double shutterRatio = exp / (double) baseExp;
                    boolean accepted = energy > ticket.baselineEnergy * MOTION_26505_LONG_MIN_ACTUAL_RATIO
                            && shutterRatio > MOTION_26658_LONG_MIN_SHUTTER_RATIO
                            && ratio >= requestedRatioMin && ratio <= requestedRatioMax;
                    if (accepted) {
                        ticket.resultTimestampNs = ts;
                        ticket.actualExposureNs = exp;
                        ticket.actualIso = iso;
                        ticket.actualEnergy = energy;
                        double actualDeltaEv = Math.log(ratio) / Math.log(2.0);
                        Log.i(TAG, "IRIS_26505_LONG_ACTUAL_ACCEPTED"
                                + " sensorTimestamp=" + ts
                                + " requestedExposureNs=" + requestedExp
                                + " requestedIso=" + requestedIso
                                + " requestedRatio=" + requestedRatio
                                + " actualExposureNs=" + exp
                                + " actualIso=" + iso
                                + " actualRatio=" + ratio
                                + " requestedShutterRatio=" + requestedShutterRatio
                                + " actualShutterRatio=" + shutterRatio
                                + " actualDeltaEv=" + actualDeltaEv
                                + " targetDeltaEv=" + adaptiveLongEvFinal
                                + " allowedAroundClampedRequest="
                                + requestedRatioMin + ".." + requestedRatioMax
                                + " normalAccumulatorAdmission=GOOGLE_BRACKET_COMMON_SABRE shutterGate=false");
                        tryDeliverMotion26505StagedLongRaw(ticket, result);
                    } else {
                        ticket.failed = true;
                        ticket.failureReason = "ACTUAL_EXPOSURE_REJECTED";
                        ticket.closeStaged();
                        clearMotion26505LongTicket(ticket, "actual_exposure_rejected");
                        Log.w(TAG, "IRIS_26505_LONG_ACTUAL_REJECTED"
                                + " ratio=" + ratio
                                + " requestedRatio=" + requestedRatio
                                + " allowed=" + requestedRatioMin + ".." + requestedRatioMax);
                    }
                }
                @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,
                        @NonNull android.hardware.camera2.CaptureFailure failure) {
                    ticket.completed = true;
                    ticket.failed = true;
                    ticket.failureReason = "CAPTURE_FAILED_" + failure.getReason();
                    ticket.closeStaged();
                    clearMotion26505LongTicket(ticket, "capture_failed");
                    Log.w(TAG, "IRIS_26505_LONG_CAPTURE_FAILED attempt=" + ticket.attempt
                            + " reason=" + failure.getReason());
                }
            }, mBackgroundHandler);
            Log.i(TAG, "IRIS_26505_PHYSICAL_LONG_BRACKET"
                    + " submitted=true rawOnlyTarget=true"
                    + " baseExposureNs=" + baseExp
                    + " baseIso=" + baseIso
                    + " targetEv=" + adaptiveLongEv
                    + " rawNeed=" + rawNeed
                    + " shutterOpportunity=" + shutterOpportunity
                    + " normalProtectionEv=" + normalProtectionEv
                    + " longOverHalEv=" + longOverHalEv
                    + " motionOpportunityObserverOnly=" + shutterOpportunity
                    + " requestedExposureNs=" + requestedExp
                    + " requestedIso=" + requestedIso
                    + " requestedRatio=" + requestedRatio
                    + " requestedShutterRatio=" + requestedShutterRatio
                    + " maxShutterNs=" + MOTION_26658_LONG_MAX_EXPOSURE_NS
                    + " shutterFirst=true isoOnlyLongForbidden=true"
                    + " referenceRole=ADAPTIVE_EQUAL_EXPOSURE_NORMAL"
                    + " normalRingCleared=false previewRebuilt=false shutterGate=false");
            if (mBackgroundHandler != null) {
                mBackgroundHandler.postDelayed(() -> {
                    if (ticket.completed || ticket.slot.isSealed() || ticket.slot.hasFrame()) {
                        ticket.closeStaged();
                    }
                }, 1200L);
                mBackgroundHandler.postDelayed(() -> {
                    Motion26593CapturePlan activePlan = mMotion26593CapturePlan;
                    if (activePlan == null || activePlan.longTicket != ticket) {
                        ticket.closeStaged();
                        clearMotion26505LongTicket(ticket, "terminal_cleanup_unowned");
                    } else {
                        Log.d(TAG, "IRIS_26593_LONG_TERMINAL_CLEANUP_DEFERRED generationOwned=true");
                    }
                }, 2500L);
            }
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException e) {
            ticket.completed = true;
            ticket.failed = true;
            ticket.failureReason = "SUBMIT_EXCEPTION_" + e.getClass().getSimpleName();
            ticket.closeStaged();
            mMotion26505LongRequested = true;
            clearMotion26505LongTicket(ticket, "capture_submit_exception_retryable");
            Log.w(TAG, "IRIS_26724_LONG_INITIAL_SUBMIT_RETRYABLE attempt=" + ticket.attempt
                    + " reason=" + e.getClass().getSimpleName());
            return true;
        }
    }

    /* IRIS_26593_GENERATION_OWNED_REQUIRED_SHORT_TICKET
     * SHORT never gates shutter acknowledgement, but when requested it is a required member of
     * this capture generation and therefore gates HDR reconstruction until present or terminally failed.
     */
    private boolean applyMotion26486ExplicitShortCaptureIfNeeded(
            @NonNull Motion26486ShortTicket ticket,
            @NonNull TotalCaptureResult normalReferenceResult) {
        if (ticket == null || !isZslMode() || mCaptureSession == null
                || mCameraDevice == null || mImageReaderRaw == null
                || mCameraCharacteristics == null || normalReferenceResult == null
                || mMotion26380RawSampleCount < 64
                || Float.isNaN(mMotion26380RawHighlightFraction)) return false;

        Long previewTimestamp = normalReferenceResult.get(CaptureResult.SENSOR_TIMESTAMP);
        Long baseExp = normalReferenceResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer baseIso = normalReferenceResult.get(CaptureResult.SENSOR_SENSITIVITY);
        final float iris26708ShortEv = previewTimestamp == null ? 0.0f
                : motion26708FrozenShortProtectionEv(previewTimestamp, baseExp == null ? 0L : baseExp, baseIso == null ? 0 : baseIso);
        final boolean sceneRequiresShort = iris26708ShortEv > 0.0f; ticket.sceneRequired = sceneRequiresShort;
        Log.i(TAG, "IRIS_26708_FROZEN_SHORT_CLASS_DECISION completeNinePhaseOnly=true class="
                + mMotion26708PublishedClass + " shortProtectionEv=" + iris26708ShortEv
                + " requestShort=" + sceneRequiresShort + " normalAeUntouched=true");
        if (!sceneRequiresShort || baseExp == null || baseExp <= 0L || baseIso == null || baseIso <= 0) return false;
        final double iris26708ShortExposureDivisor = Math.pow(2.0, iris26708ShortEv);
        ticket.baselineEnergy = ExposureIndex.time2sec(baseExp) * baseIso;
        Log.i(TAG, "IRIS_26708_ISOLATED_SHORT_TRANSACTION normalExposureNs=" + baseExp + " normalIso=" + baseIso
                + " targetShortProtectionEv=" + iris26708ShortEv
                + " repeatingPreviewMutation=false normalReferenceProtectionEv=0.0");
        try {
            CaptureRequest.Builder b = mCameraDevice.createCaptureRequest(
                    CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(mImageReaderRaw.getSurface());
            b.setTag(MOTION_26480_SHORT_TAG);
            if (mPreviewAFMode >= 0) b.set(CaptureRequest.CONTROL_AF_MODE, mPreviewAFMode);
            if (Float.isFinite(mFocus) && mFocus >= 0.0f) {
                try { b.set(CaptureRequest.LENS_FOCUS_DISTANCE, mFocus); }
                catch (IllegalArgumentException ignored) {}
            }

            boolean manual = false;
            int[] caps = mCameraCharacteristics.get(
                    CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            if (caps != null) for (int c : caps) {
                if (c == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) {
                    manual = true; break;
                }
            }
            if (!manual) {
                ticket.completed = true;
                Log.w(TAG, "IRIS_26593_REQUIRED_SHORT_SUBMIT_UNAVAILABLE reason=MANUAL_SENSOR_UNAVAILABLE");
                return false;
            }

            long reqExp = Math.max(1L,
                    Math.round(baseExp / iris26708ShortExposureDivisor));
            int reqIso = baseIso;
            android.util.Range<Long> er = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            android.util.Range<Integer> sr = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if (er != null) reqExp = Math.max(er.getLower(), Math.min(er.getUpper(), reqExp));
            if (sr != null) reqIso = Math.max(sr.getLower(), Math.min(sr.getUpper(), reqIso));
            /* If the shutter hits the physical minimum before reaching the requested SHORT-only
             * headroom, spend ISO headroom next. Never increase ISO above the NORMAL reference. */
            final double iris26705TargetEnergy = ticket.baselineEnergy
                    / iris26708ShortExposureDivisor;
            double iris26705ReqEnergy = ExposureIndex.time2sec(reqExp) * reqIso;
            if (sr != null && iris26705ReqEnergy > iris26705TargetEnergy * 1.02) {
                int targetIso = (int) Math.round(iris26705TargetEnergy
                        / Math.max(ExposureIndex.time2sec(reqExp), 1.0e-12));
                targetIso = Math.max(sr.getLower(), Math.min(sr.getUpper(), targetIso));
                reqIso = Math.min(reqIso, targetIso);
            }

            /* IRIS_26495_CLAMP_AWARE_SHORT_RADIOMETRY
             * Camera2 may clamp the requested 2.5 EV shutter to the physical
             * exposure-time range. The request tag/ticket already owns the role;
             * validate actual metadata around the exposure we could really request,
             * not around an unreachable nominal ratio. Physical short clipping is
             * still tested later per CFA phase before SHORT_VALIDATED is granted.
             */
            final double requestedEnergy = ExposureIndex.time2sec(reqExp) * reqIso;
            if (!(requestedEnergy > 0.0) || !(requestedEnergy < ticket.baselineEnergy)) {
                Log.w(TAG, "IRIS_26495_SHORT_REQUEST_NO_PHYSICAL_HEADROOM"
                        + " baselineEnergy=" + ticket.baselineEnergy
                        + " requestedEnergy=" + requestedEnergy
                        + " requestedExposureNs=" + reqExp
                        + " requestedIso=" + reqIso);
                ticket.completed = true;
                return false;
            }
            final double requestedRatio = requestedEnergy / ticket.baselineEnergy;
            final double toleranceFactor = Math.pow(2.0, MOTION_26480_SHORT_TOLERANCE_EV);
            final double requestedRatioMin = requestedRatio / toleranceFactor;
            final double requestedRatioMax = Math.min(0.999999, requestedRatio * toleranceFactor);
            final double requestedHeadroomEv = Math.log(ticket.baselineEnergy / requestedEnergy)
                    / Math.log(2.0);

            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, reqExp);
            b.set(CaptureRequest.SENSOR_SENSITIVITY, reqIso);
            try { VendorTagUtils.builderSessionApply(b, true, useMaximumResolutionKey, physicalID); }
            catch (Throwable e) { Log.w(TAG, "26486 short vendor tags skipped "
                    + e.getClass().getSimpleName()); }

            ticket.requested = true;
            mMotion26486ShortAcquisitions.incrementAndGet();
            final long requestedExp = reqExp;
            final int requestedIso = reqIso;
            mCaptureSession.capture(b.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, long timestamp, long frameNumber) {
                    ticket.captureStartedTimestampNs = timestamp;
                    ticket.captureStartedFrameNumber = frameNumber;
                    Log.i(TAG, "IRIS_26490_SHORT_CAPTURE_STARTED_IDENTITY"
                            + " sensorTimestamp=" + timestamp
                            + " frameNumber=" + frameNumber
                            + " exactImageTimestampContract=true");
                }
                @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, @NonNull TotalCaptureResult result) {
                    Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
                    Long exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
                    if (ts != null) {
                        synchronized (mZslBufferLock) {
                            mZslResultMap.put(ts, result);
                            while (mZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                                Long oldest = Collections.min(mZslResultMap.keySet());
                                mZslResultMap.remove(oldest);
                            }
                        }
                    }
                    ticket.completed = true;
                    if (ts == null || exp == null || exp <= 0L || iso == null || iso <= 0
                            || !(ticket.baselineEnergy > 0.0)) {
                        ticket.closeStaged();
                        clearMotion26490CaptureShortTicket(ticket, "missing_actual_metadata");
                        return;
                    }
                    if (ticket.captureStartedTimestampNs > 0L
                            && ticket.captureStartedTimestampNs != ts) {
                        Log.e(TAG, "IRIS_26490_SHORT_TIMESTAMP_CONTRACT_MISMATCH"
                                + " startedTimestamp=" + ticket.captureStartedTimestampNs
                                + " resultTimestamp=" + ts
                                + " frameNumber=" + result.getFrameNumber()
                                + " resultTimestampAuthoritativeForExactImageMatch=true");
                    }
                    double energy = ExposureIndex.time2sec(exp) * iso;
                    double ratio = energy / ticket.baselineEnergy;
                    double actualHeadroomEv = Math.log(ticket.baselineEnergy / energy)
                            / Math.log(2.0);
                    boolean accepted = ratio >= requestedRatioMin
                            && ratio <= requestedRatioMax
                            && energy < ticket.baselineEnergy;
                    if (accepted) {
                        ticket.resultTimestampNs = ts;
                        ticket.actualExposureNs = exp;
                        ticket.actualIso = iso;
                        ticket.actualEnergy = energy;
                        Log.i(TAG, "IRIS_26486_SHORT_ACTUAL_ACCEPTED_NONBLOCKING"
                                + " sensorTimestamp=" + ts
                                + " captureStartedTimestamp=" + ticket.captureStartedTimestampNs
                                + " timestampExact=" + (ticket.captureStartedTimestampNs <= 0L
                                        || ticket.captureStartedTimestampNs == ts)
                                + " requestedExposureNs=" + requestedExp
                                + " requestedIso=" + requestedIso
                                + " requestedRatio=" + requestedRatio
                                + " requestedHeadroomEv=" + requestedHeadroomEv
                                + " baseShortProtectionEv=" + iris26708ShortEv
                                + " extraShortProtectionEv=" + 0.0f
                                + " targetShortProtectionEv=" + iris26708ShortEv
                                + " actualExposureNs=" + exp + " actualIso=" + iso
                                + " ratio=" + ratio
                                + " actualHeadroomEv=" + actualHeadroomEv
                                + " allowedAroundClampedRequest=" + requestedRatioMin + ".." + requestedRatioMax
                                + " shutterGate=false");
                        boolean iris26489StagedDelivered =
                                tryDeliverMotion26489StagedShortRaw(ticket, result);
                        if (!iris26489StagedDelivered) scheduleMotion26486ShortDelivery(ticket);
                    } else {
                        ticket.closeStaged();
                        clearMotion26490CaptureShortTicket(ticket, "actual_exposure_rejected");
                        Log.w(TAG, "IRIS_26486_SHORT_ACTUAL_REJECTED ratio=" + ratio
                                + " actualHeadroomEv=" + actualHeadroomEv
                                + " requestedRatio=" + requestedRatio
                                + " requestedHeadroomEv=" + requestedHeadroomEv
                                + " allowedAroundClampedRequest=" + requestedRatioMin + ".." + requestedRatioMax);
                    }
                }
                @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,
                        @NonNull android.hardware.camera2.CaptureFailure failure) {
                    ticket.completed = true;
                    ticket.closeStaged();
                    clearMotion26490CaptureShortTicket(ticket, "capture_failed");
                    Log.w(TAG, "IRIS_26486_SHORT_CAPTURE_FAILED reason=" + failure.getReason());
                }
            }, mBackgroundHandler);
            Log.i(TAG, "IRIS_26486_SHORT_CAPTURE_SUBMITTED_NONBLOCKING"
                    + " rawOnlyTarget=true shutterGate=false normalRingCleared=false"
                    + " normalAeUntouched26705=true");
            if (mBackgroundHandler != null) {
                mBackgroundHandler.postDelayed(() -> releaseMotion26486ShortHeadroom(ticket), 600L);
                mBackgroundHandler.postDelayed(() -> {
                    if (ticket.completed || ticket.slot.isSealed() || ticket.slot.hasFrame()) {
                        ticket.closeStaged();
                    }
                }, 1000L);
                mBackgroundHandler.postDelayed(() -> {
                    Motion26593CapturePlan activePlan = mMotion26593CapturePlan;
                    if (activePlan == null || activePlan.shortTicket != ticket) {
                        ticket.closeStaged();
                        clearMotion26490CaptureShortTicket(ticket, "two_second_terminal_cleanup_unowned");
                    } else {
                        Log.d(TAG, "IRIS_26593_SHORT_TERMINAL_CLEANUP_DEFERRED generationOwned=true");
                    }
                }, 2000L);
            }
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException e) {
            ticket.completed = true;
            ticket.closeStaged();
            clearMotion26490CaptureShortTicket(ticket, "capture_submit_exception");
            Log.w(TAG, "IRIS_26486_SHORT_CAPTURE skipped " + e.getClass().getSimpleName());
            releaseMotion26486ShortHeadroom(ticket);
            return false;
        }
    }

    private void releaseMotion26486ShortHeadroom(Motion26486ShortTicket ticket) {
        if (ticket != null && ticket.headroomReleased.compareAndSet(false, true)) {
            int left = mMotion26486ShortAcquisitions.decrementAndGet();
            if (left < 0) mMotion26486ShortAcquisitions.set(0);
        }
    }

    private ImageFrame copyMotion26486ShortFrame(Image img, TotalCaptureResult result) {
        if (img == null) return null;
        if (!motion26725ValidateGoogleRawImageForCpuCopy(img, "HIGHLIGHT_SHORT")) return null;
        int rowStride = img.getPlanes()[0].getRowStride();
        int pixelStride = img.getPlanes()[0].getPixelStride();
        int width = (img.getFormat() == ImageFormat.RAW10)
                ? img.getWidth() : (pixelStride > 0 ? rowStride / pixelStride : img.getWidth());
        int height = img.getHeight();
        int bufCapacity = img.getPlanes()[0].getBuffer().capacity();
        int offset = 0;
        if (PhotonCamera.getSettings().aspect169 && width > height) {
            height = width * 9 / 16;
            int offsetH = (img.getHeight() - height) / 2;
            offsetH -= offsetH % 2;
            offset = rowStride * offsetH;
            bufCapacity = rowStride * height;
        }
        Allocator.binning = PhotonCamera.getSettings().binning;
        ImageFrame frame = new ImageFrame(img.getPlanes()[0].getBuffer(), img.getFormat(),
                width, rowStride, offset, bufCapacity);
        frame.timestamp = img.getTimestamp();
        frame.width = PhotonCamera.getSettings().binning ? width / 2 : width;
        frame.height = PhotonCamera.getSettings().binning ? height / 2 : height;
        frame.setMotionV2PlaneLayout(
                img.getFormat(), img.getWidth(), height, rowStride, pixelStride,
                PhotonCamera.getSettings().binning);
        long exp = 0L; int iso = 0;
        if (result != null) {
            Long e = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Integer s = result.get(CaptureResult.SENSOR_SENSITIVITY);
            if (e != null) exp = e;
            if (s != null) iso = s;
        }
        frame.motionV2ActualExposureNs = exp;
        frame.motionV2ActualIso = iso;
        frame.motionV2ExposureEnergy = exp > 0L && iso > 0
                ? ExposureIndex.time2sec(exp) * iso : 0.0;
        populateMotion26480FrameMetadata(frame, result, true);
        return frame;
    }

    /* IRIS_26489_SHORT_RAW_PRE_RESULT_STAGING_DELIVERY
     * Resolve a copied RAW candidate once the exact Camera2 sensor timestamp becomes known.
     * Metadata is attached only after the timestamp match; neighboring-frame borrowing remains forbidden.
     */
    private boolean tryDeliverMotion26489StagedShortRaw(
            Motion26486ShortTicket ticket, TotalCaptureResult exactResult) {
        if (ticket == null || ticket.slot.isSealed() || ticket.slot.hasFrame()
                || ticket.resultTimestampNs <= 0L) {
            if (ticket != null && ticket.slot.isSealed()) ticket.closeStaged();
            return false;
        }
        ImageFrame staged = ticket.takeStaged(ticket.resultTimestampNs);
        if (staged == null) {
            Log.d(TAG, "IRIS_26490_SHORT_STAGED_EXACT_MISS"
                    + " resultTimestamp=" + ticket.resultTimestampNs
                    + " staged=" + ticket.stagedCount()
                    + " nearestFallback=false");
            return false;
        }
        populateMotion26480FrameMetadata(staged, exactResult, true);
        staged.motionV2ActualExposureNs = ticket.actualExposureNs;
        staged.motionV2ActualIso = ticket.actualIso;
        staged.motionV2ExposureEnergy = ticket.actualEnergy;
        boolean accepted = ticket.slot.offer(staged);
        ticket.closeStaged();
        if (accepted) {
            removeMotion26490ExactShortFromNormalRing(ticket.resultTimestampNs);
            clearMotion26490CaptureShortTicket(ticket, "staged_exact_delivery");
        }
        Log.i(TAG, "IRIS_26489_SHORT_STAGED_DELIVERY accepted=" + accepted
                + " timestamp=" + ticket.resultTimestampNs
                + " exactTimestampEquality=true"
                + " exactMetadata=true rawBeforeResultRaceRecovered=true");
        return accepted;
    }

    private boolean stageMotion26489ShortRawCandidate(
            Motion26486ShortTicket ticket, Image img) {
        if (ticket == null || img == null || !ticket.requested
                || ticket.slot.isSealed() || ticket.slot.hasFrame()) return false;
        long ts = img.getTimestamp();
        long identityTimestamp = ticket.expectedTimestampNs();
        if (identityTimestamp > 0L && ts != identityTimestamp) return false;
        if (ticket.completed && ticket.resultTimestampNs <= 0L) return false;

        TotalCaptureResult exact = null;
        synchronized (mZslBufferLock) { exact = mZslResultMap.get(ts); }
        ImageFrame copy;
        try {
            copy = copyMotion26486ShortFrame(img, exact);
        } catch (Throwable t) {
            Log.w(TAG, "IRIS_26489_SHORT_STAGE_COPY_SKIPPED timestamp=" + ts
                    + " reason=" + t.getClass().getSimpleName());
            return false;
        }
        if (copy == null) return false;

        if (ticket.resultTimestampNs > 0L
                && copy.timestamp == ticket.resultTimestampNs
                && exact != null) {
            populateMotion26480FrameMetadata(copy, exact, true);
            copy.motionV2ActualExposureNs = ticket.actualExposureNs;
            copy.motionV2ActualIso = ticket.actualIso;
            copy.motionV2ExposureEnergy = ticket.actualEnergy;
            boolean accepted = ticket.slot.offer(copy);
            ticket.closeStaged();
            if (accepted) {
                removeMotion26490ExactShortFromNormalRing(ts);
                clearMotion26490CaptureShortTicket(ticket, "raw_callback_direct_delivery");
            }
            Log.i(TAG, "IRIS_26489_SHORT_RAW_CALLBACK_DIRECT_DELIVERY accepted=" + accepted
                    + " timestamp=" + ts
                    + " resultTimestamp=" + ticket.resultTimestampNs
                    + " exactTimestampEquality=true exactResultAlreadyKnown=true");
            return true;
        }

        ticket.stage(copy);
        long expectedAfterStage = ticket.expectedTimestampNs();
        Log.d(TAG, "IRIS_26489_SHORT_RAW_STAGED timestamp=" + ts
                + " staged=" + ticket.stagedCount()
                + " expectedTimestamp=" + expectedAfterStage
                + " deltaNs=" + (expectedAfterStage > 0L ? ts - expectedAfterStage : Long.MIN_VALUE)
                + " identityKnown=" + (expectedAfterStage > 0L)
                + " awaitingExactResultTimestamp=" + (ticket.resultTimestampNs <= 0L)
                + " imageReaderObjectRetained=false");
        return true;
    }

    private void tryDeliverMotion26486ShortRaw(Motion26486ShortTicket ticket) {
        if (ticket == null || ticket.slot.isSealed() || ticket.slot.hasFrame()
                || ticket.resultTimestampNs <= 0L) return;
        Image found = null;
        TotalCaptureResult result = null;
        synchronized (mZslBufferLock) {
            java.util.Iterator<Image> it = mZslRingBuffer.iterator();
            while (it.hasNext()) {
                Image im = it.next();
                if (im != null && im.getTimestamp() == ticket.resultTimestampNs) {
                    found = im; it.remove();
                    result = mZslResultMap.get(im.getTimestamp());
                    break;
                }
            }
        }
        if (found == null) return;
        try {
            ImageFrame frame = copyMotion26486ShortFrame(found, result);
            boolean accepted = ticket.slot.offer(frame);
            if (accepted) {
                clearMotion26490CaptureShortTicket(ticket, "ring_exact_delivery");
            }
            Log.i(TAG, "IRIS_26486_SHORT_ASYNC_DELIVERY"
                    + " accepted=" + accepted
                    + " timestamp=" + (frame == null ? -1L : frame.timestamp)
                    + " resultTimestamp=" + ticket.resultTimestampNs
                    + " exactTimestampEquality=true"
                    + " processingMayAlreadyBeRunning=true");
        } finally {
            found.close();
        }
    }

    private void scheduleMotion26486ShortDelivery(Motion26486ShortTicket ticket) {
        if (ticket == null || mBackgroundHandler == null) return;
        final long[] delays = new long[]{0L, 20L, 60L, 140L, 260L, 420L};
        for (long delay : delays) {
            mBackgroundHandler.postDelayed(() -> tryDeliverMotion26486ShortRaw(ticket), delay);
        }
    }

    private boolean applyMotion26480ExplicitShortCaptureIfNeeded() {
        if (!isZslMode() || mCaptureSession == null || mCameraDevice == null
                || mImageReaderRaw == null || mCameraCharacteristics == null
                || mPreviewCaptureResult == null || mMotion26380RawSampleCount < 64
                || Float.isNaN(mMotion26380RawHighlightFraction)) return false;

        Long previewTimestamp=mPreviewCaptureResult.get(CaptureResult.SENSOR_TIMESTAMP);
        Long baseExp=mPreviewCaptureResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer baseIso=mPreviewCaptureResult.get(CaptureResult.SENSOR_SENSITIVITY);
        long rawAgeNs=previewTimestamp==null||mMotion26380RawSignalTimestampNs<=0L
                ?Long.MAX_VALUE:Math.abs(previewTimestamp-mMotion26380RawSignalTimestampNs);
        if(rawAgeNs>180_000_000L
                ||mMotion26380RawHighlightFraction<MOTION_26478_HIGHLIGHT_FRACTION_TRIGGER
                ||baseExp==null||baseExp<=0L||baseIso==null||baseIso<=0) return false;

        mMotion26480ShortBaselineExposureNs=baseExp;
        mMotion26480ShortBaselineIso=baseIso;
        mMotion26480ShortBaselineEnergy=ExposureIndex.time2sec(baseExp)*baseIso;
        mMotion26480ShortResultTimestampNs=0L;
        mMotion26480ShortActualExposureNs=0L;
        mMotion26480ShortActualIso=0;
        mMotion26480ShortActualEnergy=0.0;
        mMotion26480ShortRequestCompleted=false;

        try {
            CaptureRequest.Builder b=mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(mImageReaderRaw.getSurface());
            b.setTag(MOTION_26480_SHORT_TAG);
            if(mPreviewAFMode>=0) b.set(CaptureRequest.CONTROL_AF_MODE,mPreviewAFMode);
            if(Float.isFinite(mFocus)&&mFocus>=0.0f){
                try{b.set(CaptureRequest.LENS_FOCUS_DISTANCE,mFocus);}catch(IllegalArgumentException ignored){}
            }

            boolean manual=false;
            int[] caps=mCameraCharacteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            if(caps!=null) for(int c:caps){
                if(c==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR){manual=true;break;}
            }
            long reqExp=Math.max(1L,Math.round(baseExp/MOTION_26480_SHORT_EXPOSURE_DIVISOR));
            int reqIso=baseIso;
            String mode;
            if(!manual){
                Log.w(TAG,"IRIS_26480_SHORT_CAPTURE skipped reason=MANUAL_SENSOR_UNAVAILABLE previewAeUntouched=true");
                mMotion26480ShortRequestCompleted=true;
                return false;
            }
            android.util.Range<Long> er=mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            android.util.Range<Integer> sr=mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if(er!=null) reqExp=Math.max(er.getLower(),Math.min(er.getUpper(),reqExp));
            if(sr!=null) reqIso=Math.max(sr.getLower(),Math.min(sr.getUpper(),reqIso));
            b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,reqExp);
            b.set(CaptureRequest.SENSOR_SENSITIVITY,reqIso);
            mode="MANUAL_SENSOR_RAW_ONLY";
            try{VendorTagUtils.builderSessionApply(b,true,useMaximumResolutionKey,physicalID);}
            catch(Throwable e){Log.w(TAG,"IRIS_26480_SHORT_CAPTURE vendor tags skipped "+e.getClass().getSimpleName());}

            mMotion26480ShortRequested=true;
            final long requestedExp=reqExp;
            final int requestedIso=reqIso;
            final String requestedMode=mode;
            mCaptureSession.capture(b.build(),new CameraCaptureSession.CaptureCallback(){
                @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,@NonNull TotalCaptureResult result){
                    Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP);
                    Long exp=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer iso=result.get(CaptureResult.SENSOR_SENSITIVITY);
                    if(ts!=null){
                        synchronized(mZslBufferLock){
                            mZslResultMap.put(ts,result);
                            while(mZslResultMap.size()>MAX_ZSL_RESULT_METADATA){
                                Long oldest=Collections.min(mZslResultMap.keySet());mZslResultMap.remove(oldest);
                            }
                        }
                    }
                    mMotion26480ShortRequestCompleted=true;
                    if(ts==null||exp==null||exp<=0L||iso==null||iso<=0||mMotion26480ShortBaselineEnergy<=0.0){
                        Log.w(TAG,"IRIS_26480_SHORT_ACTUAL_REJECTED reason=missingActualMetadata");return;
                    }
                    double e=ExposureIndex.time2sec(exp)*iso;
                    double ratio=e/mMotion26480ShortBaselineEnergy;
                    boolean accepted=ratio>=MOTION_26480_SHORT_RATIO_MIN&&ratio<=MOTION_26480_SHORT_RATIO_MAX
                            &&e<mMotion26480ShortBaselineEnergy;
                    if(accepted){
                        mMotion26480ShortResultTimestampNs=ts;
                        mMotion26480ShortActualExposureNs=exp;
                        mMotion26480ShortActualIso=iso;
                        mMotion26480ShortActualEnergy=e;
                        Log.i(TAG,"IRIS_26480_SHORT_ACTUAL_ACCEPTED role=HIGHLIGHT_SHORT"
                                +" requestMode="+requestedMode+" requestedExposureNs="+requestedExp
                                +" requestedIso="+requestedIso+" actualExposureNs="+exp+" actualIso="+iso
                                +" ratio="+ratio+" targetRatio="+MOTION_26480_SHORT_TARGET_RATIO
                                +" toleranceEv="+MOTION_26480_SHORT_TOLERANCE_EV
                                +" previewRepeatingRequestMutated=false");
                    }else Log.w(TAG,"IRIS_26480_SHORT_ACTUAL_REJECTED ratio="+ratio
                            +" allowed="+MOTION_26480_SHORT_RATIO_MIN+".."+MOTION_26480_SHORT_RATIO_MAX);
                }
                @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,@NonNull android.hardware.camera2.CaptureFailure failure){
                    mMotion26480ShortRequestCompleted=true;
                    Log.w(TAG,"IRIS_26480_SHORT_CAPTURE_FAILED reason="+failure.getReason());
                }
            },mBackgroundHandler);
            Log.i(TAG,"IRIS_26480_SHORT_CAPTURE_SUBMITTED role=HIGHLIGHT_SHORT"
                    +" requestMode="+mode+" rawOnlyTarget=true previewRepeatingRequestMutated=false"
                    +" previewRebuilt=false normalRingCleared=false");
            return true;
        }catch(CameraAccessException|IllegalArgumentException|IllegalStateException e){
            mMotion26480ShortRequested=false;mMotion26480ShortRequestCompleted=true;
            Log.w(TAG,"IRIS_26480_SHORT_CAPTURE skipped "+e.getClass().getSimpleName());return false;
        }
    }

    /* IRIS_26540_NIGHT_CAPTURE_OWNER
     * Night RAW copies and exact Camera2 results are accumulated independently of ImageSaver and
     * sealed together into one immutable IrisNightBatch. No static IMAGE_BUFFER and no busy wait.
     */
    private final Object mIrisNight26540Lock = new Object();
    private final ArrayList<ImageFrame> mIrisNight26540Frames = new ArrayList<>();
    /* IRIS_26544_NIGHT_IMMEDIATE_IMAGE_RELEASE_OWNER
     * Original Photon copies/consumes a Camera2 RAW while the Image is valid and closes that
     * Image before returning from ImageReader.OnImageAvailableListener. 26543 diverged from that
     * proven ownership by handing live Camera2 Images to asynchronous disk workers. Night died
     * inside that exact ingestion window on the tested 26543 V1.4 APK. 26544 restores the proven
     * ownership discipline while retaining Iris Night's one-reference + disk-backed RAW memory:
     * reference is copied synchronously; every other RAW is synchronously spooled and the Camera2
     * Image is closed in this callback before the next callback is serviced. No live Image escapes.
     */
    private static final long IRIS_NIGHT_26544_SPOOL_RESERVE_BYTES = 128L * 1024L * 1024L;
    private volatile boolean mIrisNight26544ReferenceCopied = false;
    private volatile long mIrisNight26544CaptureGeneration = 0L;
    private volatile boolean mIrisNight26544SpoolCapacityChecked = false;
    private volatile String mIrisNight26544SpoolFailure = null;
    private final java.util.concurrent.ConcurrentHashMap<Long, TotalCaptureResult>
            mIrisNight26540Results = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<Long, CaptureRequest>
            mIrisNight26540Requests = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean mIrisNight26540CaptureActive = false;
    /* IRIS_26553_NIGHT_SINGLE_FLIGHT_OWNER
     * Covers the small interval between an AF callback entering captureStillPicture() and
     * prepareIrisNight26540CaptureState() publishing mIrisNight26540CaptureActive.
     */
    private boolean mIrisNight26553ShutterDispatchPending = false;
    private boolean mIrisNight26540SequenceComplete = false;
    private boolean mIrisNight26540Dispatched = false;
    private int mIrisNight26540ExpectedFrames = 0;
    // IRIS_26552_NIGHT_FROZEN_FRAME_PLAN_OWNER
    private IrisNightFrameSelector.Plan mIrisNight26552FramePlan = null;
    private int mIrisNight26540SaveRaw = 0;
    private boolean mIrisNight26540SuperRes = false;
    private boolean mIrisNight26636Heic = false;
    private boolean mIrisNight26540Aspect169 = false;
    private boolean mIrisNight26540EnergySaving = false;
    private boolean mIrisNight26540Watermark = false;
    private boolean mIrisNight26540Binning = false;
    private String mIrisNight26540CameraId = "0";
    private IrisMotionSettings.Snapshot mIrisNight26540IrisSettings = null;
    /* IRIS_26903_NIGHT_B_SHUTTER_FROZEN_OWNER, never shared with Motion or Spektra. */
    private boolean mIrisNight26903ExperimentB = false;
    private com.particlesdevs.photoncamera.control.IrisZoomController.ZoomSnapshot mIrisNight26903Zoom;
    private IrisMotionSettings.DngOptions.Snapshot mIrisNight26903DngOptions;
    private int mIrisNight26903Align = 0;
    private CameraCharacteristics mIrisNight26540Characteristics = null;
    private int mIrisNight26540Rotation = 0;
    private static final String IRIS_26541_NIGHT_SHORT_TAG = "IRIS_26541_NIGHT_SHORT";
    private static final String IRIS_26541_NIGHT_LONG_TAG = "IRIS_26541_NIGHT_LONG";

    private void drainIrisNight26540ReaderBeforeCapture() {
        if (mImageReaderRaw == null) return;
        while (true) {
            Image stale = null;
            try { stale = mImageReaderRaw.acquireNextImage(); }
            catch (Throwable ignored) { break; }
            if (stale == null) break;
            try { stale.close(); } catch (Throwable ignored) {}
        }
    }

    private boolean reserveIrisNight26553ShutterDispatch() {
        synchronized (mIrisNight26540Lock) {
            if (mIrisNight26553ShutterDispatchPending || mIrisNight26540CaptureActive
                    || CaptureController.isProcessing) {
                Log.w(TAG, "IRIS_26553_NIGHT_SINGLE_FLIGHT_REJECT pending="
                        + mIrisNight26553ShutterDispatchPending + " active="
                        + mIrisNight26540CaptureActive + " processing=" + CaptureController.isProcessing);
                return false;
            }
            mIrisNight26553ShutterDispatchPending = true;
        }
        Log.i(TAG, "IRIS_26553_NIGHT_SINGLE_FLIGHT_RESERVED");
        return true;
    }

    private void releaseIrisNight26553ShutterDispatch(String reason) {
        boolean released;
        synchronized (mIrisNight26540Lock) {
            released = mIrisNight26553ShutterDispatchPending;
            mIrisNight26553ShutterDispatchPending = false;
        }
        if (released) Log.i(TAG, "IRIS_26553_NIGHT_SINGLE_FLIGHT_RELEASE reason=" + reason);
    }

    /* IRIS_26547_NIGHT_CAPTURE_ABORT_OWNER
     * Pre-dispatch Night failure must release every app-owned RAW representation and clear the
     * controller gate. Once dispatched, IrisNightProcessor owns the immutable batch instead.
     */
    private boolean abortIrisNight26547CaptureState(String reason) {
        boolean aborted = false;
        synchronized (mIrisNight26540Lock) {
            if (mIrisNight26540CaptureActive && !mIrisNight26540Dispatched) {
                for (ImageFrame frame : mIrisNight26540Frames) {
                    if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
                }
                mIrisNight26540Frames.clear();
                mIrisNight26540Results.clear();
                mIrisNight26540Requests.clear();
                mIrisNight26540CaptureActive = false;
                mIrisNight26540SequenceComplete = false;
                mIrisNight26540ExpectedFrames = 0;
                mIrisNight26552FramePlan = null;
                mIrisNight26544ReferenceCopied = false;
                mIrisNight26544SpoolFailure = null;
                CaptureController.isProcessing = false;
                aborted = true;
            }
        }
        if (aborted) {
            cleanupIrisNight26544SpoolCache();
            Log.critical(TAG, "IRIS_26547_NIGHT_CAPTURE_ABORT_CLEAN reason=" + reason
                    + " processing=false");
        }
        return aborted;
    }

    private void prepareIrisNight26540CaptureState(IrisNightFrameSelector.Plan framePlan, int saveRaw,
            boolean superRes, boolean heicOutput, boolean aspect169, boolean energySaving, boolean watermark,
            boolean binning, String cameraId, IrisMotionSettings.Snapshot irisSettings,
            CameraCharacteristics characteristics, int rotation,
            boolean nightB, com.particlesdevs.photoncamera.control.IrisZoomController.ZoomSnapshot nightBZoom,
            IrisMotionSettings.DngOptions.Snapshot nightBDngOptions, int nightBAlign) {
        if (framePlan == null) throw new IllegalArgumentException("26552 Night frozen frame plan is null");
        final int expectedFrames = framePlan.totalFrames;
        if (expectedFrames < IrisNightFrameSelector.MIN_NIGHT_FRAMES
                || expectedFrames > IrisNightFrameSelector.MAX_NIGHT_FRAMES)
            throw new IllegalArgumentException("26552 Night invalid frozen frame count=" + expectedFrames);
        drainIrisNight26540ReaderBeforeCapture();
        cleanupIrisNight26544SpoolCache();
        mIrisNight26544ReferenceCopied = false;
        mIrisNight26544CaptureGeneration++;
        mIrisNight26544SpoolCapacityChecked = false;
        mIrisNight26544SpoolFailure = null;
        synchronized (mIrisNight26540Lock) {
            for (ImageFrame old : mIrisNight26540Frames) {
                if (old != null) try { old.close(); } catch (Throwable ignored) {}
            }
            mIrisNight26540Frames.clear();
            mIrisNight26540Results.clear();
            mIrisNight26540Requests.clear();
            mIrisNight26540ExpectedFrames = expectedFrames;
            mIrisNight26552FramePlan = framePlan;
            mIrisNight26540SequenceComplete = false;
            mIrisNight26540Dispatched = false;
            mIrisNight26540SaveRaw = saveRaw;
            mIrisNight26540SuperRes = superRes;
            mIrisNight26636Heic = heicOutput && (!superRes || nightB);
            mIrisNight26540Aspect169 = aspect169;
            mIrisNight26540EnergySaving = energySaving;
            mIrisNight26540Watermark = watermark;
            mIrisNight26540Binning = binning;
            mIrisNight26540CameraId = cameraId == null ? "0" : cameraId;
            mIrisNight26540IrisSettings = irisSettings;
            mIrisNight26903ExperimentB = nightB;
            mIrisNight26903Zoom = nightBZoom;
            mIrisNight26903DngOptions = nightBDngOptions;
            mIrisNight26903Align = nightBAlign;
            mIrisNight26540Characteristics = characteristics;
            mIrisNight26540Rotation = rotation;
            if (mIrisNight26540IrisSettings == null ||
                    (!nightB && mIrisNight26540IrisSettings.customNoiseModelEnabled) ||
                    mIrisNight26540Characteristics == null ||
                    (nightB && (nightBZoom == null || nightBDngOptions == null || framePlan.longFrames != 0))) {
                throw new IllegalStateException("26903 Night frozen owner/settings invalid");
            }
            mIrisNight26540CaptureActive = true;
            CaptureController.isProcessing = true;
        }
        Log.processState(TAG, "NIGHT_CAPTURE_ARMED_" + expectedFrames + "_FRAMES");
        Log.critical(TAG, "IRIS_26544_NIGHT_CAPTURE_ARMED frames=" + expectedFrames
                + " saveRaw=" + mIrisNight26540SaveRaw + " cameraId=" + mIrisNight26540CameraId);
        Log.i(TAG, "IRIS_26552_NIGHT_CAPTURE_STATE_FROZEN frames=" + expectedFrames
                + " shortRequested=" + framePlan.shortFrames
                + " longRequested=" + framePlan.longFrames
                + " saveRaw=" + mIrisNight26540SaveRaw
                + " superRes=" + mIrisNight26540SuperRes
                + " heic=" + mIrisNight26636Heic
                + " aspect169=" + mIrisNight26540Aspect169
                + " energySaving=" + mIrisNight26540EnergySaving
                + " binning=" + mIrisNight26540Binning
                + " cameraId=" + mIrisNight26540CameraId);
    }

    /* IRIS_26554_NIGHT_HAL_QUEUE_DRAIN_OWNER
     * ImageReader callbacks are availability notifications, not a one-callback/one-image contract.
     * Drain all currently queued RAWs without retaining live Camera2 Images asynchronously.
     */
    private int drainIrisNight26554AvailableRawImages(@NonNull ImageReader reader, String reason) {
        int drained = 0;
        final long generation = mIrisNight26544CaptureGeneration;
        while (mIrisNight26540CaptureActive && generation == mIrisNight26544CaptureGeneration) {
            Image nightImage = null;
            ImageFrame copied = null;
            long timestamp = 0L;
            try {
                nightImage = reader.acquireNextImage();
                if (nightImage == null) break;
                drained++;
                timestamp = nightImage.getTimestamp();
                if (!mIrisNight26544ReferenceCopied) {
                    Log.i(TAG, "IRIS_26554_NIGHT_RAW_DRAIN role=REFERENCE reason=" + reason
                            + " timestamp=" + timestamp + " drained=" + drained);
                    copied = copyIrisNight26540Raw(nightImage);
                    synchronized (mIrisNight26540Lock) {
                        if (!mIrisNight26540CaptureActive
                                || generation != mIrisNight26544CaptureGeneration) {
                            copied.close();
                            copied = null;
                        } else if (!mIrisNight26544ReferenceCopied) {
                            mIrisNight26540Frames.add(copied);
                            mIrisNight26544ReferenceCopied = true;
                            Log.i(TAG, "IRIS_26544_NIGHT_REFERENCE_COPIED timestamp="
                                    + timestamp + " bytes="
                                    + (copied.buffer == null ? 0 : copied.buffer.capacity())
                                    + " persistentNativeReferenceFrames=1");
                            copied = null; // Controller frame list owns the copied RAW.
                        } else {
                            copied.close();
                            copied = null;
                        }
                    }
                } else {
                    Log.i(TAG, "IRIS_26554_NIGHT_RAW_DRAIN role=AUX reason=" + reason
                            + " timestamp=" + timestamp + " drained=" + drained);
                    final Image ownedImage = nightImage;
                    nightImage = null;
                    spoolIrisNight26544RawSynchronously(ownedImage, generation);
                }
            } catch (Throwable nightRawFailure) {
                if (copied != null) try { copied.close(); } catch (Throwable ignored) {}
                mIrisNight26544SpoolFailure = "drain:"
                        + nightRawFailure.getClass().getSimpleName() + ":"
                        + String.valueOf(nightRawFailure.getMessage());
                Log.e(TAG, "IRIS_26554_NIGHT_RAW_DRAIN_FAILED reason=" + reason, nightRawFailure);
                Log.critical(TAG, "IRIS_26554_NIGHT_RAW_DRAIN_FAILED reason=" + reason
                        + " type=" + nightRawFailure.getClass().getName()
                        + " message=" + String.valueOf(nightRawFailure.getMessage()));
                break;
            } finally {
                if (nightImage != null) {
                    try { nightImage.close(); } catch (Throwable ignored) {}
                    Log.critical(TAG, "IRIS_26544_NIGHT_CAMERA2_IMAGE_CLOSED role="
                            + (mIrisNight26544ReferenceCopied ? "REFERENCE_OR_AUX" : "REFERENCE")
                            + " timestamp=" + timestamp);
                }
            }
        }
        if (drained > 0) {
            Log.i(TAG, "IRIS_26554_NIGHT_RAW_DRAIN_COMPLETE reason=" + reason
                    + " drained=" + drained + " generation=" + generation);
        }
        tryDispatchIrisNight26540();
        return drained;
    }

    private long irisNight26554SequenceDrainGraceMs() {
        long maxExposureNs = 0L;
        synchronized (mIrisNight26540Lock) {
            for (CaptureRequest request : mIrisNight26540Requests.values()) {
                if (request == null) continue;
                Long ns = request.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
                if (ns != null) maxExposureNs = Math.max(maxExposureNs, ns);
            }
        }
        long exposureMs = Math.max(0L, maxExposureNs / 1_000_000L);
        return Math.max(750L, Math.min(5000L, 750L + exposureMs));
    }

    private ImageFrame copyIrisNight26540Raw(@NonNull Image image) {
        if (image.getFormat() != ImageFormat.RAW_SENSOR) {
            throw new IllegalArgumentException("26540 Night requires RAW_SENSOR image");
        }
        Image.Plane plane = image.getPlanes()[0];
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        int storageWidth = rowStride / Math.max(1, pixelStride);
        int height = image.getHeight();
        int capacity = plane.getBuffer().capacity();
        ImageFrame frame = new ImageFrame(plane.getBuffer(), image.getFormat(), storageWidth,
                rowStride, 0, capacity, mIrisNight26540Binning);
        frame.timestamp = image.getTimestamp();
        frame.setMotionV2PlaneLayout(image.getFormat(), image.getWidth(), image.getHeight(),
                rowStride, pixelStride, mIrisNight26540Binning);
        frame.width = mIrisNight26540Binning ? storageWidth / 2 : storageWidth;
        frame.height = mIrisNight26540Binning ? height / 2 : height;
        return frame;
    }

    /* IRIS_26543_NIGHT_RAW_SPOOL_OWNER */
    private File irisNight26543SpoolDirectory() {
        File dir = new File(PhotonCamera.getApplicationContextStatic().getCacheDir(), "iris-night-raw-spool");
        if (!dir.exists() && !dir.mkdirs())
            throw new IllegalStateException("Cannot create Iris Night RAW spool directory");
        return dir;
    }

    private void cleanupIrisNight26544SpoolCache() {
        try {
            File dir = new File(PhotonCamera.getApplicationContextStatic().getCacheDir(), "iris-night-raw-spool");
            File[] stale = dir.listFiles((d, name) -> name.endsWith(".raw")
                    && (name.startsWith("iris26543_") || name.startsWith("iris26544_")));
            if (stale != null) for (File f : stale) { try { f.delete(); } catch (Throwable ignored) {} }
        } catch (Throwable cleanupFailure) {
            Log.w(TAG, "IRIS_26544_NIGHT_SPOOL_STALE_CLEANUP_FAILED " + cleanupFailure);
        }
    }

    /* IRIS_26544_NIGHT_SYNC_RAW_SPOOL_OWNER
     * The Camera2 Image never leaves OnImageAvailable ownership. The raw plane is written while
     * the Image is valid; the Image is closed in this method's finally block before callback return.
     * This restores original Photon's proven immediate-release discipline without retaining 14
     * additional full RAW copies in memory.
     */
    private void spoolIrisNight26544RawSynchronously(@NonNull Image image, long generation) {
        ImageFrame frame = null;
        File file = null;
        long bytes = 0L;
        long timestamp = 0L;
        long startNs = System.nanoTime();
        try {
            timestamp = image.getTimestamp();
            Log.i(TAG, "IRIS_26544_NIGHT_RAW_ACQUIRED role=AUX timestamp=" + timestamp);
            if (image.getFormat() != ImageFormat.RAW_SENSOR)
                throw new IllegalArgumentException("26544 Night spool requires RAW_SENSOR");
            if (mIrisNight26540Binning)
                throw new IllegalStateException("26544 Night disk spool requires native non-binned RAW layout");
            Image.Plane plane = image.getPlanes()[0];
            int rowStride = plane.getRowStride();
            int pixelStride = plane.getPixelStride();
            int storageWidth = rowStride / Math.max(1, pixelStride);
            int capacity = plane.getBuffer().capacity();
            bytes = capacity;
            File dir = irisNight26543SpoolDirectory();
            if (!mIrisNight26544SpoolCapacityChecked) {
                synchronized (mIrisNight26540Lock) {
                    if (!mIrisNight26544SpoolCapacityChecked) {
                        long required = Math.max(0L, (long)mIrisNight26540ExpectedFrames - 1L) * capacity
                                + IRIS_NIGHT_26544_SPOOL_RESERVE_BYTES;
                        if (dir.getUsableSpace() < required)
                            throw new IllegalStateException("Insufficient cache space for Night RAW spool: required="
                                    + required + " usable=" + dir.getUsableSpace());
                        mIrisNight26544SpoolCapacityChecked = true;
                        Log.critical(TAG, "IRIS_26544_NIGHT_SPOOL_CAPACITY expectedFrames="
                                + mIrisNight26540ExpectedFrames + " rawBytes=" + capacity
                                + " requiredWithReserve=" + required + " usable=" + dir.getUsableSpace());
                    }
                }
            }
            file = new File(dir, "iris26544_" + generation + "_" + timestamp + ".raw");
            java.nio.ByteBuffer source = plane.getBuffer().duplicate();
            source.position(0);
            source.limit(capacity);
            Log.i(TAG, "IRIS_26544_NIGHT_RAW_SYNC_WRITE_BEGIN timestamp=" + timestamp
                    + " bytes=" + capacity);
            try (FileOutputStream fos = new FileOutputStream(file);
                 java.nio.channels.FileChannel channel = fos.getChannel()) {
                while (source.hasRemaining()) channel.write(source);
            }
            if (file.length() != capacity)
                throw new IllegalStateException("Night RAW spool length=" + file.length() + " expected=" + capacity);
            frame = new ImageFrame();
            frame.timestamp = timestamp;
            frame.setMotionV2PlaneLayout(image.getFormat(), image.getWidth(), image.getHeight(),
                    rowStride, pixelStride, false);
            frame.width = storageWidth;
            frame.height = image.getHeight();
            frame.setIrisNightRawSpool(file, capacity);
            file = null; // frame.close() owns deletion from here.
            synchronized (mIrisNight26540Lock) {
                if (!mIrisNight26540CaptureActive || generation != mIrisNight26544CaptureGeneration) {
                    frame.close();
                    frame = null;
                } else {
                    mIrisNight26540Frames.add(frame);
                    Log.i(TAG, "IRIS_26544_NIGHT_RAW_SYNC_WRITE_END timestamp=" + frame.timestamp
                            + " bytes=" + frame.irisNightRawSpoolBytes
                            + " persistentNativeCopies=1 tookMs="
                            + ((System.nanoTime() - startNs) / 1_000_000L));
                    frame = null;
                }
            }
        } catch (Throwable spoolFailure) {
            if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
            if (file != null) try { file.delete(); } catch (Throwable ignored) {}
            mIrisNight26544SpoolFailure = "write:" + spoolFailure.getClass().getSimpleName()
                    + ":" + String.valueOf(spoolFailure.getMessage());
            Log.e(TAG, "IRIS_26544_NIGHT_RAW_SYNC_SPOOL_FAILED bytes=" + bytes, spoolFailure);
            Log.critical(TAG, "IRIS_26544_NIGHT_RAW_SYNC_SPOOL_FAILED timestamp=" + timestamp
                    + " type=" + spoolFailure.getClass().getName() + " message="
                    + String.valueOf(spoolFailure.getMessage()));
        } finally {
            try { image.close(); } catch (Throwable ignored) {}
            Log.critical(TAG, "IRIS_26544_NIGHT_CAMERA2_IMAGE_CLOSED role=AUX timestamp=" + timestamp);
            tryDispatchIrisNight26540();
        }
    }

    /* IRIS_26540_NIGHT_EXACT_FRAME_METADATA_OWNER */
    private static void populateIrisNight26540FrameMetadata(@NonNull ImageFrame frame,
            @NonNull TotalCaptureResult result, @NonNull CaptureRequest request,
            @NonNull CameraCharacteristics characteristics, boolean nightB) {
        Long exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
        Long skew = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        Float focus = result.get(CaptureResult.LENS_FOCUS_DISTANCE);
        Integer lens = result.get(CaptureResult.LENS_STATE);
        if (exp == null || exp <= 0L || iso == null || iso <= 0 || ts == null || ts <= 0L) {
            throw new IllegalStateException("26540 Night result missing exposure/ISO/timestamp");
        }
        Object iris26541RoleTag = request.getTag();
        if (IRIS_26541_NIGHT_SHORT_TAG.equals(iris26541RoleTag)) {
            frame.motionV2FrameRole = ImageFrame.MotionV2FrameRole.NORMAL;
        } else if (IRIS_26541_NIGHT_LONG_TAG.equals(iris26541RoleTag)) {
            frame.motionV2FrameRole = ImageFrame.MotionV2FrameRole.SHADOW_LONG;
        } else {
            throw new IllegalStateException("26541 Night exact request is missing SHORT/LONG role tag: "
                    + iris26541RoleTag);
        }
        frame.motionV2ShortHighlightFrame = false;
        populateIris26855SparseSensorDefects(frame, result, characteristics);
        frame.motionV2ActualExposureNs = exp;
        frame.motionV2ActualIso = iso;
        frame.motionV2ExposureEnergy = ExposureIndex.time2sec(exp) * iso;
        frame.motionV2ResultSensorTimestampNs = ts;
        frame.motionV2FrameNumber = result.getFrameNumber();
        if (skew != null) frame.motionV2RollingShutterSkewNs = skew;
        if (focus != null) frame.motionV2FocusDistanceDiopters = focus;
        if (lens != null) frame.motionV2LensState = lens;

        float[] dynamicBlack = result.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL);
        if (dynamicBlack != null && dynamicBlack.length >= 4) {
            boolean sane = true;
            for (int i = 0; i < 4; i++) sane &= Float.isFinite(dynamicBlack[i]) && dynamicBlack[i] >= 0f;
            if (sane) {
                System.arraycopy(dynamicBlack, 0, frame.motionV2BlackLevel, 0, 4);
                frame.motionV2BlackLevelValid = true;
            }
        }
        if (!frame.motionV2BlackLevelValid) {
            android.hardware.camera2.params.BlackLevelPattern fixed =
                    characteristics.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
            if (fixed != null) {
                int[] values = new int[4]; fixed.copyTo(values, 0);
                for (int i = 0; i < 4; i++) frame.motionV2BlackLevel[i] = values[i];
                frame.motionV2BlackLevelValid = true;
            }
        }
        Integer white = result.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL);
        if (white == null || white <= 0) {
            white = characteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
        }
        if (white != null && white > 0) {
            frame.motionV2WhiteLevel = white;
            frame.motionV2WhiteLevelValid = true;
        }

        android.util.Pair<Double, Double>[] profile = result.get(CaptureResult.SENSOR_NOISE_PROFILE);
        boolean valid = profile != null && profile.length >= 4;
        boolean allReadZero = valid;
        if (valid) for (int i = 0; i < 4; i++) {
            android.util.Pair<Double, Double> q = profile[i];
            if (q == null || q.first == null || q.second == null
                    || !Double.isFinite(q.first) || !Double.isFinite(q.second)
                    || q.first <= 0.0 || q.second < 0.0) { valid = false; break; }
            frame.motionV2NoiseProfile[i * 2] = q.first.floatValue();
            frame.motionV2NoiseProfile[i * 2 + 1] = q.second.floatValue();
            allReadZero &= q.second == 0.0;
        }
        frame.motionV2NoiseProfileValid = valid;
        if (valid && allReadZero) {
            Log.i(TAG, "IRIS_26548_CAMERA2_ZERO_READ_NOISE_ACCEPTED timestamp=" + ts
                    + " source=night_exact_metadata");
        }
        frame.motionV2NoiseProfileSource = valid ? "CAMERA2_PER_FRAME" : "UNAVAILABLE";
        if (valid) {
            float[] n = frame.motionV2NoiseProfile;
            frame.motionV2NoiseS = (n[0] + 0.5f * (n[2] + n[4]) + n[6]) / 3.0f;
            frame.motionV2NoiseO = (n[1] + 0.5f * (n[3] + n[5]) + n[7]) / 3.0f;
        }
        if (!frame.motionV2BlackLevelValid || !frame.motionV2WhiteLevelValid || (!nightB && !valid)) {
            throw new IllegalStateException("26540 Night exact sensor metadata incomplete timestamp=" + ts);
        }
    }

    private void finishIrisNight26544AfterSequenceGrace() {
        if (mImageReaderRaw != null && mIrisNight26540CaptureActive) {
            drainIrisNight26554AvailableRawImages(mImageReaderRaw, "sequence-grace");
        }
        boolean fail = false;
        int matchedCount = 0;
        int requestedCount = 0;
        synchronized (mIrisNight26540Lock) {
            if (!mIrisNight26540CaptureActive || mIrisNight26540Dispatched
                    || !mIrisNight26540SequenceComplete) return;
            requestedCount = mIrisNight26540ExpectedFrames;
            java.util.HashSet<Long> seen = new java.util.HashSet<>();
            for (ImageFrame frame : mIrisNight26540Frames) {
                if (frame == null || !seen.add(frame.timestamp)) continue;
                if (mIrisNight26540Results.containsKey(frame.timestamp)
                        && mIrisNight26540Requests.containsKey(frame.timestamp)) matchedCount++;
            }
            if (matchedCount >= 2 && (!mIrisNight26903ExperimentB || matchedCount == requestedCount)) {
                // IRIS_26554_NIGHT_ACTUAL_DELIVERED_ROLE_RECOVERY
                // The slider is the immutable requested maximum. If the HAL truly delivers fewer
                // exact RAW/result/request pairs after the bounded drain, process that exact
                // delivered set. IrisNightBatch keeps requested roles as provenance and validates
                // actual SHORT/LONG roles independently; no missing role is fabricated.
                mIrisNight26540ExpectedFrames = matchedCount;
            } else {
                fail = true;
                mIrisNight26540CaptureActive = false;
                for (ImageFrame frame : mIrisNight26540Frames) {
                    if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
                }
                mIrisNight26540Frames.clear();
                mIrisNight26540Results.clear();
                mIrisNight26540Requests.clear();
                CaptureController.isProcessing = false;
            }
        }
        if (fail) {
            Log.e(TAG, "IRIS_26540_NIGHT_BOUNDED_DRAIN_FAILED matched=" + matchedCount);
            cameraEventsListener.onProcessingError("Iris Night: fewer than two exact RAW/result pairs");
            return;
        }
        Log.w(TAG, "IRIS_26554_NIGHT_ACTUAL_DELIVERED_SET matched=" + matchedCount
                + " requested=" + requestedCount
                + " degraded=" + (matchedCount != requestedCount)
                + " singleFrameFallback=false fabricatedFrames=false");
        tryDispatchIrisNight26540();
    }

    private void tryDispatchIrisNight26540() {
        IrisNightBatch sealedBatch = null;
        try {
            if (mIrisNight26544SpoolFailure != null) {
                throw new IllegalStateException("26544 Night RAW spool failure: "
                        + mIrisNight26544SpoolFailure);
            }
            synchronized (mIrisNight26540Lock) {
                if (!mIrisNight26540CaptureActive || !mIrisNight26540SequenceComplete
                        || mIrisNight26540Dispatched || mIrisNight26540ExpectedFrames < 2) return;
                ArrayList<ImageFrame> matched = new ArrayList<>();
                java.util.HashSet<Long> seen = new java.util.HashSet<>();
                for (ImageFrame frame : mIrisNight26540Frames) {
                    if (frame == null || !seen.add(frame.timestamp)) continue;
                    TotalCaptureResult result = mIrisNight26540Results.get(frame.timestamp);
                    CaptureRequest request = mIrisNight26540Requests.get(frame.timestamp);
                    if (result != null && request != null) matched.add(frame);
                }
                if (matched.size() < mIrisNight26540ExpectedFrames) return;
                matched.sort(Comparator.comparingLong(ImageFrame::getTimestamp));
                if (matched.size() > mIrisNight26540ExpectedFrames) {
                    for (int i = mIrisNight26540ExpectedFrames; i < matched.size(); i++) {
                        try { matched.get(i).close(); } catch (Throwable ignored) {}
                    }
                    matched = new ArrayList<>(matched.subList(0, mIrisNight26540ExpectedFrames));
                }
                for (ImageFrame frame : matched) {
                    TotalCaptureResult exact = mIrisNight26540Results.get(frame.timestamp);
                    CaptureRequest exactRequest = mIrisNight26540Requests.get(frame.timestamp);
                    populateIrisNight26540FrameMetadata(frame, exact, exactRequest,
                            mIrisNight26540Characteristics, mIrisNight26903ExperimentB);
                    if (mIrisNight26903ExperimentB) {
                        if (frame.motionV2FrameRole != ImageFrame.MotionV2FrameRole.NORMAL)
                            throw new IllegalStateException("26903 Night B captured non-NORMAL frame");
                        /* IRIS_26903_NIGHT_B_PHYSICAL_FRAME_OWNER: the ordinary B
                         * native RAW ingress requires every NORMAL frame to carry
                         * its actual Camera2 physical owner. Night A does not
                         * previously populate or use this field. Fail closed if
                         * the captured physical lens differs from shutter freeze. */
                        final String actualPhysical26903 = iris26754PhysicalCameraId(exact);
                        if (actualPhysical26903 == null || mIrisNight26903Zoom == null
                                || !actualPhysical26903.equals(mIrisNight26903Zoom.ownerCameraId))
                            throw new IllegalStateException(
                                    "26903 Night B actual frame physical camera drift");
                        frame.motionV2PhysicalCameraId = actualPhysical26903;
                        frame.motionV2ReconstructionExperiment26856 = "B";
                    }
                    frame.irisNightExactCaptureResult = exact;
                    frame.irisNightExactCaptureRequest = exactRequest;
                }
                ImageFrame sortedReference = matched.get(0);
                if (sortedReference.buffer == null
                        || sortedReference.motionV2FrameRole != ImageFrame.MotionV2FrameRole.NORMAL) {
                    throw new IllegalStateException(
                            "26543 Night sorted first SHORT/reference is not the sole in-memory RAW");
                }
                Log.i(TAG, "IRIS_26543_NIGHT_REFERENCE_ORDER_PROOF timestamp="
                        + sortedReference.timestamp + " role=SHORT inMemory=true sortedBySensorTimestamp=true");
                ArrayList<ImageFrame> unmatched = new ArrayList<>(mIrisNight26540Frames);
                unmatched.removeAll(matched);
                for (ImageFrame frame : unmatched) {
                    if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
                }
                int inMemoryRawFrames = 0;
                int diskBackedRawFrames = 0;
                for (ImageFrame frame : matched) {
                    if (frame.buffer != null) inMemoryRawFrames++;
                    if (frame.irisNightRawDiskBacked) diskBackedRawFrames++;
                    if (!frame.hasMotionV2RawBacking())
                        throw new IllegalStateException("26543 Night matched frame lost RAW backing");
                }
                if (inMemoryRawFrames != 1 || diskBackedRawFrames != matched.size() - 1) {
                    throw new IllegalStateException("26544 Night bounded-memory proof failed memory="
                            + inMemoryRawFrames + " disk=" + diskBackedRawFrames
                            + " frames=" + matched.size());
                }
                Log.critical(TAG, "IRIS_26544_NIGHT_BOUNDED_MEMORY_PROOF frames=" + matched.size()
                        + " inMemoryRawFrames=" + inMemoryRawFrames
                        + " diskBackedRawFrames=" + diskBackedRawFrames
                        + " persistentNativeCopies=1 asyncLiveCamera2Images=0");
                final IrisNightFrameSelector.Plan frozenFramePlan = mIrisNight26552FramePlan;
                if (frozenFramePlan == null)
                    throw new IllegalStateException("26552 Night frozen frame plan missing at batch seal");
                sealedBatch = new IrisNightBatch(matched, new ArrayList<>(BurstShakiness),
                        java.util.Collections.emptyMap(), mIrisNight26540Results, mIrisNight26540Requests,
                        mIrisNight26540Characteristics, RAW_FORMAT, mIrisNight26540Rotation,
                        mIrisNight26540ExpectedFrames, frozenFramePlan.shortFrames, frozenFramePlan.longFrames,
                        mIrisNight26540SaveRaw, mIrisNight26540SuperRes, mIrisNight26636Heic,
                        mIrisNight26540Aspect169, mIrisNight26540EnergySaving,
                        mIrisNight26540Watermark, mIrisNight26540Binning,
                        mIrisNight26540CameraId, mIrisNight26540IrisSettings,
                        mIrisNight26903ExperimentB, mIrisNight26903Zoom,
                        mIrisNight26903DngOptions, mIrisNight26903Align);
                mIrisNight26540Dispatched = true;
                mIrisNight26540CaptureActive = false;
                mIrisNight26540Frames.clear();
                mIrisNight26540Results.clear();
                mIrisNight26540Requests.clear();
                mIrisNight26552FramePlan = null;
            }
        } catch (Throwable sealFailure) {
            synchronized (mIrisNight26540Lock) {
                for (ImageFrame frame : mIrisNight26540Frames) {
                    if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
                }
                mIrisNight26540Frames.clear();
                mIrisNight26540Results.clear();
                mIrisNight26540Requests.clear();
                mIrisNight26540CaptureActive = false;
                mIrisNight26540Dispatched = false;
                mIrisNight26552FramePlan = null;
            }
            CaptureController.isProcessing = false;
            Log.e(TAG, "IRIS_26540_NIGHT_BATCH_SEAL_FAILED", sealFailure);
            cameraEventsListener.onProcessingError("Iris Night batch: "
                    + sealFailure.getClass().getSimpleName() + ": "
                    + String.valueOf(sealFailure.getMessage()));
            return;
        }
        final IrisNightBatch batch = sealedBatch;
        if (batch == null) return;
        Log.processState(TAG, "NIGHT_BATCH_SEALED");
        Log.critical(TAG, "IRIS_26544_NIGHT_BATCH_SEALED frames=" + batch.frames.size());
        Log.i(TAG, "IRIS_26554_NIGHT_BATCH_SEALED frames=" + batch.frames.size()
                + " shortActual=" + batch.shortFrameCount + " longActual=" + batch.longFrameCount
                + " shortRequested=" + batch.requestedShortFrames + " longRequested=" + batch.requestedLongFrames
                + " degradedBracket=" + batch.degradedBracket
                + " fabricatedFrames=false"
                + " exactResults=" + batch.results.size()
                + " zsl=false motionRing=false preShutterRaw=false"
                + " staticImageBuffer=false defaultSaver=false hdrxRun=false");
        try {
            Log.processState(TAG, "NIGHT_PROCESS_DISPATCH");
            Log.critical(TAG, "IRIS_26544_NIGHT_PROCESS_DISPATCH frames=" + batch.frames.size());
            processExecutor.execute(() -> {
                Log.processState(TAG, "NIGHT_PROCESSOR_THREAD_ENTER");
                Log.critical(TAG, "IRIS_26544_NIGHT_PROCESSOR_ENTER frames=" + batch.frames.size());
                if (batch.experimentB)
                    com.particlesdevs.photoncamera.processing.processor.IrisNightBProcessor26903.process(
                            batch, cameraEventsListener);
                else IrisNightProcessor.process(batch, cameraEventsListener);
            });
        } catch (Throwable dispatchFailure) {
            for (ImageFrame frame : batch.frames) {
                if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
            }
            CaptureController.isProcessing = false;
            Log.e(TAG, "IRIS_26540_NIGHT_PROCESS_DISPATCH_FAILED", dispatchFailure);
            cameraEventsListener.onProcessingError("Iris Night dispatch: "
                    + dispatchFailure.getClass().getSimpleName());
        }
    }

    private void resetMotion26480ShortCaptureState(){
        mMotion26480ShortRequested=false;mMotion26480ShortRequestCompleted=false;
        mMotion26480ShortResultTimestampNs=0L;mMotion26480ShortActualExposureNs=0L;
        mMotion26480ShortActualIso=0;mMotion26480ShortActualEnergy=0.0;
    }

    /* IRIS_26754_EXACT_PHYSICAL_CAMERA_OWNER
     * Camera2 LENS_STATE is only lens-actuator motion state. It is not a physical camera ID.
     * Prefer the exact result-owned active physical camera when a logical multi-camera exposes it;
     * otherwise the opened CameraDevice ID is the immutable owner for this capture session.
     */
    private String iris26754PhysicalCameraId(@NonNull TotalCaptureResult result) {
        String physicalId = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                physicalId = result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID);
            } catch (Throwable ignored) {}
        }
        if (physicalId == null || physicalId.isEmpty()) {
            CameraDevice device = mCameraDevice;
            if (device != null) physicalId = device.getId();
        }
        if (physicalId == null || physicalId.isEmpty()) {
            physicalId = IrisZoomController.getOwnerCameraId();
        }
        return (physicalId == null || physicalId.isEmpty()) ? null : physicalId;
    }

    /* IRIS_26855_SENSOR_PIXEL_ARRAY_COORDINATE_OWNER
     * Android reports STATISTICS_HOT_PIXEL_MAP in SENSOR_INFO_PIXEL_ARRAY_SIZE
     * coordinates, NOT guaranteed RAW buffer coordinates. Do not scale maps
     * across quad-binning, active-array crops, sensor modes or different lenses.
     * Use a report only when a provable 1:1 translation exists. Never modify
     * RAW/DNG bytes and never borrow one capture's metadata for another. */
    private static void populateIris26855SparseSensorDefects(
            @NonNull ImageFrame frame, @NonNull TotalCaptureResult result,
            CameraCharacteristics characteristics) {
        frame.motionV2VerifiedHotPixels26855 = new int[0];
        if (characteristics == null) return;
        Point[] reported = result.get(CaptureResult.STATISTICS_HOT_PIXEL_MAP);
        if (reported == null || reported.length == 0 || reported.length > 2048) return;
        int rw = frame.motionV2PlaneLogicalWidth > 0 ? frame.motionV2PlaneLogicalWidth : frame.width;
        int rh = frame.motionV2PlaneLogicalHeight > 0 ? frame.motionV2PlaneLogicalHeight : frame.height;
        Size pixelArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        Rect preCorrection = characteristics.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE);
        if (rw <= 0 || rh <= 0 || pixelArray == null) return;
        int originX, originY;
        if (pixelArray.getWidth() == rw && pixelArray.getHeight() == rh) {
            originX = 0; originY = 0;
        } else if (preCorrection != null && preCorrection.width() == rw &&
                preCorrection.height() == rh &&
                preCorrection.left >= 0 && preCorrection.top >= 0 &&
                preCorrection.right <= pixelArray.getWidth() &&
                preCorrection.bottom <= pixelArray.getHeight()) {
            originX = preCorrection.left; originY = preCorrection.top;
        } else {
            // Unproven mapping, especially quad-binned 50MP -> 12MP.
            return;
        }
        int[] candidates = new int[reported.length * 2];
        int count = 0;
        for (Point pt : reported) {
            if (pt == null || pt.x < originX || pt.y < originY) continue;
            int x = pt.x - originX, y = pt.y - originY;
            if (x < 2 || y < 2 || x >= rw - 2 || y >= rh - 2) continue;
            candidates[count++] = x; candidates[count++] = y;
        }
        if (count > 0) frame.motionV2VerifiedHotPixels26855 = java.util.Arrays.copyOf(candidates, count);
    }

    private void populateMotion26480FrameMetadata(@NonNull ImageFrame frame,
            TotalCaptureResult result,boolean shortRole){
        frame.motionV2FrameRole=shortRole?ImageFrame.MotionV2FrameRole.HIGHLIGHT_SHORT:ImageFrame.MotionV2FrameRole.NORMAL;
        frame.motionV2ShortHighlightFrame=shortRole;
        if(result==null){frame.motionV2NoiseProfileSource="UNAVAILABLE";return;}
        populateIris26855SparseSensorDefects(frame, result, mCameraCharacteristics);
        Long exp=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);Integer iso=result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP);Long skew=result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        Float focus=result.get(CaptureResult.LENS_FOCUS_DISTANCE);Integer lens=result.get(CaptureResult.LENS_STATE);
        if(exp!=null&&exp>0L)frame.motionV2ActualExposureNs=exp;if(iso!=null&&iso>0)frame.motionV2ActualIso=iso;
        if(frame.motionV2ActualExposureNs>0L&&frame.motionV2ActualIso>0)
            frame.motionV2ExposureEnergy=ExposureIndex.time2sec(frame.motionV2ActualExposureNs)*frame.motionV2ActualIso;
        /* IRIS_26710_ONE_SHOT_NORMAL_REFERENCE_PROTECTION
         * The selected NORMAL epoch may be physically below the frozen HAL appearance baseline.
         * Carry only that measured positive underexposure amount into float-domain canonical
         * restoration. A brighter-than-HAL reference carries zero here and is handled by the
         * existing viewfinder presentation solve; SHORT never owns this value. */
        frame.motionV2ReferenceProtectionEv = shortRole ? 0.0f
                : Math.max(0.0f, Math.min(MOTION_26709_MAX_RELATIVE_EV,
                        mMotion26709FrozenCaptureProtectionEv));
        if(ts!=null)frame.motionV2ResultSensorTimestampNs=ts;frame.motionV2FrameNumber=result.getFrameNumber();
        if(skew!=null)frame.motionV2RollingShutterSkewNs=skew;if(focus!=null)frame.motionV2FocusDistanceDiopters=focus;
        if(lens!=null)frame.motionV2LensState=lens;
        frame.motionV2PhysicalCameraId = iris26754PhysicalCameraId(result);

        /* IRIS_26490_TIMESTAMP_OWNED_FRAME_RADIOMETRY
         * Use per-result dynamic levels when exposed by the HAL; otherwise fall back to the
         * physical-camera fixed 2x2 black pattern / white level. Values stay in row-column CFA
         * order, matching raw_to_cfa phase indexing.
         */
        float[] dynamicBlack = result.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL);
        if (dynamicBlack != null && dynamicBlack.length >= 4) {
            boolean saneBlack = true;
            for (int i = 0; i < 4; i++) {
                saneBlack &= Float.isFinite(dynamicBlack[i]) && dynamicBlack[i] >= 0.0f;
            }
            if (saneBlack) {
                System.arraycopy(dynamicBlack, 0, frame.motionV2BlackLevel, 0, 4);
                frame.motionV2BlackLevelValid = true;
            }
        }
        if (!frame.motionV2BlackLevelValid && mCameraCharacteristics != null) {
            android.hardware.camera2.params.BlackLevelPattern fixedBlack =
                    mCameraCharacteristics.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
            if (fixedBlack != null) {
                int[] fixed = new int[4];
                fixedBlack.copyTo(fixed, 0);
                for (int i = 0; i < 4; i++) frame.motionV2BlackLevel[i] = fixed[i];
                frame.motionV2BlackLevelValid = true;
            }
        }
        Integer dynamicWhite = result.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL);
        if (dynamicWhite != null && dynamicWhite > 0) {
            frame.motionV2WhiteLevel = dynamicWhite;
            frame.motionV2WhiteLevelValid = true;
        } else if (mCameraCharacteristics != null) {
            Integer fixedWhite = mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
            if (fixedWhite != null && fixedWhite > 0) {
                frame.motionV2WhiteLevel = fixedWhite;
                frame.motionV2WhiteLevelValid = true;
            }
        }
        android.util.Pair<Double,Double>[] np=result.get(CaptureResult.SENSOR_NOISE_PROFILE);
        boolean valid=np!=null&&np.length>=4,allReadZero=valid;
        if(valid)for(int i=0;i<4;i++){
            android.util.Pair<Double,Double> q=np[i];
            if(q==null||q.first==null||q.second==null||!Double.isFinite(q.first)||!Double.isFinite(q.second)
                    ||q.first<=0.0||q.second<0.0){valid=false;break;}
            frame.motionV2NoiseProfile[i*2]=q.first.floatValue();frame.motionV2NoiseProfile[i*2+1]=q.second.floatValue();
            allReadZero&=q.second==0.0;
        }
        frame.motionV2NoiseProfileValid=valid;
        if(valid&&allReadZero)Log.i(TAG,"IRIS_26548_CAMERA2_ZERO_READ_NOISE_ACCEPTED timestamp="
                +frame.timestamp+" source=motion_timestamp_metadata");
        frame.motionV2NoiseProfileSource=valid?"CAMERA2_PER_FRAME":"UNAVAILABLE";
        if(valid){float[] p=frame.motionV2NoiseProfile;
            frame.motionV2NoiseS=(p[0]+0.5f*(p[2]+p[4])+p[6])/3.0f;
            frame.motionV2NoiseO=(p[1]+0.5f*(p[3]+p[5])+p[7])/3.0f;}
    }

    /* IRIS_26485_FULL_PREBUFFER_AUTHORITATIVE_ZSL
     * True only when the rolling RAW ring already contained the requested
     * maximum at the instant of shutter press. Such a shot must not spend
     * 1.4 s trying to manufacture another normal frame group after press.
     */
    private boolean mMotion26485PrebufferFullAtPress = false;
    /* IRIS_26575_MOTION_SUPER_RES_SHUTTER_OWNER
     * One active Motion shot owns one immutable SR decision. The public preference may change
     * after shutter, but it must never change reconstruction/publication for this batch.
     */
    private boolean mMotion26575SuperResAtShutter = false;
    /* Frozen only during this B/SR-ON physical acquisition; block deferred
     * clicks before the processing session is armed after the 15th RAW. */
    private volatile boolean mIris26935BOnAcquisition = false;
    private boolean mMotion26636HeicAtShutter = false;
    /* IRIS_26702_LOCAL_LAPLACIAN_SHUTTER_OWNER
     * Freeze the A/B presentation decision at shutter exactly like SR/HEIC. */
    private boolean mMotion26702LocalLaplacianAtShutter = true;

    /* IRIS_26486_NO_WAIT_MAXIMUM_FRAME_POLICY */
    private static final double MOTION_26486_EXPOSURE_HALF_WINDOW_EV = 0.05;
    private static final double MOTION_26486_MAX_GROUP_SPAN_EV =
            2.0 * MOTION_26486_EXPOSURE_HALF_WINDOW_EV;
    /* IRIS_26487_SINGLE_ACTIVE_MOTION_PROCESSING_NO_BACKLOG
     * Keep the RAW ring filling while one immutable batch processes, but do not queue or run
     * another Motion reconstruction concurrently. The next shutter becomes eligible only after
     * the current batch completes, at which point the ring has already refilled pre-shutter RAWs.
     */
    private static final int MOTION_26486_MAX_INFLIGHT_BATCHES = 1;
    private final java.util.concurrent.atomic.AtomicInteger mMotion26486InFlightBatches =
            new java.util.concurrent.atomic.AtomicInteger(0);
    private final java.util.concurrent.atomic.AtomicInteger mMotion26486ShortAcquisitions =
            new java.util.concurrent.atomic.AtomicInteger(0);

    /* One capture-generation ticket. Callback state is ticket-local, so a second
     * queued Motion shot cannot overwrite the first shot's highlight metadata. */
    private static final class Motion26486ShortTicket {
        final com.particlesdevs.photoncamera.processing.MotionBatch.ShortHighlightSlot slot =
                new com.particlesdevs.photoncamera.processing.MotionBatch.ShortHighlightSlot();
        final java.util.concurrent.atomic.AtomicBoolean headroomReleased =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        /* IRIS_26489_SHORT_RAW_PRE_RESULT_STAGING_OWNER
         * Camera2 may deliver RAW before TotalCaptureResult. Keep only four copied candidates,
         * newest-first relevant to the one outstanding short request. No ImageReader Image object
         * is retained, so the rolling ZSL reader cannot be starved by this race repair.
         */
        private final ArrayDeque<ImageFrame> stagedRaw = new ArrayDeque<>();
        private static final int MAX_STAGED_RAW = 4;
        synchronized void stage(ImageFrame frame) {
            if (frame == null) return;
            if (slot.isSealed() || slot.hasFrame()) {
                frame.close();
                return;
            }
            for (ImageFrame existing : stagedRaw) {
                if (existing != null && existing.timestamp == frame.timestamp) {
                    frame.close();
                    return;
                }
            }
            /* IRIS_26490_NEWEST_FOUR_PRE_RESULT_RAW_COPIES
             * This queue is only a race fallback until Camera2 identity is known. Preserve the
             * newest four observations rather than freezing the oldest four and accidentally
             * dropping the later short capture. Selection is still exact timestamp equality.
             */
            while (stagedRaw.size() >= MAX_STAGED_RAW) {
                ImageFrame oldest = stagedRaw.pollFirst();
                if (oldest != null) oldest.close();
            }
            stagedRaw.addLast(frame);
        }
        synchronized ImageFrame takeStaged(long timestampNs) {
            ImageFrame match = null;
            java.util.Iterator<ImageFrame> it = stagedRaw.iterator();
            while (it.hasNext()) {
                ImageFrame frame = it.next();
                if (frame != null && frame.timestamp == timestampNs) {
                    match = frame;
                    it.remove();
                    break;
                }
            }
            return match;
        }
        synchronized void closeStaged() {
            ImageFrame frame;
            while ((frame = stagedRaw.pollFirst()) != null) frame.close();
        }
        synchronized int stagedCount() { return stagedRaw.size(); }
        volatile boolean requested = false;
        /* IRIS_26593_SCENE_SHORT_REQUIREMENT survives submission failure so HDR cannot silently downgrade. */
        volatile boolean sceneRequired = false;
        volatile boolean completed = false;
        volatile long captureStartedTimestampNs = 0L;
        volatile long captureStartedFrameNumber = -1L;
        volatile long resultTimestampNs = 0L;
        long expectedTimestampNs() {
            long resultTs = resultTimestampNs;
            return resultTs > 0L ? resultTs : captureStartedTimestampNs;
        }
        volatile long actualExposureNs = 0L;
        volatile int actualIso = 0;
        volatile double actualEnergy = 0.0;
        double baselineEnergy = 0.0;
    }
    private volatile Motion26486ShortTicket mMotion26486CaptureShortTicket = null;

    /* IRIS_26710_HAL_BASELINED_LONG_EXPOSURE_OWNER
     * Google-2021-style division of labor: highlight-safe NORMAL is independent of one longer RAW
     * used for shadow/body photons. LONG EV is defined relative to the untouched HAL scene baseline,
     * so extra NORMAL underexposure automatically widens NORMAL-to-LONG spacing instead of starving
     * shadows. Motion blur is permitted; the 1/15 integration ceiling remains the physical guard. */
    private static final double MOTION_26710_LONG_MIN_OVER_HAL_EV = 0.50;
    private static final double MOTION_26710_LONG_MAX_OVER_HAL_EV = 2.50;
    private static final long MOTION_26658_LONG_MAX_EXPOSURE_NS = 66_666_667L;
    private static final double MOTION_26658_LONG_MIN_SHUTTER_RATIO = 1.15;
    private static final int MOTION_26505_LONG_FALLBACK_MAX_ISO = 800;
    private static final double MOTION_26505_LONG_MIN_ACTUAL_RATIO = 1.15;
    private static final double MOTION_26505_LONG_REQUEST_TOLERANCE_EV = 0.40;
    private static final String MOTION_26505_LONG_TAG = "IRIS_26505_SHADOW_LONG";

    private static final class Motion26505LongTicket {
        final com.particlesdevs.photoncamera.processing.MotionBatch.ShadowAuxSlot slot;
        final int attempt;
        private final java.util.ArrayDeque<ImageFrame> stagedRaw =
                new java.util.ArrayDeque<>();
        private static final int MAX_STAGED_RAW = 4;
        volatile boolean requested = false;
        volatile boolean completed = false;
        volatile boolean failed = false;
        volatile boolean retired = false;
        volatile String failureReason = "";
        volatile long submittedElapsedMs = 0L;
        volatile long captureStartedTimestampNs = 0L;
        volatile long captureStartedFrameNumber = -1L;
        volatile long resultTimestampNs = 0L;
        volatile long actualExposureNs = 0L;
        volatile int actualIso = 0;
        volatile double actualEnergy = 0.0;
        double baselineEnergy = 0.0;
        long baselineExposureNs = 0L;
        long requestedExposureNs = 0L;
        int requestedIso = 0;
        double requestedRatioMin = 0.0;
        double requestedRatioMax = 0.0;
        double requestedShutterRatio = 0.0;
        double targetDeltaEv = 0.0;
        int requestedAfMode = -1;
        float requestedFocusDistance = Float.NaN;
        String requestedPhysicalCameraId = "";

        Motion26505LongTicket(
                com.particlesdevs.photoncamera.processing.MotionBatch.ShadowAuxSlot slot) {
            this(slot, 1);
        }
        Motion26505LongTicket(
                com.particlesdevs.photoncamera.processing.MotionBatch.ShadowAuxSlot slot,
                int attempt) {
            this.slot = slot;
            this.attempt = Math.max(1, attempt);
        }
        long expectedTimestampNs() {
            if (retired) return 0L;
            return resultTimestampNs > 0L
                    ? resultTimestampNs : captureStartedTimestampNs;
        }
        synchronized void stage(ImageFrame frame) {
            if (frame == null) return;
            if (retired || failed || slot == null || slot.isSealed() || slot.hasFrame()) {
                try { frame.close(); } catch (Throwable ignored) {}
                return;
            }
            while (stagedRaw.size() >= MAX_STAGED_RAW) {
                ImageFrame old = stagedRaw.pollFirst();
                if (old != null) try { old.close(); } catch (Throwable ignored) {}
            }
            stagedRaw.addLast(frame);
        }
        synchronized ImageFrame takeStaged(long timestampNs) {
            if (retired || failed) return null;
            java.util.Iterator<ImageFrame> it = stagedRaw.iterator();
            while (it.hasNext()) {
                ImageFrame frame = it.next();
                if (frame != null && frame.timestamp == timestampNs) {
                    it.remove();
                    return frame;
                }
            }
            return null;
        }
        synchronized int stagedCount() { return stagedRaw.size(); }
        synchronized void closeStaged() {
            while (!stagedRaw.isEmpty()) {
                ImageFrame frame = stagedRaw.pollFirst();
                if (frame != null) try { frame.close(); } catch (Throwable ignored) {}
            }
        }
        synchronized void retire(String reason) {
            retired = true;
            if (failureReason == null || failureReason.isEmpty()) failureReason = reason == null ? "retired" : reason;
            closeStaged();
        }
    }
    private volatile Motion26505LongTicket mMotion26505CaptureLongTicket = null;
    private volatile boolean mMotion26505LongRequested = false;

    /* IRIS_26598_GENERATION_OWNED_NORMAL_TOTAL_CAPTURE
     * 26593 correctly made slider N the exact NORMAL+SHORT+LONG budget, but NORMALs counted at
     * shutter remained in the rolling ring and could be evicted before finalization. 26598 makes
     * every accepted NORMAL a generation-owned slot just like SHORT/LONG: pre-shutter Images are
     * transferred out of the rolling ring, and post-shutter NORMALs require exact timestamp-owned
     * tickets. Super Res consumes the same immutable NORMAL set downstream and never owns capture.
     */
    private static final class Motion26598PreShutterNormals {
        final ArrayList<Image> images = new ArrayList<>();
        final HashMap<Long, TotalCaptureResult> results = new HashMap<>();
        final int ringCountAtPress;
        Motion26598PreShutterNormals(int ringCountAtPress) {
            this.ringCountAtPress = ringCountAtPress;
        }
        void trimToLatest(int target) {
            while (images.size() > target) {
                Image old = images.remove(0);
                if (old != null) {
                    results.remove(old.getTimestamp());
                    try { old.close(); } catch (Throwable ignored) {}
                }
            }
        }
        void closeAll() {
            for (Image image : images) if (image != null) {
                try { image.close(); } catch (Throwable ignored) {}
            }
            images.clear();
            results.clear();
        }
    }

    private static final class Motion26598NormalTopUpTicket {
        final int ordinal;
        final int attempt;
        volatile long submittedElapsedMs = 0L;
        volatile long captureStartedTimestampNs = 0L;
        volatile long captureStartedElapsedMs = 0L;
        volatile long resultCompletedElapsedMs = 0L;
        volatile long resultTimestampNs = 0L;
        volatile boolean completed = false;
        volatile boolean failed = false;
        volatile boolean retired = false;
        volatile String failureReason = "";
        volatile boolean exposureAccepted = false;
        volatile boolean forceManualSensor = false;
        volatile boolean manualSensorRequest = false;
        volatile boolean deterministicExposureFailure = false;
        // C ON only: an explicitly reserved forward HDR exposure, zero for NORMAL.
        final float iris26985CBracketEv;
        volatile TotalCaptureResult result = null;
        private Image rawImage = null;
        Motion26598NormalTopUpTicket(int ordinal) { this(ordinal, 1); }
        Motion26598NormalTopUpTicket(int ordinal, int attempt) { this(ordinal, attempt, 0f); }
        Motion26598NormalTopUpTicket(int ordinal, int attempt, float bracketEv) {
            this.ordinal = ordinal;
            this.attempt = Math.max(1, attempt);
            this.iris26985CBracketEv = bracketEv;
        }
        long iris26985TargetNs(long base) {
            return iris26985CBracketEv == 0f ? base :
                com.hinnka.mycamera.processor.experimentc.lkr2420.Iris26985CHdrAuto.shutterNs(base, iris26985CBracketEv);
        }
        long expectedTimestampNs() {
            if (retired) return 0L;
            return resultTimestampNs > 0L ? resultTimestampNs : captureStartedTimestampNs;
        }
        synchronized boolean offerRaw(Image image) {
            if (image == null || retired || failed || rawImage != null) return false;
            long expected = expectedTimestampNs();
            if (expected <= 0L || image.getTimestamp() != expected) return false;
            rawImage = image;
            return true;
        }
        synchronized boolean awaitsTimestampOwnership() {
            return !retired && !failed && rawImage == null && submittedElapsedMs > 0L
                    && expectedTimestampNs() <= 0L;
        }
        synchronized boolean isReady() {
            return !retired && !failed && completed && exposureAccepted && result != null && rawImage != null
                    && resultTimestampNs > 0L && rawImage.getTimestamp() == resultTimestampNs;
        }
        synchronized Image takeRaw() {
            if (!isReady()) return null;
            Image image = rawImage;
            rawImage = null;
            return image;
        }
        synchronized void closeRaw() {
            if (rawImage != null) {
                try { rawImage.close(); } catch (Throwable ignored) {}
                rawImage = null;
            }
        }
        synchronized void retire(String reason) {
            retired = true;
            if (failureReason == null || failureReason.isEmpty()) failureReason = reason == null ? "retired" : reason;
            closeRaw();
        }
    }

    private static final class Motion26752EarlyNormalRaw {
        final Image image;
        final long stagedElapsedMs;
        Motion26752EarlyNormalRaw(Image image, long stagedElapsedMs) {
            this.image = image;
            this.stagedElapsedMs = stagedElapsedMs;
        }
        void close() {
            if (image != null) try { image.close(); } catch (Throwable ignored) {}
        }
    }

    private static final class Motion26598NormalTopUpTag {
        final Motion26598NormalTopUpTicket ticket;
        Motion26598NormalTopUpTag(Motion26598NormalTopUpTicket ticket) {
            this.ticket = ticket;
        }
        @Override public String toString() {
            return MOTION_26593_NORMAL_TOPUP_TAG + "#" + ticket.ordinal;
        }
    }

    private static final class Iris26983COnOutput {
        final int rawSaver;
        final long captureWallTimeMillis=System.currentTimeMillis();
        final IrisMotionSettings.Snapshot tone;
        final float clipYFloor;
        final boolean highlightCompression,watermark,aspect169,energySaving,superResDenoise;
        Iris26983COnOutput() {
            Settings settings=PhotonCamera.getSettings();
            rawSaver=settings.rawSaver; tone=IrisMotionSettings.current();
            clipYFloor=IrisMotionSettings.EdgeFalseColorTunables.current(tone.edgeFalseColorAllEdges26792).clipZoneYFloor;
            highlightCompression=PreferenceKeys.isHighlightCompressionOn();
            watermark=settings.watermark; aspect169=settings.aspect169; energySaving=settings.energySaving;
            superResDenoise=com.particlesdevs.photoncamera.settings.Iris26995SuperResDenoiseSettings.read(PhotonCamera.getApplicationContextStatic(),PreferenceKeys.getCameraID());
        }
    }

    private static final class Motion26593CapturePlan {
        final int totalTargetFrames;
        final int normalTargetFrames;
        volatile boolean shortExpected;
        final boolean longExpected;
        final Motion26486ShortTicket shortTicket;
        volatile Motion26505LongTicket longTicket;
        volatile TotalCaptureResult normalReferenceResult;
        volatile long normalReferenceTimestampNs;
        final long normalTargetExposureNs;
        final int normalTargetIso;
        /* IRIS_26752_FROZEN_NORMAL_REQUEST_MODE
         * Whether HAL AE already matched the NORMAL target is shutter-time evidence. A later
         * manually-produced top-up result must never mutate retries back to AE_LOCK. */
        final boolean normalTargetMatchedHalAtShutter;
        final double normalTargetEnergy;
        final float normalTargetOffsetEv;
        final long startElapsedMs;
        final long completionTimeoutMs;
        final int normalFramesAtPress;
        final int ringCountAtPress;
        final long cameraHealthGeneration;
        final String physicalCameraId;
        final String reconstructionExperiment26856;
        /* IRIS_26935_FROZEN_B_ON_JPEG_CAPTURE_OWNER: immutable across the
         * capture->processing method boundary and later settings changes. */
        final boolean iris26935BOnJpegAtShutter;
        final Iris26983COnOutput iris26983COnOutput;
        final float[] iris26985CBracketEvs;
        final boolean iris26906BOffAllNormal;
        final boolean alternativeHighlight26912;
        final float previewHighlightP99526912;
        final int frozenAfMode;
        final float frozenFocusDistance;
        final ArrayList<Image> preShutterNormalImages = new ArrayList<>();
        final HashMap<Long, TotalCaptureResult> ownedNormalResults = new HashMap<>();
        final ArrayList<Motion26598NormalTopUpTicket> normalTopUpTickets = new ArrayList<>();
        final java.util.LinkedHashMap<Long, Motion26752EarlyNormalRaw> stagedEarlyTopUpRaws =
                new java.util.LinkedHashMap<>();
        /* IRIS_26670_CAPTURE_TRANSACTION_PREVIEW_RESTORE */
        volatile boolean livePreviewRestoreAttempted = false;
        volatile boolean livePreviewRestoredAfterCaptureLocalRequests = false;

        Motion26593CapturePlan(int totalTargetFrames, int normalTargetFrames,
                boolean shortExpected, boolean longExpected,
                Motion26486ShortTicket shortTicket, Motion26505LongTicket longTicket,
                TotalCaptureResult normalReferenceResult, long normalReferenceTimestampNs,
                long normalTargetExposureNs, int normalTargetIso,
                boolean normalTargetMatchedHalAtShutter, float normalTargetOffsetEv,
                long startElapsedMs, long completionTimeoutMs,
                Motion26598PreShutterNormals preShutter,
                long cameraHealthGeneration, String physicalCameraId,
                String reconstructionExperiment26856,
                boolean iris26935BOnJpegAtShutter,
                Iris26983COnOutput iris26983COnOutput, float[] iris26985CBracketEvs,
                boolean iris26906BOffAllNormal,
                boolean alternativeHighlight26912, float previewHighlightP99526912,
                int frozenAfMode, float frozenFocusDistance) {
            this.totalTargetFrames = totalTargetFrames;
            this.normalTargetFrames = normalTargetFrames;
            this.shortExpected = shortExpected;
            this.longExpected = longExpected;
            this.shortTicket = shortTicket;
            this.longTicket = longTicket;
            this.normalReferenceResult = normalReferenceResult;
            this.normalReferenceTimestampNs = normalReferenceTimestampNs;
            this.normalTargetExposureNs = normalTargetExposureNs;
            this.normalTargetIso = normalTargetIso;
            this.normalTargetMatchedHalAtShutter = normalTargetMatchedHalAtShutter;
            this.normalTargetEnergy = (double) normalTargetExposureNs * (double) normalTargetIso;
            this.normalTargetOffsetEv = normalTargetOffsetEv;
            this.startElapsedMs = startElapsedMs;
            this.completionTimeoutMs = completionTimeoutMs;
            this.normalFramesAtPress = preShutter == null ? 0 : preShutter.images.size();
            this.ringCountAtPress = preShutter == null ? 0 : preShutter.ringCountAtPress;
            this.cameraHealthGeneration = cameraHealthGeneration;
            this.physicalCameraId = physicalCameraId == null ? "" : physicalCameraId;
            this.reconstructionExperiment26856 = reconstructionExperiment26856;
            this.iris26935BOnJpegAtShutter = iris26935BOnJpegAtShutter;
            this.iris26983COnOutput = iris26983COnOutput;
            this.iris26985CBracketEvs = iris26985CBracketEvs.clone();
            this.iris26906BOffAllNormal = iris26906BOffAllNormal;
            this.alternativeHighlight26912 = alternativeHighlight26912;
            this.previewHighlightP99526912 = previewHighlightP99526912;
            this.frozenAfMode = frozenAfMode;
            this.frozenFocusDistance = frozenFocusDistance;
            if (preShutter != null) {
                this.preShutterNormalImages.addAll(preShutter.images);
                this.ownedNormalResults.putAll(preShutter.results);
                preShutter.images.clear();
                preShutter.results.clear();
            }
        }

        synchronized void addTopUpTicket(Motion26598NormalTopUpTicket ticket) {
            if (ticket != null) normalTopUpTickets.add(ticket);
        }
        synchronized boolean containsTopUpTicket(Motion26598NormalTopUpTicket ticket) {
            return ticket != null && normalTopUpTickets.contains(ticket);
        }
        synchronized boolean expectsTopUpRaw(long timestampNs) {
            if (timestampNs <= 0L) return false;
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && !ticket.failed
                        && ticket.expectedTimestampNs() == timestampNs) return true;
            }
            return false;
        }
        synchronized boolean tryOwnTopUpRaw(Image image) {
            if (image == null) return false;
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && ticket.offerRaw(image)) return true;
            }
            return false;
        }
        synchronized boolean stageEarlyTopUpRaw(Image image) {
            if (image == null || image.getTimestamp() <= 0L) return false;
            boolean ownerPending = false;
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && ticket.awaitsTimestampOwnership()) {
                    ownerPending = true;
                    break;
                }
            }
            if (!ownerPending || stagedEarlyTopUpRaws.containsKey(image.getTimestamp())) return false;
            while (stagedEarlyTopUpRaws.size() >= MOTION_26752_EARLY_NORMAL_RAW_LIMIT) {
                java.util.Iterator<Map.Entry<Long, Motion26752EarlyNormalRaw>> it =
                        stagedEarlyTopUpRaws.entrySet().iterator();
                if (!it.hasNext()) break;
                Map.Entry<Long, Motion26752EarlyNormalRaw> oldest = it.next();
                it.remove();
                if (oldest.getValue() != null) oldest.getValue().close();
            }
            stagedEarlyTopUpRaws.put(image.getTimestamp(),
                    new Motion26752EarlyNormalRaw(image, android.os.SystemClock.elapsedRealtime()));
            return true;
        }
        synchronized boolean claimStagedTopUpRaw(
                Motion26598NormalTopUpTicket ticket, long timestampNs) {
            if (ticket == null || timestampNs <= 0L || ticket.retired || ticket.failed) return false;
            Motion26752EarlyNormalRaw staged = stagedEarlyTopUpRaws.remove(timestampNs);
            if (staged == null || staged.image == null) return false;
            if (ticket.offerRaw(staged.image)) return true;
            staged.close();
            return false;
        }
        synchronized void expireStagedTopUpRaw(long timestampNs) {
            Motion26752EarlyNormalRaw staged = stagedEarlyTopUpRaws.get(timestampNs);
            if (staged == null) return;
            long ageMs = android.os.SystemClock.elapsedRealtime() - staged.stagedElapsedMs;
            if (ageMs < MOTION_26752_EARLY_NORMAL_RAW_STAGING_MS) return;
            stagedEarlyTopUpRaws.remove(timestampNs);
            staged.close();
            Log.d(TAG, "IRIS_26752_EARLY_NORMAL_RAW_EXPIRED timestamp=" + timestampNs
                    + " ageMs=" + ageMs + " exactTimestampOwnerNeverArrived=true");
        }
        synchronized void closeStagedEarlyTopUpRaws() {
            for (Motion26752EarlyNormalRaw staged : stagedEarlyTopUpRaws.values()) {
                if (staged != null) staged.close();
            }
            stagedEarlyTopUpRaws.clear();
        }
        synchronized void recordTopUpResult(Motion26598NormalTopUpTicket ticket,
                TotalCaptureResult result) {
            if (ticket == null || result == null || ticket.retired || ticket.failed
                    || !normalTopUpTickets.contains(ticket)) return;
            Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
            if (ts != null && ts > 0L) {
                ownedNormalResults.put(ts, result);
                if (normalReferenceResult == null && ticket.iris26985CBracketEv == 0f) {
                    normalReferenceResult = result;
                    normalReferenceTimestampNs = ts;
                }
            }
        }
        synchronized int normalReadyCount() {
            int count = preShutterNormalImages.size();
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && ticket.isReady()) count++;
            }
            return count;
        }
        synchronized ArrayList<Motion26598NormalTopUpTicket> failedActiveTopUpTickets() {
            ArrayList<Motion26598NormalTopUpTicket> failed = new ArrayList<>();
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && ticket.failed) failed.add(ticket);
            }
            return failed;
        }
        synchronized ArrayList<Motion26598NormalTopUpTicket> activeTopUpTickets() {
            ArrayList<Motion26598NormalTopUpTicket> active = new ArrayList<>();
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired) active.add(ticket);
            }
            return active;
        }
        synchronized Motion26598NormalTopUpTicket deterministicExposureFailure() {
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && ticket.failed
                        && ticket.deterministicExposureFailure) return ticket;
            }
            return null;
        }
        synchronized int normalRetryCount() {
            int retries = 0;
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null) retries = Math.max(retries, ticket.attempt - 1);
            }
            return retries;
        }
        synchronized boolean hasCaptureLocalRequests() {
            return shortExpected || longExpected || !normalTopUpTickets.isEmpty();
        }
        synchronized boolean captureLocalResultsComplete() {
            if (shortExpected && (shortTicket == null || !shortTicket.completed)) return false;
            if (longExpected && (longTicket == null || longTicket.retired
                    || longTicket.failed || !longTicket.completed)) return false;
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && (ticket.failed || !ticket.completed)) return false;
            }
            return true;
        }
        synchronized float iris26985CBracketEv(long timestampNs) {
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null && !ticket.retired && !ticket.failed &&
                        ticket.exposureAccepted && ticket.resultTimestampNs == timestampNs)
                    return ticket.iris26985CBracketEv;
            }
            return 0f;
        }
        synchronized TotalCaptureResult normalResult(long timestampNs) {
            return ownedNormalResults.get(timestampNs);
        }
        synchronized List<Image> takeOwnedNormalImages() {
            closeStagedEarlyTopUpRaws();
            ArrayList<Image> out = new ArrayList<>(normalTargetFrames);
            out.addAll(preShutterNormalImages);
            preShutterNormalImages.clear();
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket == null || ticket.retired) continue;
                Image image = ticket.takeRaw();
                if (image != null) out.add(image);
            }
            out.sort(Comparator.comparingLong(Image::getTimestamp));
            return out;
        }
        synchronized void closeOwnedNormals() {
            for (Image image : preShutterNormalImages) if (image != null) {
                try { image.close(); } catch (Throwable ignored) {}
            }
            preShutterNormalImages.clear();
            for (Motion26598NormalTopUpTicket ticket : normalTopUpTickets) {
                if (ticket != null) ticket.closeRaw();
            }
            closeStagedEarlyTopUpRaws();
            ownedNormalResults.clear();
        }
    }
    private volatile Motion26593CapturePlan mMotion26593CapturePlan = null;

    /* IRIS_26598_ONE_DEEP_DEFERRED_MOTION_SHUTTER
     * Preserve the proven single-active reconstruction rule, but never discard a user shutter
     * intent merely because acquisition/processing is busy. At most one future shutter is latched;
     * additional taps collapse into that one intent and are replayed only on the same live camera
     * generation after the current immutable batch terminates.
     */
    private final java.util.concurrent.atomic.AtomicBoolean mMotion26598DeferredShutter =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private volatile long mMotion26598DeferredGeneration = -1L;
    private volatile String mMotion26598DeferredPhysicalId = "";
    private volatile String mMotion26679DeferredCameraId = "";
    private volatile long mMotion26598DeferredRequestedMs = 0L;
    /* IRIS_26679_SESSION_REBUILD_DEFERRED_SHUTTER
     * Busy-batch deferrals keep the proven same-generation rule. Only a shutter explicitly
     * deferred because the camera session/RAW ring is rebuilding may rebind to a newer health
     * generation, and only while camera mode + physical route are unchanged. */
    private volatile boolean mMotion26679DeferredReadinessOwner = false;
    private volatile boolean mIris26997COnDeferredOwner = false;
    private final ArrayDeque<Long> mMotion26598RetiredNormalTopUpTimestamps = new ArrayDeque<>();
    private static final int MOTION_26598_RETIRED_TOPUP_TIMESTAMP_LIMIT = 64;
    private static final long MOTION_26598_DEFERRED_RING_READY_WAIT_MS = 2000L;
    private static final long MOTION_26679_DEFERRED_CAMERA_READY_WAIT_MS = 4000L;

    private void clearMotion26505LongTicket(
            Motion26505LongTicket ticket, String reason) {
        if (ticket == null) return;
        boolean cleared = false;
        synchronized (mZslBufferLock) {
            if (mMotion26505CaptureLongTicket == ticket) {
                mMotion26505CaptureLongTicket = null;
                cleared = true;
            }
        }
        Log.d(TAG, "IRIS_26505_LONG_TICKET_CLEAR"
                + " reason=" + reason
                + " cleared=" + cleared
                + " slotHasFrame=" + (ticket.slot != null && ticket.slot.hasFrame())
                + " slotSealed=" + (ticket.slot != null && ticket.slot.isSealed()));
    }

    /* IRIS_26490_GENERATION_OWNED_SHORT_TICKET_LIFETIME
     * Keep the one outstanding short ticket reachable until exact RAW delivery or terminal
     * cleanup. Identity-checked clearing prevents an older callback from clearing a newer shot.
     */
    private void clearMotion26490CaptureShortTicket(
            Motion26486ShortTicket ticket, String reason) {
        if (ticket == null) return;
        boolean cleared = false;
        synchronized (mZslBufferLock) {
            if (mMotion26486CaptureShortTicket == ticket) {
                mMotion26486CaptureShortTicket = null;
                cleared = true;
            }
        }
        Log.d(TAG, "IRIS_26490_SHORT_TICKET_RELEASE"
                + " cleared=" + cleared
                + " reason=" + reason
                + " startedTimestamp=" + ticket.captureStartedTimestampNs
                + " resultTimestamp=" + ticket.resultTimestampNs
                + " slotHasFrame=" + ticket.slot.hasFrame()
                + " slotSealed=" + ticket.slot.isSealed());
    }

    private void removeMotion26490ExactShortFromNormalRing(long timestampNs) {
        if (timestampNs <= 0L) return;
        synchronized (mZslBufferLock) {
            java.util.Iterator<Image> it = mZslRingBuffer.iterator();
            while (it.hasNext()) {
                Image candidate = it.next();
                if (candidate != null && candidate.getTimestamp() == timestampNs) {
                    it.remove();
                    try { candidate.close(); } catch (Throwable ignored) {}
                }
            }
        }
    }

    /* IRIS_26598_PRE_SHUTTER_NORMAL_OWNERSHIP_TRANSFER
     * Snapshot the newest exact shutter-exposure NORMALs before any post-shutter role can mutate
     * the rolling ring. Selected Images are removed from the ring without closing; every other
     * acquired ring Image is closed immediately so ImageReader headroom is available for the exact
     * missing NORMAL/SHORT/LONG requests.
     */
    private Motion26598PreShutterNormals freezeMotion26598PreShutterNormals(
            @NonNull TotalCaptureResult normalReferenceResult, int maxNormals,
            boolean cOn, long targetNs, int targetIso, boolean confirmedFallback) {
        synchronized (mZslBufferLock) {
            final int ringCount = mZslRingBuffer.size();
            Motion26598PreShutterNormals snapshot = new Motion26598PreShutterNormals(ringCount);
            ArrayList<Image> eligible = new ArrayList<>();
            HashMap<Long, TotalCaptureResult> eligibleResults = new HashMap<>();
            for (Image image : mZslRingBuffer) {
                if (image == null) continue;
                TotalCaptureResult result = mZslResultMap.get(image.getTimestamp());
                if (result == null || result.getRequest() == null) continue;
                Object tag = result.getRequest().getTag();
                if (MOTION_26480_SHORT_TAG.equals(tag) || MOTION_26505_LONG_TAG.equals(tag)
                        || tag instanceof Motion26598NormalTopUpTag) continue;
                if (cOn) {
                    Long resultTs=result.get(CaptureResult.SENSOR_TIMESTAMP);
                    if(resultTs==null || resultTs!=image.getTimestamp() ||
                            !iris26996CSameRequestGeometry(result.getRequest(),normalReferenceResult.getRequest()) ||
                            !iris26985PhysicalPairMatches(result,physicalID,targetNs,targetIso)) continue;
                    if(!confirmedFallback && iris26983DispatchOwnsManualPreview() &&
                            !iris26983DispatchExactBManualFrame(result)) continue;
                } else {
                    if (!motionExposurePairMatches(result, normalReferenceResult)) continue;
                    if (iris26983DispatchOwnsManualPreview() && !iris26983DispatchExactBManualFrame(result))
                        continue;  // 70ms HAL cannot masquerade as 100ms low-ISO B RAW
                }
                eligible.add(image);
                eligibleResults.put(image.getTimestamp(), result);
            }
            int keepFrom = Math.max(0, eligible.size() - Math.max(0, maxNormals));
            java.util.HashSet<Image> keep = new java.util.HashSet<>();
            for (int i = keepFrom; i < eligible.size(); i++) keep.add(eligible.get(i));
            java.util.Iterator<Image> it = mZslRingBuffer.iterator();
            while (it.hasNext()) {
                Image image = it.next();
                it.remove();
                if (image != null && keep.contains(image)) {
                    snapshot.images.add(image);
                    TotalCaptureResult result = eligibleResults.get(image.getTimestamp());
                    if (result != null) snapshot.results.put(image.getTimestamp(), result);
                } else if (image != null) {
                    try { image.close(); } catch (Throwable ignored) {}
                }
            }
            Log.i(TAG, "IRIS_26598_PRE_SHUTTER_NORMALS_OWNED ringAtPress=" + ringCount
                    + " eligibleAtPress=" + eligible.size()
                    + " ownedAtPress=" + snapshot.images.size()
                    + " maxProvisional=" + maxNormals
                    + " rollingRingRemaining=" + mZslRingBuffer.size());
            return snapshot;
        }
    }

    private int countMotion26593NormalFrames(Motion26593CapturePlan plan) {
        return plan == null ? 0 : plan.normalReadyCount();
    }

    private long motion26593CompletionTimeoutMs(int missingNormals, long normalExposureNs,
            boolean auxiliaryExpected) {
        /* IRIS_26598_COMPLETION_WATCHDOG_NOT_CADENCE_OWNER
         * The watchdog is only a terminal failure bound; successful capture completes immediately
         * when all exact owned slots arrive. Any post-shutter role gets the already-established
         * 3.5 s maximum rather than assuming preview cadence can deliver a RAW burst in 1.4 s.
         */
        if (iris26983COnSelected()) return Iris26983COnCaptureSafety.completionTimeoutMs(
                missingNormals,normalExposureNs,auxiliaryExpected);
        if (iris26871BExposureSelected()) {
            return Iris26910CaptureSafety.completionTimeoutMs(
                    missingNormals, normalExposureNs, auxiliaryExpected);
        }
        if (missingNormals > 0 || auxiliaryExpected) return MOTION_26593_MAX_CAPTURE_COMPLETION_MS;
        return MOTION_26593_MIN_CAPTURE_COMPLETION_MS;
    }

    private void rememberMotion26598RetiredNormalTopUpTimestamp(long timestampNs) {
        if (timestampNs <= 0L) return;
        synchronized (mZslBufferLock) {
            if (!mMotion26598RetiredNormalTopUpTimestamps.contains(timestampNs)) {
                mMotion26598RetiredNormalTopUpTimestamps.addLast(timestampNs);
            }
            while (mMotion26598RetiredNormalTopUpTimestamps.size()
                    > MOTION_26598_RETIRED_TOPUP_TIMESTAMP_LIMIT) {
                mMotion26598RetiredNormalTopUpTimestamps.pollFirst();
            }
        }
    }

    private boolean isMotion26598RetiredNormalTopUpTimestamp(long timestampNs) {
        synchronized (mZslBufferLock) {
            return mMotion26598RetiredNormalTopUpTimestamps.contains(timestampNs);
        }
    }

    private void rememberMotion26598PlanTopUpTimestamps(Motion26593CapturePlan plan) {
        if (plan == null) return;
        synchronized (plan) {
            for (Motion26598NormalTopUpTicket ticket : plan.normalTopUpTickets) {
                if (ticket == null) continue;
                rememberMotion26598RetiredNormalTopUpTimestamp(ticket.captureStartedTimestampNs);
                rememberMotion26598RetiredNormalTopUpTimestamp(ticket.resultTimestampNs);
            }
        }
    }

    private void latchMotion26598DeferredShutter(String busyReason) {
        boolean first = mMotion26598DeferredShutter.compareAndSet(false, true);
        if (first) {
            mMotion26598DeferredGeneration = mIris26548CameraHealthGeneration;
            mMotion26598DeferredPhysicalId = physicalID == null ? "" : physicalID;
            String configuredCameraId = PhotonCamera.getSettings().mCameraID;
            mMotion26679DeferredCameraId = configuredCameraId == null ? "" : configuredCameraId;
            mMotion26598DeferredRequestedMs = android.os.SystemClock.elapsedRealtime();
            mMotion26679DeferredReadinessOwner = "CAMERA_SESSION_REBUILD".equals(busyReason)
                    || "RAW_BUFFER_PREPARING".equals(busyReason);
            mIris26997COnDeferredOwner = mMotion26679DeferredReadinessOwner && iris26983COnSelected();
        }
        Log.i(TAG, "IRIS_26598_DEFERRED_SHUTTER_LATCHED first=" + first
                + " collapsed=" + (!first)
                + " busyReason=" + busyReason
                + " readinessOwner=" + mMotion26679DeferredReadinessOwner
                + " generation=" + mMotion26598DeferredGeneration
                + " physicalId=" + mMotion26598DeferredPhysicalId
                + " cameraId=" + mMotion26679DeferredCameraId
                + " inFlight=" + mMotion26486InFlightBatches.get()
                + " acquiring=" + mZslCapturing);
    }

    private void scheduleMotion26598DeferredShutterReplay(String source) {
        if (!mMotion26598DeferredShutter.get()) return;
        final Handler handler = mBackgroundHandler;
        if (handler == null) {
            if (mMotion26598DeferredShutter.compareAndSet(true, false)) {
                mMotion26679DeferredReadinessOwner = false;
                iris26679RejectShutter("DEFERRED_NO_BACKGROUND_HANDLER",
                        "Camera is temporarily unavailable");
            }
            return;
        }
        final long replayStartMs = android.os.SystemClock.elapsedRealtime();
        handler.post(() -> replayMotion26598DeferredShutter(source, replayStartMs));
    }

    private void replayMotion26598DeferredShutter(String source, long replayStartMs) {
        if (!mMotion26598DeferredShutter.get()) return;
        if (mZslCapturing || mMotion26486InFlightBatches.get() > 0) return;

        final long now = android.os.SystemClock.elapsedRealtime();
        final long waitedSincePress = Math.max(0L, now - mMotion26598DeferredRequestedMs);
        boolean sameGeneration = mMotion26598DeferredGeneration == mIris26548CameraHealthGeneration;
        final boolean samePhysical = Objects.equals(mMotion26598DeferredPhysicalId,
                physicalID == null ? "" : physicalID);
        final String configuredCameraId = PhotonCamera.getSettings().mCameraID == null
                ? "" : PhotonCamera.getSettings().mCameraID;
        final boolean sameCamera = Objects.equals(mMotion26679DeferredCameraId, configuredCameraId);
        final boolean sameMode = PhotonCamera.getSettings().selectedMode == CameraMode.MOTION;

        if (!sameMode || !sameCamera || !samePhysical || !mIris26555RawStreamAvailable ||
                (mMotion26679DeferredReadinessOwner && mIris26997COnDeferredOwner!=iris26983COnSelected())) {
            if (mMotion26598DeferredShutter.compareAndSet(true, false)) {
                mMotion26679DeferredReadinessOwner = false;
                Log.w(TAG, "IRIS_26679_DEFERRED_SHUTTER_CANCELED source=" + source
                        + " samePhysical=" + samePhysical + " sameCamera=" + sameCamera
                        + " sameMode=" + sameMode + " rawAvailable=" + mIris26555RawStreamAvailable);
                iris26679RejectShutter("DEFERRED_CAMERA_ROUTE_CHANGED",
                        "Queued Motion capture canceled after camera change");
            }
            return;
        }

        if (!sameGeneration) {
            if (mMotion26679DeferredReadinessOwner
                    && waitedSincePress < MOTION_26679_DEFERRED_CAMERA_READY_WAIT_MS) {
                Log.i(TAG, "IRIS_26679_DEFERRED_SHUTTER_GENERATION_REBOUND old="
                        + mMotion26598DeferredGeneration + " new=" + mIris26548CameraHealthGeneration
                        + " physicalId=" + mMotion26598DeferredPhysicalId);
                mMotion26598DeferredGeneration = mIris26548CameraHealthGeneration;
                sameGeneration = true;
            } else {
                if (mMotion26598DeferredShutter.compareAndSet(true, false)) {
                    mMotion26679DeferredReadinessOwner = false;
                    iris26679RejectShutter("DEFERRED_GENERATION_CHANGED",
                            "Queued Motion capture canceled after camera change");
                }
                return;
            }
        }

        final boolean sessionReady = iris26679MotionSessionReadyForShutter() &&
                (!mIris26997COnDeferredOwner || iris26997COnConfirmedAtShutter()!=null);
        if (!sessionReady) {
            if (mMotion26679DeferredReadinessOwner
                    && waitedSincePress < MOTION_26679_DEFERRED_CAMERA_READY_WAIT_MS
                    && mBackgroundHandler != null) {
                mBackgroundHandler.postDelayed(
                        () -> replayMotion26598DeferredShutter(source, replayStartMs), 50L);
            } else if (mMotion26598DeferredShutter.compareAndSet(true, false)) {
                mMotion26679DeferredReadinessOwner = false;
                Log.w(TAG, "IRIS_26679_DEFERRED_SHUTTER_SESSION_TIMEOUT source=" + source
                        + " waitedSincePressMs=" + waitedSincePress);
                iris26679RejectShutter("DEFERRED_SESSION_TIMEOUT",
                        "Camera is still preparing");
            }
            return;
        }

        if (!iris26997COnCanTopUpWithoutRing() &&
                (iris26555PreviewOnlyRecoveryActive() || !iris26555MotionZslReady())) {
            final long maxWait = mMotion26679DeferredReadinessOwner
                    ? MOTION_26679_DEFERRED_CAMERA_READY_WAIT_MS
                    : MOTION_26598_DEFERRED_RING_READY_WAIT_MS;
            if (waitedSincePress < maxWait && mBackgroundHandler != null) {
                mBackgroundHandler.postDelayed(
                        () -> replayMotion26598DeferredShutter(source, replayStartMs), 50L);
            } else if (mMotion26598DeferredShutter.compareAndSet(true, false)) {
                mMotion26679DeferredReadinessOwner = false;
                Log.w(TAG, "IRIS_26598_DEFERRED_SHUTTER_BUFFER_TIMEOUT source=" + source
                        + " waitedSincePressMs=" + waitedSincePress);
                iris26679RejectShutter("DEFERRED_RAW_BUFFER_TIMEOUT",
                        "Motion RAW buffer is still preparing");
            }
            return;
        }

        if (!mMotion26598DeferredShutter.compareAndSet(true, false)) return;
        mMotion26679DeferredReadinessOwner = false;
        Log.i(TAG, "IRIS_26598_DEFERRED_SHUTTER_REPLAY source=" + source
                + " waitedSincePressMs=" + waitedSincePress
                + " generation=" + mIris26548CameraHealthGeneration
                + " exactNormalShortLongBudget=true");
        captureStillPicture();
    }

    private void clearMotion26593CapturePlan(Motion26593CapturePlan plan, String reason) {
        if (plan == null) return;
        rememberMotion26598PlanTopUpTimestamps(plan);
        boolean cleared = false;
        synchronized (mZslBufferLock) {
            if (mMotion26593CapturePlan == plan) {
                mMotion26593CapturePlan = null;
                cleared = true;
            }
        }
        Log.i(TAG, "IRIS_26593_CAPTURE_PLAN_RELEASE reason=" + reason
                + " cleared=" + cleared
                + " totalTarget=" + plan.totalTargetFrames
                + " normalTarget=" + plan.normalTargetFrames
                + " normalAtPress=" + plan.normalFramesAtPress
                + " shortExpected=" + plan.shortExpected
                + " longExpected=" + plan.longExpected);
    }

    private void failMotion26593CapturePlan(Motion26593CapturePlan plan, String reason,
            String userMessage) {
        if (plan == null) return;
        boolean shortWasPresent = plan.shortTicket.slot.hasFrame();
        boolean longWasPresent = plan.shortTicket.slot.shadowAuxSlot.hasFrame();
        plan.shortTicket.slot.sealAndClose();
        plan.shortTicket.closeStaged();
        if (plan.longTicket != null) plan.longTicket.closeStaged();
        plan.closeOwnedNormals();
        clearMotion26490CaptureShortTicket(plan.shortTicket, "26593_" + reason);
        if (plan.longTicket != null) clearMotion26505LongTicket(plan.longTicket, "26593_" + reason);
        clearMotion26593CapturePlan(plan, reason);
        com.particlesdevs.photoncamera.util.MotionTrace.finish(
                mMotionDiagnosticShotId, "IRIS_26593_" + reason,
                "totalTarget=" + plan.totalTargetFrames
                        + " normalTarget=" + plan.normalTargetFrames
                        + " shortExpected=" + plan.shortExpected
                        + " shortPresentBeforeClose=" + shortWasPresent
                        + " longExpected=" + plan.longExpected
                        + " longPresentBeforeClose=" + longWasPresent
                        + " normalRetryCount=" + plan.normalRetryCount()
                        + " longAttempt=" + (plan.longTicket == null ? 0 : plan.longTicket.attempt)
                        + " longFailure=" + (plan.longTicket == null ? "" : plan.longTicket.failureReason));
        recoverMotionCaptureAfterEarlyExit("IRIS_26593_" + reason, userMessage);
    }

    /* IRIS_26598_EXPLICIT_GENERATION_OWNED_NORMAL_TOPUP
     * Each missing NORMAL is its own immutable ticket. Camera2 onCaptureStarted/result/Image
     * sensor timestamp equality is the identity authority, exactly like SHORT/LONG. The preview
     * repeating request is never mutated and unrelated post-shutter RAWs never satisfy the plan.
     */
    private CaptureRequest buildMotion26724NormalTopUpRequest(
            @NonNull Motion26593CapturePlan plan,
            @NonNull Motion26598NormalTopUpTicket ticket) throws CameraAccessException {
        boolean manual = false;
        int[] caps = mCameraCharacteristics == null ? null
                : mCameraCharacteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (caps != null) for (int c : caps) {
            if (c == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) {
                manual = true; break;
            }
        }
        Boolean aeLockAvailable = mCameraCharacteristics == null ? null
                : mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE);
        final boolean halEquivalent = Boolean.TRUE.equals(aeLockAvailable)
                && plan.normalTargetMatchedHalAtShutter;
        if (!manual && !Boolean.TRUE.equals(aeLockAvailable)) {
            throw new IllegalStateException("NORMAL_TOPUP_SENSOR_CONTROL_UNAVAILABLE");
        }
        CaptureRequest.Builder b = mCameraDevice.createCaptureRequest(
                CameraDevice.TEMPLATE_STILL_CAPTURE);
        b.addTarget(mImageReaderRaw.getSurface());
        b.setTag(new Motion26598NormalTopUpTag(ticket));
        if (plan.frozenAfMode >= 0) b.set(CaptureRequest.CONTROL_AF_MODE, plan.frozenAfMode);
        if (Float.isFinite(plan.frozenFocusDistance) && plan.frozenFocusDistance >= 0.0f) {
            try { b.set(CaptureRequest.LENS_FOCUS_DISTANCE, plan.frozenFocusDistance); }
            catch (IllegalArgumentException ignored) {}
        }
        final boolean useManualSensor = manual && (ticket.forceManualSensor || !halEquivalent);
        if(ticket.iris26985CBracketEv!=0f && !useManualSensor)
            throw new IllegalStateException("26985 C bracket manual sensor unavailable");
        ticket.manualSensorRequest = useManualSensor;
        if (halEquivalent && !ticket.forceManualSensor) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            b.set(CaptureRequest.CONTROL_AE_LOCK, true);
        } else if (useManualSensor) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, ticket.iris26985TargetNs(plan.normalTargetExposureNs));
            b.set(CaptureRequest.SENSOR_SENSITIVITY, plan.normalTargetIso);
        } else {
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            b.set(CaptureRequest.CONTROL_AE_LOCK, true);
        }
        try { VendorTagUtils.builderSessionApply(
                b, true, useMaximumResolutionKey, plan.physicalCameraId); }
        catch (Throwable e) {
            Log.w(TAG, "IRIS_26724 normal attempt vendor tags skipped "
                    + e.getClass().getSimpleName());
        }
        ticket.submittedElapsedMs = android.os.SystemClock.elapsedRealtime();
        return b.build();
    }

    private void markMotion26724NormalAttemptFailed(
            @NonNull Motion26598NormalTopUpTicket ticket, String reason, long timestampNs) {
        if (timestampNs > 0L) rememberMotion26598RetiredNormalTopUpTimestamp(timestampNs);
        rememberMotion26598RetiredNormalTopUpTimestamp(ticket.captureStartedTimestampNs);
        rememberMotion26598RetiredNormalTopUpTimestamp(ticket.resultTimestampNs);
        ticket.completed = true;
        ticket.failed = true;
        ticket.failureReason = reason == null ? "UNKNOWN" : reason;
        /* IRIS_26769_MANUAL_EXACT_FAILURE_IS_DETERMINISTIC */
        ticket.deterministicExposureFailure = "EXPOSURE_REJECTED".equals(ticket.failureReason)
                && ticket.manualSensorRequest;
        ticket.closeRaw();
    }

    private CameraCaptureSession.CaptureCallback motion26724NormalTopUpCallback(
            @NonNull Motion26593CapturePlan plan) {
        return new CameraCaptureSession.CaptureCallback() {
            private Motion26598NormalTopUpTicket ticketFor(CaptureRequest request) {
                Object tag = request == null ? null : request.getTag();
                return tag instanceof Motion26598NormalTopUpTag
                        ? ((Motion26598NormalTopUpTag) tag).ticket : null;
            }
            @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,
                    @NonNull CaptureRequest request, long timestamp, long frameNumber) {
                Motion26598NormalTopUpTicket ticket = ticketFor(request);
                if (ticket == null || !plan.containsTopUpTicket(ticket)) return;
                if (ticket.retired || mMotion26593CapturePlan != plan) {
                    rememberMotion26598RetiredNormalTopUpTimestamp(timestamp);
                    return;
                }
                ticket.captureStartedTimestampNs = timestamp;
                ticket.captureStartedElapsedMs = android.os.SystemClock.elapsedRealtime();
                boolean iris26752EarlyRawClaimed = plan.claimStagedTopUpRaw(ticket, timestamp);
                Log.i(TAG, "IRIS_26724_NORMAL_ATTEMPT_STARTED slot=" + ticket.ordinal
                        + " attempt=" + ticket.attempt + " sensorTimestamp=" + timestamp
                        + " frameNumber=" + frameNumber
                        + " earlyRawClaimed=" + iris26752EarlyRawClaimed);
            }
            @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                    @NonNull CaptureRequest request, @NonNull TotalCaptureResult result) {
                Motion26598NormalTopUpTicket ticket = ticketFor(request);
                if (ticket == null || !plan.containsTopUpTicket(ticket)) return;
                Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
                if (ticket.retired || mMotion26593CapturePlan != plan) {
                    if (ts != null) rememberMotion26598RetiredNormalTopUpTimestamp(ts);
                    rememberMotion26598RetiredNormalTopUpTimestamp(ticket.captureStartedTimestampNs);
                    ticket.closeRaw();
                    return;
                }
                ticket.completed = true;
                ticket.resultCompletedElapsedMs = android.os.SystemClock.elapsedRealtime();
                ticket.result = result;
                if (ts == null || ts <= 0L) {
                    markMotion26724NormalAttemptFailed(ticket, "MISSING_SENSOR_TIMESTAMP", 0L);
                    return;
                }
                ticket.resultTimestampNs = ts;
                boolean iris26752ResultEarlyRawClaimed = plan.claimStagedTopUpRaw(ticket, ts);
                if (iris26752ResultEarlyRawClaimed) {
                    Log.i(TAG, "IRIS_26752_EARLY_NORMAL_RAW_CLAIMED_BY_RESULT slot="
                            + ticket.ordinal + " attempt=" + ticket.attempt
                            + " sensorTimestamp=" + ts);
                }
                if (ticket.captureStartedTimestampNs > 0L
                        && ticket.captureStartedTimestampNs != ts) {
                    markMotion26724NormalAttemptFailed(ticket, "TIMESTAMP_MISMATCH", ts);
                    Log.e(TAG, "IRIS_26724_NORMAL_ATTEMPT_TIMESTAMP_MISMATCH slot="
                            + ticket.ordinal + " attempt=" + ticket.attempt
                            + " started=" + ticket.captureStartedTimestampNs + " result=" + ts);
                    return;
                }
                ticket.exposureAccepted = motion26713ResultMatchesTarget(
                        result, ticket.iris26985TargetNs(plan.normalTargetExposureNs), plan.normalTargetIso,
                        plan.iris26906BOffAllNormal,plan.iris26983COnOutput!=null);
                if (plan.iris26983COnOutput != null) {
                    ticket.exposureAccepted = iris26985PhysicalPairMatches(result,plan.physicalCameraId,
                            ticket.iris26985TargetNs(plan.normalTargetExposureNs),plan.normalTargetIso);
                }
                if (!ticket.exposureAccepted) {
                    markMotion26724NormalAttemptFailed(ticket, "EXPOSURE_REJECTED", ts);
                    Long iris26725ActualExposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer iris26725ActualIso = result.get(CaptureResult.SENSOR_SENSITIVITY);
                    double iris26725DeltaEv = Double.NaN;
                    if (iris26725ActualExposureNs != null && iris26725ActualExposureNs > 0L
                            && iris26725ActualIso != null && iris26725ActualIso > 0) {
                        double iris26725ActualEnergy = (double) iris26725ActualExposureNs
                                * (double) iris26725ActualIso;
                        double iris26725TargetEnergy = (double) plan.normalTargetExposureNs
                                * (double) plan.normalTargetIso;
                        iris26725DeltaEv = Math.log(iris26725ActualEnergy / iris26725TargetEnergy)
                                / Math.log(2.0);
                    }
                    Log.w(TAG, "IRIS_26724_NORMAL_ATTEMPT_EXPOSURE_REJECTED slot="
                            + ticket.ordinal + " attempt=" + ticket.attempt
                            + " sensorTimestamp=" + ts + " frozenExposureRequired=true"
                            + " requestMode=" + (ticket.manualSensorRequest ? "MANUAL_SENSOR" : "AE_LOCK")
                            + " targetExposureNs=" + plan.normalTargetExposureNs
                            + " targetIso=" + plan.normalTargetIso
                            + " actualExposureNs=" + iris26725ActualExposureNs
                            + " actualIso=" + iris26725ActualIso
                            + " deltaEv=" + iris26725DeltaEv
                            + " deterministic=" + ticket.deterministicExposureFailure);
                    if (isMotion26725GooglePixelCompatibilityRoute()) {
                        com.particlesdevs.photoncamera.util.MotionTrace.state(
                                mMotionDiagnosticShotId, "IRIS_26725_GOOGLE_EXPOSURE_REJECTED",
                                "slot=" + ticket.ordinal + " attempt=" + ticket.attempt
                                        + " requestMode=" + (ticket.manualSensorRequest
                                            ? "MANUAL_SENSOR" : "AE_LOCK")
                                        + " targetExposureNs=" + plan.normalTargetExposureNs
                                        + " targetIso=" + plan.normalTargetIso
                                        + " actualExposureNs=" + iris26725ActualExposureNs
                                        + " actualIso=" + iris26725ActualIso
                                        + " deltaEv=" + iris26725DeltaEv
                                        + " deterministic=" + ticket.deterministicExposureFailure);
                    }
                    return;
                }
                plan.recordTopUpResult(ticket, result);
                synchronized (mZslBufferLock) {
                    mZslResultMap.put(ts, result);
                    while (mZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                        Long oldest = Collections.min(mZslResultMap.keySet());
                        mZslResultMap.remove(oldest);
                    }
                }
                Log.i(TAG, "IRIS_26724_NORMAL_ATTEMPT_RESULT_ACCEPTED slot=" + ticket.ordinal
                        + " attempt=" + ticket.attempt + " sensorTimestamp=" + ts
                        + " exposureNs=" + result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                        + " iso=" + result.get(CaptureResult.SENSOR_SENSITIVITY));
            }
            @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                    @NonNull CaptureRequest request,
                    @NonNull android.hardware.camera2.CaptureFailure failure) {
                Motion26598NormalTopUpTicket ticket = ticketFor(request);
                if (ticket == null || !plan.containsTopUpTicket(ticket)) return;
                markMotion26724NormalAttemptFailed(
                        ticket, "CAPTURE_FAILED_" + failure.getReason(), 0L);
                Log.w(TAG, "IRIS_26724_NORMAL_ATTEMPT_FAILED slot=" + ticket.ordinal
                        + " attempt=" + ticket.attempt + " reason=" + failure.getReason());
            }
        };
    }

    /* IRIS_26724_RETRYABLE_NORMAL_LOGICAL_SLOTS
     * Initial post-shutter NORMAL completion remains one Camera2 burst. A failed attempt no longer
     * destroys the logical slot: pollMotion26593CapturePlan retires it and submits a fresh exact
     * request for the same ordinal until the original generation deadline expires. */
    private boolean submitMotion26593MissingNormals(
            @NonNull Motion26593CapturePlan plan, int missingNormals) {
        if (missingNormals <= 0) return true;
        if (mCameraDevice == null || mCaptureSession == null || mImageReaderRaw == null
                || mBackgroundHandler == null || plan.normalTargetExposureNs <= 0L
                || plan.normalTargetIso <= 0) return false;
        ArrayList<CaptureRequest> requests = new ArrayList<>(missingNormals);
        ArrayList<Motion26598NormalTopUpTicket> tickets = new ArrayList<>(missingNormals);
        try {
            for (int i = 0; i < missingNormals; i++) {
                int bracketIndex = i - (missingNormals - plan.iris26985CBracketEvs.length);
                float bracketEv = bracketIndex >= 0 ? plan.iris26985CBracketEvs[bracketIndex] : 0f;
                Motion26598NormalTopUpTicket ticket = new Motion26598NormalTopUpTicket(i, 1, bracketEv);
                /* IRIS_26906_B_OFF_FIRST_TOPUP_EXACT_SENSOR
                 * The 26905 failed first shutter first tried AE_LOCK and produced ISO144
                 * against frozen ISO139 (0.05098EV, rejected). For B OFF NORMAL-only,
                 * prefer the existing exact manual sensor request on the FIRST attempt,
                 * when the physical camera advertises MANUAL_SENSOR. Preserve original
                 * unchanged A/B-ON behavior and the fail-closed exposure validator.
                 * This avoids one known unnecessary retry; it does not establish that
                 * reader backpressure/capture failure has been completely solved.
                 */
                ticket.forceManualSensor = plan.iris26906BOffAllNormal || ticket.iris26985CBracketEv != 0f;
                plan.addTopUpTicket(ticket);
                tickets.add(ticket);
                requests.add(buildMotion26724NormalTopUpRequest(plan, ticket));
            }
            mCaptureSession.captureBurst(requests, motion26724NormalTopUpCallback(plan),
                    mBackgroundHandler);
            Log.i(TAG, "IRIS_26724_NORMAL_INITIAL_BURST_SUBMITTED count=" + missingNormals
                    + " exposureNs=" + plan.normalTargetExposureNs + " iso=" + plan.normalTargetIso
                    + " requestModeFrozenAtShutter="
                    + (plan.normalTargetMatchedHalAtShutter ? "AE_LOCK" : "MANUAL_WHEN_AVAILABLE")
                    + " previewRepeatingRequestMutated=false logicalSlotsRetryable=true");
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException e) {
            if (tickets.isEmpty()) return false;
            for (Motion26598NormalTopUpTicket ticket : tickets) {
                if (!ticket.isReady()) markMotion26724NormalAttemptFailed(
                        ticket, "SUBMIT_EXCEPTION_" + e.getClass().getSimpleName(), 0L);
            }
            Log.w(TAG, "IRIS_26724_NORMAL_INITIAL_SUBMIT_RETRYABLE count=" + missingNormals
                    + " reason=" + e.getClass().getSimpleName());
            return true;
        }
    }

    private boolean submitMotion26724ReplacementNormalAttempt(
            @NonNull Motion26593CapturePlan plan,
            @NonNull Motion26598NormalTopUpTicket failedTicket) {
        if (mCameraDevice == null || mCaptureSession == null || mImageReaderRaw == null
                || mBackgroundHandler == null) return false;
        failedTicket.retire("REPLACED");
        rememberMotion26598RetiredNormalTopUpTimestamp(failedTicket.captureStartedTimestampNs);
        rememberMotion26598RetiredNormalTopUpTimestamp(failedTicket.resultTimestampNs);
        Motion26598NormalTopUpTicket replacement = new Motion26598NormalTopUpTicket(
                failedTicket.ordinal, failedTicket.attempt + 1, failedTicket.iris26985CBracketEv);
        replacement.forceManualSensor = failedTicket.forceManualSensor;
        final boolean iris26769AeLockManualFallback =
                "EXPOSURE_REJECTED".equals(failedTicket.failureReason)
                        && !failedTicket.manualSensorRequest
                        && motion26713ManualSensorAvailable();
        if (iris26769AeLockManualFallback) {
            /* IRIS_26769_AE_LOCK_TO_MANUAL_EXACT
             * Keep the strict exposure window. Retire one stable AE_LOCK mismatch, then request the
             * exact frozen exposure/ISO with AE_OFF on any MANUAL_SENSOR device within the same
             * immutable slot/generation/deadline. */
            replacement.forceManualSensor = true;
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26769_AE_LOCK_TO_MANUAL_EXACT",
                    "slot=" + replacement.ordinal + " previousAttempt=" + failedTicket.attempt
                            + " replacementAttempt=" + replacement.attempt
                            + " targetExposureNs=" + plan.normalTargetExposureNs
                            + " targetIso=" + plan.normalTargetIso
                            + " exposureWindowUnchanged=true deadlineReset=false");
        }
        plan.addTopUpTicket(replacement);
        try {
            CaptureRequest request = buildMotion26724NormalTopUpRequest(plan, replacement);
            mCaptureSession.capture(request, motion26724NormalTopUpCallback(plan), mBackgroundHandler);
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26724_NORMAL_SLOT_RETRY",
                    "slot=" + replacement.ordinal + " attempt=" + replacement.attempt
                            + " previousFailure=" + failedTicket.failureReason
                            + " deadlineReset=false");
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException e) {
            markMotion26724NormalAttemptFailed(
                    replacement, "SUBMIT_EXCEPTION_" + e.getClass().getSimpleName(), 0L);
            Log.w(TAG, "IRIS_26724_NORMAL_REPLACEMENT_SUBMIT_FAILED slot="
                    + replacement.ordinal + " attempt=" + replacement.attempt
                    + " reason=" + e.getClass().getSimpleName());
            return true;
        }
    }

    private void markMotion26724StalledNormalAttempts(@NonNull Motion26593CapturePlan plan) {
        long now = android.os.SystemClock.elapsedRealtime();
        for (Motion26598NormalTopUpTicket ticket : plan.activeTopUpTickets()) {
            if (ticket == null || ticket.failed || ticket.retired || ticket.isReady()
                    || ticket.submittedElapsedMs <= 0L) continue;
            // A queued Camera2 burst entry is not timed from submission: a
            // 100ms sensor plus the HAL's startup/reader queue can take >900ms
            // before the SECOND logical ticket even starts. Retiring all eight
            // creates an unbounded retry storm and makes the shot time out.
            long progressMs = ticket.completed ? ticket.resultCompletedElapsedMs
                    : ticket.captureStartedElapsedMs;
            if (progressMs <= 0L || !(plan.iris26983COnOutput!=null?Iris26983COnCaptureSafety.attemptStalled(ticket.captureStartedElapsedMs > 0L,ticket.completed,ticket.isReady(),now-progressMs):Iris26910CaptureSafety.attemptStalled(ticket.captureStartedElapsedMs > 0L,ticket.completed,ticket.isReady(),now-progressMs))) continue;
            String reason = ticket.completed ? "RAW_DELIVERY_TIMEOUT" : "CALLBACK_TIMEOUT";
            markMotion26724NormalAttemptFailed(ticket, reason, 0L);
            Log.w(TAG, "IRIS_26910_NORMAL_PROGRESS_WATCHDOG slot=" + ticket.ordinal
                    + " attempt=" + ticket.attempt + " reason=" + reason
                    + " started=" + (ticket.captureStartedElapsedMs > 0L)
                    + " resultArrived=" + ticket.completed);
        }
    }

    private boolean retryMotion26724FailedNormalSlots(
            @NonNull Motion26593CapturePlan plan, long elapsedMs) {
        if (elapsedMs >= plan.completionTimeoutMs) return false;
        boolean retried = false;
        long now = android.os.SystemClock.elapsedRealtime();
        for (Motion26598NormalTopUpTicket failed : plan.failedActiveTopUpTickets()) {
            if (failed.deterministicExposureFailure || (plan.iris26983COnOutput!=null &&
                    !Iris26983COnCaptureSafety.retrySlot(failed.attempt))) continue;
            if (failed.submittedElapsedMs > 0L
                    && now - failed.submittedElapsedMs < MOTION_26724_RETRY_BACKOFF_MS) continue;
            retried |= submitMotion26724ReplacementNormalAttempt(plan, failed);
        }
        return retried;
    }

    private boolean submitMotion26724ReplacementLongAttempt(
            @NonNull Motion26593CapturePlan plan, @NonNull Motion26505LongTicket failedTicket) {
        if (mCameraDevice == null || mCaptureSession == null || mImageReaderRaw == null
                || mBackgroundHandler == null || failedTicket.slot == null) return false;
        failedTicket.retire("REPLACED");
        clearMotion26505LongTicket(failedTicket, "26724_replaced_attempt");
        Motion26505LongTicket ticket = new Motion26505LongTicket(
                failedTicket.slot, failedTicket.attempt + 1);
        ticket.baselineEnergy = failedTicket.baselineEnergy;
        ticket.baselineExposureNs = failedTicket.baselineExposureNs;
        ticket.requestedExposureNs = failedTicket.requestedExposureNs;
        ticket.requestedIso = failedTicket.requestedIso;
        ticket.requestedRatioMin = failedTicket.requestedRatioMin;
        ticket.requestedRatioMax = failedTicket.requestedRatioMax;
        ticket.requestedShutterRatio = failedTicket.requestedShutterRatio;
        ticket.targetDeltaEv = failedTicket.targetDeltaEv;
        ticket.requestedAfMode = failedTicket.requestedAfMode;
        ticket.requestedFocusDistance = failedTicket.requestedFocusDistance;
        ticket.requestedPhysicalCameraId = failedTicket.requestedPhysicalCameraId;
        ticket.requested = true;
        ticket.submittedElapsedMs = android.os.SystemClock.elapsedRealtime();
        plan.longTicket = ticket;
        mMotion26505CaptureLongTicket = ticket;
        mMotion26505LongRequested = true;
        try {
            CaptureRequest.Builder b = mCameraDevice.createCaptureRequest(
                    CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(mImageReaderRaw.getSurface());
            b.setTag(MOTION_26505_LONG_TAG);
            if (ticket.requestedAfMode >= 0) b.set(CaptureRequest.CONTROL_AF_MODE, ticket.requestedAfMode);
            if (Float.isFinite(ticket.requestedFocusDistance) && ticket.requestedFocusDistance >= 0.0f) {
                try { b.set(CaptureRequest.LENS_FOCUS_DISTANCE, ticket.requestedFocusDistance); }
                catch (IllegalArgumentException ignored) {}
            }
            b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, ticket.requestedExposureNs);
            b.set(CaptureRequest.SENSOR_SENSITIVITY, ticket.requestedIso);
            try { VendorTagUtils.builderSessionApply(
                    b, true, useMaximumResolutionKey, ticket.requestedPhysicalCameraId); }
            catch (Throwable e) {
                Log.w(TAG, "IRIS_26724 long retry vendor tags skipped "
                        + e.getClass().getSimpleName());
            }
            mCaptureSession.capture(b.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, long timestamp, long frameNumber) {
                    if (ticket.retired || mMotion26593CapturePlan != plan || plan.longTicket != ticket) return;
                    ticket.captureStartedTimestampNs = timestamp;
                    ticket.captureStartedFrameNumber = frameNumber;
                    Log.i(TAG, "IRIS_26724_LONG_ATTEMPT_STARTED attempt=" + ticket.attempt
                            + " sensorTimestamp=" + timestamp + " frameNumber=" + frameNumber);
                }
                @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, @NonNull TotalCaptureResult result) {
                    if (ticket.retired || mMotion26593CapturePlan != plan || plan.longTicket != ticket) {
                        ticket.closeStaged(); return;
                    }
                    Long ts = result.get(CaptureResult.SENSOR_TIMESTAMP);
                    Long exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
                    ticket.completed = true;
                    if (ts == null || exp == null || exp <= 0L || iso == null || iso <= 0
                            || ticket.baselineExposureNs <= 0L || !(ticket.baselineEnergy > 0.0)) {
                        ticket.failed = true;
                        ticket.failureReason = "MISSING_ACTUAL_METADATA";
                        ticket.closeStaged();
                        clearMotion26505LongTicket(ticket, "26724_retry_missing_actual_metadata");
                        return;
                    }
                    double energy = ExposureIndex.time2sec(exp) * iso;
                    double ratio = energy / ticket.baselineEnergy;
                    double shutterRatio = exp / (double) ticket.baselineExposureNs;
                    boolean accepted = energy > ticket.baselineEnergy * MOTION_26505_LONG_MIN_ACTUAL_RATIO
                            && shutterRatio > MOTION_26658_LONG_MIN_SHUTTER_RATIO
                            && ratio >= ticket.requestedRatioMin && ratio <= ticket.requestedRatioMax;
                    if (!accepted) {
                        ticket.failed = true;
                        ticket.failureReason = "ACTUAL_EXPOSURE_REJECTED";
                        ticket.closeStaged();
                        clearMotion26505LongTicket(ticket, "26724_retry_actual_exposure_rejected");
                        return;
                    }
                    ticket.resultTimestampNs = ts;
                    ticket.actualExposureNs = exp;
                    ticket.actualIso = iso;
                    ticket.actualEnergy = energy;
                    synchronized (mZslBufferLock) {
                        mZslResultMap.put(ts, result);
                        while (mZslResultMap.size() > MAX_ZSL_RESULT_METADATA) {
                            Long oldest = Collections.min(mZslResultMap.keySet());
                            mZslResultMap.remove(oldest);
                        }
                    }
                    tryDeliverMotion26505StagedLongRaw(ticket, result);
                    Log.i(TAG, "IRIS_26724_LONG_ATTEMPT_RESULT_ACCEPTED attempt=" + ticket.attempt
                            + " sensorTimestamp=" + ts + " exposureNs=" + exp + " iso=" + iso);
                }
                @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,
                        @NonNull android.hardware.camera2.CaptureFailure failure) {
                    if (ticket.retired) return;
                    ticket.completed = true;
                    ticket.failed = true;
                    ticket.failureReason = "CAPTURE_FAILED_" + failure.getReason();
                    ticket.closeStaged();
                    clearMotion26505LongTicket(ticket, "26724_retry_capture_failed");
                    Log.w(TAG, "IRIS_26724_LONG_ATTEMPT_FAILED attempt=" + ticket.attempt
                            + " reason=" + failure.getReason());
                }
            }, mBackgroundHandler);
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26724_LONG_SLOT_RETRY",
                    "attempt=" + ticket.attempt + " previousFailure=" + failedTicket.failureReason
                            + " deadlineReset=false exposureNs=" + ticket.requestedExposureNs
                            + " iso=" + ticket.requestedIso);
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException e) {
            ticket.completed = true;
            ticket.failed = true;
            ticket.failureReason = "SUBMIT_EXCEPTION_" + e.getClass().getSimpleName();
            ticket.closeStaged();
            clearMotion26505LongTicket(ticket, "26724_retry_submit_exception");
            Log.w(TAG, "IRIS_26724_LONG_REPLACEMENT_SUBMIT_FAILED attempt=" + ticket.attempt
                    + " reason=" + e.getClass().getSimpleName());
            return true;
        }
    }

    private boolean retryMotion26724LongSlotIfNeeded(
            @NonNull Motion26593CapturePlan plan, long elapsedMs) {
        if (!plan.longExpected || plan.shortTicket.slot.shadowAuxSlot.hasFrame()) return false;
        Motion26505LongTicket ticket = plan.longTicket;
        if (ticket == null || ticket.retired) return false;
        long now = android.os.SystemClock.elapsedRealtime();
        if (!ticket.failed && ticket.submittedElapsedMs > 0L
                && now - ticket.submittedElapsedMs >= MOTION_26724_LONG_ATTEMPT_WATCHDOG_MS) {
            ticket.failed = true;
            ticket.failureReason = ticket.completed ? "RAW_DELIVERY_TIMEOUT" : "CALLBACK_TIMEOUT";
            ticket.closeStaged();
            clearMotion26505LongTicket(ticket, "26724_attempt_watchdog");
            Log.w(TAG, "IRIS_26724_LONG_ATTEMPT_WATCHDOG attempt=" + ticket.attempt
                    + " reason=" + ticket.failureReason);
        }
        if (!ticket.failed || elapsedMs >= plan.completionTimeoutMs) return false;
        if (ticket.submittedElapsedMs > 0L
                && now - ticket.submittedElapsedMs < MOTION_26724_RETRY_BACKOFF_MS) return false;
        return submitMotion26724ReplacementLongAttempt(plan, ticket);
    }

    /* IRIS_26670_CAPTURE_TRANSACTION_PREVIEW_RESTORE
     * SHORT/LONG/NORMAL-topup requests are deliberately RAW-only capture-local transactions.
     * Xiaomi HAL state can nevertheless remain near the final manual request after it completes.
     * Once every capture-local result is terminal, actively submit the current canonical preview
     * request once and immediately make that same request repeating again. This occurs before
     * reconstruction/JPEG/UHDR work and never copies auxiliary SENSOR_* values into preview.
     * In user manual mode the canonical builder legitimately remains manual; in AUTO it remains
     * HAL AE-owned exactly as successful 26660.
     */
    private boolean restoreMotion26670LivePreviewAfterCaptureLocalRequests(
            @NonNull Motion26593CapturePlan plan) {
        if (!plan.hasCaptureLocalRequests()) return true;
        if (plan.livePreviewRestoredAfterCaptureLocalRequests) return true;
        if (plan.livePreviewRestoreAttempted) return false;
        plan.livePreviewRestoreAttempted = true;

        if (mCaptureSession == null || mPreviewRequestBuilder == null
                || mBackgroundHandler == null
                || plan.cameraHealthGeneration != mIris26548CameraHealthGeneration
                || !Objects.equals(plan.physicalCameraId,
                        physicalID == null ? "" : physicalID)) {
            Log.e(TAG, "IRIS_26670_LIVE_PREVIEW_RESTORE failed=owner_unavailable");
            return false;
        }
        try {
            iris26524ApplyZoomToPreviewBuilder();
            /* IRIS_26713_CLEAN_HAL_REPEATING_RESTORE
             * Capture-local manual SENSOR_* values never enter this builder. Explicitly return the
             * canonical AUTO preview to HAL AE/0EV before rebuilding repeating ownership. */
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);
            final int iris26841RestoreComp = mMotion26841PreviewCompBaseReady
                    ? mMotion26841PreviewAppliedCompSteps : 0;
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    iris26841RestoreComp);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, null);
            mPreviewRequestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY, null);
            if (iris26983DispatchOwnsManualPreview()) {
                iris26983DispatchPutBManualOnBuilder();
            } else {
                iris26908RestorePriorityToLiveRequest();
            }
            final CaptureRequest liveRequest = mPreviewRequestBuilder.build();
            final Integer aeMode = liveRequest.get(CaptureRequest.CONTROL_AE_MODE);
            final Long sensorExposure = liveRequest.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
            final Integer sensorIso = liveRequest.get(CaptureRequest.SENSOR_SENSITIVITY);
            final boolean userManual = aeMode != null
                    && aeMode == CaptureRequest.CONTROL_AE_MODE_OFF;

            /* One immediate canonical request forces the physical HAL out of the just-completed
             * bracket state; replacing repeating with that identical immutable request then returns
             * continuous ownership to the live preview stream. */
            mCaptureSession.capture(liveRequest, mCaptureCallback, mBackgroundHandler);
            mCaptureSession.setRepeatingRequest(
                    mPreviewInputRequest = liveRequest, mCaptureCallback, mBackgroundHandler);
            plan.livePreviewRestoredAfterCaptureLocalRequests = true;
            Log.i(TAG, "IRIS_26670_LIVE_PREVIEW_RESTORE"
                    + " success=true beforeProcessing=true"
                    + " canonicalPreviewRequest=true"
                    + " userManual=" + userManual
                    + " aeMode=" + aeMode
                    + " compensationSteps=" + iris26841RestoreComp
                    + " requestExposureNs=" + sensorExposure
                    + " requestIso=" + sensorIso
                    + " shortExpected=" + plan.shortExpected
                    + " longExpected=" + plan.longExpected
                    + " normalTopups=" + plan.normalTopUpTickets.size()
                    + " bracketSensorValuesCopiedToPreview=false");
            return true;
        } catch (CameraAccessException | IllegalArgumentException | IllegalStateException
                | NullPointerException e) {
            Log.e(TAG, "IRIS_26670_LIVE_PREVIEW_RESTORE failed="
                    + e.getClass().getSimpleName(), e);
            return false;
        }
    }

    private boolean iris26997COnPartialAllowed(Motion26593CapturePlan plan,int available) {
        return plan.iris26983COnOutput!=null && "C".equals(plan.reconstructionExperiment26856) &&
                Iris26983COnCaptureSafety.partialCountAllowed(plan.totalTargetFrames,plan.normalTargetFrames,
                        available,plan.shortExpected,plan.longExpected,plan.iris26985CBracketEvs.length);
    }
    private boolean iris26997COnFinishAvailable(Motion26593CapturePlan plan,String reason) {
        if(!iris26997COnPartialAllowed(plan,countMotion26593NormalFrames(plan))) return false;
        // Retire only unpaired/missing attempts. Late callbacks cannot become
        // members of this sealed batch, nor satisfy the next capture.
        for(Motion26598NormalTopUpTicket ticket:plan.activeTopUpTickets()) {
            if(ticket.isReady()) continue;
            ticket.retire("C_ON_AVAILABLE_BATCH_"+reason);
            rememberMotion26598RetiredNormalTopUpTimestamp(ticket.captureStartedTimestampNs);
            rememberMotion26598RetiredNormalTopUpTimestamp(ticket.resultTimestampNs);
        }
        plan.closeStagedEarlyTopUpRaws();
        // Do not hand an unfinished preview transaction to the processing lane.
        if(!restoreMotion26670LivePreviewAfterCaptureLocalRequests(plan)) return false;
        final int count=countMotion26593NormalFrames(plan);
        if(!iris26997COnPartialAllowed(plan,count)) return false;
        mMotionTopUpActive=false;
        Log.i(TAG,"IRIS_26997_C_ON_AVAILABLE_BATCH reason="+reason+" requested="+plan.normalTargetFrames+
                " paired="+count+" preShutter="+plan.normalFramesAtPress+" lateTicketsRetired=true deadlineReset=false");
        finalizeMotionZslCapture(plan);
        return true;
    }
    /* IRIS_26593_TOTAL_BATCH_COMPLETION_GATE */
    private void pollMotion26593CapturePlan(Motion26593CapturePlan plan) {
        if (plan == null || !mZslCapturing || mMotion26593CapturePlan != plan) return;
        if (plan.cameraHealthGeneration != mIris26548CameraHealthGeneration
                || !Objects.equals(plan.physicalCameraId, physicalID == null ? "" : physicalID)
                || PhotonCamera.getSettings().selectedMode != CameraMode.MOTION) {
            failMotion26593CapturePlan(plan, "CAPTURE_GENERATION_CHANGED",
                    "Motion capture canceled after camera change");
            return;
        }
        long elapsed = android.os.SystemClock.elapsedRealtime() - plan.startElapsedMs;
        if (elapsed < plan.completionTimeoutMs) {
            markMotion26724StalledNormalAttempts(plan);
            retryMotion26724FailedNormalSlots(plan, elapsed);
            retryMotion26724LongSlotIfNeeded(plan, elapsed);
        }
        Motion26598NormalTopUpTicket iris26725DeterministicExposureFailure =
                plan.deterministicExposureFailure();
        if (iris26725DeterministicExposureFailure != null && plan.iris26983COnOutput==null) {
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26769_MANUAL_EXPOSURE_UNACHIEVABLE",
                    "slot=" + iris26725DeterministicExposureFailure.ordinal
                            + " attempt=" + iris26725DeterministicExposureFailure.attempt
                            + " retryStormPrevented=true exposureWindowUnchanged=true");
            failMotion26593CapturePlan(plan, "NORMAL_EXPOSURE_UNACHIEVABLE",
                    "Camera could not reproduce the required Motion exposure");
            return;
        }
        int normalReadyCount = countMotion26593NormalFrames(plan);
        boolean shortPresent = !plan.shortExpected || plan.shortTicket.slot.hasFrame();
        boolean longPresent = !plan.longExpected
                || (plan.longTicket != null && plan.shortTicket.slot.shadowAuxSlot.hasFrame());

        boolean shortTerminalFailure = plan.shortExpected
                && plan.shortTicket.completed
                && !plan.shortTicket.slot.hasFrame()
                && plan.shortTicket.resultTimestampNs <= 0L;
        boolean longTerminalFailure = plan.longExpected
                && plan.longTicket != null
                && plan.longTicket.failed
                && !plan.shortTicket.slot.shadowAuxSlot.hasFrame()
                && elapsed >= plan.completionTimeoutMs;
        if (shortTerminalFailure) {
            plan.shortExpected = false; plan.shortTicket.sceneRequired = false; plan.shortTicket.closeStaged();
            clearMotion26490CaptureShortTicket(plan.shortTicket, "26708_terminal_short_failure_normal_only"); shortPresent = true;
            Log.w(TAG, "IRIS_26708_SHORT_FAILURE_NORMAL_ONLY reason=terminal_failure normalReady=" + normalReadyCount + " captureFatal=false");
        }
        if (longTerminalFailure) {
            failMotion26593CapturePlan(plan, "LONG_CAPTURE_FAILURE", "HDR shadow frame failed");
            return;
        }
        /* IRIS_26724_RETRYABLE_LOGICAL_CAPTURE_SLOTS
         * A failed Camera2 attempt is not a failed logical slot. NORMAL/LONG failures are retried
         * above without resetting the original generation deadline. */

        if (plan.hasCaptureLocalRequests() && plan.captureLocalResultsComplete()
                && !plan.livePreviewRestoredAfterCaptureLocalRequests) {
            if (!restoreMotion26670LivePreviewAfterCaptureLocalRequests(plan)) {
                failMotion26593CapturePlan(plan, "LIVE_PREVIEW_RESTORE_FAILED",
                        "Live preview recovery failed");
                return;
            }
        }

        if (normalReadyCount >= plan.normalTargetFrames && shortPresent && longPresent
                && (!plan.hasCaptureLocalRequests()
                    || plan.livePreviewRestoredAfterCaptureLocalRequests)) {
            mMotionTopUpActive = false;
            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId, "IRIS_26593_TOTAL_BATCH_READY",
                    "totalTarget=" + plan.totalTargetFrames
                            + " normalTarget=" + plan.normalTargetFrames
                            + " normalReady=" + normalReadyCount
                            + " normalAtPress=" + plan.normalFramesAtPress
                            + " postShutterNormalsNeeded="
                            + Math.max(0, plan.normalTargetFrames - plan.normalFramesAtPress)
                            + " shortExpected=" + plan.shortExpected
                            + " shortPresent=" + plan.shortTicket.slot.hasFrame()
                            + " longExpected=" + plan.longExpected
                            + " longPresent=" + plan.shortTicket.slot.shadowAuxSlot.hasFrame()
                            + " elapsedMs=" + elapsed
                            + " timeoutMs=" + plan.completionTimeoutMs
                            + " normalRetryCount=" + plan.normalRetryCount()
                            + " longAttempt=" + (plan.longTicket == null ? 0 : plan.longTicket.attempt)
                            + " frozenNormalExposure=true");
            finalizeMotionZslCapture(plan);
            return;
        }

        if (elapsed >= plan.completionTimeoutMs) {
            if (iris26997COnFinishAvailable(plan,"bounded_timeout")) return;
            if (plan.shortExpected && !shortPresent && normalReadyCount >= plan.normalTargetFrames && longPresent) {
                plan.shortExpected = false; plan.shortTicket.sceneRequired = false; plan.shortTicket.closeStaged();
                clearMotion26490CaptureShortTicket(plan.shortTicket, "26708_short_timeout_normal_only");
                Log.w(TAG, "IRIS_26708_SHORT_FAILURE_NORMAL_ONLY reason=timeout normalReady=" + normalReadyCount + " captureFatal=false");
                finalizeMotionZslCapture(plan); return;
            }
            String reason = plan.longExpected && !longPresent
                    ? "LONG_CAPTURE_TIMEOUT" : "TOTAL_FRAME_TIMEOUT";
            failMotion26593CapturePlan(plan, reason, "Motion frame capture timed out"); return;
        }
        if (mBackgroundHandler == null) {
            failMotion26593CapturePlan(plan, "NO_BACKGROUND_HANDLER", "Motion capture unavailable");
            return;
        }
        mBackgroundHandler.postDelayed(() -> pollMotion26593CapturePlan(plan), MOTION_TOP_UP_POLL_MS);
    }


    /* IRIS_26912_NO_ARTIFICIAL_RECIPE_SHUTTER_GATE
     * Scene recipe is optional on shutter: when absent, capture freezes the
     * current physically observed exposure as already implemented in 26714.
     * Never postpone shutter intent for a future nine-phase recipe; its
     * metadata generation guard and the exact RAW-ticket checks remain.
     */
    /* IRIS_26915_B_SUPER_RES_FULL_NORMAL_BURST
     * Both B reconstruction paths use the full frozen slider count of
     * equal-exposure NORMAL RAW frames; 2x Wronski may not reserve a LONG.
     * The historical predicate name is retained because the 26905 capture
     * plan owns it, but its result is intentionally independent of SR mode.
     * A and Night's separate capture planners remain untouched.
     */
    private static boolean iris26905BOffNormalOnly(
            com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode experiment,
            boolean superResAtShutter) {
        return experiment ==
                com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855 ||
                (superResAtShutter && "C".equals(experiment.id));
    }

    /* IRIS_26912_SHUTTER_FIRST_MANUAL_B
     * No 4.5s repeating/HAL polling. If manual B preview has not yet
     * produced an exact result, the selected manual physical exposure is
     * frozen into fresh post-shutter RAW-only NORMAL top-up tickets. Stale
     * HAL/ZSL RAWs remain ineligible and can never satisfy that capture.
     */
    /* IRIS_26974_C_PREVIEW_ONLY_AFTER_EXPOSURE
     * The 26973 C path stopped preview repeating until the final JPEG-R save.
     * Restore the LIVE TextureView as soon as Camera2 acknowledges the C burst,
     * but leave the shared RAW_SENSOR target absent while C still owns its reader.
     * Restore builder targets synchronously: ordinary A/B replay is unchanged.
     */
    private boolean iris26974CResumePreviewOnly(CameraCaptureSession ownedSession,
            android.media.ImageReader ownedReader) {
        if (mIris26972CShutterSession == null || mCaptureSession != ownedSession ||
                mPreviewRequestBuilder == null || mBackgroundHandler == null ||
                mCameraDevice == null || surface == null || !surface.isValid()) return false;
        final CaptureRequest.Builder builder = mPreviewRequestBuilder;
        synchronized (builder) {
            // Builder target membership is recorded at original creation above.
            // CaptureRequest intentionally has no public target-enumeration method.
            if (mIris26974PreviewTargetOwner != builder ||
                    ownedReader != mImageReaderRaw) {
                Log.e(TAG, "IRIS_26974_C_PREVIEW_TARGET_OWNER_MISMATCH");
                return false;
            }
            final Surface rawSurface = ownedReader.getSurface();
            final boolean hadRaw = mIris26974PreviewRawTargetAdded;
            try {
                if (hadRaw) builder.removeTarget(rawSurface);
                // The original builder added TextureView 'surface' at creation;
                // no other path removes it. The built request is immutable, so
                // restoring builder RAW below does not reintroduce RAW in flight.
                final CaptureRequest onlyPreview = builder.build();
                mIris26975CProvenRawPreviewRequest = null;
                mIris26975CProvenMeterRequest = null;
                mIris26975CLatestMeterResult = null;
                ownedSession.setRepeatingRequest(onlyPreview, mCaptureCallback,
                        mBackgroundHandler);
                Log.i(TAG, "IRIS_26974_C_PREVIEW_ONLY_RESUMED rawTarget=false " +
                        "physicalOwnerUnchanged=true");
                return true;
            } catch (Exception error) {
                Log.e(TAG, "IRIS_26974_C_PREVIEW_ONLY_FAILED", error);
                return false;
            } finally {
                if (hadRaw) builder.addTarget(rawSurface);
            }
        }
    }

    /* IRIS_26972_C_INDEPENDENT_SHUTTER_SUBMISSION
     * Controlled device trial now enters the independent C callback route.
     * Production readiness is still unproven. No legacy A/B save fallback.
     * No silent fallback on Camera2/RAW metadata or storage failure. */
    /** No shared Motion recipe or image sampler. Read the most recent exact physical
     * RAW/result pair while the C ring owns its lease; no Image escapes this lock. */
    private com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement
            iris26975CMeterOwnRawAtShutter(CameraCharacteristics characteristics,
            CaptureResult preview, long baselineExposure, int baselineIso) {
        return iris26975CMeterOwnRawAtShutter(characteristics, preview, baselineExposure, baselineIso, false);
    }

    private static boolean iris27009MeterTimestampEligible(long rawTs, long previewTs,
            boolean exactOwner, boolean allowRecentPairedPhoto) {
        if (rawTs <= 0L || previewTs <= 0L || rawTs > previewTs) return false;
        long age = previewTs - rawTs;
        return age <= 333_000_000L && (!exactOwner || age == 0L ||
                (allowRecentPairedPhoto && age <= 150_000_000L));
    }

    // Photo shutter only: the newest result can arrive before its RAW image. A recent
    // already-paired frame is valid evidence only with the same proven request, physical
    // lens, exact exposure/ISO, focus, crop and zoom. Live AE remains exact-timestamp only.
    private com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement
            iris26975CMeterOwnRawAtShutter(CameraCharacteristics characteristics,
            CaptureResult preview, long baselineExposure, int baselineIso, boolean allowRecentPairedPhoto) {
        final Long previewTs = preview.get(CaptureResult.SENSOR_TIMESTAMP);
        final Integer white = characteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
        final android.hardware.camera2.params.BlackLevelPattern black = characteristics.get(
                CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
        if (previewTs == null || previewTs <= 0L || white == null || white <= 0 || black == null)
            return null;
        synchronized (mZslBufferLock) {
            if (allowRecentPairedPhoto && (mIris26975CProvenRawPreviewSession != mCaptureSession ||
                    mIris26975CProvenRawPreviewReader != mImageReaderRaw || mCameraDevice == null)) return null;
            final java.util.Iterator<Image> it = mIris26975CZslRingBuffer.descendingIterator();
            while (it.hasNext()) {
                final Image raw = it.next();
                if (raw == null || raw.getFormat() != ImageFormat.RAW_SENSOR ||
                        !iris27009MeterTimestampEligible(raw.getTimestamp(), previewTs,
                                iris26975CSelectedForMotion(), allowRecentPairedPhoto)) continue;
                final TotalCaptureResult total = mIris26975CZslResultMap.get(raw.getTimestamp());
                if (total == null || total.getRequest() == null || mImageReaderRaw == null ||
                        (iris26975CSelectedForMotion() && total.getRequest()!=mIris26975CProvenRawPreviewRequest) ||
                        !java.util.Objects.equals(total.get(CaptureResult.SENSOR_TIMESTAMP), raw.getTimestamp()))
                    continue;
                if (!com.particlesdevs.photoncamera.processing.experimentc.Iris26975COffModePolicy
                        .acceptZslRequest(total.getRequest().get(CaptureRequest.NOISE_REDUCTION_MODE),
                                total.getRequest().get(CaptureRequest.EDGE_MODE))) continue;
                final CaptureResult physical = physicalID.equals(mCameraDevice.getId()) ? total :
                        total.getPhysicalCameraResults().get(physicalID);
                if (physical == null ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_TIMESTAMP), raw.getTimestamp()) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_EXPOSURE_TIME), baselineExposure) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_SENSITIVITY), baselineIso) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.SCALER_CROP_REGION),
                                preview.get(CaptureResult.SCALER_CROP_REGION)) ||
                        !java.util.Objects.equals(physical.get(CaptureResult.LENS_FOCUS_DISTANCE),
                                preview.get(CaptureResult.LENS_FOCUS_DISTANCE))) continue;
                if (android.os.Build.VERSION.SDK_INT >= 30 && !java.util.Objects.equals(
                        physical.get(CaptureResult.CONTROL_ZOOM_RATIO),
                        preview.get(CaptureResult.CONTROL_ZOOM_RATIO))) continue;
                try {
                    final Image.Plane[] planes = raw.getPlanes();
                    if (planes.length != 1) continue;
                    final android.graphics.Rect crop = new android.graphics.Rect(raw.getCropRect());
                    if (iris26975CSelectedForMotion()) {
                        final IrisZoomController.ZoomSnapshot zoom=IrisZoomController.snapshot();
                        final IrisCameraRoute route=mIrisSessionRoutes.get(mCaptureSession);
                        if (route==null || !java.util.Objects.equals(zoom.ownerCameraId,route.provenOwnerId)) continue;
                        final boolean rear=Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                                characteristics.get(CameraCharacteristics.LENS_FACING));
                        if (rear && zoom.outputLocalZoom>1.0001f) {
                            final com.particlesdevs.photoncamera.processing.experimentc.Iris26975COutputGeometry visible=
                                    com.hinnka.mycamera.processor.experimentc.Iris26977CPhysicalGeometry.freezePhotoZoom27003(
                                            raw.getWidth(),raw.getHeight(),characteristics,physical,0,
                                            zoom.outputLocalZoom,zoom.residualSoftwareZoom).getJpegGeometry27003();
                            if (!crop.intersect(visible.cropLeft,visible.cropTop,visible.cropRight,visible.cropBottom) ||
                                    crop.width()<16 || crop.height()<16) continue;
                        }
                    }
                    final float[] blacks = new float[4];
                    final float[] dynamic = physical.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL);
                    for (int phase = 0; phase < 4; phase++) {
                        float b = dynamic != null && dynamic.length == 4 ? dynamic[phase] : Float.NaN;
                        blacks[phase] = Float.isFinite(b) && b >= 0f && b < white ? b :
                                black.getOffsetForIndex(phase & 1, phase >> 1);
                    }
                    final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement measurement =
                            com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.measure(planes[0].getBuffer(),
                                    planes[0].getRowStride(), planes[0].getPixelStride(),
                                    crop.left, crop.top, crop.right, crop.bottom, white, blacks);
                    Log.i(TAG, "IRIS_26975_C_PRIVATE_RAW_METER ts=" + raw.getTimestamp() + " protectionEv=" + measurement.protectionEv + " mean=" + measurement.mean + " clipped=" + measurement.clippedFraction);
                    if (allowRecentPairedPhoto) Log.i(TAG, "IRIS_27009_SHUTTER_RAW_PAIR ageNs=" +
                            (previewTs - raw.getTimestamp()) + " previewTs=" + previewTs);
                    return measurement;
                } catch (RuntimeException badMeter) {
                    Log.w(TAG, "IRIS_26975_C_RAW_METER_UNAVAILABLE", badMeter);
                }
            }
        }
        Log.i(TAG, "IRIS_26975_C_RAW_METER_NO_MATCHED_EVIDENCE; preserve physical preview");
        return null;
    }

    /** Must run under mZslBufferLock at admission. A RAW/result pair belongs
     * to the active physical preview; a separate AE witness is not its owner.
     * Receipt freshness is bounded and sensor-clock age is additionally checked
     * when the device exposes the REALTIME timestamp source. */
    private TotalCaptureResult iris27062CFreezeSnapshotWitnessLocked(long nowNs) {
        if (mCaptureSession==null || mImageReaderRaw==null || !mIris26975CZslPreviewSelected ||
                mIris26975CProvenRawPreviewSession!=mCaptureSession ||
                mIris26975CProvenRawPreviewReader!=mImageReaderRaw ||
                mIris26975CProvenRawPreviewRequest==null) return null;
        final boolean realtime = mCameraCharacteristics!=null &&
                Integer.valueOf(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME).equals(
                        mCameraCharacteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE));
        TotalCaptureResult best=null;
        long bestTs=0L;
        for (Image image:mIris26975CZslRingBuffer) {
            final long ts=image.getTimestamp();
            final TotalCaptureResult total=mIris26975CZslResultMap.get(ts);
            final CaptureResult physical=iris26976CPhysicalPreview(total);
            final Long arrival=mIris27062ZslResultArrivalNs.get(ts);
            if (ts<=bestTs || physical==null || arrival==null || total.getRequest()!=mIris26975CProvenRawPreviewRequest ||
                    !java.util.Objects.equals(physical.get(CaptureResult.SENSOR_TIMESTAMP),ts) ||
                    !com.particlesdevs.photoncamera.processing.experimentc.Iris26975COffModePolicy.acceptZslRequest(
                            total.getRequest().get(CaptureRequest.NOISE_REDUCTION_MODE),total.getRequest().get(CaptureRequest.EDGE_MODE))) continue;
            final Long duration=physical.get(CaptureResult.SENSOR_FRAME_DURATION);
            final long limit=com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy.freshnessNs(duration==null?0L:duration);
            if (!com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy.fresh(nowNs,arrival,ts,realtime,limit)) continue;
            best=total; bestTs=ts;
        }
        if(best!=null)Log.i(TAG,"IRIS_27062_ZSL_PAIRED_REFERENCE ts="+bestTs+" ring="+mIris26975CZslRingBuffer.size());
        return best;
    }

    private void iris26976CEndAdmission(long generation) {
        synchronized(mZslBufferLock) {
            if(generation==mIris26976CAdmissionGeneration) {
                mIris26976CCaptureAdmission=false;
                mIris27062SnapshotPinned=false;
                mIris26980CWaitingForLock=false;
                if (mIris26977CPendingPreview != null && !mIris26977CPendingPreview.isTransferred()) mIris26977CPendingPreview.close();
                mIris26977CPendingPreview = null;
            }
        }
    }

    private void iris26972CStartIndependentCamera2(boolean night) {
        final long shutterAdmissionNs = android.os.SystemClock.elapsedRealtimeNanos();
        final long generation;
        final TotalCaptureResult cShutterWitness27061;
        synchronized(mZslBufferLock) {
            if(mIris26976CCaptureAdmission) {
                iris26679RejectShutter("C_ADMISSION_BUSY","Experiment C is preparing its RAW burst");
                return;
            }
            mIris26976CCaptureAdmission=true;
            // No shutter-time AE/manual/highlight-lock wait; freeze a confirmed pair.
            mIris26980CWaitingForLock=false;
            generation=++mIris26976CAdmissionGeneration;
            final boolean hdrSnapshot=!night && iris27006CAutomatic() && PhotonCamera.getSettings().rawSaver==0;
            cShutterWitness27061=hdrSnapshot ? iris27062CFreezeSnapshotWitnessLocked(shutterAdmissionNs) : null;
            mIris27062SnapshotPinned=cShutterWitness27061!=null;
        }
        com.hinnka.mycamera.processor.experimentc.Iris26977CDonorPrewarm.cancel();
        final com.particlesdevs.photoncamera.ui.camera.views.viewfinder.GLPreview view = mTextureView;
        final com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket previewTicket;
        try {
            com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket settled=null;
            synchronized(mZslBufferLock) {
                if(!night && mIris26980CReference!=null && mIris26980CReferenceRequest==mIris26976CLockedPreviewRequest &&
                        mIris26980CReferenceRequest==mIris26975CProvenRawPreviewRequest &&
                        android.os.SystemClock.elapsedRealtime()-mIris26980CReferenceLastProof<=400L)
                    settled=mIris26980CReference.copyIfReady(b -> b.copy(android.graphics.Bitmap.Config.ARGB_8888,false));
            }
            previewTicket=settled!=null?settled:(view==null?new com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket():view.requestCPreview());
            Log.i(TAG,"IRIS_26980_C_HDRNET_REFERENCE settledUnprotected="+(settled!=null));
            if (settled==null && view == null) previewTicket.complete(android.view.PixelCopy.ERROR_SOURCE_INVALID, null);
        } catch (RuntimeException failure) {
            iris26976CEndAdmission(generation);
            iris26679RejectShutter("C_PREVIEW_REQUEST_FAILED", "Experiment C cannot acquire shutter preview");
            return;
        }
        synchronized(mZslBufferLock) {
            if (generation != mIris26976CAdmissionGeneration) { previewTicket.close(); return; }
            mIris26977CPendingPreview = previewTicket;
        }
        final Handler handler=mBackgroundHandler;
        final CameraCaptureSession session=mCaptureSession;
        final ImageReader reader=mImageReaderRaw;
        final String lens=physicalID;
        if(handler==null || session==null || reader==null || mIris26972CShutterSession!=null) {
            try { iris26976CStartIndependentCamera2Owned(night, previewTicket, shutterAdmissionNs, cShutterWitness27061); }
            finally { if (!previewTicket.isTransferred()) previewTicket.close(); iris26976CEndAdmission(generation); }
            return;
        }
        // Only a session that has never returned usable physical metadata needs a
        // bounded first-result rendezvous. An unsettled AE/lock is NOT a gate.
        final long deadline=android.os.SystemClock.elapsedRealtime()+3500L;
        final Runnable attempt=new Runnable() {
            @Override public void run() {
                boolean defer=false;
                try {
                    synchronized(mZslBufferLock) {
                        if(generation!=mIris26976CAdmissionGeneration) return;
                    }
                    if (session!=mCaptureSession || reader!=mImageReaderRaw || handler!=mBackgroundHandler ||
                            !java.util.Objects.equals(lens,physicalID) || !iris26975CSelectedForCapture()) {
                        iris26679RejectShutter("C_ADMISSION_OWNER_CHANGED","Experiment C camera changed before RAW capture");
                        return;
                    }
                    if(cShutterWitness27061==null && iris26996CConfirmedAtShutter(night)==null && android.os.SystemClock.elapsedRealtime()<deadline) {
                        defer=handler.postDelayed(this,25L);
                        if(defer) return;
                    }
                    iris26976CStartIndependentCamera2Owned(night, previewTicket, shutterAdmissionNs, cShutterWitness27061);
                } finally { if(!defer) {
                    if (!previewTicket.isTransferred()) previewTicket.close();
                    iris26976CEndAdmission(generation);
                } }
            }
        };
        if(!handler.post(attempt)) {
            previewTicket.close();
            iris26976CEndAdmission(generation);
            iris26679RejectShutter("C_ADMISSION_HANDLER_CLOSED","Experiment C camera is closing");
        }
    }

    private void iris26976CStartIndependentCamera2Owned(boolean night,
            com.particlesdevs.photoncamera.processing.experimentc.Iris26977CPreviewTicket previewTicket,
            long shutterAdmissionNs, TotalCaptureResult cShutterWitness27061) {
        Log.i(TAG, "IRIS_26974_C_SHUTTER_ENTRY night=" + night + " camera=" + physicalID +
                " sessionReady=" + (mCaptureSession != null));
        if (!com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract.CONTROLLED_DEVICE_TRIAL_ENABLED) {
            iris26679RejectShutter("C_PRODUCTION_NOT_COMPILED_AND_PROVEN",
                    "Experiment C is not yet ready for capture");
            return;
        }
        /* IRIS_26972_C_ARM64_DONOR_ONLY
         * The genuine pinned bjzhou RAW/MGC native kernels and isolated OpenMP
         * runtime are intentionally ARM64-only. Iris still packages its
         * historical v7a A/B libraries, but C must reject a 32-bit process
         * BEFORE capture rather than creating a photo it cannot finish. */
        if (android.os.Build.VERSION.SDK_INT < 34) {
            iris26679RejectShutter("C_ULTRA_HDR_API_REQUIRED",
                    "Experiment C always-on Ultra HDR requires Android 14 or later");
            return;
        }
        if (!android.os.Process.is64Bit()) {
            iris26679RejectShutter("C_ARM64_DONOR_NATIVE_REQUIRED",
                    "Experiment C needs a 64-bit ARM process for donor native RAW");
            return;
        }
        if (mIris26972CShutterSession != null || mCameraDevice == null ||
                mCaptureSession == null || mImageReaderRaw == null || mBackgroundHandler == null ||
                mCameraManager == null || physicalID == null || physicalID.isEmpty() ||
                mImageReaderRaw.getImageFormat() != ImageFormat.RAW_SENSOR ||
                (isZslMode() && (mZslCapturing || !mIris26555RawStreamAvailable))) {
            iris26679RejectShutter("C_PHYSICAL_RAW_SESSION_UNAVAILABLE",
                    "Experiment C RAW capture is unavailable on this camera");
            return;
        }
        /* IRIS_26972_C_EXACT_SENSOR_OUTPUT_ROUTE
         * A logical Camera2 result is not proof that the RAW ImageReader
         * actually belongs to physicalID. Require the already-configured
         * session's physical RAW output route before issuing C exposures.
         * Fail before capture instead of silently saving a cross-lens black JPEG. */
        final IrisCameraRoute cActualRoute = mIrisSessionRoutes.get(mCaptureSession);
        if (cActualRoute == null ||
                !mCameraDevice.getId().equals(cActualRoute.openedDeviceId) ||
                !physicalID.equals(cActualRoute.characteristicsId) ||
                (!physicalID.equals(cActualRoute.openedDeviceId) &&
                 !physicalID.equals(cActualRoute.physicalOutputId))) {
            iris26679RejectShutter("C_PHYSICAL_RAW_OUTPUT_NOT_PROVEN",
                    "Experiment C physical RAW output is not safely configured");
            return;
        }
        /* IRIS_26972_C_MANDATORY_PHYSICAL_LENS_MAP
         * Adobe/RAW development requires an actual same-lens shading map.
         * Ask Camera2 to emit one for every tagged C request, rather than
         * taking an image then failing because it was never requested. */
        final CameraCharacteristics cPhysicalCharacteristics;
        try {
            cPhysicalCharacteristics = mCameraManager.getCameraCharacteristics(physicalID);
        } catch (Exception missingLens) {
            iris26679RejectShutter("C_PHYSICAL_SENSOR_CHARACTERISTICS_MISSING",
                    "Experiment C cannot verify physical sensor metadata");
            return;
        }
        final int[] cLensShadingModes = cPhysicalCharacteristics.get(
                CameraCharacteristics.STATISTICS_INFO_AVAILABLE_LENS_SHADING_MAP_MODES);
        boolean cLensShadingOnSupported = false;
        if (cLensShadingModes != null) for (int mode : cLensShadingModes)
            if (mode == CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON)
                cLensShadingOnSupported = true;
        if (!cLensShadingOnSupported) {
            // Donor RawDemosaicProcessor hasValidLensShadingMap is optional:
            // missing Camera2 LSC means no correction, NOT an invalid RAW lens.
            Log.i(TAG, "IRIS_26975_C_LSC_ABSENT identityCorrection=true physical=" + physicalID);
        }
        /* IRIS_26975_C_DONOR_NO_HAL_DENOISE_NO_HAL_SHARPEN
         * The physical RAW Sabre path must not silently inherit TEMPLATE_STILL_CAPTURE
         * vendor NR/edge processing. Validate actual physical-lens modes before taking
         * ownership of the shared RAW reader. C's baked chroma (1.0), baked luma (0.0),
         * and donor MGC software sharpening (0.40) are distinct from these HAL settings.
         */
        final int[] cNoiseReductionModes = cPhysicalCharacteristics.get(
                CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        final int[] cEdgeModes = cPhysicalCharacteristics.get(
                CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
        boolean cHardwareNrOffSupported = false;
        boolean cHardwareEdgeOffSupported = false;
        if (cNoiseReductionModes != null) for (int mode : cNoiseReductionModes)
            if (mode == CaptureRequest.NOISE_REDUCTION_MODE_OFF)
                cHardwareNrOffSupported = true;
        if (cEdgeModes != null) for (int mode : cEdgeModes)
            if (mode == CaptureRequest.EDGE_MODE_OFF)
                cHardwareEdgeOffSupported = true;
        if (!cHardwareNrOffSupported || !cHardwareEdgeOffSupported) {
            Log.e(TAG, "IRIS_26975_C_HAL_UNPROCESSED_RAW_POLICY_UNAVAILABLE physical=" +
                    physicalID + " nrOff=" + cHardwareNrOffSupported +
                    " edgeOff=" + cHardwareEdgeOffSupported);
            iris26679RejectShutter("C_HAL_OFF_MODES_UNAVAILABLE",
                    "Experiment C requires Camera2 NR OFF and sharpening OFF");
            return;
        }
        // Original RAWmax still template owns antibanding. No C manual mains solver,
        // no copied B AUTO override, and no claim of device-level flicker elimination.
        final int requestedFrames = PhotonCamera.getSettings().frameCount;
        // Iris's existing slider is authoritative for the exact Sabre RAW count.
        // SettingsActivity already caps the effective Motion/C slider maximum at 30.
        // C Sabre requires at least two frames; never silently reinterpret 1 (unprocessed RAW).
        // A physical device lacking RAW capacity fails the admission check.
        final int frames = requestedFrames;
        if (frames < 2 || frames > com.particlesdevs.photoncamera.processing.experimentc.Iris26972CContract.MAX_NORMAL_FRAMES) {
            iris26679RejectShutter("C_INVALID_FROZEN_BURST_COUNT",
                    "Experiment C Pro Sabre requires 2–30 RAW frames; select a count in Settings");
            return;
        }
        final TotalCaptureResult preview = cShutterWitness27061!=null ? cShutterWitness27061 : iris26996CConfirmedAtShutter(night);
        // Actual physical result, including an exposure-transition witness of this
        // same session/reader/lens/geometry. Never borrow a logical result for another sensor.
        final CaptureResult cPhysicalPreview = iris26996CPhysicalMeter(preview);
        /* Pinned bjzhou Camera2Controller applyExposureSettings / applyMultiFrameCaptureConsistency:
         * auto preview uses HAL metering, then ordinary RAWmax freezes its measured SS/ISO
         * into AE-OFF same-exposure still requests. Original RAW min-shutter default is 0.
         * Explicit Iris SS/ISO controls supply donor state inputs, not A/B exposure recipes.
         * The only intentional adaptation is bounded C-private RAW highlight protection.
         */
        final double cUserShutter = getParamController() == null ? 0.0 : getParamController().getCurrentExposureValue();
        final double cUserIso = getParamController() == null ? 0.0 : getParamController().getCurrentISOValue();
        final boolean cUserManualExposure = cUserShutter != 0.0 || cUserIso != 0.0;
        final int cRawSaver27020 = PhotonCamera.getSettings().rawSaver;
        // Optional auxiliary RAW capture is isolated from repeating AE and the NORMAL burst.
        final boolean cAuxEligible27020 = !night && !cUserManualExposure && cRawSaver27020==0;
        // HDR transaction: 0=NORMAL top-up in flight, 1=NORMAL drain,
        // 2=aux in flight, 5=aux acknowledged/draining, 3=final acknowledgement.
        final java.util.concurrent.atomic.AtomicInteger cAuxPhase27020 = new java.util.concurrent.atomic.AtomicInteger();
        if (cPhysicalPreview == null) {
            iris26679RejectShutter("C_PHYSICAL_SENSOR_RESULT_UNAVAILABLE", "Experiment C received no usable physical sensor exposure");
            return;
        }
        final CaptureRequest cProducingRequest = preview.getRequest();
        final boolean cCurrentMeter = cProducingRequest==mIris26975CProvenMeterRequest &&
                mIris26975CProvenMeterSession==mCaptureSession;
        final boolean cCurrentRaw = (cCurrentMeter || (cAuxEligible27020 && cShutterWitness27061==preview)) && cProducingRequest==mIris26975CProvenRawPreviewRequest &&
                mIris26975CProvenRawPreviewSession==mCaptureSession && mIris26975CProvenRawPreviewReader==mImageReaderRaw;
        final Integer cRequestedAe = cProducingRequest.get(CaptureRequest.CONTROL_AE_MODE);
        final Long cRequestedShutter = cProducingRequest.get(CaptureRequest.SENSOR_EXPOSURE_TIME);
        final Integer cRequestedIso = cProducingRequest.get(CaptureRequest.SENSOR_SENSITIVITY);
        final Long cActualShutter = cPhysicalPreview.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        final Integer cActualIso = cPhysicalPreview.get(CaptureResult.SENSOR_SENSITIVITY);
        final Integer cActualAe = cPhysicalPreview.get(CaptureResult.CONTROL_AE_MODE);
        final Long cWitnessTs27061=cPhysicalPreview.get(CaptureResult.SENSOR_TIMESTAMP);
        final boolean cSnapshotPair27061;
        synchronized(mZslBufferLock) {
            boolean paired27061=false;
            if(cAuxEligible27020 && cCurrentRaw && cShutterWitness27061!=null && cWitnessTs27061!=null &&
                    com.particlesdevs.photoncamera.processing.experimentc.Iris26975COffModePolicy.acceptZslRequest(
                        cProducingRequest.get(CaptureRequest.NOISE_REDUCTION_MODE),cProducingRequest.get(CaptureRequest.EDGE_MODE))) {
                for(Image img:mIris26975CZslRingBuffer)if(img.getTimestamp()==cWitnessTs27061 &&
                        mIris26975CZslResultMap.get(cWitnessTs27061)==preview){paired27061=true;break;}
            }
            cSnapshotPair27061=paired27061;
        }
        final boolean cLockedGroup = !night && !cUserManualExposure && cCurrentRaw &&
                cRequestedAe!=null && cRequestedAe==CaptureRequest.CONTROL_AE_MODE_OFF &&
                cProducingRequest == mIris26976CLockedPreviewRequest;
        final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CDonorExposurePolicy.Pair donorExposure;
        final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CHighlightFreeze.Decision cHighlightDecision;
        try {
            final android.util.Range<Long> ss = cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            final android.util.Range<Integer> gain = cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            final Long maxFrame = cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
            final int expectedAe = cUserManualExposure || cLockedGroup ? CaptureRequest.CONTROL_AE_MODE_OFF : CaptureRequest.CONTROL_AE_MODE_ON;
            final boolean currentAe=cCurrentMeter && cRequestedAe!=null && cRequestedAe==expectedAe;
            // The producing request is proved; actual physical results, not reported
            // static bounds or a logical AE-mode echo, are donor exposure authority.
            if(cActualAe!=null && cActualAe!=expectedAe)
                Log.w(TAG,"IRIS_26976_C_PHYSICAL_AE_ECHO requested="+expectedAe+" actual="+cActualAe);
            final long minSs=ss==null?0L:ss.getLower(), maxSs=ss==null?0L:ss.getUpper();
            final int minIso=gain==null?0:gain.getLower(), maxIso=gain==null?0:gain.getUpper();
            // A new manual slider value can precede its corresponding Camera2 request.
            // Keep full explicit still values ONLY when the producing preview request
            // reflects them (including the original Night preview cap).
            final boolean manualRequestMatches = !cUserManualExposure ||
                    ((cActualAe==null || cActualAe==CaptureRequest.CONTROL_AE_MODE_OFF) &&
                    (cUserShutter==0.0 || (Double.isFinite(cUserShutter) && cUserShutter>0.0 &&
                        cRequestedShutter!=null && cRequestedShutter==Math.max(minSs,Math.min(maxSs,
                            night?Math.min(Math.round(cUserShutter),1_000_000_000L/15L):Math.round(cUserShutter))))) &&
                    (cUserIso==0.0 || (Double.isFinite(cUserIso) && cUserIso>0.0 && cRequestedIso!=null &&
                        cRequestedIso==Math.max(minIso,Math.min(maxIso,Math.round(cUserIso))))));
            final boolean requestReady=currentAe && manualRequestMatches;
            donorExposure = com.particlesdevs.photoncamera.processing.experimentc.Iris26975CDonorExposurePolicy.freezeConfirmed(
                    requestReady, cUserShutter, cUserIso, cActualShutter, cActualIso, cRequestedShutter, cRequestedIso,
                    minSs,maxSs,minIso,maxIso,maxFrame);
            Log.i(TAG,"IRIS_26996_C_SHUTTER_CONFIRMED current="+cCurrentMeter+" rawOwner="+cCurrentRaw+
                    " requestReady="+requestReady+" actual="+cActualShutter+"/"+cActualIso+
                    " selected="+donorExposure.shutterNs+"/"+donorExposure.iso+" night="+night);
            if(donorExposure.shutterNs<minSs || donorExposure.shutterNs>maxSs ||
                    donorExposure.iso<minIso || donorExposure.iso>maxIso)
                Log.w(TAG,"IRIS_26976_C_HAL_PAIR_PRESERVED actual="+donorExposure.shutterNs+"/"+donorExposure.iso+
                        " advertised="+minSs+".."+maxSs+" / "+minIso+".."+maxIso);
            final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement meter =
                    cUserManualExposure || !night || !requestReady ? null :
                            iris26975CMeterOwnRawAtShutter(cPhysicalCharacteristics,cPhysicalPreview,
                                donorExposure.shutterNs,donorExposure.iso);
            final boolean cHighlightCompatible = com.particlesdevs.photoncamera.processing.experimentc.Iris26975CDonorExposurePolicy.allowHighlightAdjustment(
                    cPhysicalPreview.get(CaptureResult.CONTROL_AE_ANTIBANDING_MODE),
                    cPhysicalPreview.get(CaptureResult.STATISTICS_SCENE_FLICKER));
            if (meter != null && meter.protectionEv > .03f && !cHighlightCompatible)
                Log.i(TAG,"IRIS_26975_C_HIGHLIGHT_DEFERRED preserveDonorMeteredFlickerExposure=true");
            long selectedSs=donorExposure.shutterNs;
            int selectedIso=donorExposure.iso;
            if(!night && !cUserManualExposure && requestReady && cCurrentRaw && !cSnapshotPair27061) {
                final com.particlesdevs.photoncamera.processing.experimentc.Iris26975CRawHighlightMeter.Measurement liveMeter=
                        iris26975CMeterOwnRawAtShutter(cPhysicalCharacteristics,cPhysicalPreview,selectedSs,selectedIso,true);
                if(liveMeter!=null && ss!=null && gain!=null) {
                    final int gyro=PhotonCamera.getGyro()==null?-1:PhotonCamera.getGyro().getFilteredShakiness();
                    final Float focal=cPhysicalPreview.get(CaptureResult.LENS_FOCAL_LENGTH);
                    final android.util.SizeF sensor=cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
                    final android.graphics.Rect active=cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                    final android.graphics.Rect crop=cPhysicalPreview.get(CaptureResult.SCALER_CROP_REGION);
                    float mm=focal!=null && sensor!=null && sensor.getWidth()>0f?36f*focal/sensor.getWidth():Float.NaN;
                    if(active!=null && crop!=null && crop.width()>0 && active.contains(crop))
                        mm*=Math.max(1f,(float)active.width()/crop.width());
                    final IrisZoomController.ZoomSnapshot zoom=IrisZoomController.snapshot();
                    if(Float.isFinite(zoom.residualSoftwareZoom)) mm*=Math.max(1f,zoom.residualSoftwareZoom);
                    final float protection;
                    synchronized(mZslBufferLock) { protection=mIris26979CTracking.protectionEv(); }
                    final com.particlesdevs.photoncamera.processing.experimentc.Iris26988CExposurePlan.Pair chosen=
                            com.particlesdevs.photoncamera.processing.experimentc.Iris26988CExposurePlan.plan(
                                    selectedSs,selectedIso,minSs,maxSs,minIso,maxIso,maxFrame==null?0L:maxFrame,
                                    gyro,mm,cPhysicalPreview.get(CaptureResult.STATISTICS_SCENE_FLICKER),
                                    liveMeter.mean,liveMeter.highlightSignal,liveMeter.peakSignal,liveMeter.clippedFraction,
                                    protection,liveMeter.protectionEv,previewTicket.isReady());
                    selectedSs=chosen.shutterNs;selectedIso=chosen.iso;
                    Log.i(TAG,"IRIS_27006_C_STILL_PRIORITY base="+donorExposure.shutterNs+"/"+donorExposure.iso+
                            " selected="+selectedSs+"/"+selectedIso+" ratio="+chosen.exposureRatio);
                }
            }
            // A real shutter-time RAW outranks a proposed future still exposure.
            // The unchanged auxiliary policy plans from its measured physical exposure.
            if(cSnapshotPair27061){
                Log.i(TAG,"IRIS_27061_SNAPSHOT_EXPOSURE actual="+cActualShutter+"/"+cActualIso+" proposed="+selectedSs+"/"+selectedIso);
                selectedSs=cActualShutter;selectedIso=cActualIso;
            }
            cHighlightDecision = com.particlesdevs.photoncamera.processing.experimentc.Iris26975CHighlightFreeze.freezeOwnMeter(
                    cUserManualExposure, selectedSs, selectedIso,
                    meter == null || !cHighlightCompatible ? Float.NaN : meter.protectionEv,
                    minSs,maxSs,minIso,maxIso);
        } catch (RuntimeException invalid) {
            Log.e(TAG,"IRIS_26975_C_DONOR_EXPOSURE_REJECT",invalid);
            iris26679RejectShutter("C_PHYSICAL_SENSOR_EXPOSURE_INVALID", "Experiment C cannot verify this physical RAW exposure");
            return;
        }
        final Long exposure = cHighlightDecision.exposureNs;
        final Integer iso = cHighlightDecision.iso;
        // Ring membership uses the ACTUAL physical pair. Post-shutter submits
        // the same locked preview request pair to reproduce HAL quantization.
        final android.util.Range<Long> cLegalSs=cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        final android.util.Range<Integer> cLegalIso=cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
        if(cLegalSs==null || cLegalIso==null) {
            iris26679RejectShutter("C_PHYSICAL_SENSOR_LIMITS_MISSING","Experiment C cannot command physical exposure");
            return;
        }
        final long cPostExposure = cLockedGroup && cRequestedShutter!=null && cRequestedShutter>0L
                ? cRequestedShutter : Math.max(cLegalSs.getLower(),Math.min(cLegalSs.getUpper(),exposure));
        final int cPostIso = cLockedGroup && cRequestedIso!=null && cRequestedIso>0
                ? cRequestedIso : Math.max(cLegalIso.getLower(),Math.min(cLegalIso.getUpper(),iso));
        Log.i(TAG,"IRIS_26976_C_SHUTTER_PAIR actual="+exposure+"/"+iso+
                " request="+cPostExposure+"/"+cPostIso+" epochLocked="+cLockedGroup);
        Log.i(TAG,"IRIS_26975_C_DONOR_SAME_EXPOSURE base=" + donorExposure.shutterNs + "/" + donorExposure.iso +
                " frozen=" + exposure + "/" + iso + " explicitManual=" + cUserManualExposure +
                " protectedEv=" + cHighlightDecision.appliedProtectionEv + " templateAntibanding=true");
        final int[] caps = cPhysicalCharacteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        boolean manual = false;
        if (caps != null) for (int cap : caps)
            if (cap == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
                manual = true;
        if (!manual || !iris26975CModeSupported(cPhysicalCharacteristics,
                CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES, CaptureRequest.CONTROL_AE_MODE_OFF) ||
                !iris26975CModeSupported(mCameraCharacteristics,
                CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES, CaptureRequest.CONTROL_AE_MODE_OFF) ||
                exposure == null || exposure <= 0L || iso == null || iso <= 0) {
            iris26679RejectShutter("C_FROZEN_MANUAL_EXPOSURE_MISSING",
                    "Camera cannot supply exact normal RAW exposure");
            return;
        }
        Integer currentOrientation = ((PhotonCamera.getGravity().getCameraRotation(iris27008Orientation(mSensorOrientation, cActualRoute)) % 360) + 360) % 360;
        final Integer compensationSteps = night ? cProducingRequest.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION) :
                (getParamController()==null?0:getParamController().EV);
        final android.util.Rational compensationStep = (night?cPhysicalCharacteristics:mCameraCharacteristics).get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        final float cCaptureCompensation = cUserManualExposure || compensationSteps == null || compensationStep == null
                ? 0f : compensationSteps * compensationStep.floatValue();
        final long shutterMillis = System.currentTimeMillis();
        final CameraCaptureSession captureSession = mCaptureSession;
        final Handler captureHandler = mBackgroundHandler;
        final ImageReader cReader = mImageReaderRaw;
        final com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession[] ownerHolder =
                new com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession[1];
        /* IRIS_26972_C_SEQUENCE_END_FENCE
         * An early C error MUST NOT hand the shared RAW reader to A/B/Night
         * while Camera2 still owes frames from the submitted 30-frame burst.
         * Both terminal delivery and exact sequence-end/abort are mandatory.
         */
        final com.particlesdevs.photoncamera.processing.experimentc.Iris26972CSequenceFence
                cSequenceFence = new com.particlesdevs.photoncamera.processing.experimentc
                    .Iris26972CSequenceFence();
        final boolean[] cBurstCallEntered = new boolean[]{false};
        final int[] cActiveSequence = new int[]{-1};
        final java.util.concurrent.atomic.AtomicBoolean cUiSequenceCompleted = new java.util.concurrent.atomic.AtomicBoolean();
        final java.util.concurrent.atomic.AtomicBoolean cHardRecovery27003 = new java.util.concurrent.atomic.AtomicBoolean();
        final Runnable cCompleteUiSequence = () -> {
            if (cUiSequenceCompleted.compareAndSet(false, true))
                cameraEventsListener.onCaptureSequenceCompleted("Experiment C RAW exposure sequence complete");
        };
        final Runnable cReleaseAfterSequence = () -> {
            if (cHardRecovery27003.get() || !cSequenceFence.takeReleasePermit()) return;
            captureHandler.postDelayed(() -> {
                if (cHardRecovery27003.get()) return;
                final android.os.HandlerThread cIoThread = mIris26974CRawCallbackThread;
                if (mIris26972CShutterSession == ownerHolder[0] && cIoThread != null) {
                    // Barrier runs after all already-queued C RAW callbacks. The C
                    // session remains exclusive until the normal RAW reader listener
                    // is restored; no callback may flow back to A/B too early.
                    new Handler(cIoThread.getLooper()).post(() -> {
                        if (cHardRecovery27003.get() || ownerHolder[0] == null || mIris26972CShutterSession != ownerHolder[0]) return;
                        if (mImageReaderRaw == cReader && mBackgroundHandler == captureHandler) {
                            cReader.setOnImageAvailableListener(
                                    mOnRawImageAvailableListener, captureHandler);
                            mIris26972CShutterSession = null;
                            captureHandler.post(() -> {
                                if(mCaptureSession==captureSession && mIris26972CShutterSession==null)
                                    rebuildPreviewBuilder();
                            });
                        }
                        if (mIris26974CRawCallbackThread == cIoThread)
                            mIris26974CRawCallbackThread = null;
                        cIoThread.quitSafely();
                        Log.i(TAG, "IRIS_26974_C_RAW_READER_RELEASED " +
                                "sequenceEnd=true terminal=true");
                    });
                } else if (mIris26972CShutterSession == ownerHolder[0]) {
                    mIris26972CShutterSession = null;
                    if(mCaptureSession==captureSession) rebuildPreviewBuilder();
                }
            }, 0L);
        };
        /* IRIS_26975_C_PRE_SHUTTER_ZSL_OWNERSHIP
         * Keep real, timestamp-paired normal RAWs from the camera's existing
         * bounded preview ring. This C-only shutter owns selected Images;
         * unselected preview frames remain the ring's responsibility until
         * the existing C stop/flush below. Never synthesize preview totals.
         * Allow all selected frames to be pre-shutter when Iris has enough valid RAW leases.
         */
        final java.util.ArrayList<Image> cPreShutterImages = new java.util.ArrayList<>();
        final java.util.ArrayList<TotalCaptureResult> cPreShutterTotals =
                new java.util.ArrayList<>();
        final int[] cZslRejections = new int[6]; // unpaired/owner, HAL policy, physical, geometry, exposure, ring size
        synchronized (mZslBufferLock) {
            cZslRejections[5] = mIris26975CZslRingBuffer.size();
            // Iris Night is a fresh post-shutter RAW acquisition. A C-selected
            // Night session must never borrow the Motion/ZSL pre-shutter ring.
            // Keep the normal C ZSL behavior unchanged.
            if (!night && cCurrentRaw && (!cAuxEligible27020 || cSnapshotPair27061)) {
            final java.util.ArrayList<Image> eligible = new java.util.ArrayList<>();
            final java.util.HashMap<Long, TotalCaptureResult> paired = new java.util.HashMap<>();
            for (Image image : mIris26975CZslRingBuffer) {
                if (image == null || image.getTimestamp() <= 0 ||
                        (cAuxEligible27020 && image.getTimestamp()>cWitnessTs27061)) { cZslRejections[0]++; continue; }
                final TotalCaptureResult total = mIris26975CZslResultMap.get(image.getTimestamp());
                if (total == null || total.getRequest() != mIris26975CProvenRawPreviewRequest ||
                        !java.util.Objects.equals(total.get(CaptureResult.SENSOR_TIMESTAMP),
                                image.getTimestamp())) { cZslRejections[0]++; continue; }
                // Do not inherit A/B preview HAL processing into Experiment C.
                // Unlike fresh C RAW requests, a historical ZSL frame may have
                // been submitted before C asserted NR/EDGE OFF. Require the
                // ACTUAL immutable producing Camera2 request to prove both.
                // Missing fields are not evidence of OFF: reject that ZSL
                // candidate and let the C-owned post-shutter RAW burst fill it.
                final Integer cZslNr = total.getRequest().get(
                        CaptureRequest.NOISE_REDUCTION_MODE);
                final Integer cZslEdge = total.getRequest().get(CaptureRequest.EDGE_MODE);
                if (!com.particlesdevs.photoncamera.processing.experimentc
                        .Iris26975COffModePolicy.acceptZslRequest(
                                cZslNr, cZslEdge)) { cZslRejections[1]++; continue; }
                final CaptureResult exactPhysical = physicalID.equals(mCameraDevice.getId())
                        ? total : total.getPhysicalCameraResults().get(physicalID);
                if (exactPhysical == null ||
                        !java.util.Objects.equals(
                                exactPhysical.get(CaptureResult.SENSOR_TIMESTAMP),image.getTimestamp()))
                    { cZslRejections[2]++; continue; }
                // A real pre-shutter RAW cannot be fused across a physical
                // lens zoom/crop or focus change. Exposure alone is insufficient:
                // otherwise a zoom gesture just before shutter mixes different
                // scene geometry and makes the frozen output crop incorrect.
                final android.graphics.Rect shutterPhysicalCrop = cPhysicalPreview == null
                        ? null : cPhysicalPreview.get(CaptureResult.SCALER_CROP_REGION);
                final android.graphics.Rect samplePhysicalCrop = exactPhysical.get(
                        CaptureResult.SCALER_CROP_REGION);
                if ((cAuxEligible27020 && !java.util.Objects.equals(shutterPhysicalCrop,samplePhysicalCrop)) ||
                        (shutterPhysicalCrop != null && !shutterPhysicalCrop.equals(samplePhysicalCrop))) { cZslRejections[3]++; continue; }
                if (android.os.Build.VERSION.SDK_INT >= 30 && cPhysicalPreview != null) {
                    final Float shutterPhysicalZoom = cPhysicalPreview.get(
                            CaptureResult.CONTROL_ZOOM_RATIO);
                    final Float samplePhysicalZoom = exactPhysical.get(
                            CaptureResult.CONTROL_ZOOM_RATIO);
                    if(cAuxEligible27020 && !java.util.Objects.equals(shutterPhysicalZoom,samplePhysicalZoom)) { cZslRejections[3]++; continue; }
                    if (shutterPhysicalZoom != null && Float.isFinite(shutterPhysicalZoom) &&
                            shutterPhysicalZoom > 0f && (samplePhysicalZoom == null ||
                            !Float.isFinite(samplePhysicalZoom) ||
                            Math.abs(samplePhysicalZoom - shutterPhysicalZoom) >
                                    .005f * shutterPhysicalZoom)) { cZslRejections[3]++; continue; }
                }
                if (cPhysicalPreview != null) {
                    final Float shutterFocus = cPhysicalPreview.get(
                            CaptureResult.LENS_FOCUS_DISTANCE);
                    final Float sampleFocus = exactPhysical.get(
                            CaptureResult.LENS_FOCUS_DISTANCE);
                    if(cAuxEligible27020 && ((shutterFocus==null)!=(sampleFocus==null) ||
                            (shutterFocus!=null && (!Float.isFinite(shutterFocus)||!Float.isFinite(sampleFocus))))) { cZslRejections[3]++; continue; }
                    if (shutterFocus != null && Float.isFinite(shutterFocus) &&
                            shutterFocus >= 0f && (sampleFocus == null ||
                            !Float.isFinite(sampleFocus) ||
                            Math.abs(shutterFocus - sampleFocus) >
                                    (cAuxEligible27020 ? Math.min(.05f,Math.max(.02f,.03f*shutterFocus)) : Math.max(.02f, .03f * shutterFocus)))) { cZslRejections[3]++; continue; }
                }
                final Long normalExposure = exactPhysical.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                final Integer normalIso = exactPhysical.get(CaptureResult.SENSOR_SENSITIVITY);
                if (normalExposure == null || normalIso == null ||
                        normalExposure <= 0 || normalIso <= 0) { cZslRejections[4]++; continue; }
                // A matching EV product is NOT enough for a pre-shutter C
                // frame: 1/50s ISO800 and 1/100s ISO1600 have different
                // motion blur and noise. Freeze Iris's actual chosen SS and
                // ISO as independent sensor values, never just their product.
                if (normalExposure.longValue() != exposure.longValue() ||
                        normalIso.intValue() != iso.intValue()) { cZslRejections[4]++; continue; }
                eligible.add(image);
                paired.put(image.getTimestamp(), total);
            }
            // Do not exceed bounded pre-shutter RAW lease headroom. Remaining
            // frames are exact post-shutter requests, with frozen SS/ISO.
            // Keep three ImageReader acquisitions free for the repeating preview;
            // exhausting HAL leases for historical images could deadlock capture.
            final int maxPreShutter = Math.max(0, Math.min(frames,
                    cReader.getMaxImages() - 3));
            eligible.sort(java.util.Comparator.comparingLong(Image::getTimestamp));
            if(cAuxEligible27020 && !paired.containsKey(cWitnessTs27061))eligible.clear();
            if(cAuxEligible27020 && eligible.size()>1) {
                long[] ts=new long[eligible.size()];
                for(int i=0;i<ts.length;i++)ts[i]=eligible.get(i).getTimestamp();
                Long cadence=cPhysicalPreview.get(CaptureResult.SENSOR_FRAME_DURATION);
                int start=com.particlesdevs.photoncamera.processing.experimentc.Iris27062CSnapshotPolicy.contiguousSuffix(ts,cadence==null?0L:cadence);
                if(start>0){
                    Log.i(TAG,"IRIS_27062_ZSL_GAP_PRUNE stale="+start);
                    eligible.subList(0,start).clear();
                }
            }
            // A partial unlocked AE group may not be reproducible by a fresh AE-OFF request
            // (observed ISO 6404 versus request limit 6400). Only all-pre-shutter or
            // an identical proved locked request may seed a mixed pre/post group.
            final boolean retainPartial27004=cLockedGroup || (cUserManualExposure &&
                    cRequestedAe!=null && cRequestedAe==CaptureRequest.CONTROL_AE_MODE_OFF &&
                    cRequestedShutter!=null && cRequestedShutter.longValue()==cPostExposure &&
                    cRequestedIso!=null && cRequestedIso.intValue()==cPostIso &&
                    exposure.longValue()==cPostExposure && iso.intValue()==cPostIso);
            final int retainedLimit27004=cAuxEligible27020 || retainPartial27004 || Math.min(eligible.size(),maxPreShutter)==frames ? maxPreShutter : 0;
            if (retainedLimit27004==0 && !eligible.isEmpty()) Log.i(TAG,"IRIS_27004_C_FRESH_EXACT_GROUP actual="+
                    exposure+"/"+iso+" request="+cPostExposure+"/"+cPostIso+" discardedPre="+eligible.size());
            final int from = Math.max(0, eligible.size() - retainedLimit27004);
            java.util.HashSet<Image> take = new java.util.HashSet<>();
            for (int i = from; i < eligible.size(); i++) take.add(eligible.get(i));
            final java.util.Iterator<Image> ring = mIris26975CZslRingBuffer.iterator();
            while (ring.hasNext()) {
                final Image image = ring.next();
                if (image != null && take.contains(image)) {
                    ring.remove();
                    cPreShutterImages.add(image);
                    cPreShutterTotals.add(paired.get(image.getTimestamp()));
                }
            }
            cPreShutterImages.sort(java.util.Comparator.comparingLong(Image::getTimestamp));
            cPreShutterTotals.clear();
            for(Image held:cPreShutterImages) cPreShutterTotals.add(paired.get(held.getTimestamp()));
            }
        }
        Log.i(TAG, "IRIS_26975_C_ZSL_FROZEN mode=" + (night ? "NIGHT_FRESH" : "NORMAL_ZSL") +
                " pre=" + cPreShutterImages.size() +
                " post=" + (frames - cPreShutterImages.size()) + " target=" + frames);
        if (!night) Log.i(TAG,"IRIS_26989_C_ZSL_ADMISSION locked="+cLockedGroup+" explicit="+cUserManualExposure+
                " ring="+cZslRejections[5]+" unpairedOrOwner="+cZslRejections[0]+" halPolicy="+cZslRejections[1]+
                " physical="+cZslRejections[2]+" geometry="+cZslRejections[3]+" exposure="+cZslRejections[4]);
        /* IRIS_26975_C_SHUTTER_FROZEN_PHYSICAL_ZOOM
         * Camera2's scaler crop uses active-array sensor coordinates, not
         * JPEG/UI crop coordinates. Map it once to the RAW reader grid.
         * Pixel orientation is baked exactly once, not applied again via EXIF.
         */
        final com.hinnka.mycamera.processor.experimentc.Iris26977CPhysicalGeometry.Frozen cDonorGeometry;
        final com.particlesdevs.photoncamera.processing.experimentc.Iris26975COutputGeometry cOutputGeometry;
        try {
            final IrisZoomController.ZoomSnapshot zoom27003 = IrisZoomController.snapshot();
            final boolean photoRear27003 = !night && Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                    cPhysicalCharacteristics.get(CameraCharacteristics.LENS_FACING));
            if (photoRear27003 && !java.util.Objects.equals(zoom27003.ownerCameraId,cActualRoute.provenOwnerId))
                throw new IllegalStateException("C shutter zoom owner differs from physical route");
            cDonorGeometry = com.hinnka.mycamera.processor.experimentc.Iris26977CPhysicalGeometry.freezePhotoZoom27003(
                    cReader.getWidth(), cReader.getHeight(), cPhysicalCharacteristics, cPhysicalPreview, currentOrientation,
                    photoRear27003 ? zoom27003.outputLocalZoom : 1f,
                    photoRear27003 ? zoom27003.residualSoftwareZoom : 1f, cActualRoute.opticalInverted);
            cOutputGeometry = cDonorGeometry.getGeometry();
            Log.i(TAG,"IRIS_26975_C_FROZEN_CROP " + cOutputGeometry.cropLeft + "," + cOutputGeometry.cropTop + ".." +
                    cOutputGeometry.cropRight + "," + cOutputGeometry.cropBottom + " physical=" + physicalID +
                    " rotation=" + currentOrientation);
        } catch (RuntimeException cropFailure) {
            for (Image held : cPreShutterImages) {
                try { held.close(); } catch (RuntimeException ignored) {}
            }
            iris26679RejectShutter("C_PHYSICAL_CROP_UNAVAILABLE",
                    "Experiment C requires physical shutter-frozen zoom/crop");
            Log.e(TAG,"IRIS_26975_C_PHYSICAL_CROP_FAILED",cropFailure);
            return;
        }
        final com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner;
        try {
            owner = new com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession(
                    PhotonCamera.getApplicationContextStatic(), mCameraManager,
                    mCameraDevice.getId(), physicalID, cActualRoute.requestedOwnerId, frames, night, mImageReaderRaw,
                    currentOrientation, shutterMillis,
                    (uri, error) -> {
                        Runnable deliver = () -> {
                            if (ownerHolder[0] == null || mIris26972CShutterSession != ownerHolder[0]) return;
                            // The C reader remains exclusive until Camera2
                            // confirms the full sequence ended or was aborted.
                            // Merely observing a terminal error is NOT proof
                            // that no late RAW_SENSOR Image will arrive.
                            if (night && uri == null && !cSequenceFence.isSequenceEnded() &&
                                    mCaptureSession == captureSession) {
                                try { captureSession.abortCaptures(); }
                                catch (Exception abortError) {
                                    Log.w(TAG, "IRIS_26972_C_ABORT_SEQUENCE_FAILED",
                                            abortError);
                                }
                            }
                            // The release barrier restores RAW preview only after both owners are done.
                            mState = STATE_PREVIEW;
                            Log.i(TAG, "IRIS_26974_C_TERMINAL " +
                                    "saved=" + (uri != null) + " sequenceEnd=" +
                                    cSequenceFence.isSequenceEnded());
                            try {
                                final boolean uiOwned = iris26978CFinishUi(ownerHolder[0]);
                                if (!night && !uiOwned && cHardRecovery27003.get()) return;
                                cCompleteUiSequence.run();
                                if (uri == null) {
                                    Log.e(TAG, "IRIS_26972_C_NO_IMAGE: " + String.valueOf(error));
                                    cameraEventsListener.onProcessingError("Experiment C: " +
                                            (error == null ? "no authenticated image" : error));
                                } else {
                                    cameraEventsListener.onProcessingFinished("Experiment C capture saved");
                                    cameraEventsListener.onRequestTriggerMediaScanner(uri);
                                }
                            } finally {
                                // Even a throwing UI callback cannot retain
                                // C's exclusive RAW reader after Camera2 has
                                // acknowledged the sequence's final frame.
                                cSequenceFence.markTerminalDelivered();
                                if(cAuxEligible27020 && (cAuxPhase27020.compareAndSet(1,3)||cAuxPhase27020.compareAndSet(5,3)))
                                    cSequenceFence.markCameraSequenceEnded();
                                cReleaseAfterSequence.run();
                            }
                        };
                        if (night) {
                            if (captureHandler != null) captureHandler.post(deliver);
                            else deliver.run();
                        } else {
                            // Terminal UI cannot wait on a blocked HAL abort or capture handler.
                            activity.runOnUiThread(deliver);
                            if (uri == null && !cSequenceFence.isSequenceEnded()) {
                                captureHandler.post(() -> {
                                    if (mIris26972CShutterSession != ownerHolder[0] ||
                                            mCaptureSession != captureSession || cHardRecovery27003.get() ||
                                            cSequenceFence.isSequenceEnded()) return;
                                    try { captureSession.abortCaptures(); }
                                    catch (Exception error27003) { Log.w(TAG,"IRIS_27003_C_ABORT_FAILED",error27003); }
                                });
                            }
                        }
                    }, cPreShutterImages, cPreShutterTotals, cOutputGeometry,
                    (double)exposure * iso, previewTicket, cCaptureCompensation, cDonorGeometry,
                    cRawSaver27020, cAuxEligible27020);
        } catch (RuntimeException creation) {
            Log.e(TAG, "IRIS_26972_C_PRE_SHUTTER_ABORT "+creation.getMessage());
            for (Image held : cPreShutterImages) {
                try { held.close(); } catch (RuntimeException ignored) {}
            }
            iris26679RejectShutter("C_EXACT_RAW_PRECHECK_FAILED",
                    "Experiment C cannot safely acquire this RAW burst");
            return;
        }
        try { previewTicket.transfer(); }
        catch (RuntimeException cancelledPreview) {
            owner.close();
            iris26679RejectShutter("C_PREVIEW_CANCELLED", "Experiment C shutter preview cancelled");
            return;
        }
        ownerHolder[0] = owner;
        if (!night) owner.setReadyListener(() -> {
            final long readyNs=android.os.SystemClock.elapsedRealtimeNanos();
            if (!captureHandler.post(() -> {
                if (mIris26972CShutterSession!=owner || cSequenceFence.isTerminalDelivered() || cHardRecovery27003.get()) return;
                cCompleteUiSequence.run();
                Log.i(TAG,"IRIS_26989_C_ALL_RAW_READY frames="+frames+" shutterEntryToReadyMs="+
                        ((readyNs-shutterAdmissionNs)/1000000L)+" uiDispatchMs="+
                        ((android.os.SystemClock.elapsedRealtimeNanos()-readyNs)/1000000L));
                if(!cAuxEligible27020)cameraEventsListener.onProcessingStarted("Experiment C complete RAW burst processing");
            })) throw new IllegalStateException("C complete RAW UI handler closed");
        });
        // Complete the contiguous NORMAL snapshot/top-up before auxiliary acquisition.
        // A single auxiliary phase follows; it never interrupts the NORMAL stack.
        final Runnable[] cContinueNormals27047 = new Runnable[1];
        // Retain the original builder only for the fresh direct-camera HDR pilot.
        // Building a separate recovery request later does not mutate any submitted request.
        final CaptureRequest.Builder[] cRetryNormalBuilder27050 = new CaptureRequest.Builder[1];
        final float[] cRetryFocus27050 = {Float.NaN};
        // Match the producing preview's WB mode for fresh C still requests.
        // Only explicit manual WB copies manual color-correction controls;
        // AUTO remains HAL-driven and uses the existing supported AWB lock.
        final java.util.function.Consumer<CaptureRequest.Builder> cApplyWb27059 = b -> {
            final Integer mode=cProducingRequest.get(CaptureRequest.CONTROL_AWB_MODE);
            if(mode!=null)b.set(CaptureRequest.CONTROL_AWB_MODE,mode);
            if(mode!=null&&mode==CaptureRequest.CONTROL_AWB_MODE_OFF){
                final Integer correction=cProducingRequest.get(CaptureRequest.COLOR_CORRECTION_MODE);
                final android.hardware.camera2.params.RggbChannelVector gains=cProducingRequest.get(CaptureRequest.COLOR_CORRECTION_GAINS);
                final ColorSpaceTransform transform=cProducingRequest.get(CaptureRequest.COLOR_CORRECTION_TRANSFORM);
                if(correction!=null)b.set(CaptureRequest.COLOR_CORRECTION_MODE,correction);
                if(gains!=null)b.set(CaptureRequest.COLOR_CORRECTION_GAINS,gains);
                if(transform!=null)b.set(CaptureRequest.COLOR_CORRECTION_TRANSFORM,transform);
            }
            final Boolean available=mCameraCharacteristics==null?null:mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE);
            if(Boolean.TRUE.equals(available))b.set(CaptureRequest.CONTROL_AWB_LOCK,mode==null||mode==CaptureRequest.CONTROL_AWB_MODE_AUTO);
        };
        final java.util.function.BiConsumer<CaptureRequest.Builder,Float> cFreezeFocus27061=(b,focus)->{
            if(focus==null||!Float.isFinite(focus)||focus<0f)return;
            try {
                final Float minFocus=cPhysicalCharacteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
                final int[] modes=cPhysicalCharacteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
                final CameraCharacteristics opened=mCameraManager.getCameraCharacteristics(cActualRoute.openedDeviceId);
                final java.util.List<CaptureRequest.Key<?>> keys=opened.getAvailableCaptureRequestKeys();
                final boolean direct=cActualRoute.openedDeviceId.equals(cActualRoute.characteristicsId);
                final java.util.List<CaptureRequest.Key<?>> physicalKeys=android.os.Build.VERSION.SDK_INT>=28&&!direct?opened.getAvailablePhysicalCameraRequestKeys():null;
                boolean afOff=false;if(modes!=null)for(int mode:modes)if(mode==CaptureRequest.CONTROL_AF_MODE_OFF)afOff=true;
                if(minFocus==null||minFocus<=0f||focus>minFocus||!afOff||keys==null||
                        !keys.contains(CaptureRequest.CONTROL_AF_MODE)||!keys.contains(CaptureRequest.LENS_FOCUS_DISTANCE)||
                        (!direct&&(physicalKeys==null||!physicalKeys.contains(CaptureRequest.CONTROL_AF_MODE)||!physicalKeys.contains(CaptureRequest.LENS_FOCUS_DISTANCE))))return;
                b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);
                b.set(CaptureRequest.LENS_FOCUS_DISTANCE,focus);
                if(!direct){b.setPhysicalCameraKey(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF,cActualRoute.characteristicsId);
                    b.setPhysicalCameraKey(CaptureRequest.LENS_FOCUS_DISTANCE,focus,cActualRoute.characteristicsId);}
            }catch(CameraAccessException|RuntimeException unsupported){Log.w(TAG,"IRIS_27061_NORMAL_FOCUS_LOCK_UNAVAILABLE",unsupported);}
        };
        final Runnable cFinishAux27020 = () -> {
            if(!cAuxPhase27020.compareAndSet(2,5)&&!cAuxPhase27020.compareAndSet(1,5))return;
            if(cSequenceFence.isTerminalDelivered() || mIris26972CShutterSession!=owner || cHardRecovery27003.get()) {
                if(cAuxPhase27020.compareAndSet(5,3))cSequenceFence.markCameraSequenceEnded();
                cReleaseAfterSequence.run();return;
            }
            owner.onAuxSequenceEnded27020();
            captureHandler.postDelayed(owner::onAuxDrainDeadline27020,500L);
        };
        if(cAuxEligible27020)owner.setHdrAuxiliaryLauncher27047(plan -> {
            if(!captureHandler.post(() -> {
                if(cAuxPhase27020.get()!=1)return;
                if(plan.isEmpty() || cSequenceFence.isTerminalDelivered() || !owner.isCollecting() ||
                        mCaptureSession!=captureSession || mIris26972CShutterSession!=owner || cHardRecovery27003.get()) {
                    cFinishAux27020.run();return;
                }
                final java.util.IdentityHashMap<CaptureRequest,com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request> identities = new java.util.IdentityHashMap<>();
                final java.util.ArrayList<CaptureRequest> auxRequests = new java.util.ArrayList<>(plan.size());
                try {
                    final float auxFocus27022=owner.auxiliaryReferenceFocus27022();
                    final Float minFocus27022=cPhysicalCharacteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
                    final int[] afModes27022=cPhysicalCharacteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
                    final CameraCharacteristics opened27022=mCameraManager.getCameraCharacteristics(cActualRoute.openedDeviceId);
                    final java.util.List<CaptureRequest.Key<?>> openedKeys27022=opened27022.getAvailableCaptureRequestKeys();
                    boolean afOff27022=false;
                    if(afModes27022!=null)for(int mode:afModes27022)if(mode==CaptureRequest.CONTROL_AF_MODE_OFF)afOff27022=true;
                    final boolean direct27022=cActualRoute.openedDeviceId.equals(cActualRoute.characteristicsId);
                    final java.util.List<CaptureRequest.Key<?>> physicalKeys27022=android.os.Build.VERSION.SDK_INT>=28&&!direct27022
                            ?opened27022.getAvailablePhysicalCameraRequestKeys():null;
                    final boolean focusFrozen27022=Float.isFinite(auxFocus27022)&&auxFocus27022>=0f&&minFocus27022!=null&&minFocus27022>0f&&auxFocus27022<=minFocus27022&&afOff27022&&
                            openedKeys27022!=null&&openedKeys27022.contains(CaptureRequest.CONTROL_AF_MODE)&&openedKeys27022.contains(CaptureRequest.LENS_FOCUS_DISTANCE)&&
                            (direct27022||(physicalKeys27022!=null&&physicalKeys27022.contains(CaptureRequest.CONTROL_AF_MODE)&&physicalKeys27022.contains(CaptureRequest.LENS_FOCUS_DISTANCE)));
                    Log.i(TAG,"IRIS_27022_AUX_FOCUS_LOCK supported="+focusFrozen27022+" reference="+auxFocus27022+" direct="+direct27022);
                    // Limit the retry to the proven direct-camera capability; locked preview
                    // request identity and logical/physical routing remain unchanged.
                    if(focusFrozen27022 && direct27022 && !cLockedGroup) cRetryFocus27050[0]=auxFocus27022;
                    for(com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request r:plan) {
                        CaptureRequest.Builder b=mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                        b.addTarget(cReader.getSurface());
                        b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
                        b.set(CaptureRequest.CONTROL_AE_LOCK,false);
                        b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,r.shutterNs);
                        b.set(CaptureRequest.SENSOR_SENSITIVITY,r.iso);
                        final Long maxDuration27062=cPhysicalCharacteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
                        if(openedKeys27022!=null && openedKeys27022.contains(CaptureRequest.SENSOR_FRAME_DURATION) && maxDuration27062!=null && maxDuration27062>=r.shutterNs) {
                            final long duration27062=Math.min(maxDuration27062,Math.max(33_333_333L,r.shutterNs+2_000_000L));
                            b.set(CaptureRequest.SENSOR_FRAME_DURATION,duration27062);
                            if(!direct27022 && physicalKeys27022!=null && physicalKeys27022.contains(CaptureRequest.SENSOR_FRAME_DURATION))
                                b.setPhysicalCameraKey(CaptureRequest.SENSOR_FRAME_DURATION,duration27062,cActualRoute.characteristicsId);
                        }
                        b.set(CaptureRequest.FLASH_MODE,CaptureRequest.FLASH_MODE_OFF);
                        b.set(CaptureRequest.NOISE_REDUCTION_MODE,CaptureRequest.NOISE_REDUCTION_MODE_OFF);
                        b.set(CaptureRequest.EDGE_MODE,CaptureRequest.EDGE_MODE_OFF);
                        final android.graphics.Rect crop=cProducingRequest.get(CaptureRequest.SCALER_CROP_REGION);
                        if(crop!=null)b.set(CaptureRequest.SCALER_CROP_REGION,crop);
                        if(android.os.Build.VERSION.SDK_INT>=30) {
                            final Float zoom=cProducingRequest.get(CaptureRequest.CONTROL_ZOOM_RATIO);
                            if(zoom!=null)b.set(CaptureRequest.CONTROL_ZOOM_RATIO,zoom);
                        }
                        final Integer af=cProducingRequest.get(CaptureRequest.CONTROL_AF_MODE);
                        if(focusFrozen27022) {
                            b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);
                            b.set(CaptureRequest.LENS_FOCUS_DISTANCE,auxFocus27022);
                            if(!direct27022&&android.os.Build.VERSION.SDK_INT>=28) {
                                b.setPhysicalCameraKey(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF,cActualRoute.characteristicsId);
                                b.setPhysicalCameraKey(CaptureRequest.LENS_FOCUS_DISTANCE,auxFocus27022,cActualRoute.characteristicsId);
                            }
                        } else if(af!=null)b.set(CaptureRequest.CONTROL_AF_MODE,af);
                        if(!focusFrozen27022&&af!=null&&af==CaptureRequest.CONTROL_AF_MODE_OFF) {
                            final Float focus=cProducingRequest.get(CaptureRequest.LENS_FOCUS_DISTANCE);
                            if(focus!=null&&Float.isFinite(focus)&&focus>=0)b.set(CaptureRequest.LENS_FOCUS_DISTANCE,focus);
                        }
                        if(cLensShadingModes!=null)for(int mode:cLensShadingModes)if(mode==CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON) {
                            b.set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,mode);break;
                        }
                        cApplyWb27059.accept(b);
                        b.setTag(r);
                        CaptureRequest request=b.build();identities.put(request,r);auxRequests.add(request);
                    }
                } catch(CameraAccessException|RuntimeException unavailable) {
                    Log.w(TAG,"IRIS_27020_AUX_REQUEST_SKIPPED",unavailable);
                    cFinishAux27020.run();return;
                }
                // Do not reset or fabricate the normal fence if the UI terminal won.
                if(!cAuxPhase27020.compareAndSet(1,2))return;
                cBurstCallEntered[0]=true;
                try {
                    cActiveSequence[0]=captureSession.captureBurst(auxRequests,new CameraCaptureSession.CaptureCallback(){
                        @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,@NonNull CaptureRequest request,long ts,long number){
                            if(session!=captureSession||mIris26972CShutterSession!=owner||cAuxPhase27020.get()!=2)return;
                            com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request r=identities.get(request);
                            if(r!=null){iris26972CRetireSensorTimestamp(ts);owner.onAuxStarted27020(r,ts,number);}
                        }
                        @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,@NonNull CaptureRequest request,@NonNull TotalCaptureResult total){
                            if(session!=captureSession||mIris26972CShutterSession!=owner||cAuxPhase27020.get()!=2)return;
                            com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request r=identities.get(request);
                            if(r!=null)owner.onAuxTotal27020(r,total);
                        }
                        @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,@NonNull CaptureRequest request,@NonNull android.hardware.camera2.CaptureFailure failure){
                            if(session!=captureSession||mIris26972CShutterSession!=owner||cAuxPhase27020.get()!=2)return;
                            com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy.Request r=identities.get(request);
                            if(r!=null)owner.onAuxFailed27020(r);
                        }
                        @Override public void onCaptureSequenceCompleted(@NonNull CameraCaptureSession session,int sequenceId,long frameNumber){
                            if(session==captureSession&&sequenceId==cActiveSequence[0]&&cAuxPhase27020.get()==2)cFinishAux27020.run();
                        }
                        @Override public void onCaptureSequenceAborted(@NonNull CameraCaptureSession session,int sequenceId){
                            if(session==captureSession&&sequenceId==cActiveSequence[0]&&cAuxPhase27020.get()==2)cFinishAux27020.run();
                        }
                    },captureHandler);
                    Log.i(TAG,"IRIS_27020_AUX_SUBMITTED count="+auxRequests.size());
                } catch(CameraAccessException|RuntimeException uncertain) {
                    // A throwing HAL call is not an acknowledgement. No remaining
                    // NORMALs may be submitted until the exact session retires.
                    Log.w(TAG,"IRIS_27047_AUX_SUBMIT_UNCERTAIN",uncertain);
                    try{captureSession.abortCaptures();}catch(Exception ignored){}
                    owner.onCaptureFailed("HDR auxiliary submission uncertain");
                }
            }))throw new IllegalStateException("auxiliary Camera2 handler closed");
        }, () -> {
            if(!captureHandler.post(() -> {
                if(cContinueNormals27047[0]==null){owner.onCaptureFailed("HDR NORMAL continuation missing");return;}
                cContinueNormals27047[0].run();
            }))throw new IllegalStateException("HDR NORMAL continuation handler closed");
        });
        // These tags prove per-request ownership even if another Camera2 client
        // emits TotalCaptureResults on the same background Handler.
        final java.util.ArrayList<CaptureRequest> requests = new java.util.ArrayList<>(frames);
        final boolean cReuseLocked27061=cLockedGroup&&!cAuxEligible27020;
        try {
            for (int i = cPreShutterImages.size(); i < frames; i++) {
                if(cReuseLocked27061) { requests.add(cProducingRequest); continue; }
                CaptureRequest.Builder b = mCameraDevice.createCaptureRequest(
                        CameraDevice.TEMPLATE_STILL_CAPTURE);
                b.addTarget(mImageReaderRaw.getSurface());
                // Same-exposure NORMAL top-ups can drive the already-configured
                // preview surface; bracketed SHORT/LONG never target it.
                if(cAuxEligible27020 && surface!=null && surface.isValid())b.addTarget(surface);
                b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
                b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, cPostExposure);
                b.set(CaptureRequest.SENSOR_SENSITIVITY, cPostIso);
                if (!night) {
                    final android.graphics.Rect provedCrop=cProducingRequest.get(CaptureRequest.SCALER_CROP_REGION);
                    if(provedCrop!=null) b.set(CaptureRequest.SCALER_CROP_REGION,provedCrop);
                    if(android.os.Build.VERSION.SDK_INT>=30) {
                        final Float provedZoom=cProducingRequest.get(CaptureRequest.CONTROL_ZOOM_RATIO);
                        if(provedZoom!=null) b.set(CaptureRequest.CONTROL_ZOOM_RATIO,provedZoom);
                    }
                }
                b.set(CaptureRequest.CONTROL_AE_LOCK, false);
                // Donor still request uses the lowest-upper FPS range for explicit manual capture.
                // For auto-to-manual RAWmax freeze, donor leaves frame duration / antibanding at template defaults.
                if (cUserManualExposure) {
                    android.util.Range<Integer>[] fps = cPhysicalCharacteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
                    android.util.Range<Integer> lowest = null;
                    if (fps != null) for (android.util.Range<Integer> range : fps)
                        if (lowest == null || range.getUpper() < lowest.getUpper()) lowest = range;
                    if (lowest != null) b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, lowest);
                }
                b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
                b.set(CaptureRequest.NOISE_REDUCTION_MODE,
                        CaptureRequest.NOISE_REDUCTION_MODE_OFF);
                b.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF);
                if (cLensShadingOnSupported) b.set(
                        CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,
                        CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON);
                cApplyWb27059.accept(b);
                if (mPreviewRequestBuilder != null) {
                    Integer af = cProducingRequest.get(CaptureRequest.CONTROL_AF_MODE);
                    if (af != null) b.set(CaptureRequest.CONTROL_AF_MODE, af);
                    if(af!=null && af==CaptureRequest.CONTROL_AF_MODE_OFF) {
                        Float focus=cProducingRequest.get(CaptureRequest.LENS_FOCUS_DISTANCE);
                        if(focus!=null && Float.isFinite(focus) && focus>=0f)
                            b.set(CaptureRequest.LENS_FOCUS_DISTANCE,focus);
                    }
                }
                if(cAuxEligible27020){
                    cFreezeFocus27061.accept(b,cPhysicalPreview.get(CaptureResult.LENS_FOCUS_DISTANCE));
                }
                b.setTag(new Iris26972CFrameTag(owner, i));
                requests.add(b.build());
                if(cAuxEligible27020 && i==cPreShutterImages.size()) cRetryNormalBuilder27050[0]=b;
            }
            // The automatic HDR snapshot keeps a live preview-only repeating request.
            // Never stop repeating on this route; preserve legacy paths as-is.
            if(!cAuxEligible27020){
                Log.i(TAG, "IRIS_26974_C_PREVIEW_STOP_FOR_BURST frameCount=" + frames);
                captureSession.stopRepeating();
            }
            synchronized (mZslBufferLock) {
                iris26975CClearOwnZslLocked();
                // A/B ring is untouched by C after it owns the preview path;
                // there must be no remaining B-owned ZSL images on C selection.
            }
            // Remove all residual preview RAWs BEFORE C starts; a HAL may still
            // send late preview frames, which the C timestamp guard closes.
            if(!cAuxEligible27020)while (true) {
                Image old = mImageReaderRaw.acquireNextImage();
                if (old == null) break;
                old.close();
            }
            final android.os.HandlerThread cRawThread =
                    new android.os.HandlerThread("Iris26974-C-RAW-IO");
            cRawThread.start();
            mIris26974CRawCallbackThread = cRawThread;
            mIris26972CShutterSession = owner;
            iris26978CArmUi(owner);
            if (!night) iris27003CWatchdog(owner, captureSession, captureHandler, cReader, cRawThread,
                    cHardRecovery27003, cCompleteUiSequence,
                    Math.min(90_000L, Math.max(4_000L,
                            (3L * frames + (cAuxEligible27020 ? 5L : 0L)) * Math.max(100L, Math.max(exposure / 1_000_000L,
                                    java.util.Optional.ofNullable(cPhysicalPreview.get(CaptureResult.SENSOR_FRAME_DURATION)).orElse(0L) / 1_000_000L) + 50L) + 2500L)));
            cameraEventsListener.onFrameCountSet(frames);
            if(cAuxEligible27020){
                // Gallery indicator starts before copying retained RAWs or submitting any burst.
                cameraEventsListener.onProcessingStarted("Experiment C ZSL snapshot acquisition/processing");
                if(!iris26974CResumePreviewOnly(captureSession,cReader))throw new IllegalStateException("HDR live preview-only repeating unavailable");
                Log.i(TAG,"IRIS_27061_LIVE_SNAPSHOT pre="+cPreShutterImages.size()+" missing="+(frames-cPreShutterImages.size()));
            }else{
                cameraEventsListener.onCaptureStillPictureStarted("Experiment C RAW capture");
                cameraEventsListener.onBurstPrepared(null);
                for (int i = 0; i < cPreShutterImages.size(); i++) {
                    cameraEventsListener.onFrameCaptureStarted(null);
                    cameraEventsListener.onFrameCaptureCompleted(new TimerFrameCountViewModel.FrameCntTime(
                            i + 1, frames, ExposureIndex.time2sec(exposure)));
                }
                if (cPreShutterImages.size() < frames) owner.activate();
            }
            // Install the C-only RAW callback before submitting the fresh burst.
            // A result/image can now beat onCaptureStarted without entering the spool.
            cReader.setOnImageAvailableListener(night ? mOnRawImageAvailableListener : reader -> {
                // Already-queued C callbacks must never enter the shared A/B reader path.
                if (mIris26972CShutterSession != owner || reader != cReader || reader != mImageReaderRaw) return;
                while (mIris26972CShutterSession == owner) {
                    Image image;
                    try { image=reader.acquireNextImage(); }
                    catch (IllegalStateException error) {
                        if(cAuxPhase27020.get()==2 || cAuxPhase27020.get()==5) {
                            owner.onAuxDrainDeadline27020();
                            captureHandler.post(() -> {if(cAuxPhase27020.get()==2)try{captureSession.abortCaptures();}catch(Exception ignored){}});
                        } else owner.onCaptureFailed("RAW reader exhausted: "+error.getMessage());
                        break;
                    }
                    if (image == null) break;
                    owner.onRaw(image);
                }
            }, new Handler(cRawThread.getLooper()));
            final CameraCaptureSession.CaptureCallback onlyC =
                    new CameraCaptureSession.CaptureCallback() {
                private int nextAttempt=cPreShutterImages.size();
                private CaptureRequest focusRecoveryRequest27050;
                private boolean focusRecoveryAttempted27050;
                private final java.util.Map<Long,Integer> attemptByTimestamp=new java.util.HashMap<>();
                private final java.util.Map<Long,Long> timestampByFrame27061=new java.util.HashMap<>();
                private int submittedRetries27061=0;
                private Iris26972CFrameTag ticket(CaptureRequest request) {
                    Object tag = request.getTag();
                    return tag instanceof Iris26972CFrameTag &&
                            ((Iris26972CFrameTag) tag).owner == owner
                            ? (Iris26972CFrameTag) tag : null;
                }
                @Override public void onCaptureStarted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, long timestamp, long number) {
                    if (!night && (mIris26972CShutterSession != owner || cHardRecovery27003.get())) return;
                    Iris26972CFrameTag tag = ticket(request);
                    if (session != captureSession || (cReuseLocked27061 ? request!=cProducingRequest : tag==null)) {
                        owner.onCaptureFailed("foreign C callback identity"); return;
                    }
                    final int index=nextAttempt++;
                    if(attemptByTimestamp.put(timestamp,index)!=null) {
                        owner.onCaptureFailed("duplicate C attempt timestamp"); return;
                    }
                    iris26972CRetireSensorTimestamp(timestamp);
                    Log.i(TAG,"IRIS_26980_C_ATTEMPT_STARTED index="+index+" ts="+timestamp);
                    if(cAuxEligible27020)timestampByFrame27061.put(number,timestamp);
                    else cameraEventsListener.onFrameCaptureStarted(null);
                    owner.onStarted(index, timestamp, number);
                }
                @Override public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request, @NonNull TotalCaptureResult result) {
                    if (!night && (mIris26972CShutterSession != owner || cHardRecovery27003.get())) return;
                    Iris26972CFrameTag tag = ticket(request);
                    final Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP);
                    final Integer index=ts==null?null:attemptByTimestamp.remove(ts);
                    if (session!=captureSession || index==null || (cReuseLocked27061?request!=cProducingRequest:tag==null)) {
                        owner.onCaptureFailed("foreign C completed result"); return;
                    }
                    timestampByFrame27061.remove(result.getFrameNumber());
                    if(owner.onTotal(index, result) && (night || (!cHardRecovery27003.get() && mIris26972CShutterSession == owner))) {
                        final int accepted=owner.acceptedResultCount();
                        if(!cAuxEligible27020)cameraEventsListener.onFrameCaptureCompleted(new TimerFrameCountViewModel.FrameCntTime(
                            accepted,frames,ExposureIndex.time2sec(exposure)));
                        Log.i(TAG,"IRIS_26974_C_TOTAL_RESULT "+accepted+"/"+frames);
                    }
                }
                @Override public void onCaptureFailed(@NonNull CameraCaptureSession session,
                        @NonNull CaptureRequest request,
                        @NonNull android.hardware.camera2.CaptureFailure failure) {
                    if (!night && (mIris26972CShutterSession != owner || cHardRecovery27003.get())) return;
                    if(cAuxEligible27020 && session==captureSession && ticket(request)!=null){
                        final Long ts=timestampByFrame27061.remove(failure.getFrameNumber());
                        final Integer index=ts==null?null:attemptByTimestamp.remove(ts);
                        if(index!=null)owner.onNormalFailed27061(index,failure.getFrameNumber());
                        Log.w(TAG,"IRIS_27061_NORMAL_HAL_REJECT frame="+failure.getFrameNumber()+" reason="+failure.getReason());
                        return;
                    }
                    owner.onCaptureFailed("failed index=" +
                            (ticket(request) == null ? -1 : ticket(request).index) +
                            " reason=" + failure.getReason());
                }
                @Override public void onCaptureSequenceCompleted(
                        @NonNull CameraCaptureSession session, int sequenceId,
                        long frameNumber) {
                    if (!night && (mIris26972CShutterSession != owner || cHardRecovery27003.get())) return;
                    if (session != captureSession || sequenceId!=cActiveSequence[0]) {
                        owner.onCaptureFailed("foreign completed Camera2 sequence"); return;
                    }
                    // Camera2 sequence-completion follows all tagged results. Replace only
                    // rejected exposure attempts, within the original shutter deadline.
                    if(cAuxEligible27020 && cSequenceFence.isTerminalDelivered()) {
                        cAuxPhase27020.set(3);cSequenceFence.markCameraSequenceEnded();cReleaseAfterSequence.run();return;
                    }
                    final boolean pilot27047=cAuxEligible27020 && cAuxPhase27020.get()==0;
                    final int missing=owner.remainingResultSlots();
                    if(missing>0 && owner.isCollecting() && (!cAuxEligible27020 || (pilot27047 && submittedRetries27061<2))) {
                        final int retryCount=Math.min(missing,owner.attemptsRemaining());
                        if(retryCount>0) {
                            // The original pilot/aux/tail submissions and successful capture
                            // path stay unchanged. Recover a stranded pilot only after real
                            // focus-only rejects, using the already-proved auxiliary focus lock.
                            // One recovery batch only. If the HAL still rejects it, retain
                            // the original request for the remaining existing retry budget.
                            focusRecoveryRequest27050=null;
                            if(!pilot27047 && cAuxEligible27020 && cAuxPhase27020.get()==4 &&
                                    !focusRecoveryAttempted27050 && !cLockedGroup && owner.needsHdrFocusRetry27050() &&
                                    cRetryNormalBuilder27050[0]!=null && Float.isFinite(cRetryFocus27050[0])) {
                                focusRecoveryAttempted27050=true;
                                try {
                                    CaptureRequest.Builder recovery=cRetryNormalBuilder27050[0];
                                    recovery.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);
                                    recovery.set(CaptureRequest.LENS_FOCUS_DISTANCE,cRetryFocus27050[0]);
                                    focusRecoveryRequest27050=recovery.build();
                                    Log.i(TAG,"IRIS_27050_HDR_FOCUS_RECOVERY reference="+cRetryFocus27050[0]);
                                } catch(RuntimeException unsupported) {
                                    Log.w(TAG,"IRIS_27050_HDR_FOCUS_RECOVERY_UNAVAILABLE",unsupported);
                                }
                            }
                            java.util.ArrayList<CaptureRequest> replacements=new java.util.ArrayList<>(retryCount);
                            for(int i=0;i<retryCount;i++) replacements.add(focusRecoveryRequest27050!=null ?
                                    focusRecoveryRequest27050 : (cReuseLocked27061?cProducingRequest:requests.get(0)));
                            try {
                                if(cAuxEligible27020)submittedRetries27061++;
                                cActiveSequence[0]=captureSession.captureBurst(replacements,this,captureHandler);
                                Log.i(TAG,"IRIS_26980_C_REPLACEMENT_SUBMITTED count="+retryCount);
                                return;
                            } catch(CameraAccessException | RuntimeException error) {
                                owner.onCaptureFailed("C replacement submission failed: "+error.getMessage());
                                if(cAuxEligible27020)return; // uncertain physical submit: watchdog owns retirement
                            }
                        } else Log.i(TAG,"IRIS_26996_C_TOPUP_EXHAUSTED accepted="+owner.acceptedResultCount()+" target="+frames);
                    }
                    if(pilot27047) {
                        if(!cAuxPhase27020.compareAndSet(0,1))return;
                        if(cSequenceFence.isTerminalDelivered() || !owner.isCollecting()) {
                            cAuxPhase27020.set(3);cSequenceFence.markCameraSequenceEnded();cReleaseAfterSequence.run();
                        } else if(owner.acceptedResultCount()<1) {
                            cAuxPhase27020.set(3);cSequenceFence.markCameraSequenceEnded();owner.onCaptureFailed("HDR fresh reference unavailable");
                        } else {
                            owner.onHdrReferenceSequenceEnded27047();
                            captureHandler.postDelayed(owner::onNormalDrainDeadline27062,500L);
                        }
                        return;
                    }
                    if(cAuxEligible27020)cAuxPhase27020.set(3);
                    cSequenceFence.markCameraSequenceEnded();
                    Log.i(TAG, "IRIS_26974_C_CAMERA2_SEQUENCE_COMPLETED id=" + sequenceId +
                            " lastFrame=" + frameNumber);
                    if (!cSequenceFence.isTerminalDelivered()) {
                        if(!cAuxEligible27020)iris26974CResumePreviewOnly(captureSession, cReader);
                        if (night) {
                            cCompleteUiSequence.run();
                            cameraEventsListener.onProcessingStarted("Experiment C RAW acquisition/processing");
                        }
                        if (!night && owner.acceptedResultCount()<(cAuxEligible27020?1:2)) {
                            Log.e(TAG,"IRIS_27004_C_NO_VALID_BURST accepted="+owner.acceptedResultCount()+" target="+frames);
                            owner.onCaptureFailed("C exact exposure attempts exhausted; insufficient physical results");
                        } else owner.onSequenceReady(); // full target preferred; bounded exact paired subset permitted after sequence end
                    }
                    cReleaseAfterSequence.run();
                }
                @Override public void onCaptureSequenceAborted(
                        @NonNull CameraCaptureSession session, int sequenceId) {
                    if (!night && (mIris26972CShutterSession != owner || cHardRecovery27003.get())) return;
                    if (session != captureSession || sequenceId!=cActiveSequence[0]) {
                        owner.onCaptureFailed("foreign aborted Camera2 sequence"); return;
                    }
                    if(cAuxEligible27020)cAuxPhase27020.set(3);
                    cSequenceFence.markCameraSequenceEnded();
                    Log.w(TAG, "IRIS_26974_C_CAMERA2_SEQUENCE_ABORTED id=" + sequenceId);
                    owner.onCaptureFailed("sequence aborted id=" + sequenceId);
                    if (mCaptureSession == captureSession)
                        iris26974CResumePreviewOnly(captureSession, cReader);
                    cReleaseAfterSequence.run();
                }
            };
            if(cAuxEligible27020)cContinueNormals27047[0]=() -> {
                // Aux RAWs are sealed; no subsequent NORMAL burst exists.
                // Serialize sequence retirement on the capture handler.
                if(!captureHandler.post(()->{
                    if(!cAuxPhase27020.compareAndSet(5,3))return;
                    cSequenceFence.markCameraSequenceEnded();
                    if(mIris26972CShutterSession==owner && mCaptureSession==captureSession &&
                            !cHardRecovery27003.get() && !cSequenceFence.isTerminalDelivered() && owner.isCollecting())
                        owner.onSequenceReady();
                    cReleaseAfterSequence.run();
                }))throw new IllegalStateException("HDR completion handler closed");
            };
            if(cAuxEligible27020 && !cPreShutterImages.isEmpty()){
                // Copy retained RAW leases before submitting the missing NORMALs.
                if(!new Handler(cRawThread.getLooper()).post(()->{
                    if(!owner.stageSnapshot27061())return;
                    if(!captureHandler.post(()->{
                        if(mIris26972CShutterSession!=owner||cHardRecovery27003.get()||!owner.isCollecting())return;
                        owner.activate();
                        if(requests.isEmpty()) {
                            if(!cAuxPhase27020.compareAndSet(0,1))return;
                            owner.onHdrReferenceSequenceEnded27047();
                            captureHandler.postDelayed(owner::onNormalDrainDeadline27062,500L);
                            return;
                        }
                        try {
                            cBurstCallEntered[0]=true;
                            cActiveSequence[0]=captureSession.captureBurst(requests,onlyC,captureHandler);
                            Log.i(TAG,"IRIS_27062_CONTIGUOUS_NORMAL_TOPUP count="+requests.size());
                        }catch(CameraAccessException|RuntimeException uncertain){
                            owner.onCaptureFailed("HDR NORMAL submission uncertain: "+uncertain.getMessage());
                        }
                    }))owner.onCaptureFailed("HDR snapshot launch handler closed");
                }))throw new IllegalStateException("HDR snapshot RAW handler closed");
                return;
            }
            if (requests.isEmpty()) {
                // Exactly N pre-shutter RAWs were physically paired and copied
                // into C's private spool. No post-shutter captureBurst exists.
                // Mark the never-submitted sequence, so the terminal callback
                // releases the C owner without waiting for a nonexistent HAL job.
                cSequenceFence.markNeverSubmitted();
                iris26974CResumePreviewOnly(captureSession, cReader);
                if (night) {
                    cCompleteUiSequence.run();
                    cameraEventsListener.onProcessingStarted("Experiment C complete pre-shutter RAW burst processing");
                } else owner.onSequenceReady();
                owner.activate();
                Log.i(TAG, "IRIS_26975_V4_C_ALL_PRE_SHUTTER frames=" + frames);
                return;
            }
            if(cAuxEligible27020)owner.activate(); // no ZSL: first accepted real NORMAL owns reference
            cBurstCallEntered[0] = true;
            final int sequenceId = captureSession.captureBurst(requests, onlyC, captureHandler);
            cActiveSequence[0]=sequenceId;
            Log.i(TAG, "IRIS_26974_C_BURST_SUBMITTED sequence=" + sequenceId +
                    " frames=" + frames + " exposureNs=" + exposure + " iso=" + iso);
            // The RAW callback's ownership transfer no longer shares Camera2's
            // Handler, but the deadline itself must also stay off that Handler.
            // A blocked owner lock may stall the watchdog thread, never the UI.
            final long ms = Math.min(90_000L, Math.max(20_000L,
                    frames * Math.max(180L, exposure / 1_000_000L + 100L) + 12_000L));
            Thread cWatchdog = new Thread(() -> {
                try { Thread.sleep(ms); }
                catch (InterruptedException ignored) { return; }
                if (mIris26972CShutterSession == owner) {
                    Log.e(TAG, "IRIS_26974_C_INDEPENDENT_ACQUISITION_DEADLINE " +
                            "ms=" + ms + " sourceOwnerStillActive=true");
                    owner.timeout();
                }
            }, "Iris26974-C-Watchdog");
            cWatchdog.setDaemon(true);
            if (night) cWatchdog.start();
        } catch (Exception failure) {
            Log.e(TAG, "IRIS_26972_C_SHUTTER_ABORT "+failure.getMessage());
            // Before captureBurst there is no sequence to acknowledge. Once
            // entered, never assume a thrown Camera2 API call means that the
            // HAL cannot still send RAW Images; require abort/sequence-end.
            if (!cBurstCallEntered[0]) {
                cSequenceFence.markNeverSubmitted();
                // Before the normal installation point, failure must still have a terminal owner.
                if (mIris26972CShutterSession == null && mCaptureSession == captureSession)
                    mIris26972CShutterSession = owner;
            }
            owner.onCaptureFailed("Camera2 submit: " + failure.getMessage());
            Log.e(TAG, "IRIS_26974_C_SUBMIT_FAILURE_FENCED " +
                    "entered=" + cBurstCallEntered[0]);
        }
    }

    /** Photo C OFF only. A missed HAL acknowledgement cannot retain the shutter UI forever.
     * Do not return a live GPU spool or unacknowledged RAW reader to the next capture.
     */
    private void iris27003CWatchdog(
            com.hinnka.mycamera.processor.Iris26972CCamera2ShutterSession owner,
            CameraCaptureSession session, Handler cameraHandler, ImageReader reader,
            HandlerThread rawThread, java.util.concurrent.atomic.AtomicBoolean recovering,
            Runnable completeUiSequence, long acquisitionBudgetMs) {
        final long start=android.os.SystemClock.elapsedRealtime();
        Thread watchdog=new Thread(() -> {
            boolean soft=false;
            long finishedAt=0L;
            boolean barriersPosted=false;
            while (mIris26972CShutterSession == owner && mCaptureSession == session) {
                final long now=android.os.SystemClock.elapsedRealtime();
                final int phase=owner.recoveryPhase27003();
                if (phase==0 && !soft && now-start>=acquisitionBudgetMs) {
                    soft=true;
                    Thread timeout=new Thread(owner::timeout,"Iris27003-C-SoftDeadline");
                    timeout.setDaemon(true); timeout.start();
                }
                if (phase==2 && finishedAt==0L) finishedAt=now;
                final boolean hard=(phase==0 && now-start>=acquisitionBudgetMs+3000L)
                        || (phase==1 && owner.processingExpired27003(now));
                final boolean releaseStalled=phase==2 && now-finishedAt>=5000L;
                if ((hard || releaseStalled) && recovering.compareAndSet(false,true)) {
                    Log.e(TAG,"IRIS_27003_C_RECOVERY phase="+phase+" elapsedMs="+(now-start));
                    if (hard) {
                        owner.fenceCancellation27003();
                        Thread cancel=new Thread(owner::close,"Iris27003-C-Cancel");
                        cancel.setDaemon(true); cancel.start();
                    }
                    activity.runOnUiThread(() -> {
                        if (mIris26972CShutterSession != owner || mCaptureSession != session) return;
                        if (iris26978CFinishUi(owner)) {
                            mState=STATE_PREVIEW;
                            try { completeUiSequence.run(); }
                            finally { cameraEventsListener.onProcessingError("Experiment C timed out; restoring camera"); }
                        }
                    });
                }
                // Only after terminal cleanup and both handlers acknowledge a barrier.
                // A wedged native GPU/driver must not be closed under its live memory owner.
                if (recovering.get() && phase==2 && !barriersPosted) {
                    barriersPosted=true;
                    final java.util.concurrent.atomic.AtomicBoolean cameraAck=new java.util.concurrent.atomic.AtomicBoolean();
                    final java.util.concurrent.atomic.AtomicBoolean rawAck=new java.util.concurrent.atomic.AtomicBoolean();
                    final boolean cameraPosted=cameraHandler.post(() -> cameraAck.set(true));
                    final android.os.Looper rawLooper=rawThread.getLooper();
                    final boolean rawPosted=rawLooper!=null && new Handler(rawLooper).post(() -> rawAck.set(true));
                    if (!cameraPosted && !cameraHandler.getLooper().getThread().isAlive()) cameraAck.set(true);
                    if (!rawPosted && !rawThread.isAlive()) rawAck.set(true);
                    if ((cameraPosted || cameraAck.get()) && (rawPosted || rawAck.get())) {
                        final long barrierDeadline=now+5000L;
                        while (mIris26972CShutterSession==owner && android.os.SystemClock.elapsedRealtime()<barrierDeadline &&
                                !(cameraAck.get() && rawAck.get())) {
                            try { Thread.sleep(100L); } catch (InterruptedException stop) { return; }
                        }
                        if (cameraAck.get() && rawAck.get()) activity.runOnUiThread(() -> {
                            if (activity.isFinishing() || activity.isDestroyed() ||
                                    mIris26972CShutterSession!=owner || mCaptureSession!=session ||
                                    mImageReaderRaw!=reader || mBackgroundHandler!=cameraHandler ||
                                    mIris26974CRawCallbackThread!=rawThread || owner.recoveryPhase27003()!=2) return;
                            // Existing close retires the exact old session/reader before reopening.
                            // Never fabricate a sequence-ended permit for a missing HAL callback.
                            try { mIris27003RetiredCReader=reader; closeCamera(); restartCamera();
                                Log.i(TAG,"IRIS_27003_C_SESSION_RESTARTED"); }
                            catch (RuntimeException error) { Log.e(TAG,"IRIS_27003_C_RESTART_FAILED",error); }
                        });
                        else Log.e(TAG,"IRIS_27003_C_RECOVERY_HANDLER_UNRESPONSIVE ownerRetained=true");
                    }
                    // Retry a failed heartbeat (bounded wait per attempt), not RAW acquisition.
                    if (!(cameraAck.get() && rawAck.get())) barriersPosted=false;
                }
                try { Thread.sleep(250L); } catch (InterruptedException stop) { return; }
            }
        },"Iris27003-C-Recovery");
        watchdog.setDaemon(true); watchdog.start();
    }

    private void triggerZslCapture() {
        if(iris26983PreviewTransitionActive()){iris26679RejectShutter("IRIS_26983_PREVIEW_TRANSITION_BUSY","Camera is restoring preview");return;}
        /* IRIS_26972_C_BUSY_INDEPENDENT_NO_DEFERRED_A_B_REPLAY */
        final com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode cBusySelection =
                com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                    PhotonCamera.getApplicationContextStatic(), physicalID,
                    com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID());
        if ("C".equals(cBusySelection.id) && (mZslCapturing ||
                mMotion26486InFlightBatches.get() >= MOTION_26486_MAX_INFLIGHT_BATCHES)) {
            iris26679RejectShutter("IRIS_26972_C_OTHER_CAPTURE_BUSY", "Camera is processing");
            return;
        }
        if (mIris26972CShutterSession != null) {
            iris26679RejectShutter("C_CAPTURE_BUSY_NO_REPLAY", "Experiment C RAW capture is active");
            return;
        }
        /* IRIS_26593_TOTAL_FRAME_CAPTURE_ENTRY */
        if (mZslCapturing
                || mMotion26486InFlightBatches.get() >= MOTION_26486_MAX_INFLIGHT_BATCHES) {
            if (mIris26935BOnAcquisition || Iris26935BOnSession.isActive()) {
                Log.i(TAG, "IRIS_26935_B_ON_QUEUED_CAPTURE_DROPPED_NO_REPLAY");
                return;
            }
            latchMotion26598DeferredShutter(mZslCapturing ? "ACQUISITION_ACTIVE" : "PROCESSING_ACTIVE");
            Log.w(TAG, "ZSL: Motion busy; one shutter intent deferred until current immutable batch completes");
            return;
        }

        /* IRIS_26972_C_SHUTTER_FIREWALL
         * An orphaned/persisted C selection must never reach B's "not A"
         * route or A's implicit fallback while the real C engine is absent.
         * Preexisting A/B shutter statements below are byte-identical. */
        final com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode iris26972RequestedAtShutter =
                com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                        PhotonCamera.getApplicationContextStatic(), physicalID,
                        com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID());
        if (com.particlesdevs.photoncamera.processing.experimentc.Iris26972CModeGate
                .mustRejectAtShutter(iris26972RequestedAtShutter.id)) {
            iris26679RejectShutter("IRIS_26972_C_BACKEND_NOT_READY",
                    "Experiment C is not ready for capture");
            return;
        }
        final boolean iris26983COnAtPress = "C".equals(iris26972RequestedAtShutter.id) &&
                PreferenceKeys.isIrisSuperResOn();
        if ("C".equals(iris26972RequestedAtShutter.id) && !iris26983COnAtPress) {
            iris26972CStartIndependentCamera2(false);
            return; // C cannot ever enter old Motion ZSL/26905/B processing.
        }

        final Iris26983COnOutput iris26983FrozenOutput=iris26983COnAtPress?new Iris26983COnOutput():null;
        final int iris26593TotalTarget = iris26556RequestedMotionFrames();
        final TotalCaptureResult iris26593NormalReference = iris26983COnAtPress
                ? iris26997COnConfirmedAtShutter() : (mPreviewCaptureResult instanceof TotalCaptureResult
                        ? (TotalCaptureResult) mPreviewCaptureResult : null);
        final CaptureResult iris26997Physical = iris26983COnAtPress
                ? iris26997COnPhysicalMeter(iris26593NormalReference) : iris26593NormalReference;
        Long iris26593ReferenceTs = iris26593NormalReference == null ? null
                : iris26593NormalReference.get(CaptureResult.SENSOR_TIMESTAMP);
        Long iris26593ReferenceExp = iris26997Physical == null ? null
                : iris26997Physical.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iris26593ReferenceIso = iris26997Physical == null ? null
                : iris26997Physical.get(CaptureResult.SENSOR_SENSITIVITY);
        final long iris26983ActiveShutterNs=iris26983COnAtPress?mIris26983COn09ManualShutterNs:mIris26909ManualShutterNs;
        final int iris26983ActiveIso=iris26983COnAtPress?mIris26983COn09ManualIso:mIris26909ManualIso;
        final boolean iris26912ManualBAtPress = iris26910PreserveBManualExposure()
                && iris26983ActiveShutterNs > 0L && iris26983ActiveIso > 0;
        final boolean iris26912ExactPreviewManualAtPress = iris26912ManualBAtPress
                && iris26593NormalReference != null
                && iris26983DispatchExactBManualFrame(iris26593NormalReference);
        final boolean iris26997ConfirmedFallback = iris26983COnAtPress && iris26997Physical!=null &&
                (iris26983COn09UserManualExposure() || !mMotion26709ReferenceSettled ||
                        (iris26912ManualBAtPress && (!iris26912ExactPreviewManualAtPress ||
                        !iris26985PhysicalPairMatches(iris26593NormalReference,physicalID,
                                iris26983ActiveShutterNs,iris26983ActiveIso))) ||
                        iris26593NormalReference.getRequest()!=mPreviewInputRequest);
        final boolean iris26912MustAcquireExactNormals = iris26912ManualBAtPress
                && !iris26912ExactPreviewManualAtPress && !iris26997ConfirmedFallback;
        /* IRIS_26912_ALT_HIGHLIGHT_NO_GLOBAL_DARKENING
         * B-only permanent highlight eligibility is frozen at shutter, for
         * both reconstruction modes. No persisted OFF preference or extra
         * shutter wait may override this; preserve physical exposure and
         * choose only a trusted actually captured RAW highlight reference.
         */
        final String iris26912HighlightPhysical = iris26593NormalReference == null
                ? physicalID : iris26754PhysicalCameraId(iris26593NormalReference);
        final android.content.Context iris26912HighlightContext =
                com.particlesdevs.photoncamera.app.PhotonCamera.getApplicationContextStatic();
        final String iris26912HighlightLogical =
                com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID();
        final boolean iris26912AltHighlightAtPress =
                (iris26983COnAtPress || com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                        iris26912HighlightContext, iris26912HighlightPhysical,
                        iris26912HighlightLogical)
                        == com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855)
                && com.particlesdevs.photoncamera.settings.Iris26856ABSettings.alternativeHighlight(
                        iris26912HighlightContext, iris26912HighlightPhysical,
                        iris26912HighlightLogical);
        final boolean iris26593SessionReady = mCameraDevice != null
                && mCaptureSession != null
                && iris26593NormalReference != null
                && iris26593ReferenceTs != null
                && iris26593ReferenceExp != null && iris26593ReferenceExp > 0L
                && iris26593ReferenceIso != null && iris26593ReferenceIso > 0;
        final long iris26912BaselineExposureNs = iris26912ManualBAtPress && !iris26983COnAtPress
                ? iris26983ActiveShutterNs : (iris26593ReferenceExp == null ? 0L : iris26593ReferenceExp);
        final int iris26912BaselineIso = iris26912ManualBAtPress && !iris26983COnAtPress
                ? iris26983ActiveIso : (iris26593ReferenceIso == null ? 0 : iris26593ReferenceIso);
        final double iris26713CurrentHalEnergy = iris26593SessionReady
                ? (double) iris26912BaselineExposureNs * (double) iris26912BaselineIso
                : Double.NaN;
        final boolean iris26713RecipeGenerationValid = mMotion26713RecipeReady
                && mMotion26713RecipeGeneration == mIris26548CameraHealthGeneration
                && Float.isFinite(mMotion26713RecipeOffsetEv);
        final boolean iris26713RecipeValidAtShutter = iris26713RecipeGenerationValid && !iris26997ConfirmedFallback;
        if (iris26983COnAtPress) Log.i(TAG,"IRIS_26997_C_ON_SHUTTER_SENSOR confirmed="+(iris26997Physical!=null)+
                " fallback="+iris26997ConfirmedFallback+" actualExposureNs="+iris26593ReferenceExp+
                " actualIso="+iris26593ReferenceIso+" recipeEligible="+iris26713RecipeValidAtShutter+
                " prebufferRequired=false");
        long iris26714RebasedTargetExp = iris26912BaselineExposureNs;
        int iris26714RebasedTargetIso = iris26912BaselineIso;
        float iris26714RebasedOffsetEv = 0.0f;
        if (iris26713RecipeValidAtShutter && iris26593SessionReady) {
            final android.util.Range<Long> iris26714ExposureRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            final android.util.Range<Integer> iris26714SensitivityRange = mCameraCharacteristics.get(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if (iris26714ExposureRange != null && iris26714SensitivityRange != null) {
                /* IRIS_26841_ABSOLUTE_RECIPE_ENERGY_AT_SHUTTER
                 * Once the one-shot HAL target has converged, applying the original relative EV
                 * again would double-protect. Rebase from the cached absolute recipe energy. */
                /* IRIS_26910_B_RECIPE_CURRENT_PHYSICAL_OWNER
                 * 26909 repro: recipe was frozen from HAL at 20ms/ISO2893,
                 * while the shutter-first repeating reference was 100ms/ISO645.
                 * Reusing the OLD absolute energy invented -0.156 EV of
                 * protection and rejected all eight usable ZSL ring frames.
                 * Preserve explicitly negative recipe highlight protection,
                 * but never fabricate an offset from a historical AE baseline. */
                final double desiredEnergy = iris26910PreserveBManualExposure()
                        ? (iris26983COnAtPress ? Iris26983COnCaptureSafety.targetEnergy(
                                iris26713CurrentHalEnergy, mMotion26713RecipeOffsetEv) : Iris26910CaptureSafety.targetEnergy(
                                iris26713CurrentHalEnergy, mMotion26713RecipeOffsetEv))
                        : mMotion26713RecipeEnergy;
                float desiredOffsetEv = (float)(Math.log(
                        desiredEnergy / iris26713CurrentHalEnergy) / Math.log(2.0));
                desiredOffsetEv = Math.max(-MOTION_26709_MAX_RELATIVE_EV,
                        Math.min(MOTION_26709_MAX_RELATIVE_EV, desiredOffsetEv));
                if (Math.abs(desiredOffsetEv) < MOTION_26710_TARGET_OBSERVED_TOLERANCE_EV) {
                    desiredOffsetEv = 0.0f;
                }
                if (desiredOffsetEv < -0.03f && !iris26912AltHighlightAtPress) {
                    iris26714RebasedTargetExp = Math.max(iris26714ExposureRange.getLower(),
                            Math.min(iris26714ExposureRange.getUpper(), iris26912BaselineExposureNs));
                    iris26714RebasedTargetIso = (int)Math.round(
                            desiredEnergy / Math.max(1.0, iris26714RebasedTargetExp));
                    iris26714RebasedTargetIso = Math.max(iris26714SensitivityRange.getLower(),
                            Math.min(Math.min(iris26714SensitivityRange.getUpper(), iris26912BaselineIso),
                                    iris26714RebasedTargetIso));
                    double rebasedEnergy = (double)iris26714RebasedTargetExp * iris26714RebasedTargetIso;
                    if (rebasedEnergy > desiredEnergy * 1.015) {
                        iris26714RebasedTargetIso = iris26714SensitivityRange.getLower();
                        iris26714RebasedTargetExp = Math.round(
                                desiredEnergy / Math.max(1, iris26714RebasedTargetIso));
                        iris26714RebasedTargetExp = Math.max(iris26714ExposureRange.getLower(),
                                Math.min(Math.min(iris26714ExposureRange.getUpper(), iris26912BaselineExposureNs),
                                        iris26714RebasedTargetExp));
                    }
                } else if (desiredOffsetEv > 0.03f) {
                    /* IRIS_26715_SDR_ZSL_NORMAL_OWNER
                     * Positive recipe intent means highlight protection is not required. Do not
                     * manufacture a brighter manual NORMAL (the 26714 dark-room failure reached
                     * 70 ms / ISO 5391). Keep physical NORMAL exactly at untouched HAL so the
                     * equal-exposure pre-shutter RAW ring remains the capture source. Any desired
                     * display lift stays downstream; LONG remains independently HAL-baselined.
                     */
                    iris26714RebasedTargetExp = iris26912BaselineExposureNs;
                    iris26714RebasedTargetIso = iris26912BaselineIso;
                    Log.i(TAG, "IRIS_26715_SDR_ZSL_ROUTE desiredOffsetEv=" + desiredOffsetEv
                            + " physicalNormalOffsetEv=0.0 highlightProtectionRequired=false"
                            + " halExposureNs=" + iris26912BaselineExposureNs
                            + " halIso=" + iris26912BaselineIso);
                }
                final double actualRebasedEnergy =
                        (double)iris26714RebasedTargetExp * iris26714RebasedTargetIso;
                iris26714RebasedOffsetEv = (float)(Math.log(
                        actualRebasedEnergy / iris26713CurrentHalEnergy) / Math.log(2.0));
                iris26714RebasedOffsetEv = Math.max(-MOTION_26709_MAX_RELATIVE_EV,
                        Math.min(MOTION_26712_BRIGHTEN_MAX_EV, iris26714RebasedOffsetEv));
            }
        }
        final long iris26713NormalTargetExp = iris26714RebasedTargetExp;
        final int iris26713NormalTargetIso = iris26714RebasedTargetIso;
        final float iris26713NormalTargetOffsetEv = iris26714RebasedOffsetEv;
        final boolean iris26715NegativeProtectionRequired = iris26713RecipeValidAtShutter
                && iris26713NormalTargetOffsetEv < -0.03f;
        final boolean iris26715SdrZslEligible = !iris26715NegativeProtectionRequired;
        /* IRIS_26714_SHUTTER_HAL_REBASE
         * Recipe stores scene-relative EV intent only. Rebase it to the untouched current HAL
         * result at shutter so harmless AE settling never makes the recipe stale. LONG uses this
         * same current HAL baseline independently. */
        if (iris26593SessionReady) {
            mMotion26709HalBaselineEnergy = iris26713CurrentHalEnergy;
            mMotion26709HalBaselineExposureNs = iris26912BaselineExposureNs;
            mMotion26709HalBaselineIso = iris26912BaselineIso;
        }
        mMotion26709FrozenCaptureProtectionEv = Math.max(0.0f, -iris26713NormalTargetOffsetEv);
        mMotion26712TargetPhysicalOffsetEv = iris26713NormalTargetOffsetEv;
        if (!iris26593SessionReady) {
            Log.w(TAG, "IRIS_26593_MOTION_NOT_READY sessionReady=false"
                    + " cameraDevice=" + (mCameraDevice != null)
                    + " captureSession=" + (mCaptureSession != null)
                    + " previewResult=" + (iris26593NormalReference != null));
            com.particlesdevs.photoncamera.util.MotionTrace.processingState(
                    "IRIS_26593_MOTION_NOT_READY",
                    "totalTarget=" + iris26593TotalTarget
                            + " sessionReady=false ringRequirement=0");
            latchMotion26598DeferredShutter("CAMERA_SESSION_REBUILD");
            scheduleMotion26598DeferredShutterReplay("trigger_zsl_session_not_ready");
            return;
        }

        mZslCapturing = true;
        burst = false;
        mMotionTopUpActive = true;
        mMotion26575SuperResAtShutter = iris26983COnAtPress || PreferenceKeys.isIrisSuperResOn();
        mMotion26636HeicAtShutter = PreferenceKeys.isIrisHeicOutputOn()
                && !mMotion26575SuperResAtShutter
                && com.particlesdevs.photoncamera.processing.ultrahdr.IrisHardwareHevcEncoder.isHeicUltraHdrAvailable();
        mMotion26702LocalLaplacianAtShutter = IrisMotionSettings.isLocalLaplacianToneEnabled();
        Log.i(TAG, "IRIS_26912_SHUTTER_NO_ARTIFICIAL_GATE manualB=" + iris26912ManualBAtPress
                + " exactPreview=" + iris26912ExactPreviewManualAtPress
                + " freshRawRequired=" + iris26912MustAcquireExactNormals
                + " selectedExposureNs=" + iris26912BaselineExposureNs
                + " selectedIso=" + iris26912BaselineIso
                + " oldHalExposureNs=" + iris26593ReferenceExp
                + " oldHalIso=" + iris26593ReferenceIso
                + " recipeValid=" + iris26713RecipeValidAtShutter);
        Log.i(TAG, "IRIS_26702_LOCAL_LAPLACIAN_SHUTTER_SNAPSHOT enabled="
                + mMotion26702LocalLaplacianAtShutter
                + " immutableBatchPending=true globalFallbackWhenOff=true");
        Log.i(TAG, "IRIS_26575_SUPER_RES_SHUTTER_SNAPSHOT enabled="
                + mMotion26575SuperResAtShutter
                + " preferenceReadback=" + PreferenceKeys.isIrisSuperResOn()
                + " immutableBatchPending=true");
        try { cameraEventsListener.onCaptureStillPictureStarted("ZSLCaptureStarted!"); }
        catch (Exception uiError) { Log.e(TAG,"26484 immediate shutter ack failed",uiError); }

        final Motion26598PreShutterNormals iris26598PreShutterNormals =
                freezeMotion26598PreShutterNormals(iris26593NormalReference, iris26593TotalTarget,
                        iris26983COnAtPress,iris26713NormalTargetExp,iris26713NormalTargetIso,iris26997ConfirmedFallback);
        final boolean iris26713TargetMatchesHal = !iris26912MustAcquireExactNormals
                && iris26713NormalTargetExp > 0L
                && iris26713NormalTargetIso > 0
                && Math.abs(Math.log(((double) iris26713NormalTargetExp * iris26713NormalTargetIso)
                    / iris26713CurrentHalEnergy) / Math.log(2.0))
                    <= MOTION_26486_EXPOSURE_HALF_WINDOW_EV;
        if (!iris26713TargetMatchesHal) {
            iris26598PreShutterNormals.closeAll();
            Log.i(TAG, "IRIS_26713_HAL_ZSL_EVIDENCE_EXCLUDED_FROM_CORRECTED_NORMAL"
                    + " ringAtPress=" + iris26598PreShutterNormals.ringCountAtPress
                    + " targetExposureNs=" + iris26713NormalTargetExp
                    + " targetIso=" + iris26713NormalTargetIso
                    + " targetOffsetEv=" + iris26713NormalTargetOffsetEv
                    + " previewRemainsHal=true");
        }

        mMotion26505LongRequested = false;
        Motion26505LongTicket iris26505PreviousLongTicket = mMotion26505CaptureLongTicket;
        if (iris26505PreviousLongTicket != null) {
            iris26505PreviousLongTicket.closeStaged();
            clearMotion26505LongTicket(iris26505PreviousLongTicket, "new_generation");
        }

        /* IRIS_26713_CAPTURE_DOMAIN_NORMAL_PLUS_HAL_LONG_PLAN
         * Preview remains HAL-owned. A prepared Iris NORMAL recipe is consumed only by RAW-only
         * still requests after shutter; HAL prebuffer RAWs remain analysis evidence unless their
         * exposure already equals the recipe. LONG remains independently HAL-baselined. */
        final Motion26486ShortTicket iris26486ShortTicket = new Motion26486ShortTicket();
        mMotion26486CaptureShortTicket = iris26486ShortTicket;
        final boolean iris26593ShortSubmitted = false;
        final boolean iris26480ShortHighlightRequested = false;
        clearMotion26490CaptureShortTicket(iris26486ShortTicket, "26710_short_retired_reference_owns_highlights");

        /* IRIS_26915_B_OFF_AND_ON_ALL_NORMAL_BUDGET
         * Freeze the existing physical-lens Experiment B owner BEFORE auxiliary
         * exposure allocation. In B with Super Res OFF, every slider slot is a
         * NORMAL RAW in both Super Res ON and OFF. The RAWR/Wronski true-2x
         * path receives the complete frozen NORMAL count (no auxiliary LONG).
         * Non-B modes keep their proven separate allocation policy.
         */
        final com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode iris26856FrozenExperiment =
                com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                        com.particlesdevs.photoncamera.app.PhotonCamera.getApplicationContextStatic(),
                        iris26593NormalReference == null ? physicalID : iris26754PhysicalCameraId(iris26593NormalReference),
                        com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID());
        final boolean iris26935BOnJpegAtShutter =
                (iris26856FrozenExperiment ==
                        com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855 ||
                        iris26983COnAtPress)
                && mMotion26575SuperResAtShutter
                && (iris26983FrozenOutput!=null?iris26983FrozenOutput.rawSaver:PhotonCamera.getSettings().rawSaver) != 2;
        mIris26935BOnAcquisition = iris26935BOnJpegAtShutter;
        if (mIris26935BOnAcquisition) {
            // No old deferred-shutter intent may survive into this 15-RAW LKR batch.
            mMotion26598DeferredShutter.set(false);
            mMotion26679DeferredReadinessOwner = false;
        }
        final boolean iris26905BOffAllNormal = iris26905BOffNormalOnly(
                iris26856FrozenExperiment, mMotion26575SuperResAtShutter);
        final boolean iris26912AltHighlightsAtShutter =
                (iris26856FrozenExperiment ==
                    com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855 ||
                    iris26983COnAtPress) && iris26912AltHighlightAtPress;
        final float iris26912PreviewP995 = iris26912AltHighlightsAtShutter
                && mMotion26708PublishedGeneration == mIris26548CameraHealthGeneration
                && iris26593ReferenceTs != null
                && mMotion26708PublishedTimestampNs > 0L
                && Math.abs(iris26593ReferenceTs - mMotion26708PublishedTimestampNs)
                      <= MOTION_26709_METER_FRESH_NS
                && Float.isFinite(mMotion26709PublishedP995)
                ? mMotion26709PublishedP995 : Float.NaN;
        final Motion26505LongTicket iris26505LongTicket = new Motion26505LongTicket(
                iris26486ShortTicket.slot.shadowAuxSlot);
        mMotion26505CaptureLongTicket = iris26505LongTicket;
        final float[] iris26985CBracketEvs = new float[0]; // 26989 C LK-R HDR OFF
        if (iris26983COnAtPress) Log.i(TAG, "IRIS_26989_C_ON_HDR_OFF total=" + iris26593TotalTarget + " bracketFrames=0");
        final boolean iris26593LongBudgetAllows = iris26593TotalTarget >= 2 && !iris26905BOffAllNormal && !iris26983COnAtPress;
        final boolean iris26505LongRequested = iris26593LongBudgetAllows
                && applyMotion26505ExplicitLongCaptureIfUseful(
                        iris26505LongTicket, iris26593NormalReference);
        if (!iris26505LongRequested) {
            clearMotion26505LongTicket(iris26505LongTicket,
                    iris26905BOffAllNormal ? "26905_b_off_all_normal" :
                    (iris26593LongBudgetAllows ? "not_requested" : "total_budget_requires_normal"));
        }

        final int iris26593AuxCount = iris26505LongRequested ? 1 : 0;
        Log.i(TAG, "IRIS_26713_CAPTURE_DOMAIN_REFERENCE_PLAN"
                + " liveViewfinderOwner=26708_STABLE_HAL_APPEARANCE"
                + " oneShotReferenceSettled=" + mMotion26709ReferenceSettled
                + " referenceProtectionEv=" + mMotion26709FrozenCaptureProtectionEv
                + " highlightShortRequested=false highlightShortRetired=true"
                + " shadowLongRequested=" + iris26505LongRequested
                + " iris26905BOffAllNormal=" + iris26905BOffAllNormal
                + " frozenExperiment=" + iris26856FrozenExperiment.id
                + " halBaselinedLong=" + iris26505LongRequested + " totalTarget=" + iris26593TotalTarget
                + " normalTarget=" + (iris26593TotalTarget - iris26593AuxCount)
                + " equalExposureNormalReference=true captureDomainOnly=true"
                + " previewRepeatingNeverMutated=true recipeValidAtShutter="
                + iris26713RecipeValidAtShutter
                + " sdrZslEligible=" + iris26715SdrZslEligible
                + " negativeProtectionRequired=" + iris26715NegativeProtectionRequired
                + " zslDisabledOnlyForNegativeProtection=" + iris26715NegativeProtectionRequired
                + " recipeRebasedToCurrentHal=true targetOffsetEv="
                + iris26713NormalTargetOffsetEv);
        final int iris26593NormalTarget = iris26593TotalTarget - iris26593AuxCount;
        if (iris26593NormalTarget < 1) {
            iris26598PreShutterNormals.closeAll();
            iris26486ShortTicket.slot.sealAndClose();
            clearMotion26490CaptureShortTicket(iris26486ShortTicket, "invalid_total_budget");
            clearMotion26505LongTicket(iris26505LongTicket, "invalid_total_budget");
            recoverMotionCaptureAfterEarlyExit("IRIS_26593_INVALID_TOTAL_BUDGET", "Invalid Motion frame count");
            return;
        }

        iris26598PreShutterNormals.trimToLatest(iris26593NormalTarget - iris26985CBracketEvs.length);
        final int iris26593NormalAtPress = iris26598PreShutterNormals.images.size();
        /* IRIS_26856_AB_FULL_NORMAL_CAPTURE_ADMISSION
         * Only selected B/A+B replaces the old SR maximum/no-wait policy.
         * Preserve exact 26850 A-only SR and non-SR behavior. Snapshot the same
         * physical-lens selector once for both frame count and immutable plan.
         * Both B Super Res OFF and ON schedule every slider slot as NORMAL;
         * missing NORMALs are attempted by the inherited generation-owned bounded
         * top-up, with the original deadline and no degraded admission.
         */
        final boolean iris26856ExactNormals =
                iris26856FrozenExperiment != com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.ORIGINAL_26850;
        /* IRIS_26757_SR_MAXIMUM_NO_WAIT_CAPTURE
         * The user's frame slider is a maximum evidence budget, never a post-shutter latency
         * requirement. Super Res consumes every exact-exposure ZSL NORMAL already owned at press
         * when >=4 are available; if fewer than four exist, top up only to the four observations
         * required by the 2x translational model. Non-SR Motion retains the successful exact-count
         * policy unchanged. This prevents HAL AE-lock mismatch from burning the 3.5 s watchdog.
         */
        final int iris26757EffectiveNormalTarget = mMotion26575SuperResAtShutter && !iris26856ExactNormals
                ? Math.min(iris26593NormalTarget, Math.max(
                        Math.min(4, iris26593NormalTarget), iris26593NormalAtPress))
                : iris26593NormalTarget;
        iris26598PreShutterNormals.trimToLatest(iris26757EffectiveNormalTarget);
        final int iris26757EffectiveNormalAtPress = iris26598PreShutterNormals.images.size();
        final int iris26593MissingNormals = Math.max(0,
                iris26757EffectiveNormalTarget - iris26757EffectiveNormalAtPress);
        final int iris26757EffectiveTotalTarget = iris26757EffectiveNormalTarget + iris26593AuxCount;
        final long iris26593TimeoutMs = motion26593CompletionTimeoutMs(
                iris26593MissingNormals, iris26713NormalTargetExp,
                iris26480ShortHighlightRequested || iris26505LongRequested);
        final long iris26593StartMs = android.os.SystemClock.elapsedRealtime();
        final Motion26593CapturePlan iris26593Plan = new Motion26593CapturePlan(
                iris26757EffectiveTotalTarget, iris26757EffectiveNormalTarget,
                iris26480ShortHighlightRequested, iris26505LongRequested,
                iris26486ShortTicket, iris26505LongTicket,
                iris26713TargetMatchesHal ? iris26593NormalReference : null,
                iris26713TargetMatchesHal && iris26593ReferenceTs != null ? iris26593ReferenceTs : 0L,
                iris26713NormalTargetExp, iris26713NormalTargetIso,
                iris26713TargetMatchesHal, iris26713NormalTargetOffsetEv,
                iris26593StartMs, iris26593TimeoutMs,
                iris26598PreShutterNormals, mIris26548CameraHealthGeneration, physicalID,
                iris26856FrozenExperiment.id,
                iris26935BOnJpegAtShutter,
                iris26983FrozenOutput, iris26985CBracketEvs,
                iris26905BOffAllNormal,
                iris26912AltHighlightsAtShutter, iris26912PreviewP995,
                mPreviewAFMode, mFocus);
        mMotion26593CapturePlan = iris26593Plan;

        mMotionTopUpStartMs = iris26593StartMs;
        mMotionTopUpTargetFrames = iris26757EffectiveNormalTarget;
        mMotionTopUpMinimumFrames = iris26757EffectiveNormalTarget;
        mMotion26485PrebufferFullAtPress = iris26757EffectiveNormalAtPress >= iris26757EffectiveNormalTarget;

        final int iris26593BufferedRawFrames = iris26593Plan.ringCountAtPress;
        mMotionDiagnosticShotId = com.particlesdevs.photoncamera.util.MotionTrace.beginShot(
                physicalID, iris26757EffectiveTotalTarget, iris26593BufferedRawFrames,
                mMotionManualLadderActive, mMotionUnifiedGeneration);
        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId, "IRIS_26576_SR_SHUTTER_STATE",
                "frozen=" + mMotion26575SuperResAtShutter
                        + " preferenceReadbackDiagnosticOnly=" + PreferenceKeys.isIrisSuperResOn()
                        + " immutableBatch=true");
        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId, "IRIS_26593_TOTAL_FRAME_PLAN",
                "sliderTotal=" + iris26593TotalTarget
                        + " iris26905BOffAllNormal=" + iris26905BOffAllNormal
                        + " effectiveTotal=" + iris26757EffectiveTotalTarget
                        + " requestedNormalTarget=" + iris26593NormalTarget
                        + " normalTarget=" + iris26757EffectiveNormalTarget
                        + " shortExpected=" + iris26480ShortHighlightRequested
                        + " shortSubmitted=" + iris26593ShortSubmitted
                        + " longExpected=" + iris26505LongRequested
                        + " normalAtPress=" + iris26757EffectiveNormalAtPress
                        + " missingNormals=" + iris26593MissingNormals
                        + " bufferedRaw=" + iris26593BufferedRawFrames
                        + " timeoutMs=" + iris26593TimeoutMs
                        + " postShutterNormalAdmission=" + (iris26593MissingNormals > 0)
                        + " normalReferenceExposureNs=" + iris26713NormalTargetExp
                        + " normalReferenceIso=" + iris26713NormalTargetIso
                        + " captureDomainOnly=true previewRepeatingMutated=false"
                        + " preShutterNormalsGenerationOwned=true"
                        + " postShutterNormalsTicketOwned=true"
                        + " earlyRawTimestampRaceStaging=true"
                        + " normalRequestModeFrozenAtShutter=true"
                        + " superResCaptureBudgetOwner=" + mMotion26575SuperResAtShutter
                        + " exactTotalRequired=" + (!mMotion26575SuperResAtShutter || iris26856ExactNormals)
                        + " iris26856FrozenExperiment=" + iris26856FrozenExperiment.id
                        + " iris26856BExactNormalAdmission=" + iris26856ExactNormals
                        + " sliderIsMaximumWhenSuperRes=" + (mMotion26575SuperResAtShutter && !iris26856ExactNormals)
                        + " livePreviewOwner=SUCCESSFUL_26660_HAL_USER_AE"
                        + " auxiliaryPreviewAuthority=false");
        if (iris26593MissingNormals > 0
                && !submitMotion26593MissingNormals(iris26593Plan, iris26593MissingNormals)) {
            if(iris26997COnFinishAvailable(iris26593Plan,"submit_unavailable")) return;
            failMotion26593CapturePlan(iris26593Plan, "NORMAL_TOPUP_SUBMIT_FAILURE",
                    "Motion frame capture unavailable");
            return;
        }

        pollMotion26593CapturePlan(iris26593Plan);
    }    // IRIS_26343_GENERATION_SAFE_ZSL
    /*
     * IRIS_26378_SHORT_EXPOSURE_GROUP_PRECISION
     *
     * The previous 750 us minimum tolerance merged ~0.286 ms and ~0.60 ms
     * into one "equal exposure" group. That allowed the stale dark first-shot
     * RAWs to satisfy the top-up even after system AE had moved brighter.
     *
     * Below 2 ms use a 100 us / 12.5% floor. Above 2 ms retain the historical
     * 750 us tolerance, preserving indoor/night grouping behavior.
     */
    private long iris26378MotionExposureToleranceNs(
            long firstExposure,
            long secondExposure) {
        long exposureReference =
                Math.max(firstExposure, secondExposure);

        if (exposureReference <= 2_000_000L) {
            return Math.max(
                    100_000L,
                    exposureReference / 8L);
        }

        return Math.max(
                750_000L,
                exposureReference / 12L);
    }

    /* IRIS_26486_EXPOSURE_ENERGY_EV_GROUPING */
    private double motion26486ExposureEnergy(TotalCaptureResult result) {
        if (result == null) return Double.NaN;
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
        if (exposure == null || iso == null || exposure <= 0L || iso <= 0)
            return Double.NaN;
        return ((double) exposure) * ((double) iso);
    }

    private double motion26486ExposureDeltaEv(TotalCaptureResult first,
            TotalCaptureResult second) {
        double a = motion26486ExposureEnergy(first);
        double b = motion26486ExposureEnergy(second);
        if (!(a > 0.0) || !(b > 0.0)) return Double.POSITIVE_INFINITY;
        return Math.abs(Math.log(a / b) / Math.log(2.0));
    }

    /* IRIS_26871_B_SHUTTER_FLICKER_GROUP_GUARD
     * Equal time*ISO is not enough for flickering lights: a 4 ms / ISO 400
     * frame must not be stacked with an 8 ms / ISO 200 frame merely because
     * their integrated AE energies match. A keeps its proven energy-only
     * policy. B requires both equal energy and stable actual shutter time.
     * No manual sensor request, no row/pixel correction, and no new AE owner.
     */
    private boolean motionExposurePairMatches(
            TotalCaptureResult first, TotalCaptureResult second) {
        if (motion26486ExposureDeltaEv(first, second)
                > MOTION_26486_EXPOSURE_HALF_WINDOW_EV) return false;
        if (!iris26983MatchedNormalPolicySelected()) return true;
        if (first == null || second == null) return false;
        Long firstNs = first.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Long secondNs = second.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        if (firstNs == null || secondNs == null || firstNs <= 0L || secondNs <= 0L)
            return false;
        double shutterDeltaEv = Math.abs(
                Math.log((double) firstNs / (double) secondNs) / Math.log(2.0));
        return Double.isFinite(shutterDeltaEv)
                && shutterDeltaEv <= MOTION_26486_EXPOSURE_HALF_WINDOW_EV;
    }

    /*
     * IRIS_26378_SHADOW_DATA_READINESS
     *
     * Actual returned sensor metadata, never requested metadata:
     *   2 = >=0.50 ms at ISO <=100 (ready)
     *   1 = 0.40-0.50 ms at ISO <=100 (transitional)
     *   0 = <0.40 ms at ISO <=100 (stale/dark)
     *  -1 = not the bright/base-ISO class
     */
    private int iris26378ShadowReadiness(
            TotalCaptureResult result) {
        if (result == null) return -1;

        Long exposure =
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso =
                result.get(CaptureResult.SENSOR_SENSITIVITY);

        if (exposure == null
                || iso == null
                || exposure <= 0L
                || iso <= 0
                || iso > 100) {
            return -1;
        }

        if (exposure >= 500_000L) return 2;
        if (exposure >= 400_000L) return 1;
        return 0;
    }

    private boolean iris26378PreferShadowReadyGroup() {
        /* IRIS_26386_HAL_AE_GROUP_SELECTION */
        return false;
    }

    private TotalCaptureResult findBestMotionExposureGroup(
            List<Image> images,
            int startIndex) {
        if (images == null || images.isEmpty()) return null;

        TotalCaptureResult bestResult = null;
        int bestCount = 0;
        int bestReadiness = Integer.MIN_VALUE;

        boolean preferReady =
                iris26378PreferShadowReadyGroup();

        /*
         * IRIS_26378_ACTUAL_READY_GROUP_SELECTION
         *
         * Search newest to oldest as before.
         *
         * If the existing bright-scene AE bias is active, actual sensor
         * readiness outranks raw group count:
         * ready >=0.50ms > transitional > stale <0.40ms.
         *
         * Outside that bright/base-ISO class, behavior remains count-first.
         */
        for (int candidateIndex = images.size() - 1;
                candidateIndex >= Math.max(0, startIndex);
                candidateIndex--) {
            Image candidateImage = images.get(candidateIndex);
            if (candidateImage == null) continue;

            TotalCaptureResult candidateResult =
                    findNearestZslResult(
                            candidateImage.getTimestamp());
            if (candidateResult == null) continue;

            int matching = 0;
            for (int frameIndex = Math.max(0, startIndex);
                    frameIndex < images.size();
                    frameIndex++) {
                Image frameImage = images.get(frameIndex);
                if (frameImage == null) continue;

                TotalCaptureResult frameResult =
                        findNearestZslResult(
                                frameImage.getTimestamp());

                if (motionExposurePairMatches(
                        frameResult,
                        candidateResult)) {
                    matching++;
                }
            }

            int readiness =
                    iris26378ShadowReadiness(
                            candidateResult);

            boolean candidateInBrightClass =
                    readiness >= 0;

            boolean bestInBrightClass =
                    bestReadiness >= 0;

            boolean replace;

            if (preferReady
                    && candidateInBrightClass) {
                if (!bestInBrightClass) {
                    replace = true;
                } else if (readiness > bestReadiness) {
                    replace = true;
                } else if (readiness == bestReadiness) {
                    replace = matching > bestCount;
                } else {
                    replace = false;
                }
            } else if (preferReady
                    && bestInBrightClass) {
                replace = false;
            } else {
                replace = matching > bestCount;
            }

            if (replace) {
                bestCount = matching;
                bestReadiness = readiness;
                bestResult = candidateResult;
            }
        }

        return bestResult;
    }

    private int countValidMotionFrames() {
        int valid = 0;
        synchronized (mZslBufferLock) {
            List<Image> bufferedImages =
                    new ArrayList<>(mZslRingBuffer);
            TotalCaptureResult bestGroup =
                    findBestMotionExposureGroup(
                            bufferedImages,
                            0);

            for (Image image : bufferedImages) {
                if (image == null) continue;
                TotalCaptureResult frameResult =
                        findNearestZslResult(
                                image.getTimestamp());

                if (motionExposurePairMatches(
                        frameResult,
                        bestGroup)) {
                    valid++;
                }
            }
        }
        return valid;
    }


    // IRIS_26342_MOTION_CAPTURE_RECOVERY
    private void recoverMotionCaptureAfterEarlyExit(
            @NonNull String traceResult,
            @NonNull String userMessage) {
        mMotionTopUpActive = false;
        mZslCapturing = false;
        burst = false;

        /*
         * IRIS_26383_ABORT_UI_RESET
         * This helper is pre-processing recovery. Clear the global busy latch
         * so BUFFER_NOT_READY/EMPTY_BUFFER cannot leave the shutter stuck.
         */
        isProcessing = false;
        mState = STATE_PREVIEW;

        if (mBackgroundHandler != null) {
            mBackgroundHandler.post(this::unlockFocus);
        }

        Runnable restoreUi = () -> {
            try {
                cameraEventsListener.onCaptureSequenceCompleted(null);
            } catch (Exception sequenceError) {
                Log.e(TAG, "Motion early-exit sequence cleanup failed: "
                        + Log.getStackTraceString(sequenceError));
            }

            try {
                cameraEventsListener.onProcessingFinished(userMessage);
            } catch (Exception processingError) {
                Log.e(TAG, "Motion early-exit shutter cleanup failed: "
                        + Log.getStackTraceString(processingError));
            }
        };

        if (activity != null) {
            activity.runOnUiThread(restoreUi);
        } else {
            new Handler(Looper.getMainLooper()).post(restoreUi);
        }

        Log.w(TAG, "IRIS_26383_ABORT_UI_RESET"
                + " isProcessing=" + isProcessing
                + " result=" + traceResult);
        Log.w(TAG, "MOTION_CAPTURE_RECOVERED"
                + " result=" + traceResult
                + " generation=" + mMotionUnifiedGeneration
                + " settled=" + mMotionUnifiedSettledFrames
                + " aeProbe=" + mMotionAeProbeActive);
        showToast(userMessage);
        scheduleMotion26598DeferredShutterReplay("early_recovery_" + traceResult);
    }


    /** Camera2 result-owned physical exposure, never an unrelated logical-camera pair. */
    private CaptureResult iris26985PhysicalResult(TotalCaptureResult result,String physical) {
        if(result==null || !Objects.equals(physical,iris26754PhysicalCameraId(result)))return null;
        CaptureResult exact=result;
        if(Build.VERSION.SDK_INT>=28 && result.getPhysicalCameraResults().containsKey(physical))
            exact=result.getPhysicalCameraResults().get(physical);
        if(exact==null || !Objects.equals(exact.get(CaptureResult.SENSOR_TIMESTAMP),
                result.get(CaptureResult.SENSOR_TIMESTAMP)))return null;
        return exact;
    }
    private boolean iris26985PhysicalPairMatches(TotalCaptureResult result,String physical,long targetNs,int targetIso) {
        CaptureResult exact=iris26985PhysicalResult(result,physical);
        if(exact==null)return false;
        Long ns=exact.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso=exact.get(CaptureResult.SENSOR_SENSITIVITY);
        return ns!=null && iso!=null && Iris26983COnCaptureSafety.frozenNormalPairMatches(
                ns,iso,targetNs,targetIso,MOTION_26486_EXPOSURE_HALF_WINDOW_EV,true);
    }
    private void iris26985FreezePhysicalRadiometry(ImageFrame frame,TotalCaptureResult total,String physical) {
        CaptureResult exact=iris26985PhysicalResult(total,physical);
        if(exact==null)throw new IllegalStateException("26985 C physical RAW metadata missing");
        CameraCharacteristics c=mCameraCharacteristicsMap.get(physical);
        if(c==null)c=mCameraCharacteristics;
        if(c==null)throw new IllegalStateException("26985 C physical characteristics missing");
        Long ns=exact.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer iso=exact.get(CaptureResult.SENSOR_SENSITIVITY);
        float[] black=exact.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL);
        Integer white=exact.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL);
        if(white==null)white=c.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
        if(black==null){
            android.hardware.camera2.params.BlackLevelPattern pattern=c.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
            if(pattern!=null){int[] v=new int[4];pattern.copyTo(v,0);black=new float[]{v[0],v[1],v[2],v[3]};}
        }
        if(ns==null || ns<=0 || iso==null || iso<=0 || white==null || white<=1 || white>65535 || black==null || black.length!=4)
            throw new IllegalStateException("26985 C physical exposure/levels missing");
        for(float b:black)if(!Float.isFinite(b)||b<0||b>=white)throw new IllegalStateException("26985 invalid C physical black");
        frame.motionV2ActualExposureNs=ns;frame.motionV2ActualIso=iso;
        frame.motionV2ExposureEnergy=ExposureIndex.time2sec(ns)*iso;
        System.arraycopy(black,0,frame.motionV2BlackLevel,0,4);
        frame.motionV2BlackLevelValid=true;frame.motionV2WhiteLevel=white;frame.motionV2WhiteLevelValid=true;
    }

    private float[] iris26985PlanCOnHdrAuto(Motion26598PreShutterNormals owned,
            long baseNs, int iso, int total, String physical) {
        if (owned.images.size() < 3 || total < 3 || baseNs <= 0 || iso <= 0) return new float[0];
        try {
            CameraCharacteristics c = mCameraCharacteristicsMap.get(physical);
            if (c == null) c = mCameraCharacteristics;
            if (c == null) return new float[0];
            int[] caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            boolean manual = false;
            if (caps != null) for (int cap : caps) if (cap == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) manual = true;
            android.util.Range<Long> range = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            if (!manual || range == null) return new float[0];
            Image im = Collections.max(owned.images, Comparator.comparingLong(Image::getTimestamp));
            TotalCaptureResult result = owned.results.get(im.getTimestamp());
            if (!iris26985PhysicalPairMatches(result,physical,baseNs,iso) ||
                    im.getFormat() != ImageFormat.RAW_SENSOR) return new float[0];
            CaptureResult exact = iris26985PhysicalResult(result,physical);
            if (exact == null || !Objects.equals(exact.get(CaptureResult.SENSOR_TIMESTAMP), im.getTimestamp())) return new float[0];
            float[] black = exact.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL);
            if (black == null) {
                android.hardware.camera2.params.BlackLevelPattern pattern = c.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
                if (pattern == null) return new float[0];
                int[] values = new int[4]; pattern.copyTo(values, 0);
                black = new float[]{values[0], values[1], values[2], values[3]};
            }
            Integer white = exact.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL);
            if (white == null) white = c.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
            Image.Plane[] planes = im.getPlanes();
            if (white == null || planes.length != 1) return new float[0];
            int tile = com.hinnka.mycamera.processor.Iris26985CLkrNative.nativeAutoTileSize(im.getWidth(), im.getHeight(), 1);
            float[] evs = com.hinnka.mycamera.processor.experimentc.lkr2420.Iris26985CHdrAuto.plan(
                    planes[0].getBuffer().duplicate(), im.getWidth(), im.getHeight(), planes[0].getRowStride(),
                    planes[0].getPixelStride(), black, white, tile, baseNs, range.getLower(), range.getUpper(), total);
            Log.i(TAG, "IRIS_26985_C_ON_HDR_AUTO total=" + total + " evs=" + java.util.Arrays.toString(evs));
            return evs;
        } catch (RuntimeException e) {
            Log.w(TAG, "IRIS_26985_C_ON_HDR_AUTO measurement unavailable", e);
            return new float[0];
        }
    }

    private void finalizeMotionZslCapture(@NonNull Motion26593CapturePlan iris26593Plan) {
        if (iris26593Plan == null || mMotion26593CapturePlan != iris26593Plan) {
            throw new IllegalStateException("26593 finalize requires the exact active generation plan");
        }
        final Motion26486ShortTicket iris26486ShortTicket = iris26593Plan.shortTicket;
        final Motion26505LongTicket iris26505LongTicket = iris26593Plan.longTicket;
        final int frameCount = iris26593Plan.normalTargetFrames;
        final int candidateCount = iris26593Plan.totalTargetFrames;
        cameraRotation = PhotonCamera.getGravity().getCameraRotation(iris27008PreviewSensorOrientation());
        BurstShakiness = new ArrayList<>();
        mExposures = new HashMap<>();

        /* IRIS_26598_IMMUTABLE_NORMAL_SET_DRAIN
         * Finalization consumes only the exact generation-owned NORMAL Images. The rolling ZSL
         * ring is not a capture source after shutter and therefore cannot replace pre-shutter
         * evidence with unrelated repeating-preview RAWs.
         */
        int validAtDrain = countMotion26593NormalFrames(iris26593Plan);
        List<Image> rawImages = (validAtDrain >= mMotionTopUpMinimumFrames ||
                iris26997COnPartialAllowed(iris26593Plan,validAtDrain))
                ? iris26593Plan.takeOwnedNormalImages() : null;

        if (rawImages == null) {
            Log.w(TAG, "MOTION_DRAIN_DEFERRED"
                    + " valid=" + validAtDrain
                    + " minimum=" + mMotionTopUpMinimumFrames
                    + " generation=" + mMotionUnifiedGeneration);
            com.particlesdevs.photoncamera.util.MotionTrace.finish(
                    mMotionDiagnosticShotId,
                    "VALID_BUFFER_NOT_READY",
                    "valid=" + validAtDrain
                            + " minimum=" + mMotionTopUpMinimumFrames
                            + " generation=" + mMotionUnifiedGeneration);
            failMotion26593CapturePlan(iris26593Plan, "VALID_BUFFER_NOT_READY",
                    "Motion buffer preparing");
            return;
        }

        if (isMotion26725GooglePixelCompatibilityRoute()) {
            boolean iris26725AllNormalPlanesReadable = true;
            for (Image image : rawImages) {
                if (!motion26725ValidateGoogleRawImageForCpuCopy(image, "NORMAL")) {
                    iris26725AllNormalPlanesReadable = false;
                    break;
                }
            }
            if (!iris26725AllNormalPlanesReadable) {
                for (Image image : rawImages) {
                    if (image != null) try { image.close(); } catch (Throwable ignored) {}
                }
                failMotion26593CapturePlan(iris26593Plan, "GOOGLE_RAW_CPU_PLANE_UNREADABLE",
                        "RAW capture unavailable on this camera session");
                return;
            }
            Log.i(TAG, "IRIS_26725_GOOGLE_RAW_CPU_BATCH_PREFLIGHT"
                    + " normalFrames=" + rawImages.size()
                    + " allCpuReadable=true nativeCopySafe=true");
        }

        /* IRIS_26593_WHOLE_RING_EXACT_NORMAL_SELECTION */
        int skip = 0;

        /* IRIS_26593_EXACT_TOTAL_EXPOSURE_AUTHORITY
         * The shutter-frozen NORMAL reference is the only normal-group owner. Opportunistic
         * pre-shutter shadow promotion is disabled: a LONG must have occupied a reserved slider
         * slot in the immutable plan, otherwise adding it here would violate exact total N.
         */
        TotalCaptureResult bestExposureGroup = iris26593Plan.normalReferenceResult;
        ImageFrame irisV13ShadowAuxFrame = null;
        long irisV13ShadowAuxTimestamp = -1L;
        TotalCaptureResult irisV13ShadowAuxResult = null;
        int irisV13ShadowAuxIndex = -1;
        final long irisV13ShadowSelectStartNs = System.nanoTime();
        /* rawImages is the exact generation-owned NORMAL set: accepted pre-shutter ZSL
         * evidence plus only timestamp-owned missing NORMAL top-ups. */
        final long irisV13PreShutterCeilingNs = iris26593Plan.normalReferenceTimestampNs;
        final double irisV13NormalEnergy = motion26486ExposureEnergy(bestExposureGroup);
        Long irisV13NormalExpObj = bestExposureGroup == null ? null
                : bestExposureGroup.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Integer irisV13NormalIsoObj = bestExposureGroup == null ? null
                : bestExposureGroup.get(CaptureResult.SENSOR_SENSITIVITY);
        final long irisV13NormalExpNs = irisV13NormalExpObj == null ? 0L : irisV13NormalExpObj;
        final int irisV13NormalIso = irisV13NormalIsoObj == null ? 0 : irisV13NormalIsoObj;
        final long irisV13ShortTicketTimestamp = iris26486ShortTicket == null
                ? 0L : iris26486ShortTicket.expectedTimestampNs();
        double irisV13BestShadowExposureRatio = 0.0;
        int irisV13RingExact = 0, irisV13RingNormalEligible = 0;
        int irisV13DrainNormalEligible = 0, irisV13RingBrighter = 0;
        StringBuilder irisV13RingExposureTrace = new StringBuilder();
        for (int i = 0; i < rawImages.size(); ++i) {
            Image im = rawImages.get(i);
            if (im == null) continue;
            long rawTs = im.getTimestamp();
            TotalCaptureResult rr = iris26593Plan.normalResult(rawTs);
            Long rrTs = rr == null ? null : rr.get(CaptureResult.SENSOR_TIMESTAMP);
            Long e = rr == null ? null : rr.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Integer iso = rr == null ? null : rr.get(CaptureResult.SENSOR_SENSITIVITY);
            boolean exact = rrTs != null && rrTs == rawTs;
            if (exact) irisV13RingExact++;
            boolean normalEligible = motionExposurePairMatches(rr, bestExposureGroup) ||
                (iris26593Plan.iris26983COnOutput != null && iris26593Plan.iris26985CBracketEv(rawTs) != 0f);
            if (normalEligible) {
                irisV13RingNormalEligible++;
                if (i >= skip) irisV13DrainNormalEligible++;
            }
            double energy = motion26486ExposureEnergy(rr);
            double energyRatio = irisV13NormalEnergy > 0.0 && energy > 0.0
                    ? energy / irisV13NormalEnergy : Double.NaN;
            double deltaEv = energyRatio > 0.0
                    ? Math.log(energyRatio) / Math.log(2.0) : Double.NaN;
            boolean taggedShort = (rr != null && rr.getRequest() != null
                    && MOTION_26480_SHORT_TAG.equals(rr.getRequest().getTag()))
                    || (irisV13ShortTicketTimestamp > 0L && rawTs == irisV13ShortTicketTimestamp)
                    || (mMotion26480ShortResultTimestampNs > 0L
                            && rawTs == mMotion26480ShortResultTimestampNs);
            boolean preShutter = rawTs <= irisV13PreShutterCeilingNs;
            double exposureRatio = irisV13NormalExpNs > 0L && e != null && e > 0L
                    ? e / (double) irisV13NormalExpNs : Double.NaN;
            /* IRIS_26593_UNRESERVED_SHADOW_AUX_DISABLED */
            boolean brighter = false;
            if (brighter) {
                irisV13RingBrighter++;
                if (irisV13ShadowAuxTimestamp < 0L || rawTs > irisV13ShadowAuxTimestamp) {
                    irisV13BestShadowExposureRatio = energyRatio;
                    irisV13ShadowAuxTimestamp = rawTs;
                    irisV13ShadowAuxResult = rr;
                    irisV13ShadowAuxIndex = i;
                }
            }
            if (irisV13RingExposureTrace.length() > 0) irisV13RingExposureTrace.append(';');
            irisV13RingExposureTrace.append(i).append(':').append(rawTs).append('/')
                    .append(e).append('/').append(iso).append("/dEv=").append(deltaEv)
                    .append("/normalEligible=").append(normalEligible)
                    .append("/inNormalDrainWindow=").append(i >= skip)
                    .append("/pre=").append(preShutter)
                    .append("/short=").append(taggedShort)
                    .append("/shadowEligible=").append(brighter);
        }

        if (irisV13ShadowAuxIndex >= 0 && irisV13ShadowAuxResult != null) {
            Image img = rawImages.get(irisV13ShadowAuxIndex);
            try {
                int rowStride = img.getPlanes()[0].getRowStride();
                int pixelStride = img.getPlanes()[0].getPixelStride();
                int width = (img.getFormat() == ImageFormat.RAW10)
                        ? img.getWidth()
                        : (pixelStride > 0 ? rowStride / pixelStride : img.getWidth());
                int height = img.getHeight();
                int bufCapacity = img.getPlanes()[0].getBuffer().capacity();
                int offset = 0;
                if (PhotonCamera.getSettings().aspect169 && width > height) {
                    height = width * 9 / 16;
                    int offsetH = (img.getHeight() - height) / 2;
                    offsetH -= offsetH % 2;
                    offset = rowStride * offsetH;
                    bufCapacity = rowStride * height;
                }
                Allocator.binning = PhotonCamera.getSettings().binning;
                ImageFrame shadow = new ImageFrame(
                        img.getPlanes()[0].getBuffer(), img.getFormat(),
                        width, rowStride, offset, bufCapacity);
                shadow.timestamp = img.getTimestamp();
                shadow.width = width;
                shadow.height = height;
                if (PhotonCamera.getSettings().binning) {
                    shadow.width /= 2;
                    shadow.height /= 2;
                }
                shadow.setMotionV2PlaneLayout(
                        img.getFormat(), img.getWidth(), height, rowStride, pixelStride,
                        PhotonCamera.getSettings().binning);
                populateMotion26480FrameMetadata(shadow, irisV13ShadowAuxResult, false);
                if (shadow.motionV2ExposureEnergy > 0.0) {
                    irisV13ShadowAuxFrame = shadow;
                } else {
                    shadow.close();
                    irisV13ShadowAuxTimestamp = -1L;
                    irisV13ShadowAuxResult = null;
                    irisV13ShadowAuxIndex = -1;
                }
            } catch (Throwable shadowCopyError) {
                if (irisV13ShadowAuxFrame != null) {
                    try { irisV13ShadowAuxFrame.close(); } catch (Throwable ignored) {}
                    irisV13ShadowAuxFrame = null;
                }
                irisV13ShadowAuxTimestamp = -1L;
                irisV13ShadowAuxResult = null;
                irisV13ShadowAuxIndex = -1;
                Log.w(TAG, "IRIS_26498_V13_SHADOW_AUX_COPY_REJECTED", shadowCopyError);
            }
        }
        final long irisV13ShadowSelectCpuMs =
                (System.nanoTime() - irisV13ShadowSelectStartNs) / 1_000_000L;
        int iris26593NormalEligibleToSkip = Math.max(0,
                irisV13RingNormalEligible - frameCount);

        Log.i(TAG, "IRIS_26498_V13_RING_EXPOSURE_DISTRIBUTION"
                + " frozenRingFrames=" + rawImages.size()
                + " normalDrainWindowFrames=" + (rawImages.size() - skip)
                + " exactMetadata=" + irisV13RingExact
                + " ringNormalEligible=" + irisV13RingNormalEligible
                + " drainNormalEligible=" + irisV13DrainNormalEligible
                + " shadowAuxCandidateFrames=" + irisV13RingBrighter
                + " normalExposureNs=" + irisV13NormalExpNs
                + " normalIso=" + irisV13NormalIso
                + " preShutterCeilingNs=" + irisV13PreShutterCeilingNs
                + " shadowAuxTimestamp=" + irisV13ShadowAuxTimestamp
                + " shadowAuxIndex=" + irisV13ShadowAuxIndex
                + " shadowAuxSelected=" + (irisV13ShadowAuxFrame != null)
                + " shadowAuxSelectMs=" + irisV13ShadowSelectCpuMs
                + " frames=[" + irisV13RingExposureTrace + "]");

        /* Preserve 26494 normal drain semantics byte-for-byte after the read-only full-ring scan.
         * The selected shadow RAW has already been copied into independently owned memory. */
        for (int i = 0; i < skip; i++) {
            rawImages.get(i).close();
        }

        // IRIS_26593_SHUTTER_FROZEN_NORMAL_METADATA: all selected NORMALs match this exposure group.
        double previewExpTime = 1.0;
        double previewISO = 100.0;
        long exposureTimeNs = 0;
        if (iris26593Plan.normalReferenceResult != null) {
            Long expTimeNs = iris26593Plan.normalReferenceResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            Integer isoVal = iris26593Plan.normalReferenceResult.get(CaptureResult.SENSOR_SENSITIVITY);
            if (expTimeNs != null) {
                exposureTimeNs = expTimeNs;
                previewExpTime = expTimeNs / 1_000_000_000.0;
            }
            if (isoVal != null) previewISO = isoVal.doubleValue();
        }
        final double exposureVal = previewExpTime * previewISO;

        // Copy selected Images to ImageFrames only now (on shutter press)
        List<ImageFrame> selected = new ArrayList<>();
        HashMap<Long, TotalCaptureResult> selectedResults = new HashMap<>();
        int iris26678CorrectedNormals = 0;
        int iris26720FlickerEvidenceNormals = 0;
        ImageFrame iris26480ShortFrame = null;
        TotalCaptureResult iris26480ShortResult = null;

        for (int i = skip; i < rawImages.size(); i++) {
            Image img = rawImages.get(i);
            TotalCaptureResult frameResult = iris26593Plan.normalResult(img.getTimestamp());
            if (irisV13ShadowAuxFrame != null
                    && img.getTimestamp() == irisV13ShadowAuxTimestamp) {
                img.close();
                Log.i(TAG, "IRIS_26498_V13_SHADOW_AUX_ORIGINAL_IMAGE_CONSUMED"
                        + " timestamp=" + irisV13ShadowAuxTimestamp
                        + " copiedBeforePrefixClose=true separateShadowAux=true commonSabreDownstream=true");
                continue;
            }
            boolean iris26486TaggedShort = frameResult != null
                    && frameResult.getRequest() != null
                    && MOTION_26480_SHORT_TAG.equals(frameResult.getRequest().getTag());
            long iris26490TicketIdentityTimestamp = iris26486ShortTicket == null
                    ? 0L : iris26486ShortTicket.expectedTimestampNs();
            boolean iris26480IsShort = iris26486TaggedShort
                    || (iris26490TicketIdentityTimestamp > 0L
                            && img.getTimestamp() == iris26490TicketIdentityTimestamp)
                    || (mMotion26480ShortResultTimestampNs > 0L
                            && img.getTimestamp() == mMotion26480ShortResultTimestampNs);
            if (iris26480IsShort && frameResult == null && iris26486ShortTicket != null) {
                boolean stagedExact = stageMotion26489ShortRawCandidate(iris26486ShortTicket, img);
                Log.i(TAG, "IRIS_26490_SHORT_DRAIN_EXACT_PRE_RESULT_STAGED"
                        + " timestamp=" + img.getTimestamp()
                        + " expectedTimestamp=" + iris26490TicketIdentityTimestamp
                        + " staged=" + stagedExact
                        + " normalExposureGroupAdmission=false");
                img.close();
                continue;
            }
            if (iris26480IsShort && iris26480ShortFrame == null) {
                int rowStride = img.getPlanes()[0].getRowStride();
                int pixelStride = img.getPlanes()[0].getPixelStride();
                int width = (img.getFormat() == ImageFormat.RAW10)
                        ? img.getWidth()
                        : (pixelStride > 0 ? rowStride / pixelStride : img.getWidth());
                int height = img.getHeight();
                int bufCapacity = img.getPlanes()[0].getBuffer().capacity();
                int offset = 0;
                if (PhotonCamera.getSettings().aspect169 && width > height) {
                    height = width * 9 / 16;
                    int offsetH = (img.getHeight() - height) / 2;
                    offsetH -= offsetH % 2;
                    offset = rowStride * offsetH;
                    bufCapacity = rowStride * height;
                }
                Allocator.binning = PhotonCamera.getSettings().binning;
                ImageFrame shortFrame = new ImageFrame(
                        img.getPlanes()[0].getBuffer(), img.getFormat(),
                        width, rowStride, offset, bufCapacity);
                shortFrame.timestamp = img.getTimestamp();
                shortFrame.width = width;
                shortFrame.height = height;
                if (PhotonCamera.getSettings().binning) {
                    shortFrame.width /= 2;
                    shortFrame.height /= 2;
                }
                shortFrame.setMotionV2PlaneLayout(
                        img.getFormat(), img.getWidth(), height, rowStride, pixelStride,
                        PhotonCamera.getSettings().binning);
                long shortExpNs = mMotion26480ShortActualExposureNs;
                int shortIso = mMotion26480ShortActualIso;
                if (frameResult != null) {
                    Long e = frameResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                    Integer s = frameResult.get(CaptureResult.SENSOR_SENSITIVITY);
                    if (e != null) shortExpNs = e;
                    if (s != null) shortIso = s;
                }
                shortFrame.motionV2ActualExposureNs = shortExpNs;
                shortFrame.motionV2ActualIso = shortIso;
                shortFrame.motionV2ExposureEnergy = ExposureIndex.time2sec(shortExpNs) * shortIso;
                populateMotion26480FrameMetadata(shortFrame, frameResult, true);
                if (shortFrame.motionV2ExposureEnergy <= 0.0)
                    shortFrame.motionV2ExposureEnergy = ExposureIndex.time2sec(shortExpNs) * shortIso;
                if (frameResult != null) selectedResults.put(shortFrame.timestamp, frameResult);
                mExposures.put(shortFrame.timestamp, shortFrame.motionV2ExposureEnergy);
                iris26480ShortFrame = shortFrame;
                iris26480ShortResult = frameResult;
                img.close();
                Log.i(TAG, "IRIS_26480_SHORT_FRAME_TRANSPORTED"
                        + " timestamp=" + shortFrame.timestamp
                        + " exposureNs=" + shortFrame.motionV2ActualExposureNs
                        + " iso=" + shortFrame.motionV2ActualIso
                        + " energy=" + shortFrame.motionV2ExposureEnergy
                        + " noiseS=" + shortFrame.motionV2NoiseS
                        + " noiseO=" + shortFrame.motionV2NoiseO
                        + " excludedFromNormalExposureGroup=true");
                continue;
            }

            final float iris26985BracketEv = iris26593Plan.iris26985CBracketEv(img.getTimestamp());
            boolean exposureAccepted = iris26593Plan.iris26983COnOutput != null
                    ? iris26985PhysicalPairMatches(frameResult,iris26593Plan.physicalCameraId,
                            com.hinnka.mycamera.processor.experimentc.lkr2420.Iris26985CHdrAuto.shutterNs(
                                iris26593Plan.normalTargetExposureNs, iris26985BracketEv),iris26593Plan.normalTargetIso)
                    : motionExposurePairMatches(frameResult, bestExposureGroup);
            if (!exposureAccepted) {
                img.close();
                continue;
            }
            if (iris26593NormalEligibleToSkip > 0) {
                iris26593NormalEligibleToSkip--;
                img.close();
                continue;
            }
            int rowStride = img.getPlanes()[0].getRowStride();
            int pixelStride = img.getPlanes()[0].getPixelStride();
            int width = (img.getFormat() == ImageFormat.RAW10)
                    ? img.getWidth()
                    : (pixelStride > 0 ? rowStride / pixelStride : img.getWidth());
            int height = img.getHeight();
            int bufCapacity = img.getPlanes()[0].getBuffer().capacity();
            int offset = 0;
            if ((iris26593Plan.iris26983COnOutput!=null?iris26593Plan.iris26983COnOutput.aspect169:PhotonCamera.getSettings().aspect169) && width > height) {
                height = width * 9 / 16;
                int offsetH = (img.getHeight() - height) / 2;
                offsetH -= offsetH % 2;
                offset = rowStride * offsetH;
                bufCapacity = rowStride * height;
            }
            Allocator.binning = PhotonCamera.getSettings().binning;
            ImageFrame frame = new ImageFrame(img.getPlanes()[0].getBuffer(), img.getFormat(),
                    width, rowStride, offset, bufCapacity);
            frame.timestamp = img.getTimestamp();
            frame.motionV2ReconstructionExperiment26856 = iris26593Plan.reconstructionExperiment26856;
            frame.iris26985CBracketEv = iris26985BracketEv;
            if(iris26593Plan.iris26983COnOutput!=null) {
                frame.iris26985CCaptureWallTimeMillis=iris26593Plan.iris26983COnOutput.captureWallTimeMillis;
                frame.iris26985CRawCropY=offset/rowStride;
            }
            frame.motionV2AlternativeHighlight26912 = iris26593Plan.alternativeHighlight26912;
            frame.motionV2PreviewHighlightP99526912 = iris26593Plan.previewHighlightP99526912;

            frame.width = width;
            frame.height = height;
            if(PhotonCamera.getSettings().binning) {
                frame.width/= 2;
                frame.height/= 2;
            }
            frame.setMotionV2PlaneLayout(
                    img.getFormat(), img.getWidth(), height, rowStride, pixelStride,
                    PhotonCamera.getSettings().binning);
            img.close();
            long actualExposureNs = exposureTimeNs;
            int actualIso = (int)previewISO;
            if (frameResult != null) {
                Long e = frameResult.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                Integer s = frameResult.get(CaptureResult.SENSOR_SENSITIVITY);
                if (e != null) actualExposureNs = e;
                if (s != null) actualIso = s;
                selectedResults.put(frame.timestamp, frameResult);
            }
            frame.motionV2ActualExposureNs = actualExposureNs;
            frame.motionV2ActualIso = actualIso;
            frame.motionV2ExposureEnergy = ExposureIndex.time2sec(actualExposureNs) * actualIso;
            populateMotion26480FrameMetadata(frame, frameResult, false);
            if(iris26593Plan.iris26983COnOutput!=null) {
                try { iris26985FreezePhysicalRadiometry(frame,frameResult,iris26593Plan.physicalCameraId); }
                catch(RuntimeException badMetadata) {selectedResults.remove(frame.timestamp);frame.close();Log.e(TAG,"26985 rejected C physical RAW",badMetadata);continue;}
            }
            // 26920: freeze the per-physical-lens switch at actual NORMAL RAW
            // admission, before processing can run on a different worker.
            // No exposure/frame-selection/Camera2 request contract changes.
            if ("B".equals(frame.motionV2ReconstructionExperiment26856) &&
                    mMotion26575SuperResAtShutter) {
                com.particlesdevs.photoncamera.settings.Iris26920LensSettings.freezeNormal(
                        com.particlesdevs.photoncamera.app.PhotonCamera.getApplicationContextStatic(),
                        frame.motionV2PhysicalCameraId, frame.timestamp,
                        true, true);
            }
            if (iris26985BracketEv == 0f && applyMotion26678NormalRowFlickerCorrection(frame)) {
                // Permanent regression sentinel: this must remain unreachable in 26720.
                iris26678CorrectedNormals++;
            }
            if (frame.motionV2ExposureEnergy <= 0.0)
                frame.motionV2ExposureEnergy = ExposureIndex.time2sec(actualExposureNs) * actualIso;
            mExposures.put(frame.timestamp, frame.motionV2ExposureEnergy);
            selected.add(frame);
        }
        int actualCount = selected.size();
        /* IRIS_26486_WHOLE_GROUP_EXPOSURE_SPAN_PROOF */
        if ((iris26593Plan.iris26983COnOutput!=null && actualCount<2) ||
                (actualCount != iris26593Plan.normalTargetFrames && !iris26997COnPartialAllowed(iris26593Plan,actualCount))) {
            for (ImageFrame f : selected) if (f != null) f.close();
            if (iris26480ShortFrame != null) iris26480ShortFrame.close();
            if (irisV13ShadowAuxFrame != null) irisV13ShadowAuxFrame.close();
            failMotion26593CapturePlan(iris26593Plan, "NORMAL_COUNT_MISMATCH",
                    "Motion frame capture incomplete");
            return;
        }
        if(iris26593Plan.iris26983COnOutput!=null) {
            float[] planned=iris26593Plan.iris26985CBracketEvs.clone();
            float[] seen=new float[planned.length];int count=0;
            for(ImageFrame f:selected)if(f.iris26985CBracketEv!=0f){if(count<seen.length)seen[count]=f.iris26985CBracketEv;count++;}
            java.util.Arrays.sort(planned);java.util.Arrays.sort(seen);
            if(count!=planned.length||!java.util.Arrays.equals(planned,seen)){
                for(ImageFrame f:selected)f.close();
                if(iris26480ShortFrame!=null)iris26480ShortFrame.close();
                if(irisV13ShadowAuxFrame!=null)irisV13ShadowAuxFrame.close();
                failMotion26593CapturePlan(iris26593Plan,"C_HDR_SLOT_MISMATCH","Motion frame capture incomplete");return;
            }
        }
        double iris26486MinEnergy = Double.POSITIVE_INFINITY;
        double iris26486MaxEnergy = 0.0;
        for (ImageFrame f : selected) {
            if (f != null && f.iris26985CBracketEv == 0f && f.motionV2ExposureEnergy > 0.0) {
                iris26486MinEnergy = Math.min(iris26486MinEnergy, f.motionV2ExposureEnergy);
                iris26486MaxEnergy = Math.max(iris26486MaxEnergy, f.motionV2ExposureEnergy);
            }
        }
        double iris26486SpanEv = iris26486MinEnergy > 0.0 && iris26486MaxEnergy >= iris26486MinEnergy
                ? Math.log(iris26486MaxEnergy / iris26486MinEnergy) / Math.log(2.0)
                : Double.POSITIVE_INFINITY;
        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId, "IRIS_26486_EXPOSURE_GROUP_SPAN",
                "frames=" + actualCount + " minEnergy=" + iris26486MinEnergy
                        + " maxEnergy=" + iris26486MaxEnergy
                        + " spanEv=" + iris26486SpanEv
                        + " maxAllowedEv=" + MOTION_26486_MAX_GROUP_SPAN_EV);
        if (!(iris26486SpanEv <= MOTION_26486_MAX_GROUP_SPAN_EV + 1.0e-4)) {
            for (ImageFrame f : selected) if (f != null) f.close();
            if (iris26480ShortFrame != null) iris26480ShortFrame.close();
            if (irisV13ShadowAuxFrame != null) irisV13ShadowAuxFrame.close();
            failMotion26593CapturePlan(iris26593Plan, "EXPOSURE_GROUP_SPAN_REJECTED",
                    "Motion exposure changed");
            return;
        }
        if (iris26480ShortFrame != null) {
            double minNormalEnergy=Double.POSITIVE_INFINITY;
            for(ImageFrame n:selected) if(n!=null&&n.motionV2ExposureEnergy>0.0)
                minNormalEnergy=Math.min(minNormalEnergy,n.motionV2ExposureEnergy);
            if(!(iris26480ShortFrame.motionV2ExposureEnergy>0.0&&Double.isFinite(minNormalEnergy)
                    &&iris26480ShortFrame.motionV2ExposureEnergy<minNormalEnergy)){
                Log.w(TAG,"IRIS_26480_SHORT_ROLE_REJECTED_AT_DRAIN reason=notStrictlyLowerThanEveryNormal"
                        +" shortEnergy="+iris26480ShortFrame.motionV2ExposureEnergy+" minNormalEnergy="+minNormalEnergy);
                mExposures.remove(iris26480ShortFrame.timestamp);selectedResults.remove(iris26480ShortFrame.timestamp);
                iris26480ShortFrame.close();iris26480ShortFrame=null;iris26480ShortResult=null;
            }
        }
        final com.particlesdevs.photoncamera.processing.MotionBatch.ShortHighlightSlot
                iris26486ShortSlot = iris26486ShortTicket != null
                        ? iris26486ShortTicket.slot
                        : new com.particlesdevs.photoncamera.processing.MotionBatch.ShortHighlightSlot();
        if (irisV13ShadowAuxFrame != null) {
            long shadowTs = irisV13ShadowAuxFrame.timestamp;
            boolean shadowAccepted = iris26486ShortSlot.shadowAuxSlot.offer(irisV13ShadowAuxFrame);
            Log.i(TAG, "IRIS_26498_V13_SHADOW_AUX_BATCH_DELIVERY"
                    + " accepted=" + shadowAccepted
                    + " timestamp=" + shadowTs
                    + " separateAuxSlot=true commonSabreDownstream=true");
            irisV13ShadowAuxFrame = null;
        }
        if (iris26480ShortFrame != null) {
            long iris26486ShortTs = iris26480ShortFrame.timestamp;
            boolean iris26490ShortAcceptedAtDrain = iris26486ShortSlot.offer(iris26480ShortFrame);
            if (iris26490ShortAcceptedAtDrain && iris26486ShortTicket != null) {
                clearMotion26490CaptureShortTicket(iris26486ShortTicket, "drain_exact_delivery");
            }
            Log.i(TAG, "IRIS_26490_SHORT_DRAIN_DELIVERY"
                    + " accepted=" + iris26490ShortAcceptedAtDrain
                    + " timestamp=" + iris26486ShortTs
                    + " exactMetadata=" + (iris26480ShortResult != null));
            mExposures.remove(iris26486ShortTs);
            selectedResults.remove(iris26486ShortTs);
            iris26480ShortFrame = null;
        }
        /* IRIS_26486_SHORT_NEVER_IN_NORMAL_FRAME_LIST */
        List<ImageFrame> iris26480ProcessingFrames = new ArrayList<>(selected);

        /* IRIS_26593_IMMUTABLE_REQUIRED_AUX_FREEZE */
        iris26486ShortSlot.freezePresentAuxiliaries(
                iris26593Plan.shortExpected, iris26593Plan.longExpected);
        final int iris26593AuxPresent = (iris26486ShortSlot.hasFrame() ? 1 : 0)
                + (iris26486ShortSlot.shadowAuxSlot.hasFrame() ? 1 : 0);
        final int iris26593TotalPresent = actualCount + iris26593AuxPresent;
        if (iris26593TotalPresent != iris26593Plan.totalTargetFrames &&
                !(iris26593AuxPresent==0 && iris26997COnPartialAllowed(iris26593Plan,actualCount))) {
            for (ImageFrame f : selected) if (f != null) f.close();
            failMotion26593CapturePlan(iris26593Plan, "TOTAL_COUNT_MISMATCH",
                    "Motion frame capture incomplete");
            return;
        }
        Log.i(TAG, "IRIS_26593_IMMUTABLE_TOTAL_BATCH"
                + " sliderTotal=" + iris26593Plan.totalTargetFrames
                + " normal=" + actualCount
                + " short=" + (iris26486ShortSlot.hasFrame() ? 1 : 0)
                + " long=" + (iris26486ShortSlot.shadowAuxSlot.hasFrame() ? 1 : 0)
                + " total=" + iris26593TotalPresent
                + " exactTotal=" + (iris26593TotalPresent==iris26593Plan.totalTargetFrames) + " postShutterNormalAdmission="
                + (iris26593Plan.normalFramesAtPress < iris26593Plan.normalTargetFrames));

        /* IRIS_26486_MOTIONBATCH_SOLE_PROCESSING_OWNER */
        /* IRIS_26935_CAPTURE_FROZEN_B_ON_ONLY: use the immutable plan's
         * shutter-time B/SR-ON/JPEG eligibility, never a local variable from
         * another method or mutable settings during the 15-RAW LKR handoff. */
        final boolean iris26935BOnJpeg =
                iris26593Plan.iris26935BOnJpegAtShutter
                && iris26593Plan.normalTargetFrames > 0;
        final Iris26935BOnProcessingRelay iris26935Relay = iris26935BOnJpeg
                ? new Iris26935BOnProcessingRelay(cameraEventsListener, mMotion26636HeicAtShutter,
                        iris26593Plan.iris26983COnOutput!=null?"C":"B") : null;
        mIris26935BOnAcquisition = false;
        final ImageSaver iris26486ImageSaver = new ImageSaver(
                iris26935Relay != null ? iris26935Relay : cameraEventsListener);
        iris26486ImageSaver.setFrameCount(iris26480ProcessingFrames.size());
        iris26486ImageSaver.setImageFormat(CaptureController.RAW_FORMAT);
        iris26486ImageSaver.implementation = ImageSaverSelector.getImageSaver(
                CaptureController.RAW_FORMAT, iris26486ImageSaver.implementation);
        iris26486ImageSaver.implementation.frameCount = iris26480ProcessingFrames.size();
        mImageSaver = iris26486ImageSaver; // UI/debug compatibility only; lambda uses local owner.

        final int motionSelectedFrameCount = iris26593TotalPresent;
        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId, "JPEG_EXIF_FRAMECOUNT",
                "selectedFrameCount=" + motionSelectedFrameCount
                        + " normalFrameCount=" + actualCount
                        + " shortFrameCount=" + (iris26486ShortSlot.hasFrame() ? 1 : 0)
                        + " longFrameCount=" + (iris26486ShortSlot.shadowAuxSlot.hasFrame() ? 1 : 0)
                        + " publication=serializedMotionBatchOwner");

        /* IRIS_26486_CAPTURE_RELEASE_DEFERRED_UNTIL_BATCH_FROZEN */
        mMotionTopUpActive = false;

        mCaptureResult = iris26593Plan.normalReferenceResult;
        mMeasuredFrameCnt = motionSelectedFrameCount;

        cameraEventsListener.onFrameCountSet(motionSelectedFrameCount);
        /* IRIS_26484_SHUTTER_ACK_ALREADY_SENT_AT_PRESS */
        cameraEventsListener.onBurstPrepared(null);
        final double frametime = exposureTimeNs > 0 ? ExposureIndex.time2sec(exposureTimeNs) : previewExpTime;
        for (int i = 0; i < motionSelectedFrameCount; i++) {
            cameraEventsListener.onFrameCaptureStarted(null);
            cameraEventsListener.onFrameCaptureCompleted(
                    new TimerFrameCountViewModel.FrameCntTime(i, motionSelectedFrameCount, frametime));
        }
        cameraEventsListener.onCaptureSequenceCompleted(null);

        long[] frameTimestamps = new long[actualCount];
        for (int i = 0; i < actualCount; i++) {
            frameTimestamps[i] = selected.get(i).timestamp;
        }
        PhotonCamera.getGyro().buildZslBurstShakiness(frameTimestamps, exposureTimeNs, BurstShakiness);
        PhotonCamera.getGyro().CompleteSequence();

        /* IRIS_26486_EXPOSURE_PAIR_PUBLICATION_DEFERRED
         * MotionBatch reconstructs per-shot ExpoPair objects from copied actual metadata.
         * The legacy static fullpairs list is populated only on the serialized process lane.
         */

        /*
         * IRIS_26360_PER_FRAME_ACTUAL_METADATA
         * Logging only. This does not alter frame selection, exposure,
         * image buffers, merge weights, or processing.
         */
        if (actualCount > 0) {
            double[] iris26360Energies = new double[actualCount];
            // C LK-R selects its actual reference later by native sharpness.
            // This capture summary describes the frozen normal group, not that later selection.
            Double iris26360RefObj = iris26593Plan.iris26983COnOutput != null
                    ? Double.valueOf(irisV13NormalEnergy) : mExposures.get(selected.get(actualCount - 1).timestamp);
            double iris26360ReferenceEnergy =
                    iris26360RefObj == null ? 0.0 : iris26360RefObj;
            double iris26360Sum = 0.0;

            for (int iris26360Index = 0;
                 iris26360Index < actualCount;
                 iris26360Index++) {
                ImageFrame iris26360Frame = selected.get(iris26360Index);
                TotalCaptureResult iris26360Result =
                        selectedResults.get(iris26360Frame.timestamp);

                Long iris26360ResultTs = iris26360Result == null
                        ? null
                        : iris26360Result.get(CaptureResult.SENSOR_TIMESTAMP);
                Long iris26360ExposureNs = iris26360Result == null
                        ? null
                        : iris26360Result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                Integer iris26360Iso = iris26360Result == null
                        ? null
                        : iris26360Result.get(CaptureResult.SENSOR_SENSITIVITY);

                Double iris26360EnergyObj =
                        mExposures.get(iris26360Frame.timestamp);
                double iris26360Energy =
                        iris26360EnergyObj == null
                                ? 0.0
                                : iris26360EnergyObj;

                iris26360Energies[iris26360Index] = iris26360Energy;
                iris26360Sum += iris26360Energy;

                long iris26360MatchDeltaNs =
                        iris26360ResultTs == null
                                ? Long.MIN_VALUE
                                : Math.abs(
                                        iris26360ResultTs
                                                - iris26360Frame.timestamp);
                double iris26360Ratio =
                        iris26360ReferenceEnergy > 0.0
                                ? iris26360Energy
                                        / iris26360ReferenceEnergy
                                : Double.NaN;
            }

            double[] iris26360Sorted =
                    java.util.Arrays.copyOf(
                            iris26360Energies,
                            iris26360Energies.length);
            java.util.Arrays.sort(iris26360Sorted);

            double iris26360Mean = iris26360Sum / actualCount;
            double iris26360Variance = 0.0;
            for (double iris26360Energy : iris26360Energies) {
                double iris26360Delta =
                        iris26360Energy - iris26360Mean;
                iris26360Variance +=
                        iris26360Delta * iris26360Delta;
            }
            iris26360Variance /= actualCount;
            double iris26360Std = Math.sqrt(iris26360Variance);
            double iris26360Cv =
                    iris26360Mean > 0.0
                            ? iris26360Std / iris26360Mean
                            : Double.NaN;
            double iris26360Median =
                    (actualCount & 1) == 1
                            ? iris26360Sorted[actualCount / 2]
                            : 0.5 * (
                                    iris26360Sorted[actualCount / 2 - 1]
                                            + iris26360Sorted[actualCount / 2]);

            com.particlesdevs.photoncamera.util.MotionTrace.state(
                    mMotionDiagnosticShotId,
                    "FRAME_META_SUMMARY",
                    "count=" + actualCount
                            + " minEnergy=" + iris26360Sorted[0]
                            + " medianEnergy=" + iris26360Median
                            + " maxEnergy="
                            + iris26360Sorted[actualCount - 1]
                            + " meanEnergy=" + iris26360Mean
                            + " stdEnergy=" + iris26360Std
                            + " coefficientOfVariation=" + iris26360Cv
                            + " referenceEnergy="
                            + iris26360ReferenceEnergy
                            + (iris26593Plan.iris26983COnOutput != null ? " referenceKind=frozenNormalGroup actualLkrReferenceLoggedAtMerge=true" : ""));
        }

        final int capturedCount = actualCount;
        List<ImageFrame> iris26985ZeroEv = selected;
        if (iris26593Plan.iris26985CBracketEvs.length != 0) {
            iris26985ZeroEv = new ArrayList<>();
            for (ImageFrame f : selected) if (f.iris26985CBracketEv == 0f) iris26985ZeroEv.add(f);
        }
        iris26720FlickerEvidenceNormals = motion26720AttachNormalRowFlickerEvidence(iris26985ZeroEv);
        final long iris26678StructuralReferenceTimestamp =
                motion26678ChooseStructuralReferenceTimestamp(iris26985ZeroEv);
        final TotalCaptureResult iris26678StructuralReferenceResult =
                selectedResults.get(iris26678StructuralReferenceTimestamp);
        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId, "IRIS_26678_ROW_FLICKER_CAPTURE",
                "active=" + (iris26720FlickerEvidenceNormals > 0)
                        + " state=" + mMotion26723FlickerBatchState
                        + " detectorCurrentActive=" + mMotion26678FlickerActive
                        + " correctedNormals=" + iris26678CorrectedNormals
                        + " evidenceNormals=" + iris26720FlickerEvidenceNormals
                        + " candidateNormals=" + mMotion26723FlickerCandidateNormals
                        + " activeMeasuredNormals=" + mMotion26723FlickerActiveMeasuredNormals
                        + " phaseTransitions=" + mMotion26723FlickerPhaseTransitions
                        + " appliedStrengthMean=" + mMotion26723FlickerAppliedStrengthMean
                        + " appliedStrengthMax=" + mMotion26723FlickerAppliedStrengthMax
                        + " retroactiveFullStrength=false"
                        + " totalNormals=" + actualCount
                        + " structuralReferenceTimestamp=" + iris26678StructuralReferenceTimestamp
                        + " exactFrameBudgetUnchanged=true"
                        + " rawRewritten=false confidenceOnly=true"
                        + " shortLongUntouched=true highlightRecoveryUntouched=true dngUntouched=true");

        com.particlesdevs.photoncamera.util.MotionTrace.state(
                mMotionDiagnosticShotId,
                /*
         * IRIS_26378_FINAL_ACTUAL_READY_SELECTION
         * Final selected frames use the same precise exposure grouping and
         * readiness-prioritized selector as top-up counting.
         */
        "BUFFER_SELECTED",
                "capturedNormalCount=" + capturedCount
                        + " capturedTotalCount=" + motionSelectedFrameCount
                        + " requestedSetting=" + PhotonCamera.getSettings().frameCount
                        + " totalTarget=" + candidateCount
                        + " normalTarget=" + mMotionTopUpTargetFrames
                        + " exactTotal="+(motionSelectedFrameCount==candidateCount)+" generation=" + mMotionUnifiedGeneration);

        if (capturedCount == 0) {
            Log.w(TAG, "ZSL ring buffer had no valid current-generation frames");
            com.particlesdevs.photoncamera.util.MotionTrace.finish(
                    mMotionDiagnosticShotId,
                    "EMPTY_BUFFER",
                    "generation=" + mMotionUnifiedGeneration + " validAtDrain=" + validAtDrain + " settled="
                            + mMotionUnifiedSettledFrames);
            SaverImplementation.IMAGE_BUFFER.clear();
            recoverMotionCaptureAfterEarlyExit(
                    "EMPTY_BUFFER",
                    "ZSL buffer not ready");
            return;
        }

        final IrisMotionSettings.DngOptions.Snapshot iris26786DngOptions =
                IrisMotionSettings.DngOptions.current();
        final int iris26997SealedBudget = iris26593Plan.iris26983COnOutput!=null ? actualCount : candidateCount;
        if(iris26593Plan.iris26983COnOutput!=null) Log.i(TAG,"IRIS_26997_C_ON_PROCESSING_BUDGET requested="+
                candidateCount+" sealed="+iris26997SealedBudget+" pairedMetadata=true");
        final MotionBatch motionBatch = new MotionBatch(
                iris26480ProcessingFrames, new ArrayList<>(BurstShakiness), mExposures, selectedResults,
                selectedResults.isEmpty() ? iris26593Plan.normalReferenceResult
                        : (iris26678StructuralReferenceResult != null
                                ? iris26678StructuralReferenceResult
                                : selectedResults.get(selected.get(selected.size() - 1).timestamp)),
                iris26593Plan.normalReferenceResult.getRequest(), CaptureController.RAW_FORMAT,
                cameraRotation, iris26997SealedBudget,
                iris26486ShortSlot, mMotion26575SuperResAtShutter, mMotion26636HeicAtShutter,
                mMotion26702LocalLaplacianAtShutter, iris26786DngOptions,
                iris26593Plan.iris26983COnOutput == null ? null : iris26593Plan.physicalCameraId);
        Log.i(TAG, "IRIS_26480_SHORT_BATCH_BOUNDARY"
                + " normalWronskiFrames=" + motionBatch.retainedCount
                + " processingFrames=" + motionBatch.processingFrameCount
                + " totalFrames=" + motionBatch.totalFrameCount
                + " shortFramePresent=" + iris26486ShortSlot.hasFrame()
                + " shadowAuxPresent=" + iris26486ShortSlot.shadowAuxSlot.hasFrame()
                + " superResFrozen=" + motionBatch.superResEnabled
                + " heicFrozen=" + motionBatch.heicOutputEnabled
                + " localLaplacianFrozen=" + motionBatch.localLaplacianToneEnabled
                + " shortNeverNormalFusion=true shadowAuxSeparateFromZslList=true shadowCommonSabreDownstream=true");
        mMotion26480ShortRequested = false;
        mMotion26480ShortRequestCompleted = false;
        mMotion26480ShortResultTimestampNs = 0L;
        mMotion26505LongRequested = false;
        clearMotion26490CaptureShortTicket(iris26486ShortTicket, "26593_batch_frozen");
        clearMotion26505LongTicket(iris26505LongTicket, "26593_batch_frozen");
        Log.i(TAG, "IRIS_26598_EXACT_TOTAL_OWNERSHIP_PROOF"
                + " sliderTotal=" + iris26593Plan.totalTargetFrames
                + " normalTarget=" + iris26593Plan.normalTargetFrames
                + " normalAtPress=" + iris26593Plan.normalFramesAtPress
                + " normalFinal=" + actualCount
                + " shortExpected=" + iris26593Plan.shortExpected
                + " shortPresent=" + iris26486ShortSlot.hasFrame()
                + " longExpected=" + iris26593Plan.longExpected
                + " longPresent=" + iris26486ShortSlot.shadowAuxSlot.hasFrame()
                + " superResFrozen=" + mMotion26575SuperResAtShutter
                + " exactPhysicalBudget=" + iris26997SealedBudget
                + " noRepeatingRawSubstitution=true");
        clearMotion26593CapturePlan(iris26593Plan, "immutable_batch_handoff");
        final long iris26486ShotId = mMotionDiagnosticShotId;
        final CameraCharacteristics iris26486Characteristics = mCameraCharacteristics;
        int iris26486Queued = mMotion26486InFlightBatches.incrementAndGet();
        Log.i(TAG, "IRIS_26486_BATCH_ENQUEUED inFlight=" + iris26486Queued
                + " max=" + MOTION_26486_MAX_INFLIGHT_BATCHES
                + " serializedGpuExecutor=true"
                + " ringRefillsDuringProcessing=true"
                + " shutterEligibleWhenInFlightZero=true");
        /* IRIS_26486_RING_REOPEN_ONLY_AFTER_IMMUTABLE_BATCH */
        mZslCapturing = false;
        burst = false;
        mState = STATE_PREVIEW;
        /* IRIS_26713_CAPTURE_RECIPE_OWNER_ENDS_AT_PHYSICAL_BATCH
         * The visible repeating request never left HAL. Only the cached capture recipe ends here;
         * processing has zero live-camera ownership. */
        if (!iris26983DispatchOwnsManualPreview()) {
            motion26713ClearRecipeAfterPhysicalBatch();
        } else {
            Log.i(TAG, "IRIS_26909_RETAIN_STABLE_B_RECIPE_AFTER_CAPTURE"
                    + " aeOffOwnerUnchanged=true previousHighlightsProtected=true"
                    + " repeatedHalReentry=false framePolicyUnchanged=true");
        }
        if(iris26935Relay!=null)iris26983StartDirectPreview(iris26935Relay.token(),iris26593Plan.iris26983COnOutput!=null?"C":"B",iris26593Plan.cameraHealthGeneration);
        try {
        processExecutor.execute(() -> {
            /* IRIS_26936_B_ON_CPU_QOS: keep CPU work submitting native
             * Vulkan tiles below the camera preview/UI priority while LKR
             * runs. This does not change T, steps, workers, tile geometry,
             * noise fits, or any serialized output pixels. It is a CPU
             * scheduling hint; it cannot itself preempt queued Vulkan work. */
            final int iris26936Tid = android.os.Process.myTid();
            int iris26936OriginalNice = 0;
            boolean iris26936PriorityChanged = false;
            if (iris26935Relay != null) {
                try {
                    iris26936OriginalNice = android.os.Process.getThreadPriority(iris26936Tid);
                    android.os.Process.setThreadPriority(iris26936Tid,
                            android.os.Process.THREAD_PRIORITY_DEFAULT + 4);
                    iris26936PriorityChanged = true;
                    Log.i(TAG, "IRIS_26936_B_ON_CPU_QOS originalNice="
                            + iris26936OriginalNice + " requestedNice=4 nativeWorkUnchanged=true");
                } catch (RuntimeException priorityError) {
                    Log.w(TAG, "IRIS_26936_B_ON_CPU_QOS_UNAVAILABLE", priorityError);
                }
            }
            try {
                mBackgroundHandler.post(this::unlockFocus);
                MotionMetrics.begin(
                        motionBatch.candidateCount,
                        motionBatch.retainedCount,
                        motionBatch.gyro
                );
                if (iris26593Plan.iris26983COnOutput != null) {
                    Iris26983COnOutput cfg=iris26593Plan.iris26983COnOutput;
                    iris26486ImageSaver.runIris26983COnRaw(iris26486Characteristics,motionBatch,
                            cfg.rawSaver,iris26997SealedBudget,cfg.tone,cfg.clipYFloor,
                            cfg.highlightCompression,cfg.watermark,cfg.aspect169,cfg.energySaving,cfg.superResDenoise);
                } else iris26486ImageSaver.runMotionRaw(iris26486Characteristics, motionBatch);
            } catch (Exception e) {
                com.particlesdevs.photoncamera.util.MotionTrace.error(
                        iris26486ShotId,
                        "CAPTURE_OR_PROCESSING",
                        e);
                Log.e(TAG, "ZSL runRaw full exception: "
                        + Log.getStackTraceString(e));
                String message = e.getClass().getSimpleName()
                        + ": " + String.valueOf(e.getLocalizedMessage());
                if (iris26935Relay != null) iris26935Relay.onProcessingError(message);
                else cameraEventsListener.onProcessingError(message);
            } finally {
                if (iris26936PriorityChanged) {
                    try {
                        android.os.Process.setThreadPriority(iris26936Tid,
                                iris26936OriginalNice);
                    } catch (RuntimeException restoreError) {
                        Log.w(TAG, "IRIS_26936_B_ON_CPU_QOS_RESTORE_UNAVAILABLE", restoreError);
                    }
                }
                if (iris26935Relay != null) {iris26983FinishDirectPreview(iris26935Relay.token());iris26935Relay.finishIfMissing();}
                com.particlesdevs.photoncamera.util.MotionTrace.finish(
                        iris26486ShotId,
                        "FINALLY",
                        "mZslCapturing=" + mZslCapturing
                                + " burst=" + burst
                                + " state=" + mState);
                // Do not mutate mZslCapturing/burst/mState here: a newer Motion
                // acquisition may already own those fields.
                int iris26486Remaining = mMotion26486InFlightBatches.decrementAndGet();
                if (iris26486Remaining < 0) {
                    mMotion26486InFlightBatches.set(0);
                    iris26486Remaining = 0;
                }
                Log.i(TAG, "IRIS_26486_BATCH_FINISHED inFlight=" + iris26486Remaining);
                if (iris26486ShortTicket != null && iris26486ShortTicket.slot.isSealed()) {
                    iris26486ShortTicket.closeStaged();
                    clearMotion26490CaptureShortTicket(iris26486ShortTicket, "batch_finished_slot_sealed");
                }
                /* No SaverImplementation.IMAGE_BUFFER ownership in Motion. */
                mBackgroundHandler.post(this::unlockFocus);
                if (iris26486Remaining == 0) {
                    try {
                        cameraEventsListener.onProcessingFinished(
                                "Motion processing ended");
                    } catch (Exception cleanupError) {
                        Log.e(TAG, "Motion shutter cleanup callback failed: "
                                + Log.getStackTraceString(cleanupError));
                    }
                    if (iris26935Relay == null) scheduleMotion26598DeferredShutterReplay("batch_finished");
                    else {
                        mMotion26598DeferredShutter.set(false);
                        Log.i(TAG, "IRIS_26935_NO_POST_LKR_DEFERRED_SHUTTER_REPLAY");
                    }
                }
            }
        });
        } catch (java.util.concurrent.RejectedExecutionException dispatchError) {
            if (iris26935Relay == null) throw dispatchError;
            mMotion26486InFlightBatches.decrementAndGet();
            iris26983FinishDirectPreview(iris26935Relay.token());
            iris26935Relay.onProcessingError("LKR processing worker rejected the batch");
            Log.e(TAG, "IRIS_26935_EXECUTOR_REJECTED_RELEASED", dispatchError);
        }
    }

    private void captureStillPicture() {
        if (mIris26972CShutterSession != null) {
            iris26679RejectShutter("IRIS_26972_C_BUSY_NO_LEGACY_REPLAY",
                    "Experiment C capture is still processing");
            return;
        }
        final CameraMode iris26555Mode = PhotonCamera.getSettings().selectedMode;
        /* IRIS_26935_NO_DEFERRED_DOUBLE_CAPTURE: never enqueue or replay another
         * Motion shutter while the immutable B/SR-ON 15-RAW JPEG is being made. */
        if (Iris26935BOnSession.isActive()) {
            Log.w(TAG, "IRIS_26935_SHUTTER_REJECT_B_ON_LKR_ACTIVE deferred=false");
            return;
        }
        if (!mIris26555RawStreamAvailable
                && (iris26555Mode == CameraMode.MOTION || iris26555Mode == CameraMode.NIGHT)) {
            Log.w(TAG, "IRIS_26555_RAW_MODE_UNAVAILABLE_INTERNAL mode=" + iris26555Mode
                    + " captureRejected=true");
            iris26679RejectShutter("RAW_MODE_UNAVAILABLE_INTERNAL",
                    "RAW capture is not supported by this camera");
            return;
        }
        if (iris26555Mode == CameraMode.MOTION
                && mZslCapturing && mIris26935BOnAcquisition) {
            Log.i(TAG, "IRIS_26935_B_ON_ACQUISITION_SHUTTER_REJECT noDeferredReplay=true");
            return;
        }
        if (iris26555Mode == CameraMode.MOTION
                && (mZslCapturing
                        || mMotion26486InFlightBatches.get() >= MOTION_26486_MAX_INFLIGHT_BATCHES)) {
            latchMotion26598DeferredShutter(mZslCapturing ? "ACQUISITION_ACTIVE_UI" : "PROCESSING_ACTIVE_UI");
            return;
        }
        if (iris26555Mode == CameraMode.MOTION && mIris26555RawStreamAvailable
                && !iris26997COnCanTopUpWithoutRing()
                && (iris26555PreviewOnlyRecoveryActive() || !iris26555MotionZslReady())) {
            Log.w(TAG, "IRIS_26555_MOTION_CAPTURE_NOT_READY_INTERNAL recoveryStage="
                    + mIris26555PreviewRecoveryStage + " captureDeferred=true");
            latchMotion26598DeferredShutter("RAW_BUFFER_PREPARING");
            scheduleMotion26598DeferredShutterReplay("capture_still_raw_not_ready");
            return;
        }
        if (iris26555StillCaptureSurfaceOrNull() == null) {
            Log.w(TAG, "IRIS_26555_STILL_TARGET_UNAVAILABLE mode=" + iris26555Mode
                    + " captureRejected=true previewAlive=true");
            iris26679RejectShutter("STILL_TARGET_UNAVAILABLE",
                    "Still capture is not supported by this camera");
            return;
        }
        if (!isZslMode() && (mCaptureSession == null || mPreviewRequestBuilder == null
                || mBackgroundHandler == null)) {
            Log.w(TAG, "IRIS_26679_NON_ZSL_CAPTURE_ENTRY_NOT_READY session="
                    + (mCaptureSession != null) + " builder=" + (mPreviewRequestBuilder != null)
                    + " handler=" + (mBackgroundHandler != null));
            mState = STATE_PREVIEW;
            iris26679RejectShutter("NON_ZSL_CAPTURE_ENTRY_NOT_READY",
                    "Camera is still preparing");
            return;
        }
        if (iris26555Mode == CameraMode.NIGHT) {
            final com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode cNight =
                    com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                        PhotonCamera.getApplicationContextStatic(), physicalID,
                        com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID());
            if ("C".equals(cNight.id)) {
                iris26972CStartIndependentCamera2(true);
                return; // no A/B Night/YUV/HEIC fallback.
            }
        }
        boolean iris26547NightRequested = false;
        boolean iris26553NightDispatchReserved = false;
        boolean iris26679CaptureUiStarted = false;
        try {
            iris26547NightRequested = PhotonCamera.getSettings().selectedMode == CameraMode.NIGHT;
            /* IRIS_26972_C_NIGHT_FIREWALL: no legacy A/B Night fallback.
             * C-only normal-exposure Night must await independent C backend. */
            if (iris26547NightRequested) {
                final com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode iris26972NightSelection =
                        com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                                PhotonCamera.getApplicationContextStatic(), physicalID,
                                com.particlesdevs.photoncamera.settings.PreferenceKeys.getCameraID());
                if (com.particlesdevs.photoncamera.processing.experimentc.Iris26972CModeGate
                        .mustRejectAtShutter(iris26972NightSelection.id)) {
                    iris26679RejectShutter("IRIS_26972_C_NIGHT_BACKEND_NOT_READY",
                            "Experiment C Night is not ready for capture");
                    return;
                }
            }
            if (iris26547NightRequested) {
                if (!reserveIrisNight26553ShutterDispatch()) {
                    iris26679RejectShutter("NIGHT_DISPATCH_BUSY", null);
                    return;
                }
                iris26553NightDispatchReserved = true;
            }
            if (null == mCameraDevice) {
                if (iris26555Mode == CameraMode.MOTION) {
                    latchMotion26598DeferredShutter("CAMERA_SESSION_REBUILD");
                    scheduleMotion26598DeferredShutterReplay("capture_still_device_not_ready");
                } else {
                    iris26679RejectShutter("CAMERA_DEVICE_UNAVAILABLE",
                            "Camera is temporarily unavailable");
                }
                return;
            }
            if (isZslMode()) {
                triggerZslCapture();
                return;
            }
            /* IRIS_26540_NIGHT_SHUTTER_SETTINGS_SNAPSHOT */
            final Settings iris26540ShutterSettings = PhotonCamera.getSettings();
            final CameraMode iris26533CaptureMode = iris26540ShutterSettings.selectedMode;
            final float iris26540ExposureCompensation = (float) iris26540ShutterSettings.exposureCompensation;
            final int iris26540RequestedFrames = iris26540ShutterSettings.frameCount;
            final int iris26540SaveRaw = iris26540ShutterSettings.rawSaver;
            final int iris26540AlignAlgorithm = iris26540ShutterSettings.alignAlgorithm;
            final boolean iris26540Aspect169 = iris26540ShutterSettings.aspect169;
            final boolean iris26540EnergySaving = iris26540ShutterSettings.energySaving;
            final boolean iris26540Binning = iris26540ShutterSettings.binning;
            final String iris26540CameraId = iris26540ShutterSettings.mCameraID;
            /* IRIS_26903_NIGHT_B_SELECT_ONLY_IN_NIGHT at one shutter, same per-lens selector as Motion. */
            final boolean iris26903NightB = iris26533CaptureMode == CameraMode.NIGHT &&
                    com.particlesdevs.photoncamera.settings.Iris26856ABSettings.read(
                            PhotonCamera.getApplicationContextStatic(), physicalID,
                            iris26540CameraId) ==
                    com.particlesdevs.photoncamera.settings.Iris26856ABSettings.Mode.AMAZE_26855;
            final com.particlesdevs.photoncamera.control.IrisZoomController.ZoomSnapshot iris26903NightZoom =
                    iris26903NightB ? com.particlesdevs.photoncamera.control.IrisZoomController.snapshot() : null;
            if (iris26903NightB && (iris26903NightZoom == null
                    || iris26903NightZoom.ownerCameraId == null
                    || !iris26903NightZoom.ownerCameraId.equals(physicalID))) {
                throw new IllegalStateException("26903 Night B requested physical lens differs from committed zoom owner");
            }
            final IrisMotionSettings.DngOptions.Snapshot iris26903NightDng =
                    iris26903NightB ? IrisMotionSettings.DngOptions.current() : null;
            final boolean iris26540SuperRes = iris26533CaptureMode == CameraMode.NIGHT
                    && PreferenceKeys.isIrisSuperResOn();
            final boolean iris26636HeicOutput = iris26533CaptureMode == CameraMode.NIGHT
                    && (iris26903NightB || !iris26540SuperRes)
                    && PreferenceKeys.isIrisHeicOutputOn()
                    && com.particlesdevs.photoncamera.processing.ultrahdr.IrisHardwareHevcEncoder.isHeicUltraHdrAvailable();
            final boolean iris26540Watermark = iris26533CaptureMode == CameraMode.NIGHT
                    && PreferenceKeys.isShowWatermarkOn();
            final IrisMotionSettings.Snapshot iris26540IrisSettings =
                    iris26533CaptureMode == CameraMode.NIGHT
                            ? (iris26903NightB ? IrisMotionSettings.currentForNight26968() :
                                    IrisMotionSettings.exactCamera2NightSnapshot()) : null;
            final IrisNightFrameSelector.Plan iris26552NightFramePlan =
                    iris26533CaptureMode == CameraMode.NIGHT
                            ? (iris26903NightB
                                ? IrisNightFrameSelector.freezeNormalOnlyB(iris26540RequestedFrames)
                                : IrisNightFrameSelector.freezePlan(iris26540RequestedFrames)) : null;
            final IrisNightExposureSelector.Plan iris26540NightPlan =
                    iris26533CaptureMode == CameraMode.NIGHT
                            ? (iris26903NightB
                                ? IrisNightExposureSelector.freezeNormalOnlyB(
                                    this, mCameraCharacteristics,
                                    iris26540ExposureCompensation,
                                    PhotonCamera.getGyro() != null && PhotonCamera.getGyro().getTripod(),
                                    PhotonCamera.getGyro() == null ? 0 : PhotonCamera.getGyro().getFilteredShakiness(),
                                    mPreviewCaptureResult)
                                : IrisNightExposureSelector.freezePlan(
                                    this, mCameraCharacteristics,
                                    iris26540ExposureCompensation,
                                    PhotonCamera.getGyro() != null && PhotonCamera.getGyro().getTripod(),
                                    PhotonCamera.getGyro() == null ? 0 : PhotonCamera.getGyro().getFilteredShakiness(),
                                    mPreviewCaptureResult, iris26552NightFramePlan.longFrames > 0))
                            : null;
            if (iris26533CaptureMode == CameraMode.NIGHT) {
                if (isZslMode()) throw new IllegalStateException("26541 Night must never enter Motion ZSL");
                Log.i(TAG, "IRIS_26552_NIGHT_FRESH_CAPTURE_CONTRACT"
                        + " zsl=false motionRing=false preShutterRaw=false shutterTriggeredFreshRaw=true"
                        + " requestedPreference=" + iris26540RequestedFrames
                        + " totalRequested=" + iris26552NightFramePlan.totalFrames
                        + " shortRequested=" + iris26552NightFramePlan.shortFrames
                        + " longRequested=" + iris26552NightFramePlan.longFrames);
            }
            // This is the CaptureRequest.Builder that we use to take a picture.
            final CaptureRequest.Builder captureBuilder;
            if(iris26533CaptureMode == CameraMode.RAWVIDEO) {
                captureBuilder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                captureBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, getSelectedFpsRange());
            } else {
                captureBuilder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            }
            float focus = mFocus;
            double frametime = iris26540NightPlan != null
                    ? ExposureIndex.time2sec(iris26540NightPlan.exposureNs)
                    : ExposureIndex.time2sec(IsoExpoSelector.GenerateExpoPair(-1, this).exposure);
            //this.mCaptureSession.stopRepeating();
            if(isDualSession) {
                if (mTargetFormat != mPreviewTargetFormat)
                    captureBuilder.addTarget(mImageReaderRaw.getSurface());
                else
                    captureBuilder.addTarget(mImageReaderPreview.getSurface());
            } else {
                captureBuilder.addTarget(mImageReaderRaw.getSurface());
                /* IRIS_26546_NIGHT_PREVIEW_SURFACE_ISOLATION
                 * Night RAW still requests must never drive the repeating preview surface.
                 * The final 3 long (+2 EV) frames previously made the viewfinder brighten
                 * and stall near 12/15 even though RAW capture itself was healthy.
                 */
                final boolean iris26546AddPreviewTarget = iris26533CaptureMode != CameraMode.NIGHT
                        && (frametime > 0.06 || iris26533CaptureMode == CameraMode.RAWVIDEO
                        || iris26533CaptureMode == CameraMode.UNLIMITED || !IsoExpoSelector.HDR);
                if (iris26546AddPreviewTarget) captureBuilder.addTarget(surface);
                else if (iris26533CaptureMode == CameraMode.NIGHT)
                    Log.i(TAG, "IRIS_26546_NIGHT_PREVIEW_SURFACE_ISOLATED stillTarget=false repeatingPreviewIndependent=true");
            }
            if (iris26533CaptureMode != CameraMode.NIGHT) Camera2ApiAutoFix.applyEnergySaving();
            else Log.i(TAG, "IRIS_26540_NIGHT_BYPASS photonApplyEnergySaving=true");
            cameraRotation = PhotonCamera.getGravity().getCameraRotation(iris27008PreviewSensorOrientation());

            //captureBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
            //setCaptureAEMode(captureBuilder);
            if (mFlashed) captureBuilder.set(FLASH_MODE, FLASH_MODE_TORCH);
            Log.d(TAG, "Focus:" + focus);
            captureBuilder.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL);
            int[] stabilizationModes = mCameraCharacteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
            if (stabilizationModes != null && stabilizationModes.length > 1) {
                Log.d(TAG, "LENS_OPTICAL_STABILIZATION_MODE");
//                captureBuilder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF);//Fix ois bugs for preview and burst
                captureBuilder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON);//Fix ois bugs for preview and burst
            }
            for (int i = 0; i < 3; i++) {
                Log.d(TAG, "Temperature:" + mPreviewTemp[i]);
            }
            Log.d(TAG, "CaptureBuilderStarted!");
            //setAutoFlash(captureBuilder);
            //int rotation = Interface.getGravity().getCameraRotation();//activity.getWindowManager().getDefaultDisplay().getRotation();
            captureBuilder.set(CaptureRequest.JPEG_ORIENTATION, PhotonCamera.getGravity().getCameraRotation(iris27008PreviewSensorOrientation()));
            VendorTagUtils.builderSessionApply(captureBuilder, true, useMaximumResolutionKey, physicalID);
            if (iris26903NightB) {
                /* IRIS_26903_NIGHT_B_CAPTURE_ZOOM: Night A request remains untouched.
                 * Apply the same current-B Camera2 hardware crop to the fresh Night
                 * still request, preserving the frozen physical lens and all N frames.
                 * The original B residual software zoom is applied once at B render. */
                float requestResidual = IrisZoomController.applyToRequest(
                        captureBuilder, mCameraCharacteristics, physicalID);
                if (!Float.isFinite(requestResidual) || requestResidual < 1.0f
                        || Math.abs(requestResidual - iris26903NightZoom.residualSoftwareZoom) > 0.15f)
                    throw new IllegalStateException("26903 Night B hardware/software zoom mismatch at shutter");
                Log.i(TAG, "IRIS_26903_NIGHT_B_FROZEN_CAPTURE_ZOOM global="
                        + iris26903NightZoom.globalZoom + " local="
                        + iris26903NightZoom.outputLocalZoom + " hardware="
                        + iris26903NightZoom.hardwareLocalZoom + " residual=" + requestResidual);
            }
            /* IRIS_26855_OPTIONAL_SENSOR_DEFECT_METADATA_REQUEST
             * Map request never changes HAL's RAW pixel correction or AE.
             * Absent/unsupported device data leaves the burst detector intact. */
            try {
                captureBuilder.set(CaptureRequest.STATISTICS_HOT_PIXEL_MAP_MODE, true);
            } catch (IllegalArgumentException ignored26855) { /* optional HAL feature */ }
            try {
                captureBuilder.set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON);
            } catch (Exception e) {
                Log.d(TAG, "Failed to set LENS_SHADING_MAP_MODE_ON:" + Log.getStackTraceString(e));
            }

            captures = new ArrayList<>();
            BurstShakiness = new ArrayList<>();
            mExposures = new HashMap<>();
            if (iris26533CaptureMode != CameraMode.NIGHT) SaverImplementation.IMAGE_BUFFER.clear();

            int frameCount = iris26533CaptureMode == CameraMode.NIGHT
                    ? iris26552NightFramePlan.totalFrames
                    : FrameNumberSelector.getFrames();
            if (iris26533CaptureMode == CameraMode.NIGHT) {
                prepareIrisNight26540CaptureState(iris26552NightFramePlan, iris26540SaveRaw,
                        iris26540SuperRes, iris26636HeicOutput, iris26540Aspect169, iris26540EnergySaving,
                        iris26540Watermark, iris26540Binning, iris26540CameraId,
                        iris26540IrisSettings, mCameraCharacteristics, cameraRotation,
                        iris26903NightB, iris26903NightZoom, iris26903NightDng,
                        iris26540AlignAlgorithm);
                releaseIrisNight26553ShutterDispatch("capture_state_active");
                iris26553NightDispatchReserved = false;
            }
            //if (frameCount == 1) frameCount++;
            cameraEventsListener.onFrameCountSet(frameCount);
            Log.d(TAG, "HDRFact1:" + paramController.isManualMode() + " HDRFact2:" + iris26540AlignAlgorithm);
            //IsoExpoSelector.HDR = (!manualParamModel.isManualMode()) && (PhotonCamera.getSettings().alignAlgorithm == 0);
            //IsoExpoSelector.HDR = (PhotonCamera.getSettings().alignAlgorithm == 1);
            if (iris26533CaptureMode != CameraMode.NIGHT) {
                Log.d(TAG, "HDR:" + IsoExpoSelector.HDR);
            } else {
                Log.i(TAG, "IRIS_26540_NIGHT_NO_PHOTON_HDR_STATE_READ=true");
            }
            Object mode = mPreviewRequestBuilder.get(CONTROL_AF_MODE);
            if(mode != null && (int) mode != CaptureRequest.CONTROL_AF_MODE_AUTO
                    || PreferenceKeys.getAfMode() == CaptureRequest.CONTROL_AF_MODE_AUTO
                    && iris26533CaptureMode != CameraMode.RAWVIDEO) {
                captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO);
                captureBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
            }
            //captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_EDOF);
            //if ((!(focus == 0.0 && Build.BRAND.equalsIgnoreCase("samsung")))) {
                MeteringRectangle rectaf = new MeteringRectangle(0, 0, 0, 0, 0);
                //captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CONTROL_AF_MODE_OFF);
                //captureBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CONTROL_AF_TRIGGER_CANCEL);
                //captureBuilder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus);
                /*if(!mTouchFocus.isTouchFocus)
                    captureBuilder.set(CaptureRequest.CONTROL_AF_REGIONS, new MeteringRectangle[]{rectaf});
                else {
                    captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO);
                    captureBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
                    //captureBuilder.set(CaptureRequest.LENS_FOCUS_DISTANCE, mFocus);
                }
                if (paramController.FOCUS != -1){
                    captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
                    captureBuilder.set(CaptureRequest.LENS_FOCUS_DISTANCE, paramController.FOCUS);
                }*/
            //}
            /*
            if(!isDualSession){
                captureBuilder.set(CaptureRequest.CONTROL_AF_TRIGGER, CONTROL_AF_TRIGGER_IDLE);
                captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
                captureBuilder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus);
            }*/



            /*mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
            if (focus != 0.0)
                mPreviewRequestBuilder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus);
            rebuildPreviewBuilder();*/

            if (iris26533CaptureMode != CameraMode.NIGHT)
                IsoExpoSelector.useTripod = PhotonCamera.getGyro().getTripod();
            if (frameCount == -1) {
                for (int i = 0; i < 1; i++) {
                    if(iris26533CaptureMode != CameraMode.RAWVIDEO) {
                        if (iris26533CaptureMode == CameraMode.NIGHT) {
                            IrisNightExposureSelector.applyPlan(captureBuilder, iris26540NightPlan);
                        } else {
                            IsoExpoSelector.setExpo(captureBuilder, i, this);
                        }
                    } else {
                        captureBuilder.set(CaptureRequest.CONTROL_AF_MODE, mPreviewAFMode);
                        captureBuilder.set(CaptureRequest.CONTROL_AE_MODE, mPreviewAEMode);
                    }
                    captures.add(captureBuilder.build());
                }
            } else {
                long[] times = new long[frameCount];
                for (int i = 0; i < frameCount; i++) {
                    if (iris26533CaptureMode == CameraMode.NIGHT) {
                        if (frameCount != iris26552NightFramePlan.totalFrames)
                            throw new IllegalStateException("26552 Night request count drift=" + frameCount
                                    + " frozen=" + iris26552NightFramePlan.totalFrames);
                        if (iris26552NightFramePlan.isShortFrame(i)) {
                            IrisNightExposureSelector.applyShortPlan(captureBuilder, iris26540NightPlan);
                            captureBuilder.setTag(IRIS_26541_NIGHT_SHORT_TAG);
                            times[i] = iris26540NightPlan.shortExposureNs;
                        } else {
                            IrisNightExposureSelector.applyLongPlan(captureBuilder, iris26540NightPlan);
                            captureBuilder.setTag(IRIS_26541_NIGHT_LONG_TAG);
                            times[i] = iris26540NightPlan.longExposureNs;
                        }
                    } else {
                        IsoExpoSelector.setExpo(captureBuilder, i, this);
                        times[i] = IsoExpoSelector.lastSelectedExposure;
                    }
                    CaptureRequest built = captureBuilder.build();
                    captures.add(built);
                    mCaptureRequest = built;
                }
                if (iris26533CaptureMode == CameraMode.NIGHT) {
                    Log.i(TAG, "IRIS_26552_NIGHT_DYNAMIC_REQUESTS"
                            + " short=" + iris26552NightFramePlan.shortFrames
                            + " long=" + iris26552NightFramePlan.longFrames
                            + " total=" + captures.size()
                            + " shortNs=" + iris26540NightPlan.shortExposureNs
                            + " longNs=" + iris26540NightPlan.longExposureNs
                            + " shortIso=" + iris26540NightPlan.shortIso
                            + " longIso=" + iris26540NightPlan.longIso
                            + " longToShortEnergy=" + iris26540NightPlan.longToShortEnergyRatio
                            + " zsl=false");
                    // Built requests retain immutable tags; clear the mutable builder afterwards.
                    captureBuilder.setTag(null);
                }
                PhotonCamera.getGyro().PrepareGyroBurst(times, BurstShakiness);
            }

            //img
            Log.d(TAG, "FrameCount:" + frameCount);
            if (iris26533CaptureMode != CameraMode.NIGHT) {
                mImageSaver = new ImageSaver(cameraEventsListener);
                mImageSaver.setFrameCount(frameCount);
            } else {
                mImageSaver = null;
            }
//            final int[] burstcount = {0, 0, frameCount};
            /*if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mImageReaderRaw.discardFreeBuffers();
            }*/
            Log.d(TAG, "CaptureStarted!");

            final long[] baseFrameNumber = {0};
            final int[] maxFrameCount = {frameCount};

            cameraEventsListener.onCaptureStillPictureStarted("CaptureStarted!");
            iris26679CaptureUiStarted = true;
            mMeasuredFrameCnt = 0;

            cameraEventsListener.onBurstPrepared(null);
            this.CaptureCallback = new CameraCaptureSession.CaptureCallback() {

                @Override
                public void onCaptureStarted(@NonNull CameraCaptureSession session,
                                             @NonNull CaptureRequest request,
                                             long timestamp,
                                             long frameNumber) {

                    if (baseFrameNumber[0] == 0) {
                        baseFrameNumber[0] = frameNumber;
                        if (maxFrameCount[0] != -1) PhotonCamera.getGyro().CaptureGyroBurst();
                        Log.v("BurstCounter", "CaptureStarted with FirstFrameNumber:" + frameNumber);
                    } else {
                        Log.v("BurstCounter", "CaptureStarted:" + frameNumber);
                    }
                    cameraEventsListener.onFrameCaptureStarted(null);
                    //if (maxFrameCount[0] != -1) PhotonCamera.getGyro().CaptureGyroBurst();
                }

                @Override
                public void onCaptureProgressed(@NonNull CameraCaptureSession session, @NonNull CaptureRequest request,
                                                @NonNull CaptureResult partialResult) {
                    int frameCount = (int) (partialResult.getFrameNumber() - baseFrameNumber[0]);
                    Log.v("BurstCounter", "CaptureProgressed! FrameCount:" + frameCount);
                    if (mCaptureResult == null) {
                        mCaptureResult = partialResult;
                    }
                }

                @Override
                public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                               @NonNull CaptureRequest request,
                                               @NonNull TotalCaptureResult result) {

                    int frameCount = (int) (result.getFrameNumber() - baseFrameNumber[0]);
                    Log.v("BurstCounter", "CaptureCompleted! FrameCount:" + frameCount);
                    Object time = result.get(CaptureResult.SENSOR_TIMESTAMP);
                    Log.d(TAG, "Timestamp:" + time);
                    if (iris26533CaptureMode == CameraMode.NIGHT) {
                        Long irisNightTs = result.get(CaptureResult.SENSOR_TIMESTAMP);
                        Log.i(TAG, "IRIS_26544_NIGHT_CAPTURE_RESULT frameNumber="
                                + result.getFrameNumber() + " timestamp=" + String.valueOf(irisNightTs));
                        if (irisNightTs == null) {
                            Log.e(TAG, "IRIS_26540_NIGHT_RESULT_MISSING_TIMESTAMP frame="
                                    + result.getFrameNumber());
                        } else {
                            TotalCaptureResult previousResult = mIrisNight26540Results.putIfAbsent(irisNightTs, result);
                            CaptureRequest previousRequest = mIrisNight26540Requests.putIfAbsent(irisNightTs, request);
                            if (previousResult != null || previousRequest != null)
                                Log.e(TAG, "IRIS_26540_NIGHT_DUPLICATE_RESULT timestamp=" + irisNightTs);
                        }
                        tryDispatchIrisNight26540();
                    }
                    if (time != null) {
                        // get exposure multiply ISO and exposure time
                        Object isoKey = result.get(CaptureResult.SENSOR_SENSITIVITY);
                        int iso = 100;
                        if (isoKey != null) {
                            iso = (int) isoKey;
                        }
                        Object timeKey = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                        double exposureTime = ExposureIndex.time2sec((long) timeKey);
                        mExposures.put((long) time, exposureTime * iso);
                    }
                    cameraEventsListener.onFrameCaptureCompleted(
                            new TimerFrameCountViewModel.FrameCntTime(frameCount, maxFrameCount[0], frametime));

                    if (onUnlimited && !unlimitedStarted) {
                        mImageSaver.processStart(mCameraCharacteristics, result, request, cameraRotation);
                        unlimitedStarted = true;
                    }
                    //if(frameCount == 0)
                        mCaptureResult = result;
                    if (maxFrameCount[0] != -1) PhotonCamera.getGyro().CaptureGyroBurst();
                }

                @Override
                public void onCaptureSequenceAborted(@NonNull CameraCaptureSession session,
                                                     int sequenceId) {
                    if (iris26533CaptureMode == CameraMode.NIGHT) {
                        burst = false;
                        try { PhotonCamera.getGyro().CompleteSequence(); } catch (Throwable ignored) {}
                        final boolean cleaned = abortIrisNight26547CaptureState(
                                "camera-sequence-aborted:" + sequenceId);
                        if (mBackgroundHandler != null) {
                            mBackgroundHandler.post(() -> {
                                if (!isDualSession) unlockFocus();
                                else createCameraPreviewSession(false);
                            });
                        }
                        Log.e(TAG, "IRIS_26547_NIGHT_SEQUENCE_ABORTED id=" + sequenceId
                                + " cleanup=" + cleaned);
                        cameraEventsListener.onProcessingError("Iris Night capture sequence aborted");
                        return;
                    }
                }

                @Override
                public void onCaptureSequenceCompleted(@NonNull CameraCaptureSession session,
                                                       int sequenceId,
                                                       long lastFrameNumber) {

                    int finalFrameCount = (int) (lastFrameNumber - baseFrameNumber[0]) + 1;
                    Log.v("BurstCounter", "CaptureSequenceCompleted! FrameCount:" + finalFrameCount);
                    Log.d("DefaultSaver", "CaptureSequenceCompleted! FrameCount:" + finalFrameCount);
                    Log.v("BurstCounter", "CaptureSequenceCompleted! LastFrameNumber:" + lastFrameNumber);
                    Log.d(TAG, "SequenceCompleted");
                    mMeasuredFrameCnt = finalFrameCount;
                    cameraEventsListener.onCaptureSequenceCompleted(null);
                    burst = false;
                    //unlockFocus();
                    //Surface texture related
                    //activity.runOnUiThread(() -> UpdateCameraCharacteristics(PhotonCamera.getSettings().mCameraID));
                    if (iris26533CaptureMode == CameraMode.NIGHT) {
                        try { PhotonCamera.getGyro().CompleteSequence(); } catch (Throwable ignored) {}
                        synchronized (mIrisNight26540Lock) {
                            // IRIS_26552_NIGHT_REQUEST_BUDGET_IMMUTABLE_AT_SEQUENCE_END
                            // Keep the shutter-frozen expected budget. The bounded-drain grace may
                            // observe a HAL drop, but IrisNightBatch still exact-validates roles.
                            mIrisNight26540SequenceComplete = true;
                        }
                        Log.processState(TAG, "NIGHT_SEQUENCE_COMPLETE_" + finalFrameCount);
                        Log.critical(TAG, "IRIS_26544_NIGHT_SEQUENCE_COMPLETE frames=" + finalFrameCount);
                        mBackgroundHandler.post(() -> {
                            if (!isDualSession) unlockFocus();
                            else createCameraPreviewSession(false);
                        });
                        Log.i(TAG, "IRIS_26540_NIGHT_SEQUENCE_COMPLETE frames=" + finalFrameCount
                                + " legacySaverWait=false");
                        tryDispatchIrisNight26540();
                        if (mBackgroundHandler != null) {
                            final long iris26554DrainGraceMs = irisNight26554SequenceDrainGraceMs();
                            Log.i(TAG, "IRIS_26554_NIGHT_SEQUENCE_DRAIN_GRACE ms="
                                    + iris26554DrainGraceMs + " exposureAware=true maxMs=5000");
                            mBackgroundHandler.postDelayed(
                                    CaptureController.this::finishIrisNight26544AfterSequenceGrace,
                                    iris26554DrainGraceMs);
                        }
                        return;
                    }
                    if (PhotonCamera.getSettings().selectedMode != CameraMode.UNLIMITED && PhotonCamera.getSettings().selectedMode != CameraMode.RAWVIDEO) {
                        //processExecutor.submit(() -> mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, new ArrayList<>(BurstShakiness), cameraRotation));
                        /*taskResults.removeIf(Future::isDone); //remove already completed results
                        Future<?> result =processExecutor.submit(() -> {
                            while (PhotonCamera.getGyro().capturingNumber < finalFrameCount){
                                try {
                                    Thread.sleep(1);
                                } catch (InterruptedException ignored) {
                                }
                            }
                            if (maxFrameCount[0] != -1) PhotonCamera.getGyro().CompleteGyroBurst();
                            mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, new ArrayList<>(BurstShakiness), cameraRotation);
                        });
                        //Future<?> result = processExecutor.submit(() -> mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, new ArrayList<>(BurstShakiness), cameraRotation));
                        taskResults.add(result);*/
                        processExecutor.execute(() -> {
                            int cnt = 0;
                            //int captureNumber = PhotonCamera.getGyro().capturingNumber;
                            while (PhotonCamera.getGyro().capturingNumber < finalFrameCount || mImageSaver.bufferSize() < finalFrameCount){
                                if(cnt > 1000) {
                                    Log.d(TAG, "GyroBurstTimeout");
                                    break;
                                }
                                try {
                                    Thread.sleep(1);
                                } catch (InterruptedException ignored) {
                                }
                                //if(captureNumber - PhotonCamera.getGyro().capturingNumber != 0)
                                //    cnt = 0;
                                //else
                                    cnt++;
                            }
                            PhotonCamera.getGyro().CompleteSequence();
                            mBackgroundHandler.post(() -> {
                                if (!isDualSession)
                                    unlockFocus();
                                else
                                    createCameraPreviewSession(false);
                            });
                            try{
                            if(mImageSaver.bufferSize() == 0){
                                return;
                            }
                            mImageSaver.updateFrameCount(mImageSaver.bufferSize());
                            if (mImageSaver.bufferSize() != 0)
                                mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, mCaptureRequest, new ArrayList<>(BurstShakiness), cameraRotation, mExposures);
                            } catch (Exception e){
                                Log.e(TAG, "runRaw:"+Log.getStackTraceString(e));
                                cameraEventsListener.onProcessingError(e.getLocalizedMessage());
                            }
                        });
                        /*mBackgroundHandler.post(() -> {
                                    while (PhotonCamera.getGyro().capturingNumber < finalFrameCount){
                                        try {
                                            Thread.sleep(1);
                                        } catch (InterruptedException ignored) {
                                        }
                                    }
                                    if (maxFrameCount[0] != -1) PhotonCamera.getGyro().CompleteGyroBurst();
                                    mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, new ArrayList<>(BurstShakiness), cameraRotation);
                                });*/
                        //mBackgroundHandler.post(() -> {mImageSaver.runRaw(mCameraCharacteristics, mCaptureResult, new ArrayList<>(BurstShakiness), cameraRotation);});
                    }
                }
            };
            //mCaptureSession.setRepeatingBurst(captures, CaptureCallback, null);
            final CameraCaptureSession iris26679SubmissionSession = mCaptureSession;
            final Handler iris26679SubmissionHandler = mBackgroundHandler;
            if (!isDualSession
                    && (iris26679SubmissionSession == null || iris26679SubmissionHandler == null)) {
                burst = false;
                mState = STATE_PREVIEW;
                try { PhotonCamera.getGyro().CompleteSequence(); } catch (Throwable ignored) {}
                Log.w(TAG, "IRIS_26679_CAPTURE_SUBMISSION_NOT_READY session="
                        + (iris26679SubmissionSession != null) + " handler="
                        + (iris26679SubmissionHandler != null));
                if (iris26679CaptureUiStarted) {
                    cameraEventsListener.onProcessingError(
                            "Camera capture session changed; please try again");
                } else {
                    iris26679RejectShutter("CAPTURE_SUBMISSION_NOT_READY",
                            "Camera is temporarily unavailable");
                }
                return;
            }
            burst = true;
            if (iris26533CaptureMode != CameraMode.NIGHT) Camera2ApiAutoFix.ApplyBurst();
            else Log.i(TAG, "IRIS_26540_NIGHT_BYPASS photonApplyBurst=true");
            if (isDualSession)
                createCameraPreviewSession(true);
            else {
                iris26679SubmissionSession.stopRepeating();
                iris26679SubmissionSession.abortCaptures();
                switch (iris26533CaptureMode) {
                    case UNLIMITED:
                        iris26679SubmissionSession.setRepeatingBurst(captures, CaptureCallback, iris26679SubmissionHandler);
                        break;
                    case RAWVIDEO:
                        iris26679SubmissionSession.setRepeatingRequest(captures.get(0), CaptureCallback, iris26679SubmissionHandler);
                        break;
                    case NIGHT:
                    case PHOTO:
                    case MOTION:
                        iris26679SubmissionSession.captureBurst(captures, CaptureCallback, iris26679SubmissionHandler);
                        break;
                }
            }
        } catch (CameraAccessException e) {
            final boolean cleaned = abortIrisNight26547CaptureState("CameraAccessException");
            burst = false;
            mState = STATE_PREVIEW;
            try { PhotonCamera.getGyro().CompleteSequence(); } catch (Throwable ignored) {}
            Log.e(TAG, "IRIS_26679_CAPTURE_SUBMISSION_CAMERA_ACCESS cleanup=" + cleaned, e);
            if (iris26679CaptureUiStarted) {
                cameraEventsListener.onProcessingError("Camera capture session changed; please try again");
            } else {
                iris26679RejectShutter("CAPTURE_SUBMISSION_CAMERA_ACCESS",
                        "Camera is temporarily unavailable");
            }
        } catch (RuntimeException e) {
            if (iris26547NightRequested) {
                final boolean cleaned = abortIrisNight26547CaptureState(
                        "RuntimeException:" + e.getClass().getSimpleName());
                if (!cleaned) {
                    CaptureController.isProcessing = false;
                    cleanupIrisNight26544SpoolCache();
                }
                if (mBackgroundHandler != null) {
                    mBackgroundHandler.post(() -> {
                        if (!isDualSession) unlockFocus();
                        else createCameraPreviewSession(false);
                    });
                }
                Log.e(TAG, "IRIS_26547_NIGHT_CAPTURE_RUNTIME_FAILURE cleanup=" + cleaned, e);
                cameraEventsListener.onProcessingError("Iris Night capture: "
                        + e.getClass().getSimpleName());
                return;
            }
            if (e instanceof IllegalStateException || e instanceof IllegalArgumentException) {
                burst = false;
                mState = STATE_PREVIEW;
                try { PhotonCamera.getGyro().CompleteSequence(); } catch (Throwable ignored) {}
                Log.e(TAG, "IRIS_26679_CAPTURE_SUBMISSION_SESSION_RACE", e);
                if (iris26679CaptureUiStarted) {
                    cameraEventsListener.onProcessingError("Camera capture session changed; please try again");
                } else {
                    iris26679RejectShutter("CAPTURE_SUBMISSION_SESSION_RACE",
                            "Camera is temporarily unavailable");
                }
                return;
            }
            throw e;
        } finally {
            if (iris26553NightDispatchReserved)
                releaseIrisNight26553ShutterDispatch("captureStillPicture_exit_before_active");
        }
    }

    public void abortCaptures() {
        try {
            mCaptureSession.abortCaptures();
        } catch (CameraAccessException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    public void reset3Aparams() {
        if (isSpektraModeActive()) {
            spektraModeController.setFlashPreference(PreferenceKeys.getAeMode());
            return;
        }
        setAEMode(mPreviewRequestBuilder, PreferenceKeys.getAeMode());
        setAFMode(mPreviewRequestBuilder, PreferenceKeys.getAfMode());
        rebuildPreviewBuilder();
    }

    public void setPreviewAEModeRebuild(int aeMode) {
        if (isSpektraModeActive()) {
            spektraModeController.setFlashPreference(aeMode);
            return;
        }
        setAEMode(mPreviewRequestBuilder, aeMode);
        rebuildPreviewBuilder();
    }

    public void applyFpsRange() {
        if (isSpektraModeActive()) return; // Spektra owns its audited 30 fps RAW preview target.
        if (mPreviewRequestBuilder == null) return;
        PhotonCamera.getSettings().fpsMode = PreferenceKeys.getFpsMode();
        if (iris26983DispatchOwnsManualPreview() && !iris26983DispatchUserManualExposure()) {
            iris26983DispatchPutBManualOnBuilder();
        } else {
            mPreviewRequestBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, getSelectedFpsRange());
        }
        rebuildPreviewBuilder();
    }

    public void resetPreviewAEMode() {
        if (isSpektraModeActive()) {
            spektraModeController.setFlashPreference(PreferenceKeys.getAeMode());
            return;
        }
        setAEMode(mPreviewRequestBuilder, PreferenceKeys.getAeMode());
    }

    /**
     * @param requestBuilder CaptureRequest.Builder
     * @param aeMode         possible values = 0, 1, 2, 3
     */
    private void setAEMode(CaptureRequest.Builder requestBuilder, int aeMode) {
        if (requestBuilder != null) {
            /* IRIS_26909: autofocus/torch resets may never silently clear B's
             * single stable manual shutter/ISO repeating owner. Explicit user
             * exposure controls remain superior and are never overwritten. */
            if (requestBuilder == mPreviewRequestBuilder && iris26975CSelectedForCapture()) {
                // C private preview policy is applied at the repeating boundary.
                // Do not execute the historical Motion/B AE-state takeovers.
                if (getParamController() == null || (getParamController().getCurrentExposureValue() == 0.0 &&
                        getParamController().getCurrentISOValue() == 0.0))
                    requestBuilder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                return;
            }
            if (requestBuilder == mPreviewRequestBuilder && iris26983DispatchOwnsManualPreview()
                    && !iris26983DispatchUserManualExposure()) {
                iris26983DispatchPutBManualOnBuilder();
                return;
            }
            /* IRIS_26711_LEGACY_3A_TAKEOVER_GUARD
             * Legacy reset/setup paths may configure AF/flash, but while the one-shot reference
             * owns live exposure they are forbidden from turning preview AE back on. */
            if (requestBuilder == mPreviewRequestBuilder
                    && isZslMode()
                    && mMotion26710ManualReferenceActive
                    && mMotion26709ReferenceSettled
                    && !mMotion26711PostCaptureHalRestorePending
                    && mMotion26710TargetExposureNs > 0L
                    && mMotion26710TargetIso > 0) {
                requestBuilder.set(CaptureRequest.CONTROL_AE_LOCK, false);
                requestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_OFF);
                requestBuilder.set(CaptureRequest.SENSOR_EXPOSURE_TIME,
                        mMotion26710TargetExposureNs);
                requestBuilder.set(CaptureRequest.SENSOR_SENSITIVITY,
                        mMotion26710TargetIso);
                Log.i(TAG, "IRIS_26711_LEGACY_3A_TAKEOVER_BLOCKED"
                        + " sameFrozenTarget=true requestedAeMode=" + aeMode);
                return;
            }
            if (mFlashSupported) {
                requestBuilder.set(CONTROL_AE_MODE, Math.max(aeMode, 1));//here AE_MODE will never be OFF(0)

                //if PreferenceKeys.getAeMode() returns zero, we set the FLASH_MODE_TORCH instead of setting AE_MODE to OFF(0)
                requestBuilder.set(CaptureRequest.FLASH_MODE,
                        aeMode == 0 ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            } else {
                requestBuilder.set(CONTROL_AE_MODE, CONTROL_AE_MODE_ON);
                requestBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
            }
        }
    }

    private void setAFMode(CaptureRequest.Builder builder, int afMode) {
        if (builder != null) {
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, builder.get(CONTROL_AF_REGIONS));
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, builder.get(CONTROL_AE_REGIONS));
            builder.set(CaptureRequest.CONTROL_AF_MODE, afMode);
        }
    }

    /**
     * Start the timer for the pre-capture sequence.
     * <p/>
     * Call this only with { #mCameraStateLock} held.
     */
    private void startTimerLocked() {
        mCaptureTimer = SystemClock.elapsedRealtime();
    }

    /**
     * Check if the timer for the pre-capture sequence has been hit.
     * <p/>
     * Call this only with { #mCameraStateLock} held.
     *
     * @return true if the timeout occurred.
     */
    private boolean hitTimeoutLocked() {
        return (SystemClock.elapsedRealtime() - mCaptureTimer) > PRECAPTURE_TIMEOUT_MS;
    }

    public void callUnlimitedEnd() {
        onUnlimited = false;
        //mImageSaver.unlimitedEnd();
        mBackgroundHandler.post(() -> mImageSaver.processEnd());
        abortCaptures();
        createCameraPreviewSession(false);
        unlimitedStarted = false;
    }

    public void callUnlimitedStart() {
        onUnlimited = true;
        takePicture();
    }

    public void VideoEnd() {
        mIsRecordingVideo = false;
        stopRecordingVideo();
    }

    public void VideoStart() {
        mIsRecordingVideo = true;
        createCameraPreviewSession(false);
    }

    private CamcorderProfile resolveVideoProfile(int cameraId, String resolution) {
        int[] qualities;
        switch (resolution) {
            case "3840x2160": qualities = new int[]{CamcorderProfile.QUALITY_2160P, CamcorderProfile.QUALITY_1080P, CamcorderProfile.QUALITY_720P}; break;
            case "1280x720":  qualities = new int[]{CamcorderProfile.QUALITY_720P,  CamcorderProfile.QUALITY_1080P, CamcorderProfile.QUALITY_2160P}; break;
            default:          qualities = new int[]{CamcorderProfile.QUALITY_1080P, CamcorderProfile.QUALITY_720P,  CamcorderProfile.QUALITY_2160P}; break;
        }
        for (int q : qualities) {
            if (CamcorderProfile.hasProfile(cameraId, q)) {
                return CamcorderProfile.get(cameraId, q);
            }
        }
        return CamcorderProfile.get(cameraId, CamcorderProfile.QUALITY_HIGH);
    }

    private void setUpMediaRecorder() {
        mMediaRecorder.reset();
        mMediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mMediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        mMediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        String cameraIdStr = PhotonCamera.getSettings().mCameraID;
        if (cameraIdStr.contains("-")) cameraIdStr = cameraIdStr.split("-")[0];
        int cameraIdInt;
        try { cameraIdInt = Integer.parseInt(cameraIdStr); } catch (NumberFormatException e) { cameraIdInt = 0; }
        CamcorderProfile profile = resolveVideoProfile(cameraIdInt, PreferenceKeys.getVideoResolution());
        mMediaRecorder.setVideoFrameRate(profile.videoFrameRate);
        mMediaRecorder.setVideoSize(profile.videoFrameWidth, profile.videoFrameHeight);
        mMediaRecorder.setVideoEncodingBitRate(profile.videoBitRate);
        mMediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        mMediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mMediaRecorder.setAudioEncodingBitRate(profile.audioBitRate);
        mMediaRecorder.setAudioSamplingRate(profile.audioSampleRate);
        mMediaRecorder.setOnInfoListener(this);
        mMediaRecorder.setOrientationHint(PhotonCamera.getGravity().getCameraRotation(iris27008PreviewSensorOrientation()));
        Date currentDate = new Date();
        DateFormat dateFormat = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        String dateText = dateFormat.format(currentDate);
        File dir = new File(Environment.getExternalStorageDirectory() + "//DCIM//Camera//");
        vid = new File(dir.getAbsolutePath(), "VID_" + dateText + ".mp4");
        try {
            vid.createNewFile();
        } catch (IOException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
        mMediaRecorder.setOutputFile(vid.getAbsolutePath());
        try {
            mMediaRecorder.prepare();
            Log.d(TAG, "video record start");

        } catch (Exception e) {
            Log.d(TAG, "video record failed");
        }
    }

    private void stopRecordingVideo() {
        mIsRecordingVideo = false;

        try {
            mMediaRecorder.stop();
        } catch (Exception stopFailure) {
            Log.d(TAG, "Failed to stop recording " + Log.getStackTraceString(stopFailure));
            Toast.makeText(activity.getApplicationContext(), "Failed to stop recording", Toast.LENGTH_SHORT).show();
            if (vid.delete()) {
                Toast.makeText(activity.getApplicationContext(), "Video file has been removed", Toast.LENGTH_SHORT).show();
            }
        }
        mMediaRecorder.reset();
        cameraEventsListener.onRequestTriggerMediaScanner(Uri.fromFile(vid));
        createCameraPreviewSession(false);
    }

    @Override
    public void onInfo(MediaRecorder mr, int what, int extra) {
        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
            Log.v(TAG, "Maximum Duration Reached, Call stopRecordingVideo()");
            stopRecordingVideo();
        }
    }

    private void mul(Rect in, double k) {
        in.bottom *= k;
        in.left *= k;
        in.right *= k;
        in.top *= k;
    }

    @TestOnly
    private static void mulForTest(Rect in, double k) {
        in.bottom *= k;
        in.left *= k;
        in.right *= k;
        in.top *= k;
    }

    @Override
    protected void finalize() throws Throwable {
        activity = null;
        cameraEventsListener = null;
        mCameraManager = null;
        mTextureView = null;
        super.finalize();
    }
    public void resumeCamera() {
        if (getAuthoritativeCameraMode() == CameraMode.SPEKTRA) {
            Log.i(TAG, "IRIS_26687_SPEKTRA_RESUME_DELEGATE camera=" + PhotonCamera.getSettings().mCameraID);
            spektraModeController.resume(PhotonCamera.getSettings().mCameraID, PreferenceKeys.getAeMode());
            return;
        }
        if(PhotonCamera.getSettings().previewFormat != 0) {
            mPreviewTargetFormat = PhotonCamera.getSettings().previewFormat;
        } else {
            mPreviewTargetFormat = ImageFormat.JPEG;
        }
        processExecutor.execute(() -> {
            final GLPreview previewView = mTextureView;
            if (previewView == null) {
                Log.e(TAG, "IRIS_26608_PREVIEW_START_ABORTED reason=no_current_fragment_view");
                return;
            }
            if (previewView.isAvailable()) {
                mIris26548ConsecutiveHealthRecoveries = 0;
                iris26548BeginCameraHealthGeneration("resume_surface_already_available");
                Log.d(TAG,"ID:"+mCameraCharacteristicsMap.get(physicalID));
                Size optimal = getPreviewOutputSize(getSafeDisplay(),
                        mCameraCharacteristicsMap.get(physicalID),
                        PhotonCamera.getSettings().selectedMode);
                openCamera(optimal.getWidth(), optimal.getHeight());
            } else {
                previewView.setSurfaceTextureListener(mSurfaceTextureListener);
                Log.i(TAG, "IRIS_26608_PREVIEW_LISTENER_ATTACHED identity="
                        + System.identityHashCode(previewView));
            }
        });
    }

    /**
     * Compares two {@code Size}s based on their areas.
     */
    static class CompareSizesByArea implements Comparator<Size> {

        @Override
        public int compare(Size lhs, Size rhs) {
            // We cast here to ensure the multiplications won't overflow
            return Long.signum((long) lhs.getWidth() * lhs.getHeight() -
                    (long) rhs.getWidth() * rhs.getHeight());
        }

    }

    public static class CameraProperties {
        private final Float minFocal = mCameraCharacteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        private final Float maxFocal = mCameraCharacteristics.get(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE);
        public Range<Float> focusRange = (!(minFocal == null || maxFocal == null || minFocal == 0.0f)) ? new Range<>(Math.min(minFocal, maxFocal), Math.max(minFocal, maxFocal)) : null;
        public Range<Integer> isoRange = new Range<>(IsoExpoSelector.getISOLOWExt(), IsoExpoSelector.getISOHIGHExt());
        public Range<Long> expRange = new Range<>(IsoExpoSelector.getEXPLOW(), IsoExpoSelector.getEXPHIGH());
        private final float evStep = mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP).floatValue();
        public Range<Float> evRange = new Range<>((mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE).getLower() * evStep),
                (mCameraCharacteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE).getUpper() * evStep));

        public CameraProperties() {
            logIt();
        }

        private void logIt() {
            String lens = PhotonCamera.getSettings().mCameraID;
            Log.d(TAG, "focusRange(" + lens + ") : " + (focusRange == null ? "Fixed [" + maxFocal + "]" : focusRange.toString()));
            Log.d(TAG, "isoRange(" + lens + ") : " + isoRange.toString());
            Log.d(TAG, "expRange(" + lens + ") : " + expRange.toString());
            Log.d(TAG, "evCompRange(" + lens + ") : " + evRange.toString());
        }

    }
}