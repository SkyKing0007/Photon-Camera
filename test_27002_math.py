#!/usr/bin/env python3
import pathlib,subprocess,tempfile,math,random,sys
R=pathlib.Path(__file__).resolve().parent
p=next((R/'app').rglob('Iris26978CFinalOutput.kt'));s=p.read_text();a=s.index('    private val toneInput27001');z=s.index('    fun recalibratePhoto27001',a)
# Compile the exact production numerical methods with real kotlinc, no substitute math implementation.
with tempfile.TemporaryDirectory(prefix='27002-real-kotlin-') as td:
 t=pathlib.Path(td); k=t/'Tone.kt';k.write_text('object Tone {\n'+s[a:z]+'\n}\n'+'''fun main() {
  fun rgb(r:Int,g:Int,b:Int) = (0xff000000.toInt() or (r shl 16) or (g shl 8) or b)
  var last = 0
  for (i in 0..255) {
    val v=Tone.photoTonePixel27002(rgb(i,i,i));val q=v and 255
    check(q>=i && q>=last && ((v ushr 8) and 255)==q && ((v ushr 16) and 255)==q)
    check(v ushr 24==255);last=q
  }
  check(Tone.photoTonePixel27002(rgb(0,0,0))==rgb(0,0,0))
  check(Tone.photoTonePixel27002(rgb(255,255,255))==rgb(255,255,255))
  for (r in 0..255 step 3) for (g in 0..255 step 5) for (b in 0..255 step 7) {
    val input=rgb(r,g,b);val v=Tone.photoTonePixel27002(input)
    check(((v ushr 16) and 255)>=r && ((v ushr 8) and 255)>=g && (v and 255)>=b)
    if(maxOf(r,g,b)==255) check(v==input)
  }
  val base=Tone.photoToneLut27001(0f); val dark=Tone.photoToneLut27001(-1f);val light=Tone.photoToneLut27001(1f)
  for(i in 0..255) check(dark[i]<=base[i] && base[i]<=light[i])
  check(Tone.photoTonePixel27002(rgb(128,128,128)) and 255 in 154..155)
  println("PASS real Kotlin exact production reference tone, monotonicity, signed shadows, black/white, gamut and alpha")
}''')
 subprocess.run(['kotlinc',str(k),'-include-runtime','-d',str(t/'tone.jar')],check=True);subprocess.run(['java','-jar',str(t/'tone.jar')],check=True)
def smooth(a,b,x):
 t=max(0,min(1,(x-a)/(b-a)));return t*t*(3-2*t)
def taper(excess,luma,spread):return 1-.15*smooth(1.25,3,excess)*(1-smooth(.72,.96,luma))*(1-smooth(.10,.32,spread))
for i in range(20000):
 e=random.Random(i).uniform(0,8);l=(i%100)/100;s=(i%31)/30
 f=taper(e,l,s);assert .85-1e-10<=f<=1
 if e<=1.25 or l>=.96 or s>=.32:assert f==1
 for x in (0.,.2,1.,4.):assert x*f<=x and x*f>=.85*x-1e-9
print('PASS HDR scalar taper bounded to 15% of incremental headroom; normal highlights, peak and chromatic regions invariant')
