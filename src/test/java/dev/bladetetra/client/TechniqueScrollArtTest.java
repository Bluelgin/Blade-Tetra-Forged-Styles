package dev.bladetetra.client;

import com.google.gson.JsonParser;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TechniqueScrollArtTest {
    private static final String[] SLUGS = {"flying_swallow", "rising_ward", "torch_cast", "quiet_draw"};

    @Test
    void coversKeepEachNativeMaterialAndBindingAndAddOnlyASmallDecal() throws Exception {
        var assets = Path.of("src/main/resources/assets/blade_tetra");
        var silhouettes = new HashSet<String>();
        for (String slug : SLUGS) {
            for (String suffix : new String[]{"", "_blue", "_dark"}) {
                var model = JsonParser.parseString(Files.readString(
                        assets.resolve("models/item/technique_scroll/" + slug + suffix + ".json"))).getAsJsonObject();
                assertEquals("minecraft:item/generated", model.get("parent").getAsString());
                var layers = model.getAsJsonObject("textures");
                assertEquals("tetra:item/scroll" + suffix, layers.get("layer0").getAsString());
                assertEquals("tetra:item/scroll_binding", layers.get("layer1").getAsString());
                assertEquals("blade_tetra:item/technique_scroll/" + slug, layers.get("layer2").getAsString());
                if (suffix.isEmpty()) {
                    var overrides = model.getAsJsonArray("overrides");
                    assertEquals(2, overrides.size());
                    for (int i = 0; i < 2; i++) {
                        var entry = overrides.get(i).getAsJsonObject();
                        assertEquals(i + 1, entry.getAsJsonObject("predicate").get("tetra:scroll_mat").getAsInt());
                        assertEquals("blade_tetra:item/technique_scroll/" + slug + (i == 0 ? "_blue" : "_dark"),
                                entry.get("model").getAsString());
                    }
                }
            }
            var decal = ImageIO.read(assets.resolve("textures/item/technique_scroll/" + slug + ".png").toFile());
            assertEquals(16, decal.getWidth());
            assertEquals(16, decal.getHeight());
            StringBuilder outline = new StringBuilder(256);
            int marked = 0;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean visible = (decal.getRGB(x, y) >>> 24) > 0;
                    outline.append(visible ? '1' : '0');
                    if (visible) marked++;
                }
            }
            assertTrue(marked >= 5 && marked <= 42, "Decal should leave most of the Tetra roll alone: " + slug);
            assertTrue(silhouettes.add(outline.toString()), slug);
        }
    }

    private static String entry(String key, String unlock) {
        return "{key:\"" + key + "\",schematics:[\"" + unlock + "\"]}";
    }

    @Test
    void matchesExistingFourScrollsWithoutChangingTheirData() throws Exception {
        for (String slug : SLUGS) {
            var stackData = TagParser.parseTag("{BlockEntityTag:{data:["
                    + entry("blade_tetra." + slug, "tetra:slashblade/technique/" + slug) + "]}}");
            var original = stackData.copy();
            assertEquals(slug, TechniqueScrollArt.select(stackData));
            assertEquals(original, stackData);
        }
    }

    @Test
    void unrelatedLegacyMalformedAndCompositeScrollsRetainTheirOriginalAppearance() throws Exception {
        String active = entry("blade_tetra.quiet_draw", "tetra:slashblade/technique/quiet_draw");
        for (String data : new String[]{
                entry("blade_tetra.wind_cut", "tetra:slashblade/technique/wind_cut"),
                entry("addon.quiet_draw", "tetra:slashblade/technique/quiet_draw"),
                entry("blade_tetra.quiet_draw", "addon:quiet_draw"),
                active + "," + active,
                "{key:\"blade_tetra.quiet_draw\",schematics:[42]}",
                "{}"
        }) {
            assertNull(TechniqueScrollArt.select(TagParser.parseTag("{BlockEntityTag:{data:[" + data + "]}}")));
        }
        assertNull(TechniqueScrollArt.select(TagParser.parseTag("{}")));
        assertNull(TechniqueScrollArt.select(null));
    }
}
