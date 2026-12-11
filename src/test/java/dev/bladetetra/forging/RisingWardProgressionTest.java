package dev.bladetetra.forging;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import se.mickelus.tetra.blocks.scroll.ScrollData;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RisingWardProgressionTest {
    @Test
    void scrollAndInscriptionUseTheSameExclusiveNativeTechnique() throws Exception {
        JsonObject scroll = read("/data/blade_tetra/recipes/rising_ward_scroll.json");
        assertEquals("minecraft:crafting_shapeless", scroll.get("type").getAsString());
        var result = scroll.getAsJsonObject("result");
        assertEquals("tetra:scroll_rolled", result.get("item").getAsString());
        var decoded = ScrollData.read(TagParser.parseTag(result.get("nbt").getAsString()).getCompound("BlockEntityTag"));
        assertEquals(1, decoded.length);
        assertEquals(List.of(new ResourceLocation("tetra", "slashblade/technique/rising_ward")), decoded[0].schematics);
        assertEquals("blade_tetra.rising_ward", decoded[0].key);

        JsonObject schematic = read("/data/tetra/schematics/slashblade/technique/rising_ward.json");
        var lock = schematic.getAsJsonObject("requirement").getAsJsonArray("requirements").get(0).getAsJsonObject();
        assertEquals(decoded[0].schematics.get(0).toString(), lock.get("key").getAsString());
        var outcome = schematic.getAsJsonArray("outcomes").get(0).getAsJsonObject();
        assertEquals(1, outcome.getAsJsonObject("improvements").get(ForgingImprovements.TECHNIQUE_RISING_WARD).getAsInt());
        assertEquals("minecraft:wood", outcome.getAsJsonObject("requiredTools").get("hammer_dig").getAsString());
        assertEquals("minecraft:iron_nugget", outcome.getAsJsonObject("material").getAsJsonArray("items").get(0).getAsString());
        try (var stream = getClass().getResourceAsStream("/data/tetra/improvements/slashblade/blade/techniques.json")) {
            assertNotNull(stream);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var entries = JsonParser.parseReader(reader).getAsJsonArray();
                int matches = 0;
                for (var entry : entries) {
                    var improvement = entry.getAsJsonObject();
                    if (!ForgingImprovements.TECHNIQUE_RISING_WARD.equals(improvement.get("key").getAsString())) continue;
                    matches++;
                    assertEquals("blade_tetra/blade_technique", improvement.get("group").getAsString());
                }
                assertEquals(1, matches);
            }
        }
    }

    private JsonObject read(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
