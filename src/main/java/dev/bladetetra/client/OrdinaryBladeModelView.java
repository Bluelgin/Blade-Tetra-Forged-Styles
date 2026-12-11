package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;

/** Shared by live, inventory and sealed views of the ordinary modular assembly. */
final class OrdinaryBladeModelView {
    static final String AUTHORED_MARKER = "bt_ordinary_assembly_v1";

    private OrdinaryBladeModelView() {}

    static WavefrontObject forTarget(WavefrontObject raw, String target, TsubaProfile profile,
                                     AwakenedWeaponArt.Theme theme, boolean allowAuthored) {
        // Inventory views discard empty groups, so the opt-in must be read before projection.
        boolean authored = allowAuthored && profile != TsubaProfile.NONE
                && theme == AwakenedWeaponArt.Theme.NONE && hasAuthoredMarker(raw);
        var projected = InventoryBladeModel.forTarget(raw, target);
        return authored ? projected : ForgedGuardModel.forProfile(projected, profile, theme);
    }

    static boolean hasAuthoredMarker(WavefrontObject raw) {
        for (var group : raw.groupObjects) {
            if (group != null && AUTHORED_MARKER.equals(group.name)
                    && group.faces != null && group.faces.isEmpty()) return true;
        }
        return false;
    }
}
