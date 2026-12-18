package com.hinnka.mycamera.processor.experimentc.original129.processor

/** Mixed-exposure Sabre shader candidates. The NORMAL shader is not rewritten.
 * These programs require a separate role-specific accumulator, native per-frame
 * calibration and an independently admitted alignment. Bound only by the C Photo Sabre route.
 * The combination stays in reference-exposure calculation-white RGB; only the
 * explicit range encoder may reduce that domain before integer Resolve. */
internal object Iris27020SabreAuxiliaryShaders {
    private fun replaceOnce(text: String, old: String, new: String): String {
        check(text.indexOf(old) >= 0 && text.indexOf(old) == text.lastIndexOf(old)) {
            "27020 Sabre donor RBF anchor differs"
        }
        return text.replace(old, new)
    }

    data class Admission27021(val observed:Int,val inliers:Int,val textured:Int,val quality:Double,val sharpnessRamp:Float,val accepted:Boolean,val shortStructuralObserved:Int,val shortStructuralInliers:Int,val shortMotionVeto:Int)
    fun assess27021(scores:FloatArray,gridW:Int,gridH:Int,isShort:Boolean,ratio:Float,localShort27023:Boolean=false):Admission27021 {
        require(gridW>0 && gridH>0 && scores.size==gridW*gridH*4)
        var observed=0; var inliers=0; var textured=0
        var shortStructuralObserved=0;var shortStructuralInliers=0;var shortMotionVeto=0
        var refEnergy=0.0; var auxEnergy=0.0
        for (i in scores.indices step 4) {
            if (!scores[i+1].isFinite() || scores[i+1] < .5f) continue
            observed++
            val motionVeto=isShort && scores[i+3]==2f
            val structural=isShort && scores[i+2].isFinite() && scores[i+2]>=.002f
            if(motionVeto)shortMotionVeto++
            if(motionVeto||structural)shortStructuralObserved++
            if (scores[i]>=.65f && scores[i].isFinite()) {
                inliers++
                if (isShort) {
                    if (structural && !motionVeto) {textured++;shortStructuralInliers++}
                } else if(scores[i+2].isFinite() && scores[i+3].isFinite() && scores[i+2]>0f) {
                    textured++
                    refEnergy+=scores[i+2].toDouble();auxEnergy+=scores[i+3].toDouble()
                }
            }
        }
        return finishAdmission27037(observed,inliers,textured,shortStructuralObserved,shortStructuralInliers,shortMotionVeto,refEnergy,auxEnergy,gridW,gridH,isShort,ratio,localShort27023)
    }

    // Both GPU counts and the original host oracle use the same safety policy.
    fun finishAdmission27037(observed:Int,inliers:Int,textured:Int,shortStructuralObserved:Int,shortStructuralInliers:Int,shortMotionVeto:Int,
        refEnergy:Double,auxEnergy:Double,gridW:Int,gridH:Int,isShort:Boolean,ratio:Float,localShort27023:Boolean):Admission27021 {
        // ArkCam-inspired role-specific policy, not a transplanted homography score.
        // GAIN sharpness is RMS noise-corrected matched RAW gradient amplitude.
        // No global fraction threshold for GAIN; every output region still requires local evidence.
        val quality=if(refEnergy>0.0) kotlin.math.sqrt((auxEnergy/refEnergy).coerceAtLeast(0.0)) else 0.0
        val t=((quality-.70)/.20).coerceIn(0.0,1.0)
        val sharpnessRamp=(t*t*(3.0-2.0*t)).toFloat()
        val sufficientTexture=textured>=maxOf(4,gridW*gridH/100)
        val accepted = observed>=maxOf(8,gridW*gridH/12) && sufficientTexture &&
            (if(isShort) ratio.isFinite() && ratio>=2f && (if(localShort27023) shortStructuralInliers>=maxOf(8,gridW*gridH/100) else shortStructuralInliers>=.65f*shortStructuralObserved) else quality.isFinite() && quality>=.35)
        return Admission27021(observed,inliers,textured,quality,sharpnessRamp,accepted,shortStructuralObserved,shortStructuralInliers,shortMotionVeto)
    }

    /** Connect only eligible censored cells to independently textured witnesses.
     * Input is the actual GPU confidence/state/flow plane. Each cell is visited
     * at most once, and can never cross a mismatch or unsupported flow. */
    fun connectedShort27032(evidence:FloatArray,w:Int,h:Int):ByteArray {
        require(w>0 && h>0 && w.toLong()*h<=1_000_000L && evidence.size==w*h*4)
        val n=w*h;val out=ByteArray(n*2);val owner=IntArray(n){-1};val queue=IntArray(n)
        var tail=0;var head=0
        fun finite(i:Int):Boolean=evidence[i*4+2].isFinite()&&evidence[i*4+3].isFinite()
        for(i in 0 until n){
            val weight=evidence[i*4]
            if(weight.isFinite()&&weight>0f)out[i*2]=(weight.coerceIn(0f,1f)*255f+0.5f).toInt().toByte()
            if(evidence[i*4+1]==2f && finite(i) && (out[i*2].toInt() and 255)>0){owner[i]=i;queue[tail++]=i}
        }
        fun close(a:Int,b:Int):Boolean {
            val dx=evidence[a*4+2]-evidence[b*4+2];val dy=evidence[a*4+3]-evidence[b*4+3]
            return dx*dx+dy*dy<=2.25f
        }
        fun visit(q:Int,p:Int){
            if(owner[q]>=0||!finite(q))return
            val censored=evidence[q*4+1]==1f
            if(!censored&&evidence[q*4+1]!=4f&&(out[q*2].toInt() and 255)==0)return
            val seed=owner[p]
            if(!close(q,p)||!close(q,seed))return
            owner[q]=seed;queue[tail++]=q
            if(censored){
                out[q*2]=((out[seed*2].toInt() and 255)*0.85f+0.5f).toInt().toByte()
                out[q*2+1]=255.toByte()
            }
        }
        while(head<tail){
            val p=queue[head++];val x=p%w;val y=p/w
            if(x>0)visit(p-1,p);if(x+1<w)visit(p+1,p)
            if(y>0)visit(p-w,p);if(y+1<h)visit(p+w,p)
        }
        return out
    }

    // 27037 GPU multi-source BFS. Four uint planes in one SSBO: owner, proposal,
    // frontier A, frontier B. A phase barrier commits an entire distance layer;
    // atomicMin chooses the same row-major seed priority as the original FIFO.
    // Only scalar frontier/eligible counters cross the CPU boundary.
    val connectedShortGpu27037 = """
        #version 310 es
        precision highp float; precision highp int; precision highp sampler2D;
        layout(local_size_x=128,local_size_y=1,local_size_z=1) in;
        layout(std430,binding=0) buffer Graph27037 { uint graph[]; };
        layout(std430,binding=1) buffer Counts27037 { uint frontCount; uint nextCount; uint eligibleCount; uint resolvedCount; };
        layout(r32ui,binding=0) writeonly uniform highp uimage2D uMask27037;
        uniform sampler2D uState27037;
        uniform ivec2 uSize27037;
        uniform int uPhase27037;
        uniform int uReadQueue27037;
        shared uint groupSeeds;
        shared uint groupEligible;
        shared uint groupBase;
        uint nCells(){return uint(uSize27037.x)*uint(uSize27037.y);}
        ivec2 pointAt(uint i){return ivec2(int(i%uint(uSize27037.x)),int(i/uint(uSize27037.x)));}
        vec4 stateAt(uint i){return texelFetch(uState27037,pointAt(i),0);}
        uint directWeight(vec4 e){return isnan(e.r)||isinf(e.r)||e.r<=0.0?0u:uint(floor(clamp(e.r,0.0,1.0)*255.0+0.5));}
        bool finiteFlow(vec4 e){return !any(isnan(e.ba))&&!any(isinf(e.ba));}
        bool closeFlow(vec2 a,vec2 b){vec2 d=a-b;return d.x*d.x+d.y*d.y<=2.25;}
        void visit27037(uint q,vec4 parent,vec4 source,uint seed){
            if(graph[q]!=0u)return;
            vec4 e=stateAt(q);
            if(!finiteFlow(e)||(e.g!=1.0&&e.g!=4.0&&directWeight(e)==0u))return;
            if(!closeFlow(e.ba,parent.ba)||!closeFlow(e.ba,source.ba))return;
            uint n=nCells();
            uint old=atomicMin(graph[n+q],seed);
            if(old==0xffffffffu){
                uint slot=atomicAdd(nextCount,1u);
                graph[uint(3-uReadQueue27037)*n+slot]=q;
            }
        }
        void main(){
            uint i=gl_GlobalInvocationID.x,n=nCells();
            if(uPhase27037==0){
                if(gl_LocalInvocationIndex==0u){groupSeeds=0u;groupEligible=0u;}
                barrier();
                bool seed=false;uint localSlot=0u;
                if(i<n){
                    vec4 e=stateAt(i);
                    seed=e.g==2.0&&finiteFlow(e)&&directWeight(e)>0u;
                    graph[i]=seed?i+1u:0u;graph[n+i]=0xffffffffu;
                    if(seed)localSlot=atomicAdd(groupSeeds,1u);
                    if(e.g==1.0&&finiteFlow(e))atomicAdd(groupEligible,1u);
                }
                barrier();
                if(gl_LocalInvocationIndex==0u){groupBase=atomicAdd(frontCount,groupSeeds);atomicAdd(eligibleCount,groupEligible);}
                barrier();
                if(seed)graph[2u*n+groupBase+localSlot]=i;
                return;
            }
            if(uPhase27037==1){
                if(i>=frontCount)return;
                uint p=graph[uint(2+uReadQueue27037)*n+i],seed=graph[p];
                vec4 parent=stateAt(p),source=stateAt(seed-1u);ivec2 q=pointAt(p);
                if(q.x>0)visit27037(p-1u,parent,source,seed);
                if(q.x+1<uSize27037.x)visit27037(p+1u,parent,source,seed);
                if(q.y>0)visit27037(p-uint(uSize27037.x),parent,source,seed);
                if(q.y+1<uSize27037.y)visit27037(p+uint(uSize27037.x),parent,source,seed);
                return;
            }
            if(uPhase27037==2){
                if(i>=nextCount)return;
                uint q=graph[uint(3-uReadQueue27037)*n+i];
                graph[q]=graph[n+q];
                if(stateAt(q).g==1.0)atomicAdd(resolvedCount,1u);
                return;
            }
            if(i>=n)return;
            vec4 e=stateAt(i);uint weight=directWeight(e),borrowed=0u;
            uint owner=graph[i];
            if(e.g==1.0&&owner>0u){weight=uint(floor(float(directWeight(stateAt(owner-1u)))*0.85+0.5));borrowed=255u;}
            imageStore(uMask27037,pointAt(i),uvec4(weight|(borrowed<<8),0u,0u,0u));
        }
    """.trimIndent()

    val connectedShortMask27037 = """
        #version 300 es
        precision highp float; precision highp int; precision highp usampler2D;
        uniform usampler2D uMask27037;
        layout(location=0) out vec2 oWeight;
        void main(){uint word=texelFetch(uMask27037,ivec2(gl_FragCoord.xy),0).r;
            oWeight=vec2(float(word&255u),float((word>>8)&255u))/255.0;}
    """.trimIndent()

