"""27023 prototype only. Exact authority shaders and proposed late-fusion carrier.
Tests isolated data transport, not Android runtime integration or image quality."""
from gles_harness import *
from pathlib import Path
import hashlib
base=Path(os.environ['PHOTON_27023_BASE'])/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
old=literal(base/'processor/Iris27020SabreAuxiliaryShaders.kt','finishHdr')
q14header=literal(base/'raw/GlesMgcChromaDenoiseShaders.kt','header')
q14=literal(base/'raw/GlesMgcChromaDenoiseShaders.kt','rgbToQ14Yuv')
source=(base/'raw/GlesMgcChromaDenoiseShaders.kt').read_text()
body=textwrap.dedent(re.search(r'val rgbToYuvShader = join\(header, rgbToQ14Yuv, """\n(.*?)\n\s*"""\.trimIndent\(\)\)',source,re.S)[1])
actualQ14='\n'.join((q14header,q14,body))
# Prototype: same acceptance and same CFA offset as finishHdr. Do not merge into the
# denoiser input; preserve candidate and local alpha in a separate RGBA16F layer.
sidecar=old.replace('oColor=vec4(mix(n,h,a),1.0);','oColor=vec4(h,a);')
# The normal path remains unscaled for fixed-point noise analysis and cleanup.
# After filtering, this layer restores only the corroborated short highlights.
late='''#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uNormalFiltered; uniform sampler2D uShortLayer;
uniform float uNormalizationScale; layout(location=0) out vec4 oColor;
void main(){ ivec2 p=ivec2(gl_FragCoord.xy);
vec3 n=texelFetch(uNormalFiltered,p,0).rgb;
vec4 h=texelFetch(uShortLayer,p,0);
float a=clamp(h.a,0.,1.);
oColor=vec4(mix(n*uNormalizationScale,h.rgb,a),1.); }
'''
# Prototype storage: unsigned integer texture stores the original half float bit
# pattern, not a normalized uint16. PGTM and render would both need explicit decode.
pack='''#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uSource; layout(location=0) out uvec4 oColor;
void main(){vec4 v=clamp(texelFetch(uSource,ivec2(gl_FragCoord.xy),0),0.,1.);
uint rg=packHalf2x16(v.rg),ba=packHalf2x16(v.ba);
oColor=uvec4(rg&65535u,rg>>16,ba&65535u,ba>>16);}
'''
unpack='''#version 300 es
precision highp float; precision highp int; precision highp usampler2D;
uniform usampler2D uSource; layout(location=0) out vec4 oColor;
void main(){uvec4 v=texelFetch(uSource,ivec2(gl_FragCoord.xy),0);
oColor=vec4(unpackHalf2x16(v.r|(v.g<<16)),unpackHalf2x16(v.b|(v.a<<16)));}
'''
# Independently run the actual existing integer conversion in fragment form:
# identical float-to-uint arithmetic from RawLinearFloatToUintPass.COMPUTE_SHADER.
uintSource=(base/'raw/RawLinearFloatToUintPass.kt').read_text()
assert 'uvec4(floor(normalized * 65535.0 + 0.5))' in uintSource
legacyPack=pack[:pack.index('void main()')]+'''void main(){vec4 normalized=clamp(texelFetch(uSource,ivec2(gl_FragCoord.xy),0),0.0,1.0);oColor=uvec4(floor(normalized*65535.0+0.5));}'''
formats={'float':(0x8814,0x1908,0x1406,np.float32),'half':(0x881a,0x1908,0x1406,np.float32),'uint':(0x8d76,0x8d99,0x1403,np.uint16),'int':(0x8d88,0x8d99,0x1402,np.int16)}
def alloc(w,h,kind,data=None):
 fmt,pfmt,typ,dtype=formats[kind];t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));g('BindTexture',None,U,U)(0xde1,t.value);g('TexStorage2D',None,U,I,U,I,I)(0xde1,1,fmt,w,h)
 if data is not None:
  a=np.ascontiguousarray(data,dtype=dtype);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,w,h,pfmt,typ,a.ctypes.data)
 g('TexParameteri',None,U,U,I)(0xde1,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0xde1,0x2800,0x2600)
 return t.value
