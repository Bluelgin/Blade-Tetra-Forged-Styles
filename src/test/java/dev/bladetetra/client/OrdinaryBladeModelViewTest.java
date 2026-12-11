package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class OrdinaryBladeModelViewTest {
    private static final String MODEL = """
            v 0 -1 -1
            v 0 1 -1
            v 0 0 1
            v 3 0 0
            v 4 0 0
            v 4 1 0
            vt 0.49 0.44
            vt 0.50 0.45
            vt 0.51 0.46
            vt 0.19 0.44
            vt 0.20 0.45
            vt 0.21 0.46
            vn 1 0 0
            g blade
            f 1/1/1 2/2/1 3/3/1
            f 4/4/1 5/5/1 6/6/1
            g item_blade
            f 1/1/1 2/2/1 3/3/1
            f 4/4/1 5/5/1 6/6/1
            """;

    @Test
    void authoredGuardSurvivesWorldAndInventoryWithoutLeakingMarkerGeometry() {
        var raw = model("g " + OrdinaryBladeModelView.AUTHORED_MARKER + "\n");
        assertTrue(OrdinaryBladeModelView.hasAuthoredMarker(raw));
        assertSame(raw, view(raw, "blade", TsubaProfile.MARU, true));
        var icon = view(raw, "item_blade", TsubaProfile.MARU, true);
        assertNotSame(raw, icon);
        assertEquals(1, guards(icon, "item_blade"));
        assertFalse(OrdinaryBladeModelView.hasAuthoredMarker(icon));
    }

    @Test
    void guardlessBladeUsesTheSameRemovalAsStockGeometry() {
        var raw = model("g " + OrdinaryBladeModelView.AUTHORED_MARKER + "\n");
        assertEquals(0, guards(view(raw, "blade", TsubaProfile.NONE, true), "blade"));
        assertEquals(0, guards(view(raw, "item_blade", TsubaProfile.NONE, true), "item_blade"));
    }

    @Test
    void legacyAndExplicitOptOutKeepTheExistingProceduralGuard() {
        var legacy = model("");
        var raw = model("g " + OrdinaryBladeModelView.AUTHORED_MARKER + "\n");
        assertFalse(OrdinaryBladeModelView.hasAuthoredMarker(legacy));
        assertTrue(guards(view(legacy, "blade", TsubaProfile.MARU, true), "blade") > 1);
        assertTrue(guards(view(raw, "blade", TsubaProfile.MARU, false), "blade") > 1);
        var malformed = model("g " + OrdinaryBladeModelView.AUTHORED_MARKER + "\nf 1/1/1 2/2/1 3/3/1\n");
        assertFalse(OrdinaryBladeModelView.hasAuthoredMarker(malformed));
    }

    private static WavefrontObject model(String marker) {
        return new WavefrontObject("ordinary_test", new ByteArrayInputStream(
                (MODEL + marker).getBytes(StandardCharsets.UTF_8)));
    }

    private static WavefrontObject view(WavefrontObject raw, String target, TsubaProfile profile, boolean allow) {
        return OrdinaryBladeModelView.forTarget(raw, target, profile, AwakenedWeaponArt.Theme.NONE, allow);
    }

    private static long guards(WavefrontObject model, String group) {
        return model.groupObjects.stream().filter(g -> g.name.equals(group)).flatMap(g -> g.faces.stream())
                .filter(InventoryGuardGeometry::isGuard).count();
    }
}
