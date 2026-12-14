package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.NamedLegacyParts;
import dev.bladetetra.item.SaltyFishParts;
import dev.bladetetra.visual.MaterialAppearance;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.bladetetra.client.LegacyModelPartRenderer.*;

public final class SaltyFishExportArt {
    private static final List<String> TARGETS = List.of("blade", "blade_damaged", "blade_fragment", "sheath",
            "item_blade", "item_bladens", "item_damaged");

    public record Bake(byte[] model, byte[] texture, List<ResourceLocation> sources,
                       Map<String, List<ResourceLocation>> namedInputs) {}
    private record Fitting(SaltyFishParts.Length length, ResourceLocation modelId, ResourceLocation textureId,
                           WavefrontObject mesh) {}

    public static Bake bake(ItemStack stack, ResourceLocation baseModel, ResourceManager resources) throws IOException {
        var raw = read(resources, baseModel);
        var stockMesh = OrdinaryBladeModelView.forAssembly(raw, "blade", MaterialAppearance.fromStack(stack).tsubaProfile(),
                AwakenedWeaponArt.Theme.NONE, false); // Still the legacy guard, with reversible V2 grip metadata.
        var blade = fitting(resources, stack, SaltyFishParts.blade(stack), "blade");
        var saya = fitting(resources, stack, SaltyFishParts.saya(stack), "saya");
        LegacyImprintKind namedGuard = NamedLegacyParts.fromStack(stack).tsuba();
        LegacyImprintKind guard = namedGuard == null ? SaltyFishParts.salvagedGuard(stack) : namedGuard;
        var inheritedBlade = blade == null ? NamedLegacyParts.bladeFromStack(stack) : null;
        var inheritedSaya = saya == null ? NamedLegacyParts.fromStack(stack).saya() : null;
        // The fish assembly has its own fit policy. Do not drop the original source evidence.
        var selectedBlade = fishBlade(inheritedBlade);
        var named = new LinkedHashMap<String, LegacyImprintKind>();
        if (guard != null) named.put("tsuba", guard);
        if (inheritedBlade != null) named.put("blade", inheritedBlade);
        if (inheritedSaya != null) named.put("saya", inheritedSaya);
        var inputs = new LinkedHashMap<String, List<ResourceLocation>>();
        for (var entry : named.entrySet()) {
            inputs.put(entry.getKey(), NamedBladeExportAssembler.sourceInputs(resources, entry.getValue()));
        }
        var sources = new ArrayList<ResourceLocation>();
        var textures = new LinkedHashMap<ResourceLocation, NativeImage>();
        try (var stock = NativeImage.read(new ByteArrayInputStream(MaterialTextureManager.bakeCombinedAtlas(stack, resources, false)));
             var bladeImage = texture(resources, blade, sources);
             var sayaImage = texture(resources, saya, sources)) {
            int bladeX = stock.getWidth();
            int sayaX = bladeX + (bladeImage == null ? 0 : bladeImage.getWidth());
            for (var kind : named.values()) {
                var id = kind.texture();
                if (!textures.containsKey(id)) textures.put(id, texture(resources, id));
            }
            var layout = SealedAtlas.pack(sayaX + (sayaImage == null ? 0 : sayaImage.getWidth()),
                    Math.max(stock.getHeight(), Math.max(bladeImage == null ? 0 : bladeImage.getHeight(),
                            sayaImage == null ? 0 : sayaImage.getHeight())), textures);
            int width = layout.width(), height = layout.height();
            var mapper = new SealedUvMapper(width, height);
            var tiles = layout.tiles();
            try (var atlas = new NativeImage(width, height, true)) {
                NamedBladeExportAssembler.copy(atlas, stock, 0);
                if (bladeImage != null) NamedBladeExportAssembler.copy(atlas, bladeImage, bladeX);
                if (sayaImage != null) NamedBladeExportAssembler.copy(atlas, sayaImage, sayaX);
                layout.copyNamed(atlas, textures);
                var guardTile = guard == null ? null : tiles.get(guard.texture());
                var stockTile = new SealedAtlas.Tile(stock.getWidth(), stock.getHeight() / 2, 0, 0);
                var bladeTile = tile(bladeImage, bladeX);
                var sayaTile = tile(sayaImage, sayaX);
                var output = new LinkedHashMap<String, List<Face>>();
                for (String target : TARGETS) {
                    var pose = new Matrix4f();
                    var faces = new ArrayList<Face>();
                    var luminous = new ArrayList<Face>();
                    if (!"sheath".equals(target)) {
                        boolean icon = InventoryBladeModel.isIcon(target);
                        String group = "item_damaged".equals(target) ? "blade_damaged" : icon ? "blade" : target;
                        boolean cover = "item_blade".equals(target);
                        if (icon) {
                            var frame = fishIconFrame(raw, blade == null ? null : blade.length(),
                                    saya == null ? null : saya.length(), group, cover);
                            pose.translate(0, 0, 16).rotateZ((float) Math.toRadians(135))
                                    .scale(frame.scale()).translate(frame.offset(), -4, 0);
                        }
                        Float coveredTo = cover ? fishCover(raw, saya == null ? null : saya.length()) : null;
                        var fittedGuard = fishGuardViews(guard, group);
                        boolean hideGuard = fittedGuard != null && !fittedGuard.empty();
                        if (guard != null && !hideGuard && !"blade_fragment".equals(group)) {
                            throw new IOException("Missing Salty Fish guard geometry for " + guard.id());
                        }
                        var mountedBlade = coveredTo == null
                                ? mount(selectedBlade, LegacySourceMesh.Component.BLADE, raw, group) : null;
                        faces.addAll(mapper.map(
                                stockFishFaces(stockMesh, group, blade != null || mountedBlade != null,
                                        hideGuard, coveredTo), pose,
                                stockTile, "stock / " + target));
                        if (blade != null) {
                            faces.addAll(mapper.map(
                                    fishPartFaces(blade.mesh(), blade.length(), group, coveredTo), pose,
                                    bladeTile, "fish blade / " + target));
                        }
                        if (mountedBlade != null) appendNamed(faces, luminous, pose, mountedBlade,
                                tiles.get(inheritedBlade.texture()), mapper, "blade " + inheritedBlade.id() + " / " + target);
                        if (hideGuard) appendViews(faces, luminous, pose, fittedGuard, guardTile, mapper,
                                "tsuba " + guard.id() + " / " + target);
                    }
                    if ("sheath".equals(target) || "item_blade".equals(target)) {
                        var mountedSaya = mount(inheritedSaya, LegacySourceMesh.Component.SAYA, raw, "sheath");
                        if (mountedSaya != null) {
                            appendNamed(faces, luminous, pose, mountedSaya, tiles.get(inheritedSaya.texture()),
                                    mapper, "saya " + inheritedSaya.id() + " / " + target);
                        } else {
                            faces.addAll(mapper.map(
                                    faces(saya == null ? stockMesh : saya.mesh(), "sheath"), pose,
                                    saya == null ? stockTile : sayaTile, "fish saya / " + target));
                        }
                    }
                    if (!faces.isEmpty()) output.put(target, faces);
                    if (!luminous.isEmpty()) output.put(target + "_luminous", luminous);
                }
                var effect = NamedChargeEffect.fishFaces(raw, saya == null ? null : saya.mesh(), inheritedSaya);
                if (!effect.isEmpty()) output.put("effect", effect);
                for (var group : stockMesh.groupObjects) {
                    if (!"effect".equals(group.name) && !TARGETS.contains(group.name) && !InventoryBladeModel.isIcon(group.name)
                            && !group.faces.isEmpty()) {
                        output.put(group.name, NamedBladeExportAssembler.stockFaces(group.faces, stock,
                                width, height, false));
                    }
                }
                if (!output.keySet().containsAll(List.of("blade", "blade_damaged", "sheath", "item_blade"))) {
                    throw new IOException("Incomplete Salty Fish model groups");
                }
                return new Bake(NamedBladeExportAssembler.serialize(output, inputs),
                        atlas.asByteArray(), List.copyOf(sources), Map.copyOf(inputs));
            }
        } finally {
            textures.values().forEach(NativeImage::close);
        }
    }

