package dev.bladetetra.client;

import dev.bladetetra.visual.BladeAttachmentAppearance;

import static dev.bladetetra.client.MaterialTextureStyleEngine.MaterialStyle;
import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** Pixel studies for the actual Tetra hilt improvements and socket variants.
 * These masks have no colours, alpha, lightmap or gameplay state of their own.
 * Apply them only to the ordinary physical cord / flat wrap and inside the existing pommel bezel. */
final class OrdinaryAccessoryArtV2 {
    private OrdinaryAccessoryArtV2() {}

    /** Warp runs along the grip, weft around it. Pitch is in the 128-unit logical atlas,
     * independent of a resource pack's texture resolution. 2 is neutral, 0 is a recess, 4 a crest. */
    enum Wrap {
        NONE(1, 1, "2"),
        // Soft, overlapping tufts. All sixteen colours are the exact same textile.
        WOOL(10, 9,
                "223332222122", "234432221233", "232212223432", "211221223211",
                "222212232212", "221233222123", "223432122234", "223211222232"),
        // A rope of three compact plies, unbroken across repetitions.
        STRING(8, 7,
                "431224312243", "312243122431", "122431224312", "224312243122",
                "243122431224", "431224312243", "312243122431", "122431224312"),
        // Several parallel tendons join into one taut, slightly irregular strand.
        DRAGON_SINEW(17, 9,
                "222222221112", "111122211331", "333333334433", "111111112211",
                "222222222222", "223332222222", "333443333333", "111211111111"),
        // Broad membrane stretched between branching ribs; leave open fields between the creases.
        PHANTOM_MEMBRANE(17, 13,
                "211222222221", "231122222212", "223112222122", "222311221222",
                "222231132222", "222223411112", "222212332223", "222122232222"),
        // Alternating leaf tips around a continuous stem.
        VINE(13, 9,
                "222222222222", "223332222222", "222332222222", "222232222223",
                "433333333334", "111112311111", "222222332222", "222222222222"),
        // Counterwound pairs: wide shoulders, then a pinched dark crossing.
        TWISTING_VINE(13, 9,
                "321122234332", "432112343321", "243223432112", "234333321123",
                "123443211234", "212332223432", "221123234321", "322112343212"),
        // Narrow drooping hooks and buds beneath an irregular vein.
        WEEPING_VINE(14, 13,
                "211112222111", "333333333333", "223122222311", "223122222312",
                "223122223422", "234122222222", "243122222222", "231222222222"),
        // Pebbled hide with broken dark pores, not a stitched strap.
        HIDE(10, 7,
                "222332222122", "223221232222", "221222211223", "232221222221",
                "212232222122", "222212233222", "221222321222", "232212222232"),
        // One wide, smooth band. Its turned edge has short separated stitches on one side.
        LEATHER(13, 10,
                "012432222222", "012222222222", "201243222222", "201222222222",
                "220122222222", "220124322222", "222012222222", "222012432222");

        private final float cyclesX, cyclesY;
        private final int width, height;
        private final byte[] cell;

        Wrap(int pitchX, int pitchY, String... rows) {
            width = rows[0].length();
            height = rows.length;
            cyclesX = (46f * width) / pitchX;
            cyclesY = (22f * height) / pitchY;
            cell = study(rows, width, height, 4);
        }

        int level(float along, float across) {
            int u = Math.floorMod((int) Math.floor(along * cyclesX), width);
            int v = Math.floorMod((int) Math.floor(across * cyclesY), height);
            return cell[v * width + u];
        }
    }

    /** Only the known Tetra variants: an unknown provider's wool-like or gem-like id keeps its old art. */
    static Wrap wrap(String material) {
        if (material == null) return Wrap.NONE;
        if (material.startsWith("hilt/wrap/")) material = material.substring("hilt/wrap/".length());
        return switch (material) {
            case "wool", "wool_black", "wool_blue", "wool_brown", "wool_cyan", "wool_gray",
                    "wool_green", "wool_light_blue", "wool_light_gray", "wool_lime", "wool_magenta",
                    "wool_orange", "wool_pink", "wool_purple", "wool_red", "wool_yellow" -> Wrap.WOOL;
            case "dragon_sinew" -> Wrap.DRAGON_SINEW;
            case "phantom_membrane" -> Wrap.PHANTOM_MEMBRANE;
            case "string" -> Wrap.STRING;
            case "twisting_vine" -> Wrap.TWISTING_VINE;
            case "vine" -> Wrap.VINE;
            case "weeping_vine" -> Wrap.WEEPING_VINE;
            case "hide" -> Wrap.HIDE;
            case "leather" -> Wrap.LEATHER;
            default -> Wrap.NONE;
        };
    }

    static int raisedCord(int rgb, String wrapMaterial, float along, float across) {
        return raisedCord(rgb, wrap(wrapMaterial), along, across);
    }

    static int raisedCord(int rgb, Wrap wrap, float along, float across) {
        if (wrap == Wrap.NONE || along < 0 || along >= 1 || across < 0 || across >= 1) return rgb;
        int step = wrap.level(along, across) - 2;
        if (step == 0) return rgb;
        return exposePigment(rgb, 1f + step * .108f);
    }

    static int exposePigment(int rgb, float gain) {
        // Give all channels the same exposure, even on a saturated dye. Independent clipping on the
        // bright threads would otherwise make saturated orange/yellow look like an extra pale dye.
        if (gain > 1f) {
            int brightest = Math.max((rgb >>> 16) & 255, Math.max((rgb >>> 8) & 255, rgb & 255));
            if (brightest > 0) gain = Math.min(gain, 255f / brightest);
        }
        return (rgb & 0xff000000) | Palette.scale(rgb, gain);
    }

