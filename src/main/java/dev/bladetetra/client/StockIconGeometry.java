package dev.bladetetra.client;

import dev.bladetetra.client.LegacyModelPartRenderer.Part;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Recover only the relationships guaranteed by ordinary_v1/rebuild.py, including projected views.
 * Unmarked packs and layouts that fail verification keep the original UV/whole-icon behaviour. */
final class StockIconGeometry {
    private StockIconGeometry() {}

    /** item_blade = transformed sheath + the entire item_bladens, including its transparent carrier. */
    static int sheathBoundary(WavefrontObject model, List<Face> icon) {
        if (!OrdinaryBladeModelView.usesCordLayout(model)) return 0;
        var sword = LegacyModelPartRenderer.faces(model, "item_bladens");
        var sheath = LegacyModelPartRenderer.faces(model, "sheath");
        int n = sheath.size();
        if (n == 0 || sword.isEmpty() || icon.size() != n + sword.size()) return 0;
        for (int i = 0; i < sword.size(); i++) {
            if (!sameFace(sword.get(i), icon.get(n + i))) return 0;
        }
        // The station transform of some sheath profiles reverses winding.
        return matches(sheath, icon, false, false) || matches(sheath, icon, true, false) ? n : 0;
    }

    /** Only the first steel section mirrors blade_damaged. The tip and debris are separate poses. */
    static List<Face> damagedRoot(WavefrontObject model, List<Face> blade) {
        if (!OrdinaryBladeModelView.usesCordLayout(model)) return blade;
        var world = LegacyModelPartRenderer.modularFaces(model, "blade_damaged", Part.BLADE);
        if (world.isEmpty() || world.size() >= blade.size() || !matches(world, blade, false, true)) return blade;
        return blade.subList(0, world.size());
    }

    /** An explicit handle can meet the same flat socket as an automatically cut one. Check
     * the projected centerline rather than its bounds: a hollow fork must stay hollow. */
    static boolean reachesSocket(List<Face> hilt, LegacyMeshFrame.Mount mount) {
        var frame = mount.source();
        var along = frame.longitudinal();
        var width = frame.width();
        float center = width.dot(frame.origin());
        float front = Float.POSITIVE_INFINITY;
        for (Face face : hilt) {
            var a = face.vertices[face.vertices.length - 1];
            for (var b : face.vertices) {
                float ay = width.dot(a.x, a.y, a.z) - center;
                float by = width.dot(b.x, b.y, b.z) - center;
                if (ay != by && ay * by <= 0) {
                    float ax = along.coordinate(a);
                    front = Math.min(front, ax + ay / (ay - by) * (along.coordinate(b) - ax));
                }
                a = b;
            }
        }
        // Only allow a sub-texel bevel at the actual seat. Never bridge a recessed grip.
        return Math.abs(front * mount.scale()) <= .05F;
    }

    /** The oblique steel root needs its own collar against the flat cut on a donor hilt.
     * Require the same topology as the world collar, never the sheath caps sharing this UV island. */
    static List<Face> collar(WavefrontObject model, String state) {
        if (!InventoryBladeModel.isIcon(state) || !OrdinaryBladeModelView.usesCordLayout(model)) return List.of();
        var icon = collarFaces(model, state);
        var world = collarFaces(model, "blade");
        if (world.size() != 16 || world.size() != icon.size()) return List.of();
        return matches(world, icon, false, false) || matches(world, icon, true, false) ? icon : List.of();
    }

    private static List<Face> collarFaces(WavefrontObject model, String state) {
        return LegacyModelPartRenderer.modularFaces(model, state, Part.HILT).stream()
                .filter(face -> InventoryGuardGeometry.inside(face, 80, 58, 96, 82)).toList();
    }

    private static boolean sameFace(Face a, Face b) {
        if (!triangle(a) || !triangle(b) || a.textureCoordinates == null || b.textureCoordinates == null
                || a.textureCoordinates.length != 3 || b.textureCoordinates.length != 3) return false;
        for (int i = 0; i < 3; i++) {
            var p = a.vertices[i];
            var q = b.vertices[i];
            var u = a.textureCoordinates[i];
            var v = b.textureCoordinates[i];
            if (p.x != q.x || p.y != q.y || p.z != q.z || u == null || v == null
                    || u.u != v.u || u.v != v.v) return false;
        }
        return true;
    }

    /** The generator preserves triangle order and vertex sharing, not positions or reprojected UVs.
     * Require a one-to-one corner mapping; a coincident face count alone is not evidence of a part. */
    private static boolean matches(List<Face> world, List<Face> icon, boolean reversed, boolean root) {
        if (icon.size() > LegacySourceMesh.MAX_TRIANGLES) return false;
        var mapping = new HashMap<Point, Point>();
        var occupied = new HashSet<Point>();
        for (int i = 0; i < world.size(); i++) {
            var from = world.get(i);
            var to = icon.get(i);
            if (!triangle(from) || !triangle(to)) return false;
            int before = occupied.size();
            for (int j = 0; j < 3; j++) {
                var a = new Point(from.vertices[j]);
                var b = new Point(to.vertices[reversed ? 2 - j : j]);
                var previous = mapping.putIfAbsent(a, b);
                if (previous == null ? !occupied.add(b) : !previous.equals(b)) return false;
            }
            // Each new root triangle must touch the connected section already measured.
            if (root && i > 0 && occupied.size() == before + 3) return false;
        }
        if (root) {
            for (int i = world.size(); i < icon.size(); i++) {
                var shard = icon.get(i);
                if (!triangle(shard)) return false;
                for (var v : shard.vertices) if (occupied.contains(new Point(v))) return false;
            }
        }
        return true;
    }

    private static boolean triangle(Face face) {
        return RuntimeWavefrontViewFactory.validFace(face) && face.vertices.length == 3;
    }

    private record Point(float x, float y, float z) {
        Point(Vertex v) { this(v.x, v.y, v.z); }
    }
}
