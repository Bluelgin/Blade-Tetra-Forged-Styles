package dev.bladetetra.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static dev.bladetetra.client.MaterialTextureManager.abgr;
import static org.junit.jupiter.api.Assertions.*;

/** The model uses a categorical mask: color is a surface role, not a tint to multiply. */
class AeglosMaterialAtlasTest {
    private static final int ORIGINAL = abgr(185, 0xA9AFC3);
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, YELLOW = 0xFFFF00;

    private static AeglosMaterialAtlas.Finishes finishes(String blade, String saya, String guard) {
        return new AeglosMaterialAtlas.Finishes(MaterialStyleCatalog.styleFor(blade),
                MaterialStyleCatalog.styleFor(saya), MaterialStyleCatalog.styleFor(guard), null);
    }

    private static int paint(int mask, AeglosMaterialAtlas.Finishes finishes) {
        return finishes.paint(ORIGINAL, mask, .61f, .48f, 18, 154);
    }

    @Test void stagesUseSeparateModelResourcesAndMaterialCacheKeys() {
        var surfaces = new AeglosMaterialAtlas.Surfaces("iron", "birch", "iron", "");
        var aeglos = AeglosBladeRenderer.Form.AEGLOS;
        var longinus = AeglosBladeRenderer.Form.LONGINUS;
        assertEquals(surfaces.cacheKey(4), surfaces.cacheKey(aeglos, 4));
        assertNotEquals(surfaces.cacheKey(aeglos, 4), surfaces.cacheKey(longinus, 4));
        assertEquals("model/revelation/aeglos/aeglos.obj", aeglos.model.getPath());
        assertEquals("model/revelation/longinus/longinus.obj", longinus.model.getPath());
        assertEquals("model/revelation/longinus/longinus_mask.png", longinus.asset("_mask.png").getPath());
    }

    @Test void eachMaterialTouchesOnlyItsOwnSurfaceAndLeavesUndyedCordAlone() {
        var base = finishes("iron", "birch", "iron");
        var swaps = List.of(finishes("netherite", "birch", "iron"),
                finishes("iron", "crimson", "iron"), finishes("iron", "birch", "gold"));
        // The dye path is verified by the Forge art review with real registries and a dyed ItemStack.
        // These pure pixel tests do not bootstrap a fake registry just to construct a DyeColor.
        var masks = List.of(RED, GREEN, YELLOW, BLUE);
        for (int i = 0; i < swaps.size(); i++) {
            for (int j = 0; j < masks.size(); j++) {
                int mask = abgr(255, masks.get(j));
                assertEquals(i == j, paint(mask, base) != paint(mask, swaps.get(i)), "swap " + i + " role " + j);
            }
        }
        assertEquals(ORIGINAL, paint(abgr(255, BLUE), base), "undyed cord keeps the authored weave");
    }

    @Test void transparentUnknownAndLockedPixelsRemainBitExactEvenAtFullMaskAlpha() {
        var finishes = finishes("netherite", "crimson", "gold");
        for (int id : List.of(0, 0x192030, 0xFF0004)) assertEquals(ORIGINAL, paint(abgr(255, id), finishes));
        assertEquals(ORIGINAL, paint(abgr(0, RED), finishes));
        int transparent = abgr(0, 0x251519);
        assertEquals(transparent, finishes.paint(transparent, abgr(255, RED), .5f, .5f, 20, 20));
        assertEquals(185, paint(abgr(255, RED), finishes) >>> 24);
        assertNotEquals(paint(abgr(0, RED), finishes), paint(abgr(100, RED), finishes));
        assertNotEquals(paint(abgr(100, RED), finishes), paint(abgr(255, RED), finishes));
    }

    @Test void lightAndDarkTetraMaterialsDoNotCollapseToTheSameGrayLacquerOrBlade() {
        var dark = finishes("netherite", "dark_oak", "iron");
        var light = finishes("iron", "birch", "iron");
        assertTrue(luminance(paint(abgr(255, RED), light)) - luminance(paint(abgr(255, RED), dark)) > 50);
        int lacquer = abgr(255, 0x242329);
        int lightSaya = light.paint(lacquer, abgr(255, GREEN), .5f, .5f, 76, 134);
        assertTrue(luminance(lightSaya) - luminance(dark.paint(lacquer, abgr(255, GREEN), .5f, .5f, 76, 134)) > 40);
        assertTrue(luminance(lightSaya) < 175, "light lacquer must stay separable from the fixed silver rail");
    }

    private static int luminance(int abgr) {
        return ((abgr & 255) * 30 + ((abgr >>> 8) & 255) * 59 + ((abgr >>> 16) & 255) * 11) / 100;
    }
}
