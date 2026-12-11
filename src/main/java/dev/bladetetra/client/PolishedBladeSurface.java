package dev.bladetetra.client;

import java.util.Set;

import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** Ordinary blade-face polish. Geometry, player-applied finishes, and the edge remain separate. */
final class PolishedBladeSurface {
    enum Finish { UNCHANGED, INGOT, GEM }

    // Shipped material definitions, not substring guesses about arbitrary add-on materials.
    private static final Set<String> INGOTS = Set.of(
            "aluminum", "apocalyptium", "brass", "bronze", "cobalt", "constantan", "copper",
            "cursed_metal", "dark_alloy", "dragonsteel_fire", "dragonsteel_ice", "dragonsteel_lightning", "electrum", "elementium",
            "enderium", "fiery", "ghost_ingot", "gold", "infinity", "invar", "iron",
            "ironwood", "knightmetal", "lead", "lumium", "manasteel", "netherite", "nickel",
            "osmium", "refined_glowstone", "refined_obsidian", "signalum", "silver", "steel", "steeleaf",
            "terrasteel", "tin", "uranium", "zinc");
    private static final Set<String> GEMS = Set.of("amethyst", "diamond", "emerald", "pristine_amethyst", "obsidian");
    static final float EDGE_START = 26.3F;

    private PolishedBladeSurface() {}

    static Finish finish(boolean ordinaryBlade, String key, String identity) {
        if (!ordinaryBlade || identity == null || identity.indexOf(':') >= 0
                && !identity.startsWith("tetra:") && !identity.startsWith("blade_tetra:")) return Finish.UNCHANGED;
        if (INGOTS.contains(key)) return Finish.INGOT;
        return GEMS.contains(key) ? Finish.GEM : Finish.UNCHANGED;
    }

    static int ingot(int substrate, Palette palette, float bladeX, float bladeY) {
        if (bladeY <= 3.2F || bladeY >= EDGE_START) return substrate;
        float t = unit((bladeX - 1F) / 62F);
        float v = unit((bladeY - 1F) / 30F);
        // One soft ribbon; no travelling ticks, grain, bands, or emissive pixels.
        float center = .44F + .105F * t - .05F * t * t;
        float d = (v - center) / (.18F + .026F * t);
        float sheen = (float) Math.exp(-.5F * d * d);
        float shoulders = .24F + .24F * v + .048F * smooth(.13F, .62F, t);
        float intensity = (.90F + .10F * (float) Math.sin(Math.PI * t));
        int smoothMetal = palette.sample(unit(shoulders + .33F * sheen * intensity));
        float fade = smooth(3.2F, 7.2F, bladeY) * (1F - smooth(20.8F, EDGE_START, bladeY));
        return Palette.lerp(substrate, smoothMetal, fade);
    }

    static float smooth(float lower, float upper, float value) {
        float t = unit((value - lower) / (upper - lower));
        return t * t * (3F - 2F * t);
    }

    private static float unit(float value) {
        return Math.max(0F, Math.min(1F, value));
    }
}
