package dev.bladetetra.mixin;

import dev.bladetetra.compat.revelation.RevelationBladeState;
import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import se.mickelus.tetra.module.ItemModuleMajor;

@Mixin(value = ItemModuleMajor.class, remap = false)
abstract class RevelationBladeRemovalMixin {
    @Inject(method = "removeModule(Lnet/minecraft/world/item/ItemStack;Z)[Lnet/minecraft/world/item/ItemStack;",
            at = @At("TAIL"))
    private void bladeTetra$forgetRevelationWhenBladeIsRemoved(
            ItemStack stack, boolean upgrade, CallbackInfoReturnable<ItemStack[]> result) {
        var module = (ItemModuleMajor) (Object) this;
        if (!upgrade && ModularSlashBladeItem.BLADE_SLOT.equals(module.getSlot())) {
            RevelationBladeState.clearRemovedBlade(stack);
        }
    }
}
