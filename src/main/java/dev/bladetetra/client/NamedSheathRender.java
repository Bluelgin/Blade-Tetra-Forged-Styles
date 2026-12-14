package dev.bladetetra.client;

import dev.bladetetra.client.LegacyModelPartRenderer.Part;
import dev.bladetetra.client.LegacySourceMesh.Component;
import dev.bladetetra.client.LegacySourceMesh.Layers;
import dev.bladetetra.forging.LegacyImprintKind;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.joml.Matrix4f;

/** One texture-independent source choice for the native sheath and its separate item pose. */
final class NamedSheathRender {
    private record PartKey(Object source, WavefrontObject target, Component part) {}
    private record PairKey(Object blade, Object sheath, WavefrontObject target) {}
    enum Selection { MODULAR, NAMED, VERIFIED_FALLBACK, UNAVAILABLE }

    // Replacement geometry belongs to the world pass only. A null replacement
    // is not a source decision: an unchanged named mount still owns the icon.
    record Plan(Selection selection, LegacyRenderSources.Views replacement, boolean modularBlade) {
        Plan(Selection selection, LegacyRenderSources.Views replacement) {
            this(selection, replacement, false);
        }

        LegacyImprintKind selectedBlade(LegacyImprintKind requested) {
            return modularBlade ? null : requested;
        }

        LegacyImprintKind selected(LegacyImprintKind requested) {
            return selection == Selection.NAMED ? requested : null;
        }
    }
    private static final Plan MODULAR = new Plan(Selection.MODULAR, null);
    private static final LegacyMeshCache<PartKey, NamedBladeSheathAlignment.Profile> PROFILES =
            new LegacyMeshCache<>(384, 384, ignored -> 1);
    private static final LegacyMeshCache<PairKey, Plan> PAIRS =
            new LegacyMeshCache<>(192, 160_000, plan -> plan.replacement == null ? 0 : plan.replacement.triangles());

    static Plan resolve(LegacyImprintKind blade, LegacyImprintKind sheath, WavefrontObject target) {
        if (blade == null && sheath == null) return MODULAR;
        return resolve(blade == null ? null : LegacyRenderSources.resolve(blade),
                sheath == null ? null : LegacyRenderSources.resolve(sheath), target);
    }

    static Plan resolve(LegacyRenderSources.Source blade, LegacyRenderSources.Source sheath, WavefrontObject target) {
        var key = new PairKey(identity(blade), identity(sheath), target);
        return PAIRS.get(key, ignored -> assemble(blade, sheath, target));
    }

    private static Plan assemble(LegacyRenderSources.Source blade, LegacyRenderSources.Source sheath,
            WavefrontObject target) {
        var bladePart = part(blade, target, Component.BLADE);
        var sheathPart = part(sheath, target, Component.SAYA);
        // Preflight the same authored socket the inventory and export will use.
        // Do not penalize old world-only targets that have no icon at all.
        if (sheathPart.named && LegacyModelPartRenderer.hasFaces(target, "item_blade")
                && NamedBladeRenderPlan.mounted(sheath, Component.SAYA, target, "item_blade") == null) {
            sheathPart = part(null, target, Component.SAYA);
        }
        Selection selection = sheathPart.named ? Selection.NAMED
                : sheath == null ? Selection.MODULAR : Selection.UNAVAILABLE;
        if (!bladePart.named && !sheathPart.named) return new Plan(selection, null);
        var result = verified(bladePart, sheathPart, selection, target);
        if (result != null) return result;

        // Previously ambiguous edges were modular. Do not introduce visible
        // clipping when a new exact preset cannot fit either available shell.
        // Recheck the old edge against the requested shell before falling back.
        if (bladePart.named && blade.requiresVerifiedFit()) {
            var previous = verified(part(null, target, Component.BLADE), sheathPart, selection, target);
            if (previous != null) return new Plan(previous.selection, previous.replacement, true);
            // Not a verified pairing: only draw the original modular parts.
            return new Plan(sheath == null ? Selection.MODULAR : Selection.UNAVAILABLE, null, true);
        }
        // Keep the existing animation and geometry when the model cannot be
        // measured reliably. This also keeps unsupported providers playable.
        if (Boolean.getBoolean("blade_tetra.sheathDiagnostics")) {
            com.mojang.logging.LogUtils.getLogger().info(
                    "Named sheath kept original rendering: no verified fit for the mounted blade and sheath");
        }
        return new Plan(selection, null);
    }

