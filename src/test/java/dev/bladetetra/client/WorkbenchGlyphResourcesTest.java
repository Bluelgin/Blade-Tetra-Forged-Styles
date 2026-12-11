package dev.bladetetra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Tetra's menu/overlay renderer reads 8x8 minor glyphs and 16x16 major/improvement glyphs. */
class WorkbenchGlyphResourcesTest {
    private static final Path ROOT = Path.of("src/main/resources");
    private static final Path DATA = ROOT.resolve("data/tetra");
    private static final String OWN = "blade_tetra:textures/gui/workbench_parts.png";

    private static final String TECHNIQUE_ART = "blade_tetra:textures/gui/technique_glyphs.png";
    private static final List<String> TECHNIQUES = List.of("flying_swallow", "rising_ward", "torch_cast", "quiet_draw");

    @Test void ordinaryAndAdvancedSchematicsHaveVisiblePackedGlyphs() throws IOException {
        var sheet = ImageIO.read(ROOT.resolve("assets").resolve(OWN.replace(':', '/')).toFile());
        assertEquals(256, sheet.getWidth());
        assertEquals(256, sheet.getHeight());
        var techniques = ImageIO.read(ROOT.resolve("assets").resolve(TECHNIQUE_ART.replace(':', '/')).toFile());
        assertEquals(256, techniques.getWidth());
        assertEquals(256, techniques.getHeight());
        var techniqueTiles = new HashSet<Integer>();
        int changed = 0;
        try (var paths = Files.walk(DATA.resolve("schematics/slashblade"))) {
            for (Path path : paths.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject recipe = json(path);
                assertTrue(recipe.has("glyph"), path.toString());
                JsonObject glyph = recipe.getAsJsonObject("glyph");
                if (glyph.get("textureLocation").getAsString().equals(OWN)) {
                    checkCrop(sheet, glyph, recipe.get("displayType").getAsString().equals("minor") ? 8 : 16, path);
                    changed++;
                } else if (TECHNIQUE_ART.equals(glyph.get("textureLocation").getAsString())) {
                    var name = path.getFileName().toString().replace(".json", "");
                    assertTrue(TECHNIQUES.contains(name), path.toString());
                    assertEquals("improvement", recipe.get("displayType").getAsString(), path.toString());
                    checkCrop(techniques, glyph, 16, path);
                    assertFalse(glyph.has("tint"), path.toString());
                    assertTrue(techniqueTiles.add(glyph.get("textureX").getAsInt()), path.toString());
                    changed++;
                } else {
                    String name = path.getFileName().toString();
                    assertTrue(name.startsWith("fish_") || name.startsWith("custom_style_"), path.toString());
                    assertTrue(glyph.get("textureLocation").getAsString().startsWith("blade_tetra:"), path.toString());
                }
            }
        }
        assertTrue(changed >= 99);
        assertEquals(TECHNIQUES.size(), techniqueTiles.size());
    }

    @Test void installedGlyphsAreVisibleAndOrdinaryPartsDoNotShareSilhouettes() throws IOException {
        var sheet = ImageIO.read(ROOT.resolve("assets").resolve(OWN.replace(':', '/')).toFile());
        try (var paths = Files.walk(DATA.resolve("modules/slashblade"))) {
            for (Path path : paths.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject module = json(path);
                if (module.get("type").getAsString().equals("blade_tetra:native_sword_socket")) continue;
                int size = module.get("type").getAsString().equals("tetra:basic_major_module") ? 16 : 8;
                JsonArray variants = module.getAsJsonArray("variants");
                for (var entry : variants) {
                    JsonObject variant = entry.getAsJsonObject();
                    JsonObject glyph = variant.has("extract") && variant.getAsJsonObject("extract").has("glyph")
                            ? variant.getAsJsonObject("extract").getAsJsonObject("glyph")
                            : variant.getAsJsonObject("glyph");
                    assertNotNull(glyph, path.toString());
                    if (OWN.equals(glyph.get("textureLocation").getAsString())) {
                        checkCrop(sheet, glyph, size, path);
                    } else {
                        String name = path.getFileName().toString();
                        assertTrue(name.startsWith("fish_") || name.startsWith("custom_"), path.toString());
                        assertTrue(glyph.get("textureLocation").getAsString().startsWith("blade_tetra:"), path.toString());
                    }
                }
            }
        }
        for (List<String> family : List.of(
                List.of("katana_blade", "nodachi_blade", "orthodox_blade", "wakizashi_blade"),
                List.of("wrapped_tsuka", "stable_tsuka", "swift_tsuka"),
                List.of("basic_saya", "quickdraw_saya", "spirit_saya"),
                List.of("simple_tsuba", "guard_tsuba", "light_tsuba", "remove_tsuba"),
                List.of("basic_habaki", "precision_habaki", "reinforced_habaki"),
                List.of("simple_kashira", "light_kashira", "heavy_kashira"),
                List.of("lightweight_fuller", "reinforced_fuller"))) {
            var silhouettes = new HashSet<List<Boolean>>();
            for (String name : family) {
                var path = DATA.resolve("schematics/slashblade/" + name + ".json");
                var recipe = json(path);
                int size = recipe.get("displayType").getAsString().equals("minor") ? 8 : 16;
                var icon = recipe.getAsJsonObject("glyph");
                int x = icon.get("textureX").getAsInt(), y = icon.get("textureY").getAsInt();
                var outline = new ArrayList<Boolean>(size * size);
                for (int dy = 0; dy < size; dy++) {
                    for (int dx = 0; dx < size; dx++) outline.add((sheet.getRGB(x + dx, y + dy) >>> 24) >= 128);
                }
                assertTrue(silhouettes.add(outline), "Identical visible shape in " + family + ": " + name);
            }
        }
    }

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static void checkCrop(BufferedImage sheet, JsonObject glyph, int size, Path path) {
        int x = glyph.get("textureX").getAsInt(), y = glyph.get("textureY").getAsInt();
        assertTrue(x > 0 && y > 0 && x + size < sheet.getWidth() && y + size < sheet.getHeight(), path.toString());
        var tile = sheet.getSubimage(x, y, size, size);
        int solid = 0, transparent = 0;
        for (int iy = 0; iy < size; iy++) {
            for (int ix = 0; ix < size; ix++) {
                int alpha = tile.getRGB(ix, iy) >>> 24;
                if (alpha >= 128) solid++;
                if (alpha == 0) transparent++;
            }
        }
        assertTrue(solid >= (size == 8 ? 4 : 8) && transparent > 0, path.toString());
        for (int i = -1; i <= size; i++) {
            assertEquals(0, sheet.getRGB(x + i, y - 1) >>> 24, "top gutter " + path);
            assertEquals(0, sheet.getRGB(x + i, y + size) >>> 24, "bottom gutter " + path);
        }
        for (int i = 0; i < size; i++) {
            assertEquals(0, sheet.getRGB(x - 1, y + i) >>> 24, "left gutter " + path);
            assertEquals(0, sheet.getRGB(x + size, y + i) >>> 24, "right gutter " + path);
        }
    }
}
