package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;

/** Shared by live, inventory and sealed views of the ordinary modular assembly. */
final class OrdinaryBladeModelView {
    static final String AUTHORED_MARKER = "bt_ordinary_assembly_v1";

    // Runtime Wavefront constructors snapshot their geometry and intentionally discard empty OBJ
    // groups. Track the stock atlas layout on derived views without modifying that geometry.
    private static final java.util.Set<WavefrontObject> DERIVED = java.util.Collections.newSetFromMap(
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()));

    private OrdinaryBladeModelView() {}

    static WavefrontObject forTarget(WavefrontObject raw, String target, TsubaProfile profile,
                                     AwakenedWeaponArt.Theme theme, boolean allowAuthored) {
        return resolve(raw, target, profile, theme, allowAuthored, false);
    }

    /** Named mounting, native luminous targets and portable exports may read companion states. */
    static WavefrontObject forAssembly(WavefrontObject raw, String target, TsubaProfile profile,
                                       AwakenedWeaponArt.Theme theme, boolean allowAuthored) {
        return resolve(raw, target, profile, theme, allowAuthored, true);
    }

    private static WavefrontObject resolve(WavefrontObject raw, String target, TsubaProfile profile,
                                            AwakenedWeaponArt.Theme theme, boolean allowAuthored, boolean composite) {
        boolean layout = hasAuthoredMarker(raw);
        boolean polished = layout && RaisedCordAtlas.supportsModel(raw);
        boolean authored = allowAuthored && profile != TsubaProfile.NONE
                && theme == AwakenedWeaponArt.Theme.NONE && layout;
        // Old packs may omit native states; do not narrow their original projection semantics.
        var projected = InventoryBladeModel.project(raw, target, authored && polished, composite || !layout);
        if (polished && projected != raw) DERIVED.add(projected);
        var model = authored ? projected : ForgedGuardModel.forProfile(projected, profile, theme);
        if (polished && model != projected) DERIVED.add(model);
        return model;
    }

    static boolean usesCordLayout(WavefrontObject model) {
        return RaisedCordAtlas.supportsModel(model) || DERIVED.contains(model);
    }

    static boolean hasAuthoredMarker(WavefrontObject raw) {
        for (var group : raw.groupObjects) {
            if (group != null && AUTHORED_MARKER.equals(group.name)
                    && group.faces != null && group.faces.isEmpty()) return true;
        }
        return false;
    }
}
