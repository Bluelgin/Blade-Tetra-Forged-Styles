package dev.bladetetra.client;

import dev.bladetetra.visual.FittingProfiles.Habaki;
import dev.bladetetra.visual.FittingProfiles.Kashira;

/** Ordinary modular furniture only. All coordinates are logical 128-atlas units, never screen pixels. */
final class SmallFittingFinish {
    private SmallFittingFinish() {}

    /** Only the bright, authored furniture mask in the saya island is metal, not the banner's own colors. */
    static boolean sayaBand(int templateRed, int templateGreen) { return templateRed > 90 && templateGreen > 70; }

    // Keep the user's cloth dye and the seven illustrations legible under the clear lacquer. Max shift 16/channel.
    static int protectInk(int ink, int finish) { return mix(ink, finish, .0625F); }

    static int collar(int base, int dark, int bright, Habaki shape, float u, float v) {
        // Narrow foot and shaded crown keep the metal seated, not a bright plate floating over the blade.
        float w = Math.min(v, 1-v);
        if (w < .10F) return mix(base,dark,.50F);
        if (w < .16F) return mix(base,bright, v < .5F ? .48F : .17F);
        if (u < .10F || u > .94F) return mix(base,dark,.37F);
        if (u < .16F) return mix(base,bright,.38F);
        return switch (shape) {
            case BASIC -> mix(base, v < .41F ? bright : dark, v < .41F ? .19F : .10F);
            case PRECISION -> {
                // Single oblique file facet, and its crisp return highlight; no busy scratch texture.
                float seam = v - (.24F + u*.44F);
                if (seam < -.07F) yield mix(base,bright,.20F);
                if (seam < 0F) yield mix(base,bright,.62F);
                if (seam < .095F) yield mix(base,dark,.54F);
                yield mix(base,dark,.17F);
            }
            case REINFORCED -> {
                // Stepped outer strap with one deep seating joint. Large pixels survive third-person view.
                if (u < .34F || u > .73F) yield mix(base, v < .53F ? bright : dark,.28F);
                if (u < .45F || u > .64F) yield mix(base,dark,.61F);
                if (u < .52F) yield mix(base,bright,.55F);
                yield mix(base,dark,.18F);
            }
        };
    }

    /** The two short strips have local UVs; using the full saya length would erase most profile details. */
    static int band(int base, int dark, int bright, Habaki shape, float x, float y) {
        // Current master is tagged at x=[4,6) and [58,60); a replacement atlas may move the authored mask.
        float u = (x >= 4F && x < 6F) ? (x-4F)/2F
                : (x >= 58F && x < 60F) ? (60F-x)/2F : unit((x-1F)/62F);
        return collar(base,dark,bright,shape,unit(u),unit((y-35F)/20F));
    }

    static int kashira(int base, int dark, int bright, Kashira shape, float x, float y) {
        float depth=Math.min(x-1F,47F-x);
        if (depth<0F || depth>=2.15F || y<59F || y>81F) return base;
        // The forward collar stays plain. Only the butt cap changes silhouette-in-light.
        float u=depth/2.15F, v=(y-59F)/22F;
        if (x<24F) return mix(base,u>.72F ? dark : bright,u>.72F ? .25F : .07F);
        if (v<.1F || v>.9F) return mix(base,dark,.48F);
        return switch (shape) {
            case SIMPLE -> mix(base, u<.42F ? bright : dark, u<.42F ? .22F : .15F);
            case LIGHT -> {
                float diagonal=u + Math.abs(v-.50F)*.95F;
                if (diagonal < .64F) yield mix(base,bright,.55F);
                yield mix(base,dark,diagonal < .90F ? .48F : .13F);
            }
            case HEAVY -> {
                if (u<.32F) yield mix(base,dark,.59F);
                if (u<.59F) yield mix(base,bright,.54F);
                yield mix(base,dark,.30F);
            }
            case SOCKET -> mix(base,Math.abs(v-.5F)<.27F ? dark : bright,.33F);
        };
    }

    /** One continuous dark channel and one thin return lip; remains a single shape when downsampled. */
    static int wide(int base,int steelLight,int fillerMid,float x,float y) {
        float h=cap(x,3.1F); if(h<=0F)return base;
        float q=(y-10.5F)/h; if(q < -1F || q > 1F)return base;
        if(q < -.66F)return scale(base,.52F);
        if(q < .54F)return mix(scale(base,.58F),fillerMid,.18F);
        if(q < .76F)return mix(scale(base,.78F),fillerMid,.17F);
        return mix(mix(base,steelLight,.66F),fillerMid,.10F);
    }

    /** Twin flutes, separated by an uncut steel land rather than a second thick light stripe. */
    static int twin(int base,int steelLight,int fillerMid,float x,float y) {
        float h=cap(x,1.08F); if(h<=0F)return base;
        float d1=y-8.45F, d2=y-12.65F; float q=(Math.abs(d1)<Math.abs(d2)?d1:d2)/h;
        if(q>=-1F && q<=1F) {
            if(q<-.35F)return scale(base,.62F);
            if(q<.40F)return mix(scale(base,.77F),fillerMid,.30F);
            return mix(mix(base,steelLight,.46F),fillerMid,.12F);
        }
        // Leave a readable island of bare steel between the narrow grooves, not one pooled dark strip.
        if(x>9F && x<55F && y>9.6F && y<11.4F)return mix(base,steelLight,.26F);
        return base;
    }

    private static float cap(float x,float max) { return Math.max(0F,Math.min(max,Math.min(x-7F,57F-x))); }
    private static float unit(float k){return Math.max(0F,Math.min(1F,k));}
    private static int scale(int rgb,float intensity){return mix(0,rgb,intensity);}
    private static int mix(int a,int b,float t){
        int r=Math.round((a>>16&255)*(1-t)+(b>>16&255)*t);
        int g=Math.round((a>>8&255)*(1-t)+(b>>8&255)*t);
        int z=Math.round((a&255)*(1-t)+(b&255)*t);
        return r<<16|g<<8|z;
    }
}
