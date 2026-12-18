package dev.bladetetra.client;

import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.ModelFormatException;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable icon UV view; shared hand/world models are never mutated. */
final class InventoryBladeModel {
    private record Key(WavefrontObject source, String group, boolean authoredGuard) {}
    private static final LegacyMeshCache<Key, WavefrontObject> CACHE =
            new LegacyMeshCache<>(128, 160_000, LegacyRenderSources::triangleCount);
    // Only populated if the dynamic atlas cannot be created. Do not evict healthy GUI draws.
    private record NativeKey(WavefrontObject model, String target) {}
    private static final LegacyMeshCache<NativeKey, WavefrontObject> NATIVE_TEXTURE_VIEWS =
            new LegacyMeshCache<>(24, 32_000, LegacyRenderSources::triangleCount);
    private InventoryBladeModel() {}

    static boolean isIcon(String target) {
        return "item_blade".equals(target) || "item_damaged".equals(target)
                || "item_bladens".equals(target);
    }

    /** A normal item draw needs precisely one native group. Composite callers must opt in below. */
    static WavefrontObject forTarget(WavefrontObject source, String target) {
        return project(source, target, false, false);
    }

    static synchronized WavefrontObject project(WavefrontObject source, String target,
                                                 boolean authoredGuard, boolean composite) {
        if (!isIcon(target)) return source;
        var key = new Key(source, composite ? null : target, authoredGuard);
        var projected = CACHE.get(key, InventoryBladeModel::view);
        return projected == null ? source : projected;
    }

    private static WavefrontObject view(Key key) {
        Map<String, List<Face>> groups = new LinkedHashMap<>();
        for (var group : key.source.groupObjects) {
            if (group == null || group.faces == null || group.faces.isEmpty()
                    || key.group != null && !key.group.equals(group.name)) continue;
            groups.computeIfAbsent(group.name, ignored -> new ArrayList<>()).addAll(group.faces);
        }
        if (groups.isEmpty()) return null;
        boolean cordLayout = RaisedCordAtlas.supportsModel(key.source);
        groups.replaceAll((name, faces) -> {
            if (!isIcon(name)) return faces;
            // On a verified composite the sheath may reuse a steel, guard or cord UV island.
            // It must not influence the sword's projection, grip center or guard replacement.
            int boundary = "item_blade".equals(name) ? StockIconGeometry.sheathBoundary(key.source, faces) : 0;
            var sword = remap(faces.subList(boundary, faces.size()), cordLayout, false);
            if (key.authoredGuard) {
                var world = LegacyModelPartRenderer.faces(key.source,
                        name.equals("item_damaged") ? "blade_damaged" : "blade");
                sword = InventoryGuardGeometry.present(sword, world);
            } else {
                sword = InventoryGuardGeometry.correct(sword, cordLayout);
            }
            if (boundary == 0) return sword;
            var composite = remap(faces.subList(0, boundary), cordLayout, true);
            composite.addAll(sword);
            return composite;
        });
        try {
            return RuntimeWavefrontViewFactory.create(groups);
        } catch (ModelFormatException | IllegalArgumentException unavailable) {
            return null;
        }
    }
    /** An old pack's native atlas may not contain the new cord island. */
    static synchronized WavefrontObject withNativeTexture(WavefrontObject view, String target) {
        if (!OrdinaryBladeModelView.usesCordLayout(view) || target == null) return view;
        var fallback = NATIVE_TEXTURE_VIEWS.get(new NativeKey(view, target), key -> {
            var source = LegacyModelPartRenderer.faces(key.model, key.target);
            if (source.stream().noneMatch(InventoryGuardGeometry::isCord)) return null;
            var faces = new ArrayList<Face>(source.size());
            for (var f : source) {
                if (!InventoryGuardGeometry.isCord(f)) { faces.add(f); continue; }
                var copy = new Face();
                copy.vertices = f.vertices;
                copy.vertexNormals = f.vertexNormals;
                copy.faceNormal = f.faceNormal;
                copy.textureCoordinates = new TextureCoordinate[f.textureCoordinates.length];
                for (int i = 0; i < copy.textureCoordinates.length; i++) {
                    var uv = f.textureCoordinates[i];
                    copy.textureCoordinates[i] = new TextureCoordinate(uv.u, uv.v - RaisedCordAtlas.V_OFFSET / 128);
                }
                faces.add(copy);
            }
            try {
                return RuntimeWavefrontViewFactory.create(key.target, faces);
            } catch (ModelFormatException | IllegalArgumentException unsupported) {
                return null;
            }
        });
        return fallback == null ? view : fallback;
    }
    static synchronized void clear() {
        CACHE.clear();
        NATIVE_TEXTURE_VIEWS.clear();
    }

