from pathlib import Path
import ctypes as C, numpy as np,re,textwrap,os
os.environ.update(LIBGL_ALWAYS_SOFTWARE='1',EGL_PLATFORM='surfaceless',GALLIUM_DRIVER='llvmpipe',MESA_LOADER_DRIVER_OVERRIDE='swrast',LP_NUM_THREADS='4')
root=Path(os.environ.get("PHOTON_27014_TEST_ROOT",Path(__file__).resolve().parents[1])); prefix='app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129';
P=C.c_void_p;I=C.c_int;U=C.c_uint;F=C.c_float;S=C.c_char_p
E=C.CDLL('libEGL.so.1');E.eglGetProcAddress.restype=P;E.eglGetProcAddress.argtypes=[S]
def e(n,r,*args):f=getattr(E,'egl'+n);f.restype=r;f.argtypes=args;return f
def g(n,r,*args):return C.CFUNCTYPE(r,*args)(E.eglGetProcAddress(('gl'+n).encode()))
a=lambda *v:(I*len(v))(*v)
d=C.CFUNCTYPE(P,U,P,C.POINTER(I))(E.eglGetProcAddress(b'eglGetPlatformDisplayEXT'))(0x31dd,None,None);major=I();minor=I();assert e('Initialize',U,P,C.POINTER(I),C.POINTER(I))(d,C.byref(major),C.byref(minor));assert e('BindAPI',U,U)(0x30a0);cfg=P();num=I();assert e('ChooseConfig',U,P,C.POINTER(I),C.POINTER(P),I,C.POINTER(I))(d,a(0x3040,0x40,0x3033,1,0x3024,8,0x3023,8,0x3022,8,0x3038),C.byref(cfg),1,C.byref(num)) and num.value>0
surf=e('CreatePbufferSurface',P,P,P,C.POINTER(I))(d,cfg,a(0x3057,1,0x3056,1,0x3038));ctx=e('CreateContext',P,P,P,P,C.POINTER(I))(d,cfg,None,a(0x3098,3,0x3038));assert e('MakeCurrent',U,P,P,P,P)(d,surf,surf,ctx)
print('GLES',g('GetString',S,U)(0x1f02),g('GetString',S,U)(0x1f01))
assert b'llvmpipe' in g('GetString',S,U)(0x1f01)
def literal(path,name):
 s=path.read_text();m=re.search(r'\bval '+name+r' = """\n(.*?)\n\s*"""\.trimIndent\(\)',s,re.S);assert m,(path,name);return textwrap.dedent(m[1])
def compileShader(typ,src):
 sh=g('CreateShader',U,U)(typ);ss=S(src.encode());g('ShaderSource',None,U,I,C.POINTER(S),C.POINTER(I))(sh,1,C.byref(ss),None);g('CompileShader',None,U)(sh);ok=I();g('GetShaderiv',None,U,U,C.POINTER(I))(sh,0x8b81,C.byref(ok));
 if not ok.value:
  b=C.create_string_buffer(65536);g('GetShaderInfoLog',None,U,I,P,P)(sh,len(b),None,b);raise RuntimeError(b.value.decode())
 return sh
vert='#version 300 es\nout vec2 vTexCoord;void main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);vTexCoord=p;gl_Position=vec4(p*2.-1.,0.,1.);}'
def program(frag,vs=vert):
 p=g('CreateProgram',U)();a=compileShader(0x8b31,vs);b=compileShader(0x8b30,frag)
 for sh in [a,b]:g('AttachShader',None,U,U)(p,sh)
 g('LinkProgram',None,U)(p);ok=I();g('GetProgramiv',None,U,U,C.POINTER(I))(p,0x8b82,C.byref(ok));
 if not ok.value:
  b=C.create_string_buffer(65536);g('GetProgramInfoLog',None,U,I,P,P)(p,len(b),None,b);raise RuntimeError(b.value.decode())
 for sh in [a,b]:g('DeleteShader',None,U)(sh)
 return p
