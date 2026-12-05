package dev.bladetetra.export;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CustomBackplateImageTest {
    @Test
    void cropsAnOpaqueWideImageAroundItsCenterAndClearsTheCorners() {
        var source = new BufferedImage(12, 4, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 12; x++) {
                source.setRGB(x, y, x >= 4 && x < 8 ? 0xffc04080 : 0xff004020);
            }
        }

        var portrait = CustomBackplateImage.cropPortrait(source);

        assertEquals(0xffc04080, portrait.getRGB(8, 128));
        assertEquals(0xffc04080, portrait.getRGB(247, 128));
        assertEquals(0xffc04080, portrait.getRGB(128, 8));
        assertEquals(0, portrait.getRGB(14, 14));
        assertEquals(0, portrait.getRGB(241, 14));
        assertEquals(0, portrait.getRGB(14, 241));
        assertEquals(0, portrait.getRGB(241, 241));
    }

    @Test
    void recentersImageContentAndPreservesItsAlpha() {
        var source = new BufferedImage(12, 8, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(2, 1, 0x80c04080);

        var portrait = CustomBackplateImage.cropPortrait(source);

        assertEquals(0x80c04080, portrait.getRGB(128, 128));
        assertEquals(0, portrait.getRGB(0, 128));
    }
}
