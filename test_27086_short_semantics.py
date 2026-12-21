#!/usr/bin/env python3
"""Exact live source contracts and arithmetic invariants (not a camera replay)."""
from pathlib import Path
import math,itertools
import build_27086_incremental as b
R=Path(__file__).resolve().parent
b.exact(R,'27086_EXPECTED_FULL_APP.sha256','SHORT candidate source before semantic checks')
root=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
a=(root/'processor/Iris27020SabreAuxiliaryShaders.kt').read_text()
active=a[a.index('val nativeHdrCombine27060 by lazy'):a.index('val fullHdrGather27040')]
for s in ('if(max(max(phase.x,phase.y),max(phase.z,phase.w))>=.98){','float initial27069=m;', 'float fade27069=smoothstep(0.,8.,float(d27069));','if(initial27069*fade27069>=m)break;','m=min(m,mix(min(neighbor27069,initial27069),initial27069,fade27069));','oShortLayer=vec4(shortRgb,m);'):
 assert s in active,s
assert active.count('oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.)')==1
assert 'text=replaceOnce(text,"oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.):vec4(shortRgb,m);"' in active
resolve=(root/'processor/Iris26998GlesMgcSabreResolveShaders.kt').read_text()
assert 'val wideConvert27040 = convertToInt' in resolve
assert 'val wideGreen27040 = GlesMgcGreenDemosaicShaders.sabreGreenAtColor' in resolve
assert '1047552.0' not in resolve and 'cameraCeiling' not in resolve
assert 'float weight=admission*scope;' in resolve and 'uShortIndex27057==0?vec2(weight,0.):vec2(0.,weight)' in resolve
hdr=(root/'processor/Iris27047SabreHdrShaders.kt').read_text()
for s in ('float authority=geom>=1.&&interval?direct:0.;','bool observed=v.y<=0.&&complete&&authority>0.;','evidence=vec4(observed?authority:0.,bound?1.:0.,confidence,1.);','oColorAndRWeight=vec4(camera,2.+weight);'):
 assert s in hdr,s
tone=(root/'hdr/GpuReferenceGainmapProducer.kt').read_text()
for s in ('if(uNativeShortRange27086!=0){','float neutralFloor=encodeTone(max(0.,min(rgb.r,min(rgb.g,rgb.b))));','float rollWhite=smoothstep(.76,.89,neutralFloor);','rgb=mix(rgb,vec3(1.),rollWhite);','if(hasShort27037) 1 else 0'):
 assert s in tone,s
late=(root/'raw/Iris27023AuxiliaryLateResolve.kt').read_text();out=(root/'raw/RawOutputPass.kt').read_text()
assert 'if(e.a>=1. && accepted<1.)evidence=16384u|uint(clamp(floor(accepted*127.),0.,126.));' in late
assert out.count('(bits&65408u)==16384u')==3
assert 'return (bits&65408u)==16384u?1.-float(bits&127u)/127.:0.;' in out
assert 'word27036=16384u|(acceptedCode27036<<6)|uint(clamp(round(terminal27060*63.),0.,63.));' in out
assert all((v&65408)!=16384 for v in range(0x3c01))
assert all((v&65408)!=16384 for v in range(0x8000,0x10000))
def smooth(x):
 t=max(0.,min(x,1.));return t*t*(3.-2.*t)
cases=0
for geom,interval,complete,err,scope,neighbor,distance,clip in itertools.product((0.,.8,1.),(False,True),(False,True),(0.,3.,4.5,6.,9.),(0.,.01,.25,.5,.99,1.),(0.,.1,.5,1.),range(1,10),(False,True)):
 authority=(1.-smooth((err-3.)/3.)) if geom>=1. and interval else 0.
 initial=authority*scope if complete else 0.
 m=min(initial,min(neighbor,initial)+(initial-min(neighbor,initial))*smooth(distance/8.)) if clip else initial
 assert 0<=m<=initial+1e-12<=scope+1e-12
 if geom<1. or not interval or not complete or err>=6. or scope==0.:assert m==0.
 if distance>=8 or not clip:assert abs(m-initial)<1e-12
 if clip and m<1.:
  word=0x4000|min(126,math.floor(m*127.))
  assert (word&65408)==16384
  recovered=(word&127)/127.;terminal=1-recovered
  assert 0<=recovered<=m+1e-8 and 0<terminal<=1.
  assert abs(terminal-(1-m))<=1/127+1e-8
 cases+=1
# Encoded neutral floor only controls the bounded, continuous white shoulder.
last=0.
for i in range(10001):
 x=i/10000.;w=smooth((x-.76)/(.89-.76));y=x+(1.-x)*w
 assert y>=last-1e-12 and x<=y<=1.;last=y
 assert (w==0. if x<=.76 else (w==1. if x>=.89 else 0.<w<1.))
print(f'PASS {cases} local reliability, ownership, inward fade and disjoint carrier cases; 10001 continuous monotonic white-shoulder cases (host model)')
