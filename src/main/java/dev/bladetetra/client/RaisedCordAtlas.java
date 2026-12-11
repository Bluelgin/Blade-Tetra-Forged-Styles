package dev.bladetetra.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.bladetetra.visual.MaterialAppearance;
import dev.bladetetra.visual.TsukaWrapColor;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;

import static dev.bladetetra.client.MaterialTextureManager.*;
import static dev.bladetetra.client.MaterialTextureStyleEngine.*;

/** A reversible UV alias for the raised threads; the skin, diamonds and fittings retain their original texels. */
final class RaisedCordAtlas {
    static final String MARKER = "bt_ordinary_polish_v2";
    static final float V_OFFSET = 28.0F;
    private RaisedCordAtlas() {}

    static boolean supportsModel(WavefrontObject raw) {
        if (raw == null || raw.groupObjects == null) return false;
        for (var group : raw.groupObjects) {
            if (group != null && MARKER.equals(group.name) && group.faces != null && group.faces.isEmpty()) return true;
        }
        return false;
    }

    static boolean contains(float x, float y) {
        return x >= 1 && x < 47 && y >= 87 && y < 109;
    }

    /** Bundled or explicitly compatible templates contain the old undyed colour and alpha at these alias samples.
     * A v1 replacement from a resource pack has no occupied island and keeps its authored decoration. */
    static boolean supportsTemplate(NativeImage image) {
        for (int i=0;i<4;i++) {
            int x=Math.min(image.getWidth()-1,(8+9*i)*image.getWidth()/128);
            int y=Math.min(image.getHeight()-1,(65+i)*image.getHeight()/128);
            int copied=(int)(y+V_OFFSET*image.getHeight()/128.0F+.5F);
            if (copied >= image.getHeight()) return false;
            int old=image.getPixelRGBA(x,y);
            if (alpha(old)==0 || old!=image.getPixelRGBA(x,copied)) return false;
        }
        return true;
    }

    static void finish(NativeImage image, MaterialAppearance appearance, AwakenedWeaponArt.Theme theme,
                       ResourceManager resources, boolean authoredModel, boolean authoredTemplate) {
        finish(image, appearance, theme, resources, authoredModel, authoredTemplate, authoredModel);
    }

    static void finish(NativeImage image, MaterialAppearance appearance, AwakenedWeaponArt.Theme theme,
                       ResourceManager resources, boolean authoredModel, boolean authoredTemplate, boolean surfaceV2) {
        if (!authoredModel) {
            // Return the unused rectangle in our bundled v2 template to its v1 state.
            if (authoredTemplate) fill(image, Mode.CLEAR, null, -1, OrdinaryFinishSheet.EMPTY, OrdinaryAccessoryArtV2.Wrap.NONE);
            return;
        }
        boolean ordinary=authoredTemplate && LegacyMaterialSurface.useOrdinary(theme,appearance.foxLegacy())
                && !appearance.physicalComponentsMatch("potato");
        OrdinaryFinishSheet sheet=ordinary ? OrdinaryFinishSheet.get(resources) : OrdinaryFinishSheet.EMPTY;
        if (!physicalCord(ordinary, appearance.tsukaProfile(), sheet)) {
            copyLegacy(image);
            return;
        }
        var material = AttachmentFinishPainter.wrapStyle(appearance.attachments(),
                MaterialTextureCompositor.materialStyle(appearance.tsuka(), appearance.materialIds().tsuka(), 0x956033, surfaceV2));
        var textile = surfaceV2 ? OrdinaryAccessoryArtV2.wrap(appearance.attachments().wrapMaterial())
                : OrdinaryAccessoryArtV2.Wrap.NONE;
        DyeColor dye=TsukaWrapColor.dye(appearance.tsukaWrapColor());
        int pigment = dye != null ? MaterialTextureComponentPainter.shadeDye(dye, (.52F/.74F))
                : textile != OrdinaryAccessoryArtV2.Wrap.NONE ? material.palette().mid() : -1;
        fill(image, Mode.PAINT, material.palette(), pigment, sheet, textile);
    }

    static boolean physicalCord(boolean enabled, MaterialAppearance.TsukaProfile profile, OrdinaryFinishSheet sheet) {
        return enabled && profile != MaterialAppearance.TsukaProfile.STABLE && sheet.hasCompleteWeave();
    }

    /** Also used after the emissive mask, so a formerly dark rope never suddenly glows. */
    static void copyLegacy(NativeImage image) { fill(image,Mode.COPY,null,-1,OrdinaryFinishSheet.EMPTY,OrdinaryAccessoryArtV2.Wrap.NONE); }

    private enum Mode { CLEAR,COPY,PAINT }
    private static void fill(NativeImage image, Mode mode, Palette palette, int dyeRgb, OrdinaryFinishSheet sheet, OrdinaryAccessoryArtV2.Wrap textile) {
        int w=image.getWidth(),h=image.getHeight();
        // First pixel whose centre lies in [min,max). At 256 this is exactly [2,94) x [174,218).
        int x0=Math.max(0,(int)Math.ceil(w/128.0-.5)),x1=Math.min(w,(int)Math.ceil(w*47/128.0-.5));
        int y0=Math.max(0,(int)Math.ceil(h*87/128.0-.5)),y1=Math.min(h,(int)Math.ceil(h*109/128.0-.5));
        for (int y=y0;y<y1;y++) {
            float logicalY=logicalCoordinate(y,h)-V_OFFSET;
            int oldY=Math.max(0, Math.min(h-1,(int)(logicalY*h/128)));
            for (int x=x0;x<x1;x++) {
                int old=mode==Mode.CLEAR ? 0 : image.getPixelRGBA(x,oldY);
                if (mode==Mode.PAINT && alpha(old)!=0) {
                    float along=(logicalCoordinate(x,w)-1)/46, across=(logicalY-59)/22;
                    int fibre=sheet.tone(OrdinaryFinishSheet.Tile.WEAVE,(along*6.0F)%1.0F,across);
                    if (fibre >= 0) {
                        int dyed = pigment(palette.mid(), dyeRgb, across, fibre);
                        old = abgr(alpha(old), OrdinaryAccessoryArtV2.raisedCord(dyed, textile, along, across));
                    }
                }
                image.setPixelRGBA(x,y,old);
            }
        }
    }

    /** Explicit pigments never take the automatic light/dark branch, including black and white. */
    static int pigment(int materialMid,int dyeRgb,float across,int fibre) {
        float crown=1.0F-Math.min(1,Math.abs(across-.46F)*1.8F);
        if (dyeRgb >= 0) {
            float relief=.76F+crown*.15F+(fibre-4)*.024F;
            return Palette.scale(dyeRgb, Math.min(1.0F,relief));
        }
        int l=luma(materialMid);
        // Use one polarity per material, not per pixel: a dark cord cannot flicker pale at woodgrain knots.
        int main=l < 131 ? Math.min(190,Math.max(119,l+69)) : Math.max(74,l-57);
        int tone=Math.max(12,Math.min(224,Math.round(main-11+crown*12+(fibre-4)*4.2F)));
        return tone>=l ? Palette.lerp(materialMid,0xFFFFFF,(tone-l)/(float)Math.max(1,255-l))
                : Palette.scale(materialMid,tone/(float)Math.max(1,l));
    }

    static int luma(int rgb) { return (54*(rgb>>16&255)+183*(rgb>>8&255)+19*(rgb&255)+128)>>8; }
}