def tex(img,storage=0x8814):
 h,w=img.shape[:2];t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));g('BindTexture',None,U,U)(0xde1,t.value);g('TexStorage2D',None,U,I,U,I,I)(0xde1,1,storage,w,h);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,w,h,0x1908,0x1406,img.ctypes.data) if storage!=0x8058 else None;g('TexParameteri',None,U,U,I)(0xde1,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0xde1,0x2800,0x2600);return t.value
def render(frag,src,uniforms={},vs=vert,luts=(),input16=False,output8=False,extra=()):
 src=np.ascontiguousarray(src,dtype=np.float32);h,w=src.shape[:2];p=program(frag,vs);g('UseProgram',None,U)(p);out=np.zeros_like(src);ti=tex(src,0x881a if input16 else 0x8814);to=tex(out,0x8058 if output8 else 0x8814);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,to,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 g('ActiveTexture',None,U)(0x84c0);g('BindTexture',None,U,U)(0xde1,ti)
 ts=[]
 for unit in luts:
  t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));ts.append(t.value);g('ActiveTexture',None,U)(0x84c0+unit);g('BindTexture',None,U,U)(0x806f,t.value);g('TexStorage3D',None,U,I,U,I,I,I)(0x806f,1,0x8814,2,2,2);data=np.tile(np.array([0,1,1.2,1],np.float32),8);g('TexSubImage3D',None,U,I,I,I,I,I,I,I,U,U,P)(0x806f,0,0,0,0,2,2,2,0x1908,0x1406,data.ctypes.data);g('TexParameteri',None,U,U,I)(0x806f,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0x806f,0x2800,0x2600)
 for unit, data in extra:
  g("ActiveTexture",None,U)(0x84c0+unit);t=tex(data,0x881a);ts.append(t);g("TexParameteri",None,U,U,I)(0xde1,0x2801,0x2601);g("TexParameteri",None,U,U,I)(0xde1,0x2800,0x2601)
 for n,val in uniforms.items():
  loc=g('GetUniformLocation',I,U,S)(p,n.encode());assert loc>=0,(n,'missing uniform')
  if isinstance(val,int):g('Uniform1i',None,I,I)(loc,val)
  elif isinstance(val,float):g('Uniform1f',None,I,F)(loc,val)
  elif len(val)==2:g('Uniform2f',None,I,F,F)(loc,*val)
  elif len(val)==3 and all(isinstance(a,int) for a in val):g('Uniform3i',None,I,I,I,I)(loc,*val)
  elif len(val)==3:g('Uniform3f',None,I,F,F,F)(loc,*val)
  elif len(val)==4:g('Uniform4f',None,I,F,F,F,F)(loc,*val)
  elif len(val)==9:g('UniformMatrix3fv',None,I,I,U,P)(loc,1,0,np.asarray(val,np.float32).ctypes.data)
  elif len(val)==256:
   if isinstance(val[0],(float,np.floating)):
    storage=np.asarray(val,np.float32);g('Uniform4fv',None,I,I,P)(loc,64,storage.ctypes.data)
   else:
    storage=np.asarray(val,np.int32);g('Uniform4iv',None,I,I,P)(loc,64,storage.ctypes.data)
  else:raise ValueError(n)
 g('Disable',None,U)(0xbd0);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3);
 if output8:
  bytes_out=np.zeros_like(src,dtype=np.uint8);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1401,bytes_out.ctypes.data);out=bytes_out.astype(np.float32)/255.
 else:g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1406,out.ctypes.data)
 assert g('GetError',U)()==0
 g('DeleteProgram',None,U)(p);g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(2+len(ts),(U*(2+len(ts)))(ti,to,*ts));g('ActiveTexture',None,U)(0x84c0);return out

def rgb_input(x):
 x=np.asarray(x,np.float32).reshape(-1,3);assert len(x)%256==0
 return np.concatenate([x,np.ones((len(x),1),np.float32)],axis=1).reshape(-1,256,4)
