package dev.bladetetra.client;

import dev.bladetetra.forging.FoxLegacyParts;
import dev.bladetetra.visual.MaterialAppearance.FullerProfile;
import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** Preserve the native foundations under translucent, independently authored soul and fox artwork. */
final class LegacyMaterialSurface {
    private LegacyMaterialSurface() {}

    static boolean useOrdinary(AwakenedWeaponArt.Theme theme, FoxLegacyParts fox) {
        return theme == AwakenedWeaponArt.Theme.NONE && !fox.present();
    }

    static int fuller(int base, Palette blade, Palette insert, FullerProfile profile, float x, float y) {
        if (x < 7 || x > 57) return base;
        return switch (profile) {
            case NONE -> base;
            case WIDE_BO_HI -> wideBoHi(base, blade, insert, x, y);
            case TWIN_RIDGE -> twinRidge(base, blade, insert, x, y);
        };
    }

    private static int wideBoHi(
            int baseColor,
            Palette bladePalette,
            Palette fullerPalette,
            float atlasX,
            float atlasY) {
        float halfHeight = roundedHalfHeight(atlasX, 7.0F, 57.0F, 3.0F);
        float distance = Math.abs(atlasY - 10.5F);
        if (distance > halfHeight || halfHeight <= 0.0F) {
            return baseColor;
        }

        float position = distance / halfHeight;
        if (position > 0.80F) {
            int rim = Palette.lerp(baseColor, bladePalette.highlight(), 0.30F);
            return Palette.lerp(rim, fullerPalette.mid(), 0.12F);
        }

        float depth = 0.64F + position * 0.13F;
        return Palette.scale(baseColor, depth);
    }

    private static int twinRidge(
            int baseColor,
            Palette bladePalette,
            Palette fullerPalette,
            float atlasX,
            float atlasY) {
        float halfHeight = roundedHalfHeight(atlasX, 7.0F, 57.0F, 0.95F);
        float first = Math.abs(atlasY - 8.6F);
        float second = Math.abs(atlasY - 12.1F);
        float nearest = Math.min(first, second);
        if (halfHeight > 0.0F && nearest <= halfHeight) {
            float position = nearest / halfHeight;
            if (position > 0.72F) {
                return Palette.lerp(
                        baseColor, bladePalette.highlight(), 0.25F);
            }
            return Palette.scale(baseColor, 0.67F + position * 0.11F);
        }

        if (atlasX >= 8.0F
                && atlasX <= 56.0F
                && Math.abs(atlasY - 10.35F) < 0.34F) {
            int raised = Palette.lerp(
                    baseColor, bladePalette.highlight(), 0.36F);
            return Palette.lerp(raised, fullerPalette.mid(), 0.18F);
        }
        return baseColor;
    }

    private static float roundedHalfHeight(
            float x,
            float start,
            float end,
            float maximum) {
        float endDistance = Math.min(x - start, end - x);
        return Math.max(0.0F, Math.min(maximum, endDistance));
    }
}
