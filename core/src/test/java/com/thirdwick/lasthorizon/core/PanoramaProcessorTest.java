package com.thirdwick.lasthorizon.core;

import org.junit.Test;

import java.awt.image.BufferedImage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class PanoramaProcessorTest {
    @Test
    public void convertsSixFacesToTwoToOneImage() {
        int color = 0xff326496;
        CubeFaces faces = solidFaces(4, color);

        BufferedImage panorama = PanoramaProcessor.toEquirectangular(faces, 16, 8);

        assertEquals(16, panorama.getWidth());
        assertEquals(8, panorama.getHeight());
        for (int y = 0; y < panorama.getHeight(); y++) {
            for (int x = 0; x < panorama.getWidth(); x++) {
                assertEquals(color, panorama.getRGB(x, y));
            }
        }
    }

    @Test
    public void zeroRadiusBlurReturnsAnUnchangedCopy() {
        BufferedImage source = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(0, 0, 0xff000000);
        source.setRGB(1, 0, 0xffffffff);

        BufferedImage result = PanoramaProcessor.blur(source, 0);

        assertNotSame(source, result);
        assertEquals(source.getRGB(0, 0), result.getRGB(0, 0));
        assertEquals(source.getRGB(1, 0), result.getRGB(1, 0));
    }

    @Test
    public void blurWrapsAcrossTheHorizontalPanoramaSeam() {
        BufferedImage source = new BufferedImage(5, 1, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < source.getWidth(); x++) {
            source.setRGB(x, 0, 0xff000000);
        }
        source.setRGB(4, 0, 0xffffffff);

        BufferedImage result = PanoramaProcessor.blur(source, 1);

        assertTrue((result.getRGB(0, 0) & 255) > 0);
    }

    @Test
    public void rejectsInvalidOutputDimensionsAndBlurRadius() {
        expectIllegalArgument(new Runnable() {
            @Override
            public void run() {
                PanoramaProcessor.toEquirectangular(solidFaces(2, 0xff000000), 8, 8);
            }
        });
        expectIllegalArgument(new Runnable() {
            @Override
            public void run() {
                PanoramaProcessor.blur(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), -1);
            }
        });
    }

    private static CubeFaces solidFaces(int size, int color) {
        return new CubeFaces(solidImage(size, color), solidImage(size, color), solidImage(size, color),
                solidImage(size, color), solidImage(size, color), solidImage(size, color));
    }

    private static BufferedImage solidImage(int size, int color) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                image.setRGB(x, y, color);
            }
        }
        return image;
    }

    private static void expectIllegalArgument(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // Expected validation failure.
        }
    }
}
