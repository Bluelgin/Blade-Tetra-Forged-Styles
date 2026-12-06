package dev.btsealed.mixin;

import dev.btsealed.runtime.PortableHabakiKnockback;
import mods.flammpfeil.slashblade.util.AttackManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Use an independent before/after scope instead of a conflicting @Redirect.
 * This can coexist with Blade Tetra's original native melee redirect.
 */
@Mixin(value = AttackManager.class, remap = false)
public abstract class PortableHabakiMeleeMixin {
    private static final String LEGACY_MELEE =
            "doMeleeAttack(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;ZZF)V";
    private static final String MELEE_WITH_SOURCE =
            "doMeleeAttack(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;ZZFLnet/minecraft/world/damagesource/DamageSource;)V";
    private static final String MANAGED_ATTACK =
            "Lmods/flammpfeil/slashblade/util/AttackManager;doManagedAttack(Ljava/util/function/Consumer;Lnet/minecraft/world/entity/Entity;ZZ)V";

    @Group(name = "beginMelee", min = 1, max = 1)
    @Inject(method = LEGACY_MELEE, at = @At(value = "INVOKE", target = MANAGED_ATTACK), require = 0)
    private static void btSealed$beginMelee(LivingEntity user, Entity target,
            boolean forceHit, boolean resetHit, float damage, CallbackInfo ci) {
        PortableHabakiKnockback.beginMelee(user, target);
    }

    @Group(name = "beginMelee")
    @Inject(method = MELEE_WITH_SOURCE, at = @At(value = "INVOKE", target = MANAGED_ATTACK), require = 0)
    private static void btSealed$beginMeleeWithSource(LivingEntity user, Entity target,
            boolean forceHit, boolean resetHit, float damage, DamageSource source, CallbackInfo ci) {
        PortableHabakiKnockback.beginMelee(user, target);
    }

    @Group(name = "endMelee", min = 1, max = 1)
    @Inject(method = {LEGACY_MELEE, MELEE_WITH_SOURCE},
            at = @At(value = "INVOKE", target = MANAGED_ATTACK, shift = At.Shift.AFTER), require = 0)
    private static void btSealed$endMelee(CallbackInfo ci) {
        PortableHabakiKnockback.endMelee();
    }
}
