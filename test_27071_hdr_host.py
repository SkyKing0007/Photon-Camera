from pathlib import Path
import tempfile, subprocess, math, re
R=Path(__file__).resolve().parent
raw=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
src=(raw/'Iris27028SdrPolicy.kt').read_text()
fn=src[src.index('    fun broadExposureField27067('):src.index('    // A scene-referred,')]
with tempfile.TemporaryDirectory(prefix='27071-field-') as td:
 t=Path(td);p=t/'Host.kt';p.write_text(fn+"""
fun main(){
 val w=96;val h=64
 check(broadExposureField27067(FloatArray(w*h){2f},w,h)==null)
 check(broadExposureField27067(FloatArray(w*h){if(it==0)Float.NaN else 2f},w,h)==null)
 check(broadExposureField27067(FloatArray(w*h){2f},w,h+1)==null)
 val a=FloatArray(w*h){i -> if(i%w in 44..47)4f else 1f}
 val saved=a.copyOf();val b=checkNotNull(broadExposureField27067(a,w,h))
 check(a.contentEquals(saved));check(b.all{it.isFinite()&&it in 1f..4f})
 check(kotlin.math.abs(a.average()-b.average())<1e-6)
 check(b.maxOrNull()!!<2f)
 check((1 until w).maxOf{kotlin.math.abs(b[it]-b[it-1])}<.15f)
 val edge=FloatArray(w*h){i -> if(i%w<4)4f else 1f}
 val e=checkNotNull(broadExposureField27067(edge,w,h))
 check(kotlin.math.abs(edge.average()-e.average())<1e-6)
 val trans=FloatArray(w*h){i -> a[(h-1-i/w)*w+(w-1-i%w)]}
 val tr=checkNotNull(broadExposureField27067(trans,w,h))
 check(b.indices.all{kotlin.math.abs(b[it]-tr[b.lastIndex-it])<1e-6})
 println("PASS exact Kotlin spatial map: uniform, invalid, nonmutation, positive bounded gain, mean preservation, fine stripe attenuation, reflected boundary and orientation")
}
""");subprocess.run(['kotlinc',str(p),'-include-runtime','-d',str(t/'host.jar')],check=True);subprocess.run(['java','-jar',str(t/'host.jar')],check=True)
