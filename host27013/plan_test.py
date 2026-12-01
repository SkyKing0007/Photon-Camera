from pathlib import Path
import subprocess, json
from PIL import Image, ImageOps
import numpy as np
root=Path(__file__).resolve().parents[1]; t=root/'tests'; q=next((root/'candidate/app').rglob('Iris26978CFinalOutput.kt')).read_text()
# Exact production functions, not rewritten copies.
a=q[q.index('    private val toneInput27001'):q.index('    private val decodeTable27002')]
(t/'ActualTone27013.kt').write_text('internal object ActualTone27013 {\n'+a+'\n}\n'+'''fun main(args:Array<String>) {
 val lines=mutableListOf<String>(); var n=0
 for(file in args.drop(1)) {
  val sample=java.io.File(file).readBytes();val name=java.io.File(file).nameWithoutExtension
  for(sh in listOf(-1f,-.5f,0f,.5f,1f)) for(st in listOf(0f,.25f,.5f,.75f,1f)) {
   val legacy=ActualTone27013.photoToneCurve27011(sh)
   val p=ActualTone27013.planTone27013(sample,st,legacy)
   check(p.target[0]==0f && p.baseline[0]==0f && p.target.all{it.isFinite()&&it in 0f..1f})
   check((1..255).all { p.target[it]>=p.target[it-1] })
   check((0..255).all { i -> if(p.baseline[i]<=.045f||p.baseline[i]>=.94f) p.target[i]==p.baseline[i] else true })
   if(st==0f) check(p.weight==0f && p.target.contentEquals(p.baseline))
   if(st==1f && sh==0f) println("$name: ${p.evidence}")
   lines.add(listOf(name,sh,st,p.weight,p.wide).joinToString(" ")+" "+legacy.joinToString(" ")+" "+p.baseline.joinToString(" ")+" "+p.target.joinToString(" "));n++
  }
  val legacy=ActualTone27013.photoToneCurve27011(0f)
  check(ActualTone27013.planTone27013(null,1f,legacy).weight==0f)
  check(ActualTone27013.planTone27013(ByteArray(4),1f,legacy).weight==0f)
 }
 for(q in listOf(0,1,4,10,20,50,100,150,250,255)) {
   val a=ByteArray(96*96*4){if(it%4==3) 255.toByte() else q.toByte()};check(ActualTone27013.planTone27013(a,1f,ActualTone27013.photoToneCurve27011(0f)).weight==0f)
 }
 java.io.File(args[0]).writeText(lines.joinToString("\\n")); println("PASS $n actual Kotlin plans and ten out-of-support flat-field cases, finite monotone neutral tables, protected toe/white, low-light guard")
}
''')
files=[]
for p in sorted((root/'refs').glob('IMG*.jpg')):
 a=np.array(ImageOps.exif_transpose(Image.open(p)).convert('RGB'));h,w=a.shape[:2]; ix=((np.arange(96)+.5)*w/96).astype(int);iy=((np.arange(96)+.5)*h/96).astype(int);v=a[iy[:,None],ix[None,:],:];f=t/(p.stem+'.rgba');f.write_bytes(np.concatenate([v,np.full((96,96,1),255,dtype=np.uint8)],axis=2).tobytes());files.append(str(f))
subprocess.run(['kotlinc','-Xjdk-release=17',str(t/'ActualTone27013.kt'),'-include-runtime','-d',str(t/'tone.jar')],check=True)
subprocess.run(['java','-jar',str(t/'tone.jar'),str(t/'plans.txt'),*files],check=True)
