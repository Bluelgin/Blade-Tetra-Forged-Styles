package dev.bladetetra.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.config.ClientVisualConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.io.IOException;
import java.util.List;

/** A brief, local world grade. The HUD is composed by Minecraft after this pass. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT)
public final class QuietDrawAtmosphere {
    private static final ResourceLocation EFFECT = new ResourceLocation(BladeTetra.MOD_ID, "shaders/post/quiet_draw.json");
    private static PostChain chain;
    private static List<PostPass> passes;
    private static RenderTarget target;
    private static int width, height;
    private static boolean unavailable;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || unavailable
                || !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get()
                || !ClientVisualConfig.ENABLE_QUIET_DRAW_GRADING.get()
                || ClientVisualConfig.BLADE_COMBAT_VFX_QUALITY.get() == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.getCameraEntity() != mc.player) return;
        double age = QuietDrawVfx.localOpeningAge(mc, event.getPartialTick());
        float amount = (float)(.64 * QuietDrawVfx.ramp(16.1, 19.4, age)
                * (1.0 - QuietDrawVfx.ramp(19.4, 29.0, age)));
        amount *= Math.min(1F, ClientVisualConfig.BLADE_COMBAT_VFX_INTENSITY.get().floatValue());
        if (amount < .001F) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width < 1 || main.height < 1) return;
        try {
            if (chain == null || main != target) {
                close();
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, EFFECT);
                passes = ObfuscationReflectionHelper.getPrivateValue(PostChain.class, chain, "f_110009_");
                target = main;
            }
            if (width != main.width || height != main.height) {
                chain.resize(main.width, main.height);
                width = main.width;
                height = main.height;
            }
            if (passes == null || passes.isEmpty()) throw new IllegalStateException("Missing Hush post pass");
            var uniform = passes.get(0).getEffect().getUniform("ColorLoss");
            if (uniform == null) throw new IllegalStateException("Missing Hush color uniform");
            uniform.set(amount);
            chain.process(event.getPartialTick());
        } catch (IOException | RuntimeException exception) {
            close();
            unavailable = true;
            LogUtils.getLogger().warn("Hush world grading unavailable; sound and geometry remain active", exception);
        } finally {
            main.bindWrite(true);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && Minecraft.getInstance().level == null) close();
    }

    private static void close() {
        if (chain != null) chain.close();
        chain = null;
        passes = null;
        target = null;
        width = height = -1;
    }

    @Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Resources {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> {
                close();
                unavailable = false;
            });
        }
    }

    private QuietDrawAtmosphere() {}
}
