package dev.bladetetra.client;

import dev.bladetetra.visual.BladeAttachmentAppearance;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static dev.bladetetra.client.MaterialTextureStyleEngine.*;
import static dev.bladetetra.client.OrdinaryAccessoryArtV2.*;
import static org.junit.jupiter.api.Assertions.*;

class OrdinaryAccessoryArtV2Test {
    private static final List<String> WOOL = List.of("wool", "wool_black", "wool_blue", "wool_brown",
            "wool_cyan", "wool_gray", "wool_green", "wool_light_blue", "wool_light_gray",
            "wool_lime", "wool_magenta", "wool_orange", "wool_pink", "wool_purple", "wool_red", "wool_yellow");
    private static final List<String> FIBRE_AND_HIDE = List.of("dragon_sinew", "phantom_membrane", "string",
            "twisting_vine", "vine", "weeping_vine", "hide", "leather");
    private static final List<String> SOCKETS = List.of("socket_amethyst", "socket_pristine_amethyst", "socket_diamond",
            "socket_pristine_diamond", "socket_emerald", "socket_pristine_emerald", "socket_lapis",
            "socket_pristine_lapis", "socket_ender_pearl", "socket_nether_star");
    private static final MaterialStyle GEM = new MaterialStyle(new Palette(0x082514, 0x4cbd65, 0xabe8bd),
            SurfacePattern.CRYSTAL, 0);

    @Test void exactlyTheNativeTetraWrapAndSocketVariantsGetArt() {
        assertEquals(24, WOOL.size() + FIBRE_AND_HIDE.size());
        var wraps = new HashSet<Wrap>();
        WOOL.forEach(key -> assertEquals(Wrap.WOOL, wrap("hilt/wrap/" + key)));
        FIBRE_AND_HIDE.forEach(key -> assertTrue(wraps.add(wrap("hilt/wrap/" + key)), key));
        assertFalse(wraps.contains(Wrap.NONE));
        assertFalse(wraps.contains(Wrap.WOOL));
        var sockets = new HashSet<Gem>();
        SOCKETS.forEach(key -> assertTrue(sockets.add(socketCut("sword_socket/" + key)), key));
        assertEquals(10, sockets.size());
        assertFalse(sockets.contains(Gem.NONE));
        for (String key : List.of("", "provider:wood/wool", "wool_silver", "wool_white", "snake_skin",
                "shiny_string", "foreign/wool_red", "socket_sapphire", "diamond", "socket_pristine_ender_pearl")) {
            assertEquals(Wrap.NONE, wrap(key), key);
            assertEquals(Gem.NONE, socketCut(key), key);
        }
        assertEquals(Wrap.NONE, wrap(null));
        assertEquals(Gem.NONE, socketCut(null));
    }

    @Test void structureDiffersWithoutDependingOnTintOrGameTicks() {
        int[] wool = wrapSamples(Wrap.WOOL);
        WOOL.forEach(key -> assertArrayEquals(wool, wrapSamples(wrap(key)), key));
        var samples = new ArrayList<int[]>();
        samples.add(wool);
        FIBRE_AND_HIDE.forEach(key -> samples.add(wrapSamples(wrap(key))));
        for (int i = 0; i < samples.size(); i++) {
            int[] first = samples.get(i);
            assertTrue(Arrays.stream(first).distinct().count() >= 3);
            for (int j = i + 1; j < samples.size(); j++) {
                int differences = 0;
                for (int k = 0; k < first.length; k++) if (first[k] != samples.get(j)[k]) differences++;
                assertTrue(differences > first.length / 6, i + " vs " + j + ": " + differences);
            }
        }
    }

    private static int[] wrapSamples(Wrap wrap) {
        int[] result = new int[46 * 22];
        for (int y = 0; y < 22; y++) for (int x = 0; x < 46; x++) {
            result[y * 46 + x] = raisedCord(0x71966d, wrap, (x + .5f) / 46, (y + .5f) / 22);
        }
        return result;
    }

    @Test void explicitDyesRetainHueAndAlphaEvenNearTheSrgbCeiling() {
        for (int rgb : new int[]{0x739c180c, 0xa70564ff, 0x0355e874, 0xf5f9901c, 0x7f181818, 0xd9ffffff}) {
            int[] in = {(rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255};
            int brightest = Math.max(in[0], Math.max(in[1], in[2]));
            for (int y = 0; y < 22; y++) for (int x = 0; x < 46; x++) {
                int changed = raisedCord(rgb, Wrap.TWISTING_VINE, (x + .5f) / 46, (y + .5f) / 22);
                int[] out = {(changed >>> 16) & 255, (changed >>> 8) & 255, changed & 255};
                assertEquals(rgb >>> 24, changed >>> 24);
                int newBrightest = Math.max(out[0], Math.max(out[1], out[2]));
                for (int c = 0; c < 3; c++) {
                    // A single common gain plus rounding, never hue mixing, clipping or replacement with a material RGB.
                    assertEquals(in[c] * newBrightest / (float) brightest, out[c], 1f);
                }
            }
        }
        int base = 0xa6334b8d;
        assertEquals(base, raisedCord(base, Wrap.STRING, -0.01f, .5f));
        assertEquals(base, raisedCord(base, Wrap.STRING, .5f, 1f));
        assertEquals(base, raisedCord(base, "uncontracted_wrap", .44f, .35f));
    }

    @Test void tenCutsAndAllFourPristinePairsReadAtNativeAtlasScale() {
        // Test actual occupied world/item-atlas pixel centres, with equal colour for every cut.
        // Passing on a 16x zoom alone is not sufficient at the source 256px atlas size.
        var prints = new ArrayList<int[]>();
        int base = 0xad20334c;
        for (String socket : SOCKETS) {
            var attachment = new BladeAttachmentAppearance("", "sword_socket/" + socket, List.of());
            int[] study = new int[14 * 28];
            int solid = 0;
            for (int row = 0; row < 28; row++) for (int col = 0; col < 14; col++) {
                float x = 40.25f + col * .5f, y = 63.25f + row * .5f;
                int rgb = socket(base, attachment, GEM, x, y);
                assertEquals(rgb, socket(base, socketCut(socket), GEM, x, y));
                assertEquals(base >>> 24, rgb >>> 24);
                if (Math.abs((x - 43.8f) / 3f) + Math.abs((y - 70f) / 6.3f) >= .73f) assertEquals(base, rgb);
                else if (rgb != base) solid++;
                study[row * 14 + col] = rgb;
            }
            assertTrue(solid >= 74 && solid <= 86, "A tiny gem aperture, not the rest of the handle: " + solid);
            assertTrue(Arrays.stream(study).distinct().count() >= 5, socket);
            prints.add(study);
        }
        for (int i = 0; i < prints.size(); i++) for (int j = i + 1; j < prints.size(); j++) {
            int differences = 0;
            for (int k = 0; k < prints.get(i).length; k++) if (prints.get(i)[k] != prints.get(j)[k]) differences++;
            assertTrue(differences >= 17, SOCKETS.get(i) + " vs " + SOCKETS.get(j) + ": " + differences);
        }
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
            assertEquals(base, socket(base, Gem.NONE, GEM, (x + .5f) / 2, (y + .5f) / 2));
        }
        assertEquals(base, socket(base, Gem.NETHER_STAR, GEM, 44, 65));
        assertEquals(base, socket(base, Gem.NETHER_STAR, GEM, 11, 11));
    }
}
