from pathlib import Path
import tempfile,subprocess,math
R=Path(__file__).resolve().parent
s=(R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26978CFinalOutput.kt').read_text()
body=s[s.index('    private val toneInput27001'):s.index('    fun recalibratePhoto27001')]
code=body+'''
fun main(){
 val base=photoToneLut27001(0f)
 check(toneInput27001.zip(toneOutput27001).all{(x,y)->base[x]==y})
 for(i in -100..100){
  val x=photoToneLut27001(i/100f)
  check(x[0]==0 && x.drop(1).all{it in 1..255})
  check(x.asList().zipWithNext().all{(a,b)->a<=b})
  if(i<0) check(x.indices.all{x[it]<=base[it]})
  if(i>0) check(x.indices.all{x[it]>=base[it]})
 }
 check(photoToneLut27001(-1f)[64]<base[64] && photoToneLut27001(1f)[64]>base[64])
 for(bad in listOf(Float.NaN,Float.POSITIVE_INFINITY,-1.01f,1.01f)) check(runCatching{photoToneLut27001(bad)}.isFailure)
 println("PASS actual Kotlin tone LUT 201 signed settings x 256 codes; endpoints, monotonicity, ordering, invalid input and reference knots")
}
'''
with tempfile.TemporaryDirectory() as td:
 p=Path(td);(p/'Math.kt').write_text(code)
 subprocess.run(['kotlinc',str(p/'Math.kt'),'-include-runtime','-d',str(p/'math.jar')],check=True)
 subprocess.run(['java','-jar',str(p/'math.jar')],check=True)
# Scalar reproduction of exact new shader algebra; cap means exact delta only where representable.
for original in [0.,.1,.4,.5,.8,1.]:
 for new in [0.,.05,.3,.7,1.]:
  for excess in [0.,.1,.5,1.,8.]:
   def smooth(a,b,x):t=min(1,max(0,(x-a)/(b-a)));return t*t*(3-2*t)
   for strength in [.25,1.,2.]:
    cap=4.;offset=1/64;weighted=excess/(original+offset)*strength;ratio=1+smooth(.4,.8,original)*smooth(0,.5,excess)*cap*weighted/(cap*(1+strength)+weighted)
    delta=(ratio-1)*(original+offset);newratio=min(1+cap,1+delta/(new+offset));assert 1<=newratio<=1+cap
    assert abs((newratio-1)*(new+offset)-min(delta,cap*(new+offset)))<1e-10
    if original<=.4 or excess==0:assert newratio==1
print('PASS scalar HDR headroom 450 cases, unity dark/mid and no-excess cases, cap/offset conservation')