W=32; H=16
def run(shader,inputs,uniforms,kind='float'):
 p=program(shader);g('UseProgram',None,U)(p);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value)
 t=alloc(W,H,kind);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,t,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 ids=[t]
 for i,(name,(data,k)) in enumerate(inputs.items()):
  g('ActiveTexture',None,U)(0x84c0+i);tx=alloc(W,H,k,data);ids.append(tx);loc=g('GetUniformLocation',I,U,S)(p,name.encode());assert loc>=0,name;g('Uniform1i',None,I,I)(loc,i)
 for name,v in uniforms.items():
  loc=g('GetUniformLocation',I,U,S)(p,name.encode());assert loc>=0,name
  if isinstance(v,float):g('Uniform1f',None,I,F)(loc,v)
  elif len(v)==2:g('Uniform2i',None,I,I,I)(loc,*v)
  elif len(v)==3:g('Uniform3f',None,I,F,F,F)(loc,*v)
 g('Disable',None,U)(0x0be2);g('Viewport',None,I,I,I,I)(0,0,W,H);g('DrawArrays',None,U,I,I)(4,0,3)
 # Read integer formats through 32-bit components; GLES guarantees these pairs.
 if kind in ('int','uint'):
  out=np.zeros((H,W,4),np.int32 if kind=='int' else np.uint32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,W,H,0x8d99,0x1404 if kind=='int' else 0x1405,out.ctypes.data)
 else:
  out=np.zeros((H,W,4),np.float32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,W,H,0x1908,0x1406,out.ctypes.data)
 assert g('GetError',U)()==0,kind
 g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(len(ids),(U*len(ids))(*ids));g('DeleteProgram',None,U)(p);g('ActiveTexture',None,U)(0x84c0)
 return out
scale=1/26.51
# 16 different deep shadow code values, varied colors and a bright patch.
normal=np.zeros((H,W,4),np.uint16); normal[...,3]=65535
for x in range(W): normal[:,x,:3]=[7+x*3,10+x*3,13+x*3]
normal[:,24:,:3]=65535
short=np.zeros_like(normal);short[...,3]=65535;short[:,24:,:3]=[32000,22000,18000]
ev=np.zeros((H,W,4),np.float32);ev[:,25:,1]=1
normalFloat=normal.astype(np.float32)/65535
checks=0
for cfa in range(4):
 u={'uRedSite':(cfa&1,cfa>>1),'uNormalizationScale':scale}
 inputs={'uNormalResolved':(normal,'uint'),'uShortResolved':(short,'uint'),'uEvidence':(ev,'float')}
 oldHdr=run(old,inputs,u,'half');layer=run(sidecar,inputs,u,'half')
 Q=lambda a:run(actualQ14,{'uSource':(a,'half')},{'uSourceMax':(W-1,H-1),'uWhiteBalance':(1.,1.,1.)},'int')
 oldQ=Q(oldHdr);normalQ=Q(normalFloat)
 assert len(np.unique(oldQ[:,:20,0]))<len(np.unique(normalQ[:,:20,0])); checks+=1
 # The input to the existing denoiser is precisely the normal RGB, not the scaled image.
 # No denoiser execution is substituted here; use unchanged normal values as a fixture.
 lateHdr=run(late,{'uNormalFiltered':(normalFloat,'half'),'uShortLayer':(layer,'half')},{'uNormalizationScale':scale},'half')
 assert np.array_equal(Q(normalFloat),normalQ);checks+=1
 assert np.allclose(lateHdr[:,:20,:3]/scale,normalFloat[:,:20,:3],rtol=.012,atol=1e-6);checks+=1
 assert np.max(np.abs(lateHdr[:,27:,:3]-short[:,27:,:3]/65535.))<.0005;checks+=1
 # Old normalized uint16 creates another irreversible quantization boundary.
 quant=run(legacyPack,{'uSource':(lateHdr,'half')},{},'uint');coded=run(pack,{'uSource':(lateHdr,'half')},{},'uint')
 decoded=run(unpack,{'uSource':(coded,'uint')},{},'half')
 assert np.array_equal(decoded,lateHdr);checks+=1
 assert np.max(np.abs(decoded[:,:20,:3]/scale-normalFloat[:,:20,:3]))<2e-6;checks+=1
 assert np.max(np.abs(quant[:,:20,:3]/65535./scale-normalFloat[:,:20,:3]))>1e-4;checks+=1
 # Rejected candidate remains NORMAL even where mask requests highlight ownership.
 invalid=short.copy();invalid[:,:,:3]=0
 bad=run(sidecar,dict(inputs,uShortResolved=(invalid,'uint')),u,'half')
 assert np.max(bad[...,3])==0;checks+=1
 print('CFA',cfa,'legacy Q14 luma levels',len(np.unique(oldQ[:,:20,0])),'normal Q14 luma levels',len(np.unique(normalQ[:,:20,0])),'packed half round trip bit-exact',np.array_equal(decoded,lateHdr))
