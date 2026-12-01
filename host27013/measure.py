from PIL import Image,ImageOps
from pathlib import Path
import numpy as np,cv2,json
r=(Path(__file__).resolve().parents[1]/'refs');w=np.array([.2126,.7152,.0722]);out=[]
def dec(x):return np.where(x<=.04045,x/12.92,((x+.055)/1.055)**2.4)
def enc(x):return np.where(x<=.0031308,12.92*x,1.055*np.maximum(x,0)**(1/2.4)-.055)
def im(p):
 x=ImageOps.exif_transpose(Image.open(p));x.thumbnail((1200,1200));return np.asarray(x.convert('RGB'))
for a,i in zip(sorted(r.glob('Ark*.jpg')),sorted(r.glob('IMG*.jpg'))[:3]):
 A=im(a);I=im(i);ag=cv2.cvtColor(A,cv2.COLOR_RGB2GRAY);ig=cv2.cvtColor(I,cv2.COLOR_RGB2GRAY);sift=cv2.SIFT_create(3500);ka,da=sift.detectAndCompute(ag,None);ki,di=sift.detectAndCompute(ig,None);m=[x for x,y in cv2.BFMatcher().knnMatch(di,da,k=2) if x.distance<.7*y.distance];h,inlier=cv2.findHomography(np.float32([ka[x.trainIdx].pt for x in m]),np.float32([ki[x.queryIdx].pt for x in m]),cv2.RANSAC,3);assert inlier.sum()>20
 a2=cv2.warpPerspective(A,h,(I.shape[1],I.shape[0]));mask=cv2.warpPerspective(np.ones(A.shape[:2],np.uint8),h,(I.shape[1],I.shape[0]),flags=cv2.INTER_NEAREST)>0;mask=cv2.erode(mask.astype(np.uint8),np.ones((15,15),np.uint8))>0
 mask[int(I.shape[0]*.90):,int(I.shape[1]*.85):]=False
 ix=enc(cv2.GaussianBlur(dec(I/255.)@w,(15,15),3));ay=enc(cv2.GaussianBlur(dec(a2/255.)@w,(15,15),3));x=ix[mask];y=ay[mask]
 bins=np.array([0,.015,.03,.045,.06,.10,.15,.20,.30,.40,.50,.60,.70,.80,.90,.95,1.01]);pairs=[]
 for l,u in zip(bins[:-1],bins[1:]):
  sel=(x>=l)&(x<u)
  if sel.sum()>100:pairs.append([float(np.median(x[sel])),float(np.median(y[sel])),int(sel.sum()),float(np.median(abs(y[sel]-np.median(y[sel]))))])
 quant=np.quantile(ix,[.05,.1,.25,.5,.75,.9,.95,.99]);qa=np.quantile(ay[mask],[.05,.1,.25,.5,.75,.9,.95,.99]);print(i.name,a.name,'inliers',inlier.sum(),'quant',np.round(quant,3),'ark',np.round(qa,3),'pairs',np.round(pairs,3).tolist());out.append(dict(iris=i.name,ark=a.name,quantiles=quant.tolist(),ark_quantiles=qa.tolist(),pairs=pairs,inliers=int(inlier.sum())))
(Path(__file__).resolve().parent/'measure.json').write_text(json.dumps(out,indent=2))
