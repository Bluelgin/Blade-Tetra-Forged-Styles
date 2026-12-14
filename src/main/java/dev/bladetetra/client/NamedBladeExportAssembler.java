package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.NamedLegacyParts;
import dev.bladetetra.visual.MaterialAppearance;
import mods.flammpfeil.slashblade.client.renderer.model.obj.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Flatten named parts through the same socket pipeline as the live client. */
public final class NamedBladeExportAssembler {
    public record Bake(byte[] model, byte[] texture, List<ResourceLocation> sourceTextures,
                       Map<String, List<ResourceLocation>> selectedInputs) {}
    private static final List<String> STATES = List.of("blade", "blade_damaged", "blade_fragment",
            "sheath", "item_blade", "item_bladens", "item_damaged");
    public static Bake bake(ItemStack stack, ResourceLocation modelId, ResourceManager resources) throws IOException {
        var parts = NamedLegacyParts.fromStack(stack);
        var named = new EnumMap<LegacySourceMesh.Component, LegacyImprintKind>(LegacySourceMesh.Component.class);
        var blade = NamedLegacyParts.bladeFromStack(stack);
        if (blade != null) named.put(LegacySourceMesh.Component.BLADE, blade);
        if (parts.tsuba() != null) named.put(LegacySourceMesh.Component.HILT, parts.tsuba());
        if (parts.saya() != null) named.put(LegacySourceMesh.Component.SAYA, parts.saya());
        if (named.isEmpty()) throw new IOException("Missing named model sources");
        // The semantic source can be a descriptor. Freeze the OBJ actually selected by
        // Model Assembly 2.0 (including any installed JSON adapter) into the certificate.
        var selectedInputs = new LinkedHashMap<String, List<ResourceLocation>>();
        for (var entry : named.entrySet()) {
            var kind = entry.getValue();
            selectedInputs.put(slot(entry.getKey()), sourceInputs(resources, kind));
        }

        WavefrontObject raw;
        try (var stream = resources.getResourceOrThrow(modelId).open()) {
            raw = new WavefrontObject(modelId.toString(), stream);
        }
        var profile = MaterialAppearance.fromStack(stack).tsubaProfile();
        boolean ordinary = AwakenedWeaponArt.fromStack(stack) == AwakenedWeaponArt.Theme.NONE;
        var world = OrdinaryBladeModelView.forAssembly(raw, "blade", profile,
                AwakenedWeaponArt.Theme.NONE, ordinary);
        var icon = OrdinaryBladeModelView.forAssembly(raw, "item_blade", profile,
                AwakenedWeaponArt.Theme.NONE, ordinary);
        // Use the same unprojected socket pair as the live renderer. Preserve
        // the requested source evidence even when the visible shell is stock.
        var sheath = NamedSheathRender.resolve(blade, parts.saya(), raw);
        var saya = selectedSaya(sheath, parts.saya());
        var textures = new LinkedHashMap<ResourceLocation, NativeImage>();
        try (var stock = NativeImage.read(new ByteArrayInputStream(MaterialTextureManager.bakeCombinedAtlas(stack, resources, RaisedCordAtlas.supportsModel(raw))))) {
            for (var source : named.values()) if (!textures.containsKey(source.texture())) {
                try (var stream = resources.getResourceOrThrow(source.texture()).open()) {
                    textures.put(source.texture(), NativeImage.read(stream));
                }
            }
            var layout = SealedAtlas.pack(stock.getWidth(), stock.getHeight(), textures);
            int width = layout.width(), height = layout.height();
            var mapper = new SealedUvMapper(width, height);
            try (var atlas = new NativeImage(width, height, true)) {
                copy(atlas, stock, 0);
                layout.copyNamed(atlas, textures);
                var output = new LinkedHashMap<String, List<Face>>();
                for (String state : STATES) {
                    boolean inventory = state.startsWith("item_");
                    if (state.equals("sheath") && sheath.replacement() != null) {
                        var views = sheath.replacement();
                        if (saya == null) {
                            append(output, state, stockFaces(faces(views.base()), stock, width, height, false));
                            append(output, state + "_luminous",
                                    stockFaces(faces(views.luminous()), stock, width, height, false));
                        } else {
                            appendViews(output, state, views, new Matrix4f(), mapper,
                                    layout.tiles().get(saya.texture()), "saya " + saya.id());
                        }
                        continue;
                    }
                    var target = inventory ? icon : world;
                    for (var component : components(state)) {
                        boolean isSaya = component == LegacySourceMesh.Component.SAYA;
                        var requested = named.get(component);
                        // Keep requested sources in the certificate even when the live
                        // containment check chose the modular edge or shell for this pair.
                        var kind = switch (component) {
                            case BLADE -> sheath.selectedBlade(requested);
                            case SAYA -> saya;
                            case HILT -> requested;
                        };
                        var mounted = kind == null ? null : NamedBladeRenderPlan.mounted(
                                LegacyRenderSources.resolve(kind), component, isSaya ? raw : target, state);
                        if (mounted == null) {
                            boolean collar = component == LegacySourceMesh.Component.BLADE
                                    && NamedBladeRenderPlan.keepCollar(target, state, parts.tsuba());
                            var fallback = NamedBladeRenderPlan.modularFaces(target, component, state, collar);
                            if (kind != null && List.of("blade", "sheath", "item_blade").contains(state)) {
                                throw new IOException("Cannot embed " + slot(component) + " " + kind.id()
                                        + ": missing required " + state + " geometry");
                            }
                            if (fallback.isEmpty() && requested != null && !state.equals("blade_fragment"))
                                throw new IOException("Missing model fallback for " + requested.id() + " / " + state);
                            append(output, state, stockFaces(fallback, stock, width, height, inventory));
                        } else {
                            appendViews(output, state, mounted.views(), mounted.mount().matrix(), mapper,
                                    layout.tiles().get(kind.texture()), slot(component) + " " + kind.id());
                        }
                    }
                }
                // The charge effect samples a separate animated texture, not the packed atlas.
                append(output, "effect", NamedChargeEffect.faces(raw, sheath, parts.saya()));
                for (var group : world.groupObjects) {
                    if (group == null || group.faces == null || group.faces.isEmpty()
                            || "effect".equals(group.name) || InventoryBladeModel.isIcon(group.name)
                            || output.containsKey(group.name)
                            || STATES.contains(group.name)) continue;
                    append(output, group.name, stockFaces(group.faces, stock, width, height, false));
                }
                for (var group : icon.groupObjects) {
                    if (group == null || group.faces == null || group.faces.isEmpty()
                            || !InventoryBladeModel.isIcon(group.name) || output.containsKey(group.name)
                            || STATES.contains(group.name)) continue;
                    append(output, group.name, stockFaces(group.faces, stock, width, height, true));
                }
                if (!output.containsKey("blade") || !output.containsKey("sheath")
                        || !output.containsKey("item_blade")) throw new IOException("Incomplete sealed model groups");
                return new Bake(serialize(output, selectedInputs), atlas.asByteArray(), List.copyOf(textures.keySet()),
                        Map.copyOf(selectedInputs));
            }
        } finally {
            textures.values().forEach(NativeImage::close);
        }
    }

