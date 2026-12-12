"""Rebuild the two inventory projections from the original Blade Tetra meshes.
Python 3.9+, no third-party packages. Input layout: [name/]name.obj.
Usage: python inventory.py ORIGINAL_DIRECTORY OUTPUT_DIRECTORY
The inventory normal is the inverse transpose of the stylised projection.
The four world groups, their indices and the entire UV atlas stay untouched.
"""
from pathlib import Path
import collections, hashlib, math, sys
EXPECTED = {
    'aeglos': 'bbeac08a108a278cbcf31f34b1796afe833994e8100813106c2086f0b8f934b9',
    'longinus': '213685105746ceda5dc42b840705f415a390bfe88ddd94df0ce0eb489969ca39',
}
WORLD = ('blade','sheath','blade_damaged','blade_fragment')
ITEM = ('item_blade','item_bladens','item_damaged')
R = math.sqrt(.5)

def read(raw):
    pools = {k: [None] for k in ('v','vt','vn')}
    groups = {}
    for line in raw.splitlines():
        op,_,rest = line.partition(' ')
        if op in pools:
            pools[op].append(rest)
        elif op == 'g':
            groups[rest] = []
        elif op == 'f':
            tri = tuple(tuple(map(int,s.split('/'))) for s in rest.split())
            assert len(tri) == 3
            groups[next(reversed(groups))].append(tri)
    assert tuple(groups) == WORLD + ITEM
    return pools, groups

def fmt(point):
    return ' '.join(('%.6f'%x).rstrip('0').rstrip('.') if abs(x)>=.0000005 else '0' for x in point)

def vec(s):
    return tuple(map(float,s.split()))

