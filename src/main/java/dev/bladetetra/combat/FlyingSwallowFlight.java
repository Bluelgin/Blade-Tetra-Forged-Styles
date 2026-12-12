package dev.bladetetra.combat;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.network.FlyingSwallowPacket;
import dev.bladetetra.network.ModNetwork;
import mods.flammpfeil.slashblade.capability.concentrationrank.CapabilityConcentrationRank;
import mods.flammpfeil.slashblade.capability.concentrationrank.IConcentrationRank;
import mods.flammpfeil.slashblade.item.SwordType;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Tetra's 飞燕 inscription temporarily lends vanilla flight while it burns native Rank. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class FlyingSwallowFlight {
    private static final String AIR_SPENT = "blade_tetra_flying_swallow_spent";
    private static final String SAVE_LEASE = "blade_tetra_flying_swallow_temporary_flight";
    private static final int VISUAL_SYNC_INTERVAL = 4;
    private static final Map<UUID, Flight> ACTIVE = new HashMap<>();

    private static final Map<ServerPlayer, Long> LAST_PRESS = new WeakHashMap<>();
    private static final Map<ServerPlayer, AttackIntent> PENDING_ATTACK = new WeakHashMap<>();

    private record AttackIntent(ItemStack blade, int slot, boolean useTap, long expiresAt) {}

    private FlyingSwallowFlight() {}

    public static void requestAttack(ServerPlayer player, int slot, boolean useTap) {
        ItemStack blade = player.getMainHandItem();
        if (slot != player.getInventory().selected || !hasTechnique(blade) || !canRide(player)) return;
        if (!player.onGround()) {
            PENDING_ATTACK.remove(player);
            attack(player, useTap);
        } else {
            // The client only hints that it was airborne; wait briefly for server movement
            // to confirm takeoff, and never act if the player stays grounded or swaps blades.
            PENDING_ATTACK.put(player, new AttackIntent(blade, slot, useTap,
                    player.serverLevel().getGameTime() + 2));
        }
    }

    public static void attack(ServerPlayer player, boolean useTap) {
        if (player.onGround() || !hasTechnique(player.getMainHandItem())) return;
        // The client emits useTap only on a short release. Leaving native use untouched
        // preserves charge behavior; a stale main-hand use animation must not eat the click.
        if (useTap && (player.isShiftKeyDown() || (player.isUsingItem()
                && player.getUsedItemHand() != InteractionHand.MAIN_HAND))) return;
        long tick = player.serverLevel().getGameTime();
        if (LAST_PRESS.getOrDefault(player, Long.MIN_VALUE) == tick) return;
        LAST_PRESS.put(player, tick);
        Flight flight = ACTIVE.get(player.getUUID());
        if (flight != null) {
            finish(player, flight, heldBlade(player, flight)
                    ? FlyingSwallowPacket.MANUAL_SHATTER : FlyingSwallowPacket.QUIET_END, true);
            return;
        }
        Abilities abilities = player.getAbilities();
        if (!canRide(player) || abilities.mayfly || abilities.flying
                || player.getPersistentData().getBoolean(AIR_SPENT)) {
            return;
        }
        ItemStack blade = player.getMainHandItem();
        var types = SwordType.from(blade);
        if (types.contains(SwordType.BROKEN)) {
            return;
        }
        IConcentrationRank rank = player.getCapability(CapabilityConcentrationRank.RANK_POINT).orElse(null);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (rank == null || rank.getMaxCapacity() <= 0 || rank.getRankPoint(now) <= 0) {
            return;
        }

        flight = new Flight(player, blade, player.getInventory().selected, level, now,
                new FlyingSwallowFuel(rank.getMaxCapacity(), rank.getRankPoint(now)));
        ACTIVE.put(player.getUUID(), flight);
        player.getPersistentData().putBoolean(AIR_SPENT, true);
        // Runtime ownership is never restored; marker only lets a relog recover a stale
        // abilities snapshot if the server stopped abruptly during a periodic save.
        player.getPersistentData().putBoolean(SAVE_LEASE, true);
        abilities.mayfly = true;
        abilities.flying = true;
        player.onUpdateAbilities();
        Vec3 velocity = player.getDeltaMovement();
        if (velocity.y < 0.0) {
            player.setDeltaMovement(velocity.x, 0.0, velocity.z);
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        player.resetFallDistance();
        publish(player, FlyingSwallowPacket.TAKEOFF, flight.fuel.fraction(rank.getRankPoint(now)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        AttackIntent pending = PENDING_ATTACK.get(player);
        if (pending != null) {
            if (player.serverLevel().getGameTime() > pending.expiresAt()
                    || player.getMainHandItem() != pending.blade()
                    || player.getInventory().selected != pending.slot()) {
                PENDING_ATTACK.remove(player);
            } else if (!player.onGround()) {
                PENDING_ATTACK.remove(player);
                attack(player, pending.useTap());
            }
        }
        Flight flight = ACTIVE.get(player.getUUID());
        boolean used = player.getPersistentData().getBoolean(AIR_SPENT);
        if (flight == null && !used) {
            return;
        }
        boolean landed = player.onGround() && !player.level().noCollision(player,
                player.getBoundingBox().move(0.0D, -0.08D, 0.0D));
        if (landed && used) {
            player.getPersistentData().remove(AIR_SPENT);
        }
        if (flight == null) {
            return;
        }
        if (flight.owner != player || player.level() != flight.level || landed
                || !canRide(player) || !player.getAbilities().mayfly || !player.getAbilities().flying
                || !heldBlade(player, flight)) {
            finish(player, flight, FlyingSwallowPacket.QUIET_END, true);
            return;
        }
        var types = SwordType.from(flight.blade);
        if (types.contains(SwordType.BROKEN)) {
            finish(player, flight, FlyingSwallowPacket.QUIET_END, true);
            return;
        }

        IConcentrationRank rank = player.getCapability(CapabilityConcentrationRank.RANK_POINT).orElse(null);
        if (rank == null) {
            finish(player, flight, FlyingSwallowPacket.QUIET_END, true);
            return;
        }
        long now = flight.level.getGameTime();
        if (now <= flight.lastTick) {
            return;
        }
        // The previous explicit payment already set the native clock. Do not charge
        // another point of ambient decay between consecutive authoritative payments.
        if (now == flight.lastTick + 1 && rank.getLastUpdate() == flight.lastTick) {
            rank.setLastUpdte(now);
        }
        flight.lastTick = now;
        long points = Math.max(0, rank.getRankPoint(now));
        var rate = FlyingSwallowFuel.Rate.forBlade(types.contains(SwordType.SEALED),
                types.contains(SwordType.BEWITCHED), types.contains(SwordType.ENCHANTED));
        long cost = flight.fuel.charge(points, rate);
        if (cost > 0L) {
            // Use native mutations so SlashBlade's HUD receives the real new Rank.
            rank.addRankPoint(player, -cost);
        }
        long after = rank.getRankPoint(now);
        player.resetFallDistance();
        if (flight.fuel.depleted(after)) {
            finish(player, flight, FlyingSwallowPacket.EMPTY_SHATTER, true);
        } else if (++flight.ticksSinceSync >= VISUAL_SYNC_INTERVAL) {
            publish(player, FlyingSwallowPacket.CRUISE, flight.fuel.fraction(after));
            flight.ticksSinceSync = 0;
        }
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer pilot)
                || !(event.getEntity() instanceof ServerPlayer observer)) {
            return;
        }
        Flight flight = ACTIVE.get(pilot.getUUID());
        if (flight != null && flight.owner == pilot && pilot.level() == flight.level) {
            pilot.getCapability(CapabilityConcentrationRank.RANK_POINT).ifPresent(rank ->
                    ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> observer),
                            new FlyingSwallowPacket(pilot.getId(), FlyingSwallowPacket.CRUISE,
                                    flight.fuel.fraction(rank.getRankPoint(pilot.level().getGameTime())))));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.getPersistentData().getBoolean(SAVE_LEASE)) {
            player.getPersistentData().remove(SAVE_LEASE);
            revokeOwnFlight(player, true);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_PRESS.remove(player);
            PENDING_ATTACK.remove(player);
            Flight flight = ACTIVE.get(player.getUUID());
            if (flight != null) {
                finish(player, flight, FlyingSwallowPacket.QUIET_END, false);
            }
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_PRESS.remove(player);
            PENDING_ATTACK.remove(player);
            Flight flight = ACTIVE.get(player.getUUID());
            if (flight != null) {
                finish(player, flight, FlyingSwallowPacket.QUIET_END, true);
            }
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Flight flight = ACTIVE.get(player.getUUID());
            if (flight != null && flight.owner != player) {
                finish(flight.owner, flight, FlyingSwallowPacket.QUIET_END, false);
                player.getPersistentData().remove(SAVE_LEASE);
                revokeOwnFlight(player, true);
            }
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        for (Flight flight : new ArrayList<>(ACTIVE.values())) {
            if (flight.owner.getServer() == event.getServer()) {
                finish(flight.owner, flight, FlyingSwallowPacket.QUIET_END, false);
            }
        }
    }

    public static boolean hasTechnique(ItemStack blade) {
        return blade.getItem() instanceof ModularSlashBladeItem
                && ForgingImprovements.has(blade, ModularSlashBladeItem.BLADE_SLOT,
                        ForgingImprovements.TECHNIQUE_FLYING_SWALLOW);
    }

    private static boolean heldBlade(ServerPlayer player, Flight flight) {
        return player.getMainHandItem() == flight.blade && player.getInventory().selected == flight.slot
                && hasTechnique(flight.blade);
    }

    private static boolean canRide(ServerPlayer player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator()
                && !player.isPassenger() && !player.isFallFlying() && !player.isInWaterOrBubble()
                && !player.isInLava() && !player.onClimbable() && !player.isSleeping();
    }

    private static void publish(ServerPlayer player, int phase, float fuel) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new FlyingSwallowPacket(player.getId(), phase, fuel));
        switch (phase) {
            case FlyingSwallowPacket.TAKEOFF -> player.level().playSound(null, player.getX(), player.getY(),
                    player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.56F, 1.33F);
            case FlyingSwallowPacket.MANUAL_SHATTER -> player.level().playSound(null, player.getX(), player.getY(),
                    player.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.78F, 1.24F);
            case FlyingSwallowPacket.EMPTY_SHATTER -> player.level().playSound(null, player.getX(), player.getY(),
                    player.getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.8F, 0.82F);
            default -> {
            }
        }
    }

    private static void finish(ServerPlayer player, Flight flight, int phase, boolean notify) {
        ACTIVE.remove(flight.owner.getUUID(), flight);
        flight.owner.getPersistentData().remove(SAVE_LEASE);
        revokeOwnFlight(flight.owner, notify && player == flight.owner);
        if (notify && player == flight.owner) {
            publish(player, phase, 0.0F);
        }
    }

    private static void revokeOwnFlight(ServerPlayer player, boolean notify) {
        // Creative/spectator game mode owns its own abilities and supersedes this loan.
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        Abilities abilities = player.getAbilities();
        if (abilities.mayfly || abilities.flying) {
            abilities.flying = false;
            abilities.mayfly = false;
        }
        if (notify && player.connection != null) {
            player.onUpdateAbilities();
        }
    }

    private static final class Flight {
        private final ServerPlayer owner;
        private final ItemStack blade;
        private final int slot;
        private final ServerLevel level;
        private final FlyingSwallowFuel fuel;
        private long lastTick;
        private int ticksSinceSync;

        private Flight(ServerPlayer owner, ItemStack blade, int slot, ServerLevel level, long lastTick,
                       FlyingSwallowFuel fuel) {
            this.owner = owner;
            this.blade = blade;
            this.slot = slot;
            this.level = level;
            this.lastTick = lastTick;
            this.fuel = fuel;
        }
    }
}
