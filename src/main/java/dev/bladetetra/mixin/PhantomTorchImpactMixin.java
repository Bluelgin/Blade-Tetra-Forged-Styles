package dev.bladetetra.mixin;

import dev.bladetetra.combat.PhantomTorch;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native onHitBlock has already passed Forge's projectile veto before this hook can run. */
@Mixin(value = EntityAbstractSummonedSword.class, remap = false)
public abstract class PhantomTorchImpactMixin {
    @Unique private static final ResourceLocation bladeTetra$torchObj =
            ResourceLocation.fromNamespaceAndPath("blade_tetra", "model/technique/phantom_torch.obj");
    @Unique private static final ResourceLocation bladeTetra$torchPng =
            ResourceLocation.fromNamespaceAndPath("blade_tetra", "model/technique/phantom_torch.png");

    // Resharped caches its original lazy resource lookup. If entity metadata arrives
    // after an early draw, the synchronized model name still wins on the next frame.
    @Inject(method = "getModelLoc", at = @At("HEAD"), cancellable = true, remap = false)
    private void bladeTetra$torchModel(CallbackInfoReturnable<ResourceLocation> result) {
        if (PhantomTorch.MODEL.equals(((EntityAbstractSummonedSword) (Object) this).getModelName()))
            result.setReturnValue(bladeTetra$torchObj);
    }

    @Inject(method = "getTextureLoc", at = @At("HEAD"), cancellable = true, remap = false)
    private void bladeTetra$torchTexture(CallbackInfoReturnable<ResourceLocation> result) {
        if (PhantomTorch.MODEL.equals(((EntityAbstractSummonedSword) (Object) this).getModelName()))
            result.setReturnValue(bladeTetra$torchPng);
    }
    @Inject(method = {"m_8060_", "onHitBlock"}, at = @At("TAIL"), require = 0, remap = false)
    private void bladeTetra$afterNativeBlockHit(BlockHitResult result, CallbackInfo callback) {
        PhantomTorch.onNativeBlockHit((EntityAbstractSummonedSword) (Object) this, result);
    }
}
