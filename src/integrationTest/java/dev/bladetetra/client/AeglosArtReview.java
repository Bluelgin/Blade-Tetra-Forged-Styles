package dev.bladetetra.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.compat.revelation.RevelationBladeState;
import dev.bladetetra.compat.revelation.RevelationWorkbenchSmoke;
import dev.bladetetra.item.ModularSlashBladeItem;
import dev.bladetetra.registry.ModItems;
import dev.bladetetra.visual.MaterialAppearance;
import dev.bladetetra.visual.TsukaWrapColor;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import mods.flammpfeil.slashblade.init.DefaultResources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import se.mickelus.tetra.items.modular.IModularItem;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Opt-in comparison produced by the live Forge renderer and native Tetra workbench. Never packaged. */
@Mod.EventBusSubscriber(modid = BladeTetra.MOD_ID, value = Dist.CLIENT)
public final class AeglosArtReview {
    private static final boolean ENABLED = Boolean.getBoolean("blade_tetra.aeglosArtReview");
    private static final boolean EXPECT_PROVIDER = Boolean.getBoolean("blade_tetra.aeglosReviewProvider");
    private static final boolean COMPARE_STAGES = Boolean.getBoolean("blade_tetra.longinusCompare");
    private static final String WORLD = "aeglos-material-review";
    private static final Map<ItemStack, Map<String, String>> OBSERVED = new IdentityHashMap<>();
    private static CompletableFuture<List<Sample>> crafted;
    private static CompletableFuture<Void> reload;
    private static List<Sample> samples;
    private static boolean started, finished, reloadGalleryOpened;
    private static int ticks;

