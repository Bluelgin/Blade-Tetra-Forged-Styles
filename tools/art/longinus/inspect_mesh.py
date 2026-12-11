from collections import defaultdict,Counter
from pathlib import Path
import numpy as np
from PIL import Image
import sys
SRC=Path('/workspace/shared/aeglos-sol/source/src/main/resources/assets/blade_tetra/model/revelation/aeglos')
def read(p):
 v=[];u=[];n=[];groups=defaultdict(list);g='None'
 for s in p.read_text().splitlines():
  if s.startswith('v '):v.append(tuple(map(float,s.split()[1:4])))
  elif s.startswith('vt '):u.append(tuple(map(float,s.split()[1:3])))
  elif s.startswith('vn '):n.append(tuple(map(float,s.split()[1:4])))
  elif s.startswith('g '):g=s[2:].strip()
  elif s.startswith('f '):
   vv=[tuple(int(k)-1 if k else -1 for k in e.split('/')) for e in s.split()[1:]]
   if len(vv)!=3:raise ValueError(len(vv))
   groups[g].append(vv)
 return np.array(v),np.array(u),np.array(n),{g:np.array(fs,int) for g,fs in groups.items()}
def comps(v,fs):
 # OBJ uses split vertices at seams; weld spatially within 0.00005 then find connected islands.
 uniq,iv=np.unique(np.round(v,4),axis=0,return_inverse=True)
 setx=list(range(len(uniq)))
 def root(k):
  while setx[k]!=k:setx[k]=setx[setx[k]];k=setx[k]
  return k
 def union(a,b):setx[root(b)]=root(a)
 for a,b,c in iv[fs[:,:,0]]:union(a,b);union(b,c)
 d=defaultdict(list)
 for i,(a,b,c) in enumerate(iv[fs[:,:,0]]):d[root(a)].append(i)
 return sorted(d.values(),key=lambda f:(v[fs[f,:,0],0].min(),v[fs[f,:,0],1].min(),v[fs[f,:,0],2].min(),len(f)))
def info(p=SRC):
 v,u,n,gs=read(p/'aeglos.obj')
 print('vuvnorm',list(map(len,[v,u,n])), list((g,len(f),v[f[:,:,0]].min((0,1)),v[f[:,:,0]].max((0,1))) for g,f in gs.items()))
 mt=np.asarray(Image.open(p/'aeglos_mask.png').convert('RGBA'));tx=np.asarray(Image.open(p/'aeglos.png').convert('RGBA'))
 for g,f in gs.items():
  print('----',g,'----')
  L=comps(v,f); print('components',len(L))
  if g!='blade' and g!='sheath' and g!='blade_fragment' and g!='blade_damaged':continue
  for i,idx in enumerate(L):
   vv=v[f[idx,:,0]]; uv=u[f[idx,:,1]].mean(1)
   # SlashBlade OBJ parser flips v. source is raw .obj
   uu=(np.clip(uv[:,0],0,.99999)*256).astype(int);yy=(np.clip(1-uv[:,1],0,.99999)*256).astype(int)
   pix=tx[yy,uu,:]; masks=mt[yy,uu,:]
   print('%2d %5d'% (i,len(idx)),'bbox',np.round(vv.min((0,1)),1),np.round(vv.max((0,1)),1),'uv',np.round(uv.min(0)*256).astype(int),np.round(uv.max(0)*256).astype(int),'color',np.round(np.median(pix,axis=0)).astype(int),'mask',Counter('RGBY'.find(({(255,0,0):'R',(0,255,0):'G',(0,0,255):'B',(255,255,0):'Y'}.get(tuple(q[:3]),'-'))) for q in masks).most_common(2))
if __name__=='__main__':info()
