package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Stock and fish occupy the top left; named textures have their own GL_REPEAT borders. */
record SealedAtlas(int width, int height, Map<ResourceLocation, Tile> tiles) {
    private static final int MAX_SIDE = 4096;
    // SlashBlade Face biases UVs by 0.0005; protect even a constant edge UV plus bilinear filtering.
    static final int BORDER = (int) Math.ceil(MAX_SIDE * .0005 + .5);

    record Tile(int width, int height, int x, int y) {}

    static SealedAtlas pack(int usedWidth, int usedHeight, Map<ResourceLocation, NativeImage> textures)
            throws IOException {
        // Keep the original row layout where possible. Retry wrapping below stock if
        // gutters would otherwise push an existing high-resolution bake out of budget.
        for (int wrap = textures.size(); wrap >= 0; wrap--) {
            var tiles = new LinkedHashMap<ResourceLocation, Tile>();
            int x = usedWidth, y = 0, width = usedWidth, height = usedHeight;
            for (var entry : textures.entrySet()) {
                var src = entry.getValue();
                if (src.getWidth() > 2048 || src.getHeight() > 2048)
                    throw new IOException("Source atlas exceeds 2048 pixels: " + entry.getKey());
                if (tiles.size() == wrap) {
                    x = 0;
                    y = height;
                }
                tiles.put(entry.getKey(), new Tile(src.getWidth(), src.getHeight(), x + BORDER, y + BORDER));
                x += src.getWidth() + 2 * BORDER;
                width = Math.max(width, x);
                height = Math.max(height, y + src.getHeight() + 2 * BORDER);
            }
            if (width <= MAX_SIDE && height <= MAX_SIDE && (long) width * height <= 8_388_608L)
                return new SealedAtlas(width, height, Map.copyOf(tiles));
        }
        throw new IOException("Sealed atlas exceeds 4096 pixels per side or 8 Mi pixels; reduce source resolution: "
                + textures.keySet());
    }

    void copyNamed(NativeImage dst, Map<ResourceLocation, NativeImage> textures) {
        textures.forEach((id, src) -> {
            var tile = tiles.get(id);
            for (int y = -BORDER; y < tile.height + BORDER; y++) {
                int row = Math.floorMod(y, tile.height);
                for (int x = -BORDER; x < tile.width + BORDER; x++) {
                    dst.setPixelRGBA(tile.x + x, tile.y + y, src.getPixelRGBA(Math.floorMod(x, tile.width), row));
                }
            }
        });
    }
}