    record Sample(String label, String info, ItemStack stack, boolean active) {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END || finished) return;
        if (++ticks > 4200) throw new IllegalStateException("Aeglos art review timed out");
        var mc = Minecraft.getInstance();
        if (reload != null) {
            if (reloadGalleryOpened || !reload.isDone() || mc.getOverlay() != null) return;
            reload.join();
            reloadGalleryOpened = true;
            OBSERVED.values().forEach(Map::clear);
            mc.setScreen(new Gallery(true));
            return;
        }
        if (!started && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            started = true;
            if (Files.exists(mc.gameDirectory.toPath().resolve("saves").resolve(WORLD).resolve("level.dat"))) {
                mc.createWorldOpenFlows().loadLevel(mc.screen, WORLD);
            } else {
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                        new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                                new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(158L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                                .value().createWorldDimensions());
            }
        }
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        if (crafted == null) {
            crafted = server.submit(() -> {
                var stages = RevelationWorkbenchSmoke.verify(new ServerStartedEvent(server), EXPECT_PROVIDER);
                if (EXPECT_PROVIDER && COMPARE_STAGES) return List.of(
                        new Sample("LONGINUS", "First refinement", stages.longinus(), true),
                        new Sample("AEGLOS", "Completed refinement", stages.aeglos(), true));
                var source = ModItems.MODULAR_SLASHBLADE.get().createDefaultStack();
                return EXPECT_PROVIDER ? List.of(
                        sample(server, source, "Baseline", "Iron / Birch", "iron", "birch", null, "iron", true),
                        sample(server, source, "Blade only", "Netherite / Birch", "netherite", "birch", null, "iron", true),
                        sample(server, source, "Sheath only", "Iron / Crimson", "iron", "crimson", null, "iron", true),
                        sample(server, source, "Mixed materials", "Diamond / Warped", "diamond", "warped",
                                DyeColor.PURPLE, "gold", true)) :
                        List.of(sample(server, source, "Provider absent", "Stored Aeglos / ordinary appearance",
                                "iron", "birch", null, "iron", false));
            });
        }
        if (!crafted.isDone()) return;
        samples = crafted.join();
        for (var s : samples) OBSERVED.put(s.stack(), new HashMap<>());
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
        mc.setScreen(new Gallery(false));
    }

    private static Sample sample(MinecraftServer server, ItemStack source, String label, String info,
                                 String blade, String saya, DyeColor dye, String tsuba, boolean active) {
        var stack = source.copy();
        part(stack, ModularSlashBladeItem.BLADE_SLOT, ModularSlashBladeItem.BLADE_MODULE, blade);
        part(stack, ModularSlashBladeItem.SAYA_SLOT, ModularSlashBladeItem.SAYA_MODULE, saya);
        part(stack, ModularSlashBladeItem.TSUBA_SLOT, ModularSlashBladeItem.TSUBA_MODULE, tsuba);
        if (dye != null) TsukaWrapColor.apply(stack, dye);
        if (active) stack = RevelationWorkbenchSmoke.craftArtSample(server, stack);
        else stack.getOrCreateTag().putInt(ModularSlashBladeItem.BLADE_SLOT + ":" + RevelationBladeState.AEGLOS, 0);
        IModularItem.updateIdentifier(stack);
        ModItems.MODULAR_SLASHBLADE.get().syncDerivedBladeState(stack);
        var appearance = MaterialAppearance.fromStack(stack);
        if (!"aeglos".equals(RevelationBladeState.installedStage(stack))
                || !blade.equals(appearance.blade()) || !saya.equals(appearance.saya()) || !tsuba.equals(appearance.tsuba()))
            throw new IllegalStateException("Aeglos forging lost its recorded stage or chosen material: " + label);
        return new Sample(label, info, stack, active);
    }

    private static void part(ItemStack stack, String slot, String module, String material) {
        String shortName = module.substring(module.indexOf('/') + 1);
        IModularItem.putModuleInSlot(stack, slot, module, module + "_material", shortName + "/" + material);
        IModularItem.updateIdentifier(stack);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void observed(RenderOverrideEvent event) {
        if (!ENABLED || finished) return;
        var map = OBSERVED.get(event.getStack());
        String target = event.getOriginalTarget();
        if (map == null || !("blade".equals(target) || "sheath".equals(target) || target.startsWith("item_"))) return;
        String path = event.getTexture().getPath();
        var form = path.startsWith("generated/longinus_") ? AeglosBladeRenderer.Form.LONGINUS
                : path.startsWith("generated/aeglos_") ? AeglosBladeRenderer.Form.AEGLOS : null;
        if (form != null && event.getModel() != BladeModelManager.getInstance().getModel(form.model))
            throw new IllegalStateException("Revelation texture was applied to the wrong mesh: " + path);
        map.put(target, path);
    }

    private static final class Gallery extends Screen {
        private final boolean reloaded;
        private int frames;
        Gallery(boolean reloaded) {
            super(Component.literal("Aeglos material review")); this.reloaded = reloaded;
        }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(0, 0, width, height, 0xFF10151D);
            g.drawCenteredString(font, COMPARE_STAGES ? "LONGINUS  /  AEGLOS" : "AEGLOS  /  MATERIAL COMPARISON",
                    width / 2, 14, 0xF0E4FF);
            g.drawCenteredString(font, "Forge client  |  live SlashBlade render passes", width / 2, 29, 0xA6B6CD);
            int cell = (width - 24) / samples.size(), top = 49, bottom = height - 22;
            Lighting.setupFor3DItems();
            for (int i = 0; i < samples.size(); i++) {
                var sample = samples.get(i);
                int x = 12 + i * cell, left = x + cell / 4, right = x + 3 * cell / 4, y = (top + bottom) / 2 + 8;
                g.fill(x + 2, top, x + cell - 2, bottom, 0xFF24303E);
                g.drawCenteredString(font, sample.label, x + cell / 2, top + 9, 0xF0E4FF);
                g.drawCenteredString(font, sample.info, x + cell / 2, top + 22, 0xBFCDD8);
                float scale = Math.min((bottom - top - 91) / 360F, cell / 112F);
                pose(g, sample.stack, left, y, scale, false); pose(g, sample.stack, right, y, scale, true);
                g.drawCenteredString(font, "Drawn", left, bottom - 24, 0xCDD6E5);
                g.drawCenteredString(font, "Sheathed", right, bottom - 24, 0xCDD6E5);
                g.renderItem(sample.stack, x + cell / 2 - 8, bottom - 18);
            }
            g.flush();
            if (++frames != 12) return;
            Set<String> used = new HashSet<>();
            for (var sample : samples) {
                var map = OBSERVED.get(sample.stack);
                for (var target : List.of("blade","sheath","item_blade")) {
                    var tex = map.get(target);
                    String stage = RevelationBladeState.installedStage(sample.stack);
                    boolean nativeStageArt = tex != null && tex.startsWith("generated/" + stage + "_");
                    if (tex == null || nativeStageArt != sample.active)
                        throw new IllegalStateException("Invalid/missing draw for " + sample.label + ": " + map);
                }
                used.add(map.get("blade"));
                LogUtils.getLogger().info("AEGLOS_ART_SAMPLE: {} {}", sample.label, map);
            }
            if (EXPECT_PROVIDER && used.size() != samples.size())
                throw new IllegalStateException("Revelation art cache did not distinguish all samples");
            if (!reloaded && EXPECT_PROVIDER && !COMPARE_STAGES) verifyPixels(minecraft);
            try (var image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
                image.writeToFile(minecraft.gameDirectory.toPath().resolve(reloaded
                        ? (COMPARE_STAGES ? "longinus-aeglos-reloaded.png" : "aeglos-material-reloaded.png")
                        : (COMPARE_STAGES ? "longinus-aeglos-comparison.png" : "aeglos-material-comparison.png")));
            } catch (IOException e) { throw new IllegalStateException("Aeglos screenshot failed",e); }
            if (!reloaded && EXPECT_PROVIDER) {
                minecraft.setScreen(null); reload = minecraft.reloadResourcePacks(); return;
            }
            finished = true;
            LogUtils.getLogger().info("AEGLOS_ART_REVIEW_PASS: provider={} atlases={} reloaded={}", EXPECT_PROVIDER, used.size(), reloaded);
            minecraft.stop();
        }
        private void pose(GuiGraphics g, ItemStack stack, int x, int y, float scale, boolean sheathed) {
            var path = stack.getCapability(ModularSlashBladeItem.BLADESTATE).resolve()
                    .flatMap(state -> state.getModel()).orElse(DefaultResources.resourceDefaultModel);
            var model = BladeModelManager.getInstance().getModel(path);
            g.flush(); var ps = g.pose(); ps.pushPose();
            ps.translate(x, y, 150); ps.scale(scale, -scale, scale);
            ps.mulPose(Axis.ZP.rotationDegrees(90)); ps.mulPose(Axis.XP.rotationDegrees(sheathed ? 19 : -12));
            ps.translate(120, 0, 0);
            if (sheathed) pass(g, stack, model, "sheath");
            pass(g, stack, model, "blade"); g.flush(); ps.popPose();
        }
        private void pass(GuiGraphics g, ItemStack stack, WavefrontObject model, String group) {
            BladeRenderState.resetCol();
            BladeRenderState.renderOverrided(stack, model, group, DefaultResources.resourceDefaultTexture,
                    g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT, BladeRenderState::getSlashBladeBlend, false);
        }
    }

    private static void verifyPixels(Minecraft mc) {
        var rm = mc.getResourceManager();
        String folder = "model/revelation/aeglos/";
        try (var baseIn = rm.open(ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, folder + "aeglos.png"));
             var maskIn = rm.open(ResourceLocation.fromNamespaceAndPath(BladeTetra.MOD_ID, folder + "aeglos_mask.png"));
             var base = NativeImage.read(baseIn); var mask = NativeImage.read(maskIn);
             var first = AeglosMaterialAtlas.bake(samples.get(0).stack, rm);
             var blade = AeglosMaterialAtlas.bake(samples.get(1).stack, rm);
             var sheath = AeglosMaterialAtlas.bake(samples.get(2).stack, rm);
             var mixed = AeglosMaterialAtlas.bake(samples.get(3).stack, rm)) {
            int b = 0, s = 0, wrap = 0, guard = 0, fixed = 0;
            for (int y = 0; y < mask.getHeight(); y++) for (int x = 0; x < mask.getWidth(); x++) {
                int v=mask.getPixelRGBA(x,y), rgb=v & 0xFFFFFF;
                int p=first.getPixelRGBA(x,y), q=blade.getPixelRGBA(x,y), r=sheath.getPixelRGBA(x,y), t=mixed.getPixelRGBA(x,y);
                if (rgb==0 || (v>>>24)==0) {
                    if (p!=base.getPixelRGBA(x,y) || q!=p || r!=p || t!=p)
                        throw new IllegalStateException("Fixed Aeglos pixel changed at "+x+","+y);
                    fixed++;
                }
                if (q!=p) {
                    if (rgb!=0x0000FF) throw new IllegalStateException("Blade color leaked outside its mask");
                    b++;
                }
                if (r!=p) {
                    if (rgb!=0x00FF00) throw new IllegalStateException("Sheath color leaked outside its mask");
                    s++;
                }
                if (t!=p && rgb==0xFF0000) wrap++;
                if (t!=p && rgb==0x00FFFF) guard++;
            }
            if (fixed<10000 || b<100 || s<100 || wrap<100 || guard<100) throw new IllegalStateException("Insufficient isolated Aeglos material changes");
            var dir=mc.gameDirectory.toPath();
            first.writeToFile(dir.resolve("atlas-0-iron-birch.png")); blade.writeToFile(dir.resolve("atlas-1-netherite-birch.png"));
            sheath.writeToFile(dir.resolve("atlas-2-iron-crimson.png")); mixed.writeToFile(dir.resolve("atlas-3-diamond-warped.png"));
            LogUtils.getLogger().info("AEGLOS_PIXEL_ISOLATION_PASS: blade={} saya={} wrap={} tsuba={} fixed={}",b,s,wrap,guard,fixed);
        } catch (IOException e) { throw new IllegalStateException("Cannot verify Aeglos material atlas",e); }
    }

    private AeglosArtReview() {}
}
