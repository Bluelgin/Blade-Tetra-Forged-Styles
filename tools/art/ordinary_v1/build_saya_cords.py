#!/usr/bin/env python3
"""Bake the ordinary saya's sageo into native model-space indexed meshes.

Usage: python tools/art/ordinary_v1/build_saya_cords.py [--check] [--check-native]
Only the 12 ordinary master sheaths are read. No material colors, Java render
states, inventory coordinates, duplicate blade geometry, or demo assets are baked.
"""
from __future__ import annotations

import argparse
import math
from collections import Counter
from dataclasses import dataclass, field
from functools import lru_cache
from pathlib import Path

import numpy as np
from meshio_game import split_obj

HERE = Path(__file__).resolve().parent
DEST = HERE.parents[2] / "src/main/resources/assets/blade_tetra/saya_cords"
FORMS = ("katana", "nodachi", "orthodox", "wakizashi")
STYLES = ("basic", "quickdraw", "spirit")
TAU = math.tau
# Each control is (distance towards the kojiri, height, front-face depth);
# these are artist-authored folds, not a periodic noise function.
SHORT_LOOP = [(-4.3,.2,5.6),(-1.5,1.8,7.7),(4.3,3.5,7.4),(9.3,4.1,6.9),
              (17.7,3.2,6.7),(20,1.2,6.7),(19,-.5,6.7),(14.2,-1.2,6.65),
              (7.2,-.65,7.05),(3.3,.25,8),(.25,-.5,7)]
LONG_LOOP = [(-4.3,.2,5.6),(-2.25,1.7,7.25),(1.8,1.4,7.8),(6.8,-.15,7.5),
             (12.2,-3.25,7.2),(20.5,-8.6,7.05),(26.4,-13.55,7.2),
             (26.2,-16.15,7.45),(23.5,-18.05,7.6),(19.8,-18.2,7.9),
             (15,-15.2,8.1),(10.2,-9.8,8.25),(6.5,-4.15,8.05),(1.15,-.8,7.25)]
SHORT_ENDS = [[(3.65,-.6,6.1),(2.5,-1.3,7.4),(.4,-3.6,9.1),(2.7,-5.4,9.2),
               (8.3,-6.4,7.9),(15,-6.1,7),(21.3,-5.6,6.4),(26.8,-6,6.1)],
              [(-.25,0,7.15),(-1.85,-2,8.4),(-.85,-4.7,8.1),(2,-6.6,7.4),
               (4.6,-8.7,6.6),(8,-9.3,6.1)]]
LONG_ENDS = [[(3.65,-.6,6.1),(2.3,-1.75,7.7),(.45,-3.8,9),(3.55,-5.7,9.25),
              (9.65,-6.2,9.75),(15.1,-5.68,9.4),(21.7,-5,8),(26.7,-5.6,7),
              (31.3,-7.55,6.45)],
             [(-.25,0,7.15),(-1.85,-2,8.4),(-1.5,-5.4,8.25),(.2,-8.3,7.6),
              (3.55,-11.75,7.15),(5.55,-14.6,7.1),(7.25,-15.65,6.9)]]
HITCH = [(4.25,.15,5.53),(3.7,-.75,6.9),(1.95,-2.1,8.8),(-.35,-1.25,9.85),
         (-2.2,.9,9.75),(-2.13,3.08,8.88),(-.2,4,8.15),(2.1,3.25,8.75),
         (3.42,1.15,9.95),(4.62,-.4,9.65),(5.6,-1,8.5),(5.82,-.66,7.15)]


def unit(v):
    n = np.linalg.norm(v)
    if n < 1e-9:
        raise ValueError("degenerate braid frame")
    return np.asarray(v) / n


def cross2(a, b):
    return a[0] * b[1] - a[1] * b[0]


def hull(pts):
    def half(points):
        out = []
        for p in points:
            while len(out) > 1 and cross2(out[-1]-out[-2], p-out[-1]) <= 1e-5:
                out.pop()
            out.append(p)
        return out[:-1]
    v = np.asarray(sorted(set(map(tuple, np.round(pts, 6)))))
    return np.asarray(half(v) + half(v[::-1]))


