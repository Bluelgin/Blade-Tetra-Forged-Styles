package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.visual.MaterialAppearance;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** Ordinary world sheath pass only. The underlying SlashBlade mesh and texture are unchanged. */
final class SayaCordRender {
    private static final ResourceLocation WHITE = id("textures/misc/saya_cord_white.png");
    private static final Map<String, Optional<SayaCordMesh>> MESHES = new HashMap<>();
    private static final SayaCordMotion LOCAL_MOTION = new SayaCordMotion();
    private static final String NATIVE_PREFIX = "model/modular/alpha9/";
    private static final float AY = .3470089F, AZ = .9378618F;

    static void draw(RenderOverrideEvent event, MaterialAppearance a) {
        var mc = Minecraft.getInstance();
        var stack = event.getStack();
        // Resolve the exact selected body, including custom-length styles. Material form alone
        // does not identify geometry, and a foreign model must never receive ordinary attachments.
        String name = stack.getCapability(ItemSlashBlade.BLADESTATE)
                .resolve().flatMap(state -> state.getModel())
                .filter(model -> BladeTetra.MOD_ID.equals(model.getNamespace()))
                .map(model -> key(model.getPath())).orElse(null);
        if (name == null) return;
        var shape = MESHES.computeIfAbsent(name, key -> load(mc, key)).orElse(null);
        if (shape == null) return;
        var p = mc.player;
        // Do not let camera movement shake anyone else's sheath or the display stand.
        boolean local = p != null && !mc.isPaused() && mc.getCameraEntity() == p
                && stack == p.getMainHandItem();
        if (local) {
            LOCAL_MOTION.sample(p, stack, mc.options.getCameraType().ordinal(), p.getYRot(), System.nanoTime());
        }
        var style = MaterialTextureCompositor.materialStyle(a.saya(), a.materialIds().saya(), 0x9D6635, true);
        int color = OrdinarySurfaceArtV2.get(mc.getResourceManager())
                .forMaterial(a.saya(), a.materialIds().saya()).referenceColor(style.palette().mid());
        int[] tones = colors(color);
        var pose = event.getPoseStack().last();
        var out = event.getBuffer().getBuffer(RenderType.entityCutoutNoCull(WHITE));
        render(shape, local, pose, out, event.getPackedLightIn(), tones);
    }

    static String key(String path) {
        if (!path.startsWith(NATIVE_PREFIX)) return null;
        String file = path.substring(NATIVE_PREFIX.length());
        if (!file.matches("(katana|orthodox|nodachi|wakizashi)_(basic|quickdraw|spirit)_(simple|light|guard)_(wrapped|swift|stable)\\.obj"))
            return null;
        return file.split("_", 3)[0] + "_" + file.split("_", 3)[1];
    }

    static int[] colors(int base) {
        int value = (Palette.channel(base, 16) * 30 + Palette.channel(base, 8) * 59
                + Palette.channel(base, 0) * 11) / 100;
        // Lighten saturated/dark material rather than using universal white.
        int lift = Palette.lerp(base, 0xE9E6D8, .41F);
        int mid = Palette.lerp(lift, Palette.scale(base, .74F), Math.max(0, Math.min(1, (value - 148) / 29F)));
        return new int[]{Palette.scale(mid, .77F), mid, Palette.lerp(mid, 0xF5ECDD, .31F)};
    }

    private static Optional<SayaCordMesh> load(Minecraft mc, String id) {
        try {
            var r = mc.getResourceManager().getResource(SayaCordRender.id("saya_cords/" + id + ".cord"));
            if (r.isEmpty()) return Optional.empty();
            try (var reader = r.get().openAsReader()) {
                return Optional.of(SayaCordMesh.read(reader));
            }
        } catch (IOException | RuntimeException invalid) {
            LogUtils.getLogger().warn("Skipping invalid saya cord {}", id, invalid);
            return Optional.empty();
        }
    }

    private static void render(SayaCordMesh mesh, boolean local, PoseStack.Pose pose, VertexConsumer out,
                               int light, int[] tones) {
        float[] coordinates = new float[mesh.points().size() * 3];
        for (int i = 0, offset = 0; i < mesh.points().size(); i++, offset += 3) {
            var v = mesh.points().get(i);
            float x = v.x(), y = v.y(), z = v.z();
            double direction = local && v.weight() > 0 ? LOCAL_MOTION.angle(v.lane()) : 0;
            if (direction != 0) {
                double r = Math.toRadians(direction) * v.weight();
                float c = (float) Math.cos(r), s = (float) Math.sin(r);
                float ax = x - mesh.px(), ay = y - mesh.py(), az = z - mesh.pz();
                float d = (AY * ay + AZ * az) * (1 - c);
                x = mesh.px() + c * ax + s * (AY * az - AZ * ay);
                y = mesh.py() + c * ay + s * AZ * ax + AY * d;
                float tiltedZ = mesh.pz() + c * az - s * AY * ax + AZ * d;
                // The original face-facing depth is the near-side guard against clips into the sheath.
                z = Math.max(tiltedZ, Math.min(z, mesh.pz() - 1.65F))
                        + (float)(.73 * v.weight() * Math.abs(direction) / 34D);
            }
            coordinates[offset] = x;
            coordinates[offset + 1] = y;
            coordinates[offset + 2] = z;
        }
        for (var tri : mesh.faces()) {
            int a = tri.a() * 3, b = tri.b() * 3, c = tri.c() * 3;
            float ux = coordinates[b] - coordinates[a], uy = coordinates[b+1] - coordinates[a+1],
                    uz = coordinates[b+2] - coordinates[a+2];
            float vx = coordinates[c] - coordinates[a], vy = coordinates[c+1] - coordinates[a+1],
                    vz = coordinates[c+2] - coordinates[a+2];
            float nx = uy*vz - uz*vy, ny = uz*vx - ux*vz, nz = ux*vy - uy*vx;
            float l = (float)Math.sqrt(nx*nx + ny*ny + nz*nz);
            if (l < .00001F) continue;
            nx /= l;
            ny /= l;
            nz /= l;
            int rgb = tones[tri.tone()];
            vertex(out, pose, coordinates, a, rgb, light, nx, ny, nz);
            vertex(out, pose, coordinates, b, rgb, light, nx, ny, nz);
            vertex(out, pose, coordinates, c, rgb, light, nx, ny, nz);
            // The standard cutout buffer uses quads; a repeated corner makes the second triangle empty.
            vertex(out, pose, coordinates, c, rgb, light, nx, ny, nz);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float[] data, int i, int rgb,
                               int light, float nx, float ny, float nz) {
        out.vertex(pose.pose(), data[i], data[i+1], data[i+2])
                .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255)
                .uv(.5F, .5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), nx, ny, nz).endVertex();
    }

    static void clear() {
        MESHES.clear();
        LOCAL_MOTION.reset();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, path);
    }
}
