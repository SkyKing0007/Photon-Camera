from pathlib import Path
import tempfile,subprocess
R=Path(__file__).resolve().parent;P=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
with tempfile.TemporaryDirectory() as td:
 t=Path(td);(t/'Test.kt').write_text('''package com.hinnka.mycamera.processor.experimentc.original129.processor
import com.hinnka.mycamera.processor.experimentc.original129.raw.MgcRawMaxDenoiseTuning
import com.hinnka.mycamera.processor.experimentc.original129.raw.MgcSharpenCurveBuilder
import kotlin.math.abs
fun main(){
 val S=PhotonSensorSizeGroup.SMALL;val M=PhotonSensorSizeGroup.MEDIUM;val L=PhotonSensorSizeGroup.LARGE
 check(PhotonSensorSizeGroup.forCapture(5f,7.99f)==S);check(PhotonSensorSizeGroup.forCapture(5f,8f)==M)
 check(PhotonSensorSizeGroup.forCapture(9f,9.99f)==M);check(PhotonSensorSizeGroup.forCapture(9f,10f)==L)
 for (x in listOf(0f,-1f,Float.NaN,Float.POSITIVE_INFINITY)) check(PhotonSensorSizeGroup.forCapture(x,10f)==L)
 val f=MgcSabreMergedNoiseModel.Frame(FloatArray(3){.001f},FloatArray(3){.002f})
 for(group in PhotonSensorSizeGroup.entries){
  for(snr in listOf(0f,.5f,2.25f,4f,7f,10f,20f)){
   val expected=when(snr){0f->.8f;.5f->1.6f;2.25f->1.7f;4f->2f;7f->1.85f;else->.7f}
   val corr=MgcSabreMergedNoiseModel.snrCorrection(snr,group);check(abs(corr-expected)<1e-6f)
   val o=MgcSabreMergedNoiseModel.merge(List(4){f},snr,1f,group)
   check(abs(o.read[0]-.001f/4f*expected*group.spectrumScale*group.spectrumScale)<1e-8f)
   check(o.correlation.all{it==1f})
  }
  val chroma=MgcRawMaxDenoiseTuning.chromaAtSnr27019(4f,group)
  check(chroma.strength[0]==5f*group.fineChromaScale && chroma.strength[4]==2.5f*group.coarseChromaScale)
  for(snr in 0..100){
   val l=MgcRawMaxDenoiseTuning.sabreAtSnr27019(snr.toFloat(),group)
   check(l.strength.size==5 && l.strength.all{it.isFinite()&&it>=0} && l.revert.all{it==0f} && l.outlier.all{it==0f})
   val c=MgcRawMaxDenoiseTuning.chromaAtSnr27019(snr.toFloat(),group);check(c.strength.all{it.isFinite()&&it>=0})
   val tuning=PhotonSharpenTuning.PHOTO_27007.copy(sensorSizeGroup27019=group)
   val p=MgcSharpenCurveBuilder.build(snr.toFloat(),tuning).points
   val old=MgcSharpenCurveBuilder.build(snr.toFloat(),tuning.copy(sensorSizeGroup27019=null)).points
   val zero=MgcSharpenCurveBuilder.build(snr.toFloat(),tuning,0f).points
   check(p.size==84 && p.all{it.isFinite()} && zero.take(54).all{it==0f});check(p.drop(54)==old.drop(54))
  }
 }
 check(abs(MgcSabreMergedNoiseModel.snrCorrection(4f)-1f)<1e-6f)
 println("PASS actual Kotlin LMv2 sensor boundaries/fallback, noise scaling, 303 SNR denoise/sharpen fixtures, zero response and preserved legacy third band")
}
''')
 paths=['processor/PhotonSensorSizeGroup.kt','processor/MgcSabreMergedNoiseModel.kt','processor/PhotonSharpenTuning.kt','raw/MgcRawMaxDenoiseTuning.kt','raw/MgcSharpenCurveBuilder.kt']
 subprocess.run(['kotlinc',*[str(P/p) for p in paths],str(t/'Test.kt'),'-include-runtime','-d',str(t/'test.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'test.jar')],check=True)
