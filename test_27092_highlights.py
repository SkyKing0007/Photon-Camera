#!/usr/bin/env python3
"""Source contracts plus analytic invariants. No claim of RAW or device validation."""
from pathlib import Path
import math,json,hashlib
R=Path(__file__).resolve().parent
def read(n):return next((R/'app/src').rglob(n)).read_text()
tone=read('GpuReferenceGainmapProducer.kt'); resolve=read('Iris26998GlesMgcSabreResolveShaders.kt')
wide=resolve.split('val wideResolve27040 = resolveOutput',1)[1].split('val nativeShortConvert27057',1)[0]
assert '.replace("camera *= min(y / nativeY, 1.0 / peak);", "camera *= y / nativeY;")' in wide
assert '.replace("vec3 resolved = clamp(camera, 0.0, 1.0);", "vec3 resolved = max(camera, vec3(0.0));")' in wide
assert 'camera *= min(y / nativeY, 1.0 / peak);' in resolve.split('val wideResolve27040',1)[0]
assert 'oColor=vec4(mix(base.rgb,s.rgb,clamp(s.a,0.,1.)),base.a);' in resolve
assert 'if(!(s.a>0.)||any(isnan(s))||any(isinf(s))){oColor=base;return;}' in resolve
assert 'uNativeShortRange27086' not in tone
assert tone.count('rgb=terminalWhite27092(rgb,p);')==1
body=tone.split('vec3 terminalWhite27092(',1)[1].split('// Neutral photographic look',1)[0]
assert 'packHalf2x16' not in body and 'residual' not in body and '.a' not in body
assert 'float radiance=max(dot(scene,w)*uWhiteSceneGain27085,0.);' in body
assert 'float shoulder=smoothstep(.80*white,white,radiance);' in body
assert 'float roll=smoothstep(.72,.90,q)*shoulder;' in body
# Same final SDR feeds the existing gain-map pass; no mask-driven HDR gain.
assert 'displayFinite27092?scene27036:vec3(0.0)' in read('RawOutputPass.kt')
assert 'return mix(rgb,vec3(1.),roll);' in tone
assert 'float weight27088=3.0*y*y*y/(1.0+2.0*y*y);' in tone
assert 'weight27088=mix(weight27088,1.0,smoothstep(.90,1.0,y));' in tone
assert 'sumEv+=peakEv27049*weight27088*min(normalizedStrength,1.0);' in tone
assert 'vec3 base=srgbToLinear(texelFetch(uSdrTexture,at,0).rgb);' in tone
# Wide output is actual lower-bound luminance rather than discarded by 1/peak.
# At every valid positive nativeY and target Y, no suppression below cap.
cases=0
for native in (.05,.25,.55,.9):
 for peak in (.08,.3,.7,1.,1.4):
  prev=0.
  for i in range(2001):
   y=i*.001
   old=min(y/native,1/peak);new=y/native
   assert new>=old-1e-12
   if new*peak<=1:assert abs(old-new)<1e-12
   assert new>=prev;prev=new
   for support in (0.,.001,.1,.2,.5,.9,.999,1.):
    short=3.0
    base=peak*new
    blended=base*(1-support)+short*support
    assert min(base,short)-1e-12<=blended<=max(base,short)+1e-12
    if support==0:assert blended==base
    if support==1:assert blended==short
    cases+=1
def ss(a,b,x):
 t=min(1,max(0,(x-a)/(b-a)));return t*t*(3-2*t)
def roll(q,r,exposure):return ss(.72,.90,q)*ss(.80*exposure,exposure,r*exposure)
def decode(q):return q/12.92 if q<=.04045 else ((q+.055)/1.055)**2.4
def encode(y):return 12.92*y if y<=.0031308 else 1.055*y**(1/2.4)-.055
for exposure in (.2,.9,1.,4.,8.,24.,100.):
 for r in (0.,.5,.79,.8,.85,.9,.95,.98,.99,1.,1.2):
  prev=0.
  for i in range(1001):
   q=i/1000;y=decode(q);p=roll(q,r,exposure);v=y+(1-y)*p
   assert 0<=p<=1 and y-1e-12<=v<=1+1e-12 and v>=prev-1e-12
   if q<=.72 or r<=.8:assert v==y
   prev=v
 for q in (.72,.8,.85,.90,231/255,.95,.98,1.):
  y=decode(q);prev=0.
  for i in range(12001):
   r=i/10000;v=y+(1-y)*roll(q,r,exposure)
   assert v>=prev-1e-12;prev=v
   if r>=1 and q>=.90:assert abs(v-1)<1e-12
   if .8<r<1 and .90<=q<1:assert v<1.
 # 27091 observed plateau must join white, not a censor-code grey staircase.
 q=231/255;y=decode(q)
 assert encode(y+(1-y)*roll(q,.99,exposure))*255>254.5
for amp in (0.,.25,.5,1.,math.log2(2.5)):
 prev=0.
 for i in range(10001):
  y=i/10000; w=3*y*y*y/(1+2*y*y); new=w+(1-w)*ss(.9,1.,y)
  assert 0<=new<=1+1e-12
  if y<=.9:assert new==w
  out=y*2**(amp*new)
  assert out>=prev-1e-12;prev=out
 assert abs(prev-2**amp)<1e-12
print(f'PASS {cases} bounded SHORT ownership cases, common radiance shoulder, monotonic SDR-linked HDR and peak preservation (host arithmetic; not RAW validation)')
