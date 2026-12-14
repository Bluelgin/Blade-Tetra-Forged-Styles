package dev.bladetetra.client;

import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.NamedLegacyParts;
import dev.bladetetra.item.SaltyFishParts;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** SlashBlade issues a separate animated draw. Only its model may need replacing. */
final class NamedChargeEffect {
    private static final ResourceLocation CHARGE = ResourceLocation.fromNamespaceAndPath(
            "minecraft", "textures/entity/creeper/creeper_armor.png");
    private static final LegacyMeshCache<Shell, WavefrontObject> VIEWS =
            new LegacyMeshCache<>(96, 100_000, LegacyRenderSources::triangleCount);

    static void apply(RenderOverrideEvent event, WavefrontObject authoredBody) {
        var raw = event.getOriginalModel();
        if (raw == null || event.getModel() != raw || !"effect".equals(event.getTarget())
                || !CHARGE.equals(event.getOriginalTexture()) || !LegacyModelPartRenderer.hasFaces(raw, "effect")) return;
        if (authoredBody != null) {
            // A full-model replacement owns its own effect group, including its absence.
            event.setModel(authoredBody);
            return;
        }
        var stack = event.getStack();
        var saya = NamedLegacyParts.fromStack(stack).saya();
        var fish = SaltyFishParts.saya(stack);
        Shell shell;
        if (fish != null) {
            var model = BladeModelManager.getInstance().getModel(LegacyModelPartRenderer.fishModel(fish, "saya"));
            shell = new Shell(model, null);
        } else if (SaltyFishParts.blade(stack) != null || SaltyFishParts.salvagedGuard(stack) != null) {
            // Fish assemblies mount a named sheath directly, without the modular alignment pass.
            shell = mounted(raw, saya);
        } else {
            var blade = NamedLegacyParts.bladeFromStack(stack);
            if (blade == null && saya == null) return;
            shell = resolve(raw, NamedSheathRender.resolve(blade, saya, raw), saya);
        }
        if (shell == null) return;
        var view = VIEWS.get(shell, key -> LegacyRenderSources.view("effect", key.faces()));
        if (view != null) event.setModel(view);
    }

    // All stock Alpha9 effects use the world sheath's positions AND UVs. Keep that
    // convention for replacements: the animated texture never samples the item atlas.
    private record Shell(WavefrontObject model, LegacyMeshFrame.Mount mount) {
        List<Face> faces() {
            var base = LegacyModelPartRenderer.faces(model, "sheath");
            var surface = base.isEmpty() ? LegacyModelPartRenderer.faces(model, "sheath_luminous") : base;
            return mount == null ? surface : NamedBladeSheathAlignment.bake(surface, mount.matrix(),
                    NamedBladeSheathAlignment.Fit.UNCHANGED);
        }
    }

    private static Shell resolve(WavefrontObject raw, NamedSheathRender.Plan plan, LegacyImprintKind requested) {
        if (plan.replacement() != null) return shell(plan.replacement(), null);
        return mounted(raw, plan.selected(requested));
    }

    private static Shell mounted(WavefrontObject raw, LegacyImprintKind kind) {
        if (kind == null) return null;
        var mount = NamedBladeRenderPlan.mounted(LegacyRenderSources.resolve(kind),
                LegacySourceMesh.Component.SAYA, raw, "sheath");
        return mount == null ? null : shell(mount.views(), mount.mount());
    }

    private static Shell shell(LegacyRenderSources.Views views, LegacyMeshFrame.Mount mount) {
        return new Shell(views.base() == null ? views.luminous() : views.base(), mount);
    }

    static List<Face> faces(WavefrontObject raw, NamedSheathRender.Plan plan, LegacyImprintKind requestedSaya) {
        return faces(raw, resolve(raw, plan, requestedSaya));
    }

    static List<Face> fishFaces(WavefrontObject raw, WavefrontObject fishSaya, LegacyImprintKind inheritedSaya) {
        return faces(raw, fishSaya == null ? mounted(raw, inheritedSaya) : new Shell(fishSaya, null));
    }

    private static List<Face> faces(WavefrontObject raw, Shell shell) {
        if (!LegacyModelPartRenderer.hasFaces(raw, "effect")) return List.of();
        if (shell != null) {
            var fitted = shell.faces();
            if (!fitted.isEmpty()) return fitted;
        }
        return LegacyModelPartRenderer.faces(raw, "effect");
    }

    static void clear() { VIEWS.clear(); }

    private NamedChargeEffect() {}
}