class Sheath:
    def __init__(self, name):
        self.tris = split_obj(HERE / "saya" / (name + ".obj"))["sheath"].p
        self.mouth = self.tris[..., 0].max()
        self.length = self.mouth - self.tris[..., 0].min()

    def x(self, frac):
        return self.mouth - frac * self.length

    @lru_cache(maxsize=192)
    def section(self, x):
        # True triangle/plane intersections include end fittings and chamfers.
        # Interpolating corresponding OBJ indices fails for spirit's relief.
        pieces = []
        for i in range(3):
            a, b = self.tris[:, i], self.tris[:, (i+1)%3]
            hits = (a[:, 0] < x) != (b[:, 0] < x)
            a, b = a[hits], b[hits]
            pieces.append(a[:, 1:] + (b-a)[:, 1:] * ((x-a[:, 0])/(b-a)[:, 0])[:, None])
        return hull(np.vstack(pieces))

    def ray(self, x, angle):
        p = self.section(x)
        center = (p.min(0) + p.max(0)) * .5
        direction = np.array([math.sin(angle), math.cos(angle)])
        hits = []
        for a, b in zip(p, np.roll(p, -1, axis=0)):
            e = b - a
            denom = cross2(direction, e)
            if abs(denom) < 1e-9:
                continue
            distance = cross2(a-center, e) / denom
            frac = cross2(a-center, direction) / denom
            if distance > 0 and -1e-6 <= frac <= 1+1e-6:
                hits.append((distance, unit([e[1], -e[0]])))
        if not hits:
            raise ValueError(f"open radial section at x={x}")
        distance, normal = min(hits, key=lambda h: h[0])
        return center + distance*direction, direction, normal

    def angles(self, x):
        # Include silhouette corners of the actual sheath, not just points on a
        # circle: chords across an octagonal corner would bury the band there.
        p = self.section(x)
        center = (p.min(0) + p.max(0)) * .5
        angles = [0., math.pi*.5, math.pi, 1.5*math.pi]
        for i, point in enumerate(p):
            before = unit(point - p[i-1])
            after = unit(p[(i+1) % len(p)] - point)
            if before @ after < .993:
                angles.append(math.atan2(*(point-center)) % TAU)
        out = []
        for angle in sorted(angles):
            if not out or angle-out[-1] > .033:
                out.append(angle)
        if len(out) > 1 and TAU + out[0] - out[-1] < .033:
            out.pop()
        return out

    def local_side(self, x):
        p = self.section(x)
        low, high = p.min(0), p.max(0)
        return low[0]*.525 + high[0]*.475, high[1]


@dataclass
class CordMesh:
    pivot: tuple
    vertices: list = field(default_factory=list)
    faces: list = field(default_factory=list)
    loose_rings: list = field(default_factory=list)

    def ribbon(self, points, normals, width, thickness, lane=0, closed=False, pressed=False):
        p = np.asarray(points)
        ds = np.r_[0., np.linalg.norm(np.diff(p, axis=0), axis=1).cumsum()]
        # A pressed band has an outward ridge and a flat underside on the saya;
        # a loose cord has a peaked underside as well for rear/low camera angles.
        rim = [(-1., -.48), (0., 1.), (1., -.48)] if pressed else [(-1.,0.),(0.,1.),(1.,0.),(0.,-.85)]
        nside = len(rim)
        rings = []
        begin = len(self.vertices)
        for i, c in enumerate(p):
            prev = p[(i-1)%len(p)] if closed or i else c
            next_ = p[(i+1)%len(p)] if closed or i < len(p)-1 else c
            t = unit(next_ - prev)
            ref = np.array([0.,0.,1.]) if normals is None else np.asarray(normals[i])
            a = unit(np.cross(ref, t))
            n = unit(np.cross(t, a))
            f = ds[i] / ds[-1]
            if lane in (2,3):
                weight = np.clip((f-.12)/.88, 0, 1)
                weight = weight * weight * (3.-2.*weight)
            elif lane == 1:
                weight = math.sin(math.pi*f)**2
            else:
                weight = 0
            # Reflection of the braid is a sparse zigzag, not luminous solid bands.
            taper = 1.-.23*max(0., min(1., (f-.82)/.18)) if lane in (2,3) else 1.
            roll = (.14*math.sin(4.2*f+.25*lane)) if lane else 0.
            a, n = a*math.cos(roll)+n*math.sin(roll), n*math.cos(roll)-a*math.sin(roll)
            ring = []
            for j, (s, z) in enumerate(rim):
                length_shift = (.22 if not pressed and j == 1 and 0 < i < len(p)-1 else 0.)
                v = c + s*width*taper*a + z*thickness*taper*n + t*length_shift
                ring.append(len(self.vertices))
                self.vertices.append((*v, float(weight), lane))
            rings.append(ring)
        for i in range(len(p) if closed else len(p)-1):
            a, b = rings[i], rings[(i+1)%len(p)]
            for j in range(nside):
                k = (j+1) % nside
                if j <= 1:
                    tone = 2 if (i + 2*j + lane) % 5 in (0,1) else 1
                else:
                    tone = 0
                self.faces.extend([(a[j], b[j], b[k], tone), (a[j], b[k], a[k], tone)])
        if not closed:
            for ring in (rings[0], rings[-1][::-1]):
                self.faces.extend((ring[0], ring[j], ring[j+1], 0) for j in range(1, nside-1))
        if lane:
            self.loose_rings.append((lane, rings, begin))

    def encode(self):
        def f(x):
            s = f"{x:.3f}".rstrip("0").rstrip(".")
            return "0" if s in ("-0", "") else s
        lines = ["SAYACORD1", "p " + " ".join(map(f, self.pivot))]
        lines += ["v " + " ".join(map(f, v[:4])) + " " + str(v[4]) for v in self.vertices]
        lines += ["f " + " ".join(map(str, face)) for face in self.faces]
        return ("\n".join(lines) + "\n").encode("utf-8")


