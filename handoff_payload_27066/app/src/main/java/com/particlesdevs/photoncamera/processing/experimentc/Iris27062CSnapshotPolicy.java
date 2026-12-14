package com.particlesdevs.photoncamera.processing.experimentc;

/** Iris cadence-based snapshot bounds. These are adaptation parameters, not recovered ArkCam constants. */
public final class Iris27062CSnapshotPolicy {
    private Iris27062CSnapshotPolicy() {}
    public static long freshnessNs(long cadenceNs) {
        long cadence=Math.max(0L,Math.min(250_000_000L,cadenceNs));
        return Math.min(750_000_000L,Math.max(150_000_000L,3L*cadence));
    }
    public static boolean fresh(long now,long arrival,long timestamp,boolean realtime,long limit) {
        if(now<=0||arrival<=0||timestamp<=0||limit<=0||arrival>now||now-arrival>limit)return false;
        return !realtime||(timestamp<=now&&now-timestamp<=limit);
    }
    /** Conservative Iris candidate: reject only strongly measurable severe blur.
     * This is not a recovered ArkCam NORMAL sharpness threshold. */
    public static boolean severeBlur(double score, double anchor, double gradient, double noise, int samples,
                                     double anchorGradient, double anchorNoise, int anchorSamples) {
        if(samples<1024||anchorSamples<1024||!Double.isFinite(score)||!Double.isFinite(anchor)||
            !Double.isFinite(gradient)||!Double.isFinite(noise)||!Double.isFinite(anchorGradient)||
            !Double.isFinite(anchorNoise)||noise<0||anchorNoise<0||gradient<=0||anchorGradient<=0||
            anchor<=0||anchorGradient<2*anchorNoise||gradient<2*noise)return false;
        return score<0.25*anchor;
    }
    /** Early LONG rejection only with comparable, unclipped, measured texture.
     * Exposure-normalize the squared gradient score before comparison. Inconclusive
     * evidence defers to calibrated spatial admission, never grants fusion. */
    public static boolean longBlur(double ratio,double score,double anchor,double gradient,double noise,int samples,
            double anchorGradient,double anchorNoise,int anchorSamples,double saturation,double anchorSaturation) {
        if(!Double.isFinite(ratio)||ratio<1.5||ratio>32||!Double.isFinite(saturation)||!Double.isFinite(anchorSaturation)||
            saturation<0||anchorSaturation<0||saturation>.001||anchorSaturation>.001||samples<1024||anchorSamples<1024||
            Math.abs(samples/(double)anchorSamples-1)>.05||!Double.isFinite(score)||!Double.isFinite(anchor)||anchor<=0||
            !Double.isFinite(gradient)||!Double.isFinite(noise)||!Double.isFinite(anchorGradient)||!Double.isFinite(anchorNoise)||
            noise<0||anchorNoise<0||gradient<=0||anchorGradient<=0||gradient<2*noise||anchorGradient<2*anchorNoise)return false;
        return score/(ratio*ratio)<.35*.35*anchor;
    }
    /** Determine the connected timestamp epoch containing the protected anchor.
     * Sorted inputs, strictly increasing timestamps; no donor crosses a gap. */
    public static int[] anchorEpoch(long[] ordered,int anchor,long exposureNs) {
        if(ordered==null||anchor<0||anchor>=ordered.length||ordered[anchor]<=0)throw new IllegalArgumentException("anchor");
        // 500ms minimum and an exposure-scaled allowance for low-light cadence.
        long bound=Math.max(500_000_000L,4L*Math.min(2_000_000_000L,Math.max(0L,exposureNs)));
        int lo=anchor,hi=anchor;
        while(lo>0&&ordered[lo-1]>0&&ordered[lo]>ordered[lo-1]&&ordered[lo]-ordered[lo-1]<=bound)lo--;
        while(hi+1<ordered.length&&ordered[hi+1]>ordered[hi]&&ordered[hi+1]-ordered[hi]<=bound)hi++;
        return new int[]{lo,hi+1};
    }
    /** Snapshot continuity is separate from freshness of the newest pair.
     * This is a ring-only gap; NEVER apply it to generation-owned top-up RAWs.
     * The 500 ms floor is an Iris adaptation of the observed ArkCam snapshot boundary. */
    public static long snapshotGap27066(long cadenceNs) {
        return Math.max(500_000_000L,freshnessNs(cadenceNs));
    }
    /** Late metadata may complete an existing pre-shutter lease, but cannot
     * extend the frozen snapshot past its anchor or replace a known pair. */
    public static boolean completePinnedPair27066(long timestamp,long anchor,boolean hasRaw,boolean hasResult) {
        return timestamp>0 && anchor>0 && timestamp<=anchor && hasRaw && !hasResult;
    }
    /** Generation/physical/request ownership has already been verified by the
     * shutter session. Time separation alone is not evidence of motion. */
    public static boolean ownedNormal27066(long timestamp,long anchor) {
        return timestamp>0 && anchor>0 && timestamp!=anchor;
    }
    /** The latest valid paired reference owns its contiguous capture epoch. */
    public static int contiguousSuffix(long[] ordered,long cadenceNs) {
        if(ordered==null||ordered.length==0)return 0;
        long bound=snapshotGap27066(cadenceNs);
        for(int i=ordered.length-1;i>0;i--){
            if(ordered[i]<=ordered[i-1]||ordered[i-1]<=0||ordered[i]-ordered[i-1]>bound)return i;
        }
        return 0;
    }
}
