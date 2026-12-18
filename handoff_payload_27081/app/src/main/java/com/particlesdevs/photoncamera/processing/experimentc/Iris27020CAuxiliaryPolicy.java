package com.particlesdevs.photoncamera.processing.experimentc;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Host-testable first stage of a shutter-private C OFF mixed exposure policy.
 * Not a live AE controller. No writes to CaptureRequest or preview state.
 * The caller MUST prove physical lens, reader, epoch, request, timestamp and
 * matching exposure before supplying measurement/calibration. No capture is
 * authorized by this class alone. Thresholds are Iris trial choices, not a
 * claim of ArkCam binary parity. Not yet wired into production capture.
 */
public final class Iris27020CAuxiliaryPolicy {
    private Iris27020CAuxiliaryPolicy() {}
    public enum Role { HIGHLIGHT_SHORT, SHADOW_GAIN }
    private static final double SHADOW = 1.0 / 16.0;
    private static final double DEEP = 1.0 / 64.0;
    private static final double CLIPPED = 0.98;
    private static final double CLIP_TRIGGER = 0.002;
    private static final double MIN_VARIANCE_BENEFIT = 0.10;

    public static final class Evidence {
        public final double shadowShare, deepShadowShare, clippedShare;
        public final int sampledQuads, coherentClippedQuads;
        public final boolean localHighlight;
        private final double[] shadowRanges;
        private Evidence(double shadows, double deep, double clipped, int quads, int coherent, double[] shadowRanges, boolean localHighlight) {
            this.localHighlight=localHighlight;
            this.shadowRanges=shadowRanges.clone();
            shadowShare = shadows; deepShadowShare = deep; clippedShare = clipped;
            sampledQuads = quads; coherentClippedQuads = coherent;
        }
    }

    /** New read-only RAW statistic. The existing 27019 highlight meter is untouched.
     * CFA black levels are in actual sensor phase order. Each sampled 2x2 quad
     * contributes one sample to each phase; the shadow measure uses quad mean.
     * A coherent clip requires at least two clipped sites in a quad. */
    public static Evidence measure(ByteBuffer raw, int stride, int left, int top,
                                   int right, int bottom, int white, float[] black) {
        if (raw == null || stride <= 0 || left < 0 || top < 0 || right-left < 16 ||
                bottom-top < 16 || white <= 0 || white > 65535 || black == null || black.length != 4)
            throw new IllegalArgumentException("invalid physical RAW geometry");
        for (float b : black) if (!Float.isFinite(b) || b < 0 || b >= white)
            throw new IllegalArgumentException("invalid physical black");
        ByteBuffer input = raw.duplicate().order(ByteOrder.nativeOrder());
        int base = input.position();
        long end = (long)base + (bottom-1L)*stride + 2L*right;
        if (2L*right > stride || end > input.limit()) throw new IllegalArgumentException("RAW stride/extent");
        int sx = Math.max(2, ((right-left)/96) & ~1);
        int sy = Math.max(2, ((bottom-top)/72) & ~1);
        int shadows=0, deep=0, clipped=0, quads=0, coherent=0;
        // At most one min/max pair per sampled Bayer quad; unchanged capture meter.
        double[] shadowRanges=new double[2*((right-left+sx-1)/sx)*((bottom-top+sy-1)/sy)];
        int rangeCount=0;
        // Bounded deterministic full-extent sampling with complete Bayer cells.
        for (int y=top; y+1<bottom; y+=sy) for (int x=left; x+1<right; x+=sx) {
            double sum=0, lo=1, hi=0; int hits=0;
            for (int dy=0;dy<2;dy++) for (int dx=0;dx<2;dx++) {
                int px=x+dx, py=y+dy;
                float b=black[((py&1)<<1)|(px&1)];
                int index=(int)(base+(long)py*stride+2L*px);
                double signal=Math.max(0.0,Math.min(1.0,((input.getShort(index)&65535)-b)/(white-b)));
                sum+=signal;lo=Math.min(lo,signal);hi=Math.max(hi,signal);
                if(signal>=CLIPPED) hits++;
            }
            double mean=sum*.25;
            if(mean<=SHADOW) shadows++;
            if(hi<SHADOW) {shadowRanges[rangeCount++]=lo;shadowRanges[rangeCount++]=hi;}
            if(mean<=DEEP) deep++;
            if(hits>=2) coherent++;
            clipped+=hits; quads++;
        }
        // A small coherent highlight need not occupy a prescribed fraction of the scene.
        // Search all Bayer quads only if the coarse meter cannot already justify a probe.
        // Two adjacent quads, each with >=2 clipped sites, reject isolated hot pixels.
        boolean local = coherent>=2 && clipped/(4.0*quads)>=CLIP_TRIGGER;
        if (!local) local=hasCoherentHighlight(input,base,stride,left,top,right,bottom,white,black);
        return new Evidence(shadows/(double)quads,deep/(double)quads,clipped/(4.0*quads),quads,coherent,java.util.Arrays.copyOf(shadowRanges,rangeCount),local);
    }