def wrapped(m, sheath, tip):
    # The crossed pair is one continuous double winding. The turnaround is on
    # the back; only one band rises over the front crossing. No coincident caps.
    start = math.pi if tip else 0.
    x0 = .861 if tip else .145
    dx = .0367 if tip else .033
    knots = sorted({round((a-start)%TAU / TAU, 7) for a in sheath.angles(sheath.x(x0 + dx*.5))} | {0.})
    ts = [turn+t for turn in range(2) for t in knots]
    if not tip:
        ts.append(2.)
    path, normals = [], []
    for t in ts:
        theta = start+t*TAU
        frac = (x0 + dx*min(t,2-t)) if tip else (x0+dx*t*.5+.0044*math.sin(theta))
        x = sheath.x(frac)
        yz, d, n = sheath.ray(x, theta)
        margin = (.49 + (.88*(abs(math.sin(math.pi*t))**8) if t >= 1 else 0.)) if tip else .62
        yz += d * margin/max(.52,n@d)
        path.append((x,*yz))
        normals.append((0.,*n))
    scale = min(1.06,max(.80,(sheath.length/261.73)**.35))
    m.ribbon(path, normals, (1.65 if tip else 1.52)*scale, .52 if tip else .62,
             closed=tip, pressed=True)


def assemble(form, style):
    sheath = Sheath(f"{form}_{style}")
    anchor = sheath.x(.16165)
    ay, az = sheath.local_side(anchor)
    # Width follows the loom and stays readable on wakizashi, rather than
    # scaling all dimensions with weapon length and thinning the short model.
    loom = min(1.09,max(.84,(sheath.length/261.73)**.36))
    toward = loom * {"basic":1., "quickdraw":.77, "spirit":1.06}[style]
    drop = loom * {"basic":1., "quickdraw":.70, "spirit":1.02}[style]
    m = CordMesh((anchor-1.4*loom, ay-.25*loom, az+2.1*loom))
    wrapped(m, sheath, False)
    wrapped(m, sheath, True)
    def side(controls, lane, width, depth):
        points = []
        for s,h,z in controls:
            x = anchor-s*toward
            yside, zside = sheath.local_side(x)
            # Absolute side depth follows the authored saya, not its bounding
            # box at the mouth; this keeps the folded ends outside the relief.
            points.append((x, ay+.38*(yside-ay)+h*drop, zside+(z-5.15)*loom))
        m.ribbon(points, None, width*loom, depth*loom, lane)
    spirit = style == "spirit"
    side(LONG_LOOP if spirit else SHORT_LOOP, 1, 1.30, .65)
    ends = LONG_ENDS if spirit else SHORT_ENDS
    side(ends[0], 2, 1.31, .66)
    side(ends[1], 3, 1.21, .62)
    side(HITCH, 0, 1.43, .70)
    return sheath, m


