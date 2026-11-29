package com.particlesdevs.photoncamera.processing.experimentc;

/** C-only exposure tracking. RAW observations are always from a proved current request.
 * Bias is applied by Camera2 AE, leaving the HAL's original flicker strategy in charge.
 * One absolute target per settled unprotected metering epoch. Request transitions preserve the target;
 * genuine scene, touch, lens or user-EV transitions establish a new epoch.
 * All methods are serialized by the controller's C RAW ring lock. */
public final class Iris26981CExposureTracking {
    private String lens;
    private float protectionEv;
    private boolean decided;
    private Integer userBaseComp;
    private static final float RETARGET_DEADBAND_EV = .30f;
    // Live AE only: never round a requested protection above the user-approved limit.
    private static final float LIVE_PROTECTION_MAX_EV = .35f;
    private long autoTs, firstAutoTs, probeTs, lastShutter;
    private int lastIso, stableVotes, sceneVotes;
    private int clipVotes, sceneDirection;
    private long clipTs, sceneSince;
    // C auto 27006: per-request settle, independent clip/release evidence.
    // The applied compensation remains across request changes, only evidence resets.
    private long liveSampleTs, liveBrightSince, liveReleaseSince, liveVoteTs;
    private int liveBrightVotes,liveReleaseVotes;
    private float baselineMean = Float.NaN, baselineClipped = Float.NaN, baselineHigh = Float.NaN;
    public void reset() { lens=null; userBaseComp=null; clearProtection(); }
    public void selectLens(String id) {
        if (!java.util.Objects.equals(lens,id)) { reset(); lens=id; }
    }
    public void resetRequest() {
        autoTs=firstAutoTs=probeTs=lastShutter=0L;
        lastIso=stableVotes=sceneVotes=clipVotes=sceneDirection=0;
        clipTs=sceneSince=0L;
        liveSampleTs=liveBrightSince=liveReleaseSince=liveVoteTs=0L;liveBrightVotes=liveReleaseVotes=0;
        baselineMean=baselineClipped=baselineHigh=Float.NaN;
    }
    public void clearProtection() { protectionEv=0f; decided=false; resetRequest(); }
    public void selectUserComp(int user) {
        if (userBaseComp==null || userBaseComp!=user) { clearProtection(); userBaseComp=user; }
    }
    public float protectionEv() { return protectionEv; }
    public int compensation(int user, int lo, int hi, float step) {
        int base=Math.max(lo,Math.min(hi,user));
        if (!Float.isFinite(step)||step<=0f) return base;
        int offset=Math.min((int)Math.floor(1.50f/step+0.0001f),Math.max(0,Math.round(protectionEv/step)));
        return (int)Math.max(lo,(long)base-offset);
    }
    /** Limit use of the existing exact RAW sampler. Missing samples never halt HAL AE. */
    public boolean shouldSampleLive27006(long ts) {
        if(ts<=0L || ts<=liveSampleTs || (liveSampleTs!=0L && ts-liveSampleTs<120_000_000L)) return false;
        liveSampleTs=ts;return true;
    }
    /** Continuous HAL AE with one non-cumulative protective bias per episode.
     * Limit the first bounded attack to 0.35 EV, including HAL step quantization. Residual clipping after that
     * request is not another demand. Release the entire offset only when the
     * projected unprotected highlight signal has sufficient headroom, never in
     * visible compensation steps. Lens/touch/user EV resets remain independent.
     * The HAL continues adapting shutter/ISO in both states. */
    public boolean observeLive27006(long ts,float demand,float high,float clipped,int appliedComp,
            float step,int user,int lo,int hi,boolean searching) {
        if(ts<=liveVoteTs || ts<=0L || !Float.isFinite(demand)||!Float.isFinite(high)||
                !Float.isFinite(clipped)||demand<0f||high<0f||high>1f||clipped<0f||clipped>1f||
                !Float.isFinite(step)||step<=0f||step>1.50f||lo>hi) return false;
        selectUserComp(user);
        int before=compensation(user,lo,hi,step);
        if(before!=appliedComp) return false;
        if(liveVoteTs>0L && ts-liveVoteTs>1_500_000_000L) {
            liveBrightVotes=liveReleaseVotes=0;liveBrightSince=liveReleaseSince=0L;
        }
        liveVoteTs=ts;
        final int offset=Math.max(0,user-before);
        final boolean bright=offset==0 && demand>=.08f && (clipped>=.002f || high>=.94f);
        // Project the entire return to the user's base, not only the next step.
        // Use double precision for the exponent and the existing headroom margin.
        final boolean release=offset>0 && demand<=.03f && clipped<.0005f &&
                high*Math.pow(2.0,(double)offset*step)<=.88;
        final boolean strongRelease=release && high<=.35f;
        if(bright) {
            if(liveBrightVotes==0) liveBrightSince=ts;
            liveBrightVotes=Math.min(2,liveBrightVotes+1);
        } else { liveBrightVotes=0;liveBrightSince=0L; }
        if(release) {
            if(liveReleaseVotes==0) liveReleaseSince=ts;
            liveReleaseVotes=Math.min(4,liveReleaseVotes+1);
        } else { liveReleaseVotes=0;liveReleaseSince=0L; }
        int maxOffset=Math.min(Math.max(0,user-lo),(int)Math.floor((double)LIVE_PROTECTION_MAX_EV/step));
        // A device with a coarser minimum EV step gets no protective bias.
        // Its normal HAL AE remains active; never force one oversized step.
        int next=offset;
        if(bright && liveBrightVotes>=2 && ts-liveBrightSince>=120_000_000L) {
            int attack=Math.max(1,(int)Math.ceil(demand/step));
            next=Math.min(maxOffset,attack); // absolute first correction; never add residual demand
        } else if((strongRelease && liveReleaseVotes>=2 && ts-liveReleaseSince>=120_000_000L) ||
                (liveReleaseVotes>=(searching?4:3) && ts-liveReleaseSince>=(searching?360_000_000L:240_000_000L))) {
            next=0; // direct return to user/HAL target; no partial release staircase
        }
        if(next==offset) return false;
        protectionEv=next*step;decided=true;
        liveBrightVotes=liveReleaseVotes=0;liveBrightSince=liveReleaseSince=0L;
        return compensation(user,lo,hi,step)!=before;
    }
    /** Wait for a new request's actual metering to settle, especially after touch AE.
     * Searching/precapture never qualifies. The fallback is only for absent/vendor AE states. */
    public boolean observeAuto(long ts,long ss,int iso,Integer ae,boolean touch) {
        if(ts<=autoTs||ss<=0L||iso<=0) return false;
        if(firstAutoTs==0L) firstAutoTs=ts;
        autoTs=ts;
        double ratio=lastShutter>0L && lastIso>0 ? ((double)ss*iso)/((double)lastShutter*lastIso) : 0;
        stableVotes=ratio>=.92 && ratio<=1.087 ? stableVotes+1 : 1;
        lastShutter=ss;lastIso=iso;
        long minimum=touch?350_000_000L:100_000_000L;
        boolean converged=ae!=null&&(ae==2||ae==4);
        boolean unknown=ae==null||ae==0;
        return ts-firstAutoTs>=minimum && ((converged&&stableVotes>=2)||(unknown&&stableVotes>=4&&ts-firstAutoTs>=350_000_000L));
    }
    public boolean shouldProbe(long ts) { return ts>probeTs && (probeTs==0L||ts-probeTs>=120_000_000L); }
    /** The RAW sampler's B-derived meaningful-region/94% headroom decision is
     * valid at the unprotected user/HAL base only. Residual clipping after that
     * one target has been applied is not another exposure demand. A changed
     * scene reopens the base metering epoch instead of summing demands. */
    public boolean observeProtection(float demand,float high,float clipped,float appliedEv,float step,int user,int lo,int hi) {
        if(!Float.isFinite(demand)||!Float.isFinite(high)||!Float.isFinite(clipped)||
                !Float.isFinite(appliedEv)||!Float.isFinite(step)||step<=0f) return false;
        selectUserComp(user);
        if(decided || appliedEv>.03f) return false;
        decided=true;
        int before=compensation(user,lo,hi,step);
        protectionEv=Math.max(0f,Math.min(1.50f,demand));
        int after=compensation(user,lo,hi,step);
        if(Math.abs(after-before)*step<RETARGET_DEADBAND_EV) { protectionEv=0f; return false; }
        return before!=after;
    }
    /** A locked request can clip after its original decision, even when its
     * scene statistics have already become the baseline. Two distinct RAW
     * timestamps may increase the absolute target, bounded by the original cap.
     * A request transition clears the votes; never stack unproved demand. */
    public boolean observeLockedProtection(long ts,float demand,float clipped,float appliedEv,
            float step,int user,int lo,int hi) {
        if(ts<=clipTs || ts<=0L) return false;
        final long previous=clipTs; clipTs=ts;
        if(!Float.isFinite(demand)||!Float.isFinite(clipped)||clipped<.002f||clipped>1f||demand<.08f||
                !Float.isFinite(appliedEv)||appliedEv<0f||!Float.isFinite(step)||step<=0f) {clipVotes=0;return false;}
        if(previous==0L||ts-previous>800_000_000L) clipVotes=0;
        if(++clipVotes<2) return false;
        int before=compensation(user,lo,hi,step);
        float old=protectionEv;
        protectionEv=Math.min(1.50f,Math.max(old,appliedEv)+Math.max(step,demand));
        if(before==compensation(user,lo,hi,step)) { protectionEv=old;return false; }
        clipVotes=0;decided=true;return true;
    }
    /** Preserve the original low-zoom response. At a narrow field of view,
     * scene edges traversing the ROI are not sufficient to restart AE. Require
     * persistent, same-direction body change. Clipping is handled independently. */
    public boolean observeLocked27004(long ts,float mean,float clipped,float high,float localZoom) {
        if(!Float.isFinite(localZoom)||localZoom<4f) {sceneDirection=0;sceneSince=0L;return observeLocked(ts,mean,clipped,high);}
        if(!shouldProbe(ts)) return false;
        final long previous=probeTs;probeTs=ts;
        if(previous==0L||ts-previous>800_000_000L) {sceneVotes=sceneDirection=0;sceneSince=0L;}
        if(!Float.isFinite(mean)||mean<0f||!Float.isFinite(clipped)||clipped<0f||clipped>1f||
                !Float.isFinite(high)||high<0f||high>1f) {sceneVotes=sceneDirection=0;sceneSince=0L;return false;}
        if(!Float.isFinite(baselineMean)) {baselineMean=mean;baselineClipped=clipped;baselineHigh=high;return false;}
        double ratio=(mean+.002)/(baselineMean+.002);
        int direction=ratio>=1.65?1:ratio<=1.0/1.65?-1:0;
        if(direction==0) {sceneVotes=sceneDirection=0;sceneSince=0L;return false;}
        if(sceneDirection!=direction) {sceneDirection=direction;sceneVotes=1;sceneSince=ts;return false;}
        return ++sceneVotes>=4 && ts-sceneSince>=480_000_000L;
    }
    /** A large scene change remeters immediately; modest changes need two observations.
     * Missing RAW evidence does not cause a periodic flash back to unprotected AE. */
    public boolean observeLocked(long ts,float mean,float clipped,float high) {
        if(!shouldProbe(ts)) return false;
        probeTs=ts;
        if(!Float.isFinite(mean)||mean<0f||!Float.isFinite(clipped)||clipped<0f||clipped>1f||!Float.isFinite(high)||high<0f||high>1f) {sceneVotes=sceneDirection=0;sceneSince=0L;return false;}
        if(!Float.isFinite(baselineMean)) {baselineMean=mean;baselineClipped=clipped;baselineHigh=high;return false;}
        double ratio=(mean+.002)/(baselineMean+.002);
        float clipDelta=Math.abs(clipped-baselineClipped);
        if(ratio>=2.0||ratio<=.5||clipDelta>=.03f) return true;
        boolean changed=ratio>1.45||ratio<1.0/1.45||clipDelta>.01f
                || (clipDelta>.004f && (clipped>baselineClipped*2f || baselineClipped>clipped*2f))
                || Math.abs(high-baselineHigh)>.25f;
        sceneVotes=changed?sceneVotes+1:0;
        return sceneVotes>=2;
    }
}
