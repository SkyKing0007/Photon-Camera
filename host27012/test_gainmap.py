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
# Feed the actual 27012 and 27011 SDR render results into the identical gainmap shader.
tone=literal(p,'PHOTO_TONE_27003_FRAGMENT_SHADER');prior_tone=literal(oldp,'PHOTO_TONE_27003_FRAGMENT_SHADER')
lut=next(list(map(float,v)) for k,s,*v in (line.split() for line in (root/'tests/tone_luts.txt').read_text().splitlines()) if k=='new' and float(s)==0.)
u={'uPhoto':0,'uLegacyTone[0]':lut,'uSaturation27005':1.}
base_sdr=render(prior_tone,pre,u,input16=True,output8=True)[::-1].copy();natural_sdr=render(tone,pre,{**u,'uNaturalStrength27012':1.},input16=True,output8=True)[::-1].copy()
assert not np.array_equal(base_sdr,natural_sdr)
def for_sdr(im,hr):return [('uLutLuminanceGainTexture',identity,0x881a),('uSdrTexture',im,0x881a),('uHdrTexture',hr,0x881a),('uPreToneSdrTexture',pre,0x881a)]
# No genuine HDR headroom: neither stage can restore brightness via the gain map.
no_headroom=hdr.copy();no_headroom[:,:,:3]=np.minimum(no_headroom[:,:,:3],1.)
assert np.all(draw(shader,for_sdr(base_sdr,no_headroom),1)[:,:,:3]==0) and np.all(draw(shader,for_sdr(natural_sdr,no_headroom),1)[:,:,:3]==0)
new_map=draw(shader,for_sdr(natural_sdr,hdr),1);base_map=draw(shader,for_sdr(base_sdr,hdr),1)
assert np.all(new_map[:,:,0]==new_map[:,:,1]) and np.all(new_map[:,:,1]==new_map[:,:,2]) and np.all(new_map[:,:,3]==255)
# Gainmap input samples in the deep SDR shadows must remain unity (no HDR-induced lift).
dec=lambda x:np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
# Rendering triangle interpolates vertically from low texture coordinates; compare identical constant dark input instead of inferring orientation.
darkpre=rgb_input(np.repeat(np.array([[.12,.12,.12]]),n,0));dark=rgb_input(np.repeat(np.array([[.06,.06,.06]]),n,0));darkinputs=[('uLutLuminanceGainTexture',identity,0x881a),('uSdrTexture',dark,0x881a),('uHdrTexture',hdr,0x881a),('uPreToneSdrTexture',darkpre,0x881a)]
assert np.all(draw(shader,darkinputs,1)[:,:,:3]==0)
print('PASS actual coupled SDR tone / UHDR residual pipeline 4096 pixels; no-headroom unity, deep-shadow unity and bounded neutral gainmaps; encoded max gain delta',np.max(np.abs(new_map.astype(int)-base_map.astype(int))))
