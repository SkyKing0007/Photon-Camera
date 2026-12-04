from gles_harness import *
from pathlib import Path
E=Path(__file__).parent/'expanded'; N=16
programs={p.stem:program(p.read_text()) for p in E.glob('*.frag')}
print('PASS exact Kotlin-emitted normal/gather/combine/encodeRange GLES shaders compile and link')
# MRT GL_RGBA32F exact fixture targets; using the same uniforms and texture
# shape as the Sabre group handoff, not a CPU recreation of the shader.
def rgba(x,h=N,w=N):
 a=np.asarray(x,dtype=np.float32)
 return np.ascontiguousarray(np.broadcast_to(a,(h,w,4)))
def draw(p,texs,uni,n=1,w=N,h=N):
 g('UseProgram',None,U)(p); fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value)
 out=[]; ts=[]
 for i in range(n):
  t=tex(np.zeros((h,w,4),np.float32));out.append(t);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0+i,0xde1,t,0)
 db=(U*n)(*[0x8ce0+i for i in range(n)]);g('DrawBuffers',None,I,C.POINTER(U))(n,db);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 for i,(name,data) in enumerate(texs.items()):
  g('ActiveTexture',None,U)(0x84c0+i);t=tex(np.ascontiguousarray(data,np.float32));ts.append(t);loc=g('GetUniformLocation',I,U,S)(p,name.encode());assert loc>=0,name;g('Uniform1i',None,I,I)(loc,i)
 for name,val in uni.items():
  loc=g('GetUniformLocation',I,U,S)(p,name.encode());assert loc>=0,name
  if isinstance(val,int):g('Uniform1i',None,I,I)(loc,val)
  elif isinstance(val,float):g('Uniform1f',None,I,F)(loc,val)
  elif len(val)==2 and all(isinstance(x,int) for x in val):g('Uniform2i',None,I,I,I)(loc,*val)
  elif len(val)==2:g('Uniform2f',None,I,F,F)(loc,*val)
  elif len(val)==3:g('Uniform3f',None,I,F,F,F)(loc,*val)
  elif len(val)==4:g('Uniform4f',None,I,F,F,F,F)(loc,*val)
  else:raise ValueError(name)
 g('Disable',None,U)(0x0be2);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3)
 results=[]
 for i in range(n):
  g('ReadBuffer',None,U)(0x8ce0+i);result=np.zeros((h,w,4),np.float32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1406,result.ctypes.data);results.append(result)
 assert g('GetError',U)()==0
 g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(len(ts)+len(out),(U*(len(ts)+len(out)))(*(ts+out)));g('ActiveTexture',None,U)(0x84c0)
 return results
mid=np.s_[4:-4,4:-4];checks=0
def check(c,msg):
 global checks
 checks+=1
 assert bool(c),msg
