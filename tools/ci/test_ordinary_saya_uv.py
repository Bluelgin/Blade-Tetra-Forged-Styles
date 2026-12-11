"""Gate the ordinary saya visual contract without image or numeric dependencies in CI."""
import math
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
MASTERS = ROOT / 'tools/art/ordinary_v1/saya'
OUTPUT = ROOT / 'src/main/resources/assets/blade_tetra/model/modular/alpha9'


def obj(path, needed):
    pts, tex, groups = [], [], {}
    current = None
    for line in path.read_text(encoding='utf-8').splitlines():
        if line.startswith('v '):
            pts.append(tuple(map(float, line[2:].split())))
        elif line.startswith('vt '):
            tex.append(tuple(map(float, line[3:].split()[:2])))
        elif line.startswith(('o ', 'g ')):
            name = line[2:].strip()
            current = groups.setdefault(name, []) if name in needed else None
        elif line.startswith('f ') and current is not None:
            corners = [k.split('/') for k in line[2:].split()]
            current.append((tuple(pts[int(k[0])-1] for k in corners),
                            tuple(tex[int(k[1])-1] for k in corners)))
    return groups


def chart(uv):
    return tuple((128*u, 128*(1-v)) for u, v in uv)


def cross(a, b, c):
    return (b[0]-a[0])*(c[1]-a[1]) - (b[1]-a[1])*(c[0]-a[0])


def world_side_set(faces, side):
    """Texel centers a viewer beside one cheek can read (normal Z > .72, not the bore)."""
    covered = set()
    for p, tex in faces:
        a, b, c = p
        A = tuple(b[i]-a[i] for i in range(3))
        B = tuple(c[i]-a[i] for i in range(3))
        n = (A[1]*B[2] - A[2]*B[1], A[2]*B[0] - A[0]*B[2], A[0]*B[1] - A[1]*B[0])
        if n[2]*side <= .72*math.sqrt(sum(v*v for v in n)) or sum(v[2]*side for v in p) <= 0:
            continue
        tri = chart(tex)
        min_u, max_u = min(v[0] for v in tri), max(v[0] for v in tri)
        min_v, max_v = min(v[1] for v in tri), max(v[1] for v in tri)
        # The texture compositor reserves x=[1,63), y=[35,55) for the whole illustration.
        # Sample the current 256px texture at texel centers, in logical 128-atlas units.
        u0, u1 = max(2, int(2*min_u)), min(126, math.ceil(2*max_u))
        v0, v1 = max(70, int(2*min_v)), min(110, math.ceil(2*max_v))
        for u in range(u0, u1):
            for v in range(v0, v1):
                point = ((u+.5)/2, (v+.5)/2)
                edges = [cross(tri[i], tri[(i+1)%3], point) for i in range(3)]
                if min(edges) >= 0 or max(edges) <= 0:
                    covered.add(point)
    return covered


def same_chart(actual, expected):
    # Masters carry 7 decimals, final OBJ packs UVs to 5. Reflection of the
    # matching inventory transform legitimately reverses each triangle.
    def near(t, other):
        return all(abs(a-b) < .0000051 for uv, xy in zip(t, other) for a, b in zip(uv, xy))
    return len(actual) == len(expected) and all(
        near(a, b) or near(a, b[::-1]) for a, b in zip(actual, expected))


class OrdinarySayaUvTest(unittest.TestCase):
    def test_both_outer_cheeks_show_the_authored_pattern_and_player_banner(self):
        masters = sorted(MASTERS.glob('*.obj'))
        self.assertEqual(12, len(masters))
        for path in masters:
            with self.subTest(master=path.name):
                faces = obj(path, {'sheath'})['sheath']
                # Includes both lips, bore, roof, bridge walls & the inner edge of the window.
                self.assertGreater(min(abs(cross(*chart(uv))) for p, uv in faces), .05)
                for direction in (+1, -1):
                    cover = world_side_set(faces, direction)
                    self.assertGreater(len(cover), 4*62*20*.78, (path.stem, direction))
                    # Prevent a trick where only the two long metal bands are legible.
                    for x0, x1 in ((8, 20), (25, 36), (40, 51)):
                        self.assertGreater(sum(x0 <= u < x1 and 37 <= v <= 52 for u, v in cover),
                                           4*(x1-x0)*12, (path.stem, direction, x0))

    def test_final_108_world_glint_and_inventory_sheaths_keep_their_master_uv(self):
        sources = {p.stem: [uv for _, uv in obj(p, {'sheath'})['sheath']] for p in MASTERS.glob('*.obj')}
        outputs = sorted(OUTPUT.glob('*.obj'))
        self.assertEqual(108, len(outputs))
        for path in outputs:
            with self.subTest(model=path.name):
                expected = sources['_'.join(path.stem.split('_')[:2])]
                groups = obj(path, {'sheath', 'effect', 'item_blade'})
                for group in ('sheath', 'effect', 'item_blade'):
                    drawn = groups[group][:len(expected)] if group == 'item_blade' else groups[group]
                    self.assertEqual(len(expected), len(drawn))
                    self.assertTrue(same_chart([uv for _, uv in drawn], expected), (path.stem, group))
                    self.assertGreater(min(abs(cross(*chart(uv))) for p, uv in drawn), .05)


if __name__ == '__main__':
    unittest.main()
