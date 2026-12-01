from gles_harness import *
# Exact unchanged gainmap shader and actual final SDR shader on synthetic FP16 inputs.
p=root/'candidate'/prefix/'hdr/GpuReferenceGainmapProducer.kt'; oldp=root/'base'/prefix/'hdr/GpuReferenceGainmapProducer.kt'
shader=literal(p,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER');old=literal(oldp,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER');assert shader==old
rng=np.random.default_rng(27013);n=4096
colors=rng.uniform(0,1,(n,3));colors[:256]=np.repeat(np.linspace(0,1,256)[:,None],3,axis=1)
pre=rgb_input(colors);hdr=rgb_input(rng.uniform(0,6,(n,3)));identity=rgb_input(np.ones((n,3),np.float32))
# Reuse exact prior gainmap rendering harness (not its old tone expectations).
def draw(frag,inputs,retune):
 pr=program(frag);g('UseProgram',None,U)(pr);h,w=pre.shape[:2];ts=[]
 for i,(name,im,storage) in enumerate(inputs):
  g('ActiveTexture',None,U)(0x84c0+i);t=tex(np.ascontiguousarray(im,dtype=np.float32),storage);ts.append(t);g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,name.encode()),i)
 g('ActiveTexture',None,U)(0x84c4);target=tex(np.zeros_like(pre),0x8058);fbo=U();g('GenFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));g('BindFramebuffer',None,U,U)(0x8d40,fbo.value);g('FramebufferTexture2D',None,U,U,U,U,I)(0x8d40,0x8ce0,0xde1,target,0);assert g('CheckFramebufferStatus',U,U)(0x8d40)==0x8cd5
 for name,v in [('uMinGainRatio',1.),('uMaxGainRatio',2.),('uOffset',.0001),('uStrength',1.)]:g('Uniform1f',None,I,F)(g('GetUniformLocation',I,U,S)(pr,name.encode()),v)
 g('Uniform1i',None,I,I)(g('GetUniformLocation',I,U,S)(pr,b'uRetune27001'),retune)
 g('Disable',None,U)(0xbd0);g('Viewport',None,I,I,I,I)(0,0,w,h);g('DrawArrays',None,U,I,I)(4,0,3);out=np.zeros_like(pre,dtype=np.uint8);g('ReadPixels',None,I,I,I,I,U,U,P)(0,0,w,h,0x1908,0x1401,out.ctypes.data);assert g('GetError',U)()==0
 g('DeleteProgram',None,U)(pr);g('DeleteFramebuffers',None,I,C.POINTER(U))(1,C.byref(fbo));ts.append(target);g('DeleteTextures',None,I,C.POINTER(U))(len(ts),(U*len(ts))(*ts));g('ActiveTexture',None,U)(0x84c0);return out

oldtone=literal(oldp,'PHOTO_TONE_27003_FRAGMENT_SHADER');tone=literal(p,'PHOTO_TONE_27003_FRAGMENT_SHADER');plans={}
for l in (root/'tests/plans.txt').read_text().splitlines():
 name,sh,st,weight,wide,*v=l.split()
 if float(sh)==0. and float(st)==1.:
  v=list(map(float,v));plans[name]=v
for name,v in plans.items():
 u={'uPhoto':0,'uLegacyTone[0]':v[:256],'uSaturation27005':1.,'uNaturalStrength27012':1.}
 base=render(oldtone,pre,u,input16=True,output8=True)[::-1].copy()
 new=render(tone,pre,{**u,'uMeasure27013':0,'uAdaptive27013':1,'uBase27013[0]':v[256:512],'uTarget27013[0]':v[512:]},input16=True,output8=True)[::-1].copy()
 def inputs(sdr,hr,pr=pre):return [('uLutLuminanceGainTexture',identity,0x881a),('uSdrTexture',sdr,0x881a),('uHdrTexture',hr,0x881a),('uPreToneSdrTexture',pr,0x881a)]
 nohead=hdr.copy();nohead[:,:,:3]=np.minimum(nohead[:,:,:3],1.)
 assert np.all(draw(shader,inputs(new,nohead),1)[:,:,:3]==0)
 m=draw(shader,inputs(new,hdr),1);assert np.all(m[:,:,0]==m[:,:,1]) and np.all(m[:,:,1]==m[:,:,2]) and np.all(m[:,:,3]==255)
 darkpre=rgb_input(np.repeat([[.12,.12,.12]],n,0));dark=rgb_input(np.repeat([[.06,.06,.06]],n,0));assert np.all(draw(shader,inputs(dark,hdr,darkpre),1)[:,:,:3]==0)
 assert np.array_equal(draw(shader,inputs(base,hdr),0),draw(old,inputs(base,hdr),0))
 print('PASS',name,'actual coupled SDR/HDR shader, no-headroom unity, dark unity, neutral bounded gainmap; Night shader unchanged')
