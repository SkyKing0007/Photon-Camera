import numpy as np, cv2
from PIL import Image,ImageOps
from pathlib import Path
from scipy.optimize import least_squares
r=Path(__file__).resolve().parents[1]/'refs';w=np.array([.2126,.7152,.0722]);
def dec(x):return np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
def enc(x):return np.where(x<=.0031308,12.92*x,1.055*np.maximum(x,0)**(1/2.4)-.055)
def smooth(a,b,q): t=np.clip((q-a)/(b-a),0,1);return t*t*(3-2*t)
def curve(q,k):return q*(1-k*smooth(.045,.20,q)*(1-smooth(.32,.94,q)))
def im(p):
 x=ImageOps.exif_transpose(Image.open(p));x.thumbnail((1200,1200));return np.asarray(x.convert('RGB'))
D=[]
for a,i in zip(sorted(r.glob('Ark*.jpg')),sorted(r.glob('IMG*.jpg'))):
 A=im(a);I=im(i);ag=cv2.cvtColor(A,cv2.COLOR_RGB2GRAY);ig=cv2.cvtColor(I,cv2.COLOR_RGB2GRAY);sift=cv2.SIFT_create(3500);ka,da=sift.detectAndCompute(ag,None);ki,di=sift.detectAndCompute(ig,None);m=[x for x,y in cv2.BFMatcher().knnMatch(di,da,k=2) if x.distance<.7*y.distance];assert len(m)>20
 h,inlier=cv2.findHomography(np.float32([ka[x.trainIdx].pt for x in m]),np.float32([ki[x.queryIdx].pt for x in m]),cv2.RANSAC,3);assert h is not None and inlier.sum()>20
 a2=cv2.warpPerspective(A,h,(I.shape[1],I.shape[0]));mask=cv2.warpPerspective(np.ones(A.shape[:2],np.uint8),h,(I.shape[1],I.shape[0]),flags=cv2.INTER_NEAREST)>0
 # low-pass both to reduce differences in focus / texture and JPEG quantization; match only valid overlap
 x=enc(cv2.GaussianBlur(dec(I/255.)@w,(15,15),3))[mask];y=enc(cv2.GaussianBlur(dec(a2/255.)@w,(15,15),3))[mask]
 bins=np.array([.03,.06,.10,.15,.20,.30,.40,.50,.60,.70,.80,.90,.95]);q=[];v=[]
 for l,u in zip(bins[:-1],bins[1:]):
  sel=(x>=l)&(x<u)
  if sel.sum()>100:q.append(np.median(x[sel]));v.append(np.median(y[sel]))
 q=np.array(q);v=np.array(v);D.append((q,v));print(i.name,a.name,'matches',int(inlier.sum()),'pairs',np.round(np.stack([q,v],1),3).tolist())
for j in range(3):
 q=np.concatenate([d[0] for k,d in enumerate(D) if k!=j]);v=np.concatenate([d[1] for k,d in enumerate(D) if k!=j]);res=least_squares(lambda a:curve(q,a[0])-v,[.25],bounds=(0,.5),loss='soft_l1',f_scale=.03);k=res.x[0];x,y=D[j];print('held-out',j,'k',k,'MAE',np.mean(abs(x-y)),np.mean(abs(curve(x,k)-y)))
q=np.concatenate([d[0] for d in D[:2]]);v=np.concatenate([d[1] for d in D[:2]]);k=least_squares(lambda a:curve(q,a[0])-v,[.25],bounds=(0,.5),loss='soft_l1',f_scale=.03).x[0];print('train 0/1; use rounded conservative amplitude',k)
def curve2(q,k):return q*(1-smooth(.045,.20,q)*(k[0]*(1-smooth(.23,.62,q))+k[1]*(1-smooth(.46,.94,q))))
for j in range(3):
 q=np.concatenate([d[0] for k,d in enumerate(D) if k!=j]);v=np.concatenate([d[1] for k,d in enumerate(D) if k!=j]);k=least_squares(lambda a:curve2(q,a)-v,[.22,.1],bounds=([0,0],[.30,.12]),loss='soft_l1',f_scale=.03).x;x,y=D[j];print('bounded 2 parameter held-out',j,'k',k,'MAE',np.mean(abs(x-y)),np.mean(abs(curve2(x,k)-y)))
