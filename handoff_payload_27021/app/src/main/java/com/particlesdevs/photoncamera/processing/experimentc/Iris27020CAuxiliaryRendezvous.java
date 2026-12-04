package com.particlesdevs.photoncamera.processing.experimentc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Optional-only RAW/result ownership. NORMAL frames and live AE are not members.
 * All methods are serialized; requests are compared by identity. The caller
 * must independently prove Camera2 session, request and physical lens route.
 * An auxiliary failure cannot invalidate a NORMAL lease. */
public final class Iris27020CAuxiliaryRendezvous<R,M> implements AutoCloseable {
    public static final class Pair<R,M> {
        public final Iris27020CAuxiliaryPolicy.Request request;
        public final long timestamp, frameNumber;
        public final R raw;
        public final M metadata;
        private Pair(Iris27020CAuxiliaryPolicy.Request request,long ts,long fn,R raw,M metadata) {
            this.request=request; timestamp=ts; frameNumber=fn; this.raw=raw; this.metadata=metadata;
        }
    }
    private static final class Slot<R,M> {
        final Iris27020CAuxiliaryPolicy.Request request;
        long ts, frame=-1;
        R raw;
        M meta;
        boolean rejected;
        Slot(Iris27020CAuxiliaryPolicy.Request r) { request=r; }
    }
    private final Iris27020CAuxiliaryPolicy.Plan plan;
    private final Consumer<R> release;
    private final IdentityHashMap<Iris27020CAuxiliaryPolicy.Request,Slot<R,M>> slots=new IdentityHashMap<>();
    private final Map<Long,Slot<R,M>> timestamps=new HashMap<>();
    private final Set<Long> frameNumbers=new HashSet<>();
    private boolean sealed, closed;
    public Iris27020CAuxiliaryRendezvous(Iris27020CAuxiliaryPolicy.Plan plan,Consumer<R> release) {
        if(plan==null || release==null || plan.auxiliary.size()>5) throw new IllegalArgumentException("aux bounds");
        this.plan=plan; this.release=release;
        for(Iris27020CAuxiliaryPolicy.Request r:plan.auxiliary) {
            if(slots.put(r,new Slot<>(r))!=null) throw new IllegalArgumentException("duplicate role ticket");
        }
    }
    /** Starts are exact immutable request tickets. A timestamp belonging to a NORMAL
     * or preview request must never be passed here. False means optional rejection. */
    public synchronized boolean start(Iris27020CAuxiliaryPolicy.Request r,long timestamp,long frameNumber) {
        Slot<R,M> s=slots.get(r);
        if(closed||sealed||s==null||s.rejected||s.ts!=0||timestamp<=0||frameNumber<0||timestamps.containsKey(timestamp)||!frameNumbers.add(frameNumber)) return false;
        s.ts=timestamp; s.frame=frameNumber; timestamps.put(timestamp,s); return true;
    }
    public synchronized boolean owns(long timestamp) { return !closed && timestamps.containsKey(timestamp); }
    /** Accept metadata only after exact timestamp/request/frame identity and actual exposure.
     * calibrationAccepted is set by the physical metadata owner, not a guessed ISO curve. */
    public synchronized boolean total(Iris27020CAuxiliaryPolicy.Request r,long ts,long frame,long ss,int iso,M metadata,boolean calibrationAccepted) {
        Slot<R,M> s=slots.get(r);
        if(closed||sealed||s==null||s.rejected||s.meta!=null||s.ts!=ts||ts<=0||s.frame!=frame) return false;
        if(metadata==null||!calibrationAccepted||!Iris27020CAuxiliaryPolicy.actualMatches(plan,r,ss,iso)) { rejectSlot(s);return false; }
        s.meta=metadata;return true;
    }
    /** Only a start-proven auxiliary RAW lease is transferred here. Caller retains
     * responsibility for provisional (pre-start) ImageReader images. */
    public synchronized boolean raw(long timestamp,R raw) {
        if(raw==null) return false;
        Slot<R,M> s=timestamps.get(timestamp);
        if(closed||sealed||s==null||s.rejected||s.raw!=null) { release.accept(raw);return false; }
        s.raw=raw;return true;
    }
    public synchronized void rejectTimestamp(long timestamp) {
        Slot<R,M> s=timestamps.get(timestamp);if(!closed&&!sealed&&s!=null)rejectSlot(s);
    }
    public synchronized void reject(Iris27020CAuxiliaryPolicy.Request request) {
        Slot<R,M> s=slots.get(request);if(!closed&&!sealed&&s!=null)rejectSlot(s);
    }
    private void rejectSlot(Slot<R,M> s) { s.rejected=true;s.meta=null;if(s.raw!=null) { R r=s.raw;s.raw=null;release.accept(r); } }
    /** Capture-private audit; never modifies lease ownership or admissibility. */
    public synchronized String audit27021() {
        StringBuilder out=new StringBuilder();int index=0;
        for(Iris27020CAuxiliaryPolicy.Request r:plan.auxiliary) {
            Slot<R,M> s=slots.get(r);
            if(index>0)out.append(';');
            out.append(index++).append(':').append(r.role).append(':').append(r.shutterNs).append('@').append(r.iso)
                .append(":start=").append(s.ts>0).append(":raw=").append(s.raw!=null)
                .append(":meta=").append(s.meta!=null).append(":rejected=").append(s.rejected);
        }
        return out.toString();
    }
    public synchronized boolean allResolved() {
        if(closed||sealed)return true;
        for(Slot<R,M> s:slots.values())if(!s.rejected&&(s.raw==null||s.meta==null))return false;
        return true;
    }
    /** Only after final Camera2 sequence acknowledgement or optional drain deadline.
     * Drop incomplete pairs. Leases stay owned here until close(); caller borrows them
     * synchronously. Return in immutable plan order, not callback order. */
    public synchronized List<Pair<R,M>> seal() {
        if(closed||sealed)throw new IllegalStateException("aux seal twice or after close");
        sealed=true;List<Pair<R,M>> out=new ArrayList<>();
        for(Iris27020CAuxiliaryPolicy.Request r:plan.auxiliary) {
            Slot<R,M> s=slots.get(r);
            if(!s.rejected&&s.raw!=null&&s.meta!=null)out.add(new Pair<>(r,s.ts,s.frame,s.raw,s.meta));else rejectSlot(s);
        }
        return Collections.unmodifiableList(out);
    }
    @Override public synchronized void close() {
        if(closed)return;closed=true;
        RuntimeException first=null;
        for(Slot<R,M> s:slots.values())try{rejectSlot(s);}catch(RuntimeException e){if(first==null)first=e;else first.addSuppressed(e);}
        timestamps.clear();frameNumbers.clear();slots.clear();if(first!=null)throw first;
    }
}
