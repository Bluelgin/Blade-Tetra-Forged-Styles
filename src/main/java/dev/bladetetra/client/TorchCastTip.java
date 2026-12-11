package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A crooked, twine-bound vanilla torch. A separate draw, never a mutation of a shared blade model. */
final class TorchCastTip {
    private static final ResourceLocation TORCH = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/torch.png");
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, "textures/misc/saya_cord_white.png");
    private static final Map<WavefrontObject, Map<Boolean, List<Quad>>> MESHES = new WeakHashMap<>();
    private TorchCastTip() {}

    static boolean intact(String target) {
        return "blade".equals(target) || "item_blade".equals(target) || "item_bladens".equals(target);
    }

    static boolean pass(String target, boolean markedModel, boolean ordinaryParts, boolean ordinarySoul) {
        return intact(target) && markedModel && ordinaryParts && ordinarySoul;
    }

    // Caller has already excluded fish, foxes, named souls, the Revelation model and unmarked resource packs.
    static void draw(RenderOverrideEvent event) {
        String target = event.getOriginalTarget();
        if (!ForgingImprovements.has(event.getStack(), ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.TECHNIQUE_TORCH_CAST)) return;
        var modelId = event.getStack().getCapability(ItemSlashBlade.BLADESTATE).resolve().flatMap(s -> s.getModel());
        if (modelId.isEmpty() || !compatible(modelId.get())) return;
        boolean icon = !"blade".equals(target);
        var raw = event.getOriginalModel();
        var mesh = MESHES.computeIfAbsent(raw, k -> new HashMap<>()).computeIfAbsent(icon,
                k -> build(raw, target));
        if (mesh.isEmpty()) return;
        PoseStack.Pose pose = event.getPoseStack().last();
        for (int pass = 0; pass < 2; pass++) {
            boolean cord = pass == 1;
            var out = event.getBuffer().getBuffer(RenderType.entityCutoutNoCull(cord ? WHITE : TORCH));
            for (Quad q : mesh) if (q.cord == cord) {
                int light = q.ember ? LightTexture.FULL_BRIGHT : event.getPackedLightIn();
                vertex(out, pose, q.a, q.u0, q.v0, q, light);
                vertex(out, pose, q.b, q.u1, q.v0, q, light);
                vertex(out, pose, q.c, q.u1, q.v1, q, light);
                vertex(out, pose, q.d, q.u0, q.v1, q, light);
            }
        }
    }

    static boolean compatible(ResourceLocation id) {
        return BladeTetra.MOD_ID.equals(id.getNamespace()) && SayaCordRender.key(id.getPath()) != null;
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, P p, float u, float v, Quad q, int light) {
        int rgb = q.rgb;
        out.vertex(pose.pose(), p.x, p.y, p.z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), q.normal.x, q.normal.y, q.normal.z).endVertex();
    }

    static List<Quad> build(WavefrontObject model, String group) {
        if (!intact(group)) return List.of();
        // U is root-to-tip, V is spine-to-edge on the ordinary atlas. Read two actual steel
        // sections of *this* native draw group: the four world tips and their GUI projections differ.
        var steel = LegacyModelPartRenderer.faces(model, group).stream().filter(DispersedBladeGeometry::steel).toList();
        Section outer = section(steel, 7F / 128), inner = section(steel, 16F / 128);
        if (outer == null || inner == null) return List.of();
        P hilt = inner.center.sub(outer.center).flatUnit();
        P across = new P(-hilt.y, hilt.x, 0);
        if (across.dot(outer.across) < 0) across = across.mul(-1);
        if (hilt.dot(hilt) < .99F || Math.abs(across.dot(outer.across)) < 1) return List.of();
        // The native GUI artist foreshortens the weapon, but the little block torch stays square.
        float scale = group.equals("blade") ? 1 : .70F;
        float bladeHalf = Math.abs(across.dot(outer.across)) * .5F / scale;
        Mount m = new Mount(outer.center, hilt, across, scale, outer.depth / scale);
        List<Quad> out = new ArrayList<>();
        // Vanilla is two pixels square and ten tall. Only the top three lit texels are full-bright.
        torchSegment(out, m, -17, 25, 15.98F, 9, false);
        torchSegment(out, m, 25, 43, 9, 6.02F, true);
        P[] bottom = torchRing(m,-17), top = torchRing(m,43);
        out.add(new Quad(false, false, 0xFFFFFF, bottom[3], bottom[2], bottom[1], bottom[0], 7.02F,14.02F,8.98F,15.98F));
        out.add(new Quad(false, true, 0xFFFFFF, top[0], top[1], top[2], top[3], 7.02F,6.02F,8.98F,7.98F));
        bind(out, m, -4.5F, bladeHalf, 0x88643D);
        bind(out, m, 4.5F, bladeHalf, 0xB89764);
        return List.copyOf(out);
    }

    // Nearest full ring; its two opposite steel edges supply a stable socket even after item projection.
    private static Section section(List<Face> steel, float u) {
        float nearest = Float.NaN, dist = Float.POSITIVE_INFINITY;
        for (Face f : steel) for (var uv : f.textureCoordinates) {
            float d = Math.abs(uv.u - u);
            if (d < dist) { dist = d; nearest = uv.u; }
        }
        float lo = Float.POSITIVE_INFINITY, hi = Float.NEGATIVE_INFINITY;
        float z0 = Float.POSITIVE_INFINITY, z1 = Float.NEGATIVE_INFINITY;
        P p = null, q = null;
        for (Face f : steel) for (int i = 0; i < f.vertices.length; i++) {
            var uv = f.textureCoordinates[i]; if (Math.abs(uv.u - nearest) > 1e-5F) continue;
            var v = f.vertices[i]; z0 = Math.min(z0,v.z); z1 = Math.max(z1,v.z);
            if (uv.v < lo) { lo = uv.v; p = new P(v.x,v.y,0); }
            if (uv.v > hi) { hi = uv.v; q = new P(v.x,v.y,0); }
        }
        if (p == null || q == null || hi-lo < .001F) return null;
        return new Section(new P((p.x+q.x)*.5F,(p.y+q.y)*.5F,(z0+z1)*.5F), q.sub(p), (z1-z0)*.5F);
    }

    // Hiltward X / across-blade Y / front face Z. A 31-degree cant lets the pointed steel
    // and the flat orange lamp read as two silhouettes instead of making a flaming-sword paint job.
    private static final float C = .8571673F, S = .5150381F, HALF = 6;
    private static P[] torchRing(Mount m, float t) {
        P[] ring = new P[4];
        int[][] cross = {{-1,-1},{-1,1},{1,1},{1,-1}};
        for (int i=0;i<4;i++) {
            float w = cross[i][0]*HALF;
            ring[i] = m.at(-C*t + S*w, S*t + C*w, m.depth + HALF + cross[i][1]*HALF);
        }
        return ring;
    }
    private static void torchSegment(List<Quad> out, Mount m, float t0, float t1, float v0, float v1, boolean lit) {
        P[] a=torchRing(m,t0), b=torchRing(m,t1);
        for (int i=0;i<4;i++) {
            int j=(i+1)%4;
            out.add(new Quad(false,lit,0xffffff,a[i],a[j],b[j],b[i],7.02F,v0,8.98F,v1));
        }
    }

    // Each band goes behind the steel and over the wood, unlike two rings painted on a stick.
    private static void bind(List<Quad> out, Mount m, float x, float steel, int rgb) {
        float wood = -x*S/C, w = HALF/C, back = -m.depth-.8F, face = m.depth+2*HALF+.8F;
        float lo = wood-w-.5F, hi=wood+w+.5F;
        float[][] section = {{-steel-.5F,back},{steel+.5F,back},{hi,m.depth+1},{hi,face-1},
                {hi-.8F,face},{lo+.8F,face},{lo,face-1},{lo,m.depth+1}};
        for (int i=0;i<section.length;i++) {
            int j=(i+1)%section.length;
            float[] a=section[i], b=section[j];
            // A shallow bias across the front gives the lashings a hand-tied, uneven winding.
            float aa=x+.11F*a[0], bb=x+.11F*b[0];
            out.add(new Quad(true,false,rgb,m.at(aa+1.55F,a[0],a[1]),m.at(aa-1.55F,a[0],a[1]),
                    m.at(bb-1.55F,b[0],b[1]),m.at(bb+1.55F,b[0],b[1]),8,8,8,8));
        }
    }

    record P(float x, float y, float z) {
        P sub(P b) {return new P(x-b.x,y-b.y,z-b.z);}
        P mul(float a) {return new P(a*x,a*y,a*z);}
        float dot(P b) {return x*b.x+y*b.y+z*b.z;}
        P cross(P b) {return new P(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        P unit(){float l=(float)Math.sqrt(dot(this));return l>1e-6F ? mul(1/l) : new P(0,0,0);}
        P flatUnit(){return new P(x,y,0).unit();}
    }
    private record Section(P center,P across,float depth) {}
    private record Mount(P center,P x,P y,float scale,float depth) {
        P at(float a,float b,float d){return new P(center.x+(x.x*a+y.x*b)*scale,
                center.y+(x.y*a+y.y*b)*scale,center.z+d*scale);}
    }
    record Quad(boolean cord, boolean ember, int rgb, P a, P b, P c, P d,
                float u0, float v0, float u1, float v1, P normal) {
        Quad(boolean cord,boolean ember,int rgb,P a,P b,P c,P d,float u0,float v0,float u1,float v1) {
            this(cord,ember,rgb,a,b,c,d,u0/16,v0/16,u1/16,v1/16,b.sub(a).cross(c.sub(a)).unit());
        }
    }
    static void clear(){MESHES.clear();}
}
