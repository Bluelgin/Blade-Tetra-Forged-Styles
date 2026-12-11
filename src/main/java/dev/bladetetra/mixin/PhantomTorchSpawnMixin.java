package dev.bladetetra.mixin;

import dev.bladetetra.combat.PhantomTorch;
import mods.flammpfeil.slashblade.ability.SummonedSwordArts;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Marks only objects launched by the five native Resharped 1.9.63 summoned-sword routes. */
@Mixin(value = SummonedSwordArts.class, remap = false)
public abstract class PhantomTorchSpawnMixin {
    private static final String PRODUCTION_SPAWN = "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z";
    private static final String DEV_SPAWN = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z";
    private static final String NORMAL = "lambda$onInputChange$7";
    private static final String RAIN = "lambda$performHeavyRains$26";
    private static final String SPIRAL = "lambda$performSpiralSwords$17";
    private static final String STORM = "lambda$performStormSwords$20";
    private static final String BLISTER = "lambda$performBlisteringSwords$23";

    @ModifyArg(method = {NORMAL, RAIN}, at = @At(value = "INVOKE", target = PRODUCTION_SPAWN),
            index = 0, require = 0, remap = false)
    private Entity bladeTetra$torchAtProductionLaunch(Entity entity) {
        return PhantomTorch.afterNativeSpawnPrepared(entity);
    }

    @ModifyArg(method = {SPIRAL, STORM, BLISTER}, at = @At(value = "INVOKE", target = PRODUCTION_SPAWN),
            index = 0, require = 0, remap = false)
    private static Entity bladeTetra$torchAtProductionFormation(Entity entity) {
        return PhantomTorch.afterNativeSpawnPrepared(entity);
    }

    @ModifyArg(method = {NORMAL, RAIN}, at = @At(value = "INVOKE", target = DEV_SPAWN),
            index = 0, require = 0, remap = false)
    private Entity bladeTetra$torchAtUserdevLaunch(Entity entity) {
        return PhantomTorch.afterNativeSpawnPrepared(entity);
    }

    @ModifyArg(method = {SPIRAL, STORM, BLISTER}, at = @At(value = "INVOKE", target = DEV_SPAWN),
            index = 0, require = 0, remap = false)
    private static Entity bladeTetra$torchAtUserdevFormation(Entity entity) {
        return PhantomTorch.afterNativeSpawnPrepared(entity);
    }
}