    private static boolean hasCoherentHighlight(ByteBuffer raw,int base,int stride,int left,int top,int right,int bottom,int white,float[] black) {
        int[] threshold=new int[4];
        for(int c=0;c<4;c++) threshold[c]=(int)Math.ceil(black[c]+CLIPPED*(white-black[c]));
        boolean[] previous=new boolean[(right-left)/2];
        for(int y=top;y+1<bottom;y+=2){
            boolean last=false;
            for(int x=left,i=0;x+1<right;x+=2,i++){
                int phase=((y&1)<<1)|(x&1), p=base+y*stride+x*2;
                int hits=((raw.getShort(p)&65535)>=threshold[phase]?1:0)
                    +((raw.getShort(p+2)&65535)>=threshold[phase^1]?1:0)
                    +((raw.getShort(p+stride)&65535)>=threshold[phase^2]?1:0)
                    +((raw.getShort(p+stride+2)&65535)>=threshold[phase^3]?1:0);
                boolean here=hits>=2;
                if(here&&(last||previous[i]))return true;
                previous[i]=here;last=here;
            }
        }
        return false;
    }

    /** Independently calibrated normalized sensor noise: Var(x)=S*x+O.
     * Must describe the actual same physical lens/gain mode and actual ISO.
     * Arrays are cloned; missing/nonfinite calibration is never fabricated. */
    public static final class Noise {
        public final int iso;
        private final double[] shot, read;
        public Noise(int iso, double[] shot, double[] read) {
            if(iso<=0 || shot==null || read==null || shot.length!=4 || read.length!=4)
                throw new IllegalArgumentException("four-phase noise required");
            this.iso=iso; this.shot=shot.clone(); this.read=read.clone();
            for(int i=0;i<4;i++) if(!Double.isFinite(this.shot[i]) || !Double.isFinite(this.read[i]) ||
                    this.shot[i]<0 || this.read[i]<0 || this.shot[i]+this.read[i]<=0)
                throw new IllegalArgumentException("invalid calibrated noise");
        }
        /** Transport native noise to NORMAL reference exposure x.
         * For k=referenceProduct/frameProduct, Var(k*y)=k*S*x+k*k*O. */
        public double variance(int phase, double x, double k) {
            if(phase<0 || phase>=4 || !Double.isFinite(x) || x<0 || !Double.isFinite(k) || k<=0)
                throw new IllegalArgumentException("invalid reference domain");
            return k*shot[phase]*x+k*k*read[phase];
        }
    }

    public static final class Request {
        public final Role role;
        public final long shutterNs;
        public final int iso;
        private Request(Role role,long ss,int iso) { this.role=role; shutterNs=ss; this.iso=iso; }
    }
    public static final class Plan {
        public final long normalShutterNs;
        public final int normalIso, normalCount;
        public final List<Request> auxiliary;
        public final boolean snapshot27062;
        private Plan(long ss,int iso,int count,List<Request> extra) {this(ss,iso,count,extra,false);}
        private Plan(long ss,int iso,int count,List<Request> extra,boolean snapshot) {
            snapshot27062=snapshot;
            normalShutterNs=ss; normalIso=iso; normalCount=count;
            auxiliary=Collections.unmodifiableList(new ArrayList<>(extra));
        }
    }

