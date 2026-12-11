package dev.bladetetra.client;

import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;
import static dev.bladetetra.client.MaterialTextureStyleEngine.MaterialStyle;
import static dev.bladetetra.client.MaterialTextureStyleEngine.SurfacePattern;
import static dev.bladetetra.client.OrdinaryFinishSheet.Tile;

/**
 * An atlas bake resolves this once per component. The public material resolver, the existing pattern,
 * its emissive channel and every named weapon keep ownership of their own identity. No per-frame work.
 */
final class OrdinaryMaterialFinish {
    private static final int[] IRON = {0x506574,0x627A89,0x748A98,0x8D9EAD,0xA4B4BF,0xB9C8CD,0xCDD7D6,0xDFE6DF,0xEDF0E6};
    private static final int[] NETHERITE = {0x202431,0x2A2D3C,0x3B3848,0x514B59,0x665E6B,0x7D737F,0x90838E,0xA0929A,0xB2A4A7};
    private static final int[] BIRCH = {0x6F5847,0x86694F,0x9E7C55,0xB18D62,0xC29B6D,0xD0AB78,0xDFBC88,0xEAD09A,0xF2DFB3};
    private static final int[] CRIMSON = {0x2D2636,0x3C2C40,0x513046,0x683449,0x833D53,0x96455C,0xA34B63,0xB65F72,0xCE8A91};
    static final OrdinaryMaterialFinish NONE = new OrdinaryMaterialFinish(
            OrdinaryFinishSheet.EMPTY, Tile.BRUSHED, IRON, 0);
    private final OrdinaryFinishSheet sheet;
    private final Tile tile;
    private final int[] ramp;
    private final float strength;

    private OrdinaryMaterialFinish(OrdinaryFinishSheet sheet, Tile tile, int[] ramp, float strength) {
        this.sheet = sheet;
        this.tile = tile;
        this.ramp = ramp;
        this.strength = strength;
    }

    static OrdinaryMaterialFinish forPart(OrdinaryFinishSheet sheet, String key, MaterialStyle style, boolean allowed) {
        if (!allowed || sheet == OrdinaryFinishSheet.EMPTY || "potato".equals(key)) return NONE;
        Tile tile = family(style.pattern(), key);
        int[] colors = switch (key) {
            case "iron" -> IRON;
            case "netherite" -> NETHERITE;
            case "birch" -> BIRCH;
            case "crimson" -> CRIMSON;
            default -> derivedRamp(style.palette());
        };
        // Do not make unknown providers look like vanilla steel or erase curated runes, starfields or scales.
        // The prior pattern is still the input, not a palette lookup or a hard-coded replacement identifier.
        float mix = switch (key) {
            case "iron", "netherite", "birch", "crimson" -> .90F;
            case "warped","diamond","emerald","amethyst","pristine_amethyst","gold","copper","bone",
                    "oak","stick","spruce","jungle","acacia","dark_oak","mangrove","cherry","bamboo",
                    "obsidian","blackstone","flint","stone","andesite","diorite","granite" -> .74F;
            default -> switch (style.pattern()) {
                case FORGED_METAL, HEAVY_METAL, CRUDE_METAL, POLISHED_METAL, PATINA_METAL, WOOD, STONE, BONE, CRYSTAL -> .34F;
                default -> .18F;
            };
        };
        return new OrdinaryMaterialFinish(sheet,tile,colors,mix);
    }

    /** Source palette and V2 art replace the old pigment pass on standard modular surfaces. */
    static boolean usesAuthoredMaterialOnly(boolean ordinaryModel, boolean hasSoulArtwork,
            boolean foxAppearance, boolean potato) {
        return ordinaryModel && !hasSoulArtwork && !foxAppearance && !potato;
    }

    /** Smooth just the stock gemstone blade face; attachments and compatibility materials keep their art. */
    static boolean usesCleanGemBlade(boolean ordinaryModel, String key, String identity) {
        if (!ordinaryModel || identity == null) return false;
        int namespace = identity.indexOf(':');
        if (namespace >= 0 && !identity.startsWith("tetra:") && !identity.startsWith("blade_tetra:")) {
            return false;
        }
        return switch (key) {
            case "diamond", "emerald", "amethyst", "pristine_amethyst" -> true;
            default -> false;
        };
    }

    static Tile family(SurfacePattern pattern, String key) {
        return switch (pattern) {
            case FORGED_METAL, POLISHED_METAL, PATINA_METAL, PATTERN_WELDED, KNIGHTMETAL -> Tile.BRUSHED;
            case HEAVY_METAL, CRUDE_METAL, NETHERITE, CURSED_METAL, WITHERITE, DARK_ALLOY -> Tile.LAMINATED;
            case CRYSTAL, OBSIDIAN, DRAGON_ICE, GHOST, ARCANE, ENDER, INFINITY -> Tile.FACETED;
            case WOOD -> "crimson".equals(key) || "warped".equals(key) ? Tile.HYPHAE : Tile.WOOD;
            case IRONWOOD, STEELEAF -> Tile.WOOD;
            case STONE, DRAGON_FIRE, DRAGON_LIGHTNING, BLAZE, APOCALYPTIUM, TOXIC -> Tile.STONE;
            case BONE -> Tile.BONE;
        };
    }

    private static int[] derivedRamp(Palette palette) {
        int[] colors = new int[OrdinaryFinishSheet.STEPS];
        for (int i=0;i<colors.length;i++) colors[i] = palette.sample((float)i/(colors.length-1));
        return colors;
    }

    int blade(int previous, float bladeX, float bladeY) {
        return color(previous, tile, (bladeX-1)/62, (bladeY-1)/30, strength);
    }

    int saya(int previous, float x, float y) {
        return color(previous, tile, (x-1)/62, (y-35)/20, strength);
    }

    int guard(int previous, float x, float y) {
        // An engraved crossguard is a small disk, not another whole blade's worth of long wood grain.
        return color(previous,Tile.GUARD,(x-52)/24,(y-58)/24,strength*.79F);
    }

    boolean hasGuardStudy(float x,float y) {
        return sheet.tone(Tile.GUARD,(x-52)/24,(y-58)/24)>=0;
    }

    int guardPlate(int metal) {
        // Carry the existing material ramp onto an open face without the MARU ring in Tile.GUARD.
        return Palette.lerp(metal,ramp[4],strength*.40F);
    }

    int braid(int previous, float alongCell, float across) {
        // Multiplicative relief preserves any carpet's dye hue; never draws over samegawa, menuki or metal collars.
        int k = sheet.tone(Tile.WEAVE,alongCell,across);
        if (k < 0) return previous;
        return Palette.scale(previous,1+(k-4)*.085F);
    }

    private int color(int previous, Tile kind, float t, float u, float mix) {
        int k = sheet.tone(kind,t,u);
        return k < 0 ? previous : Palette.lerp(previous,ramp[k],mix);
    }
}