    /** Hand-pixelled gem cuts. Only the existing diamond aperture is visible; rows are small
     * enough that the table, break and glint still read in the normal 256px source atlas.
     * 0..8 = palette stops; 9 = one specular chip, never an emissive effect. */
    enum Gem {
        NONE("0"),
        // Unequal cleavage planes, like the broken end of a shard.
        AMETHYST("6223447", "6623457", "7663457", "8763446", "7663446",
                 "5662445", "4652444", "3541334", "2431333", "1331223", "1221122"),
        PRISTINE_AMETHYST("4467766", "4468756", "4668755", "4669744", "3568744",
                 "3567644", "3556634", "2546523", "2545423", "2444412", "2344312"),
        // Brillants have a broad pale table and opposed dark lower pavilion facets.
        DIAMOND("2337664", "3468753", "4676643", "8766643", "7655542",
                "5444432", "4322344", "3212344", "2113433", "1223422", "1233211"),
        PRISTINE_DIAMOND("2458852", "2489752", "3688773", "6776675", "7666665",
                "5666663", "3566652", "2354534", "3242343", "2323232", "1232321"),
        // Stepped rectangular table projected into the socket; pristine adds a second lap.
        EMERALD("4566653", "5666664", "6633433", "6734442", "6734442",
                "6734442", "6733442", "6733332", "6533332", "3444422", "2333321"),
        PRISTINE_EMERALD("3668763", "6788874", "6776674", "8975553", "6875453",
                "6775453", "6775453", "6775553", "4676652", "4466532", "2333321"),
        // An opaque lapis cabochon with a sparse mineral seam, not the clear glass of a diamond.
        LAPIS("3456543", "4566543", "5575543", "5554433", "5554432",
              "4455432", "4336542", "4333322", "4333332", "3222221", "2222211"),
        PRISTINE_LAPIS("4556653", "4567653", "5687653", "5666544", "5555544",
                       "4555543", "4455433", "4344333", "4333543", "3333432", "2222221"),
        // Curved crescent reflection with the darkest pocket on its lower right.
        ENDER_PEARL("2345532", "3566652", "5688753", "6886653", "6764433",
                    "5663322", "4552211", "3442112", "3332112", "2332222", "1233332"),
        // A four-point pinlight in a cold, dark setting, no bloom outside the bezel.
        NETHER_STAR("2247422", "2257522", "2357532", "2358532", "4458544",
                    "6789876", "4458544", "2357532", "2247422", "2236322", "1125211");

        private final int width, height;
        private final byte[] cell;

        Gem(String... rows) {
            width = rows[0].length();
            height = rows.length;
            cell = study(rows, width, height, 9);
        }

        int level(float u, float v) {
            int x = Math.min(width - 1, Math.max(0, (int) (u * width)));
            int y = Math.min(height - 1, Math.max(0, (int) (v * height)));
            return cell[y * width + x];
        }
    }

    static Gem socketCut(String material) {
        if (material == null) return Gem.NONE;
        if (material.startsWith("sword_socket/")) material = material.substring("sword_socket/".length());
        return switch (material) {
            case "socket_amethyst" -> Gem.AMETHYST;
            case "socket_pristine_amethyst" -> Gem.PRISTINE_AMETHYST;
            case "socket_diamond" -> Gem.DIAMOND;
            case "socket_pristine_diamond" -> Gem.PRISTINE_DIAMOND;
            case "socket_emerald" -> Gem.EMERALD;
            case "socket_pristine_emerald" -> Gem.PRISTINE_EMERALD;
            case "socket_lapis" -> Gem.LAPIS;
            case "socket_pristine_lapis" -> Gem.PRISTINE_LAPIS;
            case "socket_ender_pearl" -> Gem.ENDER_PEARL;
            case "socket_nether_star" -> Gem.NETHER_STAR;
            default -> Gem.NONE;
        };
    }

    static int socket(int previous, BladeAttachmentAppearance attachments, MaterialStyle material, float x, float y) {
        return socket(previous, socketCut(attachments.socket()), material, x, y);
    }

    static int socket(int previous, Gem cut, MaterialStyle material, float x, float y) {
        if (cut == Gem.NONE) return previous;
        float u = (x - 43.8f) / 3f, v = (y - 70f) / 6.3f;
        if (Math.abs(u) + Math.abs(v) >= .73f) return previous; // retain the iron bezel and its contact shadow
        int level = cut.level(.5f + u / 1.46f, .5f + v / 1.46f);
        Palette palette = material.palette();
        int colour = level == 9 ? Palette.lerp(palette.highlight(), 0xffffff, .34f) : palette.sample(level * .125f);
        return (previous & 0xff000000) | colour;
    }

    private static byte[] study(String[] rows, int width, int height, int max) {
        byte[] cell = new byte[width * height];
        for (int y = 0; y < height; y++) {
            if (rows[y].length() != width) throw new IllegalArgumentException("Ragged accessory art row " + y);
            for (int x = 0; x < width; x++) {
                int val = rows[y].charAt(x) - '0';
                if (val < 0 || val > max) throw new IllegalArgumentException("Invalid accessory art index: " + val);
                cell[y * width + x] = (byte) val;
            }
        }
        return cell;
    }
}
