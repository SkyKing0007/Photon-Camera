from gles_harness import *
base=root/'base'/prefix;candidate=root/'candidate'/prefix
old=literal(base/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER');new=literal(candidate/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER')
vs=literal(candidate/'hdr/GpuReferenceGainmapProducer.kt','VERTEX_SHADER');p=program(new,vs);g('DeleteProgram',None,U)(p);print('PASS actual production vertex/fragment GLES pair link')
plans={}
for line in (root/'tests/plans.txt').read_text().splitlines():
 name,shadow,strength,weight,wide,*rest=line.split();v=list(map(float,rest));plans[(name,float(shadow),float(strength))]=(float(weight),v[:256],v[256:512],v[512:])
names=sorted({k[0] for k in plans});w=np.array([.2126,.7152,.0722]);dec=lambda x:np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4);enc=lambda x:np.where(x<=.0031308,12.92*x,1.055*np.maximum(x,0)**(1/2.4)-.055)
def draw(shader,x,name,st=1.,sh=0.,sat=1.,measure=False,output8=False):
 weight,lut,b,t=plans[name,sh,st];u={'uPhoto':0,'uLegacyTone[0]':lut,'uSaturation27005':sat,'uNaturalStrength27012':st if (shader==old and measure) or shader==new else 0.}
 if shader==new:u.update({'uMeasure27013':int(measure),'uAdaptive27013':int(weight>0),'uBase27013[0]':b,'uTarget27013[0]':t})
 return render(shader,rgb_input(x),u,input16=True,output8=output8)[::-1].reshape(-1,4)[:,:3]
rng=np.random.default_rng(27013);dark=rng.uniform(0,.12,(16384,3));normal=rng.uniform(0,1,(16384,3));neutral=np.repeat(np.linspace(0,1,4096)[:,None],3,axis=1)
for x in (dark,normal):
 for name in names:
  a=draw(old,x,name,st=1.,measure=True,output8=True);b=draw(new,x,name,measure=True,output8=True);assert np.array_equal(a,b),'measure pass differs from original'
  a=draw(old,x,name,st=0.,output8=True);b=draw(new,x,name,st=0.,output8=True);assert np.array_equal(a,b),'fallback differs'
  old32=draw(old,x,name,st=1.);new32=draw(new,x,name);new8=draw(new,x,name,output8=True)
  q=enc(dec(old32)@w);toe=q<=.0449;highlight=q>=.9401;assert np.all(np.isfinite(new32)) and new32.min()>=0 and new32.max()<=1
  assert np.array_equal(a[toe],new8[toe]) and np.array_equal(a[highlight],new8[highlight]),'toe/top mismatch'
  assert np.count_nonzero(np.max(a,axis=1)==0)==np.count_nonzero(np.max(new8,axis=1)==0),'new black pixels'
  oldLin=dec(old32);newLin=dec(new32);scale=(newLin@w)/np.maximum(oldLin@w,1e-20);safe=np.max(oldLin*scale[:,None],axis=1)<.999
  # gamut-free pixels retain linear RGB ratios (and exactly neutral if input neutral)
  assert np.max(np.abs(newLin[safe]-oldLin[safe]*scale[safe,None]))<6e-6
 print('PASS',len(x),'random actual GLES samples: exact old measurement, exact 27011 low light, no new blacks, protected toe/top, common chroma scale')
for name in names:
 for sh in (-1.,-.5,0.,.5,1.):
  prev=None
  for st in (0.,.25,.5,.75,1.):
   y=draw(new,neutral,name,st,sh,output8=False);assert np.max(np.ptp(y,axis=1))<1e-6,(name,sh,st,'neutral');assert np.min(np.diff(y[:,0]))>=-2e-6,(name,sh,st,np.min(np.diff(y[:,0])),np.argmin(np.diff(y[:,0])))
 print('PASS',name,'25 continuous neutral ramps across signed Shadows and guard strengths')
for name in names:
 prev=None
 for sh in (-1.,-.5,0.,.5,1.):
  y=draw(new,neutral,name,1.,sh,output8=False)
  if prev is not None:assert np.min(y-prev)>=-2e-6,(name,sh,np.min(y-prev))
  prev=y
 assert np.all(np.ptp(draw(new,normal,name,sat=0.),axis=1)<1e-6)
print('PASS signed Shadows ordering at fixed scene evidence and Saturation=0 neutral')
flat=draw(new,np.repeat(np.array([[.2,.16,.12]]),256,0),names[0]);assert np.all(flat==flat[0]);print('PASS uniform field no invented spatial texture')
