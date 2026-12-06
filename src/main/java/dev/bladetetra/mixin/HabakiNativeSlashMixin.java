package dev.bladetetra.mixin;

import dev.bladetetra.combat.HabakiKnockback;
import mods.flammpfeil.slashblade.entity.EntitySlashEffect;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

@Mixin(value = EntitySlashEffect.class, remap = false)
public abstract class HabakiNativeSlashMixin {
    @Group(name = "slashMomentum", min = 1, max = 1)
    @ModifyArg(method = {"tick", "m_8119_"}, at = @At(value = "INVOKE",
            target = "Lmods/flammpfeil/slashblade/util/AttackManager;areaAttack(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;FZZZLjava/util/List;)Ljava/util/List;"),
            index = 1, require = 0)
    private Consumer<LivingEntity> bladeTetra$keepMomentum(Consumer<LivingEntity> callback) {
        return HabakiKnockback.replacesNativeCallback((EntitySlashEffect) (Object) this) ? target -> {} : callback;
    }

    @Group(name = "slashMomentum")
    @ModifyArg(method = "attackWithBaseSize(Lnet/minecraft/world/entity/LivingEntity;FZ)Ljava/util/List;",
            at = @At(value = "INVOKE",
                    target = "Lmods/flammpfeil/slashblade/util/AttackManager;areaAttack(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;FZZZLjava/util/List;Lnet/minecraft/world/damagesource/DamageSource;)Ljava/util/List;"),
            index = 1, require = 0)
    private Consumer<LivingEntity> bladeTetra$keepMomentumWithDamageSource(Consumer<LivingEntity> callback) {
        return bladeTetra$keepMomentum(callback);
    }
}
