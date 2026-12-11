package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.forging.FoxLegacyParts;
import dev.bladetetra.visual.MaterialAppearance;
import dev.bladetetra.visual.TsukaWrapColor;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import java.util.List;
import static dev.bladetetra.client.MaterialTextureManager.*;
import static dev.bladetetra.client.MaterialTextureStyleEngine.*;
import static dev.bladetetra.client.MaterialTextureComponentPainter.*;
import static dev.bladetetra.client.OrdinarySurfaceArtV2.Part;

/** Component composition only; atlas/cache ownership stays in MaterialTextureManager. */
final class MaterialTextureCompositor {
    private MaterialTextureCompositor() {}

    static void recolor(
            NativeImage image,
            MaterialAppearance appearance,
            ResourceManager resourceManager,
            TextureLayout textureLayout, AwakenedWeaponArt.Theme theme, boolean polished) {
        recolor(image, appearance, resourceManager, textureLayout, theme, polished, polished, false);
    }

    static void recolor(NativeImage image, MaterialAppearance appearance, ResourceManager resourceManager,
            TextureLayout textureLayout, AwakenedWeaponArt.Theme theme, boolean polished, boolean surfaceV2,
            boolean authoredMaterialOnly) {
        boolean completePotato = appearance.physicalComponentsMatch("potato");
        FoxLegacyParts fox = appearance.foxLegacy();
        boolean ordinary = LegacyMaterialSurface.useOrdinary(theme, fox);
        boolean newArt = ordinary && !completePotato && polished && surfaceV2;
        var authored = newArt ? OrdinarySurfaceArtV2.get(resourceManager) : OrdinarySurfaceArtV2.EMPTY;
        var ids = appearance.materialIds();
        var polish = PolishedBladeSurface.finish(authoredMaterialOnly && newArt,
                appearance.blade(), ids.blade());
        boolean cleanGemBlade = OrdinaryMaterialFinish.usesCleanGemBlade(ordinary && surfaceV2,
                appearance.blade(), ids.blade());
        var bladeArt = authored.forMaterial(appearance.blade(), ids.blade());
        var sayaArt = authored.forMaterial(appearance.saya(), ids.saya());
        var gripArt = authored.forMaterial(appearance.tsuka(), ids.tsuka());
        var guardArt = authored.forMaterial(appearance.tsuba(), ids.tsuba());
        var collarArt = authored.forMaterial(appearance.habaki(), ids.habaki());
        var capArt = authored.forMaterial(appearance.kashira(), ids.kashira());
        var fullerArt = authored.forMaterial(appearance.fuller(), ids.fuller());
        int potatoYellow = 0xD9AD4F;
        MaterialStyle blade = materialStyle(appearance.blade(), ids.blade(), potatoYellow, newArt);
        MaterialStyle tsuka = materialStyle(
                appearance.tsuka(), ids.tsuka(), completePotato ? potatoYellow : 0x956033, newArt);
        MaterialStyle tsuba = materialStyle(
                appearance.tsuba(), ids.tsuba(), completePotato ? potatoYellow : 0xB17A31, newArt);
        MaterialStyle saya = materialStyle(appearance.saya(), ids.saya(), 0x9D6635, newArt);
        MaterialStyle habaki = materialStyle(
                appearance.habaki(), ids.habaki(), completePotato ? potatoYellow : 0x704222, newArt);
        MaterialStyle kashira = materialStyle(
                appearance.kashira(), ids.kashira(), completePotato ? potatoYellow : 0x744525, newArt);
        MaterialStyle fuller = newArt ? materialStyle(appearance.fuller(), ids.fuller(), potatoYellow, true)
                : styleFor(appearance.fuller());
        blade = foxStyle(blade, fox.blade(), true);
        saya = foxStyle(saya, fox.saya(), false);
        tsuba = foxStyle(tsuba, fox.tsuba(), false);
        tsuka = foxStyle(tsuka, fox.tsuka(), false);
        var finishes = ordinary ? OrdinaryFinishSheet.get(resourceManager) : OrdinaryFinishSheet.EMPTY;
        var wrapArt = newArt ? OrdinaryAccessoryArtV2.wrap(appearance.attachments().wrapMaterial())
                : OrdinaryAccessoryArtV2.Wrap.NONE;
        var socketArt = newArt ? OrdinaryAccessoryArtV2.socketCut(appearance.attachments().socketMaterial())
                : OrdinaryAccessoryArtV2.Gem.NONE;
        boolean wrapsPhysically = newArt && wrapArt != OrdinaryAccessoryArtV2.Wrap.NONE
                && RaisedCordAtlas.physicalCord(true, appearance.tsukaProfile(), finishes);
        if (!wrapsPhysically) tsuka = AttachmentFinishPainter.wrapStyle(appearance.attachments(), tsuka);
        MaterialStyle socket = AttachmentFinishPainter.socketStyle(appearance.attachments());
        if (!appearance.attachments().socket().isBlank()) kashira = styleFor("iron");
        if (authoredMaterialOnly) {
            blade = blade.withoutLegacyTexture();
            saya = saya.withoutLegacyTexture();
            tsuka = tsuka.withoutLegacyTexture();
            tsuba = tsuba.withoutLegacyTexture();
            habaki = habaki.withoutLegacyTexture();
            kashira = kashira.withoutLegacyTexture();
        }
        int coatingColor = AttachmentFinishPainter.coatingColor(appearance.attachments());
        DyeColor tsukaWrapColor = TsukaWrapColor.dye(
                appearance.tsukaWrapColor());
        List<BannerLayer> bannerLayers = loadBannerLayers(
                resourceManager,
                appearance.sayaSkin());
        NativeImage presetSaya = OrdinarySayaArtwork.load(resourceManager, appearance.sayaPreset(), ordinary && polished);
        boolean paintedSaya = ordinary && (presetSaya != null || appearance.sayaSkin().present());

        // On an authored physical cord dye colors the thread, not the underlying grip.
        // v1 flats, stable's structural rings and incomplete pack overrides still need their painted wrap.
        DyeColor flatWrapDye = RaisedCordAtlas.physicalCord(polished && ordinary && !completePotato,
                appearance.tsukaProfile(), finishes) ? null : tsukaWrapColor;
        var ingotPigment = polish == PolishedBladeSurface.Finish.INGOT
                ? bladeArt.polishPigment(blade.palette()) : blade.palette();
        var bladeFinish = OrdinaryMaterialFinish.forPart(finishes, appearance.blade(), blade, fox.blade() == FoxLegacyParts.Color.NONE);
        var sayaFinish = OrdinaryMaterialFinish.forPart(finishes, appearance.saya(), saya, fox.saya() == FoxLegacyParts.Color.NONE);
        var guardFinish = OrdinaryMaterialFinish.forPart(finishes, appearance.tsuba(), tsuba, fox.tsuba() == FoxLegacyParts.Color.NONE);
        var braidFinish = OrdinaryMaterialFinish.forPart(finishes, appearance.tsuka(), tsuka, fox.tsuka() == FoxLegacyParts.Color.NONE);

        try {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    float atlasX = logicalCoordinate(x, image.getWidth());
                    float atlasY = logicalCoordinate(y, image.getHeight());
                    int source = image.getPixelRGBA(x, y);
                    int alpha = alpha(source);
                    if (alpha == 0) {
                        continue;
                    }

                    int red = red(source);
                    int green = green(source);
                    int blue = blue(source);
                    int luminance = (red * 30 + green * 59 + blue * 11) / 100;
                    MaterialStyle style = null;
                    float tone = 0.5F;

                    BladeCoordinateMap.Coordinates bladeCoordinates =
                            bladeCoordinates(
                                    textureLayout,
                                    x,
                                    y,
                                    image.getWidth(),
                                    image.getHeight(),
                                    atlasX,
                                    atlasY);
                    if (bladeCoordinates.valid()) {
                        float bladeX = bladeCoordinates.bladeX();
                        float bladeY = bladeCoordinates.bladeY();
                        tone = normalize(luminance, 60, 235);
                        tone = cleanBladeTone(
                                luminance, bladeX, bladeY);
                        int bladeColor = cleanGemBlade ? blade.palette().sample(tone)
                                : blade.sampleBlade(tone, bladeX, bladeY);
                        int structuredColor = applyMasterBladePlanes(
                                bladeColor,
                                blade.palette(),
                                bladeX,
                                bladeY);
                        if (!cleanGemBlade && polish == PolishedBladeSurface.Finish.UNCHANGED) {
                            if (!authoredMaterialOnly) structuredColor = bladeFinish.blade(structuredColor, bladeX, bladeY);
                            // The cutting edge and thin highlight remain the blade-profile artist's work.
                            if (bladeY < 26.3f) structuredColor = bladeArt.shade(structuredColor, Part.BLADE,
                                    (bladeX - 1f) / 62f, (bladeY - 1f) / 30f);
                        }
                        structuredColor = switch (polish) {
                            case INGOT -> PolishedBladeSurface.ingot(structuredColor, ingotPigment, bladeX, bladeY);
                            case GEM -> GemBladePolish.shade(structuredColor, blade, tone, bladeX, bladeY, appearance.blade());
                            case UNCHANGED -> structuredColor;
                        };
                        structuredColor = applyBladeFormComposition(
                                structuredColor,
                                blade.palette(),
                                appearance.bladeFormProfile(),
                                bladeX,
                                bladeY);
                        structuredColor = applyForgingProfile(
                                structuredColor,
                                blade.palette(),
                                appearance.forgingProfile(),
                                bladeX,
                                bladeY);
                        int finishedColor = ordinary ? applyFuller(
                                structuredColor,
                                blade,
                                fuller,
                                appearance.fullerProfile(),
                                bladeX,
                                bladeY) : LegacyMaterialSurface.fuller(structuredColor, blade.palette(),
                                    fuller.palette(), appearance.fullerProfile(), bladeX, bladeY);
                        if (finishedColor != structuredColor) {
                            finishedColor = fullerArt.shade(finishedColor, Part.FULLER,
                                    (bladeX - 7f) / 50f, (bladeY - 7f) / 8f);
                        }
                        finishedColor = applyEdgeFinish(
                                finishedColor,
                                blade.palette(),
                                appearance.edgeFinishProfile(),
                                bladeX,
                                bladeY);
                        finishedColor = AttachmentFinishPainter.coating(
                                finishedColor, coatingColor, bladeX, bladeY);
                        finishedColor = applyFoxAccent(
                                finishedColor, fox.blade(), bladeX, bladeY, 0);
                        image.setPixelRGBA(x, y, abgr(alpha, finishedColor));
                        continue;
                    } else if (inside(atlasX, atlasY, 1, 35, 63, 55)) {
                        boolean fittingBand = SmallFittingFinish.sayaBand(red, green);
                        if (completePotato && !fittingBand) {
                            image.setPixelRGBA(x, y, abgr(0, 0));
                            continue;
                        }
                        style = fittingBand ? habaki : saya;
                        tone = fittingBand
                                ? normalize(luminance, 85, 190)
                                : normalize(luminance, 20, 75);
                        int sayaColor = fittingBand
                                ? habaki.sample(tone, x, y)
                                : sampleSayaMaterial(
                                        saya,
                                        tone,
                                        atlasX,
                                        atlasY,
                                        appearance.sayaProfile());
                        if (fittingBand) {
                            sayaColor = collarArt.shade(sayaColor, Part.FITTING, (atlasX - 1f) / 62f,
                                    (atlasY - 35f) / 20f);
                            sayaColor = ordinary ? SmallFittingFinish.band(sayaColor, habaki.palette().shadow(),
                                    habaki.palette().highlight(), appearance.fittingProfiles().habaki(), atlasX, atlasY)
                                    : ComponentDetailPainter.fitting(sayaColor, habaki.palette(),
                                            clamp01((atlasX-1)/62), clamp01((atlasY-35)/20));
                        }
                        if (!fittingBand) {
                            if (!authoredMaterialOnly) sayaColor = sayaFinish.saya(sayaColor, atlasX, atlasY);
                            if (!paintedSaya) sayaColor = sayaArt.shade(sayaColor, Part.SAYA,
                                    (atlasX - 1f) / 62f, (atlasY - 35f) / 20f);
                        }
                        if (!fittingBand && presetSaya != null) {
                            sayaColor = applyPresetSaya(
                                    sayaColor,
                                    tone,
                                    atlasX,
                                    atlasY,
                                    presetSaya);
                        } else if (!fittingBand
                                && appearance.sayaSkin().present()) {
                            sayaColor = applySayaSkin(
                                    sayaColor,
                                    tone,
                                    atlasX,
                                    atlasY,
                                    appearance.sayaSkin(),
                                    bannerLayers);
                        }
                        if (!fittingBand) {
                            int painted = sayaColor;
                            sayaColor = applySayaLacquer(
                                    sayaColor,
                                    saya.palette(),
                                    appearance.sayaProfile(),
                                    atlasX,
                                    atlasY);
                            if (paintedSaya) {
                                // Shape the lacquer without repainting a player's banner or the authored illustration.
                                sayaColor = ComponentDetailPainter.saya(sayaColor, saya.palette(),
                                        atlasX, atlasY, appearance.sayaProfile());
                                sayaColor = SmallFittingFinish.protectInk(painted, sayaColor);
                            }
                            sayaColor = applyFoxAccent(
                                    sayaColor, fox.saya(), atlasX, atlasY, 1);
                            if (!paintedSaya) {
                                sayaColor = ComponentDetailPainter.saya(sayaColor, saya.palette(),
                                        atlasX, atlasY, appearance.sayaProfile());
                            }
                        }
                        image.setPixelRGBA(
                                x,
                                y,
                                abgr(alpha, sayaColor));
                        continue;
                    } else if (inside(atlasX, atlasY, 1, 59, 47, 81)) {
                        tone = normalize(luminance, 15, 190);
                        int tsukaColor = completePotato
                                ? tsuka.sample(tone, x, y)
                                : applyTsukaProfile(
                                        tsuka,
                                        kashira,
                                        tone,
                                        atlasX,
                                        atlasY,
                                        x,
                                        y,
                                        appearance.tsukaProfile(),
                                        flatWrapDye, braidFinish, gripArt,
                                        wrapsPhysically ? OrdinaryAccessoryArtV2.Wrap.NONE : wrapArt);
                        if (ordinary && !completePotato) {
                            float endDistance = Math.min(atlasX - 1f, 47f - atlasX);
                            if (endDistance < 2.15f && appearance.attachments().socket().isBlank()) {
                                tsukaColor = capArt.shade(tsukaColor, Part.FITTING,
                                        endDistance / 2.15f, (atlasY - 59f) / 22f);
                            }
                            tsukaColor = SmallFittingFinish.kashira(tsukaColor, kashira.palette().shadow(),
                                    kashira.palette().highlight(), appearance.fittingProfiles().kashira(), atlasX, atlasY);
                        }
                        tsukaColor = applyFoxAccent(
                                tsukaColor, fox.tsuka(), atlasX, atlasY, 2);
                        if (wrapArt == OrdinaryAccessoryArtV2.Wrap.NONE) {
                            tsukaColor = ComponentDetailPainter.wrap(tsukaColor, tsuka,
                                    appearance.attachments().wrap(), atlasX, atlasY);
                        }
                        tsukaColor = AttachmentFinishPainter.socket(
                                tsukaColor, appearance.attachments(), socket, atlasX, atlasY);
                        tsukaColor = OrdinaryAccessoryArtV2.socket(tsukaColor, socketArt, socket, atlasX, atlasY);
                        image.setPixelRGBA(
                                x,
                                y,
                                abgr(alpha, tsukaColor));
                        continue;
                    } else if (inside(atlasX, atlasY, 52, 58, 76, 82)) {
                        if (completePotato) {
                            image.setPixelRGBA(x, y, abgr(0, 0));
                            continue;
                        }
                        tone = .56F; // New face finish, not the old block-shaped template shading.
                        int rawMetal = guardArt.shade(tsuba.sample(tone, x, y), Part.GUARD,
                                (atlasX - 52f) / 24f, (atlasY - 58f) / 24f);
                        var profile = appearance.tsubaProfile();
                        boolean engraved = polished && ordinary
                                && (profile == MaterialAppearance.TsubaProfile.MOKKO
                                    || profile == MaterialAppearance.TsubaProfile.KAKU)
                                && guardFinish.hasGuardStudy(atlasX, atlasY);
                        // Only MARU carries a turned ring. Wing and armoured faces replace that track, not overlay it.
                        TsubaPixel tsubaPixel = engraved ? new TsubaPixel(OrdinaryGuardInlay.color(
                                guardFinish.guardPlate(rawMetal), tsuba.palette(), atlasX, atlasY, profile), alpha)
                                : applyTsubaProfile(guardFinish.guard(rawMetal,atlasX,atlasY),alpha,
                                        atlasX,atlasY,profile,tsuba.palette());
                        int foxTsubaColor = applyFoxAccent(
                                tsubaPixel.color(), fox.tsuba(), atlasX, atlasY, 3);
                        image.setPixelRGBA(
                                x,
                                y,
                                abgr(tsubaPixel.alpha(), foxTsubaColor));
                        continue;
                    } else if (inside(atlasX, atlasY, 80, 58, 96, 82)) {
                        style = habaki;
                        tone = normalize(luminance, 80, 190);
                    }

                    if (style != null) {
                        int color = style.sample(tone, x, y);
                        if (inside(atlasX, atlasY, 80, 58, 96, 82)) {
                            float u = clamp01((atlasX-80)/16), v = clamp01((atlasY-58)/24);
                            color = collarArt.shade(color, Part.FITTING, u, v);
                            color = ordinary ? SmallFittingFinish.collar(color, style.palette().shadow(),
                                    style.palette().highlight(), appearance.fittingProfiles().habaki(), u, v)
                                    : ComponentDetailPainter.fitting(color, style.palette(), u, v);
                        }
                        image.setPixelRGBA(
                                x,
                                y,
                                abgr(alpha, color));
                    }
                }
            }
        } finally {
            bannerLayers.forEach(BannerLayer::close);
            if (presetSaya != null) {
                presetSaya.close();
            }
        }
    }

    static MaterialStyle materialStyle(String key, String identity, int potatoColor, boolean advanced) {
        if (advanced && identity != null && identity.indexOf(':') >= 0
                && !identity.startsWith("tetra:") && !identity.startsWith("blade_tetra:")) {
            MaterialStyle exact = MaterialStyleCatalog.tetraMaterialStyle(identity);
            if (exact != null) return exact;
        }
        return componentStyle(key, potatoColor);
    }

}

