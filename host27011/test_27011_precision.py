from gles_harness import *
# Test actual candidate shader with actual half-float texture and final RGBA8 raster.
# The LUT generation is verified independently by the compiled Kotlin test.
from pathlib import Path
import subprocess
base=root/'base'/prefix;candidate=root/'candidate'/prefix
old=literal(base/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER')
new=literal(candidate/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER')
# Exact FloatArray and IntArray values emitted by the actual compiled Kotlin source.
actual={}
for line in (root/'tests/tone_luts.txt').read_text().splitlines():
 kind,shadow,*values=line.split();actual[kind,float(shadow)]=list(map(float if kind=='new' else int,values))
def lut(shadows,new):return actual['new' if new else 'old',shadows]
def draw(shader,colors,shadows=0.,sat=1.,revised=True,quantized=True):
 if not revised:colors=np.rint(np.clip(colors,0,1)*255)/255
 src=rgb_input(colors)
 return render(shader,src,{'uPhoto':0,'uLegacyTone[0]':lut(shadows,revised),'uSaturation27005':sat},input16=revised,output8=quantized)[::-1].reshape(-1,4)[:,:3]
rng=np.random.default_rng(27011)
# 256 neutral ramp, 256x4 different channel levels/colored shadows, full 16k mid/highlight set.
neutral=np.repeat(np.linspace(0,1,4096)[:,None],3,axis=1)
shadow=rng.uniform(0.,.12,(16384,3));shadow[:3]=np.array([[4,3,3],[2,1,1],[8,7,7]])/255.
normal=rng.uniform(.12,1.,(16384,3))
oldShadow=draw(old,shadow,revised=False);newShadow=draw(new,shadow)
oldN=draw(old,normal,revised=False);newN=draw(new,normal)
print('Three source regression examples',np.rint(oldShadow[:3]*255).astype(int),np.rint(newShadow[:3]*255).astype(int))
assert np.all(np.ptp(newShadow[:3],axis=1)>0),newShadow[:3]
for out in [newShadow,newN]:assert np.all(np.isfinite(out)) and np.min(out)>=0 and np.max(out)<=1
# New nonzero black anchor, monotonic neutral output across entire user shadow range.
for sh in (-1.,-.5,0.,.5,1.):
 n=draw(new,neutral,shadows=sh); assert np.max(np.ptp(n,axis=1))==0 and np.all(n[0]==0) and np.min(np.diff(n[:,0]))>=0,(sh,n)
 print('PASS neutral/shadows',sh,'unique codes',len(np.unique(n[:,0])))
oldGray=np.count_nonzero(np.ptp(oldShadow,axis=1)==0);newGray=np.count_nonzero(np.ptp(newShadow,axis=1)==0)
oldBlack=np.count_nonzero(np.min(oldShadow,axis=1)==0);newBlack=np.count_nonzero(np.min(newShadow,axis=1)==0)
print('Synthetic shadow grayscale collapse',oldGray,'->',newGray,'zero channels',oldBlack,'->',newBlack)
assert newGray<oldGray and newBlack<oldBlack
# Ordinary colors are close to the previous rendering, not pixel-identical due to removing earlier rounding.
diff=np.abs(newN-oldN)*255;print('Normal render delta code median/p95/max',np.median(diff),np.quantile(diff,.95),diff.max());
# The removal of intermediate rounding changes the exact saturated gamut shoulder.
# Report outliers explicitly; verify 99.9% of pixels stay within four byte codes and
# even the outliers stay within ten, rather than pretending pixel identity.
assert np.quantile(np.max(diff,axis=1),.999)<=4.01 and diff.max()<=10.01
print("Normal-color pixels exceeding four byte codes",np.count_nonzero(np.max(diff,axis=1)>4.01),"/",len(normal))
# Editing proxy: after final 8bit encode, boost exposure in linear light and compare channel differences.
def decode(x):return np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
def encode(x):return np.where(x<=.0031308,12.92*x,1.055*np.power(x,1/2.4)-.055)
for ev in (2,4):
 oo=encode(np.clip(decode(oldShadow)*2**ev,0,1));nn=encode(np.clip(decode(newShadow)*2**ev,0,1));print('Exposure proxy',ev,'EV',np.count_nonzero(np.ptp(oo,axis=1)==0),'->',np.count_nonzero(np.ptp(nn,axis=1)==0));assert np.count_nonzero(np.ptp(nn,axis=1)==0)<np.count_nonzero(np.ptp(oo,axis=1)==0)
# A +100 Shadows-like monotone toe lift, NOT Adobe Lightroom proprietary tone math.
def lift(x):
 v=decode(x);return encode(np.minimum(v*(1+3*(1-v)**4),1))
assert np.count_nonzero(np.ptp(lift(newShadow),axis=1)==0)<np.count_nonzero(np.ptp(lift(oldShadow),axis=1)==0)
# The existing user saturation response remains neutral at zero and progressive at anchors.
chroma=[]
for sat in (0.,.5,1.,1.5,2.):
 y=draw(new,shadow,sat=sat);chroma.append(np.mean(np.ptp(y,axis=1)))
assert chroma[0]==0 and all(a<b for a,b in zip(chroma,chroma[1:])),chroma
print('PASS actual GLES half-float -> one final RGBA8 quantization, shadow recovery proxy, normal rendering tolerance, saturation',chroma)
# Pixelwise color transfer must not invent spatial texture. Flat fields remain uniform.
flat=np.repeat(np.array([[.014,.011,.009]]),256,axis=0);n=draw(new,flat);assert np.all(n==n[0]);print('PASS constant dark patch remains spatially constant, no generated chroma dither')
