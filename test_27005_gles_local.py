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
assert len(sys.argv)==3, 'usage: test_27005_gles_local.py LIVE_ROOT AUTHORITY_ROOT'
root=Path(sys.argv[1]);s=next(root.rglob('GpuReferenceGainmapProducer.kt')).read_text()
def shader(name):return textwrap.dedent(re.search(r'private val '+name+r' = """(.*?)"""',s,re.S).group(1)).strip()
create=gl('glCreateShader',U,U);source=gl('glShaderSource',None,U,I,C.POINTER(C.c_char_p),C.POINTER(I));compile=gl('glCompileShader',None,U);status=gl('glGetShaderiv',None,U,U,C.POINTER(I));log=gl('glGetShaderInfoLog',None,U,I,C.POINTER(I),C.c_char_p)
def make(t,src):
 sh=create(t);b=C.c_char_p(src.encode());source(sh,1,C.byref(b),None);compile(sh);ok=I();status(sh,0x8b81,C.byref(ok));buf=C.create_string_buffer(8192);log(sh,8192,None,buf);assert ok.value,buf.value;return sh
vs=make(0x8b31,shader('VERTEX_SHADER'));fs=make(0x8b30,shader('PHOTO_TONE_27003_FRAGMENT_SHADER'))
program=gl('glCreateProgram',U)();attach=gl('glAttachShader',None,U,U);attach(program,vs);attach(program,fs);gl('glLinkProgram',None,U)(program);ok=I();gl('glGetProgramiv',None,U,U,C.POINTER(I))(program,0x8b82,C.byref(ok));buf=C.create_string_buffer(8192);gl('glGetProgramInfoLog',None,U,I,C.POINTER(I),C.c_char_p)(program,8192,None,buf);assert ok.value,buf.value
print('PASS exact runtime vertex + fragment compile and link')
gl('glUseProgram',None,U)(program); attrib=gl('glGetAttribLocation',I,U,C.c_char_p);uniform=gl('glGetUniformLocation',I,U,C.c_char_p)
# Native Bitmap top-down RGBA8 row order, odd dimensions expose accidental flip/crop.
w,h=513,257;rng=np.random.default_rng(27003);pixels=rng.integers(0,256,(h,w,4),dtype=np.uint8);pixels[:,:,3]=255;pixels[0,:256,:3]=np.arange(256,dtype=np.uint8)[:,None];pixels[1,:256,:3]=[255,0,255];pixels[-1,:256,:3]=[0,255,0]
# real GLES3 VBO, same vertex/index arrays as donor
bufs=(U*3)();gl('glGenBuffers',None,I,C.POINTER(U))(3,bufs);bindbuf=gl('glBindBuffer',None,U,U);data=gl('glBufferData',None,U,C.c_ssize_t,P,U);ptr=gl('glVertexAttribPointer',None,U,I,U,C.c_ubyte,I,P);enable=gl('glEnableVertexAttribArray',None,U)
for bi,name,values in [(0,b'aPosition',[-1,-1,1,-1,-1,1,1,1]),(1,b'aTexCoord',[0,1,1,1,0,0,1,0])]:
 v=(F*8)(*values);bindbuf(0x8892,bufs[bi]);data(0x8892,C.sizeof(v),C.cast(v,P),0x88e4);at=attrib(program,name);assert at>=0;ptr(at,2,0x1406,0,0,None);enable(at)
idx=(C.c_ushort*6)(0,1,2,1,3,2);bindbuf(0x8893,bufs[2]);data(0x8893,C.sizeof(idx),C.cast(idx,P),0x88e4)
tex=(U*2)();gl('glGenTextures',None,I,C.POINTER(U))(2,tex);bindtex=gl('glBindTexture',None,U,U);image=gl('glTexImage2D',None,U,I,I,I,I,I,U,U,P);param=gl('glTexParameteri',None,U,U,I)
for i in range(2):
 bindtex(0x0de1,tex[i]);image(0x0de1,0,0x8058,w,h,0,0x1908,0x1401,pixels.ctypes.data if i==0 else None)
 for k,v in [(0x2801,0x2600),(0x2800,0x2600),(0x2802,0x812f),(0x2803,0x812f)]:param(0x0de1,k,v)
