package dev.bladetetra.visual;

import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import se.mickelus.tetra.module.data.MaterialColors;
import se.mickelus.tetra.module.data.MaterialData;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MaterialSlotIdentityTest {
    @Test
    void readsTetraVariantWithoutChangingSavedTagOrLosingItsNamespace() {
        var tag = new CompoundTag();
        put(tag, ModularSlashBladeItem.BLADE_SLOT, "slashblade/katana_blade", "katana_blade/first:metal/steel");
        put(tag, ModularSlashBladeItem.TSUBA_SLOT, "slashblade/simple_tsuba", "simple_tsuba/second:metal/steel");
        put(tag, ModularSlashBladeItem.SAYA_SLOT, "slashblade/basic_saya", "basic_saya/oak");
        var snapshot = tag.copy();
        var ids = MaterialAppearance.MaterialIds.fromTag(tag);
        assertEquals("first:metal/steel", ids.blade());
        assertEquals("second:metal/steel", ids.tsuba());
        assertEquals(ids.blade(), ids.fuller()); // absent metal fittings inherit the entire source ID
        assertEquals(ids.tsuba(), ids.habaki());
        assertEquals("oak", ids.saya());
        assertEquals("stick", ids.kashira());
        assertEquals(snapshot, tag);
    }

    @Test
    void handlesQualifiedBareIdCustomPrefixAndEmptyLegacySuffix() {
        var tag = new CompoundTag();
        put(tag, ModularSlashBladeItem.BLADE_SLOT, "slashblade/katana_blade", "first:sub/frost-steel");
        put(tag, ModularSlashBladeItem.SAYA_SLOT, "pack:ornate_saya", "alternate/prefix/pack:deep/wood");
        put(tag, ModularSlashBladeItem.TSUBA_SLOT, "slashblade/simple_tsuba", "simple_tsuba/");
        var ids = MaterialAppearance.MaterialIds.fromTag(tag);
        assertEquals("first:sub/frost-steel", ids.blade());
        assertEquals("pack:deep/wood", ids.saya());
        assertEquals("iron", ids.tsuba());
    }

    @Test
    void gameplayKeyReadsOnlyCurrentBladeAndFallsBackWithoutWritingNbt() {
        assertEquals("iron", MaterialAppearance.bladeMaterialKey(null));
        var tag = new CompoundTag();
        put(tag, ModularSlashBladeItem.SAYA_SLOT, "slashblade/spirit_saya", "spirit_saya/gold");
        assertEquals("iron", MaterialAppearance.bladeMaterialKey(tag));
        String module = "slashblade/katana_blade";
        for (String variant : new String[]{"katana_blade/foo:metal/steel", "other:metal/steel",
                "custom/prefix/foo:deep/diamond", "katana_blade/proudsoul_sphere", "katana_blade/", ""}) {
            put(tag, ModularSlashBladeItem.BLADE_SLOT, module, variant);
            var snapshot = tag.copy();
            String material = MaterialAppearance.MaterialIds.fromTag(tag).blade();
            assertEquals(material.substring(Math.max(material.lastIndexOf('/'), material.lastIndexOf(':')) + 1),
                    MaterialAppearance.bladeMaterialKey(tag), variant);
            assertEquals(snapshot, tag);
        }
        tag.putInt(ModularSlashBladeItem.BLADE_SLOT, 7);
        assertEquals("iron", MaterialAppearance.bladeMaterialKey(tag));
    }

    @Test
    void revelationRenderReadsOnlyItsFourSurfaceSelections() {
        var tag = new CompoundTag();
        put(tag, ModularSlashBladeItem.BLADE_SLOT, "slashblade/katana_blade", "katana_blade/first:metal/frost_steel");
        put(tag, ModularSlashBladeItem.TSUBA_SLOT, "slashblade/simple_tsuba", "simple_tsuba/second:metal/bronze");
        put(tag, ModularSlashBladeItem.SAYA_SLOT, "slashblade/basic_saya", "basic_saya/third:wood/birch");
        var expected = new MaterialAppearance.RevelationSurfaceIds("frost_steel", "birch", "bronze", "purple");
        assertEquals(expected, MaterialAppearance.RevelationSurfaceIds.fromTag(tag, "purple"));
        var snapshot = tag.copy();
        tag.putString(ModularSlashBladeItem.KASHIRA_SLOT, "different:kashira");
        tag.putString("display_metadata", "not_used_in_atlas");
        assertEquals(expected, MaterialAppearance.RevelationSurfaceIds.fromTag(tag, "purple"));
        assertEquals(expected, MaterialAppearance.RevelationSurfaceIds.fromTag(snapshot, "purple"));
        assertEquals(new MaterialAppearance.RevelationSurfaceIds("iron", "oak", "iron", "default"),
                MaterialAppearance.RevelationSurfaceIds.fromTag(null, "default"));
    }

    @Test
    void normalizationKeepsOldProviderAndLeafRulesIncludingMalformedIds() {
        assertEquals("", MaterialVisualKey.canonical(null));
        assertEquals("", MaterialVisualKey.normalize(null));
        assertEquals("pack-2:ore/fine_steel.v1", MaterialVisualKey.canonical("  PACK-2:Ore\\Fine_Steel.V1  "));
        assertEquals("fine_steel.v1", MaterialVisualKey.normalize("PACK-2:Ore/Fine_Steel.V1"));
        assertEquals("ore_fine_steel.v1__", MaterialVisualKey.normalize("PACK-2:Ore\\Fine_Steel.V1  "));
        assertEquals("mod:deep/_x__", MaterialVisualKey.canonical("MOD:Deep/💎X+!"));
        assertEquals("_x__", MaterialVisualKey.normalize("MOD:Deep/💎X+!"));
        assertEquals("", MaterialVisualKey.normalize("foo:bar/"));
    }

    @Test
    void indexesBothResourceLocationAndDeclaredVariantWithoutCrossProviderFallback() {
        var index = TetraMaterialVisualResolver.MaterialIndex.from(Map.of(
                id("first:metal/steel"), data("steel", 0x112233),
                id("second:metal/steel"), data("steel", 0xaabbcc),
                id("tetra:metal/x"), data("myaddon:metal/azure", 0x1966a0)));
        assertEquals(0x112233, index.resolve("first:metal/steel").color());
        assertEquals(0xaabbcc, index.resolve("second:metal/steel").color());
        assertNull(index.resolve("third:metal/steel"));
        assertNull(index.resolve("steel")); // an old unqualified stack cannot identify one of two owners
        assertEquals(index.resolve("myaddon:metal/azure"), index.resolve("tetra:metal/x"));
        assertEquals(index.resolve("myaddon:metal/azure"), index.resolve("azure"));
        var blue = index.resolve("first:metal/steel");
        try (var ignored = MaterialVisualOverrideRegistry.register("tetra:metal/x", blue)) {
            assertEquals(blue, index.resolve("myaddon:metal/azure"));
            assertEquals(blue, index.resolve("azure"));
            assertEquals(0xaabbcc, index.resolve("second:metal/steel").color());
        }
    }

    private static ResourceLocation id(String value) { return ResourceLocation.parse(value); }
    private static MaterialData data(String key, int color) {
        var data = new MaterialData();
        data.key = key;
        data.category = "metal";
        data.tints = new MaterialColors();
        data.tints.texture = color;
        return data;
    }
    private static void put(CompoundTag tag, String slot, String module, String variant) {
        tag.putString(slot, module);
        tag.putString(module + "_material", variant);
    }
}
