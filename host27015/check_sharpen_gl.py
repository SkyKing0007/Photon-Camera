from gles_harness import *
from pathlib import Path
import os
p=Path(os.environ['PHOTON_27015_SHADER_ROOT'])
for f in p.glob('*.frag'):
 print('PASS actual Mesa GLES compile/link',f.name,program(f.read_text()))
frag='#version 300 es\nprecision highp float; precision highp int;\nuniform highp sampler2D uInput;\nlayout(location=0) out vec4 oColor;\nfloat luma(ivec2 p){return 0.;}\n'+(p/'kernel.glsl').read_text()+'\nvoid main(){float d=texelFetch(uInput,ivec2(gl_FragCoord.xy),0).r; oColor=vec4(bandResponse(0,d),bandResponse(1,d),bandResponse(2,d),1.);}'
pr=program(frag);g('UseProgram',None,U)(pr)
curves=np.fromstring((p/'curves.txt').read_text(),sep=' ',dtype=np.float32);assert len(curves)==84
x=np.array([0,.0001,.0002,.0005,.001,.0015,.00433333,.008,.0088,.01,.014,.02,.024,.03,1,1.405,2,3],np.float32)
delta=curves[:54].reshape(18,3);packed=np.column_stack([x,delta]).astype(np.float32);ds=(np.diff(delta,axis=0)/np.diff(x)[:,None]).astype(np.float32)
legacy=curves[54:];lx=legacy[:15].reshape(3,5);ly=legacy[15:].reshape(3,5);sl=(np.diff(ly,axis=1)/np.diff(lx,axis=1)).astype(np.float32)
def uniform(name,fn,count,vals):
 loc=g('GetUniformLocation',I,U,S)(pr,name.encode());assert loc>=0,name
 data=np.ascontiguousarray(vals,dtype=np.float32);g(fn,None,I,I,P)(loc,count,data.ctypes.data)
uniform('uKnots','Uniform1fv',12,lx[:,:4]);uniform('uValues','Uniform1fv',12,ly[:,:4]);uniform('uSlopes','Uniform1fv',12,sl);uniform('uSharpenResponse','Uniform4fv',18,packed);uniform('uSharpenSlope','Uniform3fv',17,ds)
val=np.unique(np.concatenate([np.linspace(-4,4,300,dtype=np.float32),x,-x,np.linspace(-.04,.04,400,dtype=np.float32)]));v=np.zeros((1,len(val),4),np.float32);v[0,:,0]=val
texin=tex(v);texout=tex(np.zeros_like(v));g('ActiveTexture',None,U)(0x84c0);g('BindTexture',None,U,U)(0xde1,texin);g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,b'uInput'),0)
fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,texout,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
g('Viewport',None,I,I,I,I)(0,0,len(val),1)
for photo in [0,1]:
 g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,b'uPhotoContrast27015'),photo);g('DrawArrays',None,U,I,I)(4,0,3);out=np.zeros_like(v);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,len(val),1,0x1908,0x1406,out.ctypes.data);assert g('GetError',U)()==0
 expected=[];mag=abs(val)
 for b in range(3):
  if photo and b<2: y=mag+np.interp(mag,x,delta[:,b])
  else:
   idx=np.clip(np.searchsorted(lx[b,:4],mag,side='right')-1,0,3);y=ly[b,idx]+sl[b,idx]*(mag-lx[b,idx])
  expected.append(y*np.sign(val))
 err=np.max(abs(out[0,:,:3]-np.array(expected).T));assert err<2e-6,err
 print('PASS Mesa GLES executed runtime bandResponse', 'Photo' if photo else 'legacy',len(val),'signed samples, max abs error',err)
