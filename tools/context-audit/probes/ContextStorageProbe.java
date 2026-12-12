package dev.bladetetra.storage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContextStorageProbe {
    private CompoundTag original() {
        CompoundTag item = new CompoundTag();
        item.putString("id", BladeStackStorage.ITEM_ID);
        item.putByte("Count", (byte) 1);
        CompoundTag tag = new CompoundTag();
        tag.putString("foreign:keep", "exact");
        tag.putInt("blade_tetra_selected_soul", 3);
        item.put("tag", tag);
        return item;
    }

    private CompoundTag encoded() {
        return BladeStackStorage.encode(original());
    }

    private CompoundTag version(CompoundTag packed) {
        return packed.getCompound("tag").getCompound(BladeStackStorage.KEY);
    }

    private void assertPreserved(CompoundTag packed) {
        CompoundTag before = packed.copy();
        assertEquals(before, BladeStackStorage.decode(packed));
        assertEquals(before, packed, "decoder mutated unsupported input");
        assertEquals(before, BladeStackStorage.encode(packed));
        assertEquals(before, packed, "encoder mutated unsupported input");
    }

    @Test void p1_unknownByteVersion() {
        CompoundTag packed = encoded();
        version(packed).putByte("v", (byte) 99);
        assertPreserved(packed);
    }

    @Test void p2_wrongTypeOrAliasingVersion() {
        CompoundTag packed = encoded();
        version(packed).putInt("v", 257);
        assertPreserved(packed);
        version(packed).putLong("v", 257);
        assertPreserved(packed);
        version(packed).putString("v", "1");
        assertPreserved(packed);
        version(packed).putShort("v", (short) 1);
        assertPreserved(packed);
    }

    @Test void p3_validByteStillDecodes() {
        CompoundTag packed = encoded();
        assertTrue(version(packed).contains("v", Tag.TAG_BYTE));
        assertEquals(original(), BladeStackStorage.decode(packed));
    }

    @Test void p4_frozenArchiveAndRoundTrip() throws Exception {
        try (var packedFile = getClass().getResourceAsStream("/storage/version-one-inventory.nbt");
             var plainFile = getClass().getResourceAsStream("/storage/awakened-inventory.nbt")) {
            assertNotNull(packedFile);
            assertNotNull(plainFile);
            var packed = NbtIo.readCompressed(packedFile).getList("Inventory", Tag.TAG_COMPOUND);
            var plain = NbtIo.readCompressed(plainFile).getList("Inventory", Tag.TAG_COMPOUND);
            assertTrue(plain.size() > 0);
            assertEquals(plain.size(), packed.size());
            for (int i = 0; i < plain.size(); i++) {
                assertEquals(plain.getCompound(i), BladeStackStorage.decode(packed.getCompound(i)));
                assertEquals(plain.getCompound(i), BladeStackStorage.decode(BladeStackStorage.encode(plain.getCompound(i))));
            }
        }
    }

    @Test void p5_immutabilityAndIdempotence() {
        CompoundTag packed = encoded();
        CompoundTag before = packed.copy();
        CompoundTag decoded = BladeStackStorage.decode(packed);
        assertEquals(before, packed);
        assertEquals(decoded, BladeStackStorage.decode(decoded));
        assertEquals(original(), decoded);
    }
}
