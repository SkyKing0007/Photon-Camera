#!/usr/bin/env python3
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
engine=next((R/'app/src/main/java').rglob('Iris26975CPinnedDonorProEngine.kt')).read_text()
fn=engine[engine.index('internal fun iris27068ProfileBaselineExposure('):engine.index('/**\n * Original Pro Mode pipeline, C-only.')]
base=next((R/'app/src/main/java').rglob('DngBaselineExposure.kt'))
with tempfile.TemporaryDirectory(prefix='27068-exposure-') as d:
 t=Path(d);host=t/'Host.kt';host.write_text('import com.hinnka.mycamera.processor.experimentc.original129.raw.DngBaselineExposure\n'+fn+"""
fun main() {
 var cases=0
 for (boost in listOf(null,-1,0,1,50,100,200,411,417,800,Int.MAX_VALUE)) {
  for (range in listOf(null,0f,1f,2.5f,4f)) {
   for (shorts in listOf(0,1,2)) for (applied in listOf(false,true)) {
    val expected=range?.takeIf { shorts==0 || applied }
    val photo=iris27068ProfileBaselineExposure(true,range,shorts,applied,boost)
    check(photo==(expected?:0f)); check(photo!=null)
    val night=iris27068ProfileBaselineExposure(false,range,shorts,applied,boost)
    val oldNight=expected?.plus(boost?.takeIf { it>0 }?.let { kotlin.math.log2(it/100f) }?:0f)
    check(night==oldNight)
    cases+=2
   }
  }
 }
 for (boost in listOf(411,417,100,null)) {
  val ev=checkNotNull(iris27068ProfileBaselineExposure(true,null,0,false,boost))
  check(DngBaselineExposure.exactGain(ev)==1f)
  check(DngBaselineExposure.resolveCaptureBaseline(ev,null)==0f)
 }
 val restored=checkNotNull(iris27068ProfileBaselineExposure(true,3f,1,true,417))
 check(DngBaselineExposure.exactGain(restored)==8f)
 println("PASS $cases actual Kotlin Photo/Night baseline cases; recorded 411/417/100% and missing HAL boost neutral; accepted SHORT range restored")
}
""")
 subprocess.run(['kotlinc',str(host),str(base),'-include-runtime','-d',str(t/'host.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'host.jar')],check=True)
