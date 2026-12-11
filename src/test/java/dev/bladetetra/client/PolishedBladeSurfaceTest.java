package dev.bladetetra.client;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static dev.bladetetra.client.PolishedBladeSurface.*;
import static org.junit.jupiter.api.Assertions.*;

class PolishedBladeSurfaceTest {
    @Test
    void matchesNativeIngotsAndEveryShippedIngotDefinition() throws Exception {
        for (String key : new String[]{"copper", "gold", "iron", "netherite"}) {
            assertEquals(Finish.INGOT, finish(true, key, "tetra:metal/" + key));
        }
        Path folder = Path.of("src/main/resources/data/tetra/materials/metal");
        try (var sources = Files.list(folder)) {
            for (Path file : sources.filter(p -> p.toString().endsWith(".json")).toList()) {
                String key = file.getFileName().toString().replaceFirst("\\.json$", "");
                assertEquals(Finish.INGOT, finish(true, key, key), key);
            }
        }
        for (String key : new String[]{"diamond", "emerald", "amethyst", "pristine_amethyst", "obsidian"}) {
            assertEquals(Finish.GEM, finish(true, key, key), key);
        }
    }

    @Test
    void skipsNamedWeaponsNonGemsAndLookalikeMaterials() {
        assertEquals(Finish.UNCHANGED, finish(false, "iron", "iron"));
        assertEquals(Finish.UNCHANGED, finish(true, "diamond", "addon:gem/diamond"));
        for (String key : new String[]{"oak", "bone", "flint", "blackstone", "named_blade_ingot"}) {
            assertEquals(Finish.UNCHANGED, finish(true, key, key));
        }
    }

    @Test
    void ingotPolishSoftensTheFaceButPreservesEveryEdgeAndSpinePixel() {
        var iron = MaterialStyleCatalog.styleFor("iron").palette();
        int substrate = 0x5a6677;
        for (float x = 1; x < 63; x += .5f) {
            assertEquals(substrate, ingot(substrate, iron, x, EDGE_START));
            assertEquals(substrate, ingot(substrate, iron, x, 29.3f));
            assertEquals(substrate, ingot(substrate, iron, x, 3.2f));
        }
        assertNotEquals(substrate, ingot(substrate, iron, 31f, 15.5f));
        int previous = ingot(substrate, iron, 2f, 14f);
        for (float x = 2.5f; x <= 62f; x += .5f) {
            int next = ingot(substrate, iron, x, 14f);
            for (int shift : new int[]{0, 8, 16}) {
                assertTrue(Math.abs((previous >> shift & 255) - (next >> shift & 255)) <= 2,
                        "Unexpected hard stripe at x=" + x);
            }
            previous = next;
        }
    }
}