print('PASS',checks,'isolated GPU transport and veto assertions; NOT integrated in app')
for name,src in [('sidecar',sidecar),('late',late),('pack',pack),('unpack',unpack)]:
 Path(__file__).with_name(name+'.frag').write_text(src)
actualLayer=(Path(os.environ["PHOTON_27023_EXPANDED"])/"Iris27020SabreAuxiliaryShaders__getShortLayer27023.frag").read_text()
assert actualLayer.strip()==sidecar.strip()
actualLate=literal(Path(os.environ['PHOTON_27023_CANDIDATE'])/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27023AuxiliaryLateResolve.kt','shader')
extra=0
for cfa in range(4):
 u={'uRedSite':(cfa&1,cfa>>1),'uNormalizationScale':scale}
 inputs={'uNormalResolved':(normal,'uint'),'uShortResolved':(short,'uint'),'uEvidence':(ev,'float')}
 layer=run(actualLayer,inputs,u,'half')
 actual=run(actualLate,{'uNormalFiltered':(normalFloat,'half'),'uShortLayer':(layer,'half')},{'uNormalizationScale':scale},'uint')
 final=run(unpack,{'uSource':(actual,'uint')},{},'half')
 assert np.max(np.abs(final[:,:20,:3]/scale-normalFloat[:,:20,:3]))<2e-6;extra+=1
 assert np.max(np.abs(final[:,27:,:3]-short[:,27:,:3]/65535.))<.0005;extra+=1
print('PASS',extra,'exact integrated late-resolve shader assertions')
# Run the actual candidate's compute decoder, including its legacy branch.
candidate=Path(os.environ['PHOTON_27023_CANDIDATE'])/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
compute=literal(candidate/'RawLinearUintToFloatPass.kt','COMPUTE_SHADER')
def computeDecode(data,packed):
 sh=compileShader(0x91b9,compute);p=g('CreateProgram',U)();g('AttachShader',None,U,U)(p,sh);g('LinkProgram',None,U)(p);ok=I();g('GetProgramiv',None,U,U,C.POINTER(I))(p,0x8b82,C.byref(ok));assert ok.value
 g('UseProgram',None,U)(p);ti=alloc(W,H,'uint',data);to=alloc(W,H,'half');
 for name,v in [('uHalfBits27023',int(packed)),('uOutputY',0),('uRowCount',H)]:g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(p,name.encode()),v)
 bind=g('BindImageTexture',None,U,U,I,C.c_ubyte,I,U,U);bind(0,ti,0,0,0,0x88b8,0x8d76);bind(1,to,0,0,0,0x88b9,0x881a)
 g('DispatchCompute',None,U,U,U)((W+7)//8,(H+7)//8,1);g('MemoryBarrier',None,U)(0xffffffff);bind(0,0,0,0,0,0x88b8,0x8d76);bind(1,0,0,0,0,0x88b9,0x881a)
 fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,to,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 out=np.zeros((H,W,4),np.float32);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,W,H,0x1908,0x1406,out.ctypes.data);assert g('GetError',U)()==0
 g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('DeleteTextures',None,I,C.POINTER(U))(2,(U*2)(ti,to));g('DeleteProgram',None,U)(p);g('DeleteShader',None,U)(sh)
 return out
assert np.array_equal(computeDecode(actual,True),final)
oldCompute=(base/'raw/RawLinearUintToFloatPass.kt').read_text()
assert 'vec4(sample16) / 65535.0' in oldCompute
assert np.max(np.abs(computeDecode(normal,False)-normalFloat))<.0005
print('PASS 2 physical exact candidate compute decoder tests (packed and ordinary uint16)')
# Check actual emitted Kotlin shader string, not a handwritten equivalent.
print('PASS actual Kotlin-emitted short-layer shader matches tested source')
