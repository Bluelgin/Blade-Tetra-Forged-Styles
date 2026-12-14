package dev.bladetetra.forging;

import dev.bladetetra.storage.BladeStackStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

import static dev.bladetetra.forging.NamedLegacyImprintStorage.*;
import static org.junit.jupiter.api.Assertions.*;

class NamedSnapshotProfileTest {
    private static final List<String> PARTS = List.of("blade", "saya", "tsuba");

    @Test
    void bothLegacyLayoutsKeepEveryFieldExceptThreeRedundantProfiles() throws Exception {
        CompoundTag archive = original();
        CompoundTag full = BladeStackStorage.decode(archive);
        assertEquals(archive, BladeStackStorage.encode(full), "the v1 codec is unchanged");
        CompoundTag expected = full.copy();
        for (String part : PARTS) {
            stored(expected, part).put("profile", TagParser.parseTag("{version:4}"));
        }
        for (CompoundTag input : List.of(archive, full)) {
            CompoundTag untouched = input.copy();
            CompoundTag loaded = BladeStackStorage.forItemLoad(input);
            assertEquals(untouched, input);
            assertEquals(expected, loaded);
            for (String part : PARTS) {
                assertEquals(snapshot(full.getCompound("tag"), part),
                        snapshot(loaded.getCompound("tag"), part));
            }
            CompoundTag saved = BladeStackStorage.encode(loaded);
            assertEquals(3553, size(archive));
            assertEquals(2026, size(saved));
            for (int i = 0; i < 100; i++) {
                saved = BladeStackStorage.encode(BladeStackStorage.forItemLoad(saved));
            }
            assertEquals(expected, BladeStackStorage.decode(saved));
        }
    }

    @Test
    void craftAndLegacyRewritesConvergeWithoutAliasingSlotsOrLookingUpTheSource() throws Exception {
        CompoundTag old = BladeStackStorage.decode(original());
        CompoundTag tag = old.getCompound("tag");
        LegacyImprintKind source = snapshot(tag, "blade");
        CompoundTag marker = TagParser.parseTag("{version:4}");
        assertEquals(source.defaultProfile(), NamedSnapshotProfile.read(marker));
        for (String part : PARTS) {
            // Re-submit the complete historical snapshot as module migration would.
            assertTrue(putSnapshot(tag, part, source));
            assertFalse(putSnapshot(tag, part, source));
            assertEquals(marker, profile(old, part));
            tag.getCompound(ROOT).remove(part + "_snapshot");
            assertTrue(putSnapshot(tag, part, source));
            assertEquals(marker, profile(old, part));
            assertEquals(source, snapshot(tag, part));
        }
        profile(old, "blade").putInt("addon:offset", 7);
        assertEquals(marker, profile(old, "saya"));
        assertTrue(clearSource(tag, "saya"));
        assertEquals(source, snapshot(tag, "tsuba"));
        assertEquals(7, profile(old, "blade").getInt("addon:offset"));
    }

    @Test
    void noncanonicalDataSurvivesEvenWhenItNormalizesToTheSameProfile() throws Exception {
        List<Consumer<CompoundTag>> edits = List.of(
                p -> p.putInt("revision", 0), // same number, different NBT type
                p -> p.putLong("revision", 7L),
                p -> p.putInt("version", 3),
                p -> p.putInt("version", 5),
                p -> p.putBoolean("flipped", true),
                p -> p.putDouble("tsuba_center", 0.772F),
                p -> p.putFloat("tsuka_radius", Math.nextUp(0.105F)),
                p -> p.remove("tsuba_transform"),
                p -> p.getCompound("saya_transform").putFloat("offset_y", 0.15F),
                p -> p.getCompound("blade_transform").putFloat("offset_x", 0.1F),
                p -> p.getCompound("tsuka_transform").putBoolean("addon:flag", true),
                p -> p.putString("addon:calibration", "reserved"));
        for (var edit : edits) {
            CompoundTag input = BladeStackStorage.decode(original());
            edit.accept(profile(input, "blade"));
            stored(input, "blade").putLong("addon:extra", 17L);
            stored(input, "blade").putDouble("base_attack", 12.5D);
            CompoundTag expected = stored(input, "blade").copy();
            CompoundTag loaded = BladeStackStorage.forItemLoad(BladeStackStorage.encode(input));
            CompoundTag tag = loaded.getCompound("tag");
            assertFalse(putSnapshot(tag, "blade", snapshot(tag, "blade")));
            assertEquals(expected, stored(loaded, "blade"));
            assertEquals(5.0D, snapshot(tag, "saya").baseAttack(), "same ID is not the same snapshot");
            assertEquals(TagParser.parseTag("{version:4}"), profile(loaded, "saya"));
        }
    }

    @Test
    void foreignReservedAndMalformedRecordsAreNotRepairedOrReplaced() throws Exception {
        CompoundTag foreign = original();
        foreign.putString("id", "another:blade");
        assertSame(foreign, BladeStackStorage.forItemLoad(foreign));
        CompoundTag future = original();
        future.getCompound("tag").getCompound(BladeStackStorage.KEY).putByte("v", (byte) 99);
        assertSame(future, BladeStackStorage.forItemLoad(future));
        CompoundTag invalid = original();
        stored(invalid, "blade").putString("id", "mismatched");
        stored(invalid, "saya").remove("profile");
        stored(invalid, "tsuba").putString("profile", "not a compound");
        assertEquals(BladeStackStorage.decode(invalid), BladeStackStorage.forItemLoad(invalid));
    }

    private static CompoundTag original() throws Exception {
        try (var file = NamedSnapshotProfileTest.class.getResourceAsStream("/storage/fox-black-v4.snbt")) {
            assertNotNull(file);
            return TagParser.parseTag(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static CompoundTag stored(CompoundTag stack, String part) {
        return stack.getCompound("tag").getCompound(ROOT).getCompound(part + "_snapshot");
    }

    private static CompoundTag profile(CompoundTag stack, String part) {
        return stored(stack, part).getCompound("profile");
    }

    private static int size(CompoundTag stack) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) { NbtIo.write(stack, output); }
        return bytes.size();
    }
}
