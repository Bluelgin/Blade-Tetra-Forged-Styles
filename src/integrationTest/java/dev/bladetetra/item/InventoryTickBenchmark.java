package dev.bladetetra.item;

import com.mojang.logging.LogUtils;
import dev.bladetetra.config.GameplayConfig;
import dev.bladetetra.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/**
 * Run with gradlew runServer -PinventoryTickBenchmark after EULA setup in
 * build/inventory-tick-benchmark. Times only idle item updates, not the whole server tick.
 */
@Mod.EventBusSubscriber(modid = "blade_tetra")
public final class InventoryTickBenchmark {
    private static final int WARMUP = 400;
    private static final int SAMPLES = 600;

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (!Boolean.getBoolean("blade_tetra.inventoryTickBenchmark")) return;
        try {
            var player = FakePlayerFactory.getMinecraft(event.getServer().overworld());
            measure(player, 36);
            measure(player, 1);
        } finally {
            event.getServer().halt(false);
        }
    }

    private static void measure(ServerPlayer player, int count) {
        var item = ModItems.MODULAR_SLASHBLADE.get();
        ItemStack[] stacks = new ItemStack[count];
        for (int i = 0; i < count; i++) stacks[i] = item.createDefaultStack();
        for (int i = 0; i < WARMUP; i++) update(stacks, player);
        var bean = ManagementFactory.getThreadMXBean();
        var allocations = bean instanceof com.sun.management.ThreadMXBean hotspot
                && hotspot.isThreadAllocatedMemorySupported()
                && hotspot.isThreadAllocatedMemoryEnabled() ? hotspot : null;
        long[] nanos = new long[SAMPLES];
        long before = allocations == null ? 0 : allocations.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            update(stacks, player);
            nanos[i] = System.nanoTime() - start;
        }
        long bytes = allocations == null ? -1 : (allocations.getCurrentThreadAllocatedBytes() - before) / SAMPLES;
        Arrays.sort(nanos);
        String report = String.format(Locale.ROOT,
                "{\"inventorySize\":%d,\"samples\":%d,\"easterEggs\":%b,\"p50Us\":%.3f,\"p95Us\":%.3f,\"allocatedBytesPerPass\":%d}",
                count, SAMPLES, GameplayConfig.ENABLE_EASTER_EGG_UNLOCKS.get(),
                nanos[SAMPLES / 2] / 1000D, nanos[SAMPLES * 95 / 100 - 1] / 1000D, bytes);
        LogUtils.getLogger().info("BLADE_INVENTORY_TICK_BENCHMARK: {}", report);
    }

    private static void update(ItemStack[] stacks, ServerPlayer player) {
        for (int i = 0; i < stacks.length; i++) {
            stacks[i].inventoryTick(player.level(), player, i, false);
        }
    }

    private InventoryTickBenchmark() {}
}