def validate(s, m):
    # Validate the *serialized*, renderer-facing numbers after quantization.
    rows = m.encode().decode("ascii").splitlines()
    vv = np.asarray([list(map(float, line.split()[1:])) for line in rows if line.startswith("v ")])
    ff = np.asarray([list(map(int, line.split()[1:])) for line in rows if line.startswith("f ")])
    if not (np.isfinite(vv).all() and np.isfinite(m.pivot).all() and len(vv) < 410 and len(ff) <= 760):
        raise ValueError("non-finite or oversized mesh")
    if set(vv[:,4]) != {0,1,2,3} or set(ff[:,3]) != {0,1,2}:
        raise ValueError("missing lanes or tones")
    if not ((vv[:,3] >= 0).all() and (vv[:,3] <= 1).all() and (vv[vv[:,4]==0,3] == 0).all()):
        raise ValueError("invalid fixed/moving weights")
    tri = ff[:,:3]
    if tri.min() != 0 or tri.max()+1 != len(vv) or len(np.unique(tri)) != len(vv):
        raise ValueError("invalid or unreferenced indices")
    if np.ptp(vv[tri,4],axis=1).any():
        raise ValueError("triangle crosses motion lanes")
    q = vv[tri,:3]
    if np.min(np.linalg.norm(np.cross(q[:,1]-q[:,0],q[:,2]-q[:,0]),axis=1)) < .001:
        raise ValueError("degenerate primitive")
    edges = Counter((int(a),int(b)) for face in tri for a,b in zip(face,np.roll(face,-1)))
    if any(a==b or n!=1 or edges[b,a]!=1 for (a,b),n in edges.items()):
        raise ValueError("braid is open, nonmanifold or inconsistently wound")
    for lane, rings, _ in m.loose_rings:
        w = vv[np.array(rings),3]
        if np.ptp(w,axis=1).any() or w[0].any() or w.max()<.95:
            raise ValueError("broken weight envelope")
        if lane == 1 and w[-1].any():
            raise ValueError("folded bight is detached at its return")
        if lane > 1 and (not np.all(w[-1] == 1) or np.any(np.diff(w[:,0])<0)):
            raise ValueError("loose end is detached or hard-pinned")
    aft = (s.mouth-vv[:,0])/s.length>.70
    if not aft.any() or vv[aft,3:].any() or vv[~aft,0].min()<s.x(.40):
        raise ValueError("tail binding can move or knot mounted outside ordinary saya")
    if not (s.x(.20) < m.pivot[0] < s.x(.14) and vv[aft,2].min()<0<vv[aft,2].max()):
        raise ValueError("fold/tail geometry disconnected from the source model")


def check_native(s, form, style):
    """Fail if any guard/grip combination moves or replaces this world-space shell."""
    base = DEST.parent / "model/modular/alpha9"
    for guard in ("simple", "guard", "light"):
        for grip in ("wrapped", "stable", "swift"):
            path = base / f"{form}_{style}_{guard}_{grip}.obj"
            live = split_obj(path)["sheath"].p
            if s.tris.shape != live.shape or not np.allclose(s.tris,live,rtol=0,atol=.000501):
                raise ValueError(f"cord mount doesn't match native sheath: {path.name}")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--out", type=Path, default=DEST)
    p.add_argument("--check", action="store_true", help="Verify all checked-in assets without writing.")
    p.add_argument("--check-native", action="store_true", help="Check mount registration against every shipped guard/grip combination.")
    args = p.parse_args()
    if not args.check:
        args.out.mkdir(parents=True, exist_ok=True)
    sizes = []
    for form in FORMS:
        spans = {}
        for style in STYLES:
            s, m = assemble(form, style)
            validate(s, m)
            if args.check_native:
                check_native(s, form, style)
            data = m.encode()
            dest = args.out / f"{form}_{style}.cord"
            if args.check:
                if not dest.is_file() or dest.read_bytes()!=data:
                    raise SystemExit(f"stale or missing mesh: {dest.name}")
            else:
                dest.write_bytes(data)
            loose = np.asarray([v[:3] for v in m.vertices if v[4]])
            spans[style] = np.ptp(loose[:,0]), np.ptp(loose[:,1])
            sizes.append(len(data))
            print(f"{form:9} {style:10} {len(m.vertices):3} verts {len(m.faces):3} tris {len(data):5} bytes")
        if not all(spans['quickdraw'][i]<spans['basic'][i]<spans['spirit'][i] for i in (0,1)):
            raise SystemExit(f"{form}: quick, ordinary and spirit ties must differ in length and drop")
    expected = {f"{form}_{style}.cord" for form in FORMS for style in STYLES}
    if {p.name for p in args.out.glob("*.cord")} != expected:
        raise SystemExit("unexpected ordinary cord resource")
    print(f"{len(sizes)} verified meshes, {sum(sizes)} raw bytes")


if __name__ == "__main__":
    main()
