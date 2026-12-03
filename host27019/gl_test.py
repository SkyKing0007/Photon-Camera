import sys,numpy as np
from pathlib import Path
from gles_harness import render,literal,vert,program
root=Path(__file__).resolve().parents[1]/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
s=literal(root/'raw/Iris27018ChromaCleanup.kt','shader')
program(s,literal(root/'raw/RawFullscreenQuad.kt','VERTEX_SHADER'))
print('PASS actual production vertex/fragment link')
M=np.array([[2.1354272,-.02289757,.39714703],[-.044594362,1.0738722,-.10221676],[-.12581718,-.5473115,2.8499625]])
xyz=np.array([[.7976749,.1351917,.0313534],[.2880402,.7118741,.0000857],[0,0,.82521]])@M
inv=np.linalg.inv(xyz);Y=xyz[1]; white=np.array([.96422,1,.82521]);camwhite=inv@white
N=80;yy,xx=np.indices((N,N));
def input(x):return np.concatenate([x,np.ones((N,N,1))],axis=2).astype(np.float32)
def run(x):
 a=input(x);u={'uInput':0,'uCameraToXyz':list(xyz.T.flatten()),'uXyzToCamera':list(inv.T.flatten())};a=render(s,a,{**u,'uStage':0},input16=True);a=render(s,a,{**u,'uStage':1},input16=True);return a[:,:,:3]
for level in [.025,.3,.8]:
 for width in [1,2,3,4,8]:
  y=level*np.ones((N,N));clean=y[:,:,None]*camwhite;d=np.array([[.28,.1],[-.18,.22],[.1,-.27],[-.2,-.14]])[((xx//width)+(yy//width))%4];x=clean+(np.stack([d[:,:,0]*white[0]*y,np.zeros_like(y),d[:,:,1]*white[2]*y],axis=2)@inv.T);x=np.clip(x,0,1);o=run(x);a=np.s_[8:-8,8:-8];ratio=np.linalg.norm((o-clean)[a])/np.linalg.norm((x-clean)[a]);print('level',level,'block',width,'ratio',ratio,'Yerr',np.max(np.abs((o-x)@Y)));assert ratio<.75 and np.max(np.abs((o-x)@Y))<.0005
# true colored edge + thin line, isoluminant, strong contrast, neutral texture
c1=.3*camwhite;c2=c1+inv@np.array([.07,0,-.08]);c3=c1+inv@np.array([-.07,0,.08]);x=np.tile(c1,(N,N,1));x[:,40:]=c2;x[:,15:16]=c3;o=run(x);print('edge',np.max(abs(o-x)),'line',np.max(abs(o[:,15]-x[:,15])));assert np.max(abs(o-x))<.001
# woven neutral texture, color preservation on smooth saturated patch
x=(.3*(1+.15*(-1.)**(xx+yy)))[:,:,None]*camwhite;o=run(x);print('woven',np.max(abs(o-x)), 'Y',np.max(abs((o-x)@Y)));assert np.max(abs(o-x))<.001
# bright neutral with purple fringing
x=np.tile(.2*camwhite,(N,N,1));x[:,40:]=.8*camwhite;x[:,38:40]+=(inv@np.array([.045,0,.1]));o=run(x);print('fringe',np.mean(abs(o[:,38:40]-.2*camwhite)),np.mean(abs(x[:,38:40]-.2*camwhite)));assert np.mean(abs(o[:,38:40]-.2*camwhite))<.001
# actual vertical and classify
p=root/'processor/GlesMgcRawChromaReconstructionShaders.kt'; fp=literal(p,'footprint');
def gl(name): return literal(p,name).replace('${footprint.prependIndent("        ").trimStart()}',fp).replace('$lumaWeights','vec3(1742.0, 5859.0, 591.0) * (1.0 / 8192.0)').replace('uniform ivec2 uQuadSize;',f'const ivec2 uQuadSize = ivec2({N});')
def rgba(v):return np.broadcast_to(np.array(v,np.float32),(N,N,4)).copy()
for support in (0.,.1,.25,.45,.65,1.):
 a=rgba([1.2,.8,.8,.4]); b=rgba(np.array([.8,.8,.8,.8])*support);c=rgba([support]*4);o=render(gl('sabreVertical'),a,{'uHorizontalAll':0,'uHorizontalValid':1,'uHorizontalSupport':2},extra=((1,b),(2,c)),vs=vert.replace('300 es','310 es'));print('support',support,'out',o[40,40]);assert np.ptp(o[40,40,:3])<.001 and abs(o[40,40,3]-support)<.002

# Actual classifier: same coherent edge with high and low reliable support.
q=rgba([.4,.4,.4,1.]);q[:,40:,:3]=[.7,.3,.2]
hi=render(gl('sabreClassify27014'),q,{'uColor':0},vs=vert.replace('300 es','310 es'));q[:,:,3]=.1
lo=render(gl('sabreClassify27014'),q,{'uColor':0},vs=vert.replace('300 es','310 es'))
print('edge evidence full / sparse support',hi[:,:,3].max(),lo[:,:,3].max());assert hi[:,:,3].max()>.15 and lo[:,:,3].max()<1e-6
print('PASS actual Mesa shader synthetic cases; not physical capture proof')
