package dev.bladetetra.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/**
 * Authored material recipes for polished ordinary models only. They sample through the
 * existing per-item atlas bake, not a shader pass, and do not change UV or opacity.
 */
final class OrdinarySurfaceArtV2 {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAP_WIDTH = 64, MAP_HEIGHT = 32;
    static final OrdinarySurfaceArtV2 EMPTY = new OrdinarySurfaceArtV2(Map.of());
    static final Surface NONE = new Surface(null, -1, -1, -1, -1, 0, 0);
    private static ResourceManager owner;
    private static OrdinarySurfaceArtV2 current;

    private final Map<String, Surface> materials;

    private OrdinarySurfaceArtV2(Map<String, Surface> materials) {
        this.materials = Map.copyOf(materials);
    }

    static synchronized OrdinarySurfaceArtV2 get(ResourceManager manager) {
        if (manager == null) return EMPTY;
        if (manager == owner && current != null) return current;
        Map<String, Surface> result = new HashMap<>();
        load(manager, "core", result);
        load(manager, "compat", result);
        owner = manager;
        current = result.isEmpty() ? EMPTY : new OrdinarySurfaceArtV2(result);
        return current;
    }

    static synchronized void clear() {
        owner = null;
        current = null;
    }

    Surface forMaterial(String key, String identity) {
        if (identity != null && identity.indexOf(':') >= 0
                && !identity.startsWith("tetra:") && !identity.startsWith("blade_tetra:")) return NONE;
        String authoredKey = switch (key) {
            case "phantasmal_ingot" -> "ghost_ingot";
            case "apocalyptium_ingot" -> "apocalyptium";
            case "infinity_ingot" -> "infinity";
            case "cursed_ingot" -> "cursed_metal";
            case "dark_ingot" -> "dark_alloy";
            case "fiery_ingot" -> "fiery";
            case "ironwood_ingot" -> "ironwood";
            case "knightmetal_ingot" -> "knightmetal";
            case "steeleaf_ingot" -> "steeleaf";
            default -> key;
        };
        return materials.getOrDefault(authoredKey, NONE);
    }

    private static void load(ResourceManager manager, String name, Map<String, Surface> result) {
        var id = ResourceLocation.fromNamespaceAndPath("blade_tetra", "material_art_v2/" + name + ".json");
        try {
            // An invalid entry in an overriding resource pack leaves only that material on V1.
            var resource = manager.getResource(id);
            if (resource.isEmpty()) return;
            try (var reader = resource.get().openAsReader()) {
                var object = JsonParser.parseReader(reader).getAsJsonObject();
                for (var pair : object.entrySet()) {
                    String key = pair.getKey();
                    try { result.put(key, readSurface(key, pair.getValue().getAsJsonObject())); }
                    catch (RuntimeException invalid) {
                        LOGGER.warn("Ignoring invalid ordinary material art entry {} in {}", key, id);
                    }
                }
            }
        } catch (IOException | RuntimeException invalid) {
            LOGGER.warn("Ignoring invalid ordinary material art catalogue {}", id, invalid);
        }
    }

    static Surface readSurface(String key, JsonObject data) {
        var motif = Motif.valueOf(data.get("motif").getAsString());
        float scale = bounded(data, "scale", .5f, 2.5f);
        float relief = bounded(data, "relief", .05f, .55f);
        float bias = bounded(data, "bias", -.15f, .15f);
        return new Surface(makePattern(motif, scale, key.hashCode()), color(data, "dark"),
                color(data, "mid"), color(data, "light"), color(data, "accent"), relief, bias);
    }

