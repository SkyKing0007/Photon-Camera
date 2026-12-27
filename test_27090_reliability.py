#!/usr/bin/env python3
"""27090 exact runtime scope, reliability, source-local clipping, no additional passes.
Analytic and source invariants; not a RAW/device replay."""
from pathlib import Path
import hashlib,json,math,itertools
R=Path(__file__).resolve().parent
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def read(name):return next((R/'app/src').rglob(name)).read_text()
old={p:h for h,p in (l.split('  ') for l in (R/'27089_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
new={p:h for h,p in (l.split('  ') for l in (R/'27090_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
delta=json.loads((R/'27090_inputs.json').read_text())['changes']
assert len(old)==len(new)==2560 and old.keys()==new.keys() and {p for p in new if old[p]!=new[p]}==set(delta)
assert all(sha(R/p)==h for p,h in new.items())
for name in ('GpuReferenceGainmapProducer.kt','Iris27023RawCalibration.kt','Iris27047HdrProjectiveFit.java','Jpeg444ExportEncoder.kt','Iris27008JpegFdNative.kt','jpeg_export_jni.cpp','RawDemosaicProcessor.kt','Iris27028SdrPolicy.kt','Iris26998GlesMgcSabreResolveShaders.kt'):
 p=next(p for p in old if p.endswith('/'+name));assert old[p]==new[p],name
stack=read('Iris26998GlesMgcRawSpatialStacker.kt');aux=read('Iris27020SabreAuxiliaryShaders.kt');hdr=read('Iris27047SabreHdrShaders.kt')
late=read('Iris27023AuxiliaryLateResolve.kt');out=read('RawOutputPass.kt')
assert 'state!=Iris27023RawCalibration.ShortState27062.MEASURED' in stack
assert stack.index('state!=Iris27023RawCalibration.ShortState27062.MEASURED')<stack.index('renderSabreGuideAndCovariance(currentExtracted',stack.index('state!=Iris27023RawCalibration.ShortState27062.MEASURED'))
assert 'if(isShort && shortCount27020>0)shortCensored27047 else group[0]' in stack
assert 'Iris27047SabreHdrShaders.compactShortFallback27060' not in stack and 'Iris27047SabreHdrShaders.censorGather' not in stack
assert 'retireReference27089()' in stack and 'readRgba27089' in read('GpuReferenceGainmapProducer.kt')
assert 'anchor27090' in hdr and 'weight=vec2(e.r*clamp(anchor,0.,1.),0.);' in hdr
assert 'near.a<0.' in hdr and 'float delta=abs(log2(near.g/e.g));' in hdr
assert 'vec4 b=uHasSecondShort?texelFetch(uShortCensored,p,0):vec4(0.);' in aux
assert 'if(!(agree>0.))return vec4(0.);' in aux
assert 'm=min(m,mix(min(neighbor,initial),initial,fade));' in aux
assert 'vec4 normalEvidence=texelFetch(uShortLayer,p,0);' in late
assert 'float localClip=floor(smoothstep(.95,.98,normalEvidence.b)*255.+.5)/255.;' in late
assert 'float residual=localClip*(1.-accepted);' in late
assert 'bool lowerBound27038=censor27038>0.0;' in out
assert 'return texelFetch(uNormalClip27035,clamp(q,ivec2(0),textureSize(uNormalClip27035,0)-1),0).g;' in out
# Frame-wide coverage is not an approval criterion; no fixed percent allowed.
# All-zero evidence cannot own a pixel, disagreement only reduces authority.
def ss(a,b,x):
 t=max(0.,min(1.,(x-a)/(b-a)));return t*t*(3.-2.*t)
cases=0
for a,b,err,anchor in itertools.product((0.,.01,.1,.5,1.),(0.,.01,.1,.5,1.),(0.,3.,4.,6.,10.),(0.,.25,.5,1.)):
 a*=anchor;b*=anchor
 m=max(a,b)*(1.-ss(3.,6.,err)) if min(a,b)>0 else max(a,b)
 assert 0<=m<=max(a,b)
 if min(a,b)>0 and err>=6:assert m==0
 if anchor==0:assert m==0
 for n in (0.,.01,.4,.9,1.):
  last=0.
  for d in range(9):
   w=min(m,min(n,m)+(m-min(n,m))*ss(0.,8.,d))
   assert last-1e-10<=w<=m+1e-10;last=w;cases+=1
  assert abs(last-m)<1e-10
for raw in range(256):
 phase=raw/255.;local=math.floor(ss(.95,.98,phase)*255.+.5)/255.
 # NORMAL direct and unified no-ownership use the same center-driven code.
 for m in (0.,.01,.25,.5,.99,1.):
  residual=local*(1.-m);assert 0<=residual<=local
  if m==0:assert residual==local
  if m==1:assert residual==0
  if raw<243:assert local==0
# Exactly the retained shoulder and SDR-linked gain-map are byte-identical.
print(f'PASS {cases} bounded admission/taper cases, independent local clipping, 2553 protected files, untouched 27089 tone/UHDR/PGTM and export')
