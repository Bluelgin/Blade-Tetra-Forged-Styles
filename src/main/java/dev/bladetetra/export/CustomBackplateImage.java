package dev.bladetetra.export;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.client.NamedBackplateExportSource;
import dev.bladetetra.client.MaterialTextureManager;
import dev.bladetetra.forging.NamedBackplate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Client-only source of a static, portable durability portrait; never stored in item NBT. */
final class CustomBackplateImage {
    private static final int SIZE = 256;
    // Leave the inner rim of durability_filled.obj clear.
    private static final double DIAMOND_RADIUS = SIZE * 0.47;

    enum Mode { ORIGINAL, REPLACE, OVERLAY }
    record Selection(Mode mode, String filename) {
        Selection {
            if (mode == null) throw new IllegalArgumentException("Missing backplate mode");
            if (filename == null || filename.length() > 1024) throw new IllegalArgumentException("Invalid picture path");
        }
        static Selection original() { return new Selection(Mode.ORIGINAL, ""); }
    }
    record Artwork(byte[] png, ExportResourceEvidence evidence) {}

    static Artwork bake(String modId, Selection selection, ItemStack blade, ResourceManager resources)
            throws IOException {
        if (selection == null) selection = Selection.original();
        boolean named = NamedBackplate.sourceId(blade) != null;
        BufferedImage custom = selection.mode() == Mode.ORIGINAL ? null
                : cropPortrait(decodeUserImage(selection.filename()));
        try (NativeImage original = selection.mode() == Mode.REPLACE ? null
                : named ? NamedBackplateExportSource.bake(blade, resources)
                        : MaterialTextureManager.bakeMaterialBackplate(blade, resources);
             NativeImage result = new NativeImage(SIZE, SIZE, true)) {
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int base = original == null ? 0 : original.getPixelRGBA(
                        x * original.getWidth() / SIZE, y * original.getHeight() / SIZE);
                int top = custom == null ? 0 : toAbgr(custom.getRGB(x, y));
                result.setPixelRGBA(x, y, over(base, top));
            }
            byte[] png = result.asByteArray();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(modId, "model/sealed_backplate.png");
            var evidence = new ExportResourceEvidence(id, "sealed-backplate",
                    "bt_export_artwork", "1", BladeExportArchive.hash(png),
                    selection.mode() == Mode.ORIGINAL ? ExportResourceEvidence.GENERATED
                            : "Local artwork; rights must be verified by its user",
                    true);
            return new Artwork(png, evidence);
        }
    }

    static byte[] readLogo(String filename) throws IOException {
        if (filename.isBlank()) return new byte[0];
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".png")) throw new IOException("Choose a PNG logo");
        try (NativeImage logo = fitLogo(decodeUserImage(filename))) {
            return logo.asByteArray();
        }
    }

    private static BufferedImage decodeUserImage(String filename) throws IOException {
        if (filename == null || filename.isBlank()) throw new IOException("Choose a PNG or JPG portrait first");
        Path path = Path.of(filename).toRealPath();
        if (!Files.isRegularFile(path) || Files.size(path) > 4 * 1024 * 1024) {
            throw new IOException("Picture must be a regular file of at most 4 MiB");
        }
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".png") && !name.endsWith(".jpg") && !name.endsWith(".jpeg")) {
            throw new IOException("Only PNG and JPEG portraits are supported");
        }
        byte[] bytes;
        try (var input = Files.newInputStream(path)) {
            bytes = input.readNBytes(4 * 1024 * 1024 + 1);
        }
        if (bytes.length > 4 * 1024 * 1024)
            throw new IOException("Picture grew beyond the 4 MiB input limit");
        BufferedImage image;
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IOException("Cannot open image decoder");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported PNG or JPEG encoding");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(name.endsWith(".png") ? format.equals("png") : format.equals("jpeg"))) {
                    throw new IOException("Picture contents do not match its PNG or JPEG extension");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 2048 || height > 2048) {
                    throw new IOException("Picture dimensions must be between 1 and 2048 pixels");
                }
                image = reader.read(0);
                if (image == null) throw new IOException("Image decoder returned no pixels");
            } finally {
                reader.dispose();
            }
        }
        return image;
    }

    static BufferedImage cropPortrait(BufferedImage image) {
        int left = 0, top = 0, right = image.getWidth() - 1, bottom = image.getHeight() - 1;
        BufferedImage portrait = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        if (image.getColorModel().hasAlpha()) {
            left = image.getWidth();
            top = image.getHeight();
            right = bottom = -1;
            int[] row = new int[image.getWidth()];
            for (int y = 0; y < image.getHeight(); y++) {
                image.getRGB(0, y, row.length, 1, row, 0, row.length);
                for (int x = 0; x < row.length; x++) {
                    if ((row[x] >>> 24) == 0) continue;
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = y;
                }
            }
            if (right < left) return portrait;
        }
        double centerX = (left + right + 1) * 0.5;
        double centerY = (top + bottom + 1) * 0.5;
        int side = Math.min(right - left + 1, bottom - top + 1);
        double step = side / (2 * DIAMOND_RADIUS);
        for (int y = 0; y < SIZE; y++) {
            double dy = y + 0.5 - SIZE * 0.5;
            int sourceY = (int) (centerY + dy * step);
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - SIZE * 0.5;
                if (Math.abs(dx) + Math.abs(dy) > DIAMOND_RADIUS) continue;
                int sourceX = (int) (centerX + dx * step);
                portrait.setRGB(x, y, image.getRGB(sourceX, sourceY));
            }
        }
        return portrait;
    }

    private static NativeImage fitLogo(BufferedImage image) {
        NativeImage normalized = new NativeImage(SIZE, SIZE, true);
        // Letterbox while preserving the aspect ratio; PNG transparency is retained.
        double ratio = (double) SIZE / Math.max(image.getWidth(), image.getHeight());
        int w = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int h = Math.max(1, (int) Math.round(image.getHeight() * ratio));
        int left = (SIZE - w) / 2, top = (SIZE - h) / 2;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int argb = image.getRGB(Math.min(image.getWidth() - 1, x * image.getWidth() / w),
                    Math.min(image.getHeight() - 1, y * image.getHeight() / h));
            normalized.setPixelRGBA(left + x, top + y, toAbgr(argb));
        }
        return normalized;
    }

    private static int toAbgr(int argb) {
        return (argb & 0xff00ff00) | ((argb & 0x00ff0000) >>> 16) | ((argb & 0x000000ff) << 16);
    }

    private static int over(int base, int top) {
        int a = top >>> 24;
        if (a == 255) return top;
        if (a == 0) return base;
        int underAlpha = base >>> 24;
        int total = a * 255 + underAlpha * (255 - a);
        if (total == 0) return 0;
        int out = (total + 127) / 255;
        int r = channel(top, 0) * a * 255 + channel(base, 0) * underAlpha * (255 - a);
        int g = channel(top, 8) * a * 255 + channel(base, 8) * underAlpha * (255 - a);
        int b = channel(top, 16) * a * 255 + channel(base, 16) * underAlpha * (255 - a);
        return out << 24 | (b / total) << 16 | (g / total) << 8 | r / total;
    }
    private static int channel(int color, int shift) { return (color >>> shift) & 255; }
    private CustomBackplateImage() {}
}
