package dev.bladetetra.compat;

import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;

@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NativeSuiteRuntime {
    private NativeSuiteRuntime() {}

    @SubscribeEvent
    public static void verifyLoadedSlashBlade(FMLLoadCompleteEvent event) {
        String expected = System.getProperty("blade_tetra.expectedSlashbladeVersion");
        if (expected == null) {
            return;
        }
        String actual = ModList.get().getModContainerById("slashblade").orElseThrow()
                .getModInfo().getVersion().toString();
        if (!actual.equals(expected)) {
            throw new IllegalStateException("Native suite expected SlashBlade " + expected + ", loaded " + actual);
        }
        LogUtils.getLogger().info("BLADE_TETRA_NATIVE_SLASHBLADE: {}", actual);
    }
}
