from gles_harness import *
from pathlib import Path
p=root/'candidate'/prefix/'hdr/GpuReferenceGainmapProducer.kt'; oldp=root/'base'/prefix/'hdr/GpuReferenceGainmapProducer.kt'
# Exercise actual gainmap shader on multiple textures with full-precision reference inputs.
shader=literal(p,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER');old=literal(oldp,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')
shader=shader.replace('uniform sampler2D uHdrTexture;','uniform highp sampler2D uHdrTexture;') if False else shader
rng=np.random.default_rng(27011);n=4096
colors=rng.uniform(0,1,(n,3));colors[:256]=np.repeat(np.linspace(0,1,256)[:,None],3,axis=1)
# Physical test values are synthetic; actual scene has no intermediate RAW dump.
pre=rgb_input(colors);sdr=rgb_input(colors*.95);hdr=rgb_input(rng.uniform(0,6,(n,3)));hdr[:4]=np.minimum(hdr[:4],1.)
identity=rgb_input(np.ones((n,3),np.float32))
def draw(frag,inputs,retune):
 pr=program(frag);g('UseProgram',None,U)(pr);h,w=pre.shape[:2];ts=[]
 for i,(name,im,storage) in enumerate(inputs):
  g('ActiveTexture',None,U)(0x84c0+i);t=tex(np.ascontiguousarray(im,dtype=np.float32),storage);ts.append(t);g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,name.encode()),i)
 g('ActiveTexture',None,U)(0x84c4);target=tex(np.zeros_like(pre),0x8058);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,target,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 for name,v in [('uMinGainRatio',1.),('uMaxGainRatio',2.),('uOffset',.0001),('uStrength',1.)]:g('Uniform1f',None,I,F)(g('GetUniformLocation',I,U,S)(pr,name.encode()),v)
 g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,b'uRetune27001'),retune)
 g('Disable',None,U)(0xbd0);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3);out=np.zeros_like(pre,dtype=np.uint8);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1401,out.ctypes.data);assert g('GetError',U)()==0
 g('DeleteProgram',None,U)(pr);g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));ts.append(target);g('DeleteTextures',None,I,C.POINTER(U))(len(ts),(U*len(ts))(*ts));g('ActiveTexture',None,U)(0x84c0);return out
# Round former pre-tone source to exact 8-bit encoded values, then load into half float.
inputs=[('uLutLuminanceGainTexture',identity,0x881a),('uSdrTexture',sdr,0x881a),('uHdrTexture',hdr,0x881a),('uPreToneSdrTexture',pre,0x881a)]
a=draw(shader,inputs,1);b=draw(old,[(n,np.rint(v*255)/255 if i==3 else v,st) for i,(n,v,st) in enumerate(inputs)],1);assert np.all(a[:4,:,0]==0);assert np.all(a[:,:,0]==a[:,:,1]) and np.all(a[:,:,1]==a[:,:,2]);assert np.all(a[:,:,3]==255)
# No-retune (Night legacy) remains identical at output for the same input.
assert np.array_equal(draw(shader,inputs,0),draw(old,inputs,0));d=np.abs(a.astype(int)-b.astype(int));print('PASS 4096 synthetic UHDR gainmap pixels; SDR-only unity, bounded 8-bit gain, neutral gainmap, Night no-retune byte identical; pre-tone precision delta median/p95/max',np.median(d),np.quantile(d,.95),d.max())
