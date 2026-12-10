package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.config.ClientVisualConfig;
import dev.bladetetra.visual.MaterialSlashEffectResolver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** World-space, client-only flight art. It cannot grant movement, Rank, or damage. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FlyingSwallowVfx {
    private static final int START=0, CRUISE=1, CUT=2, EMPTY=3, QUIET=4;
    // This buffer is ours: never end somebody else's partially built entity/HUD batch.
    private static final MultiBufferSource.BufferSource BUFFERS =
            MultiBufferSource.immediate(new BufferBuilder(32768));
    private static final Map<Integer, Flight> FLIGHTS = new LinkedHashMap<>();
    private static WeakReference<ClientLevel> lastLevel = new WeakReference<>(null);

    private static void checkWorld(ClientLevel level) {
        if (lastLevel.get() != level || level == null && !FLIGHTS.isEmpty()) {
            FLIGHTS.clear();
            lastLevel = new WeakReference<>(level);
        }
    }

    private static final class Flight {
        final UUID rider;
        final int color, hand;
        int phase, age, silentTicks, releasedTicks;
        float fuel, lastFuel, targetFuel, yaw, lastYaw, bank, lastBank, pitch, lastPitch;
        Vec3 anchor = Vec3.ZERO;
        Flight(Player p, float reserve, boolean start) {
            rider=p.getUUID();
            color=MaterialSlashEffectResolver.resolve(p.getMainHandItem()).color();
            hand=p.getMainArm()==HumanoidArm.RIGHT ? -1 : 1;
            age=start ? 0 : 8; phase=start ? START : CRUISE;
            lastYaw=yaw=p.getYRot(); lastFuel=fuel=targetFuel=reserve;
        }
        boolean released() {return phase==CUT||phase==EMPTY;}
    }

    /** Called on the client main thread. A cruise update is enough for a late observer. */
    public static void accept(int entityId, int phase, float fuelFraction) {
        Minecraft mc=Minecraft.getInstance();
        ClientLevel level=mc.level;
        checkWorld(level);
        if (phase==QUIET) { FLIGHTS.remove(entityId); return; }
        if (level==null || phase<START || phase>EMPTY || !Float.isFinite(fuelFraction)
                || !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get()) return;
        if (!(level.getEntity(entityId) instanceof Player p) || p.isRemoved()) return;
        float reserve=Mth.clamp(fuelFraction,0,1);
        Flight f=FLIGHTS.get(entityId);
        if (f==null || !f.rider.equals(p.getUUID()) || phase==START) {
            if (phase!=START && phase!=CRUISE) return;
            if (mc.player!=null && p!=mc.player) {
                double max=ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get();
                if (mc.player.distanceToSqr(p)>max*max) return;
            }
            if (f==null && FLIGHTS.size()>=ClientVisualConfig.BLADE_COMBAT_VFX_MAX_EFFECTS.get()) {
                // Keep the local player's source of visual feedback, even in a crowd.
                if (p!=mc.player) return;
                Iterator<Integer> it=FLIGHTS.keySet().iterator();
                if (it.hasNext()) {it.next();it.remove();}
            }
            f=new Flight(p,reserve,phase==START);
            FLIGHTS.put(entityId,f);
        }
        if (f.released()) return;
        f.silentTicks=0;
        if (phase==CUT || phase==EMPTY) {
            f.anchor=p.position(); f.phase=phase; f.releasedTicks=0;
            // The released slash stays where it broke, even if the rider was turning.
            f.lastYaw=f.yaw; f.lastPitch=f.pitch; f.lastBank=f.bank; f.lastFuel=f.fuel;
        } else {
            f.targetFuel=reserve;
        }
    }

    @SubscribeEvent public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase!=TickEvent.Phase.END) return;
        Minecraft mc=Minecraft.getInstance();
        ClientLevel level=mc.level;
        checkWorld(level);
        if (level==null || FLIGHTS.isEmpty() || mc.isPaused()) return;
        Iterator<Map.Entry<Integer,Flight>> it=FLIGHTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer,Flight> entry=it.next();
            Flight f=entry.getValue();
            if (f.released()) { if (++f.releasedTicks>=10) it.remove(); continue; }
            Entity entity=level.getEntity(entry.getKey());
            if (!(entity instanceof Player p) || !p.getUUID().equals(f.rider) || !p.isAlive() || ++f.silentTicks>32) {
                it.remove(); continue;
            }
            f.age++;
            f.lastFuel=f.fuel; f.fuel=Mth.lerp(.62f,f.fuel,f.targetFuel);
            f.lastYaw=f.yaw; f.lastBank=f.bank; f.lastPitch=f.pitch;
            float turn=Mth.clamp(Mth.wrapDegrees(p.getYRot()-f.yaw)*.54f,-26,26);
            f.yaw+=turn;
            f.bank=Mth.lerp(.42f,f.bank,Mth.clamp(turn*.62f,-12,12));
            f.pitch=Mth.lerp(.4f,f.pitch,Mth.clamp((float)(p.getY()-p.yo)*-23f,-11,11));
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || FLIGHTS.isEmpty()
                || !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get()) return;
        Minecraft mc=Minecraft.getInstance();
        if (mc.level==null || mc.level!=lastLevel.get()) return;
        float brightness=ClientVisualConfig.BLADE_COMBAT_VFX_INTENSITY.get().floatValue();
        if (brightness<=0) return;
        int quality=ClientVisualConfig.BLADE_COMBAT_VFX_QUALITY.get();
        boolean bright=ClientVisualConfig.ENABLE_BLADE_COMBAT_HIGHLIGHTS.get();
        double max=ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get();
        PoseStack poses=e.getPoseStack();
        Vec3 eye=e.getCamera().getPosition();
        float pt=e.getPartialTick();
        for (Map.Entry<Integer,Flight> entry:FLIGHTS.entrySet()) {
            Flight f=entry.getValue();
            Vec3 base;
            if (f.released()) base=f.anchor;
            else {
                Entity p=mc.level.getEntity(entry.getKey());
                if (!(p instanceof Player) || !p.getUUID().equals(f.rider)) continue;
                base=p.getPosition(pt);
            }
            if (eye.distanceToSqr(base)>max*max) continue;
            poses.pushPose();
            try {
                poses.translate(base.x-eye.x,base.y-eye.y-.047,base.z-eye.z);
                poses.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(pt,f.lastYaw,f.yaw)));
                float age=f.age+(f.released()?0:pt);
                // Draw from the swinging hand, overshoot its arc, curl down into the foot plant.
                float t=Mth.clamp(age/5f,0,1);
                float comeHome=1-t*t*(3-2*t), sweep=Mth.sin(t*(float)Math.PI);
                poses.translate(f.hand*(.43*comeHome+.43*sweep), .79*comeHome-.093*plant(age),
                        .38*comeHome+.67*sweep);
                poses.mulPose(Axis.YP.rotationDegrees(f.hand*(92*comeHome-15*sweep)));
                poses.mulPose(Axis.ZP.rotationDegrees(f.hand*48*comeHome+Mth.lerp(pt,f.lastBank,f.bank)));
                poses.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt,f.lastPitch,f.pitch)));
                poses.scale(1-.72f*comeHome,1,1-.32f*comeHome);
                // The native crest faces local -Z; the rider faces local +Z.
                // Turn the crest around the foot anchor without reversing the input or bank.
                poses.mulPose(Axis.YP.rotationDegrees(180f + f.hand * (19f - 11f * comeHome)));
                FlyingSwallowNativeSlash.draw(poses, BUFFERS, f.color, age,
                        Mth.lerp(pt,f.lastFuel,f.fuel), f.phase==CUT, f.phase==EMPTY,
                        f.releasedTicks+pt, eye.distanceToSqr(base)>32*32 ? 0 : quality,
                        bright, brightness);
            } finally {poses.popPose();}
        }
        BUFFERS.endBatch();
    }

    private static float plant(float age) {
        float t=Mth.clamp((age-4.15f)/2.9f,0,1);
        return Mth.sin(t*(float)Math.PI)*(1-t);
    }
    private FlyingSwallowVfx() {}
}
