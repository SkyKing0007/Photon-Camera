from pathlib import Path
import ctypes as C, numpy as np,re,textwrap,os
os.environ.update(LIBGL_ALWAYS_SOFTWARE='1',EGL_PLATFORM='surfaceless',GALLIUM_DRIVER='llvmpipe',MESA_LOADER_DRIVER_OVERRIDE='swrast',LP_NUM_THREADS='4')
root=Path(__file__).resolve().parents[1]; prefix='app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129';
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
def tex(img):
 h,w=img.shape[:2];t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));g('BindTexture',None,U,U)(0xde1,t.value);g('TexStorage2D',None,U,I,U,I,I)(0xde1,1,0x8814,w,h);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,w,h,0x1908,0x1406,img.ctypes.data);g('TexParameteri',None,U,U,I)(0xde1,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0xde1,0x2800,0x2600);return t.value
def render(frag,src,uniforms={},vs=vert,luts=()):
 src=np.ascontiguousarray(src,dtype=np.float32);h,w=src.shape[:2];p=program(frag,vs);g('UseProgram',None,U)(p);out=np.zeros_like(src);ti=tex(src);to=tex(out);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,to,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 g('ActiveTexture',None,U)(0x84c0);g('BindTexture',None,U,U)(0xde1,ti)
 ts=[]
 for unit in luts:
  t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));ts.append(t.value);g('ActiveTexture',None,U)(0x84c0+unit);g('BindTexture',None,U,U)(0x806f,t.value);g('TexStorage3D',None,U,I,U,I,I,I)(0x806f,1,0x8814,2,2,2);data=np.tile(np.array([0,1,1.2,1],np.float32),8);g('TexSubImage3D',None,U,I,I,I,I,I,I,I,U,U,P)(0x806f,0,0,0,0,2,2,2,0x1908,0x1406,data.ctypes.data);g('TexParameteri',None,U,U,I)(0x806f,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0x806f,0x2800,0x2600)
 for n,val in uniforms.items():
  loc=g('GetUniformLocation',I,U,S)(p,n.encode());assert loc>=0,(n,'missing uniform')
  if isinstance(val,int):g('Uniform1i',None,I,I)(loc,val)
  elif isinstance(val,float):g('Uniform1f',None,I,F)(loc,val)
  elif len(val)==2:g('Uniform2f',None,I,F,F)(loc,*val)
  elif len(val)==3 and all(isinstance(a,int) for a in val):g('Uniform3i',None,I,I,I,I)(loc,*val)
  elif len(val)==3:g('Uniform3f',None,I,F,F,F)(loc,*val)
  elif len(val)==4:g('Uniform4f',None,I,F,F,F,F)(loc,*val)
  elif len(val)==9:g('UniformMatrix3fv',None,I,I,U,P)(loc,1,0,np.asarray(val,np.float32).ctypes.data)
  elif len(val)==256:g('Uniform4iv',None,I,I,P)(loc,64,np.asarray(val,np.int32).ctypes.data)
  else:raise ValueError(n)
 g('Disable',None,U)(0xbd0);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1406,out.ctypes.data);assert g('GetError',U)()==0
 g('DeleteProgram',None,U)(p);g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(2+len(ts),(U*(2+len(ts)))(ti,to,*ts));g('ActiveTexture',None,U)(0x84c0);return out

def rgb_input(x):
 x=np.asarray(x,np.float32).reshape(-1,3);assert len(x)%256==0
 return np.concatenate([x,np.ones((len(x),1),np.float32)],axis=1).reshape(-1,256,4)