def islands(faces, vertices):
    # Identify the three floating sections and their small crystals by connectivity.
    parent = {}
    def root(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i
    for tri in faces:
        a,b,c = [p[0] for p in tri]
        for i in (a,b,c):
            parent.setdefault(i,i)
        parent[root(a)] = parent[root(b)] = root(c)
    left = collections.defaultdict(lambda: 1e9)
    for i in parent:
        k = root(i)
        left[k] = min(left[k], vertices[i][0])
    def phase(x):
        if x < -210: return 2
        if x < -191: return 1.5
        if x < -120: return 1
        if x < -101: return .5
        if x < -96: return 0
        return None
    return {i:phase(left[root(i)]) for i in parent}

def project(kind, source, pos, normal, split):
    # Longitudinal and transverse axes at 45 degrees. In a normal item the
    # shortened scabbard crosses behind the blade rather than covering it.
    x,y,z = pos
    nx,ny,nz = normal
    first = kind == 'longinus'
    scabbard = source == 'sheath'
    broken = source == 'blade_damaged'
    s = -x - 36.
    # Correct the curvature in the original, shorter Longinus reference.
    k = 1/.905 if first and x < -113 else 1.
    depth = max(0.,(-x-113.)*k)
    bend = (depth / 177.)**2
    # Tilt the ring in depth, not the fracture caps (their normals are almost tangent).
    roll = .36 if not scabbard and x > -49.0 else 0.
    if scabbard:
        scale = 144./(243.2 if first else 260.8)
        along = -52.0 + s*scale
        thick, base, shade, z0, dz = .94, -13., 9.2, 9., .37
    else:
        scale = .73 if s < 0. else .51
        offset = 0.
        if s>0:
            if broken:
                scale = .82
            elif first:
                scale = .532
            else:
                scale = .444
                offset = 7.*(split or 0.)
        along = -41. + s*scale + offset + roll*z
        thick = 1.16
        base, shade, z0, dz = 3.7, 23., 20., .48
    side = base + thick*(3.2-y) - shade*bend
    px,py,pz = (along+side)*R, (side-along)*R, z0+dz*z
    nv = -ny/thick
    nu = -(nx - nv*2*shade*depth*k/(177.**2))/scale
    nw = (nz - roll*nu)/dz
    length = math.sqrt(nu*nu+nv*nv+nw*nw)
    normal_x, normal_y = (nu+nv)*R/length, (nv-nu)*R/length
    if scabbard:
        # Rotate only the inventory saya around the middle of its visible length.
        # The blade stays foreground; the two outlines meet in a readable X.
        cx, cy = (17.0-13.0)*R, (-13.0-17.0)*R
        angle = math.radians(92.)
        c, s = math.cos(angle), math.sin(angle)
        px, py = (c*(px-cx)-s*(py-cy))+3.5, (s*(px-cx)+c*(py-cy))-4.5
        normal_x, normal_y = c*normal_x-s*normal_y, s*normal_x+c*normal_y
    return (px,py,pz), (normal_x,normal_y,nw/length)

def rebuild(name, raw):
    pools, groups = read(raw)
    source = {key:[None]+[vec(p) for p in pools[key][1:]] for key in ('v','vn')}
    free, known = {}, {}
    for channel,stream in ((0,'v'),(2,'vn')):
        live = {p[channel] for g in WORLD for tri in groups[g] for p in tri}
        ids = [i for i in range(1,len(pools[stream])) if i not in live]
        free[stream] = collections.deque(ids)
        known[stream] = {}
    def alloc(stream,values):
        pool = pools[stream]
        v = fmt(values)
        if v not in known[stream]:
            if free[stream]:
                i = free[stream].popleft()
                pool[i] = v
            else:
                i = len(pool)
                pool.append(v)
            known[stream][v] = i
        return known[stream][v]
    def view(g):
        phase = islands(groups[g],source['v']) if g=='blade' and name=='aeglos' else {}
        out = []
        for tri in groups[g]:
            face = []
            for vi,ti,ni in tri:
                v,n = project(name,g,source['v'][vi],source['vn'][ni],phase.get(vi))
                face.append((alloc('v',v),ti,alloc('vn',n)))
            out.append(tuple(face))
        return out
    blade, sheath, damaged = map(view, ('blade','sheath','blade_damaged'))
    groups['item_blade'] = sheath + blade
    groups['item_bladens'] = blade
    groups['item_damaged'] = damaged
    # Keep original channel indices pinned for world groups, including interleaved entries.
    for k in ('v','vn'):
        while free[k] and free[k][-1] == len(pools[k])-1:
            free[k].pop()
            pools[k].pop()
    lines = [raw.splitlines()[0]]
    for stream, points in pools.items():
        lines.extend(stream+' '+p for p in points[1:])
    for g,tris in groups.items():
        lines.append('g '+g)
        lines.extend('f '+' '.join('%d/%d/%d'%p for p in tri) for tri in tris)
    return '\n'.join(lines)+'\n'

def compare(name,raw,after):
    a,ga = read(raw)
    b,gb = read(after)
    assert a['vt']==b['vt']
    for g in WORLD:
        assert ga[g]==gb[g]
        for tri in ga[g]:
            for i,_,j in tri:
                assert a['v'][i]==b['v'][i] and a['vn'][j]==b['vn'][j]
    assert gb['item_blade'][len(gb['sheath']):] == gb['item_bladens']
    for g in ITEM:
        for tri in gb[g]:
            A,B,C = [vec(b['v'][i]) for i,_,_ in tri]
            x,y,z = (p-q for p,q in zip(B,A))
            X,Y,Z = (p-q for p,q in zip(C,A))
            cross = (y*Z-z*Y,z*X-x*Z,x*Y-y*X)
            assert math.hypot(*cross)>1e-8
            for _,_,i in tri:
                assert sum(p*q for p,q in zip(cross,vec(b['vn'][i]))) >= -1e-7, (name,g,tri)
    for g in ITEM:
        pts = [vec(b['v'][i]) for t in gb[g] for i,_,_ in t]
        ext = [(round(min(axis),2),round(max(axis),2)) for axis in zip(*pts)]
        for tri in gb[g]:
            for i,j,k in tri:
                assert 0<i<len(b['v']) and 0<j<len(b['vt']) and 0<k<len(b['vn'])
                assert abs(math.hypot(*vec(b['vn'][k]))-1)<.00001
        print(name, g,len(gb[g]),ext)
        assert all(-94.<=mn<=mx<=94. for mn,mx in ext[:2])
    print('  exact world faces+positions+UVs+normals:', sum(len(ga[g]) for g in WORLD), 'OK')

if __name__ == '__main__':
    src,dst = map(Path,sys.argv[1:])
    assert dst.resolve() != src.resolve()
    dst.mkdir(parents=True,exist_ok=True)
    for name,sha in EXPECTED.items():
        p = src/(name+'.obj')
        if not p.exists(): p=src/name/p.name
        raw = p.read_text(encoding='utf-8')
        assert hashlib.sha256(raw.encode()).hexdigest()==sha, 'Use unmodified input from commit 13f5d12: '+str(p)
        after = rebuild(name,raw)
        compare(name,raw,after)
        (dst/p.name).write_bytes(after.encode())