    static byte[] serialize(Map<String, List<Face>> output,
                            Map<String, List<ResourceLocation>> sources) throws IOException {
        try {
            byte[] model = RuntimeWavefrontViewFactory.serialize(output).getBytes(StandardCharsets.UTF_8);
            if (model.length > 8 * 1024 * 1024)
                throw new IOException("Sealed OBJ exceeds 8 MiB; simplify the source meshes: " + sources);
            return model;
        } catch (IllegalArgumentException problem) {
            throw new IOException("Cannot serialize sealed geometry (" + problem.getMessage() + "): " + sources, problem);
        }
    }

    static LegacyImprintKind selectedSaya(NamedSheathRender.Plan plan, LegacyImprintKind requested) throws IOException {
        // A measured fallback is portable. A missing provider or a broken
        // required mount must still stop export rather than silently substituting.
        if (plan.selection() == NamedSheathRender.Selection.UNAVAILABLE) {
            throw new IOException("Cannot embed a named source without its required sheath geometry: " + requested.id());
        }
        return plan.selected(requested);
    }

    static List<ResourceLocation> sourceInputs(ResourceManager resources, LegacyImprintKind kind) throws IOException {
        var rules = LegacyModelRules.load(resources, kind);
        ResourceLocation actualGeometry = rules.geometryModel(kind.model());
        var paths = new ArrayList<ResourceLocation>();
        paths.add(actualGeometry);
        paths.add(kind.texture());
        String prefix = "bladetetra/legacy_models/" + kind.model().getPath();
        var defaultRules = ResourceLocation.fromNamespaceAndPath(kind.model().getNamespace(),
                prefix + ".json");
        var namedRules = ResourceLocation.fromNamespaceAndPath(kind.model().getNamespace(),
                prefix + "/" + kind.name().getNamespace() + "/" + kind.name().getPath() + ".json");
        for (var adapter : List.of(defaultRules, namedRules))
            if (resources.getResource(adapter).isPresent()) paths.add(adapter);
        return List.copyOf(paths);
    }

