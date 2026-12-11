package dev.bladetetra.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static dev.bladetetra.client.OrdinarySurfaceArtV2.Part;
import static org.junit.jupiter.api.Assertions.*;

class OrdinarySurfaceArtV2Test {
    @Test void allAuthoredMaterialsDecodeAndAffectDaylightAtNormalAtlasResolution() throws Exception {
        var forms = catalogue();
        assertEquals(64, forms.size());
        int base = 0x8cb2bf;
        for (var entry : forms.entrySet()) {
            int changed = 0;
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 64; x++) {
                    int rgb = entry.getValue().shade(base, Part.BLADE, (x + .5f) / 64, (y + .5f) / 32);
                    if (rgb != base) changed++;
                    assertEquals(0, rgb >>> 24, entry.getKey());
                }
            }
            assertTrue(changed > 1000, entry.getKey() + " only affects " + changed + "/2048 texels");
        }
        assertEquals(base, OrdinarySurfaceArtV2.NONE.shade(base, Part.BLADE, .4f, .6f));
        assertSame(OrdinarySurfaceArtV2.NONE, OrdinarySurfaceArtV2.EMPTY.forMaterial("iron", "tetra:metal/iron"));
    }

    @Test void authoredPatternsDoNotCollapseToRecolorsForConfusableMaterials() throws Exception {
        var forms = catalogue();
        for (var pair : new String[][]{{"silver", "tin"}, {"diamond", "emerald"}, {"oak", "spruce"},
                {"stone", "andesite"}, {"dragonsteel_fire", "dragonsteel_ice"}}) {
            float difference = 0;
            var a = forms.get(pair[0]);
            var b = forms.get(pair[1]);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 32; x++) {
                    float u = (x + .5f) / 32, v = (y + .5f) / 16;
                    difference += Math.abs(a.sample(Part.BLADE, u, v) - b.sample(Part.BLADE, u, v));
                }
            }
            assertTrue(difference / 512 > .22f, String.join(" / ", pair));
        }
        var oak = forms.get("oak");
        assertNotEquals(oak.sample(Part.BLADE, .19f, .43f), oak.sample(Part.SAYA, .19f, .43f));
    }

    @Test void authoredPigmentsKeepLookalikeIngotsDistinguishableWithoutTheirGrain() throws Exception {
        var forms = catalogue();
        for (String[] pair : new String[][]{{"bronze", "constantan"}, {"invar", "nickel"},
                {"lumium", "refined_glowstone"}, {"silver", "tin"}}) {
            var a = forms.get(pair[0]).polishPigment(MaterialStyleCatalog.styleFor(pair[0]).palette());
            var b = forms.get(pair[1]).polishPigment(MaterialStyleCatalog.styleFor(pair[1]).palette());
            assertNotEquals(a.mid(), b.mid(), String.join(" / ", pair));
            assertNotEquals(PolishedBladeSurface.ingot(0x7f7f7f, a, 32, 15),
                    PolishedBladeSurface.ingot(0x7f7f7f, b, 32, 15), String.join(" / ", pair));
        }
    }

    @Test void malformedResourceEntriesCannotPoisonAWholeAtlas() {
        var bad = JsonParser.parseString("{\"motif\":\"BOGUS\",\"scale\":1,\"relief\":0.2,\"bias\":0}").getAsJsonObject();
        assertThrows(IllegalArgumentException.class, () -> OrdinarySurfaceArtV2.readSurface("iron", bad));
        bad.addProperty("motif", "BRUSHED");
        bad.addProperty("scale", Float.NaN);
        assertThrows(IllegalArgumentException.class, () -> OrdinarySurfaceArtV2.readSurface("iron", bad));
        bad.addProperty("scale", 1f);
        bad.addProperty("light", "white");
        assertThrows(IllegalArgumentException.class, () -> OrdinarySurfaceArtV2.readSurface("iron", bad));
    }

    private static Map<String, OrdinarySurfaceArtV2.Surface> catalogue() throws Exception {
        Map<String, OrdinarySurfaceArtV2.Surface> forms = new HashMap<>();
        for (String file : new String[]{"core", "compat"}) {
            try (var reader = new InputStreamReader(Objects.requireNonNull(OrdinarySurfaceArtV2Test.class.getResourceAsStream(
                    "/assets/blade_tetra/material_art_v2/" + file + ".json")), StandardCharsets.UTF_8)) {
                for (Map.Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                    forms.put(entry.getKey(), OrdinarySurfaceArtV2.readSurface(entry.getKey(), entry.getValue().getAsJsonObject()));
                }
            }
        }
        return forms;
    }
}
