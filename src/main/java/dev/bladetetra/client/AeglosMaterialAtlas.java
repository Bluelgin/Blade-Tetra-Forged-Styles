package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.client.MaterialTextureStyleEngine.MaterialStyle;
import dev.bladetetra.client.MaterialTextureStyleEngine.Palette;
import dev.bladetetra.visual.MaterialAppearance;
import dev.bladetetra.visual.TsukaWrapColor;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

import dev.bladetetra.client.AeglosBladeRenderer.Form;

import static dev.bladetetra.client.MaterialTextureManager.*;
import static dev.bladetetra.client.MaterialTextureStyleEngine.componentStyle;

/** One authored, masked atlas for all seven projections. Black or unknown role IDs are never recolored. */
public final class AeglosMaterialAtlas {
    // NativeImage reads PNG as ABGR; a red role in the PNG is the low byte in memory.
    private static final int BLADE = 0x0000FF, SAYA = 0x00FF00, WRAP = 0xFF0000, GUARD = 0x00FFFF;
    private static ResourceManager owner;
    private static final Map<Form, Template> TEMPLATES = new EnumMap<>(Form.class);

    /** Bake the same atlas as the live renderer for previews/export. Caller owns the returned image. */
    public static NativeImage bake(ItemStack stack, ResourceManager resources) throws IOException {
        return bake(Form.AEGLOS, Surfaces.from(MaterialAppearance.fromStack(stack)), resources);
    }

    static synchronized NativeImage bake(Form form, Surfaces surfaces, ResourceManager resources) throws IOException {
        if (resources != owner) {
            TEMPLATES.clear();
            owner = resources;
        }
        var template = TEMPLATES.get(form);
        if (template == null) {
            template = read(form, resources);
            TEMPLATES.put(form, template);
        }
        return template.paint(surfaces.finishes());
    }

    static synchronized void clear() {
        owner = null;
        TEMPLATES.clear();
    }

    record Surfaces(String blade, String saya, String tsuba, String wrap) {
        static Surfaces from(MaterialAppearance appearance) {
            return new Surfaces(appearance.blade(), appearance.saya(), appearance.tsuba(), appearance.tsukaWrapColor());
        }

        String cacheKey(long revision) {
            return cacheKey(Form.AEGLOS, revision);
        }

        String cacheKey(Form form, long revision) {
            return form.name + "_v1|" + blade + "|" + saya + "|" + tsuba + "|" + wrap + "|" + revision;
        }

        Finishes finishes() {
            return new Finishes(componentStyle(blade, 0xD9AD4F), componentStyle(saya, 0x9D6635),
                    componentStyle(tsuba, 0xB17A31), TsukaWrapColor.dye(wrap));
        }
    }

    record Finishes(MaterialStyle blade, MaterialStyle saya, MaterialStyle guard, DyeColor wrap) {
        int paint(int original, int mask, float length, float acrossFace, int x, int y) {
            int role = mask & 0xFFFFFF;
            if (role == 0 || alpha(mask) == 0 || alpha(original) == 0 || (role == WRAP && wrap == null)) return original;
            int rgb = red(original) << 16 | green(original) << 8 | blue(original);
            int luma = (30 * red(original) + 59 * green(original) + 11 * blue(original)) / 100;
            int material;
            float strength = alpha(mask) / 255f;
            switch (role) {
                case BLADE -> {
                    // A single longitudinal coordinate for all blade segments, not a pattern reset at each gap.
                    float tone = clamp(.50f + (luma - 173) / 153f);
                    material = blade.sampleBlade(tone, 1 + 62 * length, 1 + 30 * acrossFace);
                }
                case SAYA -> {
                    // The authored black lacquer is dark on purpose. Sample its relief, not its absolute value:
                    // multiplying an actual birch/white by black would hide the player's material completely.
                    float tone = clamp(.54f + (luma - 36) / 116f);
                    material = Palette.scale(saya.sample(tone, y / 2, x / 2), .74f);
                }
                case WRAP -> {
                    float weave = clamp(.68f + (luma - 48) / 103f);
                    material = Palette.scale(MaterialTextureComponentPainter.shadeDye(wrap, weave), .84f);
                }
                case GUARD -> {
                    float tone = clamp(.50f + (luma - 130) / 145f);
                    material = guard.sample(tone, y / 2, x / 2);
                    strength *= .68f; // Only the solid guard's inner face. The floating ring is never in this role.
                }
                default -> { return original; }
            }
            return abgr(alpha(original), Palette.lerp(rgb, material, strength));
        }
    }

    private static float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }

    private static Template read(Form form, ResourceManager resources) throws IOException {
        try (var baseIn = resources.getResourceOrThrow(form.asset(".png")).open(); var base = NativeImage.read(baseIn);
             var maskIn = resources.getResourceOrThrow(form.asset("_mask.png")).open(); var mask = NativeImage.read(maskIn)) {
            int w = base.getWidth(), h = base.getHeight();
            if (w != mask.getWidth() || h != mask.getHeight() || w != h || w < 4 || w > 1024) {
                throw new IOException("Incompatible fixed art and role mask dimensions for " + form.name);
            }
            int[] pixels = new int[w * h], roles = new int[w * h];
            int minX = w, maxX = -1, minY = h, maxY = -1, present = 0;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int i = y * w + x;
                pixels[i] = base.getPixelRGBA(x, y);
                roles[i] = mask.getPixelRGBA(x, y);
                if (alpha(roles[i]) == 0 || alpha(pixels[i]) == 0) continue;
                switch (roles[i] & 0xFFFFFF) {
                    case BLADE -> {
                        present |= 1;
                        minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                    }
                    case SAYA -> present |= 2;
                    case WRAP -> present |= 4;
                    case GUARD -> present |= 8;
                    case 0 -> present |= 16;
                }
            }
            if (present != 31 || minX >= maxX || minY >= maxY) throw new IOException("Incomplete surface mask for " + form.name);
            return new Template(w, h, pixels, roles, minX, maxX, minY, maxY);
        }
    }

    private record Template(int width, int height, int[] pixels, int[] roles, int left, int right, int top, int bottom) {
        NativeImage paint(Finishes finishes) {
            var image = new NativeImage(width, height, false);
            try {
                for (int y = 0; y < height; y++) {
                    float length = clamp((y - top) / (float) (bottom - top));
                    for (int x = 0; x < width; x++) {
                        int i = y * width + x;
                        float across = clamp((x - left) / (float) (right - left));
                        image.setPixelRGBA(x, y, finishes.paint(pixels[i], roles[i], length, across, x, y));
                    }
                }
                return image;
            } catch (RuntimeException failure) {
                image.close();
                throw failure;
            }
        }
    }

    private AeglosMaterialAtlas() {}
}
