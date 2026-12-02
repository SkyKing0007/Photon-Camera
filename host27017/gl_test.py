from gles_harness import *
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from expand_27017_adobe import pairs
b=Path(sys.argv[1]);c=Path(sys.argv[2]);rel=Path(prefix)/'hdr/GpuReferenceGainmapProducer.kt';old=literal(b/rel,'PHOTO_TONE_27003_FRAGMENT_SHADER');new=literal(c/rel,'PHOTO_TONE_27003_FRAGMENT_SHADER');oldg=literal(b/rel,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER');newg=literal(c/rel,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')
for n in ('PHOTO_TONE_27003_FRAGMENT_SHADER','RAW_LUMA_RESIDUAL_FRAGMENT_SHADER'):
 program(literal(c/rel,n),literal(c/rel,'VERTEX_SHADER'));print('PASS exact Mesa compile/link',n)
for n,(v,f) in pairs(c).items():program(f,v);print('PASS exact expanded Adobe/linear Mesa compile/link',n)
def rgb4(q):return rgb_input(np.repeat(np.asarray(q,dtype=np.float32)[:,None],3,axis=1))
q=np.linspace(0,1,4096,dtype=np.float32);src=rgb4(q);lut=np.linspace(0,1,256,dtype=np.float32)
u={'uPhoto':0,'uMeasure27013':0,'uAdaptive27013':0,'uNaturalStrength27012':1.,'uSaturation27005':1.,'uLegacyTone[0]':lut,'uBase27013[0]':lut,'uTarget27013[0]':lut}
base=render(old,src,{**u,'uHdrBalance27016':0.})[::-1,:,:3].reshape(-1,3)[:,0]
for weight in [0.,.25,.5,1.]:
 out=render(new,src,{**u,'uHdrBalance27016':weight})[::-1,:,:3].reshape(-1,3)[:,0]
 assert np.min(np.diff(out))>=-2e-5,(weight,np.min(np.diff(out)))
 assert abs(out[-1]-1)<2e-6 and out[0]==0
 assert np.allclose(out[base<=.10],base[base<=.10],atol=2e-6)
 assert np.max(np.abs(out[base>=.80]-base[base>=.80]))<2e-6
 if weight:assert np.mean(out[(base>.25)&(base<.4)]-base[(base>.25)&(base<.4)])>.03*weight
 print('PASS real final SDR neutral ramp: white retained, dark toe unchanged, continuous midtone lift',weight)
# Early stage exact production shader: highlight behavior even without scene weight.
sr=Path(prefix)/'raw/RawSrgbPass.kt';prior=literal(b/sr,'FRAGMENT_SHADER');current=literal(c/sr,'FRAGMENT_SHADER');q=np.linspace(0,1.5,4096,dtype=np.float32);r=rgb4(q);u0={'uInputTexture':0,'uNaturalHighlight27009':0};u1={**u0,'uNaturalHighlight27009':1}
assert np.array_equal(render(prior,r,u0),render(current,r,u0))
out=render(current,r,u1)[:,:,:3].reshape(-1,3)[:,0];assert np.min(np.diff(out))>=-2e-6;assert np.min(out[q>=1.])>.99999
assert np.allclose(render(prior,r,u1)[:,:,:3].reshape(-1,3)[q<.90],render(current,r,u1)[:,:,:3].reshape(-1,3)[q<.90],atol=1e-6)
print('PASS actual pre-sharpen sRGB shader: inactive mode identity, finite white endpoint, monotone neutral highlight ramp')
# Test production Adobe profile shoulder directly using exact function extracted from compiled shader.
a=literal(c/Path(prefix)/'raw/AdobeCurveToneAlgorithm.kt','CURVE_COMBINED_FUNCTIONS');body=a[a.index('vec3 iris27010ProfileRange'):a.index('vec3 applyAdobeCurve')];f='#version 300 es\nprecision highp float;\nprecision highp sampler2D;\nin vec2 vTexCoord;out vec4 fragColor;uniform sampler2D uInputTexture;\n'+body+'\nvoid main(){fragColor=vec4(iris27010ProfileRange(texture(uInputTexture,vTexCoord).rgb),1.0);}'
out=render(f,r,{'uInputTexture':0})[:,:,:3].reshape(-1,3)[:,0];assert np.min(np.diff(out))>=-2e-6;assert np.min(out[q>=1.04])>.99999;assert np.allclose(out[q<=.96],q[q<=.96],atol=2e-6);print('PASS production Adobe profile shoulder: continuous monotone, finite white, safe interior unchanged')
# Warm color restraint is pixel-defined; no image or object coordinates or scene dependence.
colors=np.array([[.85,.48,.10],[.94,.84,.10],[.11,.38,.85],[.08,.045,.02],[.5,.5,.5]],dtype=np.float32)
for i,col in enumerate(colors):
 inp=rgb_input(np.tile(col,(256,1)));a=render(old,inp,{**u,'uHdrBalance27016':0.})[0,0,:3];z=render(new,inp,{**u,'uHdrBalance27016':0.})[0,0,:3]
 if i<2:assert np.ptp(z)<np.ptp(a)-.01,(col,a,z)
 else:assert np.allclose(a,z,atol=3e-6),(col,a,z)
 def linear(x):return np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
 assert abs(np.dot(linear(a)-linear(z),[.2126,.7152,.0722]))<2e-6
print('PASS warm high-chroma restraint even with zero scene weight; cool, deep shadow, neutral and luminance preserved')
# Final gain uses actual new SDR and linear donor HDR; no gain in shadows, no artificial peaks.
q=np.linspace(0,1,4096,dtype=np.float32);sdr=rgb4(q);h=rgb4(q*4.);one=np.ones_like(sdr)
ug={'uLutLuminanceGainTexture':0,'uSdrTexture':1,'uHdrTexture':2,'uRetune27001':0,'uMinGainRatio':1.,'uMaxGainRatio':2.,'uOffset':.0001,'uStrength':1.}
a=render(oldg,one,{**ug,'uPreToneSdrTexture':3,'uHdrBalance27016':0.},extra=[(1,sdr),(2,h),(3,sdr)])
z=render(newg,one,ug,extra=[(1,sdr),(2,h)]);assert np.allclose(a,z,atol=2e-6)
n=render(newg,one,{**ug,'uRetune27001':1},extra=[(1,sdr),(2,h)])[:,:,:3].reshape(-1,3)[:,0];assert np.min(np.diff(n))>=-2e-6;assert np.max(n)<=1 and n[-1]>.5;assert np.max(n[q<=.25])==0
zero=render(newg,one,{**ug,'uRetune27001':1},extra=[(1,sdr),(2,rgb4(np.minimum(q,1)))])[:,:,:3];assert np.max(zero)==0
print('PASS exact gainmap: non-Photo branch unchanged, genuine HDR-only gain, monotone ramp, no gain below reference white, positive bounded peak')
