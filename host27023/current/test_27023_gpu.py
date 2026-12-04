from test_aux_gl import *
# 64 Bayer quads, 128 RAW pixels; 20-RAW-pixel forward translation.
s=64; grid=16; y,x=np.mgrid[:s,:s]; ref=rgba(0,s,s).copy();
for c in range(4):ref[:,:,c]=64+200+20*c+70*np.sin(x*.7)+50*np.cos(y*.6)
alt=ref.copy(); alt[:,10:]=64+(ref[:,:-10]-64)/2
flow=rgba([20/128,0,0,0],1,1); rev=rgba([-20/128,0,0,0],1,1)
u=dict(uRawSize=(128,128),uGridSize=(grid,grid),uFlowScaleOffset=(0.,0.,.5,.5),uReverseScaleOffset=(0.,0.,.5,.5),uCfaPattern=0,uRefBlack=(64.,)*4,uAltBlack=(64.,)*4,uWhite=1024.,uExposureScale=2.,uShort=1,uReferenceShot=(.00001,)*4,uReferenceRead=(.000001,)*4,uAuxShot=(.00002,)*4,uAuxRead=(.000004,)*4)
t=dict(uReference=ref,uAlternate=alt,uFlow=flow,uReverseFlow=rev)
e=draw(programs['alignmentEvidence27023'],t,u,w=grid,h=grid)[0]
assert np.min(e[3:12,3:10,0])>.99
v=dict(uFlowScaleOffset=u['uFlowScaleOffset'],uReverseScaleOffset=u['uReverseScaleOffset'],uRawSize=u['uRawSize'],uShort=1)
t2=dict(uEvidence=e,uFlow=flow,uReverseFlow=rev)
w=draw(programs['corroborate27023'],t2,v,w=grid,h=grid)[0]; assert w[7,6,0]>.99
for bad in [rgba([0,0,0,0],1,1),rgba([-.15625,0,.06,0],1,1)]:
 t['uReverseFlow']=bad; b=draw(programs['alignmentEvidence27023'],t,u,w=grid,h=grid)[0];assert not b[:,:,0].any()
t['uReverseFlow']=rev;t['uAlternate']=alt+300;b=draw(programs['alignmentEvidence27023'],t,u,w=grid,h=grid)[0];assert np.max(b[3:12,3:10,0])<.1
bad=e.copy();bad[7,8,0]=0;t2['uEvidence']=bad;w=draw(programs['corroborate27023'],t2,v,w=grid,h=grid)[0];assert w[7,6,0]==0
flat=e.copy();flat[:,:,2]=0;t2['uEvidence']=flat;w=draw(programs['corroborate27023'],t2,v,w=grid,h=grid)[0];assert not w[:,:,0].any()
print('PASS reciprocal >15px translation, inconsistent reverse, unstable flow, exposure mismatch, conflicting witness and flat-only veto')
# exact coverage of odd dimensions, including a single valid pixel
for h,w in [(17,31),(33,65),(1,1)]:
 a=np.zeros((h,w,4),np.float32);a[-1,-1,1]=.5;a[0,0,0]=.1;a[:,0,3]=.01
 out=draw(programs['coverageReduction27023'],dict(uEvidence=a),{},w=(w+15)//16,h=(h+15)//16)[0].sum((0,1));assert np.allclose(out,[1,1,h,h*w]),out
print('PASS exact coverage incl single highlight and partial blocks')
# Same phase native samples, translated, each Bayer order.
for cfa,order in enumerate(phase_orders):
 t=dict(uReference=ref[:,:,order],uAlternate=alt[:,:,order],uFlow=flow)
 u=dict(uFlowScaleOffset=(0.,0.,.5,.5),uGridSize=(grid,grid),uCfaPattern=cfa,uRefBlack=(64.,)*4,uAltBlack=(64.,)*4,uWhite=1024.)
 m=draw(programs['patchMoments'],t,u,w=grid*4,h=grid)[0]
 for i in range(4):
  p=ref[26:34,26:34,i];a=alt[26:34,36:44,i];p=(p-64)/960;a=(a-64)/960
  # cell 7,7 -> center 30,30 minus 4
  assert np.allclose(m[7,7*4+i],[p.mean(),a.mean(),p.var(ddof=1),a.var(ddof=1)],atol=2e-7),m[7,7*4+i]
 t['uAlternate']=alt[:,:,order].copy();t['uAlternate'][26,36,:]=1024
 z=draw(programs['patchMoments'],t,u,w=grid*4,h=grid)[0];assert not z[7,28:32].any()
print('PASS empirical patch GPU moments vs independent CPU, all CFA, clipping veto')
