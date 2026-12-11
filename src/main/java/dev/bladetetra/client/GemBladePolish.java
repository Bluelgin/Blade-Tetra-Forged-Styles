package dev.bladetetra.client;

import dev.bladetetra.client.MaterialTextureStyleEngine.MaterialStyle;
import dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** A polished cut face in native blade UVs. This is pigment, not an emissive pass. */
final class GemBladePolish {
    private GemBladePolish() {}

    private record Cut(float startY, float riseY, float radius, float peak) {}
    private static final Cut DIAMOND = new Cut(10.2f, 3.3f, 5.9f, .52f);
    private static final Cut EMERALD = new Cut(12.1f, 2.5f, 5.4f, .43f);
    private static final Cut AMETHYST = new Cut(9.8f, 4.0f, 6.2f, .44f);
    private static final Cut PRISTINE = new Cut(9.8f, 4.0f, 5.6f, .51f);
    private static final Cut OBSIDIAN = new Cut(11.0f, 3.4f, 6.4f, .48f);

    static int shade(int current, MaterialStyle style, float tone, float bladeX, float bladeY, String materialKey) {
        // Leave the artist's actual cutting edge bit-for-bit intact at every atlas resolution.
        if (bladeY >= 26.3f) return current;
        Cut cut = switch (materialKey) {
            case "obsidian" -> OBSIDIAN;
            case "emerald" -> EMERALD;
            case "amethyst" -> AMETHYST;
            case "pristine_amethyst" -> PRISTINE;
            default -> DIAMOND;
        };
        float u = clamp((bladeX - 1f) / 62f);
        float bow = 4f * u * (1f - u);
        float axis = cut.startY + u * cut.riseY + bow * 1.2f;
        float distance = (bladeY - axis) / cut.radius;
        // A single soft, lengthwise reflection; the derivative also vanishes at its shoulders.
        float lobe = Math.max(0f, 1f - distance * distance);
        float shoulder = smooth((bladeY - 1f) / 21f);
        float body = cut == OBSIDIAN ? .09f + .20f * shoulder : .21f + .20f * shoulder;
        float value = body + .035f * clamp(tone) + cut.peak * (.68f + .32f * bow) * lobe * lobe;
        int polished = style.palette().sample(clamp(value));
        // A trace of the underlying plane remains, but not a second set of lines.
        float faceWeight = .96f * (1f - smooth((bladeY - 22f) / 4.3f));
        return Palette.lerp(current, polished, faceWeight);
    }

    private static float smooth(float x) {
        float t = clamp(x);
        return t * t * (3f - 2f * t);
    }

    private static float clamp(float x) {
        return Math.max(0f, Math.min(1f, x));
    }
}
