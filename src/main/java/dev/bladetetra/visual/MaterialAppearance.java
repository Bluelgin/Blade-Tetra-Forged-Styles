package dev.bladetetra.visual;

import dev.bladetetra.BladeTetra;
import dev.bladetetra.forging.ForgingImprovements;
import dev.bladetetra.forging.FoxLegacyParts;
import dev.bladetetra.item.ModularSlashBladeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * A deterministic view of the materials installed in a modular SlashBlade.
 *
 * <p>The values are derived directly from Tetra's existing module variant
 * strings. Nothing in this record is persisted as additional item NBT.</p>
 */
public record MaterialAppearance(
        MaterialIds materialIds,
        FittingProfiles fittingProfiles,
        BladeFormProfile bladeFormProfile,
        ForgingProfile forgingProfile,
        FullerProfile fullerProfile,
        EdgeFinishProfile edgeFinishProfile,
        TsukaProfile tsukaProfile,
        String tsukaWrapColor,
        TsubaProfile tsubaProfile,
        SayaProfile sayaProfile,
        SayaBannerSkin sayaSkin,
        SayaPresetSkin sayaPreset,
        FoxLegacyParts foxLegacy,
        BladeAttachmentAppearance attachments) {

    /** Original catalog/gameplay API. Do not give a namespaced string to a short-key switch. */
    public String blade()   { return MaterialIds.leaf(materialIds.blade()); }
    public String tsuka()   { return MaterialIds.leaf(materialIds.tsuka()); }
    public String tsuba()   { return MaterialIds.leaf(materialIds.tsuba()); }
    public String saya()    { return MaterialIds.leaf(materialIds.saya()); }
    public String habaki()  { return MaterialIds.leaf(materialIds.habaki()); }
    public String kashira() { return MaterialIds.leaf(materialIds.kashira()); }
    public String fuller()  { return MaterialIds.leaf(materialIds.fuller()); }

    /** Gameplay's short blade key, without resolving the other slots, skins or attachments. */
    public static String bladeMaterialKey(CompoundTag tag) {
        return MaterialIds.leaf(bladeMaterialId(tag));
    }

    private static String bladeMaterialId(CompoundTag tag) {
        return materialInSlot(tag, ModularSlashBladeItem.BLADE_SLOT, "iron");
    }

    public record MaterialIds(String blade, String tsuka, String tsuba, String saya,
                              String habaki, String kashira, String fuller) {
        private static String leaf(String id) {
            int start = Math.max(id.lastIndexOf('/'), id.lastIndexOf(':')) + 1;
            return start == 0 ? id : id.substring(start);
        }

        static MaterialIds fromTag(CompoundTag tag) {
            String blade = bladeMaterialId(tag);
            String tsuka = materialInSlot(tag, ModularSlashBladeItem.TSUKA_SLOT, "stick");
            String tsuba = tsubaMaterialId(tag);
            String saya = sayaMaterialId(tag);
            return new MaterialIds(blade, tsuka, tsuba, saya,
                    materialInSlot(tag, ModularSlashBladeItem.HABAKI_SLOT, tsuba),
                    materialInSlot(tag, ModularSlashBladeItem.KASHIRA_SLOT, tsuka),
                    materialInSlot(tag, ModularSlashBladeItem.FULLER_SLOT, blade));
        }
    }

    /** Preserves the former record constructor, including the fitting profiles. */
    public MaterialAppearance(String blade, String tsuka, String tsuba, String saya,
            String habaki, String kashira, String fuller, FittingProfiles fittingProfiles, BladeFormProfile bladeFormProfile,
            ForgingProfile forgingProfile, FullerProfile fullerProfile, EdgeFinishProfile edgeFinishProfile,
            TsukaProfile tsukaProfile, String tsukaWrapColor, TsubaProfile tsubaProfile,
            SayaProfile sayaProfile, SayaBannerSkin sayaSkin, SayaPresetSkin sayaPreset,
            FoxLegacyParts foxLegacy, BladeAttachmentAppearance attachments) {
        this(new MaterialIds(blade, tsuka, tsuba, saya, habaki, kashira, fuller),
                fittingProfiles, bladeFormProfile, forgingProfile, fullerProfile, edgeFinishProfile,
                tsukaProfile, tsukaWrapColor, tsubaProfile, sayaProfile, sayaSkin, sayaPreset, foxLegacy, attachments);
    }

    /** Preserves the previous public constructor for ordinary saved previews and external callers. */
    public MaterialAppearance(String blade, String tsuka, String tsuba, String saya,
            String habaki, String kashira, String fuller, BladeFormProfile bladeFormProfile,
            ForgingProfile forgingProfile, FullerProfile fullerProfile, EdgeFinishProfile edgeFinishProfile,
            TsukaProfile tsukaProfile, String tsukaWrapColor, TsubaProfile tsubaProfile,
            SayaProfile sayaProfile, SayaBannerSkin sayaSkin, SayaPresetSkin sayaPreset,
            FoxLegacyParts foxLegacy, BladeAttachmentAppearance attachments) {
        this(blade, tsuka, tsuba, saya, habaki, kashira, fuller, FittingProfiles.DEFAULT, bladeFormProfile,
                forgingProfile, fullerProfile, edgeFinishProfile, tsukaProfile, tsukaWrapColor,
                tsubaProfile, sayaProfile, sayaSkin, sayaPreset, foxLegacy, attachments);
    }

    public record RevelationSurfaceIds(String blade, String saya, String tsuba, String wrap) {
        public static RevelationSurfaceIds fromStack(ItemStack stack) {
            return fromTag(stack.getTag(), TsukaWrapColor.resolve(stack));
        }

        static RevelationSurfaceIds fromTag(CompoundTag tag, String wrap) {
            return new RevelationSurfaceIds(
                    MaterialIds.leaf(bladeMaterialId(tag)),
                    MaterialIds.leaf(sayaMaterialId(tag)),
                    MaterialIds.leaf(tsubaMaterialId(tag)),
                    wrap);
        }
    }

    private static String tsubaMaterialId(CompoundTag tag) {
        return materialInSlot(tag, ModularSlashBladeItem.TSUBA_SLOT, "iron");
    }

    private static String sayaMaterialId(CompoundTag tag) {
        return materialInSlot(tag, ModularSlashBladeItem.SAYA_SLOT, "oak");
    }

    public static MaterialAppearance fromStack(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        MaterialIds ids = MaterialIds.fromTag(tag);
        FittingProfiles fittingProfiles = FittingProfiles.fromModules(
                tag == null ? "" : tag.getString(ModularSlashBladeItem.HABAKI_SLOT),
                tag == null ? "" : tag.getString(ModularSlashBladeItem.KASHIRA_SLOT));
        BladeFormProfile bladeFormProfile = bladeFormProfile(stack);
        ForgingProfile forgingProfile = forgingProfile(stack);
        FullerProfile fullerProfile = fullerProfile(stack);
        EdgeFinishProfile edgeFinishProfile = edgeFinishProfile(stack);
        TsukaProfile tsukaProfile = tsukaProfile(stack);
        String tsukaWrapColor = TsukaWrapColor.resolve(stack);
        TsubaProfile tsubaProfile = tsubaProfile(stack);
        SayaProfile sayaProfile = sayaProfile(stack);
        SayaBannerSkin sayaSkin = SayaBannerSkin.fromStack(stack);
        SayaPresetSkin sayaPreset = SayaPresetSkin.fromStack(stack);
        return new MaterialAppearance(
                ids, fittingProfiles,
                bladeFormProfile,
                forgingProfile,
                fullerProfile,
                edgeFinishProfile,
                tsukaProfile,
                tsukaWrapColor,
                tsubaProfile,
                sayaProfile,
                sayaSkin,
                sayaPreset,
                FoxLegacyParts.fromStack(stack),
                BladeAttachmentAppearance.fromStack(stack));
    }

    public String signature() {
        return String.join(
                "|",
                "atlas256-blade-art-v13-clean-planes",
                materialIds.blade(), materialIds.tsuka(), materialIds.tsuba(), materialIds.saya(),
                materialIds.habaki(), materialIds.kashira(), materialIds.fuller(),
                fittingProfiles.key(),
                bladeFormProfile.serializedName,
                forgingProfile.serializedName,
                fullerProfile.serializedName,
                edgeFinishProfile.serializedName,
                tsukaProfile.serializedName,
                tsukaWrapColor,
                tsubaProfile.serializedName,
                sayaProfile.serializedName,
                sayaSkin.signature(),
                sayaPreset.serializedName(),
                foxLegacy.signature(),
                attachments.signature(),
                Long.toString(dev.bladetetra.compat.attachments.SwordAttachmentSchematics.revision()));
    }

    /** Returns true when all six physical construction slots use one material. */
    public boolean physicalComponentsMatch(String material) {
        return material != null
                && material.equals(blade())
                && material.equals(tsuka())
                && material.equals(tsuba())
                && material.equals(saya())
                && material.equals(habaki())
                && material.equals(kashira());
    }

    public ResourceLocation textureLocation() {
        return textureLocation(0L);
    }

    public ResourceLocation textureLocation(long materialRevision) {
        long hash = 0xcbf29ce484222325L;
        String revisedSignature = signature()
                + "|tetra-material-revision="
                + materialRevision;
        for (byte value : revisedSignature.getBytes(StandardCharsets.UTF_8)) {
            hash ^= value & 0xffL;
            hash *= 0x100000001b3L;
        }
        return ResourceLocation.fromNamespaceAndPath(
                BladeTetra.MOD_ID,
                "generated/material_" + Long.toUnsignedString(hash, 16));
    }

    private static String materialInSlot(CompoundTag tag, String slot, String fallback) {
        if (tag == null || !tag.contains(slot, Tag.TAG_STRING)) {
            return fallback;
        }
        String module = tag.getString(slot);
        String variant = tag.getString(module + "_material");
        // Tetra combines VariantData.key + MaterialData.key, e.g. katana_blade/acme:metal/steel.
        // Strip the module prefix, never the namespace or directories of the material itself.
        String moduleLeaf = MaterialVisualKey.normalize(module);
        String suffix = variant.startsWith(module + "/") ? variant.substring(module.length() + 1)
                : variant.startsWith(moduleLeaf + "/") ? variant.substring(moduleLeaf.length() + 1) : variant;
        int colon = suffix.lastIndexOf(':');
        if (colon >= 0) {
            // Custom variant prefixes need not equal the installed module name.
            String id = suffix.substring(suffix.lastIndexOf('/', colon) + 1).trim().toLowerCase(Locale.ROOT);
            if (id.indexOf(':') > 0 && !id.endsWith(":") && !id.endsWith("/")
                    && ResourceLocation.tryParse(id) != null) {
                return id;
            }
        }
        String leaf = MaterialVisualKey.normalize(suffix);
        return leaf.isBlank() ? fallback : leaf;
    }

    private static FullerProfile fullerProfile(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains(
                        ModularSlashBladeItem.FULLER_SLOT,
                        Tag.TAG_STRING)) {
            return FullerProfile.NONE;
        }

        return switch (tag.getString(ModularSlashBladeItem.FULLER_SLOT)) {
            case ModularSlashBladeItem.LIGHTWEIGHT_FULLER_MODULE ->
                    FullerProfile.WIDE_BO_HI;
            case ModularSlashBladeItem.FULLER_MODULE ->
                    FullerProfile.TWIN_RIDGE;
            default -> FullerProfile.NONE;
        };
    }

    private static BladeFormProfile bladeFormProfile(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains(
                        ModularSlashBladeItem.BLADE_SLOT,
                        Tag.TAG_STRING)) {
            return BladeFormProfile.ORTHODOX;
        }

        return switch (tag.getString(ModularSlashBladeItem.BLADE_SLOT)) {
            case ModularSlashBladeItem.BLADE_MODULE -> BladeFormProfile.IAIDO;
            case ModularSlashBladeItem.WAKIZASHI_MODULE ->
                    BladeFormProfile.WAKIZASHI;
            case ModularSlashBladeItem.NODACHI_MODULE ->
                    BladeFormProfile.NODACHI;
            default -> BladeFormProfile.ORTHODOX;
        };
    }

    private static ForgingProfile forgingProfile(ItemStack stack) {
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.SHIHOZUME)) {
            return ForgingProfile.SHIHOZUME;
        }
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.SANMAI)) {
            return ForgingProfile.SANMAI;
        }
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.KOBUSE)) {
            return ForgingProfile.KOBUSE;
        }
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.NORMALIZED_CONSTRUCTION)) {
            return ForgingProfile.NORMALIZED;
        }
        return ForgingProfile.PLAIN;
    }

    private static TsubaProfile tsubaProfile(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains(
                        ModularSlashBladeItem.TSUBA_SLOT,
                        Tag.TAG_STRING)) {
            return TsubaProfile.NONE;
        }

        return switch (tag.getString(ModularSlashBladeItem.TSUBA_SLOT)) {
            case ModularSlashBladeItem.TSUBALESS_MODULE ->
                    TsubaProfile.NONE;
            case ModularSlashBladeItem.LIGHT_TSUBA_MODULE ->
                    TsubaProfile.MOKKO;
            case ModularSlashBladeItem.GUARD_TSUBA_MODULE ->
                    TsubaProfile.KAKU;
            default -> TsubaProfile.MARU;
        };
    }

    private static SayaProfile sayaProfile(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains(
                        ModularSlashBladeItem.SAYA_SLOT,
                        Tag.TAG_STRING)) {
            return SayaProfile.SATIN;
        }

        return switch (tag.getString(ModularSlashBladeItem.SAYA_SLOT)) {
            case ModularSlashBladeItem.QUICKDRAW_SAYA_MODULE ->
                    SayaProfile.QUICKDRAW;
            case ModularSlashBladeItem.SPIRIT_SAYA_MODULE ->
                    SayaProfile.SPIRIT;
            default -> SayaProfile.SATIN;
        };
    }

    private static EdgeFinishProfile edgeFinishProfile(ItemStack stack) {
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.HAMAGURI)) {
            return EdgeFinishProfile.HAMAGURI;
        }
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.HIRA)) {
            return EdgeFinishProfile.HIRA;
        }
        if (ForgingImprovements.has(
                stack,
                ModularSlashBladeItem.BLADE_SLOT,
                ForgingImprovements.USUBA)) {
            return EdgeFinishProfile.USUBA;
        }
        return EdgeFinishProfile.PLAIN;
    }

    private static TsukaProfile tsukaProfile(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains(
                        ModularSlashBladeItem.TSUKA_SLOT,
                        Tag.TAG_STRING)) {
            return TsukaProfile.STANDARD;
        }

        return switch (tag.getString(ModularSlashBladeItem.TSUKA_SLOT)) {
            case ModularSlashBladeItem.SWIFT_TSUKA_MODULE ->
                    TsukaProfile.SWIFT;
            case ModularSlashBladeItem.STABLE_TSUKA_MODULE ->
                    TsukaProfile.STABLE;
            default -> TsukaProfile.STANDARD;
        };
    }

    public enum FullerProfile {
        NONE("none"),
        WIDE_BO_HI("wide_bo_hi"),
        TWIN_RIDGE("twin_ridge");

        private final String serializedName;

        FullerProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum BladeFormProfile {
        ORTHODOX("orthodox"),
        IAIDO("iaido"),
        WAKIZASHI("wakizashi"),
        NODACHI("nodachi");

        private final String serializedName;

        BladeFormProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum ForgingProfile {
        PLAIN("plain"),
        KOBUSE("kobuse"),
        SANMAI("sanmai"),
        SHIHOZUME("shihozume"),
        NORMALIZED("normalized");

        private final String serializedName;

        ForgingProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum EdgeFinishProfile {
        PLAIN("plain"),
        HAMAGURI("hamaguri"),
        HIRA("hira"),
        USUBA("usuba");

        private final String serializedName;

        EdgeFinishProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum TsubaProfile {
        NONE("none"),
        MARU("maru"),
        MOKKO("mokko"),
        KAKU("kaku");

        private final String serializedName;

        TsubaProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum SayaProfile {
        SATIN("satin"),
        QUICKDRAW("quickdraw"),
        SPIRIT("spirit");

        private final String serializedName;

        SayaProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

    public enum TsukaProfile {
        STANDARD("standard"),
        SWIFT("swift"),
        STABLE("stable");

        private final String serializedName;

        TsukaProfile(String serializedName) {
            this.serializedName = serializedName;
        }
    }

}
