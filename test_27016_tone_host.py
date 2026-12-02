#!/usr/bin/env python3
# Compile the production planner's actual pure Kotlin source, no duplicate algorithm.
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent
p=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26978CFinalOutput.kt'
s=p.read_text();start=s.index('    private val toneInput27001');end=s.index('    private val decodeTable27002')
code='object Plan {\n'+s[start:end]+'\n}\n'+r'''
fun main() {
    fun sample(vararg bins: Pair<Int,Int>): ByteArray {
        check(bins.sumOf { it.second } == 9216)
        val a=ByteArray(9216*4); var p=0
        for ((code,n) in bins) repeat(n) { for(i in 0..2) a[p+i]=code.toByte(); a[p+3]=255.toByte();p+=4 }
        return a
    }
    val legacy=Plan.photoToneCurve27011(0f)
    val bright=sample(13 to 1024,40 to 4500,83 to 2600,174 to 1092)
    val high=Plan.planTone27013(bright,1f,legacy)
    check(high.hdrBalance27016>.9f) { high.evidence }
    for(a in listOf(sample(12 to 9216),sample(110 to 9216),sample(20 to 9200,255 to 16),sample(160 to 8000,230 to 1216))) {
        check(Plan.planTone27013(a,1f,legacy).hdrBalance27016==0f)
    }
    check(Plan.planTone27013(bright,0f,legacy).hdrBalance27016==0f)
    check(Plan.planTone27013(null,1f,legacy).hdrBalance27016==0f)
    val low=Plan.planTone27013(bright,.25f,legacy)
    check(kotlin.math.abs(low.hdrBalance27016-high.hdrBalance27016*.25f)<1e-6f)
    for (shadows in listOf(-1f,-.5f,0f,.5f,1f)) for (n in 0..100) {
        val p=Plan.planTone27013(bright,n/100f,Plan.photoToneCurve27011(shadows))
        check(p.hdrBalance27016 in 0f..1f)
        check(p.target.indices.drop(1).all { p.target[it]>=p.target[it-1] })
        check(p.target[0]==p.baseline[0] && p.target.last()==p.baseline.last())
    }
    println("PASS 505 production Kotlin planner combinations; strong backlit scene, low-key, isolated specular, bright scene, guard, shadow slider and monotone target")
}
'''
with tempfile.TemporaryDirectory() as td:
 t=Path(td);(t/'Plan.kt').write_text(code);subprocess.run(['kotlinc',str(t/'Plan.kt'),'-include-runtime','-d',str(t/'plan.jar')],check=True);subprocess.run(['java','-jar',str(t/'plan.jar')],check=True)
