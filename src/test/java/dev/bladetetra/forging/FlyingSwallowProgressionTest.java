package dev.bladetetra.forging;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import se.mickelus.tetra.blocks.scroll.ScrollData;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlyingSwallowProgressionTest {
    @Test
    void basicShapelessRecipeProducesAnUnlockableNativeScroll() throws Exception {
        var recipe = resource("/data/blade_tetra/recipes/flying_swallow_scroll.json");
        assertEquals("minecraft:crafting_shapeless", recipe.get("type").getAsString());
        var ingredients = recipe.getAsJsonArray("ingredients");
        assertEquals(4, ingredients.size());
        assertEquals(Set.of("minecraft:paper", "minecraft:feather", "minecraft:string", "minecraft:ink_sac"),
                StreamSupport.stream(ingredients.spliterator(), false).map(JsonElement::getAsJsonObject)
                        .map(e -> e.get("item").getAsString()).collect(Collectors.toSet()));
        var result = recipe.getAsJsonObject("result");
        assertEquals("tetra:scroll_rolled", result.get("item").getAsString());
        var decoded = ScrollData.read(TagParser.parseTag(result.get("nbt").getAsString()).getCompound("BlockEntityTag"));
        assertEquals(1, decoded.length);
        assertEquals("blade_tetra.flying_swallow", decoded[0].key);
        assertEquals(List.of(new ResourceLocation("tetra", "slashblade/technique/flying_swallow")), decoded[0].schematics);
    }

    @Test
    void inscriptionCanUseAFeatherAndStoneHammerWithoutLosingTheOldIngredient() throws Exception {
        var schematic = resource("/data/tetra/schematics/slashblade/technique/flying_swallow.json");
        var outcome = schematic.getAsJsonArray("outcomes").get(0).getAsJsonObject();
        var materials = outcome.getAsJsonObject("material").getAsJsonArray("items");
        var items = StreamSupport.stream(materials.spliterator(), false)
                .map(JsonElement::getAsString).collect(Collectors.toSet());
        assertTrue(items.containsAll(Set.of("minecraft:feather", "minecraft:phantom_membrane")));
        assertEquals("minecraft:wood", outcome.getAsJsonObject("requiredTools").get("hammer_dig").getAsString());
        assertEquals(1, outcome.getAsJsonObject("improvements").get(ForgingImprovements.TECHNIQUE_FLYING_SWALLOW).getAsInt());
    }

    private static JsonObject resource(String path) throws Exception {
        try (var stream = FlyingSwallowProgressionTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
