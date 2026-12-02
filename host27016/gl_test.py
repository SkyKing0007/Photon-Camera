from gles_harness import *
from pathlib import Path
import sys
b=Path(sys.argv[1]);c=Path(sys.argv[2]); rel=Path(prefix)/'hdr/GpuReferenceGainmapProducer.kt'
b=b/rel;c=c/rel
old=literal(b,'PHOTO_TONE_27003_FRAGMENT_SHADER');new=literal(c,'PHOTO_TONE_27003_FRAGMENT_SHADER');oldg=literal(b,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER');newg=literal(c,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')
for n in ('PHOTO_TONE_27003_FRAGMENT_SHADER','RAW_LUMA_RESIDUAL_FRAGMENT_SHADER'):
 program(literal(c,n),literal(c,'VERTEX_SHADER'));print('PASS exact Mesa compile/link',n)
q=np.linspace(0,1,4096,dtype=np.float32); src=rgb_input(np.repeat(q[:,None],3,axis=1));lut=np.linspace(0,1,256,dtype=np.float32)
u={'uPhoto':0,'uMeasure27013':0,'uAdaptive27013':0,'uNaturalStrength27012':1.,'uSaturation27005':1.,'uLegacyTone[0]':lut,'uBase27013[0]':lut,'uTarget27013[0]':lut}
a=render(old,src,u); z=render(new,src,{**u,'uHdrBalance27016':0.});assert np.array_equal(a,z)
for weight in [.25,.5,1.]:
 out=render(new,src,{**u,'uHdrBalance27016':weight}); oldflat=a[::-1,:,:3].reshape(-1,3)[:,0]; newflat=out[::-1,:,:3].reshape(-1,3)[:,0]
 assert np.all(np.diff(newflat)>=-2e-5),(np.min(np.diff(newflat)),weight)
 assert newflat[0]==oldflat[0]==0 and np.max(newflat)<=1.
 assert np.allclose(newflat[oldflat<=.045],oldflat[oldflat<=.045],atol=1e-6)
 mid=(oldflat>.18)&(oldflat<.30);hi=oldflat>.85
 assert np.mean(newflat[mid]-oldflat[mid])>.04*weight and np.mean(oldflat[hi]-newflat[hi])>.05*weight
 print('PASS real GLES neutral ramp, monotone, protected black, midtone lift and highlight restraint',weight)
rng=np.random.default_rng(27016); src=rgb_input(rng.random((4096,3),dtype=np.float32));a=render(old,src,u);z=render(new,src,{**u,'uHdrBalance27016':0.});assert np.array_equal(a,z)
newrgb=render(new,src,{**u,'uHdrBalance27016':1.});assert np.isfinite(newrgb).all() and newrgb.min()>=0 and newrgb.max()<=1
print('PASS real GLES 4096 colors unchanged at zero scene weight; finite and gamut bounded at full weight')
# Gain map actual shader. Unit zero is exact identity LUT; sdr and hdr are aligned.
def rgb4(q):return rgb_input(np.repeat(np.asarray(q,dtype=np.float32)[:,None],3,axis=1))
q=np.linspace(0,1,4096,dtype=np.float32); sdr=rgb4(q); h=rgb4(q*4.); pre=rgb4(q);one=np.ones_like(sdr)
ug={'uLutLuminanceGainTexture':0,'uSdrTexture':1,'uHdrTexture':2,'uPreToneSdrTexture':3,'uRetune27001':1,'uMinGainRatio':1.,'uMaxGainRatio':2.,'uOffset':.0001,'uStrength':1.}
extra=[(1,sdr),(2,h),(3,pre)]
a=render(oldg,one,ug,extra=extra);z=render(newg,one,{**ug,'uHdrBalance27016':0.},extra=extra);assert np.array_equal(a,z)
n=render(newg,one,{**ug,'uHdrBalance27016':1.},extra=extra);assert (n<=a+1e-6).all() and (n>=0.).all() and (n<a-1e-5).any()
# No gain wherever original linear HDR <= 1; input rows sampled same layout.
assert (n[:,:,:3][a[:,:,:3]==0]==0).all()
print('PASS real GLES gain map zero-weight identity; highlight-only gain bounded and never increased by restraint')
