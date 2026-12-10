package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.GroupObject;
import mods.flammpfeil.slashblade.client.renderer.model.obj.TextureCoordinate;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Vertex;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector4f;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Rides Resharped's actual SlashEffect art without creating any attack/projectile entity. */
final class FlyingSwallowNativeSlash {
    static final ResourceLocation MODEL = new ResourceLocation("slashblade", "model/util/slash.obj");
    static final ResourceLocation TEXTURE = new ResourceLocation("slashblade", "model/util/slash.png");
    private static final float SX=.023F, SY=.0105F, SZ=.0176F;
    // Native slash.obj describes an arc *around* the fighter. Its bright centre is
    // about 65 model units behind that origin: move the crest, not the hole, underfoot.
    private static final float CREST_OFFSET=1.13F;
    private static WavefrontObject cachedModel;
    private static Section[] sections;

    private static final class Section {
        final List<Face> faces=new ArrayList<>();
        float cx,cz;
        int count;
        void add(Face f) {
            faces.add(f);
            for(Vertex v:f.vertices) {cx+=v.x;cz+=v.z;count++;}
        }
        void finish() {if(count>0) {cx=cx/count*SX;cz=CREST_OFFSET+cz/count*SZ;}}
    }

    private static Section[] parts(WavefrontObject model) {
        // BladeModelManager replaces its model on resource reload. Never retain
        // another pack's triangles or assume a fixed number of native faces.
        if (model==cachedModel && sections!=null) return sections;
        Section[] groups=new Section[FlyingSwallowArc.SECTIONS];
        for(int i=0;i<groups.length;i++) groups[i]=new Section();
        for(GroupObject g:model.groupObjects) if("base".equalsIgnoreCase(g.name)) {
            for(Face f:g.faces) {
                float u=1;
                if(f.textureCoordinates==null || f.textureCoordinates.length==0) u=.5F;
                else for(TextureCoordinate uv:f.textureCoordinates) u=Math.min(u,uv.u);
                groups[FlyingSwallowArc.section(u)].add(f);
            }
        }
        for(Section s:groups) s.finish();
        cachedModel=model;
        return sections=groups;
    }

    static void draw(PoseStack pose, MultiBufferSource.BufferSource buffer, int rgb, float age,
                     float fuel, boolean cut, boolean empty, float elapsed,
                     int quality, boolean highlights, float intensity) {
        WavefrontObject model=BladeModelManager.getInstance().getModel(MODEL);
        if(model==null) return;
        boolean split=cut || empty || fuel<FlyingSwallowArc.LOW_FUEL;
        FlyingSwallowArc.Piece[] motion=null;
        if(split) {
            motion=new FlyingSwallowArc.Piece[FlyingSwallowArc.SECTIONS];
            for(int i=0;i<motion.length;i++) motion[i]=FlyingSwallowArc.piece(i,fuel,cut,empty,elapsed);
        }
        float sweep=age<5 ? age*.12F : .48F+.12F*(float)Math.cos((age-5)*.21F);
        // These are the native SlashEffect colour-write and luminous passes, with
        // its base-group cutout and scrolling V strip; no project-local texture.
        BiFunction<Vector4f,Integer,Integer> previousAlpha=Face.alphaOverride;
        Vector4f previousUv=Face.uvOperator;
        try {
            Face.setAlphaOverride(Face.alphaOverrideYZZ);
            if (quality>0) {
                pass(model,pose,buffer,BladeRenderState.getSlashBladeBlendColorWrite(TEXTURE),
                        0x222222,.80F*intensity,-.8F+.3F*sweep,.962F,motion);
                pass(model,pose,buffer,BladeRenderState.getSlashBladeBlendColorWrite(TEXTURE),
                        rgb,intensity,-.35F-.15F*sweep,1,motion);
            }
            if(highlights && quality>=2)
                pass(model,pose,buffer,BladeRenderState.getSlashBladeBlendLuminous(TEXTURE),
                        0x404040,.84F*intensity,-.5F-.2F*sweep,1.035F,motion);
            pass(model,pose,buffer,BladeRenderState.getSlashBladeBlendLuminous(TEXTURE),
                    rgb,intensity,-.35F-.15F*sweep,1,motion);
        } finally {
            Face.setAlphaOverride(previousAlpha);
            Face.uvOperator=previousUv;
        }
    }

    private static void pass(WavefrontObject model,PoseStack pose,MultiBufferSource.BufferSource buffers,
                             RenderType layer,int rgb,float alpha,float vScroll,float dilation,
                             FlyingSwallowArc.Piece[] motion) {
        VertexConsumer sink=buffers.getBuffer(layer);
        Face.setUvOperator(1,1,0,vScroll);
        if(motion==null) {
            pose.pushPose();
            try {
                modelSpace(pose,dilation);
                model.tessellatePart(sink,pose,LightTexture.FULL_BRIGHT,color(rgb,alpha),"base");
            } finally {pose.popPose();}
            return;
        }
        Section[] groups=parts(model);
        for(int i=0;i<groups.length;i++) {
            Section s=groups[i];
            FlyingSwallowArc.Piece m=motion[i];
            if(m.alpha()<.01F || s.faces.isEmpty()) continue;
            int tint=color(rgb,alpha*m.alpha());
            pose.pushPose();
            try {
                pose.translate(m.dx()+s.cx,m.dy(),m.dz()+s.cz);
                pose.mulPose(Axis.YP.rotationDegrees(m.spin()));
                pose.mulPose(Axis.ZP.rotationDegrees(m.tilt()));
                pose.translate(-s.cx,0,-s.cz);
                modelSpace(pose,dilation);
                for(Face f:s.faces) f.addFaceForRender(sink,pose,LightTexture.FULL_BRIGHT,tint);
            } finally {pose.popPose();}
        }
    }

    private static void modelSpace(PoseStack pose,float dilation) {
        pose.translate(0,0,CREST_OFFSET);
        pose.scale(SX*dilation,SY,SZ*dilation);
    }
    private static int color(int rgb,float a) {
        return rgb&0xffffff | Math.round(Math.max(0,Math.min(1,a))*255)<<24;
    }
    private FlyingSwallowNativeSlash() {}
}
