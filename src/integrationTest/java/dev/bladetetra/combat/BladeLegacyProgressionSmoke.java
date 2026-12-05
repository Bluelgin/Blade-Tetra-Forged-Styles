package dev.bladetetra.combat;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.bladetetra.easteregg.BladeLegacyEasterEggs;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.item.SmithingClueItem;
import dev.bladetetra.item.SmithingJournalItem;
import dev.bladetetra.lore.SmithingLore;
import dev.bladetetra.registry.ModItems;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import se.mickelus.tetra.module.schematic.RepairSchematic;

import java.util.UUID;

final class BladeLegacyProgressionSmoke {
    static void verify(ServerLevel level, ServerPlayer fighter) {
        damage(level, fighter);
        durability(level, fighter);
        journal(level);
        LogUtils.getLogger().info("BLADE_LEGACY_PROGRESSION_SMOKE_PASS");
    }

    private static void damage(ServerLevel level, ServerPlayer fighter) {
        var blade = ModItems.MODULAR_SLASHBLADE.get().createDefaultStack();
        var state = blade.getCapability(ItemSlashBlade.BLADESTATE).orElseThrow(IllegalStateException::new);
        var tag = blade.getOrCreateTag();
        tag.putString(ModularSlashBladeItem.BLADE_SLOT, ModularSlashBladeItem.BLADE_MODULE);
        fighter.setItemSlot(EquipmentSlot.MAINHAND, blade);
        check(StyleResolver.resolve(blade) == BladeStyle.IAIDO, "Iaido fixture");
        state.setComboSeq(ModComboStates.IAIDO_DRAW.getId());
        check(close(balanceDamage(level, fighter), 10), "locked legacies grant no damage");
        tag.putBoolean(BladeLegacyEasterEggs.TAG_SHOSHIN_UNLOCKED, true);
        check(close(balanceDamage(level, fighter), 10.8F), "Shoshin adds 8% to ordinary damage");
        tag.putBoolean(BladeLegacyEasterEggs.TAG_BANSHO_UNLOCKED, true);
        check(close(balanceDamage(level, fighter), 11.3F), "Bansho and Shoshin stack on signature move");
        check(BladeLegacyEasterEggs.ordinaryDamageBonus(blade, BladeStyle.RENGEKI,
                ComboStateRegistry.COMBO_B7.getId()) == 13, "Rengeki signature bonus");
        check(BladeLegacyEasterEggs.ordinaryDamageBonus(blade, BladeStyle.DANGAKU,
                ModComboStates.DANGAKU_CLEAVE.getId()) == 13, "Dangaku signature bonus");
        state.setComboSeq(ModComboStates.IAIDO_FOLLOW.getId());
        check(close(balanceDamage(level, fighter), 10.8F), "non-signature move only gets Shoshin");
        CombatBalanceRuntime.selectedSlashArt(fighter, ModComboStates.IAIDO_FOLLOW.getId());
        check(close(balanceDamage(level, fighter), 10), "SA does not get regular slash perks");
        CombatBalanceRuntime.ordinaryCombo(fighter);
        state.setBroken(true);
        check(close(balanceDamage(level, fighter), 10), "broken blade loses both damage perks");
    }

    private static float balanceDamage(ServerLevel level, ServerPlayer fighter) {
        var hit = new LivingHurtEvent(new Zombie(level), level.damageSources().playerAttack(fighter), 10);
        CombatBalanceRuntime.damage(hit);
        return hit.getAmount();
    }

    private static void durability(ServerLevel level, ServerPlayer player) {
        var item = ModItems.MODULAR_SLASHBLADE.get();
        var blade = item.createWoodenStarterStack();
        int base = blade.getMaxDamage();
        BladeLegacyEasterEggs.prepareBairenForDebug(blade);
        blade.getOrCreateTag().putInt("blade_tetra_legacy_break_count", 3);
        check(blade.getMaxDamage() == base, "pre-unlock repair history does not grant durability");
        blade.getOrCreateTag().putBoolean(BladeLegacyEasterEggs.TAG_BAIREN_UNLOCKED, true);
        check(blade.getMaxDamage() == base + 30, "existing recorded repairs count");

        item.inventoryTick(blade, level, player, 0, false);
        var state = blade.getCapability(ItemSlashBlade.BLADESTATE).orElseThrow(IllegalStateException::new);
        state.setDamage(state.getMaxDamage() - 1);
        state.setBroken(true);
        item.inventoryTick(blade, level, player, 0, false);
        var repair = new RepairSchematic(item, "modular_slashblade");
        var materials = new ItemStack[]{new ItemStack(Items.OAK_PLANKS, 64)};
        check(repair.isMaterialsValid(blade, ModularSlashBladeItem.BLADE_SLOT, materials),
                "real repair material");
        var repaired = repair.applyUpgrade(blade, materials, true, ModularSlashBladeItem.BLADE_SLOT, player);
        item.inventoryTick(repaired, level, player, 0, false);
        check(repaired.getMaxDamage() == base + 40, "real Tetra repair adds 10 exactly once");
        repaired = ItemStack.of(repaired.save(new CompoundTag()));
        item.inventoryTick(repaired, level, player, 0, false);
        check(repaired.getMaxDamage() == base + 40, "save and repeated ticks do not award extra durability");
        repaired.getOrCreateTag().putInt("blade_tetra_legacy_restore_count", 200);
        check(repaired.getMaxDamage() == base + 1000, "permanent durability hard cap");
    }

    private static void journal(ServerLevel level) {
        var wire = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "LegacyClueWire"));
        var reader = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "LegacyClueReader"));
        reader.connection = wire.connection;
        var journal = ModItems.SMITHING_JOURNAL.get().getDefaultInstance();
        journal.getOrCreateTag().remove("BladeTetraReadClueMask");
        SmithingJournalItem.refresh(journal, reader);
        for (int i = 0; i < SmithingLore.CLUES.size(); i++) {
            check(page(journal, i + 1).contains(SmithingLore.CLUES.get(i) + ".page"), "public riddle");
        }
        var note = SmithingClueItem.create(SmithingLore.SHOSHIN);
        reader.setItemInHand(InteractionHand.MAIN_HAND, note);
        var mirror = level.getServer().getAdvancements().getAdvancement(
                ResourceLocation.fromNamespaceAndPath("blade_tetra", "manual/shoshin"));
        check(mirror != null && !reader.getAdvancements().getOrStartProgress(mirror).isDone(),
                "possession alone leaves Patchouli solution locked");
        note.getItem().use(level, reader, InteractionHand.MAIN_HAND);
        SmithingJournalItem.refresh(journal, reader);
        check(page(journal, 1).contains("shoshin.completed") && page(journal, 1).contains("journal.deciphered"),
                "reading the note immediately uncovers the solution");
        check(page(journal, 2).contains("bairen.page"), "other riddles stay encoded");
        check(reader.getAdvancements().getOrStartProgress(mirror).isDone(), "Patchouli mirror awarded on reading");
    }

    private static String page(ItemStack journal, int index) {
        return journal.getOrCreateTag().getList("pages", Tag.TAG_STRING).getString(index);
    }

    private static boolean close(float actual, float expected) {
        return Math.abs(actual - expected) < 0.001F;
    }

    private static void check(boolean valid, String details) {
        if (!valid) throw new IllegalStateException(details);
    }

    private BladeLegacyProgressionSmoke() {}
}
