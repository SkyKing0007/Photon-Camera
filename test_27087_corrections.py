#!/usr/bin/env python3
"""Exact runtime source guard and actual Kotlin low-light arithmetic checks."""
import pathlib,sys,tempfile,subprocess
R=pathlib.Path(__file__).resolve().parent
def read(n):return next((R/'app/src').rglob(n)).read_text()
def source_checks():
 raw=read('RawDemosaicProcessor.kt');srgb=read('RawSrgbPass.kt')
 stack=read('Iris26998GlesMgcRawSpatialStacker.kt');aux=read('Iris27020SabreAuxiliaryShaders.kt')
 assert 'citrus27087 = metadata.sdrPgtmGuard27028 && !metadata.sceneHasFace &&' in raw
 assert 'colorEngine == RawRenderingEngine.AdobeCurve' in raw
 assert 'val citrus27087: Boolean = false' in srgb
 assert srgb.count('if (uCitrus27087 != 0) color = citrus27087(color);')==1
 assert 'coverageCoherence27087' in aux
 assert 'if(gainCount27020>0 && counts[2]>0L)' in stack
 assert 'gainCount27020=0' in stack and 'counts[0]=0L' in stack
 assert 'if(counts[1]>0L)drawCombine27087()' in stack
 assert 'lowLightStrength27087' in raw and 'globalExposureCurve27085(gains, sdrLowLight27087)' in read('DngProfileGainTableMap.kt')
 print('PASS exact LONG veto, independent SHORT redraw, capture-local low-light and guarded citrus runtime routing')
source_checks()
if sys.argv[1:]==['--source-only']:sys.exit(0)
assert not sys.argv[1:]
s=read('Iris27028SdrPolicy.kt')
fn=s[s.index('    fun lowLightStrength27087('):s.index('    // A scene-referred,')]
with tempfile.TemporaryDirectory(prefix='27087-lowlight-') as td:
 t=pathlib.Path(td);p=t/'Host.kt'
 p.write_text(fn+"""
fun main(){
 val dark=FloatArray(64*64*3){.025f}
 val saved=dark.copyOf()
 val strength=lowLightStrength27087(dark,3200,50,33000000L)
 check(strength==1f)
 check(lowLightStrength27087(dark,100,50,33000000L)==0f)
 check(lowLightStrength27087(dark,3200,50,4000000L)==0f)
 check(lowLightStrength27087(FloatArray(dark.size){.35f},3200,50,33000000L)==0f)
 check(lowLightStrength27087(FloatArray(dark.size){Float.NaN},3200,50,33000000L)==0f)
 check(dark.contentEquals(saved))
 val gains=FloatArray(4096){.25f}
 val gsave=gains.copyOf()
 val old=globalExposureCurve27085(gains)
 val corrected=globalExposureCurve27085(gains,strength)
 check(old.contentEquals(globalExposureCurve27085(gains,0f)))
 check(corrected[128]>old[128] && corrected.all{it.isFinite()&&it>0f})
 check((1 until corrected.size).all{(it-1)*corrected[it-1]<it*corrected[it]})
 check(globalExposureCurve27085(FloatArray(64){1.2f},1f).contentEquals(globalExposureCurve27085(FloatArray(64){1.2f})))
 check(gains.contentEquals(gsave))
 println("PASS actual Kotlin dark-only pressure and scene gate, monotonic lift, normal-light identity and immutable gain input")
}
""")
 subprocess.run(['kotlinc',str(p),'-include-runtime','-d',str(t/'host.jar')],check=True)
 subprocess.run(['java','-jar',str(t/'host.jar')],check=True)