    /** Uses real NORMAL exposure, never rewrites it. Count budget is extra memory-
     * approved slots, separate from existing normal count. Disable for manual,
     * Night, DNG-only or other modes at caller; null evidence produces no extra.
     * A high-ISO candidate is admitted only when independently calibrated
     * reference-domain variance improves in ALL CFA phases at deep-shadow signal.
     * Gain is bounded by analog ISO; never blindly force ArkCam's 1600. */
    public static Plan plan(boolean eligible, boolean matchedEvidence,
                            long normalSs,int normalIso,int normalCount,
                            long minSs,int maxAnalogIso,int extraSlots,
                            Evidence scene,Noise normalNoise,List<Noise> gains) {
        if(normalSs<=0 || normalIso<=0 || normalCount<1 || normalCount>30)
            throw new IllegalArgumentException("invalid frozen NORMAL group");
        ArrayList<Request> out=new ArrayList<>();
        if(!eligible || !matchedEvidence || scene==null || minSs<=0 || extraSlots<=0)
            return new Plan(normalSs,normalIso,normalCount,out);
        int budget=Math.min(5,extraSlots);
        // Trial bounds for Iris. A clipped sample is censored, not a measurement
        // of unclipped radiance. These are finite probe ratios, not HDR estimates.
        if(scene.localHighlight) {
            // Censored highlights cannot reveal true headroom. Two finite exposure
            // probes bracket recovery without changing NORMAL exposure or gain.
            // Same ISO; bounded by physical minimum shutter and optional slot budget.
            long first=Math.max(minSs,normalSs/4), second=Math.max(minSs,normalSs/8);
            if(first<=normalSs/2 && out.size()<budget)out.add(new Request(Role.HIGHLIGHT_SHORT,first,normalIso));
            if(second<=normalSs/2 && out.size()<budget)out.add(new Request(Role.HIGHLIGHT_SHORT,second,normalIso));
        }
        if(scene.shadowShare>=.05 && normalNoise!=null && normalNoise.iso==normalIso && gains!=null) {
            int wanted=scene.shadowShare>=.30 || scene.deepShadowShare>=.15 ? 3 : scene.shadowShare>=.10?2:1;
            Noise best=null; double bestWorst=1-MIN_VARIANCE_BENEFIT;
            // Restrict qualification to genuinely deep shadows. Per-pixel
            // saturation and noise checks are still mandatory during fusion.
            double x=Math.min(DEEP/2,0.5*normalIso/(double)Math.max(normalIso,maxAnalogIso));
            for(Noise g:gains) {
                if(g==null || g.iso<=normalIso || g.iso>maxAnalogIso || g.iso/(double)normalIso>32.0) continue;
                double k=normalIso/(double)g.iso;
                if(x/k>=.80) continue;
                double worst=0;
                for(int phase=0;phase<4;phase++)
                    worst=Math.max(worst,g.variance(phase,x,k)/normalNoise.variance(phase,x,1));
                if(Double.isFinite(worst) && (worst<bestWorst || (best!=null && worst==bestWorst && g.iso<best.iso))) {
                    best=g;bestWorst=worst;
                }
            }
            if(best!=null) for(int i=0;i<wanted && out.size()<budget;i++)
                out.add(new Request(Role.SHADOW_GAIN,normalSs,best.iso));
        }
        return new Plan(normalSs,normalIso,normalCount,out);
    }

