import pathlib,subprocess,tempfile
R=pathlib.Path(__file__).resolve().parent
p=next((R/'app').rglob('Iris27024StageDump.kt'))
s=p.read_text();body=s[s.index('    fun rendererBitmaps27085('):s.index('    fun bitmap(name:String,value:Bitmap)')]
# Stub only boundary APIs; compile actual implementation and exercise behavior.
src='''class Bitmap { var recycled=false;fun recycle(){check(!recycled);recycled=true} }
object EGL14 { val EGL_NO_CONTEXT=0;var context=1;fun eglGetCurrentContext()=context }
class Sink {
 val manifest=ArrayList<String>()
 val copies=ArrayList<Pair<String,Bitmap>>()
 fun bitmap(name:String,value:Bitmap){check(!value.recycled);copies.add(name to value)}
'''+body+'''
}
fun main(){
 val sink=Sink();var n=0
 val names=listOf("renderer_hdr_reference","aligned_hdr_reference")
 val bitmap=Bitmap()
 sink.rendererBitmaps27085(names,2048,2048){n++;bitmap}
 check(n==1 && bitmap.recycled && sink.copies.map{it.first}==names && sink.copies.all{it.second===bitmap})
 val large=Sink();large.rendererBitmaps27085(names,4096,3072){n++;error("unnecessary full-size read")}
 check(n==1 && large.copies.isEmpty() && large.manifest.size==2 && large.manifest.all{it.contains("memory limit")})
 val failed=Sink();failed.rendererBitmaps27085(names,100,100){null}
 check(failed.manifest.size==2 && failed.copies.isEmpty())
 failed.rendererBitmaps27085(names,100,100){error("read failure")}
 check(failed.manifest.size==4)
 failed.rendererBitmaps27085(names,100,100){throw OutOfMemoryError()}
 check(failed.manifest.size==6)
 val cancel=runCatching{failed.rendererBitmaps27085(names,100,100){throw kotlinx.coroutines.CancellationException("cancel")}}
 check(cancel.exceptionOrNull() is kotlinx.coroutines.CancellationException)
 EGL14.context=0
 check(runCatching{failed.rendererBitmaps27085(names,100,100){null}}.exceptionOrNull() is IllegalStateException)
 // A subsequent capture uses independent state; no raster lease or alias crosses shutters.
 EGL14.context=1;val next=Sink();val b=Bitmap()
 next.rendererBitmaps27085(listOf("renderer_sdr"),100,100){b}
 check(next.copies.single().second===b && b.recycled && next.manifest.isEmpty())
 println("PASS actual Kotlin dump witness: one HDR read/two names, FP16 cap, failure/cancel/context loss, recycle, next capture")
}
'''
with tempfile.TemporaryDirectory() as td:
 d=pathlib.Path(td);(d/'Test.kt').write_text(src);(d/'Cancel.kt').write_text('package kotlinx.coroutines\ntypealias CancellationException=java.util.concurrent.CancellationException\n')
 subprocess.run(['kotlinc',str(d/'Test.kt'),str(d/'Cancel.kt'),'-include-runtime','-d',str(d/'test.jar')],check=True)
 subprocess.run(['java','-jar',str(d/'test.jar')],check=True)
