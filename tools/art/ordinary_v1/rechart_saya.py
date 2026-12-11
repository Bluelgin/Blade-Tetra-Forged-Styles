#!/usr/bin/env python3
"""Author UVs for the 12 existing ordinary saya masters; never alter a position, normal or socket.

Run only after changing a master of this loft family. The ordinary build reads the resulting
OBJs, not this tool, so hand-authored replacement masters keep their own UVs. Coordinates
below are the original 128-pixel, top-left atlas layout used by the material compositor.
"""
from collections import Counter, defaultdict
from pathlib import Path
import argparse
import numpy as np

from meshio_game import split_obj

# Both broad lacquered cheeks read the entire illustration, not a global XY projection
# that would make one end of the scabbard read the top and the other read the bottom.
# Y increases toward the illustration's bottom as on the original weapon.
CHEEK = (35.55, 36.55, 38.15, 51.85, 53.45, 54.45)


def longitudinal_components(p):
    """Separate outer shell and blind bore by welded positions, ignoring the planar end faces."""
    selected = np.flatnonzero(np.ptp(p[:, :, 0], axis=1) > .0001)
    parent = {}

    def find(k):
        while k != parent[k]:
            parent[k] = parent[parent[k]]
            k = parent[k]
        return k

    def key(vertex):
        return tuple(vertex)

    for i in selected:
        a, b, c = map(key, p[i])
        for k in (a, b, c):
            parent.setdefault(k, k)
        r = find(a)
        parent[find(b)] = r
        parent[find(c)] = r
    groups = defaultdict(list)
    for i in selected:
        groups[find(key(p[i, 0]))].append(i)
    if len(groups) != 2:
        raise ValueError('Expected two fitted longitudinal surfaces (shell and bore).')
    return sorted(groups.values(), key=len, reverse=True)


def signed_width(face, lo, hi):
    """The bridge has two sides; its roof/underside gets a distinct transverse coordinate."""
    return np.where(face[:, 2] > 0, hi, lo)


def author_chart(mesh):
    p = mesh.p
    result = mesh.u.copy()
    shell, bore = longitudinal_components(p)
    label = np.full(len(p), 'end-cap', dtype=object)
    # Each side of an original ordinary loft has six levels. The spirit bridge adds a
    # seventh/eighth above it. Rank Y locally per X station and per side (not by index):
    # the saber curve and guard/bore dimensions can vary between all four blade lengths.
    station = defaultdict(set)
    for face in p[shell]:
        for x, y, z in face:
            station[(x, np.sign(z))].add(y)
    heights = {k: sorted(vals) for k, vals in station.items()}
    if any(len(v) not in (6, 7, 8) for v in heights.values()):
        raise ValueError('Changed saya cross-section: author new UV seams explicitly.')
    for fi in shell:
        face = p[fi]
        levels = [heights[(x, np.sign(z))] for x, y, z in face]
        idx = np.array([v.index(y) for v, (_, y, _) in zip(levels, face)])
        cross = np.ptp(np.sign(face[:, 2])) > 0
        if cross:
            up = np.cross(face[1] - face[0], face[2] - face[0])[1] > 0
            is_bridge = max(idx) > 5
            # Both main side panels retain their own borders. A real strip across the
            # intervening roof, floor and bridge return replaces the old one-texel line.
            if is_bridge:
                a, b, tag = ((51.8, 54.15, 'bridge-roof') if up
                             else (36.3, 38.2, 'bridge-under'))
            else:
                a, b, tag = ((52.15, 54.45, 'shell-top') if up
                             else (35.55, 37.4, 'shell-bottom'))
            new_v = signed_width(face, a, b)
        elif max(idx) > 5:
            # Keep the height of the hanging bridge: where it narrows and meets the
            # shell, using the same two edge UVs would pinch the last triangle flat.
            new_v = 47.8 + .87 * np.array([y - h[5] for h, (_, y, _) in zip(levels, face)])
            tag = 'bridge-wall'
        else:
            new_v = np.take(CHEEK, idx)
            tag = 'cheek'
        result[fi, :, 1] = new_v
        label[fi] = tag
    for fi in bore:
        face = p[fi]
        if np.ptp(np.sign(face[:, 2])) > 0:
            # Even inside the open throat the upper/lower liner had a collapsed UV.
            # Leave its already valid side chart and the metal cap/furniture untouched.
            result[fi, :, 1] = signed_width(face, 35.65, 37.10)
        label[fi] = 'bore'
    if not np.array_equal(result[:, :, 0], mesh.u[:, :, 0]):
        raise AssertionError('Longitudinal UV moved: would shift the two metal bands.')
    return result, label


def bake(src, out):
    mesh = split_obj(src)['sheath']
    uv, labels = author_chart(mesh)
    # Rebuild the texture table only. Original high-precision v/vn records, face
    # order and the position & normal references of every face are retained verbatim.
    atlas = np.round(uv * [1/128, -1/128] + [0, 1], 7)
    delta = atlas[:, 1:] - atlas[:, :1]
    det = abs(delta[:, 0, 0]*delta[:, 1, 1] - delta[:, 1, 0]*delta[:, 0, 1])
    if np.any(det <= 1e-12):
        raise ValueError((src, 'degenerate UV after authoring', Counter(labels[det <= 1e-12])))
    index = {}
    ids = [[index.setdefault(tuple(corner), len(index) + 1) for corner in face] for face in atlas]
    lines = []
    start = None
    i = 0
    for line in src.read_text().splitlines():
        if line.startswith('vt '):
            if start is None:
                start = len(lines)
            continue
        if line.startswith('f '):
            fields = [x.split('/') for x in line[2:].split()]
            for corner, new in zip(fields, ids[i], strict=True):
                corner[1] = str(new)
            line = 'f ' + ' '.join('/'.join(f) for f in fields)
            i += 1
        lines.append(line)
    if start is None or i != len(ids):
        raise ValueError((src, 'unexpected master format'))
    lines[start:start] = ['vt %.7f %.7f' % k for k in index]
    out.write_text('\n'.join(lines)+'\n')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--masters', type=Path, default=Path(__file__).resolve().parent/'saya')
    cli.add_argument('--out', type=Path, required=True)
    args = cli.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    for src in sorted(args.masters.glob('*.obj')):
        bake(src, args.out/src.name)
