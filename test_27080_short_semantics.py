#!/usr/bin/env python3
"""Physical source contracts + carrier/coverage arithmetic invariants, not an image replay."""
from pathlib import Path
import math,struct
import build_27080_incremental as b
R=Path(__file__).resolve().parent
b.exact(R,'27080_EXPECTED_FULL_APP.sha256','SHORT candidate source before semantic checks')
root=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
s=(root/'processor/Iris27020SabreAuxiliaryShaders.kt').read_text();active=s[s.index('val nativeHdrCombine27060 by lazy'):s.index('val fullHdrGather27040')]
for a in ('bool fullClip27069=', 'if(fullClip27069){', 'if(m>0.){', 'if(!native27069&&!compact27069)distance27069=min', 'm*=smoothstep(0.,8.,distance27069);','oShortLayer=vec4(shortRgb,m);','((m<1. && min(min(phase.x,phase.y),min(phase.z,phase.w))>=1.)?1.:'):
 assert a in active,a
assert 'oShortLayer=censored.a>0.?vec4(mix(censored.rgb,shortRgb,m),1.):vec4(shortRgb,m);' in active
late=(root/'raw/Iris27023AuxiliaryLateResolve.kt').read_text();out=(root/'raw/RawOutputPass.kt').read_text()
assert 'if(e.a>=1. && accepted<1.)evidence=16384u|uint(clamp(floor(accepted*127.),0.,126.));' in late
assert out.count('(bits&65408u)==16384u')==3
assert 'return (bits&65408u)==16384u?1.-float(bits&127u)/127.:0.;' in out
assert 'word27036=16384u|(acceptedCode27036<<6)|uint(clamp(round(terminal27060*63.),0.,63.));' in out
# All possible legacy half-float risk words [0,1] remain outside the reserved tag.
assert all((v&65408)!=16384 for v in range(0x3c01))
# Existing accepted marker remains disjoint.
assert all((v&65408)!=16384 for v in range(0x8000,0x10000))
def smooth(d):
 t=max(0.,min(d/8.,1.));return t*t*(3-2*t)
cases=0
for donors in (0,1,2):
 for scope in (0.,.01,.25,.5,.99,1.):
  for distance in range(10):
   for full_clip in (False,True):
    for censored in (False,True):
     measured=scope if donors else 0.
     owned=measured*smooth(distance) if full_clip else measured
     assert 0<=owned<=measured
     if not donors:assert owned==0
     if distance>=8:assert owned==measured
     if full_clip and owned<1.:
      word=0x4000|min(126,math.floor(owned*127.))
      assert (word&65408)==16384
      recovered=(word&127)/127.;terminal=1-recovered
      assert 0<=recovered<=owned+1e-8 and 0<terminal<=1.
      assert abs(terminal-(1-owned))<=1/127+1e-8
      if not donors:assert word==0x4000 and terminal==1
     cases+=1
print(f'PASS {cases} SHORT support/carrier arithmetic cases, exact source contracts and disjoint legacy words (host model only)')
