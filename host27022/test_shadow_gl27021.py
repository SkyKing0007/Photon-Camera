# Uses the exact Kotlin-generated shader, not a CPU reimplementation of its evidence.
from test_aux_gl import *
NQ=64; rawN=NQ*2; M=np.s_[8:-12,8:-12]
y,x=np.indices((NQ,NQ)); signal=.036+.008*np.sin(x*.47)+.007*np.cos(y*.51)
r=rgba(np.repeat(signal[...,None],4,axis=-1)*1000,NQ,NQ)
flow=rgba([0,0,0,0],1,1)
u={'uRawSize':(rawN,rawN),'uGridSize':(NQ,NQ),'uFlowScaleOffset':(0.,0.,.5,.5),'uCfaPattern':0,'uRefBlack':(0.,)*4,'uAltBlack':(0.,)*4,'uWhite':1000.,'uExposureScale':.2,'uShort':0,'uReferenceShot':(0.,)*4,'uReferenceRead':(1e-10,)*4,'uAuxShot':(0.,)*4,'uAuxRead':(1e-10,)*4}
def ev(alt,dx=0,short=False,variation=0.):
 v=u.copy();v['uShort']=int(short);v['uExposureScale']=2. if short else .2
 return draw(programs['alignmentEvidence'],{'uReference':r,'uAlternate':alt,'uFlow':rgba([dx/rawN,0,variation/rawN,0],1,1)},v,w=NQ,h=NQ)[0]
def q(e):
 t=e[M]; good=(t[:,:,0]>=.65)&(t[:,:,1]>=.5)&(t[:,:,2]>0)
 return np.sqrt(max(0.,np.sum(t[:,:,3][good])/np.sum(t[:,:,2][good]))) if np.any(good) else 0.
checks=0
def check(c,label):
 global checks
 assert bool(c),label
 checks+=1
for cfa in range(4):
 u['uCfaPattern']=cfa
 for factor in (1.,.8,.2):
  a=rgba(np.repeat((.036+factor*(signal-.036))[...,None],4,axis=-1)*5000,NQ,NQ)
  e=ev(a); quality=q(e); check(abs(quality-factor)<.03,('noise-corrected RAW sharpness',factor,quality));print('CFA',cfa,'gradient scale',factor,'measured',quality)
 a=np.roll(r*5,8,axis=1); e=ev(a,16);check(np.min(e[M][...,0])>.99,'correct shadow translation > legacy short limit');check(abs(q(e)-1)<.02,'translated sharpness')
 e=ev(np.roll(r*.5,8,axis=1),16,True);check(np.max(e[...,0])==0,'short >15 still rejected')
 e=ev(a,16,False,6);check(np.max(e[...,0])==0,'unstable local shadow displacement rejected')
 e=ev(r*5+160);check(np.max(e[M][...,0])==0,'shadow mismatch veto')
 # Only short may borrow locally unobserved evidence.
 e=rgba([1,1,.02,.02],NQ,NQ).copy();e[32,32]=[0,0,0,0]
 w=draw(programs['corroborate'],{'uEvidence':e,'uFlow':flow},{'uFlowScaleOffset':(0.,0.,.5,.5),'uRawSize':(rawN,rawN),'uShort':0},w=NQ,h=NQ)[0]
 check(w[32,32,0]==0,'no invented shadow support')
 e=ev(r*5);w=draw(programs['corroborate'],{'uEvidence':e,'uFlow':flow},{'uFlowScaleOffset':(0.,0.,.5,.5),'uRawSize':(rawN,rawN),'uShort':0},w=NQ,h=NQ)[0];check(np.min(w[M][...,0])>.99,'valid gain local support')
print('PASS role-specific GPU sharpness, stable translation, mismatch, no shadow borrowing and short safety',checks)
