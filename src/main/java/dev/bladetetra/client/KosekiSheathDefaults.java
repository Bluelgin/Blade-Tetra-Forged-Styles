package dev.bladetetra.client;

import com.google.gson.JsonObject;
import dev.bladetetra.forging.LegacyCalibrationProfile;
import dev.bladetetra.forging.LegacyImprintKind;
import dev.bladetetra.forging.LegacyModelAdapter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Client-only correction for the unmodified 1.9.63/1.9.65 Koseki art, not the whole Dios family. */
final class KosekiSheathDefaults {
    private static final ResourceLocation MODEL = new ResourceLocation("slashblade", "model/named/dios/dios.obj");
    private static final ResourceLocation TEXTURE = new ResourceLocation("slashblade", "model/named/dios/koseki.png");
    private static final ResourceLocation NAME = new ResourceLocation("slashblade", "koseki");
    private static final String OBJ_SHA256 = "879099250e5d6f58bb79344ca40b4c91f62c018faca69063a4a9d1b6b294869e";
    private static final String PNG_SHA256 = "76bbf85f3c6f170328f749feea3beb04ac76c674f25616a63d5690595e8a559d";

    static boolean stockDios(ResourceLocation location, byte[] obj) {
        return MODEL.equals(location) && matches(obj, OBJ_SHA256);
    }

    static LegacyModelRules apply(LegacyImprintKind kind, LegacyModelRules rules, IoSupplier<InputStream> texture) {
        if (!"slashblade/koseki".equals(kind.id()) || !NAME.equals(kind.name())
                || !MODEL.equals(kind.model()) || !TEXTURE.equals(kind.texture())
                || !LegacyCalibrationProfile.DEFAULT.equals(kind.defaultProfile())
                || rules.legacy() != LegacyModelAdapter.STANDARD || rules.json().size() != 0) return rules;
        // A resource pack can replace the artwork without changing its path.
        try (var stream = texture.get()) {
            if (!matches(stream.readNBytes(64 * 1024), PNG_SHA256)) return rules;
        } catch (IOException | RuntimeException unavailable) {
            return rules;
        }
        // The narrow tip otherwise exceeds the local fit limit. Keep all
        // downstream section limits and the post-warp containment test intact.
        var defaults = new JsonObject();
        var adjustment = new JsonObject();
        adjustment.addProperty("width", 1.12F);
        defaults.add("saya_transform", adjustment);
        return new LegacyModelRules(defaults, rules.legacy());
    }

    private static boolean matches(byte[] bytes, String sha256) {
        try {
            return sha256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (NoSuchAlgorithmException unavailable) {
            return false;
        }
    }

    private KosekiSheathDefaults() {}
}
