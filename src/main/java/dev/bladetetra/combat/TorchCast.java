package dev.bladetetra.combat;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.item.SwordType;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.util.InputCommand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A regular survival torch placement, launched at a verified face by a native upper slash. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class TorchCast {
    static final double RANGE = 20.0D;
    private static final double ARRIVAL_REACH = RANGE + 1.0D;

    static int flightTicks(double distance) {
        return Math.max(4, (int) Math.ceil(distance / 1.75D));
    }
    private static final Map<UUID, Flight> IN_FLIGHT = new HashMap<>();

    private TorchCast() {}

    public static void committed(ServerPlayer player, ISlashBladeState state) {
        var blade = player.getMainHandItem();
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (!ComboStateRegistry.UPPERSLASH.getId().equals(state.getComboSeq())
                || state.getLastActionTime() != now || !player.onGround() || player.isPassenger()
                || !player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild
                || !(blade.getItem() instanceof ModularSlashBladeItem)
                || blade.getCapability(ItemSlashBlade.BLADESTATE).orElse(null) != state
                || !ForgingImprovements.has(blade, ModularSlashBladeItem.BLADE_SLOT,
                        ForgingImprovements.TECHNIQUE_TORCH_CAST)
                || SwordType.from(blade).contains(SwordType.BROKEN) || IN_FLIGHT.containsKey(player.getUUID())) {
            return;
        }
        var keys = StyleBranchRuntime.commands(player);
        if (!(keys.contains(InputCommand.SNEAK) && keys.contains(InputCommand.BACK)
                && keys.contains(InputCommand.R_CLICK))) return;

        ItemStack torch = torchIn(player.getInventory());
        if (torch.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.blade_tetra.torch_cast.no_torch"), true);
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 rayEnd = eye.add(player.getLookAngle().scale(RANGE));
        BlockHitResult aim = trace(level, player, eye, rayEnd);
        if (aim == null || !validPlacement(level, player, aim, torch)) return;

        Vec3 start = eye.add(player.getLookAngle().scale(0.58D)).add(0D, -0.55D, 0D);
        IN_FLIGHT.put(player.getUUID(), new Flight(player, level, blade, eye, rayEnd, start, aim, now, flightTicks(eye.distanceTo(aim.getLocation()))));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Flight f = IN_FLIGHT.get(player.getUUID());
        if (f == null) return;
        if (f.owner != player || f.level != player.level() || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || player.getMainHandItem() != f.blade) {
            IN_FLIGHT.remove(player.getUUID());
            return;
        }
        long age = f.level.getGameTime() - f.created;
        if (age <= 0L) return;
        if (age >= f.duration) {
            // Keep the flight latch through placement callbacks and release it even if a hook throws.
            try {
                BlockHitResult check = trace(f.level, player, f.eye, f.rayEnd);
                if (sameFace(check, f.target) && player.getEyePosition().distanceToSqr(check.getLocation()) <= ARRIVAL_REACH * ARRIVAL_REACH
                        && place(f.level, player, check)) {
                    Vec3 end = check.getLocation();
                    f.level.sendParticles(ParticleTypes.SMALL_FLAME, end.x, end.y, end.z, 4, .062D, .08D, .062D, .012D);
                }
            } finally {
                IN_FLIGHT.remove(player.getUUID());
            }
            return;
        }
        double t = age / (double) f.duration;
        // Only the visual has lift. Line-of-sight and the terminal face never depend on it.
        Vec3 end = f.target.getLocation();
        Vec3 p = f.visualStart.lerp(end, t).add(0D, .14D * Math.sin(Math.PI * t), 0D);
        f.level.sendParticles(ParticleTypes.SMALL_FLAME, p.x, p.y, p.z, 2, .022D, .025D, .022D, .009D);
        f.level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0D, 0D, 0D, .008D);
    }

    static boolean sameFace(BlockHitResult a, BlockHitResult b) {
        return a != null && b != null && a.getType() == HitResult.Type.BLOCK && b.getType() == HitResult.Type.BLOCK
                && a.getDirection() == b.getDirection() && a.getBlockPos().equals(b.getBlockPos());
    }

    static ItemStack torchIn(Inventory inv) {
        // Main inventory and hotbar only, including the very last backpack slot.
        for (ItemStack stack : inv.items) {
            if (!stack.isEmpty() && stack.is(Items.TORCH)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static BlockHitResult trace(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to) {
        // Do not force destination chunks to load or raycast into unloaded terrain.
        // Use the same block traversal as clip, including a ray that briefly grazes a chunk corner.
        boolean loaded = BlockGetter.<Boolean, ServerLevel>traverseBlocks(from, to, level,
                (world, pos) -> world.hasChunkAt(pos) ? null : Boolean.FALSE, world -> Boolean.TRUE);
        if (!loaded) return null;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    static boolean validPlacement(ServerLevel level, ServerPlayer player, BlockHitResult hit, ItemStack stack) {
        if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild
                || stack.isEmpty() || !stack.is(Items.TORCH) || hit == null || hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() == Direction.DOWN) return false;
        BlockPos support = hit.getBlockPos();
        Direction face = hit.getDirection();
        BlockPos dest = support.relative(face);
        if (!level.hasChunkAt(support) || !level.hasChunkAt(dest)
                || !level.getWorldBorder().isWithinBounds(dest) || level.isOutsideBuildHeight(dest)
                || !level.mayInteract(player, support) || !level.mayInteract(player, dest)
                || !player.mayUseItemAt(support, face, stack)
                || !level.getBlockState(dest).isAir() || !level.getFluidState(support).isEmpty()
                || !level.getFluidState(dest).isEmpty()) return false;
        var intended = face == Direction.UP ? Blocks.TORCH.defaultBlockState()
                : Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, face);
        return intended.canSurvive(level, dest);
    }

    static boolean place(ServerLevel level, ServerPlayer player, BlockHitResult hit) {
        ItemStack stack = torchIn(player.getInventory());
        if (!validPlacement(level, player, hit, stack)) return false;
        // Use the actual inventory stack in the vanilla/Forge placement path. On a Forge
        // placement veto it restores both the world snapshot and the original stack.
        // Never switch held items, manually shrink the stack, or setBlock around a veto.
        var result = stack.useOn(new BackpackTorchContext(level, player, stack, hit));
        if (result.consumesAction()) player.getInventory().setChanged();
        return result.consumesAction();
    }

    private static final class BackpackTorchContext extends UseOnContext {
        BackpackTorchContext(ServerLevel level, ServerPlayer player, ItemStack stack, BlockHitResult hit) {
            super(level, player, InteractionHand.MAIN_HAND, stack, hit);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        IN_FLIGHT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        IN_FLIGHT.entrySet().removeIf(e -> e.getValue().level.getServer() == event.getServer());
    }

    private record Flight(ServerPlayer owner, ServerLevel level, ItemStack blade, Vec3 eye, Vec3 rayEnd,
                          Vec3 visualStart, BlockHitResult target, long created, int duration) {}
}
