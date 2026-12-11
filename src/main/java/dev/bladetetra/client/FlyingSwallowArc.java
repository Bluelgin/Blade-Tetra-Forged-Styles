package dev.bladetetra.client;

/** Motion of six sections of the native slash; owns no model, textures or combat state. */
final class FlyingSwallowArc {
    static final int SECTIONS = 6;
    static final float LOW_FUEL = .32F;
    record Piece(float alpha, float dx, float dy, float dz, float spin, float tilt) {}

    // Use the minimum U of a native face: the two triangles of a strip share its
    // leading edge even when the OBJ author chose uneven angular subdivisions.
    static int section(float leadingU) {
        if (leadingU < .22F) return 0;
        if (leadingU < .39F) return 1;
        if (leadingU < .53F) return 2;
        if (leadingU < .66F) return 3;
        if (leadingU < .79F) return 4;
        return 5;
    }

    static Piece piece(int index, float fuel, boolean cut, boolean empty, float elapsed) {
        float along = index / (float)(SECTIONS - 1);
        float worn = smooth((1 - clamp(fuel / LOW_FUEL)) * 1.77F - (1 - along) * 1.67F);
        float age = cut || empty ? clamp((elapsed - (empty ? (1 - along) * 2.1F : 0)) / 6.8F) : 0;
        float e = 1 - (1 - age) * (1 - age);
        float side = along * 2 - 1;
        return new Piece((1 - smooth((worn - .53F) / .47F)) * (1 - smooth((age - .42F) / .58F)),
                -side * (worn * .105F + e * (cut ? .88F : .20F)),
                -worn * .11F + (cut ? .19F : .01F) * e - age * age * (empty ? .84F : .47F),
                worn * along * .11F + e * ((index%2 == 0 ? -.13F : .16F) + side*.13F),
                side * (worn*7 + e*(cut ? 24 : 11)), (index%2 == 0 ? -1 : 1) * age * (empty ? 42 : 26));
    }

    private static float clamp(float n) { return Math.max(0, Math.min(1, n)); }
    private static float smooth(float n) { n=clamp(n); return n*n*(3-2*n); }
    private FlyingSwallowArc() {}
}