    /** A shutter-private capture probe is not a promise of a gain benefit. The
     * requested analog gain is bounded; actual Camera2 noise and shutter must
     * pass gainBeneficial() before any probe may enter Sabre. No guessed noise
     * curve is installed in the camera or used for reconstruction. */
    public static Plan planWithGainProbe(boolean eligible, boolean matchedEvidence,
            long normalSs,int normalIso,int normalCount,long minSs,int maxAnalogIso,
            int extraSlots,Evidence scene,Noise normalNoise) {
        return planWithGainProbe(eligible,matchedEvidence,normalSs,normalIso,normalCount,minSs,
                normalIso,maxAnalogIso,extraSlots,scene,normalNoise);
    }
    public static Plan planWithGainProbe(boolean eligible, boolean matchedEvidence,
            long normalSs,int normalIso,int normalCount,long minSs,int minIso,int maxAnalogIso,
            int extraSlots,Evidence scene,Noise normalNoise) {
        // Censored highlights justify bounded independent exposure probes, not a radiance estimate.
        Plan baseline=plan(eligible,matchedEvidence,normalSs,normalIso,normalCount,minSs,maxAnalogIso,
                extraSlots,scene,normalNoise,null);
        ArrayList<Request> selected=new ArrayList<>();
        if(eligible && matchedEvidence && scene!=null && scene.localHighlight && normalSs>0 && normalIso>0 && normalCount>0 && minSs>0 && extraSlots>0 && minIso>0 && minIso<=normalIso) {
            // The coherent full-resolution witness is decisive even if the coarse meter misses it.
            double[] target={4.0,16.0};
            for(double k:target) {
                if(selected.size()>=Math.min(2,extraSlots))break;
                int iso=Math.max(minIso,normalIso/2);
                long ss=Math.max(minSs,Math.round(normalSs*(normalIso/(double)iso)/k));
                ss=Math.min(ss,normalSs/2);
                if(ss<minSs)continue;
                double ratio=(normalSs/(double)ss)*(normalIso/(double)iso);
                if(ratio<2.0||ratio>17.0)continue;
                if(!selected.isEmpty() && selected.get(0).shutterNs==ss && selected.get(0).iso==iso)continue;
                selected.add(new Request(Role.HIGHLIGHT_SHORT,ss,iso));
            }
        } else selected.addAll(baseline.auxiliary);
        Plan shorts=new Plan(normalSs,normalIso,normalCount,selected);
        ArrayList<Request> out=new ArrayList<>(shorts.auxiliary);
        if(!eligible||!matchedEvidence||minSs<=0||scene==null||scene.shadowShare<.05||normalNoise==null||
                normalNoise.iso!=normalIso||maxAnalogIso<=normalIso||extraSlots<=out.size()) return shorts;
        int wanted=scene.shadowShare>=.30||scene.deepShadowShare>=.15?3:scene.shadowShare>=.10?2:1;
        // Trial design, not recovered ArkCam constants. Deeper shadow coverage
        // admits a larger gain probe; keep the base shutter duration exact.
        long multiplier=scene.deepShadowShare>=.15?16:8;
        int probe=(int)Math.min((long)maxAnalogIso,(long)normalIso*multiplier);
        if(probe<2L*normalIso)return shorts;
        for(int i=0;i<wanted&&out.size()<Math.min(5,extraSlots);i++)out.add(new Request(Role.SHADOW_GAIN,normalSs,probe));
        return new Plan(normalSs,normalIso,normalCount,out);
    }

    /** Snapshot-private LONG exposure budget. Preserve the validated 4/16 SHORT
     * probes. Use the recovered scene-adaptive LONG count and 8x exposure target,
     * with bounded analog gain, shutter and actual anti-flicker constraints.
     * A request is not fusion permission; actual RAW response owns acceptance. */
    public static Plan planSnapshot27062(long ss,int iso,int count,long minSs,long maxSs,
            int minIso,int maxAnalogIso,int slots,long flickerPeriodNs,Evidence scene,Noise normal) {
        Plan initial=planWithGainProbe(true,true,ss,iso,count,minSs,minIso,maxAnalogIso,slots,scene,normal);
        ArrayList<Request> out=new ArrayList<>();
        for(Request request:initial.auxiliary) if(request.role==Role.HIGHLIGHT_SHORT &&
                request.iso>=minIso && request.iso<=maxAnalogIso) out.add(request);
        if(scene!=null && scene.shadowRanges.length>0 && normal!=null && normal.iso==iso &&
                maxSs>=ss && minIso>0 && maxAnalogIso>=minIso &&
                Iris26980CExactExposureGroup.withinAnalogLimit(iso,maxAnalogIso) && out.size()<Math.min(5,slots)) {
            int wanted=scene.shadowShare>=.30 || scene.deepShadowShare>=.15 ? 3 : scene.shadowShare>=.10 ? 2 : 1;
            int gain=(int)Math.min((long)maxAnalogIso,8L*iso);
            long limit=Math.min(maxSs,Math.max(ss,50_000_000L));
            long time=Math.max(ss,Math.min(limit,Math.round(ss*(8.0*iso/gain))));
            if(time<=1.02*ss)time=ss;
            if(time>ss && flickerPeriodNs>0 && time>=flickerPeriodNs) {
                time=Math.max(ss,(time/flickerPeriodNs)*flickerPeriodNs);
            }
            if(physicalRoleMatches27062(ss,iso,Role.SHADOW_GAIN,time,gain))
                for(int i=0;i<wanted && out.size()<Math.min(5,slots);i++)out.add(new Request(Role.SHADOW_GAIN,time,gain));
        }
        return new Plan(ss,iso,count,out,true);
    }