    private static NamedBladeRenderPlan.Mounted mount(LegacyImprintKind kind, LegacySourceMesh.Component part,
            WavefrontObject raw, String group) throws IOException {
        if (kind == null) return null;
        var source = LegacyRenderSources.resolve(kind);
        var mounted = NamedBladeRenderPlan.mounted(source, part, raw, group);
        if (mounted == null && ("blade".equals(group) || "sheath".equals(group))) {
            throw new IOException("Cannot mount " + kind.id() + " on the Salty Fish " + group + " fitting (" + source.support(part)
                    + (source.reason().isEmpty() ? "" : ": " + source.reason()) + ")");
        }
        return mounted;
    }

    private static void appendNamed(List<Face> base, List<Face> luminous, Matrix4f pose,
            NamedBladeRenderPlan.Mounted mounted, SealedAtlas.Tile tile, SealedUvMapper mapper, String source)
            throws IOException {
        appendViews(base, luminous, new Matrix4f(pose).mul(mounted.mount().matrix()), mounted.views(),
                tile, mapper, source);
    }

    static void appendViews(List<Face> base, List<Face> luminous, Matrix4f matrix,
            LegacyRenderSources.Views views, SealedAtlas.Tile tile, SealedUvMapper mapper, String source)
            throws IOException {
        for (var view : List.of(false, true)) {
            var mesh = view ? views.luminous() : views.base();
            if (mesh == null) continue;
            var output = view ? luminous : base;
            output.addAll(mapper.map(
                    mesh.groupObjects.stream().flatMap(group -> group.faces.stream()).toList(),
                    matrix, tile, view ? source + "_luminous" : source));
        }
    }

    private static Fitting fitting(ResourceManager resources, ItemStack stack, SaltyFishParts.Length length,
                                   String part) throws IOException {
        if (length == null) return null;
        var id = fishModel(length, part);
        return new Fitting(length, id, fishTexture(stack, length, part), read(resources, id));
    }

    private static WavefrontObject read(ResourceManager resources, ResourceLocation id) throws IOException {
        try (var input = resources.getResourceOrThrow(id).open()) {
            return new WavefrontObject(id.toString(), input);
        }
    }

    private static NativeImage texture(ResourceManager resources, Fitting fitting, List<ResourceLocation> sources)
            throws IOException {
        if (fitting == null) return null;
        sources.add(fitting.modelId());
        sources.add(fitting.textureId());
        return texture(resources, fitting.textureId());
    }

    private static NativeImage texture(ResourceManager resources, ResourceLocation id) throws IOException {
        try (var input = resources.getResourceOrThrow(id).open()) {
            return NativeImage.read(input);
        }
    }

    private static SealedAtlas.Tile tile(NativeImage image, int x) {
        return image == null ? null : new SealedAtlas.Tile(image.getWidth(), image.getHeight(), x, 0);
    }

    private SaltyFishExportArt() {}
}
