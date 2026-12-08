package dev.bladetetra.export;

import dev.bladetetra.compat.revelation.RevelationBladeState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Reject source-only effects before they can be flattened into a portable snapshot. */
final class BladeExportSourceGuard {
    static boolean hasRevelationImprovement(ItemStack blade) {
        // Saved improvements must still block export after their provider is removed.
        return RevelationBladeState.hasRecordedImprovement(blade);
    }

    static void requirePortable(ItemStack blade) {
        if (hasRevelationImprovement(blade)) throw new RevelationImprovementBlocked();
    }

    static Component revelationBlockedMessage() {
        return Component.translatable("blade_tetra.export.revelation_improvement_blocked");
    }

    static final class RevelationImprovementBlocked extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        private RevelationImprovementBlocked() {
            super("This blade has a non-portable Revelation improvement");
        }
    }

    private BladeExportSourceGuard() {}
}
