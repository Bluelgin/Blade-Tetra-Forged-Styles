"""Tiny triangle OBJ reader/writer. UVs exposed internally in the game's 128px top-left logical atlas."""
from pathlib import Path
from collections import defaultdict
import numpy as np
SLOTS=('blade','grip','guard','collar','saya','other')
def slot(u,v):
 if u<64 and v<32: return 'blade'
 if (u<48 and 57<v<83) or (1<=u<47 and 87<=v<109):return 'grip'
 if 48<=u<78 and 56<v<83:return 'guard'
 if 78<=u<100 and 56<v<84:return 'collar'
 if u<64 and 32<v<56:return 'saya'
 return 'other'
def split_obj(p):
 vs=[];ts=[];gg={};g=None
 for l in Path(p).read_text().splitlines():
  if l.startswith('v '):vs.append(tuple(map(float,l.split()[1:4])))
  elif l.startswith('vt '):a=l.split();ts.append((float(a[1])*128,(1-float(a[2]))*128))
  elif l.startswith(('o ','g ')):g=l[2:].strip();gg[g]=[]
  elif l.startswith('f '):
   ft=[tuple(int(k)-1 for k in q.split('/')[:2]) for q in l.split()[1:]]
   for j in range(1,len(ft)-1):
    sel=[ft[0],ft[j],ft[j+1]]
    P=[vs[a] for a,b in sel];T=[ts[b] for a,b in sel];c=slot(sum(q[0] for q in T)/3,sum(q[1] for q in T)/3);gg[g].append((c,P,T))
 return {g:Mesh.from_faces(fs) for g,fs in gg.items()}
class Mesh:
 def __init__(self, pos, tex, cats):
  self.p=np.array(pos,float).reshape(-1,3,3);self.u=np.array(tex,float).reshape(-1,3,2);self.c=np.array(cats,dtype='U10')
 def __len__(self):return len(self.p)
 def __getitem__(self,keys):return Mesh(self.p[keys],self.u[keys],self.c[keys])
 @classmethod
 def empty(cls):return Mesh([],[],[])
 @classmethod
 def from_faces(cls,ff):
  if not ff:return cls.empty()
  c,p,u=zip(*ff);return cls(p,u,c)
 def cats(self, *cs):return self[np.isin(self.c,cs)]
 def xyz(self):return self.p.reshape(-1,3)
 def tr(self,A):
  if np.shape(A)!=(4,3):raise ValueError(np.shape(A))
  p=self.p@A[:3]+A[3]
  if np.linalg.det(A[:3])<0:return Mesh(p[:,::-1],self.u[:,::-1],self.c)
  return Mesh(p,self.u,self.c)
 def bounds(self):pp=self.xyz();return pp.min(0),pp.max(0)
 def as_faces(self):return list(zip(self.c,self.p,self.u))
 def exclude(self,*cs):return self[~np.isin(self.c,cs)]
 @staticmethod
 def cat(*meshes):
  a=[m for m in meshes if len(m)];return Mesh(np.concatenate([m.p for m in a]),np.concatenate([m.u for m in a]),np.concatenate([m.c for m in a])) if a else Mesh.empty()
def fmt(v):
 s=f'{v:.5f}'.rstrip('0').rstrip('.');return '0' if s in ('-0','') else s
def write_obj(path,gg,marker=False):
 # The native loader computes the flat face normal when vn is absent.
 # This reduces the zipped matrix by nearly half without changing a visible normal;
 # v/vt is intentional and preserves UV seams on independent position indices.
 vs={};ts={};body=[];deg=0;counts={}
 def idx(d,k):return d.setdefault(tuple(k),len(d)+1)
 for g,m in gg.items():
  body.append('o '+g);counts[g]=0
  if not len(m):continue
  pp=np.round(m.p,3 if marker else 5);uv=np.round(m.u*np.array([1/128,-1/128])+np.array([0,1]),5)
  area2=np.linalg.norm(np.cross(pp[:,1]-pp[:,0],pp[:,2]-pp[:,0]),axis=1)
  for i,(p,t) in enumerate(zip(pp.tolist(),uv.tolist())):
   if area2[i]<1e-8:deg+=1;continue
   ids=[f'{idx(vs,v)}/{idx(ts,w)}' for v,w in zip(p,t)];body.append('f '+' '.join(ids));counts[g]+=1
 if marker:
  # Preserve the V1 renderer contract; only masters rebuilt with the V2 layouts
  # opt into the independent raised-braid/guard finish in newer clients.
  body.extend(('g bt_ordinary_assembly_v1','g bt_ordinary_polish_v2'))
 with open(path,'w') as f:
  f.write('# Blade Tetra ordinary modular assembly v1\n')
  for h,tab in [('v',vs),('vt',ts)]:
   for row in tab:f.write(h+' '+' '.join(fmt(x) for x in row)+'\n')
  f.write('\n'.join(body)+'\n')
 return counts,deg