    private static Plan verified(MountedPart bladePart, MountedPart sheathPart, Selection selection,
            WavefrontObject target) {
        var edge = profile(bladePart);
        var shell = profile(sheathPart);
        var fit = NamedBladeSheathAlignment.fit(edge, shell);
        if (fit != null && fit.unchanged()) return new Plan(selection, null);
        var adapted = build(edge, sheathPart, fit);
        if (adapted != null) return new Plan(selection, adapted);

        if (sheathPart.named) {
            var ordinary = part(null, target, Component.SAYA);
            var stockFit = NamedBladeSheathAlignment.fit(edge, profile(ordinary));
            adapted = stockFit != null && stockFit.unchanged()
                    ? views(ordinary.layers) : build(edge, ordinary, stockFit);
            if (adapted != null) return new Plan(Selection.VERIFIED_FALLBACK, adapted);
        }
        return null;
    }

    private record MountedPart(PartKey key, Layers layers, Matrix4f transform, boolean named) {}

    private static MountedPart part(LegacyRenderSources.Source source, WavefrontObject target, Component part) {
        String group = LegacyRenderSources.worldGroup(part);
        var mounted = source == null ? null : NamedBladeRenderPlan.mounted(source, part, target, group);
        if (mounted != null) {
            return new MountedPart(new PartKey(source.identity(), target, part),
                    LegacyRenderSources.geometry(source, part, group), mounted.mount().matrix(), true);
        }
        Part stock = part == Component.SAYA ? Part.SAYA : Part.BLADE;
        return new MountedPart(new PartKey(null, target, part),
                new Layers(LegacyModelPartRenderer.modularFaces(target, group, stock),
                        LegacyModelPartRenderer.modularFaces(target, group + "_luminous", stock)),
                new Matrix4f(), false);
    }

    private static NamedBladeSheathAlignment.Profile profile(MountedPart part) {
        return PROFILES.get(part.key, ignored -> NamedBladeSheathAlignment.profile(
                part.layers.reference(), part.transform, part.key.part == Component.SAYA));
    }

    private static LegacyRenderSources.Views build(NamedBladeSheathAlignment.Profile blade, MountedPart sheath,
            NamedBladeSheathAlignment.Fit fit) {
        if (fit == null || sheath.layers.base().size() + sheath.layers.luminous().size()
                > NamedBladeSheathAlignment.MAX_FACES) return null;
        var baked = new Layers(NamedBladeSheathAlignment.bake(sheath.layers.base(), sheath.transform, fit),
                NamedBladeSheathAlignment.bake(sheath.layers.luminous(), sheath.transform, fit));
        // Check the actual transformed faces, including interpolation between
        // original vertices, before replacing either native sheath pass.
        var shell = NamedBladeSheathAlignment.profile(baked.reference(), new Matrix4f(), true);
        return NamedBladeSheathAlignment.covers(blade, shell, blade.length() * .005F)
                ? views(baked) : null;
    }

    private static LegacyRenderSources.Views views(Layers layers) {
        var base = LegacyRenderSources.view("sheath", layers.base());
        var glow = LegacyRenderSources.view("sheath_luminous", layers.luminous());
        if (base == null && glow == null || base == null && !layers.base().isEmpty()
                || glow == null && !layers.luminous().isEmpty()) return null;
        return new LegacyRenderSources.Views(base, glow,
                LegacyRenderSources.triangleCount(base) + LegacyRenderSources.triangleCount(glow));
    }

    private static Object identity(LegacyRenderSources.Source source) {
        return source == null ? null : source.identity();
    }

    static void clear() {
        PROFILES.clear();
        PAIRS.clear();
    }

    private NamedSheathRender() {}
}
