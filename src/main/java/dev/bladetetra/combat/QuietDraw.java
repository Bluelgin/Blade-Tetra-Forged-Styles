package dev.bladetetra.combat;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.network.ModNetwork;
import dev.bladetetra.network.QuietDrawPacket;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.item.SwordType;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID)
public final class QuietDraw {
    public static final int DURATION = 120 * 20;
    public static final int COOL_DOWN = 15 * 20;
    private static final int WIND_UP = 8;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private QuietDraw() {}

    /** Match only the held inscribed blade; neither another player nor the same player's chest is hushed. */
    public static boolean muffles(GameEvent event, GameEvent.Context context) {
        return (event == GameEvent.STEP || event == GameEvent.HIT_GROUND)
                && context.sourceEntity() instanceof ServerPlayer player && active(player);
    }

    private static boolean active(ServerPlayer player) {
        var s = SESSIONS.get(player.getUUID());
        return s != null && s.ends > player.serverLevel().getGameTime() && player.isAlive()
                && s.dimension == player.level().dimension() && s.blade == player.getMainHandItem();
    }

    private static boolean stillSheathed(ISlashBladeState state, ServerPlayer player) {
        var id = state.resolvCurrentComboState(player);
        return ComboStateRegistry.NONE.getId().equals(id) || ComboStateRegistry.STANDBY.getId().equals(id);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent tick) {
        if (tick.phase != TickEvent.Phase.END || !(tick.player instanceof ServerPlayer player)) return;
        var stack = player.getMainHandItem();
        var session = SESSIONS.get(player.getUUID());
        long now = player.serverLevel().getGameTime();
        var state = stack.getCapability(ItemSlashBlade.BLADESTATE).orElse(null);
        if (!(stack.getItem() instanceof ModularSlashBladeItem) || state == null || player.isSpectator()
                || !player.isAlive() || SwordType.from(stack).contains(SwordType.BROKEN)
                || !ForgingImprovements.has(stack, ModularSlashBladeItem.BLADE_SLOT, ForgingImprovements.TECHNIQUE_QUIET_DRAW)) {
            if (session != null) {
                end(player, session, now);
                session.blade = ItemStack.EMPTY;
                session.charge = 0;
                if (session.ready <= now) SESSIONS.remove(player.getUUID());
            }
            return;
        }
        if (session == null) {
            session = new Session();
            SESSIONS.put(player.getUUID(), session);
        }
        if (session.blade != stack || session.dimension != player.level().dimension()) {
            end(player, session, now);
            session.blade = stack;
            session.dimension = player.level().dimension();
            session.charge = 0;
        }
        boolean sheathed = stillSheathed(state, player);
        if (session.ends > 0 && (!sheathed || now >= session.ends)) end(player, session, now);
        if (!player.isShiftKeyDown()) session.charge = 0;
        else if (session.charge >= 0 && sheathed && session.ends == 0 && now >= session.ready
                && player.onGround() && !player.isPassenger() && !player.isInWater()) {
            if (++session.charge == WIND_UP) {
                session.charge = -1; // A single hold never retriggers by itself.
                session.ends = now + DURATION;
                send(player, 0, player.position());
                player.displayClientMessage(Component.translatable("blade_tetra.quiet_draw.start"), true);
            }
        } else if (session.charge > 0) session.charge = 0;
        if (session.ends - now == 200)
            player.displayClientMessage(Component.translatable("blade_tetra.quiet_draw.fading"), true);
    }

    /** Stop at the actual native attack commit, even before the next player tick. */
    public static void committed(ServerPlayer player, ISlashBladeState state) {
        if (!active(player) || stillSheathed(state, player)) return;
        end(player, SESSIONS.get(player.getUUID()), player.serverLevel().getGameTime());
    }

    @SubscribeEvent
    public static void gameEvent(VanillaGameEvent event) {
        if (!(event.getCause() instanceof ServerPlayer player) || !active(player)) return;
        var kind = event.getVanillaEvent();
        var session = SESSIONS.get(player.getUUID());
        long now = player.serverLevel().getGameTime();
        if (kind == GameEvent.HIT_GROUND && session.lastLanding != now) {
            session.lastLanding = now;
            send(player, 1, event.getEventPosition());
        } else if (kind == GameEvent.CONTAINER_OPEN) {
            send(player, 2, event.getEventPosition());
        }
    }

    private static void end(ServerPlayer player, Session session, long now) {
        if (session.ends == 0) return;
        session.ends = 0;
        session.ready = now + COOL_DOWN;
        send(player, 3, player.position());
    }

    private static void send(ServerPlayer player, int phase, Vec3 pos) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new QuietDrawPacket(phase, player.getId(), pos, player.getYRot()));
    }

    @SubscribeEvent
    public static void leave(PlayerEvent.PlayerLoggedOutEvent e) { SESSIONS.remove(e.getEntity().getUUID()); }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); }

    private static final class Session {
        ItemStack blade = ItemStack.EMPTY;
        int charge;
        ResourceKey<Level> dimension;
        long ends, ready, lastLanding = -1;
    }
}
