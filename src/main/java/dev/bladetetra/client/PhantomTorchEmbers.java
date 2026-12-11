package dev.bladetetra.client;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.combat.PhantomTorch;
import dev.bladetetra.config.ClientVisualConfig;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Cosmetic only. Native projectile motion, collision, damage and world light are never touched here. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PhantomTorchEmbers {
    private static final Set<EntityAbstractSummonedSword> NEARBY = Collections.newSetFromMap(new WeakHashMap<>());
    private PhantomTorchEmbers() {}

    @SubscribeEvent public static void join(EntityJoinLevelEvent e) {
        // The model metadata may be received after the spawn packet; check it at emission, not on join.
        if (e.getLevel().isClientSide() && e.getEntity() instanceof EntityAbstractSummonedSword s) NEARBY.add(s);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        if (e.getLevel().isClientSide() && e.getEntity() instanceof EntityAbstractSummonedSword s) NEARBY.remove(s);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || NEARBY.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.getCameraEntity() == null || mc.isPaused()
                || !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get() || ClientVisualConfig.BLADE_COMBAT_VFX_INTENSITY.get() <= 0)
            return;
        int quality = ClientVisualConfig.BLADE_COMBAT_VFX_QUALITY.get();
        int budget = 2 + 2 * quality; // a full storm still draws at most six optional particles per client tick
        int stride = 6 - quality;
        double range = Math.min(32, ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get());
        long tick = mc.level.getGameTime();
        for (var it = NEARBY.iterator(); it.hasNext() && budget > 0;) {
            var s = it.next();
            if (s.isRemoved() || s.level() != mc.level) { it.remove(); continue; }
            long phase = tick + 17L * s.getId();
            if (phase % stride != 0 || s.distanceToSqr(mc.getCameraEntity()) > range * range
                    || !PhantomTorch.MODEL.equals(s.getModelName())) continue;
            var stuck = s.getHitEntity();
            var flame = s.position().add(headOffset(s.getYRot(), s.getXRot(), stuck != null,
                    stuck != null ? stuck.getYRot() + s.getOffsetYaw() : 0));
            boolean smoke = quality > 0 && phase % (stride * 6) == 0;
            // Respect vanilla particle settings; addParticle is not the force-visible overload.
            mc.level.addParticle(smoke ? ParticleTypes.SMOKE : ParticleTypes.SMALL_FLAME,
                    flame.x, flame.y, flame.z, 0, smoke ? .012 : .004, 0);
            budget--;
        }
    }

    // The native renderer's final Y+90 rotation puts model +Z on X before applying pitch/yaw.
    // Roll is about that same axis. The pinned-to-entity pass additionally moves the model -100 native units.
    static Vec3 headOffset(float yaw, float pitch, boolean pinned, float attachmentYaw) {
        double y = Math.toRadians(pinned ? attachmentYaw : yaw), p = Math.toRadians(pitch);
        double d = (45 - (pinned ? 100 : 0)) * .0075, h = d * Math.cos(p);
        return new Vec3(h * Math.sin(y), d * Math.sin(p), h * Math.cos(y) * (pinned ? -1 : 1));
    }
}
