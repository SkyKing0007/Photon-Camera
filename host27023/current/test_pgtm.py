from gles_harness import *
from pathlib import Path
R=Path(os.environ['PHOTON_27023_CANDIDATE'])/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
source=(Path(os.environ['PHOTON_27023_EXPANDED'])/'Iris27023PgtmShader__getCELL_SAMPLES.comp').read_text()
assert '${' not in source
sh=compileShader(0x91b9,source);p=g('CreateProgram',U)();g('AttachShader',None,U,U)(p,sh);g('LinkProgram',None,U)(p);ok=I();g('GetProgramiv',None,U,U,C.POINTER(I))(p,0x8b82,C.byref(ok));assert ok.value
W=32;H=32
rgb=np.zeros((H,W,4),np.float32);rgb[:,:,:]=[.001,.002,.003,1];rgb[:,16:,:3]=[.3,.6,.8]
def test(packed):
 a=np.ascontiguousarray(rgb.astype(np.float16).view(np.uint16) if packed else np.round(rgb*65535).astype(np.uint16));t=U();g('GenTextures',None,I,C.POINTER(U))(1,C.byref(t));g('ActiveTexture',None,U)(0x84c0);g('BindTexture',None,U,U)(0xde1,t.value);g('TexStorage2D',None,U,I,U,I,I)(0xde1,1,0x8d76,W,H);g('TexSubImage2D',None,U,I,I,I,I,I,U,U,P)(0xde1,0,0,0,W,H,0x8d99,0x1403,a.ctypes.data);g('TexParameteri',None,U,U,I)(0xde1,0x2801,0x2600);g('TexParameteri',None,U,U,I)(0xde1,0x2800,0x2600)
 g('UseProgram',None,U)(p)
 # Ensure different sampler types do not alias units, even though disabled.
 for n,val in dict(uRawTexture=0,uLensShadingMap=1,uHueSatMap=2,uSamplesPerPixel=4,uHalfBits27023=int(packed),uCfaPattern=0,uLensShadingEnabled=0,uLensShadingUsesDngGrid=0,uHueSatEnabled=0,uHueSatEncoding=0,uHueSatSupportOverrange=0,uWarpCount=0).items():
  l=g('GetUniformLocation',I,U,S)(p,n.encode());assert l>=0,n;g('Uniform1i',None,I,I)(l,val)
 for n,val in dict(uImageSize=(W,H),uRawTextureOrigin=(0,0),uGridSize=(2,1)).items():g('Uniform2i',None,I,I,I)(g('GetUniformLocation',I,U,S)(p,n.encode()),*val)
 for n in ['uStatsBounds','uSampleSourceBounds']:g('Uniform4i',None,I,I,I,I,I)(g('GetUniformLocation',I,U,S)(p,n.encode()),0,0,W,H)
 g('Uniform4f',None,I,F,F,F,F)(g('GetUniformLocation',I,U,S)(p,b'uBlackLevel'),0,0,0,0)
 g('Uniform1f',None,I,F)(g('GetUniformLocation',I,U,S)(p,b'uWhiteLevel'),65535.)
 g('UniformMatrix3fv',None,I,I,U,P)(g('GetUniformLocation',I,U,S)(p,b'uColorCorrectionMatrix'),1,0,np.eye(3,dtype=np.float32).ctypes.data)
 b=(U*2)();g('GenBuffers',None,I,C.POINTER(U))(2,b)
 for j,size in enumerate([512*4,32]):
  g('BindBuffer',None,U,U)(0x90d2,b[j]);g('BufferData',None,U,C.c_ssize_t,P,U)(0x90d2,size,None,0x88e9);g('BindBufferBase',None,U,U,U)(0x90d2,j,b[j])
 g('DispatchCompute',None,U,U,U)(2,1,1);g('MemoryBarrier',None,U)(0xffffffff);g('BindBuffer',None,U,U)(0x90d2,b[0]);ptr=g('MapBufferRange',P,U,C.c_ssize_t,C.c_ssize_t,U)(0x90d2,0,2048,1);assert ptr
 res=np.ctypeslib.as_array(C.cast(ptr,C.POINTER(F)),shape=(512,)).copy();g('UnmapBuffer',U,U)(0x90d2);assert g('GetError',U)()==0
 dec=a.view(np.float16).astype(np.float32) if packed else a.astype(np.float32)/65535
 # For each cell, all 256 samples belong to the corresponding uniform half.
 expected=np.dot(dec[0,[0,16],:3],[20/61,40/61,1/61]);assert np.max(np.abs(res.reshape(2,256)-expected[:,None]))<2e-7,(res[:4],res[-4:],expected)
 return res
x=test(True);y=test(False);print('PASS actual PGTM CELL_SAMPLES shader compile, 512 samples packed-half and 512 ordinary uint16 with original profile weights')
Path(__file__).with_name('pgtm_cell_samples.comp').write_text(source+'\n')
