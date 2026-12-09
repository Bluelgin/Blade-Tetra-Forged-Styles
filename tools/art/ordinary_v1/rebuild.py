#!/usr/bin/env python3
"""Reproduce checked-in alpha9 shapes from registered part mounts (numpy only, no git history)."""
from pathlib import Path
from functools import lru_cache
import gzip,json,argparse,tempfile
import numpy as np
from meshio_game import Mesh,write_obj,split_obj
from slicing import cut,segment
@lru_cache(maxsize=64)
def load(path,group):return split_obj(path)[group]
def from_plan(stem,plan,registry,parts,tsubas,sayas):
 form,saya,gd,h=stem.split('_')
 b=load(parts/f'part_blade_{form}.obj','blade');grip=load(parts/f'part_grip_{h}.obj','blade')
 guard=load(tsubas/f'tsuba_{gd}.obj','blade');sc=load(sayas/f'{form}_{saya}.obj','sheath')
 collar,ok,bg=[registry[idx] for idx in plan['fixed']]
 x=plan['break-x'];t=plan['break-t'];end=plan['tip-t'];br=cut(b,x,True);frag=cut(b,x,False)
 def A(key):return np.array(plan[key])
 def F(m,key):return m.tr(np.array(plan['frames'][key]))
 intact=Mesh.cat(b,collar,guard,grip);broken=Mesh.cat(br,collar,guard,grip.tr(A('damaged-grip')))
 icon0=Mesh.cat(ok,F(guard,'intact-guard'),F(collar,'intact-collar'),F(grip,'intact-grip'),F(b,'intact-blade'))
 a,xx,corr=map(np.asarray,plan['sheath-stations']);sh=sc.tr(a);src=sc.p[:,::-1] if np.linalg.det(a[:3])<0 else sc.p
 sh.p+=np.stack([np.interp(src[...,0],xx,corr[:,d]) for d in range(3)],axis=-1)
 cuts=np.linspace(t,end,len(plan['middle'])+1)
 pieces=[segment(b,t0,t1).tr(np.array(m)) for t0,t1,m in zip(cuts,cuts[1:],plan['middle'])]
 idam=Mesh.cat(bg,F(grip,'broken-grip'),F(guard,'broken-guard'),F(collar,'broken-collar'),br.tr(A('broken-root')),segment(b,end,1).tr(A('broken-tip')),*pieces)
 return dict(blade=intact,blade_damaged=broken,blade_fragment=frag,sheath=sc,item_blade=Mesh.cat(sh,icon0),item_bladens=icon0,item_damaged=idam,effect=sc)
def main():
 ROOT=Path(__file__).resolve().parent;p=argparse.ArgumentParser()
 for k,v in [('registration','profiles/registration-v1.json.gz'),('tsubas','tsuba'),('sayas','saya')]:p.add_argument('--'+k,type=Path,default=ROOT/v)
 p.add_argument('--parts',type=Path,help='Optional already-built world blades and grips');p.add_argument('--envelopes',type=Path,default=ROOT/'profiles'/'shape-envelopes-v1.json.gz');p.add_argument('--out',type=Path,required=True);p.add_argument('--only',nargs='+');a=p.parse_args();a.out.mkdir(exist_ok=True,parents=True)
 data=json.loads(gzip.decompress(a.registration.read_bytes()));assert data['format']==1
 tmp=None
 if not a.parts:
  from make_parts import build
  tmp=tempfile.TemporaryDirectory();a.parts=Path(tmp.name);build(None,a.parts,a.envelopes)
 registry={k:Mesh(*v) for k,v in data['fixed'].items()}
 stems=a.only or list(data['models'])
 for stem in stems:
  groups=from_plan(stem,data['models'][stem],registry,a.parts,a.tsubas,a.sayas);_,dropped=write_obj(a.out/(stem+'.obj'),groups,marker=True)
  if dropped:raise ValueError((stem,'quantized degenerate triangles',dropped))
 print('Rebuilt',len(stems),'ordinary models (8 native drawing states plus two zero-face identity markers).')
if __name__=='__main__':main()
