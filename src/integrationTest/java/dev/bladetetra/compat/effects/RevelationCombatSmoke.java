package dev.bladetetra.compat.effects;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.compat.revelation.RevelationWorkbenchSmoke;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import se.mickelus.tetra.effect.ItemEffect;
import se.mickelus.tetra.items.modular.IModularItem;
import se.mickelus.tetra.module.ItemModuleMajor;
import se.mickelus.tetra.module.ModuleRegistry;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Opt-in Forge event contract on real assembled stacks; no provider classes on the base classpath. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class RevelationCombatSmoke {
    private static final String DEICIDE = "goety_revelation.deicide", FADING = "goety_revelation.fading";
    private static final float BASE = 10;
    private static final List<Attribute> ATTRS = List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE,
            Attributes.ATTACK_SPEED, Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.MOVEMENT_SPEED);

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!Boolean.getBoolean("blade_tetra.revelationCombatSmoke")) return;
        boolean expected = Boolean.getBoolean("blade_tetra.revelationTest");
        try {
            var mods = ModList.get();
            require(mods.isLoaded("goety_revelation") == expected && mods.isLoaded("revelationfix") == expected,
                    "requested provider profile does not match loaded mods");
            var assembled = RevelationWorkbenchSmoke.verify(event, expected);
            var level = event.getServer().overworld();
            var actor = FakePlayerFactory.getMinecraft(level);
            ItemStack bare = ModItems.MODULAR_SLASHBLADE.get().createDefaultStack();
            require(effect(bare, DEICIDE) <= 0 && effect(bare, FADING) <= 0, "unmodified modular blade must not proc");
            if (!expected) {
                require(assembled == null, "absent profile returned provider stacks");
                LogUtils.getLogger().info("REVELATION_COMBAT_ABSENT_PASS: mod pair absent; no gated improvements or combat effects");
                return;
            }
            require(assembled != null && mods.isLoaded("goety") && mods.isLoaded("ending_library")
                    && mods.isLoaded("curios"), "incomplete provider profile");
            require(mods.getModContainerById("revelationfix").orElseThrow().getModInfo().getVersion().toString().equals("4.9"),
                    "combat contract is for RevelationFix 4.9");
            // File 9452009 is released as 2.3.6 but declares 2.3.5 in its outer mods.toml.
            int stages = 0;
            for (String stage : List.of("longinus", "aeglos")) {
                ItemStack ours = (stage.equals("longinus") ? assembled.longinus() : assembled.aeglos()).copy();
                var owner = (IModularItem) ours.getItem();
                var module = (ItemModuleMajor) owner.getModuleFromSlot(ours, ModularSlashBladeItem.BLADE_SLOT);
                require(module != null && module.getImprovement(ours, "blade_tetra/revelation/" + stage) != null,
                        "crafted blade is missing its " + stage + " improvement");
                var nativeSword = reference(actor, stage);
                int deicide = effect(nativeSword, DEICIDE), fading = effect(nativeSword, FADING);
                require(deicide > 0 && effect(ours, DEICIDE) == deicide, stage + " Deicide grade diverged");
                require(effect(ours, FADING) == fading && (stage.equals("aeglos") ? fading > 0 : fading <= 0),
                        stage + " Fading grade diverged");
                var target = player(level, "RevHurtTarget");
                var ordinary = EntityType.ZOMBIE.create(level);
                var mob = EntityType.ZOMBIE.create(level);
                require(ordinary != null && mob != null, "cannot create combat fixtures");
                // Native Deicide allows a LivingEntity attacker. Use a mob for contact damage
                // to isolate this coefficient from Blade Tetra's independent player/style scaling.
                DamageSource melee = level.damageSources().mobAttack(mob);
                var projectile = new Snowball(level, actor);
                DamageSource indirect = level.damageSources().thrown(projectile, actor);
                float expectedAmount = BASE * (1F + deicide / 10F);
                for (var blade : List.of(nativeSword, ours)) {
                    mob.setItemSlot(EquipmentSlot.MAINHAND, blade);
                    actor.setItemSlot(EquipmentSlot.MAINHAND, blade.copy());
                    amount(target, melee, expectedAmount, stage + " one Deicide contact proc");
                    amount(ordinary, melee, BASE, stage + " ordinary target");
                    amount(target, indirect, expectedAmount, stage + " indirect owner");
                    // Changing the hand *after* creating the source tests impact-time attribution.
                    actor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                    amount(target, indirect, BASE, stage + " swapped owner weapon");
                }
                require(Fading.readTime(target) == 0, "a Hurt-only route must not start Fading");
                actor.setItemSlot(EquipmentSlot.MAINHAND, ours);
                var wolf = EntityType.WOLF.create(level);
                require(wolf != null, "cannot create owned control");
                wolf.tame(actor);
                attack(actor, wolf);
                require(Fading.readTime(wolf) == 0, "owner's pet was marked");
                if (fading > 0) {
                    var nativeTrace = Fading.exercise(level, actor, nativeSword, fading);
                    var aliasTrace = Fading.exercise(level, actor, ours, fading);
                    close(aliasTrace, nativeTrace, "second Fading proc differs from native");
                } else {
                    var control = player(level, "RevNoFading");
                    attack(actor, control);
                    require(Fading.readTime(control) == 0, stage + " unexpectedly applied Fading");
                }
                stages++;
            }
            actor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            var unrelated = player(level, "RevOrdinary");
            attack(actor, unrelated);
            require(Fading.readTime(unrelated) == 0, "unrelated sword acquired the provider effect");
            LogUtils.getLogger().info("REVELATION_COMBAT_PRESENT_PASS: {} crafted stages vs native; real Forge event bus, single proc, indirect attribution, friendly exclusion, all six attributes and native expiry", stages);
        } catch (Exception failure) {
            throw new IllegalStateException("Revelation combat smoke failed", failure);
        } finally {
            event.getServer().halt(false);
        }
    }

    private static ItemStack reference(ServerPlayer actor, String stage) {
        var sword = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tetra", "modular_sword"));
        require(sword instanceof IModularItem, "native Tetra sword missing");
        var stack = new ItemStack(sword);
        var module = (ItemModuleMajor) ModuleRegistry.instance.getModule(new ResourceLocation("tetra", "sword/basic_blade"));
        require(module != null && module.acceptsImprovementLevel("blade/" + stage, 0), "native grade missing: " + stage);
        module.addModule(stack, "basic_blade/iron", actor);
        module.addImprovement(stack, "blade/" + stage, 0);
        IModularItem.updateIdentifier(stack);
        require(module.getImprovement(stack, "blade/" + stage) != null, "native comparison not assembled");
        return stack;
    }

    private static int effect(ItemStack stack, String id) {
        return ((IModularItem) stack.getItem()).getEffectLevel(stack, ItemEffect.get(id));
    }

    private static ServerPlayer player(ServerLevel level, String name) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
    }

    private static void amount(LivingEntity target, DamageSource source, float expected, String detail) {
        var event = new LivingHurtEvent(target, source, BASE);
        require(!MinecraftForge.EVENT_BUS.post(event), "unexpectedly cancelled damage: " + detail);
        close(event.getAmount(), expected, detail);
    }

    private static void attack(ServerPlayer player, LivingEntity target) {
        // One original Forge event, not a manual invocation plus an event.
        require(!MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, target)), "unexpectedly cancelled attack");
    }

    private static final class Fading {
        private static final Class<?> EC;
        private static final Map<?, ?> IDS;
        static {
            try {
                EC = Class.forName("com.mega.revelationfix.util.LivingEntityEC");
                IDS = (Map<?, ?>) Class.forName("com.mega.revelationfix.common.compat.tetra.effect.FadingEffect")
                        .getMethod("getAttributes").invoke(null);
                require(Set.copyOf(ATTRS).equals(IDS.keySet()), "unexpected Fading attribute contract");
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("missing audited Fading API", ex);
            }
        }

        private static Object context(LivingEntity target) throws Exception {
            return EC.getMethod("revelationfix$livingECData").invoke(target);
        }

        private static int readTime(LivingEntity target) throws Exception {
            var data = context(target);
            return data.getClass().getField("tetraFadingTime").getShort(data);
        }

        private static double exercise(ServerLevel level, ServerPlayer actor, ItemStack blade, int grade) throws Exception {
            var target = player(level, "RevFading");
            actor.setItemSlot(EquipmentSlot.MAINHAND, blade);
            require(readTime(target) == 0, "fresh target has Fading");
            attack(actor, target);
            for (var attr : ATTRS) {
                var mod = modifier(target, attr);
                require(mod != null && mod.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL, "missing first modifier: " + attr);
                close(mod.getAmount(), -grade / 100.0, "first modifier must reflect exactly one attack");
            }
            require(readTime(target) == 1200, "first attack did not set the native timer");
            var data = context(target);
            var tick = data.getClass().getMethod("tick");
            tick.invoke(data);
            require(readTime(target) == 1199, "native timer did not tick");
            attack(actor, target);
            require(readTime(target) == 1200, "second attack did not refresh the timer");
            double second = modifier(target, Attributes.MAX_HEALTH).getAmount();
            for (var attr : ATTRS) close(modifier(target, attr).getAmount(), second, "second modifier diverged");
            // Call the provider's own context tick, not a second/parallel expiry implementation.
            for (int i = 0; i < 1199; i++) tick.invoke(data);
            require(readTime(target) == 1 && modifier(target, Attributes.MAX_HEALTH) != null, "Fading ended early");
            tick.invoke(data);
            require(readTime(target) == 0, "Fading timer did not expire");
            for (var attr : ATTRS) require(modifier(target, attr) == null, "stale Fading modifier: " + attr);
            return second;
        }

        private static AttributeModifier modifier(LivingEntity target, Attribute attr) {
            return target.getAttribute(attr).getModifier((UUID) IDS.get(attr));
        }
    }

    private static void close(double actual, double expected, String detail) {
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > 0.0001)
            throw new IllegalStateException(detail + ": expected " + expected + " but got " + actual);
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }

    private RevelationCombatSmoke() {}
}