    // Selected NORMAL RAW saturation evidence, before WB, Resolve or tone mapping.
    // Quad grid; a one-quad guard prevents adjacent demosaic support from
    // being mistaken for independently measured unclipped radiance.
    // Alignment only: map each physical CFA phase to the mutually observable
    // exposure interval BEFORE the fixed14 low-pass. A clipped NORMAL must not
    // be compared against uncensored SHORT headroom, nor vice versa for GAIN.
    // No change to RAW gather, radiance, weights, noise models or NORMAL merge.
    val commonExposureGuide27037 = """
        #version 300 es
        precision highp float; precision highp int; precision highp usampler2D;
        uniform highp usampler2D uRaw;
        uniform ivec2 uRawSize;
        uniform ivec2 uGraySize;
        uniform vec4 uPhaseBlack27037;
        uniform float uWhite27037;
        uniform float uSharedSignalScale27037;
        layout(location=0) out highp int oGray;
        uint codeAt(ivec2 p,int phase){
            float black=uPhaseBlack27037[phase];
            float code=float(texelFetch(uRaw,p,0).r);
            float v=(code-black)/max(uWhite27037-black,1.0);
            return uint(floor(clamp(v*uSharedSignalScale27037,0.0,1.0)*16383.0+0.5));
        }
        uint quadSum(ivec2 q){
            q=clamp(q,ivec2(0),uGraySize-ivec2(1));
            ivec2 p=clamp(q*2,ivec2(0),uRawSize-ivec2(2));
            return codeAt(p,0)+codeAt(p+ivec2(1,0),1)+codeAt(p+ivec2(0,1),2)+codeAt(p+ivec2(1),3);
        }
        uint hadd(uint a,uint b){return (a+b)>>1;}
        uint rhadd(uint a,uint b){return (a+b+1u)>>1;}
        uint verticalAt(ivec2 q){return rhadd(hadd(quadSum(q+ivec2(0,-1)),quadSum(q+ivec2(0,1))),quadSum(q));}
        void main(){
            ivec2 q=ivec2(gl_FragCoord.xy);
            uint filtered=hadd(rhadd(verticalAt(q+ivec2(-1,0)),verticalAt(q+ivec2(1,0))),verticalAt(q));
            oGray=int((filtered+2u)>>2);
        }
    """.trimIndent()

