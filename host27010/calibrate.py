from pathlib import Path
import cv2,numpy as np,json
P=Path('photos'); iris=sorted(P.glob('IMG*.jpg')); ark=sorted(P.glob('Ark*.jpg'))
# Work in decoded base JPEG, no gainmap. Projective alignment of downsampled images;
# only locally consistent pairs of warm colors are used, not branch-edge pixels.
def load(p):
 im=cv2.imread(str(p)); return cv2.resize(im,(im.shape[1]//3,im.shape[0]//3),interpolation=cv2.INTER_AREA)
def align(a,b):
 sift=cv2.SIFT_create(nfeatures=5000);ak,ad=sift.detectAndCompute(cv2.cvtColor(a,cv2.COLOR_BGR2GRAY),None);bk,bd=sift.detectAndCompute(cv2.cvtColor(b,cv2.COLOR_BGR2GRAY),None)
 matches=cv2.BFMatcher().knnMatch(bd,ad,k=2); good=[m for m,n in matches if m.distance<.70*n.distance]
 src=np.float32([bk[m.queryIdx].pt for m in good]);dst=np.float32([ak[m.trainIdx].pt for m in good]); H,mask=cv2.findHomography(src,dst,cv2.RANSAC,2.); assert H is not None and mask.sum()>30
 return cv2.warpPerspective(b,H,(a.shape[1],a.shape[0])),int(mask.sum())
def decode(c):return np.where(c<=.04045,c/12.92,((c+.055)/1.055)**2.4)
def encode(c):c=np.clip(c,0,1);return np.where(c<=.0031308,12.92*c,1.055*c**(1/2.4)-.055)
w=np.array([.2126,.7152,.0722],np.float32)
def soft(rgb,k):
 y=(rgb*w).sum(-1,keepdims=True);d=rgb-y;extent=np.maximum(d.max(-1,keepdims=True)/np.maximum(1-y,1e-6),-d.min(-1,keepdims=True)/np.maximum(y,1e-6));over=np.maximum(extent-k,0);return y+d*np.where(extent>k,(k+(1-k)*over/np.maximum(1-k+over,1e-6))/np.maximum(extent,1e-6),1)
def stats(x):
 return np.quantile(x,[.1,.5,.9]).round(4).tolist()
pairs=[]
for i,(p,q) in enumerate(zip(iris,ark)):
 a=load(p); b,n=align(a,load(q));
 a=a[:,:,::-1]/255.;b=b[:,:,::-1]/255.
 av=a.max(2);bv=b.max(2); asp=av-a.min(2);bsp=bv-b.min(2);ah=(a[:,:,1]-a[:,:,2])/np.maximum(asp,1e-6);bh=(b[:,:,1]-b[:,:,2])/np.maximum(bsp,1e-6); sat=asp/np.maximum(av,1e-6);bsat=bsp/np.maximum(bv,1e-6)
 # Restrict warm, bright, high chroma, approximately corresponding colors. Use matching hue/order and local patches.
 sel=(a[:,:,0]==av)&(b[:,:,0]==bv)&(a[:,:,2]==a.min(2))&(b[:,:,2]==b.min(2))&(ah>.22)&(ah<.75)&(bh>.22)&(bh<.75)&(np.abs(ah-bh)<.15)&(av>.70)&(bv>.55)&(sat>.60)&(bsat>.40)
 if i==2:
  h,ww=sel.shape; sel[int(.53*h):,:]=False
 aa=a[sel];bb=b[sel]; print(i,p.name,n,'pairs',len(aa),'saturation iris',stats(sat[sel]),'ark',stats(bsat[sel]),'nearclip',float(np.mean(av[sel]>.98)),float(np.mean(bv[sel]>.98)))
 pairs.append((aa,bb))
a,b=pairs[2]; aa=decode(a);target=(b.max(1)-b.min(1))/b.max(1)
for k in [.50,.55,.60,.65,.70,.75,.80,.85,.90,.95]:
 out=encode(soft(aa,k));s=(out.max(1)-out.min(1))/out.max(1);print('knee',k,'median',np.median(s),'target',np.median(target),'mean_abs_sat_err',np.abs(s-target).mean())
# use a median calibration target; held-out results are explicitly not RAW pipeline proof.
np.savez_compressed('calibration_pairs.npz',**{f'{kind}{i}':x for i,(a,b) in enumerate(pairs) for kind,x in [('iris',a),('ark',b)]})
