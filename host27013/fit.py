import json,numpy as np
from scipy.optimize import minimize,LinearConstraint
from pathlib import Path
r=Path(__file__).parent; d=json.loads((r/'measure.json').read_text())
X=np.array([0,.045,.075,.125,.175,.25,.35,.45,.55,.65,.75,.85,.94,1.]);n=len(X)
# No empirical fit at deepest toe or clipping shoulder: preserve existing shadow/white anchors.
# Monotonic minimum slope prevents flattened positive codes; upper slope bounds amplification.
A=np.diff(np.eye(n),axis=0);dx=np.diff(X)
# local safety bounds, not ArkCam parameters
constraint=LinearConstraint(A,.35*dx,2.5*dx)
bounds=[(0,0),(.045,.045)]+[(0,1)]*(n-4)+[(.94,.94),(1,1)]
def fit(ids):
    p=np.concatenate([np.array(d[i]['pairs'])[:,:2] for i in ids]); xx,yy=p.T
    good=(xx>.045)&(xx<.94);xx=xx[good];yy=yy[good]
    res=minimize(lambda y: np.mean((np.interp(xx,X,y)-yy)**2),X.copy(),method='SLSQP',constraints=[constraint],bounds=bounds,options={'ftol':1e-13,'maxiter':500});assert res.success,res.message
    return res.x
profiles=[fit([0,2]),fit([1])]
for i in (0,2):
    z=fit([2 if i==0 else 0]);p=np.array(d[i]['pairs']);q,y=p[:,:2].T;print('held-out wide',i,'baseline',np.mean(abs(q-y)),'fit',np.mean(abs(np.interp(q,X,z)-y)))
for i in range(3):
 p=np.array(d[i]['pairs']);q,y=p[:,:2].T;z=profiles[1 if i==1 else 0];print('fit',i,'baseline',np.mean(abs(q-y)),'fit',np.mean(abs(np.interp(q,X,z)-y)))
for p in profiles:print('curve',np.round(p,6).tolist())
(r/'profiles.json').write_text(json.dumps({'x':X.tolist(),'wide':profiles[0].tolist(),'shadow':profiles[1].tolist()},indent=2))
