package com.particlesdevs.photoncamera.processing.experimentc;

/** Exactly N accepted physical pairs, with at most 3N result attempts.
 * Called only after timestamp, sequence, lens and frame-number provenance is verified. */
public final class Iris26980CExactExposureGroup {
    private final int target;
    private final boolean allowSnapshotIsoRounding;
    private int accepted, attempted, iso;
    private long shutter;
    public Iris26980CExactExposureGroup(int target) { this(target,false); }
    public Iris26980CExactExposureGroup(int target, boolean allowSnapshotIsoRounding) {
        if(target<2||target>30) throw new IllegalArgumentException("C frame count");
        this.target=target;
        this.allowSnapshotIsoRounding=allowSnapshotIsoRounding;
    }
    /** Only NORMAL auto-Photo snapshot donors may vary ISO by <=1%.
     * Shutter duration stays exact: equal EV is not equal motion blur.
     * Compare against a fixed actual physical reference, never the previous donor.
     * The integer bound is symmetric and within the existing downstream 1% limit.
     */
    public static boolean normalPairMatches(long referenceSs,int referenceIso,long ss,int gain,boolean allowRounding) {
        if(referenceSs<=0||referenceIso<=0||ss!=referenceSs||gain<=0) return false;
        return gain==referenceIso || (allowRounding && 100L*Math.abs((long)gain-referenceIso)<=Math.min(gain,referenceIso));
    }
    public static boolean isoRoundingMatches(int referenceIso,int actualIso) {
        return normalPairMatches(1L,referenceIso,1L,actualIso,true);
    }
    public static boolean withinAnalogLimit(int actualIso,int analogLimit) {
        return actualIso>0 && analogLimit>0 && (actualIso<=analogLimit || isoRoundingMatches(analogLimit,actualIso));
    }
    /** A verified shutter-time RAW may be later than the first ZSL donor. */
    public void pinSnapshotReference(long ss,int gain) {
        if(!allowSnapshotIsoRounding||attempted!=0||shutter!=0||ss<=0||gain<=0)
            throw new IllegalArgumentException("C invalid snapshot reference");
        shutter=ss;iso=gain;
    }
    public boolean admit(long ss,int gain) {
        if(ss<=0||gain<=0||accepted==target||attempted>=target*3)
            throw new IllegalArgumentException("C invalid/exhausted physical attempt");
        attempted++;
        if(shutter==0) {shutter=ss;iso=gain;}
        if(!normalPairMatches(shutter,iso,ss,gain,allowSnapshotIsoRounding)) return false;
        accepted++;return true;
    }
    public int accepted(){return accepted;}
    public int remaining(){return target-accepted;}
    public long shutter(){return shutter;}
    public int iso(){return iso;}
    public int attemptsRemaining(){return target*3-attempted;}
}
