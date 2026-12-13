package dev.bladetetra.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.combat.FlyingSwallowFlight;
import dev.bladetetra.network.FlyingSwallowAttackPacket;
import dev.bladetetra.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import se.mickelus.tetra.items.modular.IModularItem;

@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT)
public final class FlyingSwallowInput {
    private static final long MAX_USE_TAP_NANOS = 150_000_000L;
    private static Click pending;
    private static UsePress usePress;

    private FlyingSwallowInput() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mouseInput(InputEvent.MouseButton.Pre event) {
        input(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getAction());
    }

    @SubscribeEvent
    public static void keyboardInput(InputEvent.Key event) {
        input(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getAction());
    }

    private static void input(InputConstants.Key key, int action) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (action == InputConstants.RELEASE && usePress != null && usePress.key().equals(key)) {
            UsePress press = usePress;
            usePress = null;
            if (!ready(mc, player) || player.isShiftKeyDown() || mc.options.keyShift.isDown()
                    || press.click().player() != player || System.nanoTime() - press.start() > MAX_USE_TAP_NANOS) {
                return;
            }
            if (pending == null) pending = press.click();
            return;
        }
        // Press events survive press and release occurring within the same client tick.
        if (action != InputConstants.PRESS || !ready(mc, player)) return;
        ItemStack blade = player.getMainHandItem();
        if (!FlyingSwallowFlight.hasTechnique(blade)) return;
        int slot = player.getInventory().selected;
        if (mc.options.keyAttack.isActiveAndMatches(key)) {
            pending = new Click(player, blade, slot, false, bladeId(blade));
        } else if (mc.options.keyUse.isActiveAndMatches(key)
                && !player.isShiftKeyDown() && !mc.options.keyShift.isDown()) {
            usePress = new UsePress(key, new Click(player, blade, slot, true, bladeId(blade)), System.nanoTime());
        }
    }

    private static boolean ready(Minecraft mc, LocalPlayer player) {
        return player != null && !mc.isPaused() && mc.screen == null && mc.getOverlay() == null
                && mc.mouseHandler.isMouseGrabbed() && !player.isCreative() && !player.isSpectator();
    }

    @SubscribeEvent
    public static void flush(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || pending == null) return;
        Click click = pending;
        pending = null;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // Vanilla has sent this tick's movement. Do not buffer ground attacks into later jumps.
        if (ready(mc, player) && player == click.player() && !player.onGround()
                && player.getInventory().selected == click.slot() && click.matches(player.getMainHandItem())) {
            ModNetwork.CHANNEL.sendToServer(new FlyingSwallowAttackPacket(click.slot(), click.useTap()));
        }
    }

    private static String bladeId(ItemStack stack) {
        if (stack.getItem() instanceof IModularItem modular) {
            String id = modular.getIdentifier(stack);
            if (id != null && !id.isBlank()) return id;
        }
        return null;
    }

    private record Click(LocalPlayer player, ItemStack blade, int slot, boolean useTap, String bladeId) {
        boolean matches(ItemStack held) {
            if (!FlyingSwallowFlight.hasTechnique(held)) return false;
            if (held == blade) return true;
            // Native use updates the held stack over the network. The Tetra identity
            // survives a slot sync, unlike the old client-side ItemStack reference.
            return bladeId != null && bladeId.equals(FlyingSwallowInput.bladeId(held));
        }
    }
    private record UsePress(InputConstants.Key key, Click click, long start) {}
}
