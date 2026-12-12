package com.hinnka.mycamera.processor.experimentc.original129.processor

import kotlin.math.*

/** Matched, same-CFA flat-patch calibration. Do not fit exposure error as a pedestal.
 * An invalid fit leaves the optional group unmodified; no correction is invented. */
internal object Iris27023RawCalibration {
    data class Estimate(val offset: FloatArray, val shot: FloatArray, val read: FloatArray, val empiricalRead: BooleanArray, val exposureCorrection27030: Float = 1f)
    private data class Row(val x: Double, val y: Double, val vr: Double, val va: Double, val patch:Int = -1)
    private data class Line(val slope: Double, val intercept: Double, val seSlope: Double, val seIntercept: Double)
    private fun median(v: List<Double>): Double = v.sorted().let { (it[(it.size-1)/2]+it[it.size/2])*0.5 }
    private fun line(x: List<Double>, y: List<Double>): Line? {
        if(x.size<8 || x.size!=y.size)return null
        var w=DoubleArray(x.size){1.0}
        var s=0.0;var b=0.0
        repeat(6){
            val sw=w.sum();if(sw<=0)return null
            val mx=x.indices.sumOf{w[it]*x[it]}/sw;val my=x.indices.sumOf{w[it]*y[it]}/sw
            val xx=x.indices.sumOf{w[it]*(x[it]-mx).pow(2)}
            if(xx<=1e-20)return null
            s=x.indices.sumOf{w[it]*(x[it]-mx)*(y[it]-my)}/xx;b=my-s*mx
            val r=x.indices.map{y[it]-s*x[it]-b};val mid=median(r)
            val scale=1.4826*median(r.map{abs(it-mid)})+1e-12
            w=DoubleArray(x.size){min(1.0,2.5*scale/max(abs(r[it]),1e-12))}
        }
        val sw=w.sum();val mx=x.indices.sumOf{w[it]*x[it]}/sw
        val xx=x.indices.sumOf{w[it]*(x[it]-mx).pow(2)}
        val variance=x.indices.sumOf{w[it]*(y[it]-s*x[it]-b).pow(2)}/max(1.0,sw-2.0)
        if(xx<=1e-20)return null
        return Line(s,b,sqrt(variance/xx),sqrt(variance*(1.0/sw+mx*mx/xx)))
    }
    fun estimate(samples: FloatArray, ratio: Float, refShot: FloatArray, refRead: FloatArray,
                 auxShot: FloatArray, auxRead: FloatArray): Estimate? {
        if(!ratio.isFinite()||ratio<=0f||ratio>=1f||samples.size%16!=0)return null
        val offsets=FloatArray(4);val shots=FloatArray(4);val reads=FloatArray(4);val measuredRead=BooleanArray(4)
        for(c in 0..3){
            val rows=ArrayList<Row>()
            for(i in c*4 until samples.size step 16){
                val x=samples[i].toDouble();val y=samples[i+1].toDouble();val vr=samples[i+2].toDouble();val va=samples[i+3].toDouble()
                if(!listOf(x,y,vr,va).all{it.isFinite()} || vr<=0 || va<=0 || x<=5*sqrt(vr/64) || y<=5*sqrt(va/64) || x>=.05 || y>=.9)continue
                // Reject structured patches using both supplied models, conservatively allow moderate model error.
                if(vr>4*(refShot[c]*x+refRead[c])||va>4*(auxShot[c]*y+auxRead[c]))continue
                rows.add(Row(x,y,vr,va))
            }
            if(rows.size<96)return null
            rows.sortBy{it.x}
            val bins=rows.chunked(rows.size/12).filter{it.size>=8}
            val x=ArrayList<Double>();val delta=ArrayList<Double>();val signal=ArrayList<Double>();val variance=ArrayList<Double>()
            for(bin in bins){
                val d=bin.map{ratio*it.y-it.x};val mid=median(d);val mad=1.4826*median(d.map{abs(it-mid)})
                val good=bin.filter{abs(ratio*it.y-it.x-mid)<=3.5*max(mad,sqrt((it.vr+ratio*ratio*it.va)/64))}
                if(good.size<8 || good.size<.75*bin.size)continue
                x.add(good.map{it.x}.average());delta.add(good.map{ratio*it.y-it.x}.average())
                signal.add(good.map{it.y}.average());variance.add(good.map{it.va}.average())
            }
            if(x.size<8||x.last()-x.first()<8*sqrt(median(rows.map{it.vr})/64))return null
            val fit=line(x,delta)?:return null
            if(abs(fit.slope)>max(3*fit.seSlope,.005) || fit.seSlope>.005)return null
            val offset=fit.intercept/ratio
            // Calibration uncertainty must be smaller than single-sample shadow noise.
            if(!offset.isFinite()||fit.seIntercept/ratio>sqrt(median(rows.map{it.va}))/4)return null
            val noise=line(signal.map{it-offset},variance)?:return null
            if(noise.slope<=0 || noise.seSlope>noise.slope*.5)return null
            // In the shot-dominated regime the read intercept is not identifiable.
            // Retain the validated sensor read term, rather than accepting a noisy
            // intercept (or discarding an independently measured pedestal).
            measuredRead[c]=noise.intercept>0 && noise.seIntercept<=noise.intercept*.5
            if(!measuredRead[c] && (!auxRead[c].isFinite() || auxRead[c]<=0f))return null
            offsets[c]=offset.toFloat();shots[c]=noise.slope.toFloat()
            reads[c]=if(measuredRead[c])noise.intercept.toFloat() else auxRead[c]
        }
        return Estimate(offsets,shots,reads,measuredRead)
    }
    data class Qualified(val estimate: Estimate?, val modes: List<String>)
    private fun phaseRows(samples: FloatArray, c: Int, refShot: FloatArray, refRead: FloatArray,
                          auxShot: FloatArray, auxRead: FloatArray): List<Row> {
        val rows=ArrayList<Row>()
        for(i in c*4 until samples.size step 16){
            val x=samples[i].toDouble();val y=samples[i+1].toDouble();val vr=samples[i+2].toDouble();val va=samples[i+3].toDouble()
            if(!listOf(x,y,vr,va).all{it.isFinite()} || vr<=0 || va<=0 || x<=5*sqrt(vr/64) || y<=5*sqrt(va/64) || x>=.05 || y>=.9)continue
            if(vr>4*(refShot[c]*x+refRead[c])||va>4*(auxShot[c]*y+auxRead[c]))continue
            rows.add(Row(x,y,vr,va,i/16))
        }
        return rows.sortedBy{it.x}
    }
    /** Separate pedestal, gain-response and noise identifiability. No invented black correction.
     * A phase with weak exposure span can use its original metadata only after a positive
     * matched-flat-patch consistency test. A demonstrable mismatch remains a rejection.
     * The runtime additionally requires all four phases to agree locally in the gather mask. */
    private fun qualifyMetadata(samples: FloatArray, ratio: Float, refShot: FloatArray, refRead: FloatArray,
                auxShot: FloatArray, auxRead: FloatArray): Qualified {
        if(!ratio.isFinite()||ratio<=0f||ratio>=1f||samples.size%16!=0 ||
            listOf(refShot,refRead,auxShot,auxRead).any{it.size!=4 || it.any{v->!v.isFinite()||v<0f}} ||
            refShot.any{it<=0f}||auxShot.any{it<=0f})return Qualified(null,listOf("invalid_inputs"))
        val offsets=FloatArray(4);val shots=auxShot.copyOf();val reads=auxRead.copyOf();val measuredRead=BooleanArray(4)
        val modes=ArrayList<String>()
        for(c in 0..3){
            val rows=phaseRows(samples,c,refShot,refRead,auxShot,auxRead)
            if(rows.size<24){modes.add("phase$c:insufficient_flat_pairs(${rows.size})");continue}
            val bins=if(rows.size>=96) rows.chunked(rows.size/12).filter{it.size>=8} else emptyList()
            val x=ArrayList<Double>();val delta=ArrayList<Double>();val signal=ArrayList<Double>();val variance=ArrayList<Double>()
            for(bin in bins){
                val d=bin.map{ratio*it.y-it.x};val mid=median(d);val mad=1.4826*median(d.map{abs(it-mid)})
                val good=bin.filter{abs(ratio*it.y-it.x-mid)<=3.5*max(mad,sqrt((it.vr+ratio*ratio*it.va)/64))}
                if(good.size<8||good.size<.75*bin.size)continue
                x.add(good.map{it.x}.average());delta.add(good.map{ratio*it.y-it.x}.average())
                signal.add(good.map{it.y}.average());variance.add(good.map{it.va}.average())
            }
            val fit=if(x.size>=8 && x.last()-x.first()>=8*sqrt(median(rows.map{it.vr})/64)) line(x,delta) else null
            if(fit!=null && abs(fit.slope)>max(3*fit.seSlope,.005)){
                modes.add("phase$c:exposure_response_mismatch");continue
            }
            val qualified=fit!=null && fit.seSlope<=.005 && fit.intercept.isFinite() &&
                fit.seIntercept/ratio<=sqrt(median(rows.map{it.va}))/4
            val mode=if(qualified){
                offsets[c]=(checkNotNull(fit).intercept/ratio).toFloat();"empirical_pedestal"
            }else{
                // The standard error of a 64-tap flat patch gives the physically scaled
                // residual. Reject coherent pedestal bias, even if all patches look sharp.
                val z=rows.map{(ratio*it.y-it.x)/sqrt(max((it.vr+ratio*ratio*it.va)/64,1e-20))}
                val mid=median(z);val scatter=1.4826*median(z.map{abs(it-mid)})
                // At least 24 independent grid patches; permit spatial scatter but do not
                // normalize away a systematic signed discrepancy. No offset is inferred.
                val se=max(1.0,scatter)*1.2533/sqrt(rows.size.toDouble())
                if(abs(mid)>3*se || scatter>2.5 || median(z.map{abs(it)})>2.0){
                    modes.add("phase$c:metadata_inconsistent(n=${rows.size})");continue
                }
                "verified_metadata"
            }
            // Fit noise only when separately identifiable. A missing noise slope is not
            // evidence of a bad pedestal. Keep the validated physical profile in that case.
            val noise=if(signal.size>=8)line(signal.map{it-offsets[c]},variance) else null
            if(noise!=null && noise.slope>0 && noise.seSlope<=noise.slope*.5){
                shots[c]=noise.slope.toFloat()
                if(noise.intercept>0 && noise.seIntercept<=noise.intercept*.5){
                    reads[c]=noise.intercept.toFloat();measuredRead[c]=true
                }
            }
            modes.add("phase$c:$mode(n=${rows.size},noise=${if(measuredRead[c])"measured" else "profile_read"})")
        }
        if(modes.size!=4 || modes.any{!it.contains(":empirical_pedestal")&&!it.contains(":verified_metadata")})return Qualified(null,modes)
        return Qualified(Estimate(offsets,shots,reads,measuredRead),modes)
    }
    /** Preserve the previous metadata-qualified path. For a measured gain mismatch,
     * correct only a common four-phase response with independently constrained pedestal.
     * All thresholds here are conservative Iris trial bounds, not ArkCam parity claims.
     * A phase-specific slope or weak fit is not safe to repair as exposure.
     */
    private fun qualifyIndependent27030(samples: FloatArray, ratio: Float, refShot: FloatArray, refRead: FloatArray,
                auxShot: FloatArray, auxRead: FloatArray, gridWidth27031:Int = 0): Qualified {
        val old=qualifyMetadata(samples,ratio,refShot,refRead,auxShot,auxRead)
        if(old.estimate!=null || old.modes.none{it.contains("exposure_response_mismatch")})return old
        val offsets=FloatArray(4);val shots=auxShot.copyOf();val reads=auxRead.copyOf();val measured=BooleanArray(4)
        val scales=DoubleArray(4);val errors=DoubleArray(4)
        val modes=ArrayList<String>()
        for(c in 0..3){
            val rows=phaseRows(samples,c,refShot,refRead,auxShot,auxRead)
            if(rows.size<96)return Qualified(null,old.modes+"27030:insufficient_phase$c")
            val bins=rows.chunked(rows.size/12).filter{it.size>=8}
            val x=ArrayList<Double>();val delta=ArrayList<Double>();val signal=ArrayList<Double>();val variance=ArrayList<Double>();val expected=ArrayList<Double>()
            for(bin in bins){
                val d=bin.map{ratio*it.y-it.x};val mid=median(d);val mad=1.4826*median(d.map{abs(it-mid)})
                val good=bin.filter{abs(ratio*it.y-it.x-mid)<=3.5*max(mad,sqrt((it.vr+ratio*ratio*it.va)/64))}
                if(good.size<8||good.size<.75*bin.size)continue
                x.add(good.map{it.x}.average());delta.add(good.map{ratio*it.y-it.x}.average());signal.add(good.map{it.y}.average());variance.add(good.map{it.va}.average())
                val physicalSe=sqrt(good.sumOf{(it.vr+ratio*ratio*it.va)/64})/good.size
                // Residuals in adjacent calibration patches share scene gradients,
                // demosaic-independent sensor correlation and alignment error. Estimate
                // uncertainty from spatially separated 4x4 patch blocks rather than
                // pretending every selected patch is an independent 64-tap mean.
                // Retain an explicit scatter guard; do not fit away genuine nonlinearity.
                val localSlope=if(x.size>=2){val dx=x.last()-x.first();if(dx>1e-9)(delta.last()-delta.first())/dx else 0.0}else 0.0
                val blockResiduals=if(gridWidth27031>0)good.groupBy{Pair((it.patch%gridWidth27031)/4,(it.patch/gridWidth27031)/4)}.values.map{block->median(block.map{ratio*it.y-it.x-localSlope*(it.x-x.last())})}else emptyList()
                val blockSigma=if(blockResiduals.size>=4){val midBlock=median(blockResiduals);1.4826*median(blockResiduals.map{abs(it-midBlock)})}else 0.0
                val empiricalSe=if(blockResiduals.size>=4)1.2533*blockSigma/sqrt(blockResiduals.size.toDouble())else 0.0
                val patchSigma=sqrt(median(good.map{(it.vr+ratio*ratio*it.va)/64}))
                if(blockSigma>3.0*patchSigma+0.005*x.last()){x.removeAt(x.lastIndex);delta.removeAt(delta.lastIndex);signal.removeAt(signal.lastIndex);variance.removeAt(variance.lastIndex);continue}
                expected.add(max(physicalSe,empiricalSe))
            }
            if(x.size<8||x.last()-x.first()<8*sqrt(median(rows.map{it.vr})/64))return Qualified(null,old.modes+"27030:weak_span_phase$c")
            val fit=line(x,delta)?:return Qualified(null,old.modes+"27030:fit_phase$c")
            val offset=fit.intercept/ratio
            if(!offset.isFinite()||abs(offset)>.01||fit.seSlope>.005||fit.seIntercept/ratio>sqrt(median(rows.map{it.va}))/4||1+fit.slope<=0)
                return Qualified(null,old.modes+"27030:uncertain_phase$c")
            // The robust line may not explain a non-linear or moving region; require
            // most independent signal bins to agree with predicted matched-patch noise.
            val z=x.indices.map{abs(delta[it]-fit.slope*x[it]-fit.intercept)/max(expected[it],1e-9)}
            if(median(z)>2.0||z.count{it>3.5}>z.size/4)return Qualified(null,old.modes+"27030:nonlinear_phase$c")
            // y'=(y-offset)/(1-offset) after black-level override. Transport y'
            // to reference with ratio*(1-offset)/(1+slope). This also transports
            // the noise model through calibrationForFrame's ordinary gain rules.
            scales[c]=(1-offset)/(1+fit.slope)
            errors[c]=abs(scales[c])*sqrt((fit.seSlope/(1+fit.slope)).pow(2)+(fit.seIntercept/ratio/(1-offset)).pow(2))
            if(!scales[c].isFinite()||scales[c] !in .85..1.15)return Qualified(null,old.modes+"27030:response_bound_phase$c")
            offsets[c]=offset.toFloat()
            val noise=line(signal.map{it-offset},variance)
            if(noise!=null&&noise.slope>0&&noise.seSlope<=noise.slope*.5){
                shots[c]=noise.slope.toFloat()
                if(noise.intercept>0&&noise.seIntercept<=noise.intercept*.5){reads[c]=noise.intercept.toFloat();measured[c]=true}
            }
            modes.add("phase$c:common_response_candidate(scale=${scales[c]},n=${rows.size})")
        }
        val common=median(scales.toList())
        if(scales.indices.any{abs(scales[it]/common-1)>min(.01,max(.005,3*errors[it]/common))})
            return Qualified(null,old.modes+"27030:phase_response_disagreement")
        if(ratio*common>=1.0)return Qualified(null,old.modes+"27030:role_invalid")
        return Qualified(Estimate(offsets,shots,reads,measured,common.toFloat()),modes+"27030:common_response=$common")
    }
    /** GAIN only. Leave every already-qualified independent fit unchanged. A failed
     * common response fit can be replaced only by a physically common, four-phase
     * model independently verified in both disjoint spatial block folds. */
    fun qualify(samples: FloatArray, ratio: Float, refShot: FloatArray, refRead: FloatArray,
                auxShot: FloatArray, auxRead: FloatArray, gridWidth27031:Int = 0): Qualified {
        val original=qualifyIndependent27030(samples,ratio,refShot,refRead,auxShot,auxRead,gridWidth27031)
        if(original.estimate!=null || original.modes.none{it.contains("27030:phase_response_disagreement")||it.startsWith("27030:nonlinear_phase")||it.startsWith("27030:uncertain_phase")})return original
        val fit=sharedResponse27036(samples,ratio,refShot,refRead,auxShot,auxRead,gridWidth27031)
        return if(fit==null)original.copy(modes=original.modes+"27036:shared_response_unqualified")
        else Qualified(fit,original.modes+"27036:shared_response_crossvalidated=${fit.exposureCorrection27030}")
    }
    private data class SharedPatch27036(val blockX:Int,val blockY:Int,val rows:List<Row>)
    private fun quantile27036(values:List<Double>,q:Double):Double {
        val s=values.sorted();val t=q*(s.size-1);val i=t.toInt();return s[i]+(s[min(i+1,s.lastIndex)]-s[i])*(t-i)
    }
    private fun solveShared27036(a:Array<DoubleArray>,b:DoubleArray):DoubleArray? {
        val n=b.size;val m=Array(n){i->DoubleArray(n+1){j->if(j==n)b[i]else a[i][j]}}
        for(i in 0 until n){
            val pivot=(i until n).maxByOrNull{abs(m[it][i])}?:return null
            if(abs(m[pivot][i])<1e-16||!m[pivot][i].isFinite())return null
            val tmp=m[i];m[i]=m[pivot];m[pivot]=tmp
            val d=m[i][i];for(j in i..n)m[i][j]/=d
            for(k in 0 until n)if(k!=i){val f=m[k][i];for(j in i..n)m[k][j]-=f*m[i][j]}
        }
        return DoubleArray(n){m[it][n]}.takeIf{it.all{v->v.isFinite()}}
    }
    internal fun sharedResponse27036(samples:FloatArray,ratio:Float,refShot:FloatArray,refRead:FloatArray,
        auxShot:FloatArray,auxRead:FloatArray,gridWidth:Int):Estimate? {
        if(!ratio.isFinite()||ratio<=0f||ratio>=1f||gridWidth<8||samples.size%16!=0||samples.size/16%gridWidth!=0||
            listOf(refShot,refRead,auxShot,auxRead).any{it.size!=4||it.any{v->!v.isFinite()||v<0f}}||refShot.any{it<=0f}||auxShot.any{it<=0f})return null
        val maps=Array(4){c->phaseRows(samples,c,refShot,refRead,auxShot,auxRead).associateBy{it.patch}}
        val patches=maps[0].keys.sorted().mapNotNull{i->
            val rows=maps.mapNotNull{it[i]};if(rows.size!=4)null else SharedPatch27036((i%gridWidth)/4,(i/gridWidth)/4,rows)
        }
        fun block(p:SharedPatch27036)=p.blockX to p.blockY
        fun residual(row:Row,c:Int,p:DoubleArray):Double {
            val g=ratio.toDouble()*p[0]/(1-p[c+1]);val d=g*(row.y-p[c+1])-row.x
            return d/sqrt(max((row.vr+g*g*row.va)/64,1e-20))
        }
        fun fit(group:List<SharedPatch27036>):DoubleArray? {
            val blocks=group.groupBy(::block)
            if(group.size<96||blocks.size<8)return null
            for(c in 0..3){val x=group.map{it.rows[c].x};if(quantile27036(x,.9)-quantile27036(x,.1)<8*sqrt(median(group.map{it.rows[c].vr})/64))return null}
            val blockWeights=blocks.mapValues{(_,v)->sqrt(group.size.toDouble()/blocks.size/v.size)}
            fun cost(p:DoubleArray):Double=group.sumOf{patch->val w=checkNotNull(blockWeights[block(patch)]);patch.rows.indices.sumOf{c->
                val a=abs(w*residual(patch.rows[c],c,p));if(a<=1.5).5*a*a else 1.5*(a-.75)
            }}
            var p=doubleArrayOf(1.0,0.0,0.0,0.0,0.0);var last=cost(p)
            repeat(60){
                val normal=Array(5){DoubleArray(5)};val rhs=DoubleArray(5)
                for(patch in group){val bw=checkNotNull(blockWeights[block(patch)])
                    for(c in 0..3){
                        val row=patch.rows[c];val o=p[c+1];val g=ratio.toDouble()*p[0]/(1-o)
                        val delta=g*(row.y-o)-row.x;val sig=sqrt(max((row.vr+g*g*row.va)/64,1e-20))
                        val z=bw*delta/sig;val ww=min(1.0,1.5/max(abs(z),1e-12))
                        val dg0=g/p[0];val dgo=g/(1-o)
                        // Exact derivatives, including transport of the physical noise variance.
                        val d0=bw*(dg0*(row.y-o)/sig-delta*g*dg0*row.va/(64*sig*sig*sig))
                        val dc=bw*((dgo*(row.y-o)-g)/sig-delta*g*dgo*row.va/(64*sig*sig*sig))
                        if(!z.isFinite()||!d0.isFinite()||!dc.isFinite())return null
                        val j=c+1;normal[0][0]+=ww*d0*d0;normal[0][j]+=ww*d0*dc;normal[j][0]+=ww*dc*d0;normal[j][j]+=ww*dc*dc
                        rhs[0]-=ww*d0*z;rhs[j]-=ww*dc*z
                    }
                }
                for(j in 0..4)normal[j][j]+=max(1e-10,normal[j][j]*1e-10)
                val step=solveShared27036(normal,rhs)?:return null
                var factor=1.0;var accepted=false
                for(trial in 0..17){
                    val next=DoubleArray(5){j->(p[j]+factor*step[j]).coerceIn(if(j==0).85 else -.01,if(j==0)1.15 else .01)}
                    val value=cost(next)
                    if(value.isFinite()&&value<=last){
                        val change=last-value;p=next;last=value;accepted=true
                        if(change<=1e-8*max(1.0,last))return p
                        break
                    }
                    factor*=.5
                }
                if(!accepted)return if(step.maxOf{abs(it)}<1e-7)p else null
            }
            return null
        }
        val bw=(gridWidth+3)/4;val bh=(samples.size/16/gridWidth+3)/4
        fun validate(group:List<SharedPatch27036>,p:DoubleArray):Boolean {
            if(group.size<96||p[0]*ratio>=1.0)return false
            val z=group.associateWith{patch->DoubleArray(4){c->residual(patch.rows[c],c,p)}}
            if(z.values.any{it.any{v->!v.isFinite()}}||z.values.count{it.all{v->abs(v)<=3.5}}<.75*group.size)return false
            fun blockResiduals(sub:List<SharedPatch27036>,c:Int,minCount:Int)=sub.groupBy(::block).values.filter{it.size>=minCount}.map{b->median(b.map{checkNotNull(z[it])[c]})}
            fun bias(b:List<Double>,limit:Double,checkScatter:Boolean=false):Boolean {
                if(b.size<8)return false;val mid=median(b);val scatter=1.4826*median(b.map{abs(it-mid)})
                return abs(mid)<=limit*max(1.0,scatter)*1.2533/sqrt(b.size.toDouble())&&(!checkScatter||scatter<=2.5)
            }
            for(c in 0..3){
                if(!bias(blockResiduals(group,c,3),3.0,true)||median(group.map{abs(checkNotNull(z[it])[c])})>2.0)return false
                val x=group.map{it.rows[c].x};val cuts=DoubleArray(5){quantile27036(x,it/4.0)}
                for(i in 0..3)if(!bias(blockResiduals(group.filter{it.rows[c].x in cuts[i]..cuts[i+1]},c,1),3.5))return false
                for(sub in listOf(group.filter{it.blockY<bh/2},group.filter{it.blockY>=bh/2},group.filter{it.blockX<bw/2},group.filter{it.blockX>=bw/2})){
                    val b=blockResiduals(sub,c,3);if(b.size>=8&&!bias(b,3.5))return false
                }
            }
            return true
        }
        val folds=Array(2){i->patches.filter{(it.blockX+it.blockY)%2==i}}
        val a=fit(folds[0])?:return null;val b=fit(folds[1])?:return null
        if(!validate(folds[1],a)||!validate(folds[0],b))return null
        val p=DoubleArray(5){(a[it]+b[it])*.5}
        if(!validate(patches,p))return null
        return Estimate(FloatArray(4){p[it+1].toFloat()},auxShot.copyOf(),auxRead.copyOf(),BooleanArray(4),p[0].toFloat())
    }

