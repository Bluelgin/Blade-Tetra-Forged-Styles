"""Guard the native assembly contract of the complete ordinary visual set."""
from collections import Counter
from itertools import product
from pathlib import Path
import math
import unittest
import zlib

ROOT = Path(__file__).resolve().parents[2]
ASSEMBLIES = ROOT / 'src/main/resources/assets/blade_tetra/model/modular/alpha9'
PARTS = (
    ('katana', 'orthodox', 'wakizashi', 'nodachi'),
    ('basic', 'quickdraw', 'spirit'),
    ('simple', 'light', 'guard'),
    ('stable', 'swift', 'wrapped'),
)
NATIVE = {'blade', 'blade_damaged', 'blade_fragment', 'sheath',
          'item_blade', 'item_damaged', 'effect'}
INVENTORY_NO_SAYA = 'item_bladens'
MARKER = 'bt_ordinary_assembly_v1'
POLISH_MARKER = 'bt_ordinary_polish_v2'


def inspect(path):
    """Read OBJ groups, indices and the positions/UV of visible geometry."""
    groups = {}
    current = None
    sizes = {'v': 0, 'vt': 0, 'vn': 0}
    positions = []
    uv = []
    for line_number, raw in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
        fields = raw.split()
        if not fields or fields[0].startswith('#'):
            continue
        command = fields[0]
        if command in sizes:
            want = 2 if command == 'vt' else 3
            vals = tuple(float(s) for s in fields[1:])
            if len(vals) != want or not all(math.isfinite(v) for v in vals):
                raise ValueError(f'{path.name}:{line_number}: invalid {command}')
            if command == 'vt':
                if any(v < 0 or v > 1 for v in vals):
                    raise ValueError(f'{path.name}:{line_number}: atlas UV outside texture')
                uv.append(vals)
            elif command == 'v':
                positions.append(vals)
            sizes[command] += 1
        elif command in ('o', 'g'):
            if len(fields) != 2 or fields[1] in groups:
                raise ValueError(f'{path.name}:{line_number}: invalid or duplicate group')
            current = fields[1]
            groups[current] = Counter()
        elif command == 'f':
            if current is None or len(fields) != 4:
                raise ValueError(f'{path.name}:{line_number}: ungrouped or non-triangle face')
            parsed = [member.split('/') for member in fields[1:]]
            corner_uv = []
            verts = []
            for corner in parsed:
                if len(corner) not in (2, 3) or not corner[1]:
                    raise ValueError(f'{path.name}:{line_number}: missing UV')
                for kind, index in zip(sizes, corner):
                    if not 1 <= int(index) <= sizes[kind]:
                        raise ValueError(f'{path.name}:{line_number}: invalid {kind} index')
                corner_uv.append(uv[int(corner[1]) - 1])
                verts.append(positions[int(corner[0]) - 1])
            a, b, c = verts
            ax, ay, az = (b[i] - a[i] for i in range(3))
            bx, by, bz = (c[i] - a[i] for i in range(3))
            if (ay*bz - az*by)**2 + (az*bx - ax*bz)**2 + (ax*by - ay*bx)**2 <= 1e-15:
                raise ValueError(f'{path.name}:{line_number}: degenerate triangle')
            groups[current]['faces'] += 1
            if all(52 <= u * 128 < 76 and 58 <= (1 - v) * 128 < 82
                   for u, v in corner_uv):
                groups[current]['guard_uv'] += 1
            if all(1 <= u * 128 < 63 and 35 <= (1 - v) * 128 < 55
                   for u, v in corner_uv):
                groups[current]['saya_uv'] += 1
            in_cord = [1 <= u * 128 < 47 and 87 <= (1 - v) * 128 < 109
                       for u, v in corner_uv]
            if any(in_cord):
                if not all(in_cord):
                    raise ValueError(f'{path.name}:{line_number}: face crosses the separate cord island')
                groups[current]['cord_uv'] += 1
    return groups


class ModularVisualResourcesTest(unittest.TestCase):
    def test_every_socket_combination_preserves_render_groups_and_authored_guard(self):
        self.assertEqual({'_'.join(parts) + '.obj' for parts in product(*PARTS)},
                         {f.name for f in ASSEMBLIES.glob('*.obj')})
        for path in sorted(ASSEMBLIES.glob('*.obj')):
            with self.subTest(model=path.name):
                groups = inspect(path)
                self.assertIn(MARKER, groups, 'render routing requires the authored marker')
                self.assertIn(POLISH_MARKER, groups, 'the authored finish requires the UV revision marker')
                self.assertFalse(groups[MARKER] or groups[POLISH_MARKER], 'these are metadata, not geometry')
                self.assertEqual(NATIVE | {INVENTORY_NO_SAYA, MARKER, POLISH_MARKER}, set(groups))
                for group in set(groups) - {MARKER, POLISH_MARKER}:
                    self.assertGreater(groups[group]['faces'], 0, group)
                for target in ('blade', 'blade_damaged', 'item_blade', 'item_bladens', 'item_damaged'):
                    self.assertGreater(groups[target]['guard_uv'], 0, target)
                    if path.stem.endswith(('_swift', '_wrapped')):
                        self.assertGreater(groups[target]['cord_uv'], 0, target)
                    else:
                        self.assertEqual(0, groups[target]['cord_uv'], target)
                for target in ('blade_fragment', 'sheath', 'effect'):
                    self.assertEqual(0, groups[target]['cord_uv'], target)
                self.assertEqual(0, groups[INVENTORY_NO_SAYA]['saya_uv'])
                self.assertLessEqual(groups['blade']['faces'], 1800, 'world blade triangle budget')
                self.assertLessEqual(groups['sheath']['faces'], 1200, 'world sheath triangle budget')

    def test_ordinary_art_keeps_package_budget(self):
        # Approximate Minecraft JAR deflate per entry; deliberately not raw OBJ bytes.
        zipped = sum(len(zlib.compress(p.read_bytes(), level=6)) for p in ASSEMBLIES.glob('*.obj'))
        self.assertLess(zipped, 17 * 1024 * 1024 // 2, '108 modules must fit the compressed asset budget')


if __name__ == '__main__':
    unittest.main()
