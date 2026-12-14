#!/usr/bin/env python3
import pathlib, tempfile, subprocess
R=pathlib.Path(__file__).resolve().parent
sel=next((R/'app/src/main/java').rglob('GlesMgcRawBaseFrameSelector.kt')).read_text()
block=sel[sel.index('                val sorted=normalIndices.sortedBy'):sel.index('                PLog.i(TAG,"IRIS_27066_NORMAL_ADMISSION')]
policy=next((R/'app/src/main/java').rglob('Iris27062CSnapshotPolicy.java'))
code='''data class Frame(val sensorTimestampNs:Long)
data class Measurement(val sharpnessScore:Double,val sqrGradientSum:Double,val noiseCorrectionTerm:Double,val sampleCount:Int)
fun select(frames:List<Frame>,anchor:Int,blur:Set<Int> = emptySet(),missing:Set<Int> = emptySet()):List<Int>{
 val normalIndices=frames.indices.toList()
 fun measureFrames(frames:List<Frame>,indices:List<Int>):Map<Int,Measurement>{
  check(indices.all{it in frames.indices});return indices.filterNot{it in missing}.associateWith{if(it in blur)Measurement(1.0,3.0,1.0,2000)else Measurement(10.0,10.0,1.0,2000)}
 }
'''+block+'''
 return candidates
}
fun main(){
 val a=10000000000L;val m=1000000L
 for(gap in listOf(607,641,1370,2000)){
  val frames=listOf(Frame(a))+(0 until 14).map{Frame(a+(gap+it*33)*m)}
  check(select(frames,0)==(0 until 15).toList())
  check(select(frames,0,setOf(1,7))==(0 until 15).filterNot{it in setOf(1,7)})
  check(select(frames,0,missing=setOf(2)).contains(2))
 }
 check(select(listOf(Frame(a-33*m),Frame(a),Frame(a+607*m),Frame(a+607*m),Frame(0),Frame(a)),1)==listOf(1,0,2))
 check(select(listOf(Frame(a)),0)==listOf(0))
 println("PASS actual Kotlin frozen-anchor donor selection: delayed bursts, severe blur, inconclusive measurements, duplicate/invalid timestamps and single-frame fallback")
}
'''
with tempfile.TemporaryDirectory(prefix='27066-selector-') as temp:
 t=pathlib.Path(temp);(t/'Selector.kt').write_text(code);classes=t/'classes';classes.mkdir()
 subprocess.run(['javac','--release','17','-d',str(classes),str(policy)],check=True)
 subprocess.run(['kotlinc',str(t/'Selector.kt'),'-classpath',str(classes),'-include-runtime','-d',str(t/'selector.jar')],check=True)
 subprocess.run(['java','-cp',str(t/'selector.jar')+':'+str(classes),'SelectorKt'],check=True)
