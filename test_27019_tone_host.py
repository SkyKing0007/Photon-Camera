#!/usr/bin/env python3
# Compile and execute the actual production Kotlin planner, not duplicated math.
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
s=(R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26978CFinalOutput.kt').read_text();start=s.index('    private val toneInput27001');end=s.index('    private val decodeTable27002')
code='object Plan {\n'+s[start:end]+'\n}\n'+r'''
fun main() {
    fun sample(vararg bins: Pair<Int,Int>): ByteArray {
        check(bins.sumOf { it.second } == 9216)
        val a=ByteArray(9216*4); var p=0
        for ((code,n) in bins) repeat(n) { for(i in 0..2) a[p+i]=code.toByte(); a[p+3]=255.toByte();p+=4 }
        return a
    }
    val legacy=Plan.photoToneCurve27011(0f)
    // Quantized measured p10/p50/p90/p95 of the three logged 27016 scenes.
    // The full histograms are unavailable; these are explicitly synthetic percentile fixtures.
    val fixtures=listOf(intArrayOf(18,81,142,166),intArrayOf(21,59,141,169),intArrayOf(19,55,145,173))
    for (f in fixtures) {
        val a=sample(f[0] to 1100,f[1] to 3800,f[2] to 3450,f[3] to 500,240 to 366)
        val p=Plan.planTone27013(a,1f,legacy)
        check(p.hdrBalance27016==1f) { p.evidence };check(p.weight==0f)
        println("PASS measured percentile fixture: ${p.evidence}")
    }
    for(m in 45..140) {
        val a=sample(18 to 1100,m to 3800,145 to 3450,170 to 500,240 to 366)
        check(Plan.planTone27013(a,1f,legacy).hdrBalance27016==1f)
    }
    for (a in listOf(sample(12 to 9216),sample(110 to 9216),sample(20 to 9200,255 to 16),sample(160 to 8000,230 to 1216))) {
        check(Plan.planTone27013(a,1f,legacy).hdrBalance27016==0f)
    }
    val wide=sample(18 to 1100,81 to 3800,142 to 3450,166 to 500,240 to 366)
    check(Plan.planTone27013(wide,0f,legacy).hdrBalance27016==0f)
    check(Plan.planTone27013(null,1f,legacy).hdrBalance27016==0f)
    for (shadows in listOf(-1f,-.5f,0f,.5f,1f)) for (n in 0..100) {
        val p=Plan.planTone27013(wide,n/100f,Plan.photoToneCurve27011(shadows))
        check(p.hdrBalance27016 in 0f..1f)
        check(kotlin.math.abs(p.hdrBalance27016-n/100f)<1e-6f)
        check(p.target.indices.drop(1).all { p.target[it]>=p.target[it-1] })
        check(p.target[0]==p.baseline[0] && p.target.last()==p.baseline.last())
    }
    println("PASS 505 shadow/strength combinations, 96 median sweep values, narrow-range guards; no median or bright-area suppression of broad-span midtone correction")
}
'''
with tempfile.TemporaryDirectory() as td:
 t=Path(td);(t/'Plan.kt').write_text(code);subprocess.run(['kotlinc',str(t/'Plan.kt'),'-include-runtime','-d',str(t/'plan.jar')],check=True);subprocess.run(['java','-jar',str(t/'plan.jar')],check=True)