w=np.array([.2126,.7152,.0722]);wp=np.array([.28804,.71187,.00009]);rng=np.random.default_rng(27010);x=np.vstack([np.repeat(np.linspace(0,3,1024)[:,None],3,axis=1),rng.uniform(-.05,2.5,(15360,3))]);img=rgb_input(x);old=root/'base'/prefix;new=root/'candidate'/prefix
# Real SDR shader with on/off branch and pointwise reference contract.
oldS=literal(old/'raw/RawSrgbPass.kt','FRAGMENT_SHADER');newS=literal(new/'raw/RawSrgbPass.kt','FRAGMENT_SHADER');off={'uInputTexture':0,'uNaturalHighlight27009':0};on={'uInputTexture':0,'uNaturalHighlight27009':1}
a=render(oldS,img,off);b=render(newS,img,off);assert np.array_equal(a,b),'non-C branch changed';out=render(newS,img,on).reshape(-1,4)[:,:3];assert np.all(np.isfinite(out)) and out.min()>=0 and out.max()<=1
linear=lambda c:np.where(c<=.04045,c/12.92,((c+.055)/1.055)**2.4)
y=x@w;yp=np.where(y<=.92,y,.92+.08*(y-.92)/np.maximum(.08+y-.92,1e-8));err=np.max(np.abs(linear(out)@w-np.maximum(yp,0)));assert err<2e-5,err;assert np.min(np.diff(out[:1024,0]))>=-1e-7;print('PASS SDR actual 16,384 pixels, disabled bit exact, neutral monotone, luma error',err,'near clip channels',np.count_nonzero(a[:,:,:3]>=.999),np.count_nonzero(out>=.999))
# Actual full matrix shader, with DCP functions expanded from the source.
def linear_shader(base):return literal(base/'raw/RawLinearRcdPass.kt','FRAGMENT_SHADER').replace('${DcpHueSatMapGl.SHADER_FUNCTIONS}',literal(base/'raw/DcpHueSatMapGl.kt','SHADER_FUNCTIONS'))
# Test with identity matrix, known camera white and nonzero overrange input; exact non-photo unchanged.
M={'uDemosaickedTexture':0,'uLinearDcpHueSatMap':1,'uColorCorrectionMatrix':[1.,0.,0.,0.,1.,0.,0.,0.,1.],'uCameraWhite':[3.,3.,3.],'uExposureGain':1.,'uHncsCameraDomainEnabled':0,'uHncsCameraDomainGain':[1.,1.,1.],'uHncsInputEV':1.,'uHncsHrTrunc':1.,'uHncsHrMax':1.,'uClampProfileRgb':1,'uHueSatSupportOverrange':0,'uLinearDcpHueSatEnabled':0,'uTextureBounds':[0.,0.,1.,1.],'uAreaSampleFootprint':[0.,0.],'uUseAreaSampleMaximum':0,'uTextureRotation':0}
ma=render(linear_shader(old),img,M);mb=render(linear_shader(new),img,{**M,'uAdaptiveGamut27010':0});assert np.array_equal(ma,mb);mc=render(linear_shader(new),img,{**M,'uAdaptiveGamut27010':1}).reshape(-1,4)[:,:3];assert np.all(np.isfinite(mc)) and mc.min()>-1e-6;assert np.max(mc)>2.4;err=np.max(np.abs(mc@wp-np.maximum(x@wp,0)));assert err<2e-5,err;print('PASS actual matrix shader retains headroom, 16384 disabled pixels exact, positive profile Y error',err)
# Exact source helper functions (without Android shader dependencies), tested in a real GLES program.
prof=literal(new/'raw/AdobeCurveToneAlgorithm.kt','CURVE_COMBINED_FUNCTIONS');fn=prof[prof.index('vec3 iris27010ProfileRange'):prof.index('vec3 applyAdobeCurve')];test='#version 300 es\nprecision highp float;precision highp sampler2D;in vec2 vTexCoord;out vec4 fragColor;uniform sampler2D uInputTexture;\n'+fn+'\nvoid main(){fragColor=vec4(iris27010ProfileRange(texture(uInputTexture,vTexCoord).rgb),1.0);}'
pout=render(test,img,{'uInputTexture':0}).reshape(-1,4)[:,:3];assert np.all(np.isfinite(pout)) and pout.min()>-1e-6 and pout.max()<=1.000001;py=x@wp;pyp=np.where(py<=.95,py,.95+.05*(py-.95)/np.maximum(.05+py-.95,1e-8));err=np.max(np.abs(pout@wp-np.maximum(pyp,0)));assert err<2e-5,err;print('PASS actual ProPhoto shoulder 16384 pixels, luminance error',err)
# Full final tone shader, true user saturation slider, synthetic color and branch patterns.
oldT=literal(old/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER');newT=literal(new/'hdr/GpuReferenceGainmapProducer.kt','PHOTO_TONE_27003_FRAGMENT_SHADER');
xx=rng.integers(0,256,(16384,3))/255.;xx[:256]=np.repeat(np.arange(256)[:,None]/255.,3,axis=1);timg=rgb_input(xx);tone=np.round(np.interp(np.arange(256),[0,4,8,13,26,38,51,64,77,89,102,115,128,140,153,166,179,191,204,217,230,242,250,255],[0,2,4,7,13,20,27,35,44,52,61,71,81,91,104,118,133,147,164,182,201,223,237,250])).astype(np.int32).tolist()
T={'uPhoto':0,'uLegacyTone[0]':tone};tv={s:render(newT,timg,{**T,'uSaturation27005':s}).reshape(-1,4)[:,:3] for s in (0.,.5,1.,1.5,2.)};baseT=render(oldT,timg,{**T,'uSaturation27005':1.}).reshape(-1,4)[:,:3];assert np.all(np.isfinite(tv[1.])) and tv[1.].min()>=0 and tv[1.].max()<=1;assert np.max(np.ptp(tv[0.],axis=1))==0;assert np.array_equal(baseT[-256:],tv[1.][-256:]);chroma=[np.mean(np.ptp(tv[s],axis=1)) for s in tv];assert all(a<b for a,b in zip(chroma,chroma[1:]));print('PASS 81920 full final tone renders; neutral ramp exact; mean channel spread per saturation',chroma)
print('PASS actual GPU checks; synthetic execution, not device RAW parity')
from expand_adobe import pairs
for name,(vertex,frag) in pairs(root/'candidate').items():
 p=program(frag,vertex);g('DeleteProgram',None,U)(p);print('PASS actual GLES linked expanded runtime',name)

# LUT-active matrix and complete Adobe SDR runtime path, including the old clamp regression.
colors=np.repeat(np.linspace(.35,1.5,256)[:,None],3,axis=1);cl=rgb_input(colors);MI={**M,'uLinearDcpHueSatEnabled':1,'uLinearDcpHueSatDivisions':[2,2,2],'uLinearDcpHueSatEncoding':0};m0=render(linear_shader(old),cl,MI,luts=(1,));m1=render(linear_shader(new),cl,{**MI,'uAdaptiveGamut27010':0},luts=(1,));m2=render(linear_shader(new),cl,{**MI,'uAdaptiveGamut27010':1},luts=(1,));assert np.array_equal(m0,m1);assert m2[:,:,:3].max()>1.7 and m0[:,:,:3].max()<=1.00001;print('PASS active DCP map retains mapped highlight headroom; disabled bit identical')
identity=[1.,0.,0.,0.,1.,0.,0.,0.,1.];U0={'uInputTexture':0,'uProfileToEngineTransform':identity,'uOutputTransform':identity,'uCurveEnabled':0,'uDcpHueSatTexture':2,'uDcpLookTableTexture':3,'uDcpHueSatEnabled':1,'uDcpLookTableEnabled':1,'uDcpHueSatDivisions':[2,2,2],'uDcpLookTableDivisions':[2,2,2],'uDcpHueSatEncoding':0,'uDcpLookTableEncoding':0,'uProfileExposureLinearGain':1.,'uProfileExposureRampEnabled':1,'uProfileExposureRampSlope':1.5,'uProfileExposureRampBlack':0.,'uProfileExposureRampRadius':0.,'uProfileExposureRampQScale':0.,'uProfileExposureSupportOverrange':0,'uProfileExposureToneEnabled':0,'uProfileGainEnabled':0};oldA=pairs(root/'base')['adobe_sdr'][1];newA=pairs(root/'candidate')['adobe_sdr'][1];r0=render(oldA,cl,U0,luts=(2,3));r1=render(newA,cl,{**U0,'uAdaptiveGamut27010':0},luts=(2,3));r2=render(newA,cl,{**U0,'uAdaptiveGamut27010':1},luts=(2,3));assert np.array_equal(r0,r1);assert np.min(np.diff(r2[0,:,0]))>0 and r2.max()<=1.000001;assert len(np.unique(r2[0,:,0]))>len(np.unique(r0[0,:,0]));print('PASS actual full Adobe SDR with DCP maps and exposure ramp: disabled exact, highlight ramp unique levels',len(np.unique(r0[0,:,0])),len(np.unique(r2[0,:,0])))
