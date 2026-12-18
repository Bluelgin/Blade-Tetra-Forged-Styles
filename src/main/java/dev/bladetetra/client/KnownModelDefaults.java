package dev.bladetetra.client;

import com.google.gson.JsonArray;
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

/** Client-only sockets for exact provider assets. A path alone is not an identity. */
enum KnownModelDefaults {
    // Resharped .63 / .65: front of the handle shell, just ahead of the sheath mouth.
    // The broad stone edge needs its own width correction; keep the existing sheath
    // calibration for other donors. Both still undergo the normal containment test.
    KOSEKI("slashblade", "koseki", "model/named/dios/dios.obj", "model/named/dios/koseki.png",
            "879099250e5d6f58bb79344ca40b4c91f62c018faca69063a4a9d1b6b294869e",
            "76bbf85f3c6f170328f749feea3beb04ac76c674f25616a63d5690595e8a559d",
            -47.529F, -3.55F, 0F, .8F, 1.12F),
    // SJAP 1.2.16: the guard starts before the auto-detection window on this short model.
    TBOEN("slashblade_addon", "tboen", "model/tboen/model.obj", "model/tboen/texture.png",
            "4e2dd20c2107fb2fa9a0fd47e82e22aee7fd39972b36a4d5cde68ae7becb47c5",
            "4b7189514715c3fd49960ab4caaa3db634f7e4daa86ab2d7741f1490773e2a8d",
            -38.04F, 4.14F, -.364F, 1F, 1F),
    // The Last Smith 1.1.10: leave the entire oblique guard with the handle.
    SWEAPON("last_smith", "sweapon", "model/sweapon/model.obj", "model/sweapon/texture.png",
            "def493ae9a6b2cd50b7c62e5b5b2b514bd45b06a6e1ac38e53e9a474e6f01759",
            "f6d6624cf0510f00b5940a8ae7839b0c47789a901f7afc813cd2b5d04e203c29",
            -34.515F, 6.62F, -.177F, 1F, 1F);

    private final String id;
    private final ResourceLocation name, model, texture;
    private final String objHash, textureHash;
    private final float x, y, z, bladeWidth, sheathWidth;

    KnownModelDefaults(String namespace, String path, String model, String texture,
                       String objHash, String textureHash, float x, float y, float z, float bladeWidth, float sheathWidth) {
        this.id = namespace + "/" + path;
        this.name = new ResourceLocation(namespace, path);
        this.model = new ResourceLocation(namespace, model);
        this.texture = new ResourceLocation(namespace, texture);
        this.objHash = objHash;
        this.textureHash = textureHash;
        this.x = x;
        this.y = y;
        this.z = z;
        this.bladeWidth = bladeWidth;
        this.sheathWidth = sheathWidth;
    }

    static KnownModelDefaults identify(ResourceLocation location, byte[] obj) {
        for (var preset : values()) {
            if (preset.model.equals(location) && matches(obj, preset.objHash)) return preset;
        }
        return null;
    }

    LegacyModelRules apply(LegacyImprintKind kind, LegacyModelRules rules, IoSupplier<InputStream> image) {
        if (!id.equals(kind.id()) || !name.equals(kind.name())
                || !model.equals(kind.model()) || !texture.equals(kind.texture())
                || !LegacyCalibrationProfile.DEFAULT.equals(kind.defaultProfile())
                || rules.legacy() != LegacyModelAdapter.STANDARD || rules.json().size() != 0) return rules;
        try (var stream = image.get()) {
            if (!matches(stream.readNBytes(256 * 1024), textureHash)) return rules;
        } catch (IOException | RuntimeException unavailable) {
            return rules;
        }
        var defaults = new JsonObject();
        var anchor = new JsonArray();
        anchor.add(x);
        anchor.add(y);
        anchor.add(z);
        defaults.add("blade_anchor", anchor);
        addWidth(defaults, "blade_transform", bladeWidth);
        addWidth(defaults, "saya_transform", sheathWidth);
        return new LegacyModelRules(defaults, rules.legacy(), this);
    }

    private static void addWidth(JsonObject defaults, String name, float width) {
        if (width == 1F) return;
        var adjustment = new JsonObject();
        adjustment.addProperty("width", width);
        defaults.add(name, adjustment);
    }

    private static boolean matches(byte[] bytes, String sha256) {
        try {
            return sha256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (NoSuchAlgorithmException unavailable) {
            return false;
        }
    }
}
