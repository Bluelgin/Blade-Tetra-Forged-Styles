package dev.bladetetra.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/** Small authored mesh, with independent weights for the loose braid only. */
record SayaCordMesh(float px, float py, float pz, List<Point> points, List<Face> faces) {
    record Point(float x, float y, float z, float weight, int lane) {}
    record Face(int a, int b, int c, int tone) {}

    static SayaCordMesh read(Reader reader) throws IOException {
        var lines = new BufferedReader(reader);
        if (!"SAYACORD1".equals(lines.readLine())) throw invalid();
        var xyz = tokens(lines.readLine());
        if (xyz.length != 4 || !"p".equals(xyz[0])) throw invalid();
        float x = number(xyz[1]), y = number(xyz[2]), z = number(xyz[3]);
        var vertices = new ArrayList<Point>();
        var faces = new ArrayList<Face>();
        for (String line; (line = lines.readLine()) != null; ) {
            if (line.isBlank() || line.startsWith("#")) continue;
            var c = tokens(line);
            if (c.length == 6 && "v".equals(c[0]) && faces.isEmpty() && vertices.size() < 2048) {
                float weight = number(c[4]);
                int lane = integer(c[5]);
                if (weight < 0 || weight > 1 || lane < 0 || lane > 3 || (lane == 0 && weight != 0)) throw invalid();
                vertices.add(new Point(number(c[1]), number(c[2]), number(c[3]), weight, lane));
            } else if (c.length == 5 && "f".equals(c[0]) && faces.size() < 4096) {
                int a = integer(c[1]), b = integer(c[2]), d = integer(c[3]), tone = integer(c[4]);
                if (a < 0 || b < 0 || d < 0 || a >= vertices.size() || b >= vertices.size() || d >= vertices.size()
                        || a == b || b == d || d == a || tone < 0 || tone > 2) throw invalid();
                faces.add(new Face(a, b, d, tone));
            } else throw invalid();
        }
        if (faces.isEmpty()) throw invalid();
        return new SayaCordMesh(x, y, z, List.copyOf(vertices), List.copyOf(faces));
    }

    private static String[] tokens(String line) throws IOException {
        if (line == null || line.length() > 180) throw invalid();
        return line.trim().split("\\s+");
    }

    private static float number(String token) throws IOException {
        try {
            float n = Float.parseFloat(token);
            if (!Float.isFinite(n) || Math.abs(n) > 8192) throw invalid();
            return n;
        } catch (NumberFormatException bad) {
            throw invalid();
        }
    }

    private static int integer(String token) throws IOException {
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException bad) {
            throw invalid();
        }
    }

    private static IOException invalid() {
        return new IOException("Invalid saya cord mesh");
    }
}
