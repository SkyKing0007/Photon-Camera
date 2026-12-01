from gles_harness import *
base=root/'base'/prefix;candidate=root/'candidate'/prefix
old=literal(base/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER');new=literal(candidate/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER')
luts={float(s):list(map(float,v)) for k,s,*v in (line.split() for line in (root/'tests/tone_luts.txt').read_text().splitlines()) if k=='new'}
w=np.array([.2126,.7152,.0722]);dec=lambda x:np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4);enc=lambda x:np.where(x<=.0031308,12.92*x,1.055*np.maximum(x,0)**(1/2.4)-.055)
def draw(shader,x,strength=0.,shadow=0.,sat=1.,output8=True):
 u={'uPhoto':0,'uLegacyTone[0]':luts[shadow],'uSaturation27005':sat}
 if shader==new:u['uNaturalStrength27012']=strength
 return render(shader,rgb_input(x),u,input16=True,output8=output8)[::-1].reshape(-1,4)[:,:3]
rng=np.random.default_rng(27012);dark=rng.uniform(0,.12,(16384,3));dark[:3]=np.array([[4,3,3],[2,1,1],[8,7,7]])/255.;normal=rng.uniform(0,1,(16384,3));neutral=np.repeat(np.linspace(0,1,4096)[:,None],3,axis=1)
for x in (dark,normal):
 a=draw(old,x);b=draw(new,x);assert np.array_equal(a,b)
 a32=draw(old,x,output8=False);c32=draw(new,x,1.,output8=False);c=draw(new,x,1.)
 q=enc(dec(a32)@w);p=enc(dec(c32)@w);toe=q<=.0449;highlight=q>=.9401
 assert np.all(np.isfinite(c32)) and np.min(c32)>=0 and np.max(c32)<=1
 assert np.array_equal(a[toe],c[toe]) and np.array_equal(a[highlight],c[highlight])
 assert np.all(p<=q+2e-6)
 # preserve linear RGB chroma direction before final byte conversion
 active=(q>.045)&(q<.94);scale=(dec(c32)@w)/np.maximum(dec(a32)@w,1e-20);err=np.max(np.abs(dec(c32)[active]-dec(a32)[active]*scale[active,None]));assert err<3e-6,err
 black=lambda v:np.count_nonzero(np.max(v,axis=1)==0)
 print('PASS',len(x),'samples disabled exact; toe',toe.sum(),'highlight',highlight.sum(),'black',black(a),'->',black(c),'linear RGB ratio error',err,'median luma change',np.median(p-q));assert black(c)==black(a)
 if x is dark:
  assert np.array_equal(a[:3],c[:3]) and np.all(np.ptp(c[:3],axis=1)>0)
  for ev in (2,4):
   lift=lambda z:enc(np.clip(dec(z)*2**ev,0,1));assert np.array_equal(lift(a)[toe],lift(c)[toe]);print('PASS protected toe +',ev,'EV numerical proxy, protected RGB codes')
  lift=lambda z:enc(np.minimum(dec(z)*(1+3*(1-dec(z))**4),1));assert np.array_equal(lift(a)[toe],lift(c)[toe]);print('PASS protected toe Shadows lift proxy')
  print('Shadow grayscale counts',np.count_nonzero(np.ptp(a,axis=1)==0),np.count_nonzero(np.ptp(c,axis=1)==0),'zero-channel counts',np.count_nonzero(a.min(1)==0),np.count_nonzero(c.min(1)==0))
for sh in (-1.,-.5,0.,.5,1.):
 for st in (0.,.25,.5,1.):
  y=draw(new,neutral,st,sh);print('debug',sh,st,np.max(np.ptp(y,axis=1)),np.min(np.diff(y[:,0])),np.where(np.diff(y[:,0])<0)[0][:10]);assert np.all(np.ptp(y,axis=1)==0) and np.min(np.diff(y[:,0]))>=0 and np.all(y[0]==0);print('PASS neutral monotonic',sh,st,len(np.unique(y[:,0])))
for sat in (0.,.5,1.,1.5,2.):
 y=draw(new,dark,1.,sat=sat);print('saturation',sat,np.mean(np.ptp(y,axis=1)));assert sat!=0 or np.all(np.ptp(y,axis=1)==0)
flat=draw(new,np.repeat(np.array([[.2,.16,.12]]),256,0),1.);assert np.all(flat==flat[0]);print('PASS flat field no invented texture/noise')