    /** SHORT only: use a single measured exposure ratio, never per-channel gains or
     * a fitted black offset. Require separated flat, jointly unclipped Bayer patches,
     * common response in all four phases and low spatial scatter. A failed estimate
     * leaves metadata and the existing independent local motion rejection in charge. */
    fun shortExposureCorrection27034(samples: FloatArray, ratio: Float, refShot: FloatArray,
        refRead: FloatArray, auxShot: FloatArray, auxRead: FloatArray, gridWidth: Int): Float? {
        if (!ratio.isFinite() || ratio !in 2f..17f || gridWidth < 8 || samples.size % (16*gridWidth) != 0 ||
            listOf(refShot,refRead,auxShot,auxRead).any { it.size != 4 || it.any { v -> !v.isFinite() || v < 0f } } ||
            refShot.any{it<=0f} || auxShot.any{it<=0f}) return null
        val blocks=HashMap<Pair<Int,Int>, MutableList<DoubleArray>>()
        for (p in 0 until samples.size/16) {
            val response=DoubleArray(4)
            var valid=true
            for(c in 0..3){
                val k=p*16+c*4;val x=samples[k].toDouble();val y=samples[k+1].toDouble()
                val vr=samples[k+2].toDouble();val va=samples[k+3].toDouble()
                if(!listOf(x,y,vr,va).all{it.isFinite()} || x !in .02.. .75 || y !in .003.. .75 || vr<=0.0 || va<=0.0 ||
                    x<8*sqrt(vr/64) || y<8*sqrt(va/64) ||
                    vr>4*(refShot[c]*x+refRead[c]) || va>4*(auxShot[c]*y+auxRead[c])) {valid=false;break}
                response[c]=x/(ratio*y)
            }
            if(!valid || response.any{it !in .5..2.0})continue
            val common=median(response.toList())
            if(response.any{abs(it/common-1)> .08})continue
            blocks.getOrPut(Pair((p%gridWidth)/4,(p/gridWidth)/4)){ArrayList()}.add(response)
        }
        // One vote per spatial block, regardless of how much flat area it contains.
        val supported=blocks.values.filter{it.size>=3}
        if(supported.size<8 || supported.sumOf{it.size}<48)return null
        val blockMedians=supported.map{block->DoubleArray(4){c->median(block.map{it[c]})}}
        val phase=DoubleArray(4){c->median(blockMedians.map{it[c]})}
        val common=median(phase.toList())
        if(phase.any{abs(it/common-1)>.035})return null
        val medians=blockMedians.map{median(it.toList())}
        if(medians.count{abs(it/common-1)>.08}>medians.size/8 ||
            1.4826*median(medians.map{abs(it/common-1)})>.035)return null
        val actual=ratio*common
        if(actual !in 2.0..17.0)return null
        return common.toFloat()
    }
    // An unidentifiable response is not a measured contradiction. Preserve the
    // previous qualified correction, and only reject a failed fit when many
    // independent flat blocks demonstrate coherent, incompatible photometry.
    enum class ShortState27062 { MEASURED, INSUFFICIENT, CONTRADICTORY, INVALID }
    data class ShortQualification27062(val state:ShortState27062,val correction:Float?,val blocks:Int)
    fun qualifyShort27062(samples:FloatArray,ratio:Float,refShot:FloatArray,refRead:FloatArray,
            auxShot:FloatArray,auxRead:FloatArray,gridWidth:Int):ShortQualification27062 {
        if(!ratio.isFinite()||ratio !in 2f..17f||gridWidth<8||samples.size%(16*gridWidth)!=0||
            listOf(refShot,refRead,auxShot,auxRead).any{it.size!=4||it.any{v->!v.isFinite()||v<0f}}||
            refShot.any{it<=0f}||auxShot.any{it<=0f})return ShortQualification27062(ShortState27062.INVALID,null,0)
        val existing=shortExposureCorrection27034(samples,ratio,refShot,refRead,auxShot,auxRead,gridWidth)
        if(existing!=null)return ShortQualification27062(ShortState27062.MEASURED,existing,0)
        val blocks=HashMap<Pair<Int,Int>,MutableList<DoubleArray>>()
        for(p in 0 until samples.size/16){
            val response=DoubleArray(4);var valid=true
            for(c in 0..3){
                val k=p*16+c*4;val x=samples[k].toDouble();val y=samples[k+1].toDouble();val vr=samples[k+2].toDouble();val va=samples[k+3].toDouble()
                if(!listOf(x,y,vr,va).all{it.isFinite()}||x !in .02.. .75||y !in .003.. .75||vr<=0||va<=0||
                    x<8*sqrt(vr/64)||y<8*sqrt(va/64)||vr>4*(refShot[c]*x+refRead[c])||va>4*(auxShot[c]*y+auxRead[c])){valid=false;break}
                response[c]=x/(ratio*y)
            }
            if(valid)blocks.getOrPut(Pair((p%gridWidth)/4,(p/gridWidth)/4)){ArrayList()}.add(response)
        }
        val supported=blocks.values.filter{it.size>=3}
        val count=supported.size
        if(count<8||supported.sumOf{it.size}<48)return ShortQualification27062(ShortState27062.INSUFFICIENT,null,count)
        val medians=supported.map{block->DoubleArray(4){c->median(block.map{it[c]})}}
        val phase=DoubleArray(4){c->median(medians.map{it[c]})}
        val common=median(phase.toList())
        // Use disjoint, supported block votes; a single moving tile cannot veto the frame.
        // Bounds are conservative Iris trial policy, not recovered ArkCam constants.
        val bad=medians.count{v->val mid=median(v.toList());ratio*mid !in 2.0..17.0 ||
            mid !in .5..2.0 || v.any{abs(it/mid-1)>.08}}
        val coherent=phase.indices.all{c->1.4826*median(medians.map{abs(it[c]/phase[c]-1)})<=.035}
        val contradicted=coherent&&bad*8>=count*7&&(ratio*common !in 2.0..17.0||common !in .5..2.0||phase.any{abs(it/common-1)>.08})
        return ShortQualification27062(if(contradicted)ShortState27062.CONTRADICTORY else ShortState27062.INSUFFICIENT,null,count)
    }
    /** A conservative measured read/shot floor from same-CFA flat patches of the
     * reference. Use the low variance quantile per half-stop bin; require a
     * supported fit and a positive lower confidence bound before raising a profile.
     * No size-group assumption and no extrapolation from a single dark bin. */
    fun referenceNoiseFloor(samples: FloatArray, shot: FloatArray, read: FloatArray): Estimate? {
        if(samples.size%16!=0||shot.size!=4||read.size!=4||shot.any{!it.isFinite()||it<=0f}||read.any{!it.isFinite()||it<0f})return null
        val outShot=shot.copyOf();val outRead=read.copyOf();val measured=BooleanArray(4)
        for(c in 0..3){
            val rows=ArrayList<Pair<Double,Double>>()
            for(i in c*4 until samples.size step 16){
                val x=samples[i].toDouble();val v=samples[i+2].toDouble()
                if(!x.isFinite()||!v.isFinite()||x<=0||x>=.05||v<=0||x<=5*sqrt(v/64))continue
                if(v>8*(shot[c]*x+read[c]))continue // avoid fitting visibly structured patches
                rows.add(x to v)
            }
            val bins=rows.groupBy{floor(2*ln(it.first)/ln(2.0)).toInt()}.toSortedMap().values.filter{it.size>=24}
            if(bins.size<4 || bins.sumOf{it.size}<96)continue
            val points=bins.map{bin->bin.sortedBy{it.second}[bin.size*3/10]}
            val x=points.map{it.first};val y=points.map{it.second*1.12}
            // line() requires eight independent points; do not infer coefficients when the
            // scene does not sample enough distinct brightness bins.
            val fit=line(x,y)?:continue
            if(fit.slope<=0||fit.seSlope>fit.slope*.5)continue
            val loRead=fit.intercept-3*fit.seIntercept;val loShot=fit.slope-3*fit.seSlope
            if(loRead>read[c]){outRead[c]=loRead.toFloat();measured[c]=true}
            if(loShot>shot[c])outShot[c]=loShot.toFloat()
        }
        return Estimate(FloatArray(4),outShot,outRead,measured)
    }
    /** Four output texels per patch, one for each canonical phase. No interpolated
     * noise samples. 8x8 CFA quads on a coherent, bounded flow field. */
    val patchMoments = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uReference; uniform sampler2D uAlternate; uniform sampler2D uFlow;
        uniform vec4 uFlowScaleOffset; uniform ivec2 uGridSize; uniform int uCfaPattern;
        uniform vec4 uRefBlack; uniform vec4 uAltBlack; uniform float uWhite;
        layout(location=0) out vec4 oMoments;
        vec4 canon(vec4 v){if(uCfaPattern==1)return v.yxwz;if(uCfaPattern==2)return v.zwxy;if(uCfaPattern==3)return v.wzyx;return v;}
        void main(){
            ivec2 px=ivec2(gl_FragCoord.xy);int c=px.x%4;
            vec2 uv=(vec2(px.x/4,px.y)+0.5)/vec2(uGridSize);
            ivec2 size=textureSize(uReference,0);ivec2 p=ivec2(uv*vec2(size))-4;
            vec4 flow=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
            oMoments=vec4(0);
            if(any(isnan(flow))||any(isinf(flow))||any(greaterThanEqual(abs(flow.xy),vec2(1)))||flow.z*float(max(size.x,size.y))*2.0>5.0)return;
            vec2 pos=vec2(p)+flow.xy*vec2(size);ivec2 a=ivec2(floor(pos));vec2 t=fract(pos);
            if(any(lessThan(p,ivec2(0)))||any(lessThan(a,ivec2(0)))||any(greaterThanEqual(p+7,size))||any(greaterThanEqual(a+8,size)))return;
            vec4 weight=vec4((1.0-t.x)*(1.0-t.y),t.x*(1.0-t.y),(1.0-t.x)*t.y,t.x*t.y);
            float mr=0.0,rr=0.0;vec4 ma=vec4(0),aa=vec4(0);int n=0;
            float refDen=max(uWhite-uRefBlack[c],1.0),altDen=max(uWhite-uAltBlack[c],1.0);
            for(int y=0;y<8;y++)for(int x=0;x<8;x++){
                ivec2 d=ivec2(x,y);vec4 r=canon(texelFetch(uReference,p+d,0));
                vec4 z=(vec4(canon(texelFetch(uAlternate,a+d,0))[c],canon(texelFetch(uAlternate,a+d+ivec2(1,0),0))[c],canon(texelFetch(uAlternate,a+d+ivec2(0,1),0))[c],canon(texelFetch(uAlternate,a+d+ivec2(1,1),0))[c])-uAltBlack[c])/altDen;
                float v=(r[c]-uRefBlack[c])/refDen;
                if(v>.95||any(greaterThan(z,vec4(.95))))return;
                n++;float dr=v-mr;vec4 da=z-ma;mr+=dr/float(n);ma+=da/float(n);rr+=dr*(v-mr);aa+=da*(z-ma);
            }
            // Interpolate means, not sensor samples used to estimate noise. Each
            // alternate variance is estimated on its own native 8x8 CFA footprint.
            oMoments=vec4(mr,dot(weight,ma),rr/63.0,dot(weight,aa)/63.0);
        }
    """.trimIndent()
}