    private static float bounded(JsonObject object, String key, float min, float max) {
        float value = object.get(key).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException("out of range: " + key);
        }
        return value;
    }

    private static int color(JsonObject object, String key) {
        if (!object.has(key)) return -1;
        String raw = object.get(key).getAsString();
        if (!raw.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("bad RGB: " + key);
        return Integer.parseInt(raw.substring(1), 16);
    }

    enum Part {
        BLADE(1f, 1f, 0f), SAYA(1.17f, .88f, .17f), GRIP(1.58f, .62f, .47f),
        GUARD(.89f, 1.19f, .27f), FITTING(.57f, 1.01f, .31f), FULLER(1.24f, .61f, .39f);

        final float along, across, offset;
        Part(float along, float across, float offset) {
            this.along = along;
            this.across = across;
            this.offset = offset;
        }
    }

    static final class Surface {
        private final byte[] pattern;
        private final int dark, mid, light, accent;
        private final float relief, bias;

        private Surface(byte[] pattern, int dark, int mid, int light, int accent, float relief, float bias) {
            this.pattern = pattern;
            this.dark = dark;
            this.mid = mid;
            this.light = light;
            this.accent = accent;
            this.relief = relief;
            this.bias = bias;
        }

        int referenceColor(int fallback) { return mid < 0 ? fallback : mid; }

        /** Use the authored alloy's pigment without borrowing its old texture motif. */
        Palette polishPigment(Palette foundation) {
            if (dark < 0 && mid < 0 && light < 0) return foundation;
            return new Palette(
                    dark < 0 ? foundation.shadow() : Palette.lerp(foundation.shadow(), dark, .57f),
                    mid < 0 ? foundation.mid() : Palette.lerp(foundation.mid(), mid, .73f),
                    light < 0 ? foundation.highlight() : Palette.lerp(foundation.highlight(), light, .62f));
        }

        int shade(int original, Part part, float u, float v) {
            if (pattern == null) return original;
            float grain = sample(part, u, v);
            float amount = relief * (part == Part.FITTING || part == Part.GUARD ? .72f : 1f);
            // Retain the existing silhouette light, temper line, and hardware shading.
            // Only broad material highlights and local valleys get authored color.
            float brightness = (Palette.channel(original, 16) * .30f + Palette.channel(original, 8) * .59f
                    + Palette.channel(original, 0) * .11f) / 255f;
            int value = Palette.scale(original, Math.max(.71f, 1f + bias * .4f + grain * amount * .42f));
            if (mid >= 0) value = Palette.lerp(value, mid, amount * .25f * (1f - Math.abs(grain)) * (.55f + brightness * .4f));
            if (grain < -.18f && dark >= 0) {
                value = Palette.lerp(value, dark, Math.min(.55f, -grain * amount * .81f));
            } else if (grain > .16f && light >= 0) {
                value = Palette.lerp(value, light, Math.min(.56f, grain * amount * .93f));
            }
            if (accent >= 0 && grain > .56f) {
                value = Palette.lerp(value, accent, Math.min(.36f, (grain - .56f) * amount * 1.15f));
            }
            return value;
        }

        float sample(Part part, float u, float v) {
            float su = u * part.along + part.offset, sv = v * part.across + part.offset * .6f;
            su = su - (float)Math.floor(su); sv = sv - (float)Math.floor(sv);
            int x = Math.min(MAP_WIDTH - 1, (int)(su * MAP_WIDTH));
            int y = Math.min(MAP_HEIGHT - 1, (int)(sv * MAP_HEIGHT));
            return pattern[y * MAP_WIDTH + x] / 127f;
        }
    }

    enum Motif {
        BRUSHED, POLISHED, HAMMERED, OXIDIZED, LAMINATED, CERAMIC, FRACTURED, GLASS, FACETED, PRISMATIC,
        OPEN_GRAIN, FINE_GRAIN, RING_GRAIN, END_GRAIN, FIBROUS, HYPHAE, BONE, INCANDESCENT, CIRCUIT, VEINED
    }

    private static byte[] makePattern(Motif motif, float scale, int seed) {
        byte[] out = new byte[MAP_WIDTH * MAP_HEIGHT];
        double phase = ((seed >>> 8) & 15) / 16.0;
        for (int y = 0; y < MAP_HEIGHT; y++) {
            for (int x = 0; x < MAP_WIDTH; x++) {
                double u = (x + .5) / MAP_WIDTH * scale, v = (y + .5) / MAP_HEIGHT * scale;
                double cell = noise((int)(u * 9), (int)(v * 7), seed);
                double varied = noise(x, y, seed) * .5 + .5;
                double broad = sin(u * 1.8 + v * 2.1 + phase);
                double g = switch (motif) {
                    case BRUSHED -> .59 * sin(v * 14 + .39 * sin(u * 2.8)) + broad * .23 + cell * .12;
                    case POLISHED -> 1.47 * ridge(.42 * u + v * 1.14 + phase, .25)
                            + .31 * ridge(.42 * u + v * 1.14 + phase + .24, .08) - .62;
                    case HAMMERED -> peen(u, v, 10, 7, seed) + .08 * broad;
                    case OXIDIZED -> peen(u, v, 8, 4, seed) * .55
                            - .67 * ridge(u * 2.7 - v * 1.3 + phase + cell * .24, .19) + .15;
                    case LAMINATED -> .58 * sin(v * 5.3 + .30 * sin(u * 2.6 + phase)) + .25 * sin(v * 13 + u * .3);
                    case CERAMIC -> .32 * sin(v * 3 + phase) + .42 * ridge(u * 3 + v * 2, .09)
                            - .45 * ridge(u * 3 - v * 4 + cell * .09, .065);
                    case FRACTURED -> .44 * cell + .46 * ridge(u * 5.2 - v * 2.4 + cell * .16, .12)
                            - .68 * ridge(v * 4.8 + u * 4.1 + cell * .33, .11);
                    case GLASS -> .88 * ridge(u * 2.7 + v * 4.1 + phase, .10)
                            - .52 * ridge(u * 3.0 - v * 4.4 + phase, .10) + .24 * broad;
                    case FACETED -> facets(u, v, 7, 4, .69) + cell * .19;
                    case PRISMATIC -> facets(u, v, 4, 4, 1.0) * .86
                            + .31 * ridge(u * 3 - v * 2 + phase, .14);
                    case OPEN_GRAIN -> .63 * sin(v * 8.5 + .4 * sin(u * 2.4))
                            - .39 * ridge(v * 14 - .24 * sin(u * 4) + phase, .17);
                    case FINE_GRAIN -> .32 * sin(v * 16 + .24 * sin(u * 2.1))
                            + .50 * sin(v * 6 - u * .43 + phase);
                    case RING_GRAIN -> .7 * sin(v * 9 + .63 * sin(u * 1.3) + phase)
                            + .23 * sin(u * 3.8 + v * 5.7);
                    case END_GRAIN -> .67 * sin(Math.hypot(u * .76 + .12, v * 1.12 + .20) * 12 + phase)
                            + .18 * broad;
                    case FIBROUS -> .49 * sin(v * 13 + .68 * sin(u * 2)) + .35 * sin(v * 9 - u * .60);
                    case HYPHAE -> .48 * sin(v * 9 + sin(u * 3.78)) + .39 * sin(u * 5.4 - v * 6.1);
                    case BONE -> .52 * sin(v * 3.22 + .16 * sin(u * 3)) - .67 * ridge(v * 7 + u * 4.4 + cell * .12, .063);
                    case INCANDESCENT -> .92 * ridge(u * 5.6 + v * 7.1 + .33 * sin(u * 2) + cell * .14, .14)
                            - .34 + .28 * broad;
                    case CIRCUIT -> (ridge(u * 8, .12) + ridge(v * 6, .10)) * (cell + 1.0) * .48 - .28 + .17 * broad;
                    case VEINED -> .91 * ridge(v * 6.2 + u * 2.3 + .47 * sin(u * 2.1 + phase), .105)
                            + .39 * ridge(v * 9 - u * 2.5 + .33 * sin(u * 3), .08) - .38;
                };
                double value = g + (varied - .5) * .13; // restrained pigment flecks, never the main pattern
                out[y * MAP_WIDTH + x] = (byte)Math.round(Math.max(-1, Math.min(1, value)) * 127);
            }
        }
        return out;
    }

    private static double facets(double u, double v, int cols, int rows, double tone) {
        double tx = fract(u * cols + .5 * (Math.floor(v * rows) % 2));
        double ty = fract(v * rows);
        double face = tx + ty;
        return (face > 1 ? .36 + tx * .32 : -.42 + ty * .52) * tone
                + (Math.abs(face - 1) < .11 ? .48 : 0);
    }

    private static double peen(double u, double v, int columns, int rows, int seed) {
        int row = (int)Math.floor(v * rows), col = (int)Math.floor(u * columns + (row & 1) * .5);
        double shift = noise(col, row, seed) * .18;
        double a = fract(u * columns + (row & 1) * .5) - .5 + shift;
        double b = fract(v * rows) - .5;
        double circle = a * a + b * b;
        return circle < .18 ? a * -1.9 + Math.abs(b) * .32 : -circle * .6;
    }

    private static double sin(double t) { return Math.sin(t * 2 * Math.PI); }
    private static double fract(double v) { return v - Math.floor(v); }
    private static double ridge(double t, double width) {
        return Math.max(0, 1 - Math.abs(fract(t) - .5) / width);
    }
    private static double noise(int x, int y, int seed) {
        int z = x * 0x45d9f3b ^ y * 0x119de1f3 ^ seed;
        z = (z ^ z >>> 16) * 0x45d9f3b;
        return ((z ^ z >>> 16) & 0xffff) / 32767.5 - 1;
    }
}
