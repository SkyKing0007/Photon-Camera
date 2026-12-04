# Actual shader execution with real 27019 Resolve, not CPU approximations.
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).parent))
from gles_harness import *
import importlib.util
E=Path(sys.argv[1]); R=Path(sys.argv[2]); sys.argv=[sys.argv[0],str(E)]
# Reuse the exact 27019 three-pass GPU resolve regression.
spec=importlib.util.spec_from_file_location('old_resolve',R); old=importlib.util.module_from_spec(spec);spec.loader.exec_module(old)
N=32;Q=16384.;checks=0
D=Path(__file__).parent/'expanded'
programs={name:program((D/(name+'.frag')).read_text()) for name in ['alignmentEvidence','corroborate','dualScene','finishHdr','evidenceProbe','finalEvidence27021']}
def check(c,label):
 global checks
 assert bool(c),label;checks+=1
# The draw helper supports real unsigned 16-bit output from the old resolve.
def run(name,textures,uniforms,n=1,w=N,h=N):
 p=programs[name];g('UseProgram',None,U)(p);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value)
 targets=[];ids=[]
 for i in range(n):
  t=old.texture(w,h,0x8814);targets.append(t);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0+i,0xde1,t,0)
 g('DrawBuffers',None,I,C.POINTER(U))(n,(U*n)(*[0x8ce0+i for i in range(n)]));assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 for i,(name,arr) in enumerate(textures.items()):
  g('ActiveTexture',None,U)(0x84c0+i)
  if arr.dtype==np.uint16:
   t=old.texture(arr.shape[1],arr.shape[0],0x8d76);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,arr.shape[1],arr.shape[0],0x8d99,0x1403,arr.ctypes.data)
  else:t=old.texture(arr.shape[1],arr.shape[0],0x8814,arr)
  ids.append(t);g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(p,name.encode()),i)
 for k,v in uniforms.items():
  loc=g('GetUniformLocation',I,U,S)(p,k.encode());assert loc>=0,k
  if isinstance(v,int):g('Uniform1i',None,I,I)(loc,v)
  elif isinstance(v,float):g('Uniform1f',None,I,F)(loc,v)
  elif len(v)==2:g('Uniform2i',None,I,I,I)(loc,*v)
  elif len(v)==3:g('Uniform3f',None,I,F,F,F)(loc,*v)
  else:g('Uniform4f',None,I,F,F,F,F)(loc,*v)
 g('Disable',None,U)(0x0be2);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3)
 outs=[]
 for i in range(n):
  g('ReadBuffer',None,U)(0x8ce0+i);a=np.zeros((h,w,4),np.float32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1406,a.ctypes.data);outs.append(a)
 assert g('GetError',U)()==0
 g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(len(targets+ids),(U*len(targets+ids))(*(targets+ids)));g('ActiveTexture',None,U)(0x84c0)
 return outs
