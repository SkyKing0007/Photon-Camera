import ctypes as C, os, re, textwrap, sys
from pathlib import Path
import numpy as np
os.environ['EGL_PLATFORM']='surfaceless';os.environ['LIBGL_ALWAYS_SOFTWARE']='1'
E=C.CDLL('libEGL.so.1'); P=C.c_void_p; I=C.c_int; U=C.c_uint; F=C.c_float

def egl(n,ret,args):
 f=getattr(E,n);f.restype=ret;f.argtypes=args;return f
getDisplay=egl('eglGetDisplay',P,[P]); init=egl('eglInitialize',U,[P,C.POINTER(I),C.POINTER(I)]);bind=egl('eglBindAPI',U,[U]); choose=egl('eglChooseConfig',U,[P,C.POINTER(I),C.POINTER(P),I,C.POINTER(I)]); createS=egl('eglCreatePbufferSurface',P,[P,P,C.POINTER(I)]); createC=egl('eglCreateContext',P,[P,P,P,C.POINTER(I)]); current=egl('eglMakeCurrent',U,[P,P,P,P]);proc=egl('eglGetProcAddress',P,[C.c_char_p]);
d=getDisplay(None);a,b=I(),I();assert init(d,C.byref(a),C.byref(b));assert bind(0x30a0)
attrs=(I*13)(0x3033,1,0x3040,0x40,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038);cfg=P();n=I();assert choose(d,attrs,C.byref(cfg),1,C.byref(n)) and n.value
surf=createS(d,cfg,(I*5)(0x3057,1,0x3056,1,0x3038));ctx=createC(d,cfg,None,(I*3)(0x3098,3,0x3038));assert surf and ctx and current(d,surf,surf,ctx)
def gl(name,ret,*args):
 p=proc(name.encode());assert p,name;return C.CFUNCTYPE(ret,*args)(p)
getstr=gl('glGetString',C.c_char_p,U); print('Real EGL/GLES',getstr(0x1f02),getstr(0x1f01))
create=gl('glCreateShader',U,U);source=gl('glShaderSource',None,U,I,C.POINTER(C.c_char_p),C.POINTER(I));compile=gl('glCompileShader',None,U);status=gl('glGetShaderiv',None,U,U,C.POINTER(I));log=gl('glGetShaderInfoLog',None,U,I,C.POINTER(I),C.c_char_p)
def make(t,src):
 sh=create(t);b=C.c_char_p(src.encode());source(sh,1,C.byref(b),None);compile(sh);ok=I();status(sh,0x8b81,C.byref(ok));buf=C.create_string_buffer(8192);log(sh,8192,None,buf);assert ok.value,buf.value;return sh
from compile_27005_probe import sources
shader=sources();vs=make(0x8b31,shader['vert']);fs=make(0x8b30,shader['frag'])
program=gl('glCreateProgram',U)();attach=gl('glAttachShader',None,U,U);attach(program,vs);attach(program,fs);gl('glLinkProgram',None,U)(program);ok=I();gl('glGetProgramiv',None,U,U,C.POINTER(I))(program,0x8b82,C.byref(ok));buf=C.create_string_buffer(8192);gl('glGetProgramInfoLog',None,U,I,C.POINTER(I),C.c_char_p)(program,8192,None,buf);assert ok.value,buf.value
print('PASS exact Java-runtime OES zoom probe GLES compile/link')
# Actual EGLImage-backed external texture; sample known coordinate gradients.
tex=(U*3)();gl('glGenTextures',None,I,C.POINTER(U))(3,tex);bindtex=gl('glBindTexture',None,U,U);image=gl('glTexImage2D',None,U,I,I,I,I,I,U,U,P);param=gl('glTexParameteri',None,U,U,I)
w,h=256,256;pixels=np.zeros((h,w,4),np.uint8);pixels[:,:,0]=np.arange(w)[None,:];pixels[:,:,1]=np.arange(h)[:,None];pixels[:,:,3]=255
bindtex(0xde1,tex[0]);image(0xde1,0,0x8058,w,h,0,0x1908,0x1401,pixels.ctypes.data)
for k,v in [(0x2801,0x2600),(0x2800,0x2600),(0x2802,0x812f),(0x2803,0x812f)]:param(0xde1,k,v)
createImage=gl('eglCreateImageKHR',P,P,P,U,P,C.POINTER(I));im=createImage(d,ctx,0x30b1,P(tex[0]),(I*1)(0x3038));assert im
bindtex(0x8d65,tex[1]);gl('glEGLImageTargetTexture2DOES',None,U,P)(0x8d65,im)
for k,v in [(0x2801,0x2600),(0x2800,0x2600),(0x2802,0x812f),(0x2803,0x812f)]:param(0x8d65,k,v)
bindtex(0xde1,tex[2]);image(0xde1,0,0x8058,12,96,0,0x1908,0x1401,None)
fbo=U();gl('glGenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));gl('glBindFramebuffer',None,U,U)(0x8d40,fbo);gl('glFramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,tex[2],0);assert gl('glCheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
v=(F*8)(-1,-1,1,-1,-1,1,1,1);vbo=U();gl('glGenBuffers',None,I,C.POINTER(U))(1,C.byref(vbo));gl('glBindBuffer',None,U,U)(0x8892,vbo);gl('glBufferData',None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(v),C.cast(v,P),0x88e4)
gl('glUseProgram',None,U)(program);at=gl('glGetAttribLocation',I,U,C.c_char_p)(program,b'vPosition');gl('glVertexAttribPointer',None,U,I,U,C.c_ubyte,I,P)(at,2,0x1406,0,0,None);gl('glEnableVertexAttribArray',None,U)(at);u=gl('glGetUniformLocation',I,U,C.c_char_p);gl('glUniform1i',None,I,I)(u(program,b'sTexture'),0);bindtex(0x8d65,tex[1]);gl('glViewport',None,I,I,I,I)(0,0,12,96);gl('glDisable',None,U)(0xbd0)
for zoom in [1.,1.2,2.927,12.,30.]:
 gl('glUniform1f',None,I,F)(u(program,b'iris27004ProbeZoom'),zoom);gl('glDrawArrays',None,U,I,I)(5,0,4);actual=np.empty((96,12,4),np.uint8);gl('glReadPixels',None,I,I,I,I,U,U,P)(0,0,12,96,0x1908,0x1401,actual.ctypes.data);assert gl('glGetError',U)()==0
 x=np.floor((.5+((np.arange(12)+.5)/12-.5)/zoom)*256);y=np.floor((.5+((np.arange(96)+.5)/96-.5)/zoom)*256);assert np.abs(actual[:,:,0].astype(int)-x).max()<=1 and np.abs(actual[:,:,1].astype(int)-y[:,None]).max()<=1;assert (actual[:,:,3]==255).all()
 print('PASS actual OES ROI zoom',zoom,'within 1 input pixel')
