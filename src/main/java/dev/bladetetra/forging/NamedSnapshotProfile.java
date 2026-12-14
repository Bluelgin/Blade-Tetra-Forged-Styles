package dev.bladetetra.forging;

import net.minecraft.nbt.CompoundTag;

/**
 * Named snapshots only. The original reader requires a profile compound but already
 * reads {version:4} as the release's defaults. Pin that meaning, not today's preset.
 */
final class NamedSnapshotProfile {
    private static final LegacyCalibrationProfile.PartTransform V4_IDENTITY =
            new LegacyCalibrationProfile.PartTransform(1, 0, 0, 0, 1, 1);
    private static final LegacyCalibrationProfile V4_DEFAULT = new LegacyCalibrationProfile(
            0.772F, 0.025F, 0.895F, 0.105F, V4_IDENTITY, V4_IDENTITY, V4_IDENTITY, V4_IDENTITY, false, 0L);
    private static final CompoundTag V4_SHORT = versionFour();
    private static final CompoundTag V4_FULL = originalProfile();

    static LegacyCalibrationProfile read(CompoundTag raw) {
        return V4_SHORT.equals(raw) ? V4_DEFAULT : LegacyCalibrationProfile.read(raw);
    }

    /** Compare *raw* typed NBT, never a normalized record which could hide extensions. */
    static CompoundTag compact(CompoundTag raw) {
        return V4_FULL.equals(raw) ? V4_SHORT.copy() : raw;
    }

    private static CompoundTag versionFour() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 4);
        return tag;
    }

    // Frozen on-disk contract. A future profile writer must not redefine this shape.
    private static CompoundTag originalProfile() {
        CompoundTag tag = versionFour();
        tag.putLong("revision", V4_DEFAULT.revision());
        tag.putFloat("tsuba_center", V4_DEFAULT.tsubaCenter());
        tag.putFloat("tsuba_radius", V4_DEFAULT.tsubaRadius());
        tag.putFloat("tsuka_center", V4_DEFAULT.tsukaCenter());
        tag.putFloat("tsuka_radius", V4_DEFAULT.tsukaRadius());
        tag.putBoolean("flipped", V4_DEFAULT.flipped());
        for (String part : new String[]{"tsuba", "tsuka", "saya", "blade"}) {
            CompoundTag transform = new CompoundTag();
            transform.putFloat("scale", V4_IDENTITY.scale());
            transform.putFloat("offset_x", V4_IDENTITY.offsetX());
            transform.putFloat("offset_y", V4_IDENTITY.offsetY());
            transform.putFloat("rotation", V4_IDENTITY.rotation());
            transform.putFloat("length", V4_IDENTITY.length());
            transform.putFloat("width", V4_IDENTITY.width());
            tag.put(part + "_transform", transform);
        }
        return tag;
    }

    private NamedSnapshotProfile() {}
}
