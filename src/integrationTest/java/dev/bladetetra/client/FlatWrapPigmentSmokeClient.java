package dev.bladetetra.client;

import com.mojang.logging.LogUtils;
import dev.bladetetra.visual.MaterialAppearance;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.DyeColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static dev.bladetetra.client.MaterialTextureStyleEngine.*;

/** In any existing development client profile add -Dblade_tetra.flatWrapPigmentSmoke=true.
 * The probe uses real DyeColor and the bundled component painter without opening a world or altering an item. */
@Mod.EventBusSubscriber(modid = "blade_tetra", value = Dist.CLIENT)
public final class FlatWrapPigmentSmokeClient {
    private static final MaterialStyle FITTING = new MaterialStyle(new Palette(0x082514, 0x4cbd65, 0xabe8bd),
            SurfacePattern.CRYSTAL, 0);
    private static boolean checked;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (checked || event.phase != TickEvent.Phase.END || !Boolean.getBoolean("blade_tetra.flatWrapPigmentSmoke")
                || Minecraft.getInstance().getOverlay() != null) return;
        checked = true;
        verify();
    }

    public static void verify() {
        var blueWool = new MaterialStyle(new Palette(0x091d42, 0x1865bb, 0x65bdff), SurfacePattern.BONE, 11);
        var greenWool = new MaterialStyle(new Palette(0x123413, 0x43a851, 0x9df491), SurfacePattern.BONE, 31);
        for (var profile : List.of(MaterialAppearance.TsukaProfile.STABLE, MaterialAppearance.TsukaProfile.SWIFT)) {
            int legacyBleed = 0, retainedDyePixels = 0;
            for (int y = 118; y < 162; y++) for (int x = 2; x < 94; x++) {
                float u = (x + .5f) / 2f, v = (y + .5f) / 2f;
                int blue = MaterialTextureComponentPainter.applyTsukaProfile(blueWool, FITTING, .5f, u, v, x, y,
                        profile, DyeColor.RED, OrdinaryMaterialFinish.NONE, OrdinarySurfaceArtV2.NONE, OrdinaryAccessoryArtV2.Wrap.WOOL);
                int green = MaterialTextureComponentPainter.applyTsukaProfile(greenWool, FITTING, .5f, u, v, x, y,
                        profile, DyeColor.RED, OrdinaryMaterialFinish.NONE, OrdinarySurfaceArtV2.NONE, OrdinaryAccessoryArtV2.Wrap.WOOL);
                if (blue != green) throw new AssertionError("Red pigment bled " + profile + " at " + x + "," + y);
                if (((blue >>> 16) & 255) > 2 * (blue & 255)) retainedDyePixels++;
                int prevBlue = MaterialTextureComponentPainter.applyTsukaProfile(blueWool, FITTING, .5f, u, v, x, y,
                        profile, DyeColor.RED);
                int prevGreen = MaterialTextureComponentPainter.applyTsukaProfile(greenWool, FITTING, .5f, u, v, x, y,
                        profile, DyeColor.RED);
                if (prevBlue != prevGreen) legacyBleed++;
            }
            if (legacyBleed <= 80 || retainedDyePixels <= 800) throw new AssertionError(
                    profile + ": legacy differing = " + legacyBleed + ", actual dyed = " + retainedDyePixels);
            LogUtils.getLogger().info("FLAT_WRAP_PIGMENT_PASS {}: V2 blue/green mismatch=0; legacy differing={}; red={}",
                    profile, legacyBleed, retainedDyePixels);
        }
    }

    private FlatWrapPigmentSmokeClient() {}
}
