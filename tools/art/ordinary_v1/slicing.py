"""Slice a single authored world blade into complementary capped native art states."""
import numpy as np
from meshio_game import Mesh
def cap_faces(pts,tex,normal):
 seen={tuple(np.round(p,5)):(p,t) for p,t in zip(pts,tex)}
 if len(seen)<3:return []
 p=np.array([r[0] for r in seen.values()]);u=np.array([r[1] for r in seen.values()]);c=p.mean(0);cu=u.mean(0)
 order=np.argsort(np.arctan2(p[:,2]-c[2],p[:,1]-c[1]));out=[]
 for i,j in zip(order,np.roll(order,-1)):
  pp=np.array([c,p[i],p[j]]);uv=np.array([cu,u[i],u[j]])
  if np.dot(np.cross(pp[1]-pp[0],pp[2]-pp[0]),normal)<0:pp=pp[::-1];uv=uv[::-1]
  if np.linalg.norm(np.cross(pp[1]-pp[0],pp[2]-pp[0]))>1e-7:out.append(('blade',pp,uv))
 return out
def cut(m,x,keep_right):
 sgn=1 if keep_right else -1;dist=(m.p[:,:,0]-x)*sgn
 inside=np.all(dist>=-1e-9,axis=1);mixed=np.where((dist.max(1)>1e-9)&(dist.min(1)<-1e-9))[0];out=[];cp=[];cu=[]
 for i in mixed:
  vs=m.p[i];us=m.u[i];ds=dist[i];ps=[];ts=[]
  for j in range(3):
   k=(j+1)%3
   if ds[j]>=-1e-9:ps.append(vs[j]);ts.append(us[j])
   if (ds[j]>=0)!=(ds[k]>=0):
    f=ds[j]/(ds[j]-ds[k]);new=vs[j]+(vs[k]-vs[j])*f;t=us[j]+(us[k]-us[j])*f;ps.append(new);ts.append(t);cp.append(new);cu.append(t)
  for j in range(1,len(ps)-1):
   out.append(('blade',np.array([ps[0],ps[j],ps[j+1]]),np.array([ts[0],ts[j],ts[j+1]])))
 if len(cp):out+=cap_faces(cp,cu,np.array([-sgn,0,0]))
 return Mesh.cat(m[inside],Mesh.from_faces(out))
def segment(m,t0,t1):
 lo,hi=m.bounds();l=hi[0]-lo[0];r=m
 if t0>1e-6:r=cut(r,hi[0]-l*t0,False)
 if t1<1-1e-6:r=cut(r,hi[0]-l*t1,True)
 return r
