package dev.bladetetra.client;

import dev.bladetetra.client.MaterialTextureStyleEngine.MaterialStyle;
import dev.bladetetra.client.MaterialTextureStyleEngine.Palette;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GemBladePolishTest {
    private static final String[] GEMS = {"diamond", "emerald", "amethyst", "pristine_amethyst", "obsidian"};

    private static int shade(String gem, float x, float y, int underneath) {
        MaterialStyle style = MaterialStyleCatalog.styleFor(gem).withoutLegacyTexture();
        return GemBladePolish.shade(underneath, style, .50f, x, y, gem);
    }

    private static int luma(int rgb) {
        return (30 * Palette.channel(rgb, 16) + 59 * Palette.channel(rgb, 8)
                + 11 * Palette.channel(rgb, 0)) / 100;
    }

    @Test void attenuationIsContinuousAndCutsOutBeforeTheEdge() {
        for (String gem : GEMS) {
            for (float x : new float[]{1f, 31.5f, 63f}) {
                for (int ink : new int[]{0x000000, 0x676550, 0xffffff}) {
                    for (float y : new float[]{26.3f, 27f, 29f, 31f}) {
                        assertEquals(ink, shade(gem, x, y, ink), gem);
                    }
                }
                int previous = -1;
                for (int y = 22; y <= 27; y++) {
                    int contrast = luma(shade(gem, x, y, 0xffffff)) - luma(shade(gem, x, y, 0));
                    assertTrue(contrast >= previous, gem);
                    if (y == 22) assertTrue(contrast <= 12, gem);
                    previous = contrast;
                }
                assertEquals(255, previous, gem);
            }
        }
    }

    @Test void eachCrossSectionHasOneWideConnectedReflectionAndNoBrightSpikes() {
        for (String gem : GEMS) {
            int mid = MaterialStyleCatalog.styleFor(gem).palette().mid();
            for (int x = 2; x < 63; x += 3) {
                int peak = 0;
                for (int y = 2; y <= 21; y++) peak = Math.max(peak, luma(shade(gem, x, y, mid)));
                int floor = Math.max(luma(shade(gem, x, 2, mid)), luma(shade(gem, x, 21, mid)));
                int threshold = (floor + peak) / 2;
                int runs = 0, width = 0;
                boolean bright = false;
                for (int y = 2; y <= 21; y++) {
                    boolean next = luma(shade(gem, x, y, mid)) > threshold;
                    if (next && !bright) runs++;
                    if (next) width++;
                    bright = next;
                }
                assertTrue(peak - floor >= 11, gem);
                assertEquals(1, runs, gem);
                assertTrue(width >= 4, gem + ": " + width);
            }
        }
    }

    @Test void gemstoneColoursAreNotPushedToACommonSilver() {
        int diamond = shade("diamond", 31, 14, 0x55a49c);
        int emerald = shade("emerald", 31, 14, 0x42845a);
        int amethyst = shade("amethyst", 31, 13, 0x8254a4);
        assertTrue(Palette.channel(diamond, 8) - Palette.channel(diamond, 16) > 45);
        assertTrue(Palette.channel(emerald, 8) - Palette.channel(emerald, 0) > 45);
        assertTrue(Palette.channel(amethyst, 0) - Palette.channel(amethyst, 8) > 40);
        for (int x = 1; x < 64; x++) for (int y = 1; y <= 22; y++) {
            assertTrue(luma(shade("obsidian", x, y, 0x34264f)) < 82);
        }
    }
}
