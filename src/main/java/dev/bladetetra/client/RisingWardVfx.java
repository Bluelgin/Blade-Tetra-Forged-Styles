package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.config.ClientVisualConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;

import static dev.bladetetra.client.RisingWardWeave.*;
import static dev.bladetetra.combat.RisingWardGeometry.*;

/** Client-side image of the server's stationary ward. Contains no collision or damage. */
@Mod.EventBusSubscriber(modid=BladeTetra.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class RisingWardVfx {
    private static final LinkedHashMap<Integer,Ward> WARDS=new LinkedHashMap<>();
    private static WeakReference<ClientLevel> world=new WeakReference<>(null);
    private static final MultiBufferSource.BufferSource BUFFERS=MultiBufferSource.immediate(new BufferBuilder(65536));
    record Impact(Wall face,double x,double y,double z,boolean blocked,int tick) {}
    static final class Ward {
        final Vec3 origin;
        final float yaw;
        final double sin,cos;
        final int rgb;
        int age,end;
        private static final int TERRAIN_STEPS=16;
        // Left/middle/right are sampled once; a growing cross-section must not use
        // the finished wall's height when the new stroke is still at the centre.
        final double[][] ground=new double[3][TERRAIN_STEPS+1];
        final ArrayList<Impact> hits=new ArrayList<>();
        Ward(ClientLevel level,Vec3 pos,float yaw,int lifetime,int color,long startedAt) {
            origin=pos;this.yaw=yaw;sin=Math.sin(Math.toRadians(yaw));cos=Math.cos(Math.toRadians(yaw));
            end=TOTAL_TICKS;age=initialAge(level.getGameTime(),startedAt,lifetime);rgb=color&0xffffff;
            for(int row=0;row<ground.length;row++) for(int i=0;i<=TERRAIN_STEPS;i++) {
                double x=(row-1)*HALF_WIDTH,z=REAR+(FRONT-REAR)*i/TERRAIN_STEPS;
                var point=origin.add(cos*x-sin*z,0,sin*x+cos*z);
                var hit=level.clip(new ClipContext(point.add(0,.9,0),point.add(0,-1.35,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,Minecraft.getInstance().player));
                ground[row][i]=(hit.getType()==HitResult.Type.MISS?0:hit.getLocation().y-origin.y)+.029;
            }
        }
        double floor(double x,double z) {
            double a=sat((z-REAR)/(FRONT-REAR))*TERRAIN_STEPS,b=bound(x/HALF_WIDTH+1,0,2);
            int i=Math.min((int)a,TERRAIN_STEPS-1),k=Math.min((int)b,1);
            double left=ground[k][i]+(a-i)*(ground[k][i+1]-ground[k][i]);
            double right=ground[k+1][i]+(a-i)*(ground[k+1][i+1]-ground[k+1][i]);
            return left+(b-k)*(right-left);
        }
        void impact(Vec3 pos,boolean blocked) {
            double dx=pos.x-origin.x,dz=pos.z-origin.z,x=dx*cos+dz*sin,z=dz*cos-dx*sin;
            Wall face=nearest(x,z,age);
            double y=bound(pos.y-origin.y,floor(x,z)+.06,HEIGHT-.06);
            // Merge duplicate same-tick presses from a tight pack; different faces and entry cuts stay distinct.
            for(Impact hit:hits) if(hit.tick==age && hit.face==face && hit.blocked==blocked
                    && Math.abs(hit.x-x)<.35 && Math.abs(hit.y-y)<.45 && Math.abs(hit.z-z)<.35)return;
            if(hits.size()>=8)hits.remove(0);
            hits.add(new Impact(face,x,y,z,blocked,age));
        }
    }

    private static void guardWorld(ClientLevel level) {
        if(world.get()!=level || level==null && !WARDS.isEmpty()) {
            WARDS.clear(); world=new WeakReference<>(level);
        }
    }
    public static void open(int id,Vec3 origin,float yaw,int lifetime,int color,long startedAt) {
        Minecraft mc=Minecraft.getInstance(); guardWorld(mc.level);
        if(mc.level==null||mc.player==null||lifetime<=0||!ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get())return;
        double max=ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get()+7;
        if(mc.player.distanceToSqr(origin)>max*max)return;
        if(!WARDS.containsKey(id) && WARDS.size()>=Math.min(24,ClientVisualConfig.BLADE_COMBAT_VFX_MAX_EFFECTS.get()))
            WARDS.remove(WARDS.keySet().iterator().next());
        if(initialAge(mc.level.getGameTime(),startedAt,lifetime)<TOTAL_TICKS)
            WARDS.put(id,new Ward(mc.level,origin,yaw,lifetime,color,startedAt));
    }
    public static void impact(int id,Vec3 at,boolean blocked) {
        guardWorld(Minecraft.getInstance().level); Ward w=WARDS.get(id); if(w!=null)w.impact(at,blocked);
    }
    public static void close(int id) {
        guardWorld(Minecraft.getInstance().level); Ward w=WARDS.get(id);
        if(w!=null)w.end=Math.min(w.end,w.age+3);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance(); guardWorld(mc.level);
        if(mc.level==null||mc.isPaused())return;
        WARDS.values().removeIf(w->{
            w.hits.removeIf(hit->w.age-hit.tick()>=CONTACT_TICKS);
            return ++w.age>=w.end;
        });
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || WARDS.isEmpty()
                || !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get() || Minecraft.getInstance().level!=world.get())return;
        double intensity=ClientVisualConfig.BLADE_COMBAT_VFX_INTENSITY.get(); if(intensity<=.001)return;
        int quality=ClientVisualConfig.BLADE_COMBAT_VFX_QUALITY.get();
        boolean highlights=ClientVisualConfig.ENABLE_BLADE_COMBAT_HIGHLIGHTS.get();
        Vec3 eye=e.getCamera().getPosition(); PoseStack pose=e.getPoseStack();
        double range=ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get()+7;
        for(int pass=0;pass<RisingWardArt.PASSES;pass++) {
            var type=RisingWardArt.layer(pass); var out=BUFFERS.getBuffer(type);
            for(Ward w:WARDS.values()) {
                double distance=eye.distanceToSqr(w.origin);
                if(distance>range*range)continue;
                double time=w.age+e.getPartialTick(), strength=exit(time,w.end)*intensity;
                if(strength<.002)continue;
                pose.pushPose();
                try {
                    pose.translate(w.origin.x-eye.x,w.origin.y-eye.y,w.origin.z-eye.z);
                    pose.mulPose(Axis.YP.rotationDegrees(-w.yaw));
                    RisingWardArt.draw(pass,pose,out,w,time,strength,distance>36*36?0:quality,highlights);
                } finally { pose.popPose(); }
            }
            BUFFERS.endBatch(type);
        }
    }
    private RisingWardVfx() {}
}