    /** Actual physical per-phase noise coefficients. Require at least 10% variance
     * improvement in deep shadows, with actual source headroom. Per-tap admission
     * is still required because this test does not measure spatial motion. */
    public static boolean gainBeneficial(Noise normal,Noise gain) {
        if(normal==null||gain==null||gain.iso<=normal.iso||gain.iso>32L*normal.iso)return false;
        double k=normal.iso/(double)gain.iso;
        double x=Math.min(DEEP/2,0.5*k);
        for(int phase=0;phase<4;phase++)if(!(gain.variance(phase,x,k)<=(1-MIN_VARIANCE_BENEFIT)*normal.variance(phase,x,1)))return false;
        return true;
    }

    /** Count measured NORMAL shadow quads with a common all-phase variance benefit.
     * Variance difference is affine in reference-domain signal; checking both
     * endpoints proves the inequality throughout each measured quad's range.
     * Peak headroom is required at the actual gain. Local RAW alignment, clipping
     * and per-tap variance remain the final fusion authority. No fixed signal probe.
     */
    public static int beneficialShadowQuads(Noise normal, Noise gain, Evidence evidence) {
        if(normal==null||gain==null)return 0;
        return beneficialShadowQuads27062(normal,gain,evidence,gain.iso/(double)normal.iso);
    }
    public static int beneficialShadowQuads27062(Noise normal,Noise gain,Evidence evidence,double exposureRatio) {
        if(normal==null||gain==null||evidence==null||!Double.isFinite(exposureRatio)||exposureRatio<=1||exposureRatio>32)return 0;
        double k=1/exposureRatio;
        int count=0;
        for(int i=0;i<evidence.shadowRanges.length;i+=2) {
            double lo=evidence.shadowRanges[i],hi=evidence.shadowRanges[i+1];
            if(hi/k>=CLIPPED)continue;
            boolean ok=true;
            for(int phase=0;phase<4;phase++) {
                if(!(gain.variance(phase,lo,k)<(1-MIN_VARIANCE_BENEFIT)*normal.variance(phase,lo,1)) ||
                   !(gain.variance(phase,hi,k)<(1-MIN_VARIANCE_BENEFIT)*normal.variance(phase,hi,1))) {ok=false;break;}
            }
            if(ok)count++;
        }
        return count;
    }

    /** Validate actual physical metadata against immutable role/request. No normal
     * ticket may be re-labelled as an auxiliary. Same shutter for SHADOW_GAIN
     * is exact relative to the actual NORMAL exposure, not merely the request. */
    /** Shared actual physical exposure contract; no obsolete same-ISO SHORT rule. */
    public static boolean physicalRoleMatches27041(long normalSs, int normalIso, Role role, long actualSs, int actualIso) {
        if(role==null || normalSs<=0 || normalIso<=0 || actualSs<=0 || actualIso<=0) return false;
        if(role==Role.SHADOW_GAIN) return actualSs==normalSs && actualIso>normalIso;
        double ratio=(normalSs/(double)actualSs)*(normalIso/(double)actualIso);
        return actualIso<=normalIso && actualSs<=normalSs/2 && ratio>=2.0 && ratio<=17.0;
    }

