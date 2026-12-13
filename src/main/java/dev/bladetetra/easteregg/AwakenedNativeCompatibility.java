package dev.bladetetra.easteregg;

import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import net.minecraftforge.fml.ModList;

final class AwakenedNativeCompatibility {
    private AwakenedNativeCompatibility() {}

    // The two controllers rely on native combo timing, not just method signatures.
    // Unknown releases keep the legacy implementations until they pass the smoke profiles.
    private static final class LoadedVersion {
        private static final String VALUE = ModList.get().getModContainerById("slashblade")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    }

    static boolean supportsAuditedCombos(String version) {
        return switch (version) {
            case "1.9.63", "1.9.65", "1.9.67" -> true;
            default -> false;
        };
    }

    static boolean supportsSakura() {
        return supportsAuditedCombos(LoadedVersion.VALUE)
                && ComboStateRegistry.COMBO_B1.isPresent() && ComboStateRegistry.COMBO_B2.isPresent()
                && ComboStateRegistry.COMBO_B3.isPresent() && ComboStateRegistry.COMBO_B4.isPresent()
                && ComboStateRegistry.COMBO_B5.isPresent() && ComboStateRegistry.COMBO_B6.isPresent();
    }

    static boolean supportsRaikiri() {
        return supportsAuditedCombos(LoadedVersion.VALUE)
                && ComboStateRegistry.RAPID_SLASH.isPresent() && ComboStateRegistry.AERIAL_CLEAVE.isPresent()
                && ComboStateRegistry.AERIAL_CLEAVE_LOOP.isPresent() && ComboStateRegistry.AERIAL_CLEAVE_LANDING.isPresent();
    }
}