def rgba(v,h=N,w=N):return np.ascontiguousarray(np.broadcast_to(np.asarray(v,np.float32),(h,w,4)))
def ui(rgb):return np.ascontiguousarray(np.round(np.concatenate((rgb,np.ones((N,N,1))),axis=-1)*65535).astype(np.uint16))
orders=[[0,1,2,3],[1,0,3,2],[2,3,0,1],[3,2,1,0]]
for cfa,order in enumerate(orders):
 y,x=np.indices((N//2,N//2));signal=.12+.006*x+.004*y
 raw=rgba(np.stack([signal,signal,signal,signal],-1)*1000,N//2,N//2)
 common={'uFlow':rgba([0,0,0,0],1,1),'uReference':raw,'uAlternate':raw*.25}
 un={'uRawSize':(N,N),'uGridSize':(N//2,N//2),'uFlowScaleOffset':(0.,0.,.5,.5),'uCfaPattern':cfa,'uRefBlack':(0.,)*4,'uAltBlack':(0.,)*4,'uWhite':1000.,'uExposureScale':4.,'uShort':1,'uReferenceShot':(.00001,)*4,'uReferenceRead':(.000001,)*4,'uAuxShot':(.00004,)*4,'uAuxRead':(.000016,)*4}
 ev=run('alignmentEvidence',common,un,w=N//2,h=N//2)[0]
 check(np.min(ev[4:-4,4:-4,0])>.99,'valid exposure-normalized alignment')
 common['uAlternate']=raw*.25+100;bad=run('alignmentEvidence',common,un,w=N//2,h=N//2)[0];check(np.max(bad[4:-4,4:-4,0])<.01,'mismatch rejected')
 common['uFlow']=rgba([.6,0,0,0],1,1);bad=run('alignmentEvidence',common,un,w=N//2,h=N//2)[0];check(np.max(bad[:,:,0])==0,'excess motion reject')
 local=rgba([1,1,.02,1],N//2,N//2);local[7,7]=[0,0,0,1];local[7,9]=[0,1,.02,1]
 un2={'uRawSize':(N,N),'uFlowScaleOffset':(0.,0.,.5,.5),'uShort':1}
 out=run('corroborate',{'uEvidence':local,'uFlow':rgba([0,0,0,0],1,1)},un2,w=N//2,h=N//2)[0];check(out[7,7,0]==0 and out[7,9,0]==0,'mismatch cannot lend support')
 local[7,9]=[1,1,.02,1];out=run('corroborate',{'uEvidence':local,'uFlow':rgba([0,0,0,0],1,1)},un2,w=N//2,h=N//2)[0];check(abs(out[7,7,0]-.5)<1e-6,'clipped context borrowing')
 # Two separate Resolve passes: no reduction of normal shadow precision prior to resolve.
 normal=np.full((N,N,3),.02,np.float32);normal[:,N//2:]=1.;high=normal.copy();high[:,N//2:]=[3.2,2.6,1.8]
 n=rgba([.02*15,.02*15,.02*15,15]);n[:,N//2:]=[15,15,15,15]
 gbs=rgba([15,15,0,0]);a=rgba([1.6,1.3,.9,.5]);ag=rgba([.5,.5,0,0]);ref=rgba([20]*4,N//2,N//2);ref[:,N//4:]=1000
 texs={'uNormalColor':n,'uNormalGb':gbs,'uShadowColor':n,'uShadowGb':gbs,'uShortColor':a,'uShortGb':ag,'uReferenceExtracted':ref,'uCoverage':rgba([.8,0,0,0],N//4,N//4)}
 q=.125;uni={'uPhaseBlack':(0.,)*4,'uWhite':1000.,'uCfaPattern':cfa,'uCameraDomain':(1.,1.,1.),'uAlphaScale':.8,'uAlphaBias':.1,'uHasShadow':0,'uHasShort':1,'uNormalizationScale':q}
 ns,e,hs=run('dualScene',texs,uni,3);check(np.max(abs(ns[:,:,:3]-normal))<1e-6,'unscaled NORMAL scene')
 check(np.max(abs(hs[8,24,:3]-high[8,24]*q))<1e-6 and e[8,24,1]>.999,'encoded separate highlight')
 red=(cfa&1,cfa>>1)
 normalRes=old.run(ns[:,:,:3],red,.5);shortRes=old.run(hs[:,:,:3],red,.5)
 final=run('finishHdr',{'uNormalResolved':ui(normalRes),'uShortResolved':ui(shortRes),'uEvidence':e},{'uRedSite':red,'uNormalizationScale':q})[0]
 check(np.max(abs(final[5:12,5:12,:3]/q-normalRes[5:12,5:12]))<2e-5,'baseline restores NORMAL radiance')
 check(np.max(abs(final[8,24,:3]/q-high[8,24]))<.01,'real recovered radiance survives integer resolve')
 # Rejected short cannot replace original or darken the reference.
 final=run('finishHdr',{'uNormalResolved':ui(normalRes),'uShortResolved':ui(np.zeros_like(shortRes)),'uEvidence':e},{'uRedSite':red,'uNormalizationScale':q})[0]
 check(np.max(abs(final[:,:,:3]/q-normalRes))<2e-5,'dark inconsistent short fallback')
 valid=run('finalEvidence27021',{'uNormalResolved':ui(normalRes),'uShortResolved':ui(shortRes),'uEvidence':e},{'uRedSite':red,'uNormalizationScale':q,'uGridSize':(N,N)})[0]
 rejected=run('finalEvidence27021',{'uNormalResolved':ui(normalRes),'uShortResolved':ui(np.zeros_like(shortRes)),'uEvidence':e},{'uRedSite':red,'uNormalizationScale':q,'uGridSize':(N,N)})[0]
 check(valid[8,24,0]>.99 and valid[8,8,0]==0,'final evidence matches accepted highlight')
 check(np.max(rejected[:,:,0])==0,'final evidence tracks veto')
print(f'PASS {checks} integrated shader assertions, exact donor Resolve twice, four CFA offsets, local and global evidence, exposure transport and fallback')