    public static boolean physicalRoleMatches27062(long normalSs,int normalIso,Role role,long actualSs,int actualIso) {
        if(role!=Role.SHADOW_GAIN) {
            if(physicalRoleMatches27041(normalSs,normalIso,role,actualSs,actualIso))return true;
            if(role!=Role.HIGHLIGHT_SHORT||normalSs<=0||actualSs<=0||actualSs>normalSs/2||
                    !Iris26980CExactExposureGroup.isoRoundingMatches(normalIso,actualIso))return false;
            double ratio=(normalSs/(double)actualSs)*(normalIso/(double)actualIso);
            return ratio>=2.0&&ratio<=17.0;
        }
        if(normalSs<=0||normalIso<=0||actualSs<=0||actualIso<=0 ||
                (actualIso<normalIso && !Iris26980CExactExposureGroup.isoRoundingMatches(normalIso,actualIso)))return false;
        double ratio=(actualSs/(double)normalSs)*(actualIso/(double)normalIso);
        return actualSs>=normalSs*.95 && actualSs<=Math.max(normalSs,50_000_000L)*1.05 && ratio>=1.5 && ratio<=32;
    }

    public static boolean actualMatches(Plan p, Request r, long actualSs, int actualIso) {
        if(p!=null && p.snapshot27062) {
            return r!=null && p.auxiliary.contains(r) && physicalRoleMatches27062(p.normalShutterNs,p.normalIso,r.role,actualSs,actualIso)
                && Math.abs(actualSs/(double)r.shutterNs-1)<=.05
                && Math.abs(actualIso/(double)r.iso-1)<=.10;
        }
        if(p==null || r==null || !p.auxiliary.contains(r) ||
                !physicalRoleMatches27041(p.normalShutterNs,p.normalIso,r.role,actualSs,actualIso)) return false;
        return r.role==Role.SHADOW_GAIN || Math.abs(actualSs/(double)r.shutterNs-1)<=.05;
    }

    /** Mathematical CPU fixture for future GPU per-tap confidence and noise weight.
     * Input values are normalized black-free sensor codes BEFORE exposure transport.
     * Alignment confidence is supplied by independently verified alignment, not
     * inferred from exposure. A zero weight is a reject; do not count it as support.
     * No spatial filtering, no change to HDRNet. Not the deployed Sabre shader. */
    public static double auxiliaryWeight(Role role, double normalSignal, boolean normalClipped,
                                         double auxiliarySignal, double k, double alignment,
                                         Noise normal, Noise auxiliary, int phase) {
        if(role==null || normal==null || auxiliary==null || phase<0 || phase>=4 ||
                !Double.isFinite(normalSignal) || normalSignal<0 || normalSignal>1 ||
                !Double.isFinite(auxiliarySignal) || auxiliarySignal<0 || auxiliarySignal>=CLIPPED ||
                !Double.isFinite(k) || k<=0 || !Double.isFinite(alignment) || alignment<=0 || alignment>1) return 0;
        double x=k*auxiliarySignal;
        if(role==Role.HIGHLIGHT_SHORT) {
            // Preserve actual highlight headroom (>1) until a later HDR-domain
            // resolve; 27019's 16UI clamp cannot carry this value as-is.
            if(k<=1 || (!normalClipped && normalSignal<.95)) return 0;
            if(normalClipped && x<.95) return 0; // inconsistent with a clipped reference
        } else {
            if(k>=1 || normalClipped || normalSignal>SHADOW || x>SHADOW) return 0;
        }
        double variance=auxiliary.variance(phase,x,k);
        double ref=normal.variance(phase,x,1);
        if(!Double.isFinite(variance) || variance<=0 || !Double.isFinite(ref) || ref<=0) return 0;
        if(role==Role.SHADOW_GAIN && variance>=ref*(1-MIN_VARIANCE_BENEFIT)) return 0;
        double headroom=Math.min(1.0,Math.max(0.0,(CLIPPED-auxiliarySignal)/.06));
        // Relative to one ordinary NORMAL contribution; keep influence bounded.
        // A clipped NORMAL must be excluded separately in future GPU integration.
        return alignment*headroom*Math.min(4.0,ref/variance);
    }
}