# Test all Bayer phases and distinct per-phase values. Synthetic flat field
# native sensor codes, reference exposure domain and actual per-phase weights.
phase_orders=[[0,1,2,3],[1,0,3,2],[2,3,0,1],[3,2,1,0]]
for cfa,order in enumerate(phase_orders):
 for role in [1,2]:
  for native in [np.array([120,200,200,340]),np.array([1000,200,200,340]),np.array([1000,1000,1000,1000])]:
   raw=rgba(native[order],N//2,N//2)
   base={'uExtractedBayer':raw,'uFlow':rgba([0,0,0,0],1,1),'uCovariance':rgba([1,1,0,0],N//2,N//2),'uRejection':rgba([1,0,0,0],1,1)}
   k=4.0 if role==1 else 0.125
   uni={'uFlowScaleOffset':(0.,0.,.5,.5),'uExtractedSize':(N//2,N//2),'uOutputSize':(N,N),'uFrameBorderPadded':(.125,.125,.875,.875),'uCfaPattern':cfa,'uUseFrameWeight':1,'uGains':tuple([k/1000]*4),'uBlackLevelsTimesGains':tuple([-64*k/1000]*4),'uCovRangeRg':(0.,1.,0.,1.),'uCovRangeB':(0.,1.),'uNativeClipStart':(945.,)*4,'uNativeClipEnd':(980.,)*4,'uReferenceShot':(.002,)*4,'uReferenceRead':(.0001,)*4,'uAuxShot':(.008 if role==1 else .00025,)*4,'uAuxRead':(.0016 if role==1 else .000001,)*4,'uAuxRole':role,'uAuxSharpnessRamp':1.0}
   a,b=draw(programs['gather'],base,uni,2); ww=np.stack([a[:,:,3],b[:,:,0],b[:,:,1]],-1)
   if native.max()>=980:check(np.max(abs(ww[mid]))==0,'any clipped phase vetoes full neighborhood')
   else:
    expect=(native[[0,1,3]]-64)*k/1000
    valid=native[[0,1,3]]<945
    means=a[:,:,:3]/np.maximum(ww,1e-8)
    check(np.max(abs(means[mid][:,:,valid]-expect[valid]))<1e-5,('flat mean',role,cfa,means[8,8],expect))
    check(np.max(ww[mid][:,:,~valid],initial=0)==0,'clipped phase must contribute zero')
   # An entirely rejected alignment cannot add any group weight.
   base['uRejection']=rgba([0,0,0,0],1,1)
   a,b=draw(programs['gather'],base,uni,2);check(np.max(abs(a[mid]))==0 and np.max(abs(b[mid][:,:,:2]))==0,'zero alignment')
print('PASS per-tap calibrated RBF gather, native clipping, all four CFA orders, rejected alignment')
# Group combine fixtures: one group sum per channel, with known support.
def group(rgb,w):
 return rgba([rgb[0]*w[0],rgb[1]*w[1],rgb[2]*w[2],w[0]]),rgba([w[1],w[2],0,0])
def combine(base,shadow,short,ref,hasShadow=1,hasShort=1,sw=(4,4,4),hw=(.5,.5,.5),cfa=0):
 nc,ng=group(base,(15,15,15));sc,sg=group(shadow,sw);hc,hg=group(short,hw)
 texs=dict(uNormalColor=nc,uNormalGb=ng,uShadowColor=sc,uShadowGb=sg,uShortColor=hc,uShortGb=hg,uReferenceExtracted=rgba(np.array(ref)[phase_orders[cfa]],N//2,N//2),uCoverage=rgba([.5,0,0,0],N//4,N//4))
 uni=dict(uPhaseBlack=(0.,)*4,uWhite=1000.,uCfaPattern=cfa,uCameraDomain=(1.,1.,1.),uAlphaScale=.8,uAlphaBias=.1,uHasShadow=hasShadow,uHasShort=hasShort)
 return draw(programs['combine'],texs,uni,2)
for cfa in range(4):
 # Rejected / absent auxiliary groups leave normal reference mean and coverage.
 for hs,hh in [(0,0),(1,1)]:
  out,ev=combine([.2,.3,.4],[.001]*3,[2.0]*3,[200,300,300,400],hs,hh,cfa=cfa)
  check(np.allclose(out[8,8],[.2,.3,.4,.5],atol=1e-6),'normal midtone invariant');check(np.all(ev[8,8,:2]==0),'no false contribution')
 out,ev=combine([.02]*3,[.01]*3,[2.]*3,[20]*4,cfa=cfa)
 check(np.allclose(out[8,8,:3],[.02+(.01-.02)*4/19]*3,atol=1e-6),'shadow weighted mean');check(np.allclose(ev[8,8,0],4/19),'shadow alpha')
 out,ev=combine([.02]*3,[.001]*3,[2.]*3,[20]*4,sw=(4,0,4),cfa=cfa);check(np.allclose(out[8,8,:3],.02),'one missing channel cannot recolor')
 out,ev=combine([1.]*3,[.001]*3,[3.4,2.1,1.4],[1000]*4,cfa=cfa);check(np.allclose(out[8,8,:3],[3.4,2.1,1.4],atol=1e-6),'real >1 highlight radiance and color');check(ev[8,8,1]==1,'full short ownership')
 enc=draw(programs['encodeRange'],dict(uSource=out),dict(uNormalizationScale=.25))[0];check(np.allclose(enc[8,8],[.85,.525,.35,.5],atol=1e-6),'headroom encoded once; alpha intact')
 out,ev=combine([1.]*3,[.001]*3,[.3,2.1,1.4],[1000]*4,cfa=cfa);check(np.allclose(out[8,8,:3],1.),'inconsistent short reject')
 out,ev=combine([1.]*3,[.001]*3,[3.4,2.1,1.4],[1000]*4,hw=(0,.5,.5),cfa=cfa);check(np.allclose(out[8,8,:3],1.),'short missing channel reject')
print(f'PASS {checks} GPU assertions; actual isolated gather, combination and headroom encoder; no full Android/Camera2 or HDRNet validation')
