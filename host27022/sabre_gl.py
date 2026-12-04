from gles_harness import *
import sys
from pathlib import Path
E=Path(sys.argv[1]);N=32;Q=16384.;pad=4
names=['Iris26998GlesMgcSabreResolveShaders__getConvertToInt','GlesMgcGreenDemosaicShaders__getSabreGreenAtColor','Iris26998GlesMgcSabreResolveShaders__getResolveOutput']
progs=[program((E/(n+'.frag')).read_text(),(E/(n+'.vert')).read_text()) for n in names]
print('PASS all three exact Kotlin-expanded production shader pairs link')
def texture(w,h,fmt,data=None):
 t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));g('BindTexture',None,U,U)(0xde1,t.value);g('TexStorage2D',None,U,I,U,I,I)(0xde1,1,fmt,w,h)
 if data is not None:
  data=np.ascontiguousarray(data,dtype=np.float32);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,w,h,0x1908,0x1406,data.ctypes.data)
 for key in (0x2800,0x2801):g('TexParameteri',None,U,U,I)(0xde1,key,0x2600)
 for key in (0x2802,0x2803):g('TexParameteri',None,U,U,I)(0xde1,key,0x812f)
 return t.value
def draw(p,w,h,target,texs,uni,read=False):
 fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,target,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 g('UseProgram',None,U)(p)
 for i,(n,t) in enumerate(texs.items()):
  g('ActiveTexture',None,U)(0x84c0+i);g('BindTexture',None,U,U)(0xde1,t);loc=g('GetUniformLocation',I,U,S)(p,n.encode());assert loc>=0,n;g('Uniform1i',None,I,I)(loc,i)
 for n,v in uni.items():
  loc=g('GetUniformLocation',I,U,S)(p,n.encode());assert loc>=0,n
  if isinstance(v,tuple):
   if len(v)==2:g('Uniform2i',None,I,I,I)(loc,*v)
   else:g('Uniform3f',None,I,F,F,F)(loc,*v)
  else:g('Uniform1f',None,I,F)(loc,v)
 g('Disable',None,U)(0x0be2);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3)
 out=None
 if read:
  out=np.zeros((h,w,4),np.uint32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x8d99,0x1405,out.ctypes.data);out=out[:,:,:3]/65535.
 assert g('GetError',U)()==0
 g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));return out
def run(rgb,red,weight,gains=(1.,1.,1.),shading=(1.,1.,1.,1.)):
 a=np.concatenate((rgb,np.ones((N,N,1),np.float32)),axis=2);texs=[texture(N,N,0x881a,a),texture(1,1,0x881a,np.array(shading).reshape(1,1,4)),texture(N+8,N+8,0x8233),texture(N+8,N+8,0x8233),texture(N,N,0x8d76)]
 A,B,C0,D,O=texs
 draw(progs[0],N+8,N+8,C0,{'uAccumulated':A,'uLensShading':B},{'uImageSize':(N,N),'uRedSite':red,'uQuantizationScale':Q})
 draw(progs[1],N+8,N+8,D,{'uBalanced':C0},{'uPlaneSize':(N+8,N+8)})
 out=draw(progs[2],N,N,O,{'uAccumulated':A,'uConverted':C0,'uGreen':D,'uLensShading':B},{'uImageSize':(N,N),'uPlaneSize':(N+8,N+8),'uRedSite':red,'uBlendBias':weight,'uBlendScale':0.,'uInverseQuantizationScale':1./Q,'uFinalGains':gains},True)
 g('DeleteTextures',None,I,C.POINTER(U))(5,(U*5)(*texs));return out
Y,X=np.indices((N,N));slice0=np.s_[4:-4,4:-4];cases=0
for red in [(0,0),(1,0),(0,1),(1,1)]:
 for weight in [0.,.5,1.]:
  for v in [0.,.003,.3,1.,1.4]:
   out=run(np.full((N,N,3),v),red,weight);assert np.max(abs(out[slice0]-min(v,1.)))<.0005,(v,red,weight,out[10,10]);cases+=1
  for pattern,scalar in enumerate([np.where(X<16,.03,.75),np.where(X+Y<32,.02,.8)]):
   out=run(np.repeat(scalar[:,:,None],3,axis=2),red,weight);spread=np.max(np.ptp(out[slice0],axis=2));assert spread<.001,(red,weight,pattern,spread);cases+=1
  col=np.broadcast_to([.2,.4,.55],(N,N,3));out=run(col,red,weight);assert np.max(abs(out[slice0]-col[slice0]))<.001;cases+=1
  col=np.broadcast_to([.2,.3,.4],(N,N,3));out=run(col,red,weight,(.5,1.,.7),(2.,4/3,4/3,1.));assert np.max(abs(out[slice0]-[.2,.4,.28]))<.001;cases+=1
print(f'PASS {cases} exact three-pass integer-texture resolve fixtures, four CFA shifts, coverage endpoints, neutral/colored flat fields, vertical/diagonal edges, clipped values and common-white lens shading')
