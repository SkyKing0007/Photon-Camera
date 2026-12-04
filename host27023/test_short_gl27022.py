# Exact runtime shader: independent reference structure, photometric veto, motion and context.
from test_aux_gl import *
NQ=64; rawN=NQ*2; mid=np.s_[8:-8,8:-8]; y,x=np.indices((NQ,NQ))
base=.12+.04*np.sin(x*.71)+.03*np.cos(y*.55)
flat=np.full((NQ,NQ),.12)
def quad(a):return rgba(np.repeat(a[...,None],4,axis=-1)*1000,NQ,NQ)
def ev(ref,alt,dx=0,noise=1e-10,cfa=0):
 u={'uRawSize':(rawN,rawN),'uGridSize':(NQ,NQ),'uFlowScaleOffset':(0.,0.,.5,.5),'uCfaPattern':cfa,'uRefBlack':(0.,)*4,'uAltBlack':(0.,)*4,'uWhite':1000.,'uExposureScale':4.,'uShort':1,'uReferenceShot':(0.,)*4,'uReferenceRead':(noise,)*4,'uAuxShot':(0.,)*4,'uAuxRead':(noise,)*4}
 return draw(programs['alignmentEvidence'],{'uReference':quad(ref),'uAlternate':quad(alt),'uFlow':rgba([dx/rawN,0,0,0],1,1)},u,w=NQ,h=NQ)[0]
checks=0
def check(c,label):
 global checks
 assert bool(c),label
 checks+=1
for cfa in range(4):
 e=ev(base,base/4,cfa=cfa)[mid];check(np.mean(e[...,0]>.99)>.99,'valid short exposure match');check(np.mean(e[...,2]>=.002)>.99,'actual informative reference')
 e=ev(flat,flat/4,cfa=cfa)[mid];check(np.max(e[...,2])==0,'flat has no independent structural evidence')
 e=ev(base,base/4+.15,cfa=cfa)[mid];check(np.max(e[...,0])==0,'photometric mismatch veto');check(np.mean(e[...,2]>=.002)>.99,'mismatched structure remains in denominator')
 e=ev(base,np.roll(base/4,4,axis=1),dx=8,cfa=cfa)[mid];check(np.mean(e[...,0]>.99)>.99,'correct short translation')
 e=ev(base,np.roll(base/4,8,axis=1),dx=16,cfa=cfa)[mid];check(np.max(e[...,0])==0 and np.min(e[...,3])==2,'hard motion veto explicit')
 e=ev(np.ones_like(base),base/4,cfa=cfa)[mid];check(np.max(e[...,1])==0,'clipped ref unobservable')
 # Same aligned signal with noise greater than structure: do not hallucinate structure.
 e=ev(base,base/4,noise=.03,cfa=cfa)[mid];check(np.max(e[...,2])==0,'noise floor removes unreliable structure')
 # Clipped context only borrows from at least three textured, consistent neighbours.
 for texture,expect in [(0.,0.),(.02,.5)]:
  evidence=rgba([1,1,texture,1],NQ,NQ).copy();evidence[32,32]=[0,0,0,1]
  w=draw(programs['corroborate'],{'uEvidence':evidence,'uFlow':rgba([0,0,0,0],1,1)},{'uFlowScaleOffset':(0.,0.,.5,.5),'uRawSize':(rawN,rawN),'uShort':1},w=NQ,h=NQ)[0];check(abs(w[32,32,0]-expect)<1e-6,'textured clipped context')
print('PASS',checks,'new physical short alignment/texture/motion/clipping GPU assertions across four CFA phases')
