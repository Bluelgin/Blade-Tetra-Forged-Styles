package dev.bladetetra.client;

import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** One budget per sealed OBJ, including the world, inventory and luminous variants. */
final class SealedUvMapper {
    private final int width, height;
    private int remaining = RuntimeWavefrontViewFactory.MAX_TRIANGLES;

    SealedUvMapper(int width, int height) {
        this.width = width;
        this.height = height;
    }

    List<Face> map(List<Face> faces, Matrix4f matrix, SealedAtlas.Tile tile, String source) throws IOException {
        if (faces.isEmpty()) return List.of();
        if (tile == null) throw new IOException("Missing atlas tile: " + source);
        var normalMatrix = matrix.normal(new Matrix3f());
        var out = new ArrayList<Face>();
        int index = 0;
        try {
            for (var face : faces) {
                index++;
                if (face.vertices == null || face.vertices.length < 3 || face.vertices.length > 4)
                    throw new IOException("Expected an OBJ triangle or quad");
                var corners = new Corner[face.vertices.length];
                for (int i = 0; i < corners.length; i++) corners[i] = corner(face, i, matrix, normalMatrix);
                // Use the same quad diagonal and winding as RuntimeWavefrontViewFactory.
                for (int i = 1; i + 1 < corners.length; i++) {
                    split(List.of(corners[0], corners[i], corners[i + 1]), true, 0, tile, out);
                }
            }
        } catch (IOException problem) {
            throw new IOException(source + ", face " + index + ": " + problem.getMessage(), problem);
        }
        return out;
    }

    private static Corner corner(Face face, int i, Matrix4f matrix, Matrix3f normalMatrix) throws IOException {
        var v = face.vertices[i];
        var p = matrix.transformPosition(new Vector3f(v.x, v.y, v.z));
        if (!p.isFinite()) throw new IOException("Non-finite mounted vertex");
        Vector3f n = null;
        if (face.vertexNormals != null && i < face.vertexNormals.length && face.vertexNormals[i] != null) {
            var normal = face.vertexNormals[i];
            n = normalMatrix.transform(new Vector3f(normal.x, normal.y, normal.z)).normalize();
            if (!n.isFinite()) throw new IOException("Invalid mounted normal");
        }
        if (face.textureCoordinates == null || i >= face.textureCoordinates.length
                || face.textureCoordinates[i] == null) throw new IOException("Missing texture coordinates");
        var uv = face.textureCoordinates[i];
        if (!Float.isFinite(uv.u) || !Float.isFinite(uv.v)) throw new IOException("Non-finite UV");
        return new Corner(p, n, uv.u, uv.v);
    }

    private record Corner(Vector3f p, Vector3f n, double u, double v) {
        double axis(boolean horizontal) { return horizontal ? u : v; }

        // Always intersect low -> high so adjacent faces which traverse a common edge in
        // opposite directions emit the same seam. Do not normalize a normal until the last cut.
        Corner intersect(Corner other, boolean horizontal, double edge) {
            if (axis(horizontal) > other.axis(horizontal)) return other.intersect(this, horizontal, edge);
            double t = (edge - axis(horizontal)) / (other.axis(horizontal) - axis(horizontal));
            return new Corner(lerp(p, other.p, t), lerp(n, other.n, t),
                    horizontal ? edge : u + (other.u - u) * t,
                    horizontal ? v + (other.v - v) * t : edge);
        }

        private static Vector3f lerp(Vector3f a, Vector3f b, double t) {
            if (a == null || b == null) return null;
            return new Vector3f((float) (a.x * (1 - t) + b.x * t), (float) (a.y * (1 - t) + b.y * t),
                    (float) (a.z * (1 - t) + b.z * t));
        }
    }

    // First clip U strips, then only the V rows touched by each strip. A thin diagonal
    // crossing N tiles must not make us visit a bounding rectangle of N*N tiles.
    private void split(List<Corner> polygon, boolean horizontal, double u, SealedAtlas.Tile tile,
                       List<Face> out) throws IOException {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (var corner : polygon) {
            min = Math.min(min, corner.axis(horizontal));
            max = Math.max(max, corner.axis(horizontal));
        }
        double first = min >= 0 && max <= 1 ? 0 : Math.floor(min);
        // An upper edge exactly on an integer belongs to the preceding tile. Constant
        // coordinates (including a point or a line in UV space) still cover a real face.
        double count = Math.max(1, Math.ceil(max) - first);
        if (count > remaining) throw budget();
        for (int i = 0; i < (int) count; i++) {
            double cell = first + i;
            var clipped = count == 1 ? polygon : strip(polygon, horizontal, cell);
            if (clipped.size() < 3) continue;
            if (horizontal) split(clipped, false, cell, tile, out);
            else for (int j = 1; j + 1 < clipped.size(); j++) {
                if (--remaining < 0) throw budget();
                emit(out, tile, u, cell, clipped.get(0), clipped.get(j), clipped.get(j + 1));
            }
        }
    }

    private static IOException budget() {
        return new IOException("UV tiling exceeds the sealed OBJ budget of "
                + RuntimeWavefrontViewFactory.MAX_TRIANGLES + " triangles; reduce repeats or simplify the source mesh");
    }

    // Intersect both ends of the strip with the original edge, not a previously
    // rounded intersection. The sides of a seam must share the same position.
    private static List<Corner> strip(List<Corner> polygon, boolean horizontal, double cell) {
        var clipped = new ArrayList<Corner>(polygon.size() + 1);
        Corner previous = polygon.get(polygon.size() - 1);
        for (var current : polygon) {
            double a = previous.axis(horizontal), b = current.axis(horizontal);
            double first = a < b ? cell : cell + 1;
            double last = a < b ? cell + 1 : cell;
            if (Math.min(a, b) < first && first < Math.max(a, b))
                clipped.add(previous.intersect(current, horizontal, first));
            if (Math.min(a, b) < last && last < Math.max(a, b))
                clipped.add(previous.intersect(current, horizontal, last));
            if (b >= cell && b <= cell + 1) clipped.add(current);
            previous = current;
        }
        return clipped;
    }

    private void emit(List<Face> out, SealedAtlas.Tile tile, double u, double v, Corner... corners) {
        var face = new Face();
        face.vertices = new Vertex[3];
        face.textureCoordinates = new TextureCoordinate[3];
        for (int i = 0; i < 3; i++) {
            var c = corners[i];
            face.vertices[i] = new Vertex(c.p.x, c.p.y, c.p.z);
            if (c.n != null && c.n.lengthSquared() > 0) {
                if (face.vertexNormals == null) face.vertexNormals = new Vertex[3];
                var normal = new Vector3f(c.n).normalize();
                face.vertexNormals[i] = new Vertex(normal.x, normal.y, normal.z);
            }
            face.textureCoordinates[i] = new TextureCoordinate(
                    (float) ((tile.x() + (c.u - u) * tile.width()) / width),
                    (float) ((tile.y() + (c.v - v) * tile.height()) / height));
        }
        if (RuntimeWavefrontViewFactory.validFace(face)) out.add(face);
    }
}