    val normalClip27035 = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp sampler2D;
        uniform sampler2D uReference;
        uniform vec4 uBlack;
        uniform float uWhite;
        layout(location=0) out vec4 oClip;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(uReference,0);
            float peak=0.0;
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){
                vec4 q=texelFetch(uReference,clamp(p+ivec2(i,j),ivec2(0),sz-1),0);
                vec4 v=(q-uBlack)/max(vec4(uWhite)-uBlack,vec4(1.0));
                peak=max(peak,max(max(v.r,v.g),max(v.b,v.a)));
            }
            vec4 center=(texelFetch(uReference,p,0)-uBlack)/max(vec4(uWhite)-uBlack,vec4(1.0));
            float clippedPhase=max(max(center.r,center.g),max(center.b,center.a));
            float allClipped27060=min(min(center.r,center.g),min(center.b,center.a));
            oClip=vec4(smoothstep(0.94,0.98,peak),smoothstep(0.96,0.995,clippedPhase),allClipped27060>=1.0?1.0:0.0,1.0);
        }
    """.trimIndent()

    // Same 3x3 RBF stencil, subpixel flow and CFA mapping as 27019. Reject
    // individual saturated sensor codes BEFORE applying reference exposure gains.
    val gather: String = GlesMgcRawSabreShaders.merge.let { original ->
        var text = replaceOnce(original, "uniform vec4 uBlackLevelsTimesGains;", """
            uniform vec4 uBlackLevelsTimesGains;
            uniform vec4 uNativeClipStart;
            uniform vec4 uNativeClipEnd;
            uniform vec4 uReferenceShot;
            uniform vec4 uReferenceRead;
            uniform vec4 uAuxShot;
            uniform vec4 uAuxRead;
            uniform int uAuxRole; // 1 = short, 2 = same-shutter higher gain
            uniform float uAuxSharpnessRamp;
        """.trimIndent())
        text = replaceOnce(text, "void sampleNeighborhoodRbf(", """
            float confidenceForTap(float rawCode, float gain, float blackTerm,
                                   float clipStart, float clipEnd,
                                   float referenceShot, float referenceRead,
                                   float auxiliaryShot, float auxiliaryRead) {
                if (rawCode >= clipEnd || clipEnd <= clipStart) return 0.0;
                float x = max(rawCode * gain + blackTerm, 0.0);
                float vr = referenceShot * x + referenceRead;
                float va = auxiliaryShot * x + auxiliaryRead;
                if (vr <= 0.0 || va <= 0.0 || isnan(vr) || isnan(va) || isinf(vr) || isinf(va)) return 0.0;
                if (uAuxRole == 2 && va >= 0.9 * vr) return 0.0;
                float gainWeight=min(vr/va,4.0);
                if(uAuxRole==2) gainWeight=1.0+clamp(uAuxSharpnessRamp,0.0,1.0)*(min(pow(vr/va,0.85),4.0)-1.0);
                return (1.0 - smoothstep(clipStart, clipEnd, rawCode)) * gainWeight;
            }

            void sampleNeighborhoodRbf(
        """.trimIndent())
        text = replaceOnce(text, "vec4 intensities = vec4(", """
            vec4 clipStart = swizzleForType(uNativeClipStart, type);
            vec4 clipEnd = swizzleForType(uNativeClipEnd, type);
            vec4 refShot = swizzleForType(uReferenceShot, type);
            vec4 refRead = swizzleForType(uReferenceRead, type);
            vec4 auxShot = swizzleForType(uAuxShot, type);
            vec4 auxRead = swizzleForType(uAuxRead, type);
            // A clipped phase can contaminate the covariance footprint and reconstructed
            // color of an adjacent phase. Disallow that auxiliary neighborhood as a unit.
            if(any(greaterThanEqual(value1,vec4(clipEnd.r))) ||
                any(greaterThanEqual(value2,vec2(clipEnd.g))) ||
                any(greaterThanEqual(value3,vec2(clipEnd.b))) || bayerValue[1][1]>=clipEnd.a) return;
            for (int i = 0; i < 4; ++i) {
                cornerWeights[i] *= confidenceForTap(value1[i], reorderedGains.r, reorderedBlack.r,
                    clipStart.r, clipEnd.r, refShot.r, refRead.r, auxShot.r, auxRead.r);
            }
            for (int i = 0; i < 2; ++i) {
                upDownWeights[i] *= confidenceForTap(value2[i], reorderedGains.g, reorderedBlack.g,
                    clipStart.g, clipEnd.g, refShot.g, refRead.g, auxShot.g, auxRead.g);
                leftRightWeights[i] *= confidenceForTap(value3[i], reorderedGains.b, reorderedBlack.b,
                    clipStart.b, clipEnd.b, refShot.b, refRead.b, auxShot.b, auxRead.b);
            }
            weights[1][1] *= confidenceForTap(bayerValue[1][1], reorderedGains.a, reorderedBlack.a,
                clipStart.a, clipEnd.a, refShot.a, refRead.a, auxShot.a, auxRead.a);
            vec4 intensities = vec4(
        """.trimIndent())
        text = replaceOnce(text,"vec2 sampleUv = mirrorUvs(referenceUv + flow.xy);", """
            vec2 sampleUv = referenceUv + flow.xy;
            vec2 margin = max(uFrameBorderPadded.xy, 2.0 / vec2(uOutputSize));
            if(any(lessThan(sampleUv,margin)) || any(greaterThan(sampleUv,vec2(1.0)-margin)) || any(isnan(flow)) || any(isinf(flow))) {
                oColorAndRWeight=vec4(0.0);oWeightsGb=vec2(0.0);return;
            }
        """.trimIndent())
        text=replaceOnce(text,"accumulatedColor *= frameWeight;", """
            if(uAuxRole==1 && uUseFrameWeight!=0){
                ivec2 dims=textureSize(uRejection,0);
                ivec2 center=clamp(ivec2(referenceUv*vec2(dims)),ivec2(0),dims-1);
                frameWeight=min(frameWeight,texelFetch(uRejection,center,0).r);
            }
            accumulatedColor *= frameWeight;
        """.trimIndent())
        text
    }

    // Sparse evaluation of the exact full-resolution RBF gather. The same pixel centres,
    // covariance, motion and rejection weights are used. Track sum(w), sum(w^2*variance)
    // per colour. Treat within-frame taps as fully correlated: a conservative upper bound
    // on sensor noise; do not infer additional independent samples from interpolation.
    internal fun support27024(source:String):String {
        var text=replaceOnce(source,"layout(location = 0) out vec4 oColorAndRWeight;","vec4 oColorAndRWeight;")
        text=replaceOnce(text,"layout(location = 1) out vec2 oWeightsGb;","vec2 oWeightsGb;")
        text=replaceOnce(text,"void main() {","void gatherPixel27024() {")
        text=replaceOnce(text,"vec2 referenceUv = gl_FragCoord.xy / vec2(uOutputSize);", """
            ivec2 fullPixel = (2*ivec2(gl_FragCoord.xy)+1)*uOutputSize/(2*uSupportGrid);
            vec2 referenceUv = (vec2(fullPixel)+0.5)/vec2(uOutputSize);
        """.trimIndent())
        text=replaceOnce(text,"uniform ivec2 uOutputSize;", """
            uniform ivec2 uOutputSize;
            uniform ivec2 uSupportGrid;
            uniform sampler2D uPriorWeights;
            uniform sampler2D uPriorRead;
            uniform sampler2D uPriorShot;
            uniform vec3 uModelRead;
            uniform vec3 uModelShot;
            layout(location=0) out vec4 oSupportWeights;
            layout(location=1) out vec4 oSupportRead;
            layout(location=2) out vec4 oSupportShot;
        """.trimIndent())
        return text+"""
            void main(){
                oColorAndRWeight=vec4(0);oWeightsGb=vec2(0);
                gatherPixel27024();
                ivec2 p=ivec2(gl_FragCoord.xy);
                vec3 w=vec3(oColorAndRWeight.a,oWeightsGb);
                vec3 w2=w*w;
                oSupportWeights=texelFetch(uPriorWeights,p,0)+vec4(w,w2.g);
                oSupportRead=texelFetch(uPriorRead,p,0)+vec4(w2*uModelRead,0);
                oSupportShot=texelFetch(uPriorShot,p,0)+vec4(w2*uModelShot,0);
            }
        """.trimIndent().let{"\n"+it}
    }
    // bjzhou 562cf8a8 / 2f7d3d7b: local sum(w), sum(w² * variance) at FinishRaw /4.
    // Reuse the exact existing physical RBF gather rather than substituting nominal
    // rejection weights. All three RGB weights also qualify the HDR observation.
    // The original coarse global model and sharpen support retain their ownership.
    private fun localSupport27051(source: String): String {
        var text = replaceOnce(source, "layout(location = 0) out vec4 oColorAndRWeight;", "vec4 oColorAndRWeight;")
        text = replaceOnce(text, "layout(location = 1) out vec2 oWeightsGb;", "vec2 oWeightsGb;")
        text = replaceOnce(text, "void main() {", "void gatherPixel27051() {")
        text = replaceOnce(text, "vec2 referenceUv = gl_FragCoord.xy / vec2(uOutputSize);", """
            ivec2 cellStart = 4 * ivec2(gl_FragCoord.xy);
            ivec2 center = cellStart + min(ivec2(4), uOutputSize-cellStart)/2;
            ivec2 fullPixel = min(center+uLocalRedSite, uOutputSize-ivec2(1));
            vec2 referenceUv = (vec2(fullPixel)+0.5)/vec2(uOutputSize);
        """.trimIndent())
        text = replaceOnce(text, "uniform ivec2 uOutputSize;", """
            uniform ivec2 uOutputSize;
            uniform ivec2 uLocalRedSite;
            uniform highp sampler2D uPriorLocal;
            uniform float uLocalVariance;
            layout(location=0) out vec4 oLocalMoments;
        """.trimIndent())
        return text + "\n" + """
            void main() {
                oColorAndRWeight=vec4(0.0);oWeightsGb=vec2(0.0);
                gatherPixel27051();
                vec4 previous=texelFetch(uPriorLocal,ivec2(gl_FragCoord.xy),0);
                vec3 w=vec3(oColorAndRWeight.a,oWeightsGb);
                if(previous.a<0.0 || any(isnan(w)) || any(isinf(w)) || any(lessThan(w,vec3(0.0)))) {
                    oLocalMoments=vec4(0.0,0.0,0.0,-1.0);return;
                }
                oLocalMoments=previous+vec4(w,w.g*w.g*uLocalVariance);
            }
        """.trimIndent()
    }
    val normalLocalSupport27051 by lazy { localSupport27051(GlesMgcRawSabreShaders.merge) }
    val auxiliaryLocalSupport27051 by lazy { localSupport27051(Iris27047SabreHdrShaders.longGather27060) }
    val nativeShortLocalSupport27057 by lazy {
        replaceOnce(localSupport27051(Iris26998GlesMgcSabreResolveShaders.nativeShortGather27057),
            "vec3 w=vec3(oColorAndRWeight.a,oWeightsGb);","vec3 w=vec3(oColorAndRWeight.a);")
    }
    val nativeShortSupport27057 by lazy {
        replaceOnce(support27024(Iris26998GlesMgcSabreResolveShaders.nativeShortGather27057),
            "vec3 w=vec3(oColorAndRWeight.a,oWeightsGb);","vec3 w=vec3(oColorAndRWeight.a);")
    }

    // Normalize to the existing propagated global variance, NOT the ideal all-frame
    // variance: the latter would apply the same rejection correction twice.
    // Each output texel packs four Q8 cells for the existing unsigned integer readback.
    val localNoiseResolve27051 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalLocal,uGainLocal,uShortLocal,uEvidence;
        uniform ivec2 uLocalGrid,uOutputSize,uLocalRedSite;
        uniform bool uHasGain,uHasShort;
        uniform float uBaselineVariance;
        layout(location=0) out uvec4 oStrength;
        bool validMoments(vec4 v) {
            return !any(isnan(v)) && !any(isinf(v)) && v.a>0.0 && all(greaterThan(v.rgb,vec3(1e-6)));
        }
        uint strengthAt(ivec2 p) {
            if(any(greaterThanEqual(p,uLocalGrid)))return 256u;
            ivec2 cellStart=p*4;
            ivec2 q=min(cellStart+min(ivec2(4),uOutputSize-cellStart)/2+uLocalRedSite,uOutputSize-ivec2(1));
            vec4 n=texelFetch(uNormalLocal,p,0);
            if(!validMoments(n))return 256u;
            float variance=n.a/(n.g*n.g);
            if(uHasGain||uHasShort) {
                vec4 ev=texelFetch(uEvidence,q,0);
                // The censored lower-bound branch is brightness evidence, not an
                // independent measured noise sample. Keep the established global
                // denoise response for fully clipped cells without full observed SHORT.
                if(ev.a>=0.98 && ev.g<1.0)return 256u;
                if(uHasGain && ev.r>0.0) {
                    vec4 g=texelFetch(uGainLocal,p,0);
                    if(!validMoments(g))return 256u;
                    float total=n.g+g.g;
                    variance=(n.a+g.a)/(total*total);
                }
                if(uHasShort && ev.g>0.0) {
                    vec4 sh=texelFetch(uShortLocal,p,0);
                    if(!validMoments(sh))return 256u;
                    float m=clamp(ev.g,0.0,1.0);
                    variance=(1.0-m)*(1.0-m)*variance+m*m*sh.a/(sh.g*sh.g);
                }
            }
            float q8=256.0*variance/uBaselineVariance;
            if(isnan(q8)||isinf(q8)||q8<=0.0)return 256u;
            return uint(clamp(round(q8),1.0,65535.0));
        }
        void main() {
            ivec2 p=ivec2(gl_FragCoord.xy);p.x*=4;
            oStrength=uvec4(strengthAt(p),strengthAt(p+ivec2(1,0)),
                strengthAt(p+ivec2(2,0)),strengthAt(p+ivec2(3,0)));
        }
    """.trimIndent()

    val normalSupport27024: String = support27024(GlesMgcRawSabreShaders.merge)
    val shadowSupport27024: String = support27024(gather)
    val supportResolve27024 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalWeights;uniform sampler2D uNormalRead;uniform sampler2D uNormalShot;
        uniform sampler2D uGainWeights;uniform sampler2D uGainRead;uniform sampler2D uGainShot;
        uniform sampler2D uEvidence;uniform sampler2D uReference;
        uniform ivec2 uSupportGrid;uniform ivec2 uOutputSize;uniform bool uHasGain;
        uniform vec4 uBlack;uniform float uWhite;
        layout(location=0) out vec4 oRead;layout(location=1) out vec4 oShot;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);
            ivec2 q=(2*p+1)*uOutputSize/(2*uSupportGrid);
            vec4 nw=texelFetch(uNormalWeights,p,0);
            vec3 d=max(nw.rgb*nw.rgb,vec3(1e-20));
            vec3 rd=texelFetch(uNormalRead,p,0).rgb/d;
            vec3 sh=texelFetch(uNormalShot,p,0).rgb/d;
            if(uHasGain){
                float a=clamp(texelFetch(uEvidence,q,0).r,0.,1.);
                vec3 gw=texelFetch(uGainWeights,p,0).rgb;
                if(a>0. && all(greaterThan(gw,vec3(1e-5)))){
                    vec3 gd=gw*gw;
                    rd=rd*(1.-a)*(1.-a)+texelFetch(uGainRead,p,0).rgb/gd*a*a;
                    sh=sh*(1.-a)*(1.-a)+texelFetch(uGainShot,p,0).rgb/gd*a*a;
                }
            }
            vec4 nativeCodes=texelFetch(uReference,q/2,0);
            vec4 sig=max((nativeCodes-uBlack)/max(vec4(uWhite)-uBlack,vec4(1.)),vec4(0));
            float level=max(max(sig.r,sig.g),max(sig.b,sig.a));
            oRead=vec4(rd,level);
            oShot=vec4(sh,nw.g*nw.g/max(nw.a,1e-20));
        }
    """.trimIndent()
    val hdrSupportResolve27047 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalWeights;uniform sampler2D uNormalRead;uniform sampler2D uNormalShot;
        uniform sampler2D uGainWeights;uniform sampler2D uGainRead;uniform sampler2D uGainShot;
        uniform sampler2D uShortWeights,uShortRead,uShortShot;
        uniform bool uHasShort;
        uniform sampler2D uEvidence;uniform sampler2D uReference;
        uniform ivec2 uSupportGrid;uniform ivec2 uOutputSize;uniform bool uHasGain;
        uniform vec4 uBlack;uniform float uWhite;
        layout(location=0) out vec4 oRead;layout(location=1) out vec4 oShot;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);
            ivec2 q=(2*p+1)*uOutputSize/(2*uSupportGrid);
            vec4 nw=texelFetch(uNormalWeights,p,0);
            vec3 d=max(nw.rgb*nw.rgb,vec3(1e-20));
            vec3 rd=texelFetch(uNormalRead,p,0).rgb/d;
            vec3 sh=texelFetch(uNormalShot,p,0).rgb/d;
            float effectiveInverse=nw.a/d.g;
            vec2 evidence=texelFetch(uEvidence,q,0).rg;
            if(uHasGain && evidence.r>0.){
                vec4 gw=texelFetch(uGainWeights,p,0);
                if(!all(greaterThan(gw.rgb,vec3(1e-5)))){oRead=vec4(0,0,0,-1);oShot=vec4(0);return;}
                vec3 g=gw.rgb/max(nw.rgb+gw.rgb,vec3(1e-20));
                vec3 gd=gw.rgb*gw.rgb;
                rd=rd*(1.-g)*(1.-g)+texelFetch(uGainRead,p,0).rgb/gd*g*g;
                sh=sh*(1.-g)*(1.-g)+texelFetch(uGainShot,p,0).rgb/gd*g*g;
                effectiveInverse=effectiveInverse*(1.-g.g)*(1.-g.g)+gw.a/gd.g*g.g*g.g;
            }
            if(uHasShort && evidence.g>0.){
                vec4 sw=texelFetch(uShortWeights,p,0);
                if(!all(greaterThan(sw.rgb,vec3(1e-5)))){oRead=vec4(0,0,0,-1);oShot=vec4(0);return;}
                vec3 sd=sw.rgb*sw.rgb;float m=clamp(evidence.g,0.,1.);
                rd=rd*(1.-m)*(1.-m)+texelFetch(uShortRead,p,0).rgb/sd*m*m;
                sh=sh*(1.-m)*(1.-m)+texelFetch(uShortShot,p,0).rgb/sd*m*m;
                effectiveInverse=effectiveInverse*(1.-m)*(1.-m)+sw.a/sd.g*m*m;
            }
            vec4 nativeCodes=texelFetch(uReference,q/2,0);
            vec4 sig=max((nativeCodes-uBlack)/max(vec4(uWhite)-uBlack,vec4(1.)),vec4(0));
            float level=max(max(sig.r,sig.g),max(sig.b,sig.a));
            oRead=vec4(rd,level);
            oShot=vec4(sh,1./max(effectiveInverse,1e-20));
        }
    """.trimIndent()

    /** All three groups contain weighted sums, not already clipped RGB. A common
     * RGB blend factor avoids competing channel ownership. A clipped NORMAL is
     * excluded only where a short group has corroborating all-channel support.
     * Alignment validity is an explicit input, not inferred from exposure or ISO. */
    val combine = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp sampler2D;
        uniform sampler2D uNormalColor;
        uniform sampler2D uNormalGb;
        uniform sampler2D uShadowColor;
        uniform sampler2D uShadowGb;
        uniform sampler2D uShortColor;
        uniform sampler2D uShortGb;
        uniform sampler2D uReferenceExtracted;
        uniform sampler2D uCoverage;
        uniform vec4 uPhaseBlack;
        uniform float uWhite;
        uniform int uCfaPattern;
        uniform vec3 uCameraDomain; // undo calculation WB for sensor-domain evidence
        uniform float uAlphaScale;
        uniform float uAlphaBias;
        uniform bool uHasShadow;
        uniform bool uHasShort;
        layout(location=0) out vec4 oColor;
        layout(location=1) out vec4 oEvidence;
        vec3 weights(vec4 color, vec2 gb) { return vec3(color.a, gb); }
        float low(vec3 x) { return min(x.x, min(x.y,x.z)); }
        float high(vec3 x) { return max(x.x, max(x.y,x.z)); }
        vec3 groupMean(vec4 color, vec3 w) { return color.rgb / max(w, vec3(1.0e-7)); }
        bool finiteRgb(vec3 v) { return !any(isnan(v)) && !any(isinf(v)); }
        vec4 canonical(vec4 p) {
            if(uCfaPattern==0) return p;
            if(uCfaPattern==1) return p.yxwz;
            if(uCfaPattern==2) return p.zwxy;
            return p.wzyx;
        }
        void main() {
            ivec2 p=ivec2(gl_FragCoord.xy);
            vec4 n=texelFetch(uNormalColor,p,0);
            vec3 nw=weights(n,texelFetch(uNormalGb,p,0).rg);
            vec3 base=groupMean(n,nw);
            vec2 uv=gl_FragCoord.xy/vec2(textureSize(uNormalColor,0));
            float coverage=texture(uCoverage,uv).r*uAlphaScale+uAlphaBias;
            vec4 phase=texelFetch(uReferenceExtracted,p/2,0);
            vec4 ref=canonical(clamp((phase-uPhaseBlack)/max(vec4(uWhite)-uPhaseBlack,vec4(1.0)),0.0,1.0));
            float refPeak=max(max(ref.x,ref.y),max(ref.z,ref.w));
            float shadowAlpha=0.0;
            float shortAlpha=0.0;
            // Shadow contribution is confined to genuine low sensor-domain
            // signal, not merely a low display luminance after HDRNet.
            if(uHasShadow && refPeak < 0.0625 && high(base*uCameraDomain)<0.0625) {
                vec4 a=texelFetch(uShadowColor,p,0);
                vec3 aw=weights(a,texelFetch(uShadowGb,p,0).rg);
                if(low(aw)>1.0e-5) {
                    vec3 mean=groupMean(a,aw);
                    if(finiteRgb(mean) && high(mean*uCameraDomain)<0.0625) {
                        vec3 fraction=aw/max(aw+nw,vec3(1.0e-7));
                        shadowAlpha=low(fraction)*(1.0-smoothstep(0.03125,0.0625,refPeak));
                        base=mix(base,mean,shadowAlpha);
                    }
                }
            }
            if(uHasShort && refPeak>0.90) {
                vec4 a=texelFetch(uShortColor,p,0);
                vec3 aw=weights(a,texelFetch(uShortGb,p,0).rg);
                if(low(aw)>1.0e-5) {
                    vec3 mean=groupMean(a,aw);
                    vec3 sensor=mean*uCameraDomain;
                    // Each saturated reference phase must be consistent with
                    // the shorter observation. Never turn a clipped highlight
                    // into a falsely dark hole or accept a lone color channel.
                    bool consistent=(ref.x<0.98||sensor.r>=0.95)&&
                        (max(ref.y,ref.z)<0.98||sensor.g>=0.95)&&
                        (ref.w<0.98||sensor.b>=0.95);
                    if(finiteRgb(mean)&&consistent&&low(sensor)>=-0.01) {
                        shortAlpha=smoothstep(0.90,0.98,refPeak);
                        base=mix(base,mean,shortAlpha);
                    }
                }
            }
            // Deliberately no [0,1] clamp. A true short observation at 4x
            // reference radiance must remain 4x here, including color ratios.
            oColor=vec4(base,coverage);
            oEvidence=vec4(shadowAlpha,shortAlpha,refPeak,1.0);
        }
    """.trimIndent()

    /** The existing Spatial HDR contract uses scale=1/shortRatio with
     * baselineExposureEv=log2(shortRatio). Do not apply this scale in live AE.
     * Range encoding is separate so admission can inspect unscaled headroom. */
    val encodeRange = """
        #version 300 es
        precision highp float;
        precision highp sampler2D;
        uniform sampler2D uSource;
        uniform float uNormalizationScale;
        layout(location=0) out vec4 oColor;
        void main() {
            vec4 x=texelFetch(uSource,ivec2(gl_FragCoord.xy),0);
            oColor=vec4(x.rgb*uNormalizationScale,x.a);
        }
    """.trimIndent()

    /** Censored RAW matching on the donor LK field, not a second alignment solver.
     * Match only mutually unclipped phases. A nearby clipped highlight can use
     * the same field only if unclipped context corroborates the displacement.
     * R=confidence, G=observable support. Small fixed grid keeps readback bounded. */
    val alignmentEvidence = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp sampler2D;
        uniform sampler2D uReference;
        uniform sampler2D uAlternate;
        uniform sampler2D uFlow;
        uniform ivec2 uRawSize;
        uniform ivec2 uGridSize;
        uniform vec4 uFlowScaleOffset;
        uniform int uCfaPattern;
        uniform vec4 uRefBlack;
        uniform vec4 uAltBlack;
        uniform float uWhite;
        uniform float uExposureScale;
        uniform bool uShort;
        uniform vec4 uReferenceShot;
        uniform vec4 uReferenceRead;
        uniform vec4 uAuxShot;
        uniform vec4 uAuxRead;
        layout(location=0) out vec4 oEvidence;
        vec4 canonical(vec4 x) {
            if(uCfaPattern==0)return x;
            if(uCfaPattern==1)return x.yxwz;
            if(uCfaPattern==2)return x.zwxy;
            return x.wzyx;
        }
        vec4 normAt(sampler2D img,ivec2 p,vec4 black) {
            return (canonical(texelFetch(img,p,0))-black)/max(vec4(uWhite)-black,vec4(1.0));
        }
        void main(){
            vec2 uv=gl_FragCoord.xy/vec2(uGridSize);
            vec4 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
            vec2 displacement=f.xy*vec2(uRawSize);
            float speed=length(displacement);
            if(any(isnan(f))||any(isinf(f))||any(greaterThanEqual(abs(f.xy),vec2(1.0)))||(uShort&&speed>15.0)||f.z*float(max(uRawSize.x,uRawSize.y))>5.0 ){oEvidence=vec4(0,1,0,uShort?2.0:1.0);return;}
            ivec2 q=textureSize(uReference,0);float good=0.0,total=0.0,textureSpan=0.0;
            vec4 centerRef=vec4(0),centerAlt=vec4(0),centerVr=vec4(0),centerVa=vec4(0),centerValid=vec4(0);
            float refEnergy=0.0,altEnergy=0.0;
            // Five sparse Bayer-quad locations with same-phase comparison.
            // Bilinear alternate samples use four physically valid taps only.
            for(int i=0;i<5;i++){
                ivec2 off=i==0?ivec2(0):i==1?ivec2(-2,0):i==2?ivec2(2,0):i==3?ivec2(0,-2):ivec2(0,2);
                ivec2 p=ivec2(uv*vec2(q))+off;
                vec2 pos=vec2(p)+f.xy*vec2(q);ivec2 a=ivec2(floor(pos));vec2 t=fract(pos);
                if(any(lessThan(p,ivec2(0)))||any(greaterThanEqual(p,q))||any(lessThan(a,ivec2(0)))||any(greaterThanEqual(a+1,q)))continue;
                vec4 ref=normAt(uReference,p,uRefBlack);
                vec4 a0=normAt(uAlternate,a,uAltBlack),a1=normAt(uAlternate,a+ivec2(1,0),uAltBlack);
                vec4 a2=normAt(uAlternate,a+ivec2(0,1),uAltBlack),a3=normAt(uAlternate,a+1,uAltBlack);
                vec4 alt=mix(mix(a0,a1,t.x),mix(a2,a3,t.x),t.y)*uExposureScale;
                vec4 peak=max(max(a0,a1),max(a2,a3));
                for(int c=0;c<4;c++){
                    if(ref[c]>.95||peak[c]>.95||ref[c]<0.001||alt[c]<0.0)continue;
                    float signal=max(ref[c],0.0);
                    float vr=max(uReferenceShot[c]*signal+uReferenceRead[c],1.0e-10);
                    // Reference-domain variance of the four independent interpolated sensor taps.
                    vec4 k=vec4((1.0-t.x)*(1.0-t.y),t.x*(1.0-t.y),(1.0-t.x)*t.y,t.x*t.y);
                    vec4 nativeSamples=vec4(a0[c],a1[c],a2[c],a3[c])*uExposureScale;
                    float va=max(dot(k*k,uAuxShot[c]*max(nativeSamples,vec4(0))+uAuxRead[c]),1.0e-10);
                    // Both roles use actual interpolated, exposure-transported variance.
                    float v=vr+va;
                    float tol=4.0*sqrt(v)+0.035*signal+0.001;
                    float match=1.0-smoothstep(tol,2.0*tol,abs(alt[c]-ref[c]));
                    total+=1.0;good+=match;
                    if(uShort){
                        if(i==0){centerRef[c]=ref[c];centerVr[c]=vr;centerValid[c]=1.0;}
                        else if(centerValid[c]>0.5){
                            float dr=ref[c]-centerRef[c];
                            textureSpan=max(textureSpan,sqrt(max(dr*dr-vr-centerVr[c],0.0)));
                        }
                    }else{
                        if(i==0){centerRef[c]=ref[c];centerAlt[c]=alt[c];centerVr[c]=vr;centerVa[c]=va;centerValid[c]=match;}
                        else if(min(centerValid[c],match)>=0.65){
                            float dr=ref[c]-centerRef[c],da=alt[c]-centerAlt[c];
                            float nr=vr+centerVr[c],na=va+centerVa[c];
                            // Ref and alternate use exactly the same matched structure. A noise-only
                            // region cannot claim texture. Keep signed alternate residual so noise
                            // cannot be promoted to detail by positive-only accumulation.
                            if(dr*dr>nr){refEnergy+=dr*dr-nr;altEnergy+=da*da-na;}
                        }
                    }
                    // SHORT texture is reference-domain, noise-corrected and independent of match.
                }
            }
            float observable=total>=4.0?1.0:0.0;
            // Extremely dark/fully clipped support cannot invent reliable matching.
            float confidence=observable*(good/max(total,1.0));
            // GAIN uses the otherwise spare channels for measured gradient energies.
            // 256x scale prevents loss of low-signal precision in the existing RGBA16F texture.
            oEvidence=uShort?vec4(confidence,observable,clamp(textureSpan,0.0,1.0),1.0):
                vec4(confidence,observable,refEnergy*256.0,altEnergy*256.0);
        }
    """.trimIndent()

    // GAIN only: protect chroma from coherent cross-exposure residuals. Four-phase
    // patch-mean agreement in the physical noise domain, not sharpening strength.
    val shadowAlignment27024: String = alignmentEvidence.let { original ->
        var text=replaceOnce(original,"float refEnergy=0.0,altEnergy=0.0;", """
            float refEnergy=0.0,altEnergy=0.0;
            vec4 signedSum=vec4(0),varianceSum=vec4(0),phaseCount=vec4(0);
        """.trimIndent())
        text=replaceOnce(text,"total+=1.0;good+=match;", """
            total+=1.0;good+=match;
            signedSum[c]+=alt[c]-ref[c];varianceSum[c]+=v;phaseCount[c]+=1.0;
        """.trimIndent())
        replaceOnce(text,"float confidence=observable*(good/max(total,1.0));", """
            float confidence=observable*(good/max(total,1.0));
            if(any(lessThan(phaseCount,vec4(2))) || any(greaterThan(abs(signedSum),3.5*sqrt(max(varianceSum,vec4(1e-10))))))confidence=0.0;
        """.trimIndent())
    }

    private val reciprocalUniforms = """
        uniform sampler2D uReverseFlow;
        uniform vec4 uReverseScaleOffset;
        bool reciprocal(vec2 uv,vec4 f){
            vec2 q=uv+f.xy;
            vec2 margin=2.0/vec2(uRawSize);
            if(any(lessThan(q,margin))||any(greaterThan(q,vec2(1)-margin)))return false;
            vec4 rev=texture(uReverseFlow,q*uReverseScaleOffset.xy+uReverseScaleOffset.zw);
            if(any(isnan(rev))||any(isinf(rev))||rev.z*float(max(uRawSize.x,uRawSize.y))>5.0)return false;
            // Same RAW-pixel agreement bound as the original local corroboration rule.
            // Absolute translation is not itself an alignment error.
            return length((f.xy+rev.xy)*vec2(uRawSize))<=1.5;
        }
    """.trimIndent()
    val alignmentEvidence27023: String = alignmentEvidence.let { original ->
        var text=replaceOnce(original,"uniform bool uShort;","uniform bool uShort;\n$reciprocalUniforms")
        text=replaceOnce(text,"(uShort&&speed>15.0)","(uShort&&!reciprocal(uv,f))")
        // The extra attachment is a reference-exposure, canonical CFA observation at the
        // cell center. A negative sentinel means that SHORT itself is unavailable.
        text=replaceOnce(text,"layout(location=0) out vec4 oEvidence;","layout(location=0) out vec4 oEvidence;\nlayout(location=1) out vec4 oCandidate;")
        text=replaceOnce(text,"vec2 uv=gl_FragCoord.xy/vec2(uGridSize);","oCandidate=vec4(-1.0);\nvec2 uv=gl_FragCoord.xy/vec2(uGridSize);")
        text=replaceOnce(text,"float refEnergy=0.0,altEnergy=0.0;","float refEnergy=0.0,altEnergy=0.0;\nfloat centerClip=0.0,centerCompatible=0.0,clipConflict=0.0;")
        text=replaceOnce(text,"vec4 peak=max(max(a0,a1),max(a2,a3));", """
            vec4 peak=max(max(a0,a1),max(a2,a3));
            // Zero-coefficient taps are not observations. Keep all positive taps,
            // including arbitrarily small weights; never admit clipped contributing data.
            if(t.x==0.0)peak=max(a0,t.y==0.0?a0:a2);
            else if(t.y==0.0)peak=max(a0,a1);
            if(i==0 && all(greaterThanEqual(alt,vec4(0.0))) && !any(isnan(alt)) && !any(isinf(alt))){
                // Partial observation: negative <= -2 encodes a clipped lower bound.
                // -1 remains unavailable; all nonnegative preserves the old full-observation contract.
                oCandidate=mix(alt,-alt-2.0,greaterThanEqual(peak,vec4(0.95)));
            }
        """.trimIndent())
        text=replaceOnce(text,"if(ref[c]>.95||peak[c]>.95||ref[c]<0.001||alt[c]<0.0)continue;", """
            // A saturated NORMAL sample is a censored lower bound, not a failed
            // equality comparison. Never accept an alternate below that bound.
            if(ref[c]>.95){
                if(i==0)centerClip+=1.0;
                if(peak[c]<.95 && alt[c]>=0.0){
                    float sigma=sqrt(max(uReferenceShot[c]*ref[c]+uReferenceRead[c]+uAuxShot[c]*alt[c]+uAuxRead[c],1e-10));
                    if(alt[c]+4.0*sigma+0.035*ref[c]+0.001<ref[c])clipConflict+=1.0;
                    else if(i==0)centerCompatible+=1.0;
                }
                continue;
            }
            if(peak[c]>.95||ref[c]<0.001||alt[c]<0.0)continue;
        """.trimIndent())
        replaceOnce(text,"oEvidence=uShort?vec4(confidence,observable,clamp(textureSpan,0.0,1.0),1.0):", """
            // A=2 is explicit failure. A=3 is a compatible censored center.
            // Unclipped phases may still provide equality evidence (G=1);
            // a disagreement on those phases remains a veto.
            if(clipConflict>0.0){oEvidence=vec4(0,1,0,2);oCandidate=vec4(-1);return;}
            // A partial witness cannot be used if the observable NORMAL comparison disagrees.
            if(any(lessThanEqual(oCandidate,vec4(-2.0))) && observable>=0.5 && confidence<0.85)oCandidate=vec4(-1);
            float state=((observable<0.5 || confidence>=0.85) && centerClip>0.0 && centerCompatible==centerClip && all(greaterThanEqual(oCandidate,vec4(0))))?3.0:1.0;
            oEvidence=uShort?vec4(confidence,observable,clamp(textureSpan,0.0,1.0),state):
        """.trimIndent())
    }

    /** Produce an ordinary reference-domain NORMAL+gain scene and a separately
     * encoded short candidate. Preserve full 27019 Resolve precision in the
     * shadows: never divide its input by the highlight ratio. */
    val dualScene: String = combine.let { original ->
        var text=replaceOnce(original, "uniform bool uHasShort;", "uniform bool uHasShort;\n        uniform float uNormalizationScale;")
        text=replaceOnce(text, "layout(location=1) out vec4 oEvidence;", "layout(location=1) out vec4 oEvidence;\n        layout(location=2) out vec4 oShortScene;")
        text=replaceOnce(text, "if(uHasShort && refPeak>0.90) {", "vec3 shortScene=base;\n            if(uHasShort && refPeak>0.90) {")
        text=replaceOnce(text, "base=mix(base,mean,shortAlpha);", "shortScene=mean;")
        text=replaceOnce(text,"uniform float uNormalizationScale;", """
            uniform float uNormalizationScale;
            uniform sampler2D uShortConfidence0;
            uniform sampler2D uShortConfidence1;
            uniform sampler2D uShortCandidate0;
            uniform sampler2D uShortCandidate1;
            uniform bool uHasSecondShort;
            uniform vec4 uShortNoiseShot0;
            uniform vec4 uShortNoiseRead0;
            uniform vec4 uShortNoiseShot1;
            uniform vec4 uShortNoiseRead1;
            uniform float uShortRatio0;
            uniform float uShortRatio1;
        """.trimIndent())
        // A true clipped phase must not become a falsely dark hole. The conservative
        // lower-bound transition operates continuously over the existing cutoff.
        text=replaceOnce(text,"bool consistent=(ref.x<0.98||sensor.r>=0.95)&&\n                (max(ref.y,ref.z)<0.98||sensor.g>=0.95)&&\n                (ref.w<0.98||sensor.b>=0.95);", """
            vec3 bound=mix(vec3(1.0),smoothstep(vec3(0.90),vec3(0.97),sensor),smoothstep(vec3(0.95),vec3(0.98),vec3(ref.x,max(ref.y,ref.z),ref.w)));
            float lowerBound=min(bound.r,min(bound.g,bound.b));
            bool consistent=lowerBound>0.0;
        """.trimIndent())
        // Continuous confidence is carried separately from the normalized RAW mean.
        // A weighted average alone cancels frame confidence when only one frame is valid.
        text=replaceOnce(text,"shortAlpha=smoothstep(0.90,0.98,refPeak);", """
            ivec2 dims=textureSize(uShortConfidence0,0);
            ivec2 center=clamp(ivec2(uv*vec2(dims)),ivec2(0),dims-1);
            float c0=min(texture(uShortConfidence0,uv).r,texelFetch(uShortConfidence0,center,0).r);
            float c1=min(texture(uShortConfidence1,uv).r,texelFetch(uShortConfidence1,center,0).r);
            bool borrowed0=texelFetch(uShortConfidence0,center,0).g>0.0 || texture(uShortConfidence0,uv).g>0.0;
            bool borrowed1=texelFetch(uShortConfidence1,center,0).g>0.0 || texture(uShortConfidence1,uv).g>0.0;
            float confidence=max(c0,c1);
            if((borrowed0 && c0>0.0)||(borrowed1 && c1>0.0)){
                confidence=(uHasSecondShort && c0>0.0 && c1>0.0)?min(c0,c1):0.0;
                // Preserve the original two-frame rule except when the brighter SHORT
                // is partially censored and independently corroborates the darker one.
                // A zero-confidence frame cannot add weight. The darker frame still
                // requires its existing connected support and valid gather denominator.
                if(uHasSecondShort && ((c0==0.0 && c1>0.0 && borrowed1 && uShortRatio1>uShortRatio0) ||
                    (c1==0.0 && c0>0.0 && borrowed0 && uShortRatio0>uShortRatio1))){
                    bool firstBright=c0==0.0;
                    vec4 bright=firstBright?texelFetch(uShortCandidate0,center,0):texelFetch(uShortCandidate1,center,0);
                    vec4 dark=firstBright?texelFetch(uShortCandidate1,center,0):texelFetch(uShortCandidate0,center,0);
                    bvec4 censored=lessThanEqual(bright,vec4(-2.0));
                    if(all(greaterThanEqual(dark,vec4(0))) && !any(isnan(dark)) && !any(isinf(dark)) &&
                        !any(isnan(bright)) && !any(isinf(bright)) && any(censored)){
                        vec4 measured=mix(bright,-bright-2.0,censored);
                        vec4 bs=firstBright?uShortNoiseShot0:uShortNoiseShot1;
                        vec4 br=firstBright?uShortNoiseRead0:uShortNoiseRead1;
                        vec4 ds=firstBright?uShortNoiseShot1:uShortNoiseShot0;
                        vec4 dr=firstBright?uShortNoiseRead1:uShortNoiseRead0;
                        vec4 tol=4.0*sqrt(max(bs*measured+br+ds*dark+dr,vec4(1e-10)))+0.035*max(measured,dark)+0.001;
                        int independent=0;bool agrees=true;
                        for(int j=0;j<4;j++){
                            if(censored[j]){if(dark[j]+tol[j]<measured[j])agrees=false;}
                            else {if(bright[j]<0.0 || abs(dark[j]-measured[j])>tol[j])agrees=false;else independent++;}
                        }
                        if(agrees && independent>=2)confidence=firstBright?c1:c0;
                    }
                }
            }
            // The accumulated weight is a noise-weighted denominator, not a
            // probability. Do not suppress valid bright SHORT simply because its
            // physical variance is higher than NORMAL. Fade only the numerical floor.
            float rawSupport=smoothstep(1.0e-5,1.0e-4,low(aw));
            if(uHasSecondShort && c0>0.0 && c1>0.0){
                vec4 a0=texelFetch(uShortCandidate0,center,0),a1=texelFetch(uShortCandidate1,center,0);
                if(any(lessThan(a0,vec4(0)))||any(lessThan(a1,vec4(0))))confidence=0.0;
                else{
                    vec4 v=max(uShortNoiseShot0*a0+uShortNoiseRead0+uShortNoiseShot1*a1+uShortNoiseRead1,vec4(1e-10));
                    vec4 tol=4.0*sqrt(v)+0.035*max(a0,a1)+0.001;
                    vec4 agreement=1.0-smoothstep(tol,2.0*tol,abs(a0-a1));
                    confidence*=min(min(agreement.x,agreement.y),min(agreement.z,agreement.w));
                }
            }
            shortAlpha=smoothstep(0.90,0.98,refPeak)*confidence*rawSupport*lowerBound;
        """.trimIndent())
        replaceOnce(text,"oEvidence=vec4(shadowAlpha,shortAlpha,refPeak,1.0);", "oEvidence=vec4(shadowAlpha,shortAlpha,refPeak,min(min(ref.x,ref.y),min(ref.z,ref.w)));\n            oShortScene=vec4(shortScene*uNormalizationScale,coverage);")
    }

    /** Resolve operates in its existing virtual RGGB coordinate system. Align
     * evidence with that exact source offset before combining resolved RGB.
     * Both inputs are camera RGB; output is an encoded half-float carrier.
     * Reject a clipped candidate rather than replacing highlights with a dark hole. */
    val finishHdr = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp usampler2D;
        precision highp sampler2D;
        uniform usampler2D uNormalResolved;
        uniform usampler2D uShortResolved;
        uniform sampler2D uEvidence;
        uniform ivec2 uRedSite;
        uniform float uNormalizationScale;
        layout(location=0) out vec4 oColor;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy);
            ivec2 q=clamp(p+uRedSite,ivec2(0),textureSize(uEvidence,0)-1);
            vec3 n=vec3(texelFetch(uNormalResolved,p,0).rgb)*(uNormalizationScale/65535.0);
            vec3 h=vec3(texelFetch(uShortResolved,p,0).rgb)*(1.0/65535.0);
            float a=texelFetch(uEvidence,q,0).g;
            // Blend whole RGB, not independent per-channel decisions.
            // Protect against a false dark or saturated candidate after Resolve.
            float np=max(n.r,max(n.g,n.b));float hp=max(h.r,max(h.g,h.b));
            if(hp<0.90*np||hp>=0.9999)a=0.0;
            oColor=vec4(mix(n,h,a),1.0);
        }
    """.trimIndent()

    // Keep recovered SHORT RGB in its existing encoded domain, but retain local validity
    // as alpha. The NORMAL+GAIN image is denoised separately at native reference precision.
    // 27030: center-capped Gaussian confidence; gather and combine also cap the
    // interpolated confidence by the containing cell. No rejected center borrows support.
    val shortQuarantine27029 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uMask;
        uniform sampler2D uShortObservation27037;
        layout(location=0) out vec2 oWeight;
        bool completeObservation27037(ivec2 p){
            vec4 x=texelFetch(uShortObservation27037,p,0);
            return all(greaterThanEqual(x,vec4(0.0)))&&!any(isnan(x))&&!any(isinf(x));
        }
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy), size=textureSize(uMask,0);
            // 27037: isolate each exposure before the weighted RGB accumulator.
            // A censored observation remains a pair witness, not a radiance sample.
            float center=completeObservation27037(p)?texelFetch(uMask,p,0).r:0.0;
            if(center<=0.0){oWeight=vec2(0.0);return;}
            float sum=0.0, weights=0.0;
            for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){
                ivec2 q=clamp(p+ivec2(x,y),ivec2(0),size-1);
                float w=float((2-abs(x))*(2-abs(y)));
                sum+=w*(completeObservation27037(q)?texelFetch(uMask,q,0).r:0.0);weights+=w;
            }
            oWeight=vec2(min(center,sum/weights),texelFetch(uMask,p,0).g);
        }
    """.trimIndent()

    // Resolve uses a virtual CFA offset. Validate the actual resolved candidate,
    // then quarantine the reconstruction footprint and feather inwards. This
    // separable min envelope never increases alpha or accepts a rejected pixel.
    // Compact four-pixel ramp; no averaging of RGB/detail. Preserve small valid islands.
    val shortConfidenceHorizontal27029 = """
        #version 300 es
        precision highp float; precision highp int;
        precision highp usampler2D; precision highp sampler2D;
        uniform usampler2D uNormalResolved;
        uniform usampler2D uShortResolved;
        uniform sampler2D uEvidence;
        uniform ivec2 uRedSite;
        uniform float uNormalizationScale;
        layout(location=0) out float oWeight;
        float validity(ivec2 p){
            ivec2 q=clamp(p+uRedSite,ivec2(0),textureSize(uEvidence,0)-1);
            float a=texelFetch(uEvidence,q,0).g;
            if(a<=0.0)return 0.0;
            vec3 n=vec3(texelFetch(uNormalResolved,p,0).rgb)*(uNormalizationScale/65535.0);
            vec3 h=vec3(texelFetch(uShortResolved,p,0).rgb)*(1.0/65535.0);
            float np=max(n.r,max(n.g,n.b)), hp=max(h.r,max(h.g,h.b));
            // The existing dark/saturated candidate veto is retained with a
            // continuous interior ramp, rather than a second hard alpha jump.
            float brightEnough=smoothstep(0.90,1.0,hp/max(np,1.0e-6));
            float headroom=1.0-smoothstep(0.97,0.9999,hp);
            return a*brightEnough*headroom;
        }
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy), size=textureSize(uNormalResolved,0);
            float a=validity(p);
            for(int d=1;d<4 && a>0.0;d++){
                float t=smoothstep(0.0,4.0,float(d));
                float nearWeight=min(validity(clamp(p+ivec2(d,0),ivec2(0),size-1)),
                                     validity(clamp(p-ivec2(d,0),ivec2(0),size-1)));
                a=min(a,mix(nearWeight,1.0,t));
            }
            oWeight=a;
        }
    """.trimIndent()

    val shortLayer27023 = """
        #version 300 es
        precision highp float; precision highp int;
        precision highp usampler2D; precision highp sampler2D;
        uniform usampler2D uShortResolved;
        uniform sampler2D uHorizontalConfidence;
        uniform sampler2D uReferenceEvidence27032;
        uniform ivec2 uRedSite27032;
        layout(location=0) out vec4 oColor;
        layout(location=1) out float oClipFallback27032;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy), size=textureSize(uHorizontalConfidence,0);
            float a=texelFetch(uHorizontalConfidence,p,0).r;
            for(int d=1;d<4 && a>0.0;d++){
                float t=smoothstep(0.0,4.0,float(d));
                float nearWeight=min(texelFetch(uHorizontalConfidence,clamp(p+ivec2(0,d),ivec2(0),size-1),0).r,
                                     texelFetch(uHorizontalConfidence,clamp(p-ivec2(0,d),ivec2(0),size-1),0).r);
                a=min(a,mix(nearWeight,1.0,t));
            }
            // Coverage reduction counts the same alpha floor. Zero really is
            // zero, so complete rejection follows the untouched NORMAL path.
            oColor=a>0.001?vec4(vec3(texelFetch(uShortResolved,p,0).rgb)/65535.0,a):vec4(0.0);
            // Selected NORMAL saturation in all four CFA phases; do not confuse a single
            // clipped color channel with total loss of observable intensity structure.
            ivec2 q=clamp(p+uRedSite27032,ivec2(0),textureSize(uReferenceEvidence27032,0)-1);
            float clip=smoothstep(0.96,0.995,texelFetch(uReferenceEvidence27032,q,0).a);
            oClipFallback27032=clip*(1.0-smoothstep(0.001,0.5,a));
        }
    """.trimIndent()

    // One-sided rendering fallback taper. This never adds rejected SHORT samples.
    // Reuse the already allocated horizontal confidence target after SHORT resolve.
    val clipFallbackFeatherHorizontal27032 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uClipFallback27032;
        layout(location=0) out vec2 oFallback;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),size=textureSize(uClipFallback27032,0);
            float localFallback=texelFetch(uClipFallback27032,p,0).r;
            float a=localFallback;
            for(int d=1;d<=6 && a<1.;d++){
                float w=1.-smoothstep(0.,7.,float(d));
                float nearFallback=max(texelFetch(uClipFallback27032,clamp(p+ivec2(d,0),ivec2(0),size-1),0).r,
                    texelFetch(uClipFallback27032,clamp(p-ivec2(d,0),ivec2(0),size-1),0).r);
                a=max(a,w*nearFallback);
            }
            oFallback=vec2(a,localFallback);
        }
    """.trimIndent()

    val finalEvidence27021: String = finishHdr.let { original ->
        var text=replaceOnce(original,"uniform float uNormalizationScale;","uniform float uNormalizationScale;\n        uniform ivec2 uGridSize;")
        text=replaceOnce(text,"ivec2 p=ivec2(gl_FragCoord.xy);","ivec2 p=ivec2(gl_FragCoord.xy/vec2(uGridSize)*vec2(textureSize(uNormalResolved,0)));")
        replaceOnce(text,"oColor=vec4(mix(n,h,a),1.0);","oColor=vec4(a,0,0,1);")
    }

    // Exact coverage, not a sparse sample that can miss isolated highlights.
    // Each output texel counts up to 256 source texels, exactly representable in float32.
    val coverageReduction27023 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uEvidence;
        layout(location=0) out vec4 oCounts;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy)*16;
            ivec2 size=textureSize(uEvidence,0);vec4 count=vec4(0);
            for(int y=0;y<16;y++)for(int x=0;x<16;x++){
                ivec2 q=p+ivec2(x,y);if(any(greaterThanEqual(q,size)))continue;
                vec4 v=texelFetch(uEvidence,q,0);
                count+=vec4(v.r>.001?1.:0.,v.g>.001?1.:0.,v.a>.001?1.:0.,1.);
            }
            oCounts=count;
        }
    """.trimIndent()

    // The existing nearest-filtered RGBA16F evidence is copied exactly to RGBA32F.
    // Half values multiplied by 2^24 are integers; the original double sum is exact
    // over <=6912 samples. Preserve signed GAIN energy, including negative residuals.
    val admissionGpu27037 = """
        #version 310 es
        precision highp float; precision highp int; precision highp sampler2D;
        layout(local_size_x=128,local_size_y=1,local_size_z=1) in;
        layout(std430,binding=0) buffer Admission27037 { uint sums[13]; };
        uniform sampler2D uScores;
        uniform bool uShort;
        bool finiteValue(float v){return !isnan(v)&&!isinf(v);}
        void addEnergy(int index,float value){
            float magnitude=abs(value);
            uint word=packHalf2x16(vec2(magnitude,0.0))&65535u;
            if(unpackHalf2x16(word).x!=magnitude){atomicOr(sums[12],1u);return;}
            uint exponent=(word>>10u)&31u;
            uint mantissa=word&1023u;
            uint shift=0u;
            if(exponent>0u){mantissa+=1024u;shift=exponent-1u;}
            uint lo=mantissa<<shift;
            uint hi=shift==0u?0u:mantissa>>(32u-shift);
            uint old=atomicAdd(sums[index],lo);
            atomicAdd(sums[index+1],hi+uint(old+lo<old));
        }
        void main(){
            uint i=gl_GlobalInvocationID.x;
            ivec2 sz=textureSize(uScores,0);
            if(i>=uint(sz.x)*uint(sz.y))return;
            vec4 s=texelFetch(uScores,ivec2(int(i%uint(sz.x)),int(i/uint(sz.x))),0);
            if(!finiteValue(s.g)||s.g<.5)return;
            atomicAdd(sums[0],1u);
            bool motionVeto=uShort&&s.a==2.0;
            bool structural=uShort&&finiteValue(s.b)&&s.b>=.002;
            if(motionVeto)atomicAdd(sums[5],1u);
            if(motionVeto||structural)atomicAdd(sums[3],1u);
            if(s.r>=.65&&finiteValue(s.r)){
                atomicAdd(sums[1],1u);
                if(uShort){
                    if(structural&&!motionVeto){atomicAdd(sums[2],1u);atomicAdd(sums[4],1u);}
                }else if(finiteValue(s.b)&&finiteValue(s.a)&&s.b>0.0){
                    atomicAdd(sums[2],1u);
                    addEnergy(6,s.b);addEnergy(s.a<0.0?10:8,s.a);
                }
            }
        }
    """.trimIndent()

    val coverageSumGpu27037 = """
        #version 310 es
        precision highp float; precision highp int; precision highp sampler2D;
        layout(local_size_x=128,local_size_y=1,local_size_z=1) in;
        layout(std430,binding=0) buffer Coverage27037 { uint totals[5]; };
        uniform sampler2D uPartial;
        shared uvec4 tileCounts[128];
        void main(){
            uint i=gl_GlobalInvocationID.x;
            ivec2 sz=textureSize(uPartial,0);
            uint lane=gl_LocalInvocationIndex;
            uvec4 count=uvec4(0);
            if(i<uint(sz.x)*uint(sz.y)){
                vec4 value=texelFetch(uPartial,ivec2(int(i%uint(sz.x)),int(i/uint(sz.x))),0);
                if(any(isnan(value))||any(isinf(value))||any(lessThan(value,vec4(0)))||
                   any(greaterThan(value,vec4(256)))||any(notEqual(value,floor(value)))) atomicOr(totals[4],1u);
                else count=uvec4(value);
            }
            tileCounts[lane]=count;barrier();
            for(uint stride=64u;stride>0u;stride>>=1u){
                if(lane<stride)tileCounts[lane]+=tileCounts[lane+stride];barrier();
            }
            if(lane==0u){for(int c=0;c<4;c++)atomicAdd(totals[c],tileCounts[0][c]);}
        }
    """.trimIndent()

    val evidenceProbe = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp sampler2D;
        uniform sampler2D uEvidence;
        uniform ivec2 uGridSize;
        uniform bool uDemandScope27076;
        layout(location=0) out vec4 oEvidence;
        void main(){
            if(!uDemandScope27076){oEvidence=texture(uEvidence,gl_FragCoord.xy/vec2(uGridSize));return;}
            ivec2 dim=textureSize(uEvidence,0),cell=ivec2(gl_FragCoord.xy);
            ivec2 first=(cell*dim+uGridSize-1)/uGridSize;
            ivec2 last=((cell+1)*dim+uGridSize-1)/uGridSize-1;
            // A closed conservative rectangle containing every positive demand quad.
            ivec2 lo=dim,hi=ivec2(-1);
            for(int y=first.y;y<=last.y;y++)for(int x=first.x;x<=last.x;x++){
                vec2 v=texelFetch(uEvidence,ivec2(x,y),0).rg;
                if(any(isnan(v))||any(isinf(v))){oEvidence=vec4(-2.);return;}
                if(any(greaterThan(v,vec2(0.)))){lo=min(lo,ivec2(x,y));hi=max(hi,ivec2(x,y));}
            }
            oEvidence=vec4(vec2(lo),vec2(hi));
        }
    """.trimIndent()

    val corroborate = """
        #version 300 es
        precision highp float;
        precision highp int;
        precision highp sampler2D;
        uniform sampler2D uEvidence;
        uniform sampler2D uFlow;
        uniform vec4 uFlowScaleOffset;
        uniform ivec2 uRawSize;
        uniform bool uShort;
        layout(location=0) out vec4 oWeight;
        void main(){
            ivec2 p=ivec2(gl_FragCoord.xy),size=textureSize(uEvidence,0);
            vec2 uv=gl_FragCoord.xy/vec2(size);
            vec4 e=texelFetch(uEvidence,p,0);
            vec4 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw);
            float w=0.0;
            if(!any(isnan(f))&&!any(isinf(f))&&all(lessThan(abs(f.xy),vec2(1.0)))&&(!uShort||length(f.xy*vec2(uRawSize))<=15.0)&&f.z*float(max(uRawSize.x,uRawSize.y))<=5.0){
                if(e.g>=0.5)w=smoothstep(0.65,0.95,e.r);
                else if(uShort){
                    float good=0.0,bad=0.0;
                    // Nearby, mutually observable samples on the same displacement field.
                    for(int k=0;k<8;k++){
                        ivec2 delta=k==0?ivec2(2,0):k==1?ivec2(-2,0):k==2?ivec2(0,2):k==3?ivec2(0,-2):k==4?ivec2(4,4):k==5?ivec2(-4,4):k==6?ivec2(4,-4):ivec2(-4,-4);
                        ivec2 q=p+delta;if(any(lessThan(q,ivec2(0)))||any(greaterThanEqual(q,size)))continue;
                        vec4 x=texelFetch(uEvidence,q,0);if(x.g<0.5)continue;
                        vec2 qUv=(vec2(q)+0.5)/vec2(size);
                        vec2 qFlow=texture(uFlow,qUv*uFlowScaleOffset.xy+uFlowScaleOffset.zw).xy;
                        if(x.r>=0.85&&x.b>=0.002&&length((qFlow-f.xy)*vec2(uRawSize))<=1.5)good+=1.0;else bad+=1.0;
                    }
                    if(good>=3.0&&bad==0.0)w=0.5;
                }
            }
            oWeight=vec4(w,0,0,1);
        }
    """.trimIndent()

    val corroborate27023: String = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uEvidence;
        uniform sampler2D uFlow;
        uniform vec4 uFlowScaleOffset;
        uniform ivec2 uRawSize;
        uniform bool uShort;
        uniform bool uConnectedState27033;
        $reciprocalUniforms
        layout(location=0) out vec4 oWeight;
        bool inside(ivec2 p,ivec2 size){return all(greaterThanEqual(p,ivec2(0)))&&all(lessThan(p,size));}
        vec4 atFlow(ivec2 p,ivec2 size){return texture(uFlow,(vec2(p)+0.5)/vec2(size)*uFlowScaleOffset.xy+uFlowScaleOffset.zw);}
        bool safeFlow(vec4 f){return !any(isnan(f))&&!any(isinf(f))&&all(lessThan(abs(f.xy),vec2(1)))&&f.z*float(max(uRawSize.x,uRawSize.y))<=5.0;}
        void computeState27033(){
            ivec2 p=ivec2(gl_FragCoord.xy),size=textureSize(uEvidence,0);
            vec2 uv=gl_FragCoord.xy/vec2(size);
            vec4 e=texelFetch(uEvidence,p,0),f=atFlow(p,size);
            oWeight=vec4(0);
            if(!uShort||!safeFlow(f)||!reciprocal(uv,f)||e.a==2.0)return;
            // Preserve the previous local independent texture safeguard where NORMAL
            // is observable. Direct mismatch may never borrow validity.
            if(e.g>=0.5){
                if(e.r<0.85)return;
                // An independently observable matching but textureless transition
                // can connect witnesses; it may not itself gain recovery weight.
                oWeight.g=4.0;
                oWeight.ba=f.xy*vec2(uRawSize);
                float good=0.0,bad=0.0;
                for(int k=0;k<8;k++){
                    ivec2 d=k==0?ivec2(2,0):k==1?ivec2(-2,0):k==2?ivec2(0,2):k==3?ivec2(0,-2):k==4?ivec2(4,4):k==5?ivec2(-4,4):k==6?ivec2(4,-4):ivec2(-4,-4);
                    ivec2 q=p+d;if(!inside(q,size))continue;
                    vec4 x=texelFetch(uEvidence,q,0);if(x.g<0.5)continue;
                    vec4 v=atFlow(q,size);vec2 qUv=(vec2(q)+0.5)/vec2(size);
                    if(x.a==2.0||x.r<0.85||!safeFlow(v)||!reciprocal(qUv,v)||length((v.xy-f.xy)*vec2(uRawSize))>1.5)bad+=1.0;else if(x.b>=0.002)good+=1.0;
                }
                if(bad>0.0){oWeight=vec4(0);return;}
                // A strong, directly measured partially censored centre is itself
                // a local witness. The five-quad phase comparison, centre lower bound,
                // reciprocal alignment and all observed-neighbour vetoes have passed.
                // Do not require three additional textured neighbours at a valid small
                // highlight edge; fully censored centres still need connected support.
                bool directClipped27038=e.a==3.0&&e.r>=0.95&&e.b>=0.002;
                if(good>=3.0||directClipped27038){
                    oWeight.r=smoothstep(0.85,0.95,e.r);
                    if(e.b>=0.002 && oWeight.r>0.0)oWeight.g=2.0;
                    oWeight.ba=f.xy*vec2(uRawSize);
                }
                // A partly clipped, matching center without an independent
                // textured witness may borrow only through the connected solver.
                if(e.a==3.0 && oWeight.g!=2.0)oWeight=vec4(0.0,1.0,f.xy*vec2(uRawSize));
                return;
            }
            if(e.a!=3.0)return; // Only a compatible censored observation can use wider evidence.
            // State 1 is eligible censored evidence, never a match by itself.
            // The capture-owned component solver must connect it to measured
            // textured witnesses. Flow is carried in RAW pixels, not grid units.
            oWeight=vec4(0.0,1.0,f.xy*vec2(uRawSize));
        }
        void main(){
            computeState27033();
            // State codes 1/2/4 belong only to the CPU connected solver. On the
            // direct RG8 path G is a borrowed-support bit, never a state code.
            if(!uConnectedState27033)oWeight.gba=vec3(0.0);
        }
    """.trimIndent()


    /** Full HDR: measured local SHORT validity replaces the connected/two-probe veto.
     * The donor's soft peak-error, spatial mask, and complementary accumulation are
     * adapted to actual per-phase black, calibrated exposure, and Iris alignment.
     * Physical ticket, frame motion, calibration and native clipping checks remain. */
    val fullHdrBase27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uReference;
        uniform vec4 uBlack;
        uniform float uWhite;
        layout(location=0) out vec2 oMask;
        float peak(ivec2 p){
            vec4 q=texelFetch(uReference,clamp(p,ivec2(0),textureSize(uReference,0)-1),0);
            q=max((q-uBlack)/max(vec4(uWhite)-uBlack,vec4(1)),vec4(0));
            return max(max(q.x,q.y),max(q.z,q.w));
        }
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);float m=0.;
            for(int y=-3;y<=3;y++)for(int x=-3;x<=3;x++)if(abs(x)+abs(y)<=4)
                m=max(m,smoothstep(.82,.96,peak(p+ivec2(x,y))));
            oMask=vec2(m,smoothstep(.70,.88,peak(p)));
        }
    """.trimIndent()
    val fullHdrMaskHorizontal27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uInput;
        layout(location=0) out vec2 oMask;
        void main(){vec2 uv=gl_FragCoord.xy/vec2(textureSize(uInput,0));
            vec2 dx=vec2(1./float(textureSize(uInput,0).x),0.);
            const float k[4]=float[4](.382928,.241732,.060598,.005977);
            vec2 v=texture(uInput,uv).rg*k[0];
            for(int i=1;i<=3;i++)v+=(texture(uInput,uv+dx*float(i)).rg+texture(uInput,uv-dx*float(i)).rg)*k[i];
            oMask=v;}
    """.trimIndent()
    val fullHdrMaskVertical27040 = fullHdrMaskHorizontal27040
        .replace("out vec2 oMask", "out float oMask")
        .replace("vec2(1./float(textureSize(uInput,0).x),0.)", "vec2(0.,1./float(textureSize(uInput,0).y))")
        .replace("oMask=v;", "oMask=clamp(v.r*smoothstep(.08,.45,v.g),0.,1.);")
    // A common-exposure green registration guide. Average the two physical green
    // phases after black subtraction, then average four quads. No rendered RGB or
    // highlight mask participates in fitting the global geometry.
    val shortGlobalGuide27044 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uReference;
        uniform vec4 uBlack;
        uniform float uWhite,uRatio;
        uniform int uCfaPattern;
        layout(location=0) out vec4 oGuide;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy)*2;float total=0.;
            for(int y=0;y<2;y++)for(int x=0;x<2;x++){
                vec4 q=texelFetch(uReference,p+ivec2(x,y),0);
                vec4 v=(q-uBlack)/max(vec4(uWhite)-uBlack,vec4(1));
                total+=clamp(.5*(v[1^uCfaPattern]+v[2^uCfaPattern])*uRatio,0.,1.);
            }
            oGuide=vec4(log(1.+50.*total*.25)/log(51.),0.,0.,1.);
        }
    """.trimIndent()
    val fullHdrValidate27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uBaseMask,uReference,uAlternate,uFlow;
        uniform vec4 uRefBlack,uAltBlack,uFlowScaleOffset;
        uniform float uWhite,uRatio;
        uniform ivec2 uRawSize;
        layout(location=0) out vec2 oValidity;
        float peak(vec4 v){return max(max(v.x,v.y),max(v.z,v.w));}
        void main(){vec2 uv=gl_FragCoord.xy/vec2(textureSize(uBaseMask,0));oValidity=vec2(0);
            // The field is now a single qualified continuous global transform;
            // only finite geometry, physical bounds and radiometry remain here.
            vec2 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw).xy;
            if(any(isnan(f))||any(isinf(f))||length(f*vec2(uRawSize))>28.01)return;
            vec2 q=uv+f,margin=2./vec2(uRawSize);
            if(any(lessThan(q,margin))||any(greaterThan(q,vec2(1)-margin)))return;
            vec4 b=clamp((texture(uReference,uv)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1)),0.,1.);
            ivec2 sz=textureSize(uAlternate,0);vec2 pos=q*vec2(sz)-.5;ivec2 a=ivec2(floor(pos));vec2 t=fract(pos);
            vec4 x00=texelFetch(uAlternate,a,0),x10=texelFetch(uAlternate,a+ivec2(1,0),0);
            vec4 x01=texelFetch(uAlternate,a+ivec2(0,1),0),x11=texelFetch(uAlternate,a+ivec2(1,1),0);
            vec4 s=clamp((mix(mix(x00,x10,t.x),mix(x01,x11,t.x),t.y)-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1)),0.,1.);
            vec4 taps=x00;if(t.x>0.)taps=max(taps,x10);if(t.y>0.)taps=max(taps,x01);if(t.x*t.y>0.)taps=max(taps,x11);
            float tapSupport27044=1.-smoothstep(.94,.98,peak((taps-uAltBlack)/max(vec4(uWhite)-uAltBlack,vec4(1))));
            float bn=peak(b),sn=min(peak(s)*uRatio,1.);
            float err=max(max(0.,bn-sn),bn<.85?max(0.,sn-bn):0.)/max(bn,.08);
            float phot=.5*(1.+cos(3.14159265*clamp(err/.15,0.,1.)));
            oValidity=vec2(phot,tapSupport27044);
        }
    """.trimIndent()
    val fullHdrClean27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uValidity;
        layout(location=0) out vec2 oWeight;
        void main(){ivec2 p=ivec2(gl_FragCoord.xy),sz=textureSize(uValidity,0);
            vec2 total=vec2(0);float norm=0.;
            for(int y=-3;y<=3;y++)for(int x=-3;x<=3;x++){
                float k=exp(-float(x*x+y*y)/2.42);
                vec2 v=texelFetch(uValidity,clamp(p+ivec2(x,y),ivec2(0),sz-1),0).rg;
                total+=k*vec2(v.r*v.g,v.r);norm+=k;
            }
            oWeight=total/norm;
        }
    """.trimIndent()
    val fullHdrFinishMask27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uBaseMask,uClean,uValidity,uReference;
        uniform vec4 uRefBlack;uniform float uWhite;
        layout(location=0) out vec2 oWeight;
        void main(){vec2 uv=gl_FragCoord.xy/vec2(textureSize(uBaseMask,0));
            vec4 q=clamp((texture(uReference,uv)-uRefBlack)/max(vec4(uWhite)-uRefBlack,vec4(1)),0.,1.);
            float peak=max(max(q.x,q.y),max(q.z,q.w));
            vec2 clean=texture(uClean,uv).rg;
            // Shared highlight scope. Recover a clipped reference even when a local
            // correlation sample is absent. Reapply native sensor headroom only,
            // never a tile-grid rejection or a hard local photometric mask.
            float scope=max(texture(uBaseMask,uv).r*clean.r,smoothstep(.82,.96,peak)*clean.g);
            float tapSupport27044=texture(uValidity,uv).g;
            oWeight=vec2(clamp(scope*tapSupport27044,0.,1.),0.);
        }
    """.trimIndent()
    val fullHdrLongScope27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uLocal,uReference;uniform vec4 uBlack;uniform float uWhite,uRatio;
        layout(location=0) out float oWeight;
        void main(){vec2 uv=gl_FragCoord.xy/vec2(textureSize(uLocal,0));
            vec4 q=max((texture(uReference,uv)-uBlack)/max(vec4(uWhite)-uBlack,vec4(1)),vec4(0));
            float y=dot(q,vec4(.25));float k=sqrt(max(.01,uRatio));
            oWeight=texture(uLocal,uv).r*(1.-smoothstep(.80*k,.88*k,sqrt(y)));
        }
    """.trimIndent()
    val fullHdrCombine27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uNormalColor,uNormalGb,uShadowColor,uShadowGb,uShortColor,uShortGb;
        uniform sampler2D uReferenceExtracted,uCoverage,uShortConfidence0,uShortConfidence1;
        uniform sampler2D uShortCensored;
        uniform vec4 uPhaseBlack; uniform float uWhite,uAlphaScale,uAlphaBias,uNormalCount,uShortCount;
        uniform bool uHasShadow,uHasShort,uHasSecondShort;
        layout(location=0) out vec4 oColor;layout(location=1) out vec4 oEvidence;
        float lo(vec3 v){return min(v.x,min(v.y,v.z));}
        bool valid(vec3 s,vec3 w){return !any(isnan(s))&&!any(isinf(s))&&!any(isnan(w))&&!any(isinf(w))&&lo(w)>1e-6;}
        void main(){ivec2 p=ivec2(gl_FragCoord.xy);vec2 uv=gl_FragCoord.xy/vec2(textureSize(uNormalColor,0));
            vec4 n=texelFetch(uNormalColor,p,0);vec3 nw=vec3(n.a,texelFetch(uNormalGb,p,0).rg);
            vec3 lc=vec3(0),lw=vec3(0),sc=vec3(0),sw=vec3(0);float m=0.;
            if(uHasShadow){vec4 a=texelFetch(uShadowColor,p,0);vec3 w=vec3(a.a,texelFetch(uShadowGb,p,0).rg);
                if(valid(a.rgb,w)){lc=a.rgb;lw=w;}}
            if(uHasShort){vec4 a=texelFetch(uShortColor,p,0);vec3 w=vec3(a.a,texelFetch(uShortGb,p,0).rg);
                if(valid(a.rgb,w)){
                    m=texture(uShortConfidence0,uv).r;
                    if(uHasSecondShort)m=max(m,texture(uShortConfidence1,uv).r);
                    // All three SHORT channels have one physical support weight.
                    // One or two usable donors share the same reference scope;
                    // no independently normalized channel or rectangle owns a pixel.
                    m=clamp(min(m,lo(w)),0.,1.);
                    if(m>0.){sc=a.rgb;sw=w;}
                }}
            vec3 denominator=nw+lw;bool ok=valid(n.rgb+lc,denominator);
            vec3 base=ok?(n.rgb+lc)/max(denominator,vec3(1e-7)):n.rgb/max(nw,vec3(1e-7));
            vec4 q=texelFetch(uReferenceExtracted,p/2,0);vec4 phase=clamp((q-uPhaseBlack)/max(vec4(uWhite)-uPhaseBlack,vec4(1)),0.,1.);
            // The demand mask already reaches one at physical NORMAL clipping.
            // Never turn a marginal local donor into full ownership by fiat.
            // When NORMAL is fully clipped and an aligned SHORT is censored, retain its
            // measured lower-bound vector instead of jumping back to NORMAL saturation.
            // Select a single physically qualified shortest donor. Never promote its
            // evidence to observed SHORT or include it in measured support statistics.
            if(uHasShort && m<1. && max(max(phase.x,phase.y),max(phase.z,phase.w))>=.98){
                vec4 b=texelFetch(uShortCensored,p,0);
                if(b.a>0. && !any(isnan(b)) && !any(isinf(b)))base=b.rgb;
            }
            vec3 rgb=base;if(m>0.&&valid(sc,sw))rgb=mix(base,sc/max(sw,vec3(1e-7)),m);
            vec3 gd=ok?lw/max(denominator,vec3(1e-7))*(1.-m):vec3(0);
            vec3 sd=vec3(m);
            oColor=vec4(rgb,texture(uCoverage,uv).r*uAlphaScale+uAlphaBias);
            oEvidence=vec4(lo(gd),lo(sd),max(max(phase.x,phase.y),max(phase.z,phase.w)),min(min(phase.x,phase.y),min(phase.z,phase.w)));
        }
    """.trimIndent()
    // Reserve RGBA8 evidence alpha 255 for actual all-phase saturation,
    // including LONG-only captures. Near-clipped measured values remain nonterminal.
    val fullHdrCombine27040LongOnly27060: String by lazy {
        replaceOnce(fullHdrCombine27040,"min(min(phase.x,phase.y),min(phase.z,phase.w)));",
            "((min(min(phase.x,phase.y),min(phase.z,phase.w))>=1.)?1.:min(min(min(phase.x,phase.y),min(phase.z,phase.w)),254./255.)));")
    }
    // For native-CFA SHORT, the RGB layer is already demosaiced, shaded and
    // in camera space. Resolve NORMAL+LONG separately, then composite once.
    // Keep the proven censored lower bound distinct from observed SHORT.
    val nativeHdrCombine27057: String by lazy {
        var text=replaceOnce(fullHdrCombine27040,
            "uniform sampler2D uShortCensored;",
            "uniform sampler2D uShortCensored,uLensShading27057;uniform vec3 uCameraGains27057;")
        text=replaceOnce(text,"layout(location=1) out vec4 oEvidence;",
            "layout(location=1) out vec4 oEvidence;layout(location=2) out vec4 oShortLayer;")
        val shortStart="if(uHasShort){vec4 a=texelFetch(uShortColor,p,0);"
        val shortEnd="vec3 denominator=nw+lw;"
        val start=text.indexOf(shortStart);val end=text.indexOf(shortEnd,start)
        check(start>=0&&end>start&&text.indexOf(shortStart,start+1)<0&&text.indexOf(shortEnd,end+1)<0)
        text=text.replaceRange(start,end,"""
            if(uHasShort){
                vec4 a=texelFetch(uShortColor,p,0);
                vec2 weights=texelFetch(uShortGb,p,0).rg;
                vec3 w=vec3(a.a);
                if(valid(a.rgb,w)&&!any(isnan(weights))&&!any(isinf(weights))){
                    m=clamp(min(max(weights.x,weights.y),a.a),0.,1.);
                    if(m>0.){sc=a.rgb;sw=w;}
                }
            }
        """.trimIndent()+"\n    ")
        text=replaceOnce(text,"if(uHasShort && m<1.","vec4 censored=vec4(0.);if(uHasShort && m<1.")
        text=replaceOnce(text,"if(b.a>0. && !any(isnan(b)) && !any(isinf(b)))base=b.rgb;",
            """if(b.a>0. && !any(isnan(b)) && !any(isinf(b))){
                vec4 ls=texture(uLensShading27057,uv);
                censored=vec4(b.rgb*vec3(ls.r,0.5*(ls.g+ls.b),ls.a)*uCameraGains27057,1.);
            }""".trimIndent())
        text=replaceOnce(text,"vec3 rgb=base;if(m>0.&&valid(sc,sw))rgb=mix(base,sc/max(sw,vec3(1e-7)),m);",
            """vec3 shortRgb=m>0.&&valid(sc,sw)?sc/max(sw,vec3(1e-7)):vec3(0.);
            // The lower-bound color is used only where its separate certificate
            // qualified it. It never increases the observed m in oEvidence.
            oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.):vec4(shortRgb,m);
            vec3 rgb=base;""".trimIndent())
        text
    }
    // Native RGB remains authoritative. Compact observed RGB is stored with
    // alpha 2+scope in the existing fallback layer; ordinary censored bounds
    // retain alpha 1. The shorter qualified donor overwrites the fallback.
    // Compact observations do not receive unmeasured independent noise gain.
    val nativeHdrCombine27060 by lazy {
        var text=replaceOnce(nativeHdrCombine27057,"vec4 censored=vec4(0.);", "vec4 censored=vec4(0.);vec4 compact=vec4(0.);")
        // Normalize observed RGB by confidence, but never use that confidence
        // as opacity against a physically clipped NORMAL reference.
        text=replaceOnce(text,"m=clamp(min(max(weights.x,weights.y),a.a),0.,1.);",
            "m=clamp(max(weights.x,weights.y),0.,1.);")
        text=replaceOnce(text,"if(b.a>0. && !any(isnan(b)) && !any(isinf(b))){", """
            if(b.a>=2. && !any(isnan(b)) && !any(isinf(b))){
                if(m<=0.)compact=vec4(b.rgb,clamp(b.a-2.,0.,1.));
            }else if(b.a>0. && !any(isnan(b)) && !any(isinf(b))){
        """.trimIndent())
        text=replaceOnce(text,"oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.):vec4(shortRgb,m);", """
            if(compact.a>0.){shortRgb=compact.rgb;m=compact.a;}
            // Censored data is a lower bound, never observed RGB ownership.
            // On fully clipped NORMAL, unresolved display coverage belongs to
            // terminal white, not a local censored donor's arbitrary RGB bound.
            bool fullClip27069=min(min(phase.x,phase.y),min(phase.z,phase.w))>=1.;
            if(fullClip27069){
                if(m>0.){
                    // Inward-only transition on ACTUAL gathered RGB support.
                    // No neighbor RGB is read into the result, no rejected pixel
                    // gains ownership. Eight directions cover cell edges/corners.
                    ivec2 hi27069=textureSize(uShortColor,0)-1;
                    float distance27069=9.;
                    for(int d27069=1;d27069<=8;d27069++){
                        if(float(d27069)>=distance27069)break;
                        for(int y27069=-1;y27069<=1;y27069++)for(int x27069=-1;x27069<=1;x27069++){
                            if(x27069==0&&y27069==0)continue;
                            ivec2 k27069=clamp(p+ivec2(x27069,y27069)*d27069,ivec2(0),hi27069);
                            vec4 n27069=texelFetch(uReferenceExtracted,k27069/2,0);
                            if(!all(greaterThanEqual(n27069,vec4(uWhite))))continue;
                            vec4 a27069=texelFetch(uShortColor,k27069,0);
                            vec2 w27069=texelFetch(uShortGb,k27069,0).rg;
                            vec4 b27069=texelFetch(uShortCensored,k27069,0);
                            bool native27069=valid(a27069.rgb,vec3(a27069.a))&&!any(isnan(w27069))&&!any(isinf(w27069))&&max(w27069.x,w27069.y)>0.;
                            bool compact27069=b27069.a>2.&&!any(isnan(b27069))&&!any(isinf(b27069));
                            if(!native27069&&!compact27069)distance27069=min(distance27069,float(d27069));
                        }
                    }
                    m*=smoothstep(0.,8.,distance27069);
                }
                oShortLayer=vec4(shortRgb,m);
            }else{
                oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.):vec4(shortRgb,m);
            }
        """.trimIndent())
        text=replaceOnce(text,"min(min(phase.x,phase.y),min(phase.z,phase.w)));", """
            ((m<1. && min(min(phase.x,phase.y),min(phase.z,phase.w))>=1.)?1.:
                min(min(min(phase.x,phase.y),min(phase.z,phase.w)),254./255.)));
        """.trimIndent())
        text
    }
    // SHORT samples all four same-CFA lattices at the identical physical output
    // point. One common native-tap headroom weight protects chromaticity. The
    // NORMAL Sabre RBF and the calibrated LONG gather are untouched.
    val fullHdrGather27040 = """
        #version 300 es
        precision highp float; precision highp int; precision highp sampler2D;
        uniform sampler2D uExtractedBayer,uFlow,uRejection;
        uniform vec4 uFlowScaleOffset,uGains,uBlackLevelsTimesGains,uNativeClipStart,uNativeClipEnd,uFrameBorderPadded;
        uniform ivec2 uExtractedSize,uOutputSize;
        uniform int uCfaPattern;
        layout(location=0) out vec4 oColorAndRWeight;
        layout(location=1) out vec2 oWeightsGb;
        void main(){oColorAndRWeight=vec4(0);oWeightsGb=vec2(0);
            vec2 uv=gl_FragCoord.xy/vec2(uOutputSize);
            float weight=texture(uRejection,uv).r;
            if(weight<=0.)return;
            vec2 f=texture(uFlow,uv*uFlowScaleOffset.xy+uFlowScaleOffset.zw).xy;
            if(any(isnan(f))||any(isinf(f))||length(f*vec2(uOutputSize))>28.01)return;
            vec2 q=uv+f,margin=max(uFrameBorderPadded.xy,2./vec2(uOutputSize));
            if(any(lessThan(q,margin))||any(greaterThan(q,vec2(1)-margin)))return;
            vec4 value=vec4(0);float tapSupport27044=1.;
            for(int c=0;c<4;c++){
                int phase=c^uCfaPattern;vec2 origin=vec2(float(phase&1),float(phase>>1));
                vec2 pos=(q*vec2(uOutputSize)-origin-.5)*.5;
                ivec2 a=ivec2(floor(pos));vec2 t=fract(pos);
                if(any(lessThan(a,ivec2(0)))||any(greaterThanEqual(a+ivec2(1),uExtractedSize)))return;
                float z00=texelFetch(uExtractedBayer,a,0)[phase],z10=texelFetch(uExtractedBayer,a+ivec2(1,0),0)[phase];
                float z01=texelFetch(uExtractedBayer,a+ivec2(0,1),0)[phase],z11=texelFetch(uExtractedBayer,a+ivec2(1,1),0)[phase];
                float top=z00;if(t.x>0.)top=max(top,z10);if(t.y>0.)top=max(top,z01);if(t.x*t.y>0.)top=max(top,z11);
                tapSupport27044=min(tapSupport27044,1.-smoothstep(uNativeClipStart[c],uNativeClipEnd[c],top));
                float z=mix(mix(z00,z10,t.x),mix(z01,z11,t.x),t.y);
                value[c]=max(z*uGains[c]+uBlackLevelsTimesGains[c],0.);
            }
            weight=min(weight,tapSupport27044);
            vec3 rgb=vec3(value.r,.5*(value.g+value.b),value.a);
            if(any(isnan(rgb))||any(isinf(rgb))||weight<=0.)return;
            oColorAndRWeight=vec4(rgb*weight,weight);oWeightsGb=vec2(weight);
        }
    """.trimIndent()

}
