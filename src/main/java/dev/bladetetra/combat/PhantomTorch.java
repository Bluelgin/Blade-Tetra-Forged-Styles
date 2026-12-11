package dev.bladetetra.combat;

import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.item.SwordType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;

/** Native summoned swords, with a torch payload armed by the actual launching blade. */
public final class PhantomTorch {
    public static final String MODEL = "blade_tetra:model/technique/phantom_torch";
    private static final String VANILLA_MODEL = "slashblade:model/util/ss";
    private static final String PAYLOAD = "blade_tetra:phantom_torch_payload";
    private static final String SPENT = "blade_tetra:phantom_torch_spent";

    private PhantomTorch() {}

    /** Runs on the native ability's spawn argument, never on arbitrary entity joins or held-item changes. */
    public static Entity afterNativeSpawnPrepared(Entity entity) {
        if (!(entity instanceof EntityAbstractSummonedSword sword)
                || !(sword.getShooter() instanceof ServerPlayer owner)
                || sword.level() != owner.level() || !VANILLA_MODEL.equals(sword.getModelName())) return entity;
        var blade = owner.getMainHandItem();
        if (!(blade.getItem() instanceof ModularSlashBladeItem)
                || !ForgingImprovements.has(blade, ModularSlashBladeItem.BLADE_SLOT,
                        ForgingImprovements.TECHNIQUE_TORCH_CAST)
                || SwordType.from(blade).contains(SwordType.BROKEN)) return entity;

        // The native synchronized name resolves both our model and texture on every watching client.
        sword.setModelName(MODEL);
        sword.setColor(0xFFFFFF);
        sword.getPersistentData().putBoolean(PAYLOAD, true);
        return entity;
    }

    /** Invoked after native accepted block impact. Entity hits and native damage are unchanged. */
    public static void onNativeBlockHit(EntityAbstractSummonedSword sword, BlockHitResult impact) {
        if (!(sword.level() instanceof ServerLevel level)
                || !(sword.getShooter() instanceof ServerPlayer owner)
                || owner.level() != level || !MODEL.equals(sword.getModelName())) return;
        var data = sword.getPersistentData();
        if (!data.getBoolean(PAYLOAD) || data.getBoolean(SPENT)) return;

        // One attempt per projectile, even across a save/reload or a repeated native impact.
        data.putBoolean(SPENT, true);
        if (owner.getEyePosition().distanceToSqr(impact.getLocation()) > TorchCast.RANGE * TorchCast.RANGE
                || !TorchCast.place(level, owner, impact)) return;
        var at = impact.getLocation();
        level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 4, .055D, .08D, .055D, .012D);
    }
}
