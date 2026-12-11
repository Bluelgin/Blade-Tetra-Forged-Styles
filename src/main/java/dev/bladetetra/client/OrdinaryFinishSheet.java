package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.function.IntBinaryOperator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/** Small indexed value studies for the ordinary modular model only. Samples are integers, never GPU textures. */
final class OrdinaryFinishSheet {
    enum Tile { BRUSHED, LAMINATED, FACETED, WOOD, HYPHAE, STONE, BONE, GUARD, WEAVE }
    static final int STEPS = 9;
    private static final int WIDTH = 128, TILE_HEIGHT = 32;
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            "blade_tetra", "textures/material/ordinary_finish_index.png");
    private static final Logger LOGGER = LogUtils.getLogger();
    static final OrdinaryFinishSheet EMPTY = new OrdinaryFinishSheet(new byte[0]);
    private static ResourceManager owner;
    private static OrdinaryFinishSheet current;
    private final byte[] grid;
    private final boolean completeWeave;

    private OrdinaryFinishSheet(byte[] grid) {
        this.grid = grid;
        int start = Tile.WEAVE.ordinal() * TILE_HEIGHT * WIDTH;
        boolean complete = grid.length >= start + TILE_HEIGHT * WIDTH;
        for (int i = start; complete && i < start + TILE_HEIGHT * WIDTH; i++) complete = grid[i] >= 0;
        this.completeWeave = complete;
    }

    boolean hasCompleteWeave() { return completeWeave; }

    static synchronized OrdinaryFinishSheet get(ResourceManager resources) {
        if (resources == null) return EMPTY;
        if (resources == owner && current != null) return current;
        owner = resources;
        try (var in = resources.getResourceOrThrow(ID).open(); var img = NativeImage.read(in)) {
            current = decode(img.getWidth(), img.getHeight(), img::getPixelRGBA);
            if (current == EMPTY) LOGGER.warn("Ignoring incompatible ordinary material study {}", ID);
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("Ordinary finish sheet unavailable; retaining existing material art: {}", ID, ex);
            current = EMPTY;
        }
        return current;
    }

    static synchronized void clear() { owner = null; current = null; }

    // NativeImage returns ABGR: low byte is red; an intentionally transparent texel preserves original art.
    static OrdinaryFinishSheet decode(int width, int height, IntBinaryOperator pixels) {
        if (width != WIDTH || height != TILE_HEIGHT * Tile.values().length) return EMPTY;
        byte[] data = new byte[width*height];
        for (int y=0; y<height; y++) for (int x=0; x<width; x++) {
            int p = pixels.applyAsInt(x,y);
            data[y*width+x] = (byte) ((p >>> 24) == 0 ? -1 : ((p & 255) * (STEPS-1) + 127) / 255);
        }
        return new OrdinaryFinishSheet(data);
    }

    int tone(Tile tile, float along, float across) {
        if (grid.length == 0) return -1;
        int x = Math.max(0, Math.min(WIDTH-1, (int)(along*WIDTH)));
        int y = Math.max(0, Math.min(TILE_HEIGHT-1, (int)(across*TILE_HEIGHT)));
        return grid[(tile.ordinal()*TILE_HEIGHT+y)*WIDTH+x];
    }
}
