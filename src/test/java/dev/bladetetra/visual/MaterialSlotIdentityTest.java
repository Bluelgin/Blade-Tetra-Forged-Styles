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