    private enum Region {
        BLADE(1, 1, 63, 31), SAYA(1, 35, 63, 55), TSUKA(1, 59, 47, 81);
        final float x0, y0, x1, y1;
        Region(float x0, float y0, float x1, float y1) {
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        }
        static Region of(Face face, boolean cordLayout) {
            if (cordLayout && InventoryGuardGeometry.isCord(face)) return TSUKA;
            if (face.textureCoordinates == null || face.textureCoordinates.length == 0) return null;
            for (Region r : values()) {
                boolean inside = true;
                for (TextureCoordinate uv : face.textureCoordinates) {
                    if (uv == null || uv.u * 128 < r.x0 || uv.u * 128 >= r.x1
                            || uv.v * 128 < r.y0 || uv.v * 128 >= r.y1) {
                        inside = false; break;
                    }
                }
                if (inside) return r;
            }
            return null;
        }
    }

    static List<Face> remap(List<Face> faces) {
        return remap(faces, false, false);
    }

    private static List<Face> remap(List<Face> faces, boolean cordLayout, boolean sheathOnly) {
        Map<Region, Projection> projections = new LinkedHashMap<>();
        for (Region r : Region.values()) {
            if (sheathOnly && r != Region.SAYA) continue;
            List<Face> selected = faces.stream().filter(f -> Region.of(f, cordLayout) == r).toList();
            if (!selected.isEmpty()) projections.put(r, new Projection(selected, cordLayout && r == Region.TSUKA));
        }
        List<Face> result = new ArrayList<>(faces.size());
        for (Face source : faces) {
            Region r = Region.of(source, cordLayout);
            Projection p = projections.get(r);
            if (p == null) { result.add(source); continue; }
            float vOffset = cordLayout && r == Region.TSUKA && InventoryGuardGeometry.isCord(source)
                    ? RaisedCordAtlas.V_OFFSET : 0;
            Face copy = new Face();
            copy.vertices = source.vertices;
            copy.vertexNormals = source.vertexNormals;
            copy.faceNormal = source.faceNormal;
            copy.textureCoordinates = new TextureCoordinate[source.vertices.length];
            for (int i = 0; i < source.vertices.length; i++) {
                Vertex v = source.vertices[i];
                copy.textureCoordinates[i] = new TextureCoordinate(
                        (r.x0 + .5F + p.along(v) * (r.x1 - r.x0 - 1)) / 128,
                        (vOffset + r.y0 + .5F + p.across(v) * (r.y1 - r.y0 - 1)) / 128);
            }
            result.add(copy);
        }
        return result;
    }

    /** Fit length and perpendicular width, rather than the rotated XY bounds. */
    private static final class Projection {
        double ax, ay, bx, by, minA, maxA, minB, maxB;
        Projection(List<Face> faces, boolean cordLayout) {
            Map<String, Sample> samples = new LinkedHashMap<>();
            for (Face f : faces) {
                float dv = cordLayout && InventoryGuardGeometry.isCord(f) ? RaisedCordAtlas.V_OFFSET / 128 : 0;
                for (int i = 0; i < f.vertices.length; i++) {
                    Vertex v = f.vertices[i];
                    var uv = f.textureCoordinates[i];
                    samples.putIfAbsent(v.x + ":" + v.y + ":" + v.z, new Sample(v, uv.u, uv.v - dv));
                }
            }
            double mx = 0, my = 0;
            for (Sample s : samples.values()) { mx += s.v.x; my += s.v.y; }
            mx /= samples.size(); my /= samples.size();
            double xx = 0, yy = 0, xy = 0;
            for (Sample s : samples.values()) {
                double x = s.v.x - mx, y = s.v.y - my;
                xx += x * x; yy += y * y; xy += x * y;
            }
            double angle = .5 * Math.atan2(2 * xy, xx - yy);
            ax = Math.cos(angle); ay = Math.sin(angle); bx = -ay; by = ax;
            double signA = 0, signB = 0;
            for (Sample s : samples.values()) {
                signA += ((s.v.x - mx) * ax + (s.v.y - my) * ay) * s.u;
                signB += ((s.v.x - mx) * bx + (s.v.y - my) * by) * s.textureV;
            }
            if (signA < 0) { ax = -ax; ay = -ay; }
            if (signB < 0) { bx = -bx; by = -by; }
            minA = minB = Double.POSITIVE_INFINITY;
            maxA = maxB = Double.NEGATIVE_INFINITY;
            for (Sample s : samples.values()) {
                double a = s.v.x * ax + s.v.y * ay, b = s.v.x * bx + s.v.y * by;
                minA = Math.min(minA, a); maxA = Math.max(maxA, a);
                minB = Math.min(minB, b); maxB = Math.max(maxB, b);
            }
        }
        float along(Vertex v) { return unit(v.x * ax + v.y * ay, minA, maxA); }
        float across(Vertex v) { return unit(v.x * bx + v.y * by, minB, maxB); }
        static float unit(double value, double min, double max) {
            return max - min < 1e-6 ? .5F : (float) Math.max(0, Math.min(1, (value - min) / (max - min)));
        }
        private record Sample(Vertex v, float u, float textureV) {}
    }
}
