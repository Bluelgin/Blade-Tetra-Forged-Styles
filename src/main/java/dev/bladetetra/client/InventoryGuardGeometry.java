package dev.bladetetra.client;

import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Corrects the oversized axial extrusion in the icon guard, not the world guard. */
final class InventoryGuardGeometry {
    private InventoryGuardGeometry() {}

    static boolean isGuard(Face face) { return inside(face, 52, 58, 76, 82); }

    static boolean isCord(Face face) {
        if (face.textureCoordinates == null || face.textureCoordinates.length == 0) return false;
        for (var uv : face.textureCoordinates) {
            if (uv == null || !RaisedCordAtlas.contains(uv.u * 128, uv.v * 128)) return false;
        }
        return true;
    }

    static boolean isGrip(Face face, boolean cordLayout) {
        return inside(face, 1, 59, 47, 81) || cordLayout && isCord(face);
    }

    static boolean inside(Face face, float x0, float y0, float x1, float y1) {
        if (face.textureCoordinates == null || face.textureCoordinates.length == 0) return false;
        for (var uv : face.textureCoordinates) {
            if (uv == null || uv.u * 128 < x0 || uv.u * 128 >= x1
                    || uv.v * 128 < y0 || uv.v * 128 >= y1) return false;
        }
        return true;
    }

    static List<Face> correct(List<Face> faces) {
        return correct(faces, false);
    }

