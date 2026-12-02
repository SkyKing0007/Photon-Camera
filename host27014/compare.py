from gles_harness import *
from scipy.ndimage import convolve1d,gaussian_filter
p=root/'source'/prefix; q=root/'candidate'/prefix
w=np.array([1742,5859,591])/8192
weights='vec3(1742.0, 5859.0, 591.0) * (1.0 / 8192.0)'
cls=lambda p,n:literal(p/'processor/GlesMgcRawChromaReconstructionShaders.kt',n).replace('$lumaWeights',weights).replace('uniform ivec2 uQuadSize;','').replace('uQuadSize','textureSize(uColor,0)')
old,new=cls(p,'classify'),cls(q,'sabreClassify27014')
rec=literal(p/'processor/GlesMgcRawChromaReconstructionShaders.kt','reconstruct').replace('$lumaWeights',weights)
head='#version 310 es\nprecision highp float; precision highp int; in vec2 vTexCoord; out vec4 fragColor; uniform highp sampler2D uInput;\n'
shader=head+rec+'\nvoid main(){ivec2 p=ivec2(gl_FragCoord.xy);vec3 v=texelFetch(uInput,ivec2(p.x/2*2,p.y),0).rgb;vec4 a=texelFetch(uInput,ivec2(p.x/2*2+1,p.y),0);fragColor=vec4(reconstructSourceChroma(v,a),1.);}'
vs=vert.replace('300','310');k=np.array([[.0020298717,.0090972540],[.0317525365,.0863123430],[.1827232316,.3012596786],[.3868250844,.3868250844],[.3012596786,.1827232316],[.0863123430,.0317525365],[.0090972540,.0020298717]]).mean(1)
def rgba(x):return np.concatenate([x,np.ones((*x.shape[:2],1),np.float32)],axis=-1).astype(np.float32)
def chroma(x):return x/np.maximum((x@w)[...,None],1e-20)-1
def run(rgb):
 blur=convolve1d(convolve1d(rgb.astype(np.float16).astype(np.float32),k,axis=1,mode='reflect'),k,axis=0,mode='reflect')
 outs=[]
 for cl in [old,new]:
  guide=render(cl,rgba(blur),{'uColor':0},input16=True,vs=vs)
  combined=np.empty((rgb.shape[0],rgb.shape[1]*2,4),np.float32);combined[:,::2]=rgba(rgb);combined[:,1::2]=guide.astype(np.float16).astype(np.float32)
  out=render(shader,combined,{'uInput':0},vs=vs)[:,::2,:3];outs.append(out)
 return outs
rng=np.random.default_rng(27014); c=np.array([.12,-.03,-.06]);c-=c@w
sl=np.s_[8:-8,8:-8]; stats=[]
for level in [.0003,.003,.015,.06]:
 for noise in [0.,.02,.08,.20]:
  for typ in ['uniform','line1','line3','diagonal','step','neutral','correlated','impulse']:
   rgb=np.full((64,64,3),level,dtype=np.float32);mask=np.zeros((64,64),bool)
   if typ=='uniform':mask[:]=True
   if typ=='line1':mask[:,32]=True
   if typ=='line3':mask[:,31:34]=True
   if typ=='diagonal':mask=np.eye(64,dtype=bool)
   if typ=='step':mask[:,32:]=True
   rgb[mask]*=1+c
   if noise:
    n=rng.normal(0,noise*level,rgb.shape)
    if typ=='correlated':n=gaussian_filter(n,(2,2,0));n*=noise*level/max(n.std(),1e-20)
    rgb=np.maximum(rgb+n,level*.03).astype(np.float32)
   if typ=='impulse':rgb[32,32,0]*=1.9
   a,b=run(rgb); err=float(np.max(np.abs((a-b)@w)));assert err<level*2e-5,(typ,err)
   region=mask.copy();region[:8]=region[-8:]=False;region[:,:8]=region[:,-8:]=False
   ca,cb=chroma(a),chroma(b)
   if region.any():
    retention=lambda z:float(z[region].mean(0)@c/(c@c));stat=(retention(ca),retention(cb))
   else:
    stat=(float(ca[sl].std()),float(cb[sl].std()))
   stats.append((level,noise,typ,*stat));print(level,noise,typ,*[round(x,5) for x in stat],flush=True)
# No broad or neutral noise increase; no bright-region change; gains not unconditional.
for level,noise,typ,a,b in stats:
 if typ in ['neutral','correlated','impulse']:assert b<=a*1.02+1e-5,(level,noise,typ,a,b)
 if level>=.06:assert abs(a-b)<1e-6,(level,noise,typ,a,b)
 if typ=='uniform':assert abs(a-b)<.015,(level,noise,typ,a,b)
assert any(typ=='line1' and noise==0 and level==.003 and b-a>.2 for level,noise,typ,a,b in stats)
print('PASS shadow coherent line retention, unchanged luma, flat/neutral/correlated/impulse noise guard and bright identity')