    private static List<LegacySourceMesh.Component> components(String state) {
        return switch (state) {
            case "sheath" -> List.of(LegacySourceMesh.Component.SAYA);
            case "blade_fragment" -> List.of(LegacySourceMesh.Component.BLADE);
            case "item_blade" -> List.of(LegacySourceMesh.Component.BLADE,
                    LegacySourceMesh.Component.HILT, LegacySourceMesh.Component.SAYA);
            default -> List.of(LegacySourceMesh.Component.BLADE, LegacySourceMesh.Component.HILT);
        };
    }

    private static String slot(LegacySourceMesh.Component component) {
        return switch (component) {
            case BLADE -> "blade";
            case HILT -> "tsuba";
            case SAYA -> "saya";
        };
    }

    private static void appendViews(Map<String, List<Face>> output, String state, LegacyRenderSources.Views views,
            Matrix4f matrix, SealedUvMapper mapper, SealedAtlas.Tile tile, String source) throws IOException {
        append(output, state, mapper.map(faces(views.base()), matrix, tile, source + " / " + state));
        append(output, state + "_luminous", mapper.map(faces(views.luminous()), matrix, tile,
                source + " / " + state + "_luminous"));
    }

    private static List<Face> faces(WavefrontObject view) {
        if (view == null) return List.of();
        return view.groupObjects.stream().flatMap(group -> group.faces.stream()).toList();
    }

    static List<Face> stockFaces(List<Face> faces, NativeImage stock,
            int width, int height, boolean inventory) {
        var out = new ArrayList<Face>();
        for (var input : faces) {
            var face = new Face();
            face.vertices = input.vertices;
            face.vertexNormals = input.vertexNormals;
            face.faceNormal = input.faceNormal;
            face.textureCoordinates = new TextureCoordinate[input.vertices.length];
            for (int i = 0; i < input.vertices.length; i++) {
                var uv = input.textureCoordinates == null ? null : input.textureCoordinates[i];
                if (uv == null || !Float.isFinite(uv.u) || !Float.isFinite(uv.v))
                    throw new IllegalArgumentException("Stock model contains an untextured face");
                face.textureCoordinates[i] = new TextureCoordinate(
                        (uv.u * stock.getWidth()) / width,
                        (uv.v * stock.getHeight() / 2f
                                + (inventory ? stock.getHeight() / 2f : 0)) / height);
            }
            out.add(face);
        }
        return out;
    }
    private static void append(Map<String, List<Face>> all, String name, List<Face> faces) {
        if (!faces.isEmpty()) all.computeIfAbsent(name, k -> new ArrayList<>()).addAll(faces);
    }
    static void copy(NativeImage dst, NativeImage src, int dx) {
        for (int y = 0; y < src.getHeight(); y++) for (int x = 0; x < src.getWidth(); x++)
            dst.setPixelRGBA(dx + x, y, src.getPixelRGBA(x, y));
    }
    private NamedBladeExportAssembler() {}
}
