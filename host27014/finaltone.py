from gles_harness import *
from PIL import Image
import json
from io import BytesIO
p=root/'source'/prefix;q=root/'candidate'/prefix
old=literal(p/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER');new=literal(q/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER')
vs=literal(q/'hdr/GpuReferenceGainmapProducer.kt','VERTEX_SHADER');prog=program(new,vs);g('DeleteProgram',None,U)(prog)
assert literal(p/'hdr/GpuReferenceGainmapProducer.kt','RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')==literal(q/'hdr/GpuReferenceGainmapProducer.kt','RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')
plans={}
for l in ((Path(__file__).resolve().parent/'plans.txt')).read_text().splitlines():
 name,sh,st,weight,wide,*v=l.split();plans[name,float(sh),float(st)]=(float(weight),list(map(float,v)))
names=sorted({x[0] for x in plans});w=np.array([.2126,.7152,.0722]);dec=lambda x:np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
rng=np.random.default_rng(27014);n=16384
rgb=np.concatenate([rng.uniform(0,.2,(n//2,3)),rng.uniform(0,1,(n//2,3))]);neutral=np.repeat(np.linspace(0,1,4096)[:,None],3,axis=1)
# Use actual baseline/target LUTs emitted by original 27013's Kotlin plan, including fallback.
def draw(shader,x,name,st,sh,sat,measure=0,byte=False):
 weight,v=plans[name,sh,st];u={'uPhoto':0,'uLegacyTone[0]':v[:256],'uSaturation27005':sat,'uNaturalStrength27012':st,'uMeasure27013':measure,'uAdaptive27013':int(weight>0),'uBase27013[0]':v[256:512],'uTarget27013[0]':v[512:]}
 return render(shader,rgb_input(x),u,input16=True,output8=byte)[::-1].reshape(-1,4)[:,:3]
# No changes to histogram sample, neutral tone curve, zero saturation, or highlight rendering.
for name in names:
 for sh in [-1.,0.,1.]:
  for st in [0.,1.]:
   for sat in [0.,1.,2.]:
    a,b=(draw(x,rgb,name,st,sh,sat,1,True) for x in (old,new));assert np.array_equal(a,b),(name,sh,st,sat,'sample')
    a,b=(draw(x,rgb,name,st,sh,sat) for x in (old,new));al,bl=dec(a),dec(b);ay,by=al@w,bl@w
    assert np.max(abs(ay-by))<3e-6,(name,sh,st,sat,'luma',np.max(abs(ay-by)))
    assert np.all(np.isfinite(b)) and b.min()>=0 and b.max()<=1
    if sat==0:assert np.array_equal(a,b)
    hi=ay>.35;assert np.array_equal(a[hi],b[hi]),(name,sh,st,sat,'highlights')
    # compare color deviation, without introducing a new hue rotation
    ad=al-ay[:,None];bd=bl-by[:,None];cross=np.cross(ad,bd);assert np.max(np.linalg.norm(cross,axis=1))<2e-6
    if sat==1:
     assert np.min(np.linalg.norm(bd,axis=1)-np.linalg.norm(ad,axis=1))>-3e-6
   a,b=(draw(x,neutral,name,st,sh,1.) for x in (old,new));assert np.array_equal(a,b),(name,sh,st,'neutral')
   assert np.min(np.diff(b[:,0]))>=-2e-6
 print('PASS',name,'actual shader: unchanged histogram, neutral ramps, saturation zero, hue and luma; tested signed shadows, adaptive/fallback and 0/1/2 saturation')
# JPEG experiment: subtle colors in very dark fields; use actual output values and identical JPEG tables to user samples.
levels=np.geomspace(.002,.12,64);c=np.array([1.1,.98,.85]); patches=np.tile(np.repeat((levels[:,None]*c)[None,:,:],8,axis=0),(8,1,1));patches=np.repeat(patches,8,axis=1).astype(np.float32);patches=np.ascontiguousarray(patches)
weight,v=plans[names[0],0.,0.];u={'uPhoto':0,'uLegacyTone[0]':v[:256],'uSaturation27005':1.,'uNaturalStrength27012':0.,'uMeasure27013':0,'uAdaptive27013':0,'uBase27013[0]':v[256:512],'uTarget27013[0]':v[512:]}
# Actual pre-quantization output; compare round-to-nearest vs common ordered threshold.
rgba=np.concatenate([patches,np.ones((*patches.shape[:2],1),np.float32)],axis=-1)
f=render(new,rgba,u,input16=True)[...,:3]
y,x=np.indices(f.shape[:2]);matrix=np.array([[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]])
threshold=(matrix[y%4,x%4]+.5)/16
nearest=np.clip(np.rint(f*255),0,255).astype(np.uint8);ordered=np.clip(np.floor(f*255+threshold[...,None]),0,255).astype(np.uint8)
qt={int(k):v for k,v in json.loads((Path(__file__).resolve().parent/'jpeg_qtables.json').read_text()).items()}
for name,im in [('nearest',nearest),('ordered',ordered)]:
 buf=BytesIO();Image.fromarray(im).save(buf,format='JPEG',subsampling=0,qtables=qt);buf.seek(0);out=np.asarray(Image.open(buf)).astype(float)
 target=f*255;avg=lambda a:a.reshape(a.shape[0],64,8,3).mean((0,2))
 ad=avg(out);td=avg(target);ac=ad-ad.mean(1,keepdims=True);tc=td-td.mean(1,keepdims=True)
 print('JPEG precision probe',name,'mean chroma error codes',float(np.mean(np.abs(ac-tc))),'mean luma error codes',float(np.mean(np.abs((ad-td)@w))))
print('PASS final rendering tests; quantization probe only, no output dither or JPEG codec change')