fbo=U();gl('glGenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));gl('glBindFramebuffer',None,U,U)(0x8d40,fbo);gl('glFramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0x0de1,tex[1],0);assert gl('glCheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
bindtex(0x0de1,tex[0]);gl('glUniform1i',None,I,I)(uniform(program,b'uPhoto'),0);gl('glViewport',None,I,I,I,I)(0,0,w,h);gl('glDisable',None,U)(0xbd0)
# Independent exact CPU oracle from predecessor source scalar arrays and double math.
old=next(Path(sys.argv[2]).rglob('Iris26978CFinalOutput.kt')).read_text()
def arr(name,typ):return np.array([float(x.rstrip('f')) for x in re.search(name+r'\s*=\s*'+typ+r'ArrayOf\((.*?)\)',old,re.S).group(1).split(',') if x.strip()],dtype=np.float64)
X,Y,S=[arr(n,'double') for n in ['toneInput27002','toneOutput27002','toneSlope27002']]
# Print original curve anchors; 27001 LUT float rounding uses Float32.
print('original PCHIP knot count',len(X))
li=arr('toneInput27001','int');lo=arr('toneOutput27001','int')
def decode(x):return np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
def encode(x):return np.where(x<=.0031308,12.92*x,1.055*x**(1/2.4)-.055)
q=np.clip(encode(np.arange(65537)/65536),0,1);seg=np.searchsorted(X,q,side='left').clip(1,len(X)-1)-1;hh=X[seg+1]-X[seg];t=(q-X[seg])/hh;t2=t*t;t3=t2*t
D=decode(np.clip((2*t3-3*t2+1)*Y[seg]+(t3-2*t2+t)*hh*S[seg]+(-2*t3+3*t2)*Y[seg+1]+(t3-t2)*hh*S[seg+1],0,1));lutEnc=np.rint(encode(np.arange(65537)/65536)*255).astype(np.int32)
def smooth(a,b,x):
 t=np.clip((x-a)/(b-a),0,1);return t*t*(3-2*t)
wgt=np.array([.2126,.7152,.0722]);
def limit(l,d,a):
 with np.errstate(divide='ignore',invalid='ignore'):bound=np.where(d>0,(1-l)/d,np.where(d<0,-l/d,np.inf)).min(-1,keepdims=True)
 return np.clip(l+d*np.maximum(0,np.minimum(a,bound)),0,1)
def correction(rgb,sat):
 spread=np.ptp(rgb,axis=-1)[...,None];x=encode(rgb);span=np.maximum(x[...,0]-x[...,2],0);hue=(x[...,1]-x[...,2])/np.maximum(span,1e-6);weight=smooth(.18,.40,hue)*(1-smooth(.72,.93,hue))*smooth(.45,.78,spread[...,0]);rgb=rgb.copy();rgb[...,1]=decode(np.minimum(1,x[...,1]+.055*span*weight));lum=(rgb@wgt)[...,None];q=encode(lum);target=decode(np.clip(q+.05*q*(1-q)*(.5-q),0,1));natural=limit(target,rgb-lum,1-.09*smooth(.003,.04,spread)*(1-smooth(.15,.75,spread)));return limit(target,natural-target,sat)
for shadows in [-1.,-.5,0.,.5,1.]:
 codes=np.arange(256);se=np.searchsorted(li,codes,side='left').clip(1,len(li)-1)-1;tt=(codes-li[se]).astype(np.float32)/(li[se+1]-li[se]).astype(np.float32);y=(lo[se].astype(np.float32)+tt*(lo[se+1]-lo[se]).astype(np.float32))/np.float32(255);toe=np.float32(1)-y;lut=np.rint(y*(np.float32(1)+np.float32(.8)*np.float32(shadows)*toe*toe*toe)*np.float32(255)).clip(np.where(codes==0,0,1),255).astype(np.int32)
 gl('glUniform4iv',None,I,I,P)(uniform(program,b'uLegacyTone[0]'),64,lut.ctypes.data)
 lin=decode(lut[pixels[:,:,:3]]/255.0);l=lin@wgt;peak=lin.max(axis=2);pos=l*65536;lower=np.floor(pos).astype(np.int32).clip(0,65535);desired=D[lower]+(pos-lower)*(D[lower+1]-D[lower]);gain=np.maximum(1.,np.minimum(np.divide(desired,l,out=np.ones_like(l),where=l!=0),np.divide(1.,peak,out=np.ones_like(peak),where=peak!=0)));previous=lin*gain[:,:,None]
 last=None
 for sat in [0.,.5,1.,1.5,2.]:
  gl('glUniform1f',None,I,F)(uniform(program,b'uSaturation27005'),sat);gl('glDrawElements',None,U,I,U,P)(4,6,0x1403,None)
  actual=np.empty_like(pixels);gl('glReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1401,actual.ctypes.data);assert gl('glGetError',U)()==0
  expected=lutEnc[np.rint(correction(previous,sat)*65536).clip(0,65536).astype(np.int32)];diff=np.abs(actual[:,:,:3].astype(np.int32)-expected);print('shadows',shadows,'saturation',sat,'max LSB',diff.max());assert diff.max()<=1 and np.array_equal(actual[:,:,3],pixels[:,:,3]);spreadActual=np.ptp(actual[:,:,:3].astype(np.int32),axis=-1);assert (spreadActual==0).all() if sat==0 else (spreadActual>=last-1).all();last=spreadActual
print('PASS exact GLES SDR pair: 25 shadow/saturation combinations, 3.3M pixels; <=1 LSB vs independent double oracle; zero monochrome, monotone saturation, orientation and alpha')
# Compile/link actual HDR shader. Test GPU gain using native SDR/pre-tone, half-float HDR, identity sidecar.
fs2=make(0x8b30,shader('RAW_LUMA_RESIDUAL_FRAGMENT_SHADER'));p2=gl('glCreateProgram',U)();attach(p2,vs);attach(p2,fs2);gl('glLinkProgram',None,U)(p2);gl('glGetProgramiv',None,U,U,C.POINTER(I))(p2,0x8b82,C.byref(ok));assert ok.value
# uniform solid row values; texture layout matches actual existing gainmap shader.
wg,hg=17,1
tex2=(U*5)();gl('glGenTextures',None,I,C.POINTER(U))(5,tex2);active=gl('glActiveTexture',None,U)
sdr=np.ones((hg,wg,4),np.uint8)*255;sdr[0,:,:3]=np.array([30,65,130,180,210,235,250,250,240,235,230,220,200,180,250,255,160],np.uint8)[:,None];oldbase=sdr.copy();oldbase[0,4:10,:3]=np.minimum(255,sdr[0,4:10,:3].astype(int)+5)
hdr=np.ones((hg,wg,4),np.float16);hdr[0,:,:3]=np.array([0,.3,.8,1.,1.15,1.5,2.,3.,4.,5.,6.,9.,1.7,1.2,1.,20.,.9],np.float16)[:,None];identity=np.ones((hg,wg,4),np.float16)
for i,(a,internal,typ) in enumerate([(identity,0x881a,0x140b),(sdr,0x8058,0x1401),(hdr,0x881a,0x140b),(oldbase,0x8058,0x1401),(None,0x8058,0x1401)]):
 active(0x84c0+i);bindtex(0xde1,tex2[i]);image(0xde1,0,internal,wg,hg,0,0x1908,typ,None if a is None else a.ctypes.data)
 for k,v in [(0x2801,0x2600),(0x2800,0x2600),(0x2802,0x812f),(0x2803,0x812f)]:param(0xde1,k,v)
gl('glFramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,tex2[4],0);assert gl('glCheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
gl('glUseProgram',None,U)(p2)
for bi,name,values in [(0,b'aPosition',[-1,-1,1,-1,-1,1,1,1]),(1,b'aTexCoord',[0,1,1,1,0,0,1,0])]:
 bindbuf(0x8892,bufs[bi]);at=attrib(p2,name);assert at>=0;ptr(at,2,0x1406,0,0,None);enable(at)
for i,name in enumerate([b'uLutLuminanceGainTexture',b'uSdrTexture',b'uHdrTexture',b'uPreToneSdrTexture']):gl('glUniform1i',None,I,I)(uniform(p2,name),i)
for name,val in [(b'uMinGainRatio',1.),(b'uMaxGainRatio',2.),(b'uOffset',1e-4),(b'uStrength',1.)]:gl('glUniform1f',None,I,F)(uniform(p2,name),val)
gl('glViewport',None,I,I,I,I)(0,0,wg,hg)
for retune in [0,1]:
 gl('glUniform1i',None,I,I)(uniform(p2,b'uRetune27001'),retune);gl('glDrawElements',None,U,I,U,P)(4,6,0x1403,None);actual=np.empty((hg,wg,4),np.uint8);gl('glReadPixels',None,I,I,I,I,U,U,P)(0,0,wg,hg,0x1908,0x1401,actual.ctypes.data);assert gl('glGetError',U)()==0
 y=decode(sdr[0,:,0]/255.);o=decode(oldbase[0,:,0]/255.) if retune else y;e=np.maximum(hdr[0,:,0].astype(float)-1,0);we=e/(o+1e-4);boost=we/(2+we);rr=1+smooth(.4,.8,o)*smooth(0,.5,e)*boost
 if retune:
  extreme=smooth(1.25,3,e);head=(rr-1)*(o+1e-4)*(1-.15*extreme*(1-smooth(.72,.96,o)));head*=1+.22*smooth(.4,.8,y)*smooth(.1,1,e)*(1-extreme);rr=np.minimum(2,1+head/(y+1e-4))
 expected=np.rint(np.log2(rr)*255);assert np.max(abs(actual[0,:,0].astype(int)-expected))<=1;assert np.all(actual[0,e==0,0]==0);assert np.all(actual[0,:,0]>=0) and np.all(actual[0,:,0]<=255);print('PASS actual HDR shader oracle, retune',retune,'unity for SDR-only and bounded headroom')
