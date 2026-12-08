package dev.bladetetra.compat.revelation;

import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Blade-owned persistence, independent of whether the optional provider is loaded. */
public final class RevelationBladeState {
    public static final String LONGINUS = "blade_tetra/revelation/longinus";
    public static final String AEGLOS = "blade_tetra/revelation/aeglos";
    private static final String PREFIX = ModularSlashBladeItem.BLADE_SLOT + ":";

    public static boolean hasRecordedImprovement(ItemStack stack) {
        return !installedStage(stack).isEmpty();
    }

    public static String installedStage(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ModularSlashBladeItem)) return "";
        var data = stack.getTag();
        if (installed(data, AEGLOS)) return "aeglos";
        if (installed(data, LONGINUS)) return "longinus";
        return "";
    }

    private static boolean installed(CompoundTag data, String improvement) {
        String key = PREFIX + improvement;
        // Level zero is the installed value for both stages. Missing keys also read as zero.
        return data != null && data.contains(key, Tag.TAG_INT) && data.getInt(key) >= 0;
    }

    /** Only call when the actual blade module is removed, never during unload or data reload. */
    public static void clearRemovedBlade(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ModularSlashBladeItem)) return;
        var data = stack.getTag();
        if (data == null) return;
        data.remove(PREFIX + LONGINUS);
        data.remove(PREFIX + AEGLOS);
    }

    private RevelationBladeState() {}
}