    static List<Face> correct(List<Face> faces, boolean cordLayout) {
        List<Vertex> guard = unique(faces.stream().filter(InventoryGuardGeometry::isGuard).toList());
        List<Vertex> handle = unique(faces.stream().filter(f -> isGrip(f, cordLayout)).toList());
        if (guard.isEmpty() || handle.isEmpty()) return faces;
        Vertex center = center(guard), grip = center(handle);
        double nx = grip.x - center.x, ny = grip.y - center.y, nz = grip.z - center.z;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1e-6) return faces;
        nx /= length; ny /= length; nz /= length;
        double thickness = 0, radius = 0;
        for (Vertex v : guard) {
            double x = v.x - center.x, y = v.y - center.y, z = v.z - center.z;
            double axial = x * nx + y * ny + z * nz;
            thickness = Math.max(thickness, Math.abs(axial));
            radius = Math.max(radius, Math.sqrt(Math.max(0, x*x + y*y + z*z - axial*axial)));
        }
        // Icon extraction inherited a ~12-unit half-thickness; the world guard
        // has ~1 unit. Keep the existing contour/opening, only flatten extrusion.
        if (thickness < 1e-6 || radius < 1e-6) return faces;
        double scale = Math.min(1, radius * .06 / thickness);
        List<Face> result = new ArrayList<>(faces.size());
        for (Face source : faces) {
            if (!isGuard(source)) { result.add(source); continue; }
            Face copy = new Face();
            copy.textureCoordinates = source.textureCoordinates;
            copy.vertices = new Vertex[source.vertices.length];
            for (int i = 0; i < source.vertices.length; i++) {
                Vertex v = source.vertices[i];
                double axial = (v.x-center.x)*nx + (v.y-center.y)*ny + (v.z-center.z)*nz;
                double delta = axial * (scale - 1);
                copy.vertices[i] = new Vertex((float)(v.x + delta*nx),
                        (float)(v.y + delta*ny), (float)(v.z + delta*nz));
            }
            // Non-uniform flattening needs new normals on the bevel/side faces.
            copy.faceNormal = copy.calculateFaceNormal();
            result.add(copy);
        }
        return result;
    }

    /**
     * The stock inventory registration stretches the blade-axis of the guard about elevenfold.
     * Instead of squashing that already distorted mesh, mount the actual authored world guard
     * in a 3/4 pose on the existing icon socket. Other modules and the source OBJ do not move.
     */
    static List<Face> present(List<Face> icon, List<Face> world) {
        var iconGuard = icon.stream().filter(InventoryGuardGeometry::isGuard).toList();
        var worldGuard = world.stream().filter(InventoryGuardGeometry::isGuard).toList();
        if (iconGuard.isEmpty() || iconGuard.size() != worldGuard.size()) return correct(icon, true);
        var from = Socket.of(world, worldGuard);
        var to = Socket.of(icon, iconGuard);
        if (from == null || to == null) return correct(icon, true);

        // Retain each model's radial proportions. Size in the icon is measured across the blade,
        // never along the exaggerated extrusion. A small presentation enlargement survives 16px.
        double scale = 1.18 * Math.min(1.65, Math.max(.75, to.radius / from.radius));
        double tilt = Math.toRadians(50);
        V towardGrip = new V(to.normal.x, to.normal.y, 0).unit();
        V facing = towardGrip.mul(Math.cos(tilt)).add(new V(0, 0, Math.sin(tilt)));
        V across = facing.cross(to.tangent);
        List<Face> out = new ArrayList<>(icon.size());
        boolean mounted = false;
        for (Face f : icon) {
            if (!isGuard(f)) { out.add(f); continue; }
            if (mounted) continue;
            for (Face original : worldGuard) {
                Face face = new Face();
                face.textureCoordinates = original.textureCoordinates;
                face.vertices = new Vertex[original.vertices.length];
                // The basis change is rigid + uniform scale: retain authored smooth normals.
                face.vertexNormals = original.vertexNormals == null ? null : new Vertex[original.vertices.length];
                for (int i = 0; i < original.vertices.length; i++) {
                    V delta = V.of(original.vertices[i]).sub(from.center);
                    V point = from.to(delta, facing, to.tangent, across).mul(scale).add(to.center);
                    face.vertices[i] = point.vertex();
                    if (face.vertexNormals != null && i < original.vertexNormals.length
                            && original.vertexNormals[i] != null) {
                        face.vertexNormals[i] = from.to(V.of(original.vertexNormals[i]),
                                facing, to.tangent, across).unit().vertex();
                    }
                }
                face.faceNormal = face.calculateFaceNormal();
                out.add(face);
            }
            mounted = true;
        }
        return out;
    }

    private record Socket(V center, V normal, V tangent, V across, double radius) {
        static Socket of(List<Face> mesh, List<Face> guard) {
            var points = unique(guard);
            var grip = unique(mesh.stream().filter(f -> isGrip(f, true)).toList());
            if (grip.isEmpty()) return null;
            V center = V.of(InventoryGuardGeometry.center(points));
            V normal = V.of(InventoryGuardGeometry.center(grip)).sub(center).unit();
            V tangent = new V(-normal.y, normal.x, 0).unit();
            if (tangent.dot(tangent) < .99) return null;
            double extent = 0;
            for (var p : points) extent = Math.max(extent, Math.abs(V.of(p).sub(center).dot(tangent)));
            return extent < 1e-5 ? null : new Socket(center, normal, tangent, normal.cross(tangent), extent);
        }
        V to(V delta, V outNormal, V outTangent, V outAcross) {
            return outNormal.mul(delta.dot(normal)).add(outTangent.mul(delta.dot(tangent)))
                    .add(outAcross.mul(delta.dot(across)));
        }
    }

    private record V(double x, double y, double z) {
        static V of(Vertex v) { return new V(v.x, v.y, v.z); }
        V sub(V v) { return new V(x-v.x,y-v.y,z-v.z); }
        V add(V v) { return new V(x+v.x,y+v.y,z+v.z); }
        V mul(double s) { return new V(s*x,s*y,s*z); }
        double dot(V v) { return x*v.x+y*v.y+z*v.z; }
        V cross(V v) { return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x); }
        V unit() { double l=Math.sqrt(dot(this)); return l < 1e-7 ? new V(0,0,0) : mul(1/l); }
        Vertex vertex() { return new Vertex((float)x,(float)y,(float)z); }
    }

    private static List<Vertex> unique(List<Face> faces) {
        Map<String, Vertex> points = new LinkedHashMap<>();
        for (Face f : faces) for (Vertex v : f.vertices) {
            points.putIfAbsent(v.x + ":" + v.y + ":" + v.z, v);
        }
        return new ArrayList<>(points.values());
    }

    private static Vertex center(List<Vertex> points) {
        double x = 0, y = 0, z = 0;
        for (Vertex v : points) { x += v.x; y += v.y; z += v.z; }
        return new Vertex((float)(x / points.size()), (float)(y / points.size()), (float)(z / points.size()));
    }
}
