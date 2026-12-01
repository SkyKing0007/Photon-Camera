from pathlib import Path
import subprocess,re
root=Path(__file__).resolve().parents[1]; t=root/'tests'; k=root/'candidate/app/src/main/java/com/hinnka/mycamera/processor/experimentc'; s=(k/'original129/raw/RawSceneExposureEstimator.kt').read_text(); q=(k/'Iris26978CFinalOutput.kt').read_text()
def part(a,b):return s[s.index(a):s.index(b,s.index(a))]
code=part('internal data class RawSceneLinearFrame','/** Pure scene-coordinate')+'\ninternal object RawSceneExposureDeviceLimits { const val MIN_TET_MS=0.04f }\ninternal object RawSceneExposureMath {\n'
for n in ('MAX_POST_CAPTURE_GAIN','MAX_OVERALL_GAIN','HDR_RATIO_LIMIT_SHORT_POWER','MODEL_LINEAR_GAIN_EPSILON','HIGHLIGHT_CLIP_LEVEL','HIGHLIGHT_PRESERVATION_RATIO_FLOOR'):
 code+=re.search(r'^    (?:private )?const val '+n+r' = .*$',s,re.M)[0]+'\n'
code+=part('    fun resolveMgcShotRange(', '    fun writeCombinedModelInput(')+part('    fun modelLogGainToLinear(', '    /**\n     * Reproduces the extra state transition')+part('    internal fun renderingGain27011(', '    fun fractionPixelsClippedAtTet(')+part('    fun finalizeAeResults(', '    private data class RawClippingMeasurement(')+part('    private fun validTetRange(', '/** Device-independent, capture-side')
code+='\ninternal object Tone {\n'+q[q.index('    private val toneInput27001'):q.index('    // 27002:')]+ '\n}\n'
code+='''fun main(args: Array<String>) {
 val legacy=102f/64f
 val shot=checkNotNull(RawSceneExposureMath.resolveMgcShotRange(70f,64f));check(shot.maxTetMs==7140f && shot.maxSource==RawSceneExposureShotMaxSource.MAX_OVERALL_GAIN)
 val ideal=20.241905f;val geo=0.003392837f;val snr=4.2522254f
 fun gain(signal:Float=geo,confidence:Float?=snr,rawPeak:Float=.02f,rgbPeak:Float=.04f,evidence:Boolean=true,request:Float=ideal)=RawSceneExposureMath.renderingGain27011(legacy,request,signal,confidence,rawPeak,rgbPeak,evidence)
 val corrected=gain();check(corrected in 8f..ideal);check(gain(.064f)==legacy);check(gain(rawPeak=.8f)==legacy);check(gain(confidence=null)==legacy);check(gain(confidence=Float.NaN)==legacy);check(gain(evidence=false)==legacy);check(gain(request=1f)==legacy)
 val b=RawSceneExposureBranches(kotlin.math.ln(30.218596f),kotlin.math.ln(ideal),kotlin.math.ln(31.843584f));val f=RawSceneLinearFrame(2,2,floatArrayOf(.003f,.004f,.002f,.005f,.008f,.003f,.02f,.04f,.01f,.001f,.002f,.003f),RawSceneAERawStats(1,1,2,2,FloatArray(4){.02f},true,floatArrayOf(0f,0f,1f,1f),0));val finalization=RawSceneExposureFinalization(shot.minTetMs,shot.maxTetMs,maxHdrRatio=9.8f)
 val old=checkNotNull(RawSceneExposureMath.finalizeAeResults(f,4480f,b,finalization));val revised=checkNotNull(RawSceneExposureMath.finalizeAeResults(f,4480f,b,finalization.copy(shotMaxTetMs=4480f*corrected)));check(old.finalGain==legacy && revised.finalGain>old.finalGain && revised.finalClippedFraction==0f && RawSceneExposureMath.clippedFraction(f,revised.finalLongGain)==0f)
 println("PASS actual Kotlin gain/finalizer: logged inputs with SYNTHETIC peak samples legacy=${old.finalGain} revised=${revised.finalGain}; not captured RAW replay")
 var count=0
 for (peak in listOf(.001f,.005f,.02f,.04f,.1f,.3f,.6f,.98f)) for (sig in listOf(.0001f,.001f,.0034f,.01f,.03f,.064f,.1f)) {var last=legacy;for (i in 0..100){val v=gain(sig,i*.1f,peak,peak);check(v.isFinite() && v>=legacy && v<=maxOf(legacy,minOf(ideal,.98f/peak)) && v+1e-5f>=last);last=v;count++}}
 println("PASS $count measured-SNR/headroom/darkness policy cases; missing sensor, invalid SNR, bright signal and saturated peak preserve legacy")
 val lines=mutableListOf<String>();for(sh in listOf(-1f,-.5f,0f,.5f,1f)){val y=Tone.photoToneCurve27011(sh);check(y.size==256 && y[0]==0f && y.all{it.isFinite()&&it in 0f..1f} && (1..255).all{y[it]>=y[it-1]});lines.add("new $sh "+y.joinToString(" "));lines.add("old $sh "+Tone.photoToneLut27001(sh).joinToString(" "))};java.io.File(args[0]).writeText(lines.joinToString("\\n"));println("PASS actual 5 floating-point user Shadows LUTs and inherited legacy LUTs")
}
'''
(t/'ActualMath27011.kt').write_text(code);subprocess.run(['kotlinc','-Xjdk-release=17',str(t/'ActualMath27011.kt'),'-include-runtime','-d',str(t/'math.jar')],check=True);subprocess.run(['java','-jar',str(t/'math.jar'),str(t/'tone_luts.txt')],check=True)
