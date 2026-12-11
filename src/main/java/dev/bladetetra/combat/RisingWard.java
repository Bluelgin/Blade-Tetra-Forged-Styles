package dev.bladetetra.combat;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.network.ModNetwork;
import dev.bladetetra.network.RisingWardPacket;
import dev.bladetetra.visual.MaterialSlashEffectResolver;
import mods.flammpfeil.slashblade.capability.concentrationrank.CapabilityConcentrationRank;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.item.SwordType;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.util.InputCommand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static dev.bladetetra.combat.RisingWardGeometry.*;

/** Observes the native upper slash; terrain, hostile-mob movement and Rank stay server-owned. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class RisingWard {
    private static final double VIEW_DISTANCE_SQR = 64.0D * 64.0D;
    private static final double FACE_GAP = 0.025D;
    private static final int BLOCK_IMPACT_INTERVAL = 8;
    // The longer ward is for breathing room, not more single-cast chip damage.
    private static final int CHIP_INTERVAL = 20;
    private static final int MAX_CONTACTS_PER_TICK = 10;
    private static final float CHIP_DAMAGE = 1.0F;
    private static final double[] LIFT = {0.0D, 0.125D, 0.25D, 0.5D, 0.875D};
    private static final double[] SHIFT = {0.0D, 0.4D, -0.4D, 0.8D, -0.8D};
    private static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath("forge", "bosses"));
    private static final AttributeModifier SLOW = new AttributeModifier(
            UUID.fromString("6913d118-4daf-4cb5-8a73-a8c680203d21"), "Rising Ward slow", -0.15D,
            AttributeModifier.Operation.MULTIPLY_TOTAL);
    private static final AttributeModifier WEAK = new AttributeModifier(
            UUID.fromString("edb537c4-9eee-4487-bcba-1dd5846ebad4"), "Rising Ward weakness", -0.20D,
            AttributeModifier.Operation.MULTIPLY_TOTAL);
    private static final Map<ServerLevel, WardWorld> WORLDS = new IdentityHashMap<>();
    private static int nextId = 1;

    private RisingWard() {}

    /** Called by the existing exact commit-site bridge while native use() still owns R_CLICK. */
    public static void committed(ServerPlayer player, ISlashBladeState state) {
        if (!ComboStateRegistry.UPPERSLASH.getId().equals(state.getComboSeq())
                || !player.onGround() || player.isPassenger() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        var blade = player.getMainHandItem();
        if (!(blade.getItem() instanceof ModularSlashBladeItem)
                || !ForgingImprovements.has(blade, ModularSlashBladeItem.BLADE_SLOT,
                        ForgingImprovements.TECHNIQUE_RISING_WARD)
                || blade.getCapability(ItemSlashBlade.BLADESTATE).orElse(null) != state
                || SwordType.from(blade).contains(SwordType.BROKEN)) {
            return;
        }
        var commands = StyleBranchRuntime.commands(player);
        if (!commands.contains(InputCommand.SNEAK) || !commands.contains(InputCommand.BACK)
                || !commands.contains(InputCommand.R_CLICK)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        var current = WORLDS.get(level);
        var prior = current == null ? null : current.wards.get(player.getUUID());
        if (state.getLastActionTime() != now || prior != null && prior.createdAt == now) {
            return;
        }
        var rank = player.getCapability(CapabilityConcentrationRank.RANK_POINT).orElse(null);
        if (rank == null) return;
        long cost = rankCost(rank.getMaxCapacity());
        if (cost == 0 || rank.getRankPoint(now) < cost) return;

        rank.addRankPoint(player, -cost);
        WardWorld world = WORLDS.computeIfAbsent(level, key -> new WardWorld());
        if (prior != null) prior.close();
        Ward ward = new Ward(takeId(), player, player.position(), player.getYRot(), now,
                MaterialSlashEffectResolver.resolve(blade).color());
        world.wards.put(player.getUUID(), ward);
        ward.updateViewers(now);
        level.playSound(null, ward.origin.x, ward.origin.y, ward.origin.z, SoundEvents.TRIDENT_RETURN,
                SoundSource.PLAYERS, 0.56F, 0.83F);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void snapshotBeforeMobMovement(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        WardWorld world = WORLDS.get(level);
        if (world != null && !world.wards.isEmpty() && isHostileType(mob)) {
            // Keep the real pre-move position even when both endpoints are outside the corridor.
            world.previous.putIfAbsent(mob, mob.position());
        }
    }

    /** A weak mob cannot reach through the actual rail with a vanilla melee swing. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void protectAcrossEdge(LivingAttackEvent event) {
        var defender = event.getEntity();
        DamageSource source = event.getSource();
        if (!(defender.level() instanceof ServerLevel level)
                || !(source.getDirectEntity() instanceof Mob mob) || source.getEntity() != mob
                || !(source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))
                || !isHostileType(mob)) {
            return;
        }
        WardWorld world = WORLDS.get(level);
        if (world == null) return;
        long now = level.getGameTime();
        for (Ward ward : world.wards.values()) {
            if (now >= ward.expiresAt() || !ward.owner.isAlive() || ward.owner.level() != level
                    || !(defender instanceof Player || ward.owner.isAlliedTo(defender))
                    || !eligibleMob(ward.owner, mob) || isStrong(ward, mob)) {
                continue;
            }
            Point inside = ward.local(defender.position().add(0.0D, defender.getBbHeight() * 0.52D, 0.0D));
            double age = now - ward.createdAt;
            Volume core = ward.frame.openedVolume(0.0D, 0.0D, 0.0D, inside.z(), age);
            if (core == null || !core.contains(inside)) continue;
            Vec3 preMove = world.previous.getOrDefault(mob, mob.position());
            double attackHeight = mob.getBbHeight() * 0.56D;
            Point outside = ward.local(mob.position().add(0.0D, attackHeight, 0.0D));
            if (core.contains(outside)) {
                outside = ward.local(preMove.add(0.0D, attackHeight, 0.0D));
            }
            if (core.contains(outside)) continue; // Already inside, not reaching through an edge.
            Crossing impact = core.crossing(outside, inside);
            if (impact != null && Math.abs(impact.contact().x()) > widthAt(impact.contact().z(), age) + 1.0e-6D) {
                continue;
            }
            if (impact != null && impact.face() != null) {
                event.setCanceled(true);
                blockedImpact(ward, mob, ward.world(impact.contact()), now);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        WardWorld world = WORLDS.get(level);
        if (world == null) return;
        long now = level.getGameTime();
        var strongNow = new IdentityHashMap<Mob, Ward>();
        for (Iterator<Ward> wards = world.wards.values().iterator(); wards.hasNext();) {
            Ward ward = wards.next();
            if (now >= ward.expiresAt() || !ward.owner.isAlive() || ward.owner.isRemoved()
                    || ward.owner.level() != level) {
                ward.close();
                wards.remove();
                continue;
            }
            if ((now - ward.createdAt) % 5 == 0) ward.updateViewers(now);
            // Spawns or newly loaded mobs may have no movement sample; still eject actual overlaps.
            for (Mob mob : level.getEntitiesOfClass(Mob.class, ward.aabb, RisingWard::isHostileType)) {
                handle(ward, mob, world.previous.getOrDefault(mob, mob.position()), strongNow, now);
            }
            // Crossings can leave the mob entirely beyond the narrowphase's query box.
            for (var move : world.previous.entrySet()) {
                Mob mob = move.getKey();
                if (!ward.aabb.intersects(mob.getBoundingBox())
                        && ward.aabb.inflate(Math.max(mob.getBbWidth(), mob.getBbHeight())).intersects(
                                new AABB(move.getValue(), mob.position()).inflate(0.001D))) {
                    handle(ward, mob, move.getValue(), strongNow, now);
                }
            }
        }

        updateStrongMobs(level, world, strongNow, now);
        world.previous.clear();
        if (world.wards.isEmpty()) WORLDS.remove(level);
    }

    private static void handle(Ward ward, Mob mob, Vec3 from, Map<Mob, Ward> strongNow, long now) {
        if (!eligibleMob(ward.owner, mob)) return;
        Point start = ward.local(from);
        Point end = ward.local(mob.position());
        AABB box = mob.getBoundingBox();
        double age = now - ward.createdAt;
        double xHalf = box.getXsize() * 0.5D, zHalf = box.getZsize() * 0.5D;
        Volume endVolume = ward.frame.openedVolume(xHalf, zHalf, box.getYsize(), end.z(), age);
        boolean inside = endVolume != null && endVolume.contains(end);
        if (isStrong(ward, mob)) {
            if (inside) strongNow.putIfAbsent(mob, ward);
            return;
        }
        // A creature already inside may leave the protected volume freely.
        Volume startVolume = ward.frame.openedVolume(xHalf, zHalf, box.getYsize(), start.z(), age);
        if (!inside && startVolume != null && startVolume.contains(start)) return;
        // A lateral sweep intersects the common width of its two longitudinal endpoints.
        // When the advancing line grows around a mob, resolve its actual end overlap instead.
        double narrowerZ = widthAt(start.z(), age) < widthAt(end.z(), age) ? start.z() : end.z();
        Volume volume = ward.frame.openedVolume(xHalf, zHalf, box.getYsize(), narrowerZ, age);
        Crossing contact = volume == null ? null : volume.crossing(start, end);
        if (contact == null) {
            if (!inside) return;
            volume = endVolume;
        }
        Face entry = contact == null ? null : contact.face();
        Point origin = contact == null || entry == null ? end : contact.contact();
        Face pushed = deflect(ward, mob, volume, entry, origin, from, age < OPEN_TICKS);
        blockedImpact(ward, mob, ward.contact(origin, entry == null ? pushed : entry, age), now);
    }

    private static boolean isStrong(Ward ward, Mob mob) {
        return mob.getMaxHealth() > ward.ownerMaxHealth || isBoss(mob);
    }

    private static void blockedImpact(Ward ward, Mob mob, Vec3 at, long now) {
        if (ward.nextBlock.getOrDefault(mob.getUUID(), Long.MIN_VALUE) <= now) {
            ward.nextBlock.put(mob.getUUID(), now + BLOCK_IMPACT_INTERVAL);
            ward.impact(at, true);
        }
    }

    private static Face deflect(Ward ward, Mob mob, Volume volume, Face entry, Point contact, Vec3 from, boolean opening) {
        if (entry != null) {
            Vec3 edge = ward.world(volume.justOutside(entry, contact, FACE_GAP));
            if (safe(ward.level, mob, edge)) {
                moveOutside(ward, mob, edge, entry);
                return entry;
            }
            // Failed contact placement cannot push an entity through surrounding blocks.
            if (!volume.contains(ward.local(from)) && safe(ward.level, mob, from)) {
                moveOutside(ward, mob, from, entry);
                return entry;
            }
            deflectVelocity(ward, mob, entry);
            return entry;
        }

        // The opening stroke parts nearby mobs to the sides when there's room,
        // instead of pushing a mob straight ahead into the escape route.
        List<Face> faces = new ArrayList<>(List.of(Face.LEFT, Face.RIGHT, Face.BACK, Face.FRONT));
        faces.sort(Comparator.<Face>comparingInt(face -> opening && !lateral(face) ? 1 : 0)
                .thenComparingDouble(face -> volume.distanceTo(face, contact)));
        for (Face face : faces) {
            Point edge = volume.justOutside(face, contact, FACE_GAP);
            for (double rise : LIFT) {
                for (double shift : SHIFT) {
                    boolean lateral = lateral(face);
                    Vec3 target = ward.world(new Point(edge.x() + (lateral ? 0.0D : shift),
                            edge.y() + rise, edge.z() + (lateral ? shift : 0.0D)));
                    if (safe(ward.level, mob, target) && clearPath(ward.level, mob, target)) {
                        moveOutside(ward, mob, target, face);
                        return face;
                    }
                }
            }
        }
        // No reachable clear space (e.g. locked in a one-block pit). Leave it
        // inside the terrain rather than clipping it; retry on the next tick.
        deflectVelocity(ward, mob, faces.get(0));
        return faces.get(0);
    }

    private static boolean lateral(Face face) {
        return face == Face.LEFT || face == Face.RIGHT;
    }

    private static boolean safe(ServerLevel level, Mob mob, Vec3 target) {
        AABB targetBox = mob.getBoundingBox().move(target.subtract(mob.position()));
        return level.hasChunkAt(BlockPos.containing(target))
                && level.getWorldBorder().isWithinBounds(targetBox) && level.noCollision(mob, targetBox);
    }

    private static boolean clearPath(ServerLevel level, Mob mob, Vec3 target) {
        Vec3 from = mob.position();
        int steps = Math.max(1, Mth.ceil(from.distanceTo(target) / 0.24D));
        for (int i = 1; i < steps; i++) {
            if (!safe(level, mob, from.lerp(target, (double) i / steps))) return false;
        }
        return true;
    }

    private static void moveOutside(Ward ward, Mob mob, Vec3 point, Face face) {
        mob.setPos(point.x, point.y, point.z);
        deflectVelocity(ward, mob, face);
    }

    private static void deflectVelocity(Ward ward, Mob mob, Face face) {
        Vec3 motion = mob.getDeltaMovement();
        Point local = ward.frame.local(motion.x, motion.y, motion.z);
        Point adjusted = switch (face) {
            case LEFT -> new Point(Math.min(-0.2D, local.x()), local.y(), local.z());
            case RIGHT -> new Point(Math.max(0.2D, local.x()), local.y(), local.z());
            case BACK -> new Point(local.x(), local.y(), Math.min(-0.2D, local.z()));
            case FRONT -> new Point(local.x(), local.y(), Math.max(0.2D, local.z()));
            case TOP -> new Point(local.x(), Math.max(0.065D, local.y()), local.z());
            case BOTTOM -> new Point(local.x(), Math.min(-0.065D, local.y()), local.z());
        };
        Point world = ward.frame.world(adjusted);
        mob.setDeltaMovement(world.x(), world.y(), world.z());
        mob.hasImpulse = true;
    }

    private static void updateStrongMobs(ServerLevel level, WardWorld world, Map<Mob, Ward> present, long now) {
        for (Iterator<Mob> tracked = world.nextChip.keySet().iterator(); tracked.hasNext();) {
            Mob mob = tracked.next();
            if (!present.containsKey(mob)) {
                setSuppressed(mob, false);
                tracked.remove();
            }
        }
        for (var entry : present.entrySet()) {
            Mob mob = entry.getKey();
            Ward ward = entry.getValue();
            if (!mob.isAlive()) continue;
            Long next = world.nextChip.get(mob);
            if (next == null) {
                setSuppressed(mob, true);
                world.nextChip.put(mob, now + CHIP_INTERVAL);
                ward.impact(mob.position().add(0.0D, Math.min(2.2D, mob.getBbHeight() * 0.53D), 0.0D), false);
            } else if (next <= now) {
                world.nextChip.put(mob, now + CHIP_INTERVAL);
                // Environmental Technique damage is not an owner-attributed hit
                // and the inherited scope suppresses native Rank/proc listeners.
                DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                        .getHolderOrThrow(BladeTechniqueHandler.TECHNIQUE_DAMAGE));
                if (InheritedCombatDamage.apply(() -> mob.hurt(source, CHIP_DAMAGE))) {
                    ward.impact(mob.position().add(0.0D, Math.min(2.2D, mob.getBbHeight() * 0.53D), 0.0D), false);
                }
            }
        }
    }

    private static void setSuppressed(Mob mob, boolean enabled) {
        modify(mob.getAttribute(Attributes.MOVEMENT_SPEED), SLOW, enabled);
        modify(mob.getAttribute(Attributes.ATTACK_DAMAGE), WEAK, enabled);
    }

    private static void modify(net.minecraft.world.entity.ai.attributes.AttributeInstance instance,
                               AttributeModifier modifier, boolean enabled) {
        if (instance == null) return;
        if (enabled && !instance.hasModifier(modifier)) {
            instance.addTransientModifier(modifier);
        } else if (!enabled) {
            instance.removeModifier(modifier.getId());
        }
    }

    private static boolean isHostileType(Mob mob) {
        return mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER;
    }

    private static boolean eligibleMob(ServerPlayer owner, Mob mob) {
        return mob.isAlive() && !mob.isRemoved() && !mob.isPassenger() && !owner.isAlliedTo(mob)
                && !mob.isAlliedTo(owner)
                && !(mob instanceof OwnableEntity owned && owned.getOwnerUUID() != null)
                && (!(mob instanceof NeutralMob) || mob.getTarget() == owner
                        || mob.getTarget() != null && owner.isAlliedTo(mob.getTarget()));
    }

    private static boolean isBoss(Mob mob) {
        // The dragon is not a Mob in all supported APIs; type checks and the
        // Forge tag keep bosses that do enter the mob path on the soft rules.
        return mob.getType() == EntityType.WITHER || mob.getType() == EntityType.ENDER_DRAGON
                || mob.getType().is(BOSSES);
    }

    private static int takeId() {
        int result = nextId;
        nextId = nextId == Integer.MAX_VALUE ? 1 : nextId + 1;
        return result;
    }

    @SubscribeEvent
    public static void endOnLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) endOwnerWards(player);
    }

    @SubscribeEvent
    public static void endOnDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) endOwnerWards(player);
    }

    private static void endOwnerWards(ServerPlayer player) {
        for (WardWorld world : WORLDS.values()) {
            Ward ward = world.wards.get(player.getUUID());
            if (ward != null && ward.owner == player) {
                ward.close();
                world.wards.remove(player.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void levelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) cleanup(WORLDS.remove(level));
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        for (Iterator<Map.Entry<ServerLevel, WardWorld>> it = WORLDS.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            if (entry.getKey().getServer() == event.getServer()) {
                cleanup(entry.getValue());
                it.remove();
            }
        }
    }

    private static void cleanup(WardWorld world) {
        if (world == null) return;
        world.nextChip.keySet().forEach(mob -> setSuppressed(mob, false));
        world.nextChip.clear();
        world.previous.clear();
        world.wards.clear();
    }

    private static final class WardWorld {
        final Map<UUID, Ward> wards = new LinkedHashMap<>();
        final Map<Mob, Vec3> previous = new IdentityHashMap<>();
        final Map<Mob, Long> nextChip = new IdentityHashMap<>();
    }

    private static final class Ward {
        final int id;
        final ServerLevel level;
        final ServerPlayer owner;
        final Vec3 origin;
        final float yaw;
        final int color;
        final float ownerMaxHealth;
        final long createdAt;
        final Frame frame;
        final AABB aabb;
        final Set<UUID> viewers = new HashSet<>();
        final Map<UUID, Long> nextBlock = new LinkedHashMap<>();
        private long contactTick = Long.MIN_VALUE;
        private int contactsThisTick;

        Ward(int id, ServerPlayer owner, Vec3 origin, float yaw, long now, int color) {
            this.id = id;
            this.owner = owner;
            this.level = owner.serverLevel();
            this.origin = origin;
            this.yaw = yaw;
            this.color = color;
            this.ownerMaxHealth = owner.getMaxHealth();
            this.createdAt = now;
            this.frame = Frame.ofDegrees(yaw);
            this.aabb = new AABB(world(new Point(-HALF_WIDTH, 0.0D, REAR)),
                    world(new Point(HALF_WIDTH, HEIGHT, FRONT)))
                    .minmax(new AABB(world(new Point(HALF_WIDTH, 0.0D, REAR)),
                            world(new Point(-HALF_WIDTH, HEIGHT, FRONT))));
        }

        long expiresAt() { return createdAt + TOTAL_TICKS; }
        Point local(Vec3 world) {
            return frame.local(world.x - origin.x, world.y - origin.y, world.z - origin.z);
        }
        Vec3 world(Point point) {
            Point world = frame.world(point);
            return origin.add(world.x(), world.y(), world.z());
        }
        Vec3 contact(Point center, Face face, double age) {
            double back = openedRear(age), front = bladeFront(age);
            double z = Mth.clamp(center.z(), back, front);
            double width = widthAt(z, age);
            double x = Mth.clamp(center.x(), -width, width);
            double y = Mth.clamp(center.y() + 0.9D, 0.3D, HEIGHT - 0.15D);
            return switch (face) {
                case LEFT -> world(new Point(-width, y, z));
                case RIGHT -> world(new Point(width, y, z));
                case BACK -> world(new Point(x, y, back));
                case FRONT -> world(new Point(x, y, front));
                case TOP -> world(new Point(x, HEIGHT, z));
                case BOTTOM -> world(new Point(x, 0.05D, z));
            };
        }

        void updateViewers(long now) {
            Set<UUID> seen = new HashSet<>();
            for (ServerPlayer viewer : level.players()) {
                UUID uuid = viewer.getUUID();
                if (viewer.position().distanceToSqr(origin) <= VIEW_DISTANCE_SQR) {
                    seen.add(uuid);
                    if (viewers.add(uuid)) {
                        send(viewer, RisingWardPacket.open(id, origin, yaw, (int) (expiresAt() - now), color, createdAt));
                    }
                } else if (viewers.remove(uuid)) {
                    send(viewer, RisingWardPacket.close(id));
                }
            }
            viewers.retainAll(seen);
        }

        void impact(Vec3 spot, boolean blocked) {
            long now = level.getGameTime();
            if (contactTick != now) {
                contactTick = now;
                contactsThisTick = 0;
            }
            if (contactsThisTick++ < MAX_CONTACTS_PER_TICK) {
                report(RisingWardPacket.impact(id, spot, blocked));
            }
        }
        void close() {
            report(RisingWardPacket.close(id));
            viewers.clear();
        }
        private void report(RisingWardPacket packet) {
            for (ServerPlayer player : level.players()) {
                if (viewers.contains(player.getUUID())) send(player, packet);
            }
        }
        private static void send(ServerPlayer viewer, RisingWardPacket packet) {
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), packet);
        }
    }
}
