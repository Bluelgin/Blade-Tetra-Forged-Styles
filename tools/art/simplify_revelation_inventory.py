"""3-D LOD for the three inventory groups of a projected Revelation OBJ.

Requires Python 3.10+, NumPy and fast-simplification==0.2.0.
Usage: python simplify_revelation_inventory.py <projected directory> <new directory>
No resource pack / runtime dependency. Operates on the already projected mesh;
no assumptions about the crossing angle. Keeps material seams and world groups.
"""
from pathlib import Path
import argparse
import numpy as np
from fast_simplification import simplify

ITEM = ('item_blade', 'item_bladens', 'item_damaged')
def parse(raw):
    pools = {k:[] for k in ('v','vt','vn')}
    groups = {}
    for l in raw.splitlines():
        k,_,d=l.partition(' ')
        if k in pools:
            pools[k].append(tuple(map(float,d.split())))
        if k=='g':
            groups[d]=[]
        if k=='f':
            groups[next(reversed(groups))].append([tuple(map(int,p.split('/'))) for p in d.split()])
    return {k:np.array(s,dtype=float) for k,s in pools.items()}, {k:np.array(s,dtype=int)-1 for k,s in groups.items()}

def reduce(pools, faces, frac):
    # Replay the exact edge collapses to identify the original surviving face
    # and retain per-corner UVs (including discontinuities across atlas seams).
    ids,old=np.unique(faces[:,:,0],return_inverse=True)
    old=old.reshape(-1,3)
    xyz,tri,collapses=simplify(pools['v'][ids],old,target_reduction=1-frac,
                                 agg=5,return_collapses=True)
    remap=np.arange(len(ids))
    for a,b in collapses[::-1]:
        remap[b]=remap[a]
    remapped=remap[old]
    kept=np.all(remapped!=np.roll(remapped,1,axis=1),axis=1)
    mapped=np.unique(remapped[kept],return_inverse=True)[1].reshape(-1,3)
    if not np.array_equal(mapped,tri):
        raise ValueError('Unsupported simplifier output order; refusing to mix UV seams')
    pos=xyz[tri]
    vec=np.cross(pos[:,1]-pos[:,0],pos[:,2]-pos[:,0])
    length=np.linalg.norm(vec,axis=1)
    good=length>1.e-6
    uvix=faces[kept,:,1][good]
    normals=pools['vn'][faces[kept,:,2]][good]
    flat=(vec[good]/length[good,None])[:,None,:]
    normals=np.where((normals*flat).sum(-1,keepdims=True)<.15,flat,normals)
    return pos[good],uvix,normals

def build(raw,frac):
    pools,g=parse(raw)
    assert set(ITEM)<=set(g)
    # Preserve existing world face indices and all UV atlas entries. Reuse
    # inventory-only position/normal indices before adding any new ones.
    free={}; known={}; replacements={}
    for k,axis in [('v',0),('vn',2)]:
        protected={i for group,fs in g.items() if group not in ITEM for i in fs[:,:,axis].flat}
        free[k]=[i for i in reversed(range(len(pools[k]))) if i not in protected]
        known[k]={}; replacements[k]={}
    def index(k,p):
        value=' '.join('0' if abs(x)<.5e-6 else ('%.6f'%x).rstrip('0').rstrip('.') for x in p)
        if value not in known[k]:
            i=free[k].pop()
            known[k][value]=i
            replacements[k][i]=k+' '+value
        return known[k][value]+1
    views={}
    for group in ITEM:
        pos,uv,normals=reduce(pools,g[group],frac)
        views[group]=['f '+' '.join('%d/%d/%d'%(index('v',p),t+1,index('vn',n))
                     for p,t,n in zip(pt,ut,nt)) for pt,ut,nt in zip(pos,uv,normals)]
    group=''
    cursor={'v':-1,'vn':-1}
    lines=[]
    for l in raw.splitlines():
        k,_,d=l.partition(' ')
        if k=='g':
            group=d
            lines.append(l)
            if d in ITEM:lines.extend(views[d])
        elif k=='f' and group in ITEM:
            continue
        elif k in cursor:
            cursor[k]+=1
            i=cursor[k]
            lines.append(replacements[k].get(i,l))
        else:
            lines.append(l)
    result='\n'.join(lines)+'\n'
    b,h=parse(result)
    assert np.array_equal(b['vt'],pools['vt'])
    for group,faces in h.items():
        if group not in ITEM:
            assert np.array_equal(g[group],faces)
            for axis,channel in enumerate(('v','vt','vn')):
                indices=faces[:,:,axis]
                assert np.array_equal(pools[channel][indices],b[channel][indices])
        else:
            pts=b['v'][faces[:,:,0]]
            n=b['vn'][faces[:,:,2]]
            fc=np.cross(pts[:,1]-pts[:,0],pts[:,2]-pts[:,0])
            assert np.isfinite(pts).all() and np.isfinite(n).all()
            assert np.linalg.norm(fc,axis=1).min()>1e-8
            assert np.min((fc[:,None,:]*n).sum(-1))>0.
            print(group,len(g[group]),'->',len(faces),flush=True)
    return result

if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('source',type=Path)
    ap.add_argument('out',type=Path)
    ap.add_argument('--ratio',type=float,default=.22)
    args=ap.parse_args()
    if args.source.resolve()==args.out.resolve(): raise ValueError('Never replace original art')
    args.out.mkdir(parents=True,exist_ok=True)
    for name in ('aeglos','longinus'):
        path=args.source/(name+'.obj')
        if not path.exists(): path=args.source/name/(name+'.obj')
        print(name)
        (args.out/path.name).write_bytes(build(path.read_text(),args.ratio).encode())
