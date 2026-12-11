package com.thirdwick.lasthorizon.core;

import java.awt.image.BufferedImage;
import java.util.Objects;

public final class CubeFaces {
    private final BufferedImage positiveX;
    private final BufferedImage negativeX;
    private final BufferedImage positiveY;
    private final BufferedImage negativeY;
    private final BufferedImage positiveZ;
    private final BufferedImage negativeZ;

    public CubeFaces(BufferedImage positiveX, BufferedImage negativeX, BufferedImage positiveY, BufferedImage negativeY,
            BufferedImage positiveZ, BufferedImage negativeZ) {
        this.positiveX = Objects.requireNonNull(positiveX, "positiveX");
        this.negativeX = Objects.requireNonNull(negativeX, "negativeX");
        this.positiveY = Objects.requireNonNull(positiveY, "positiveY");
        this.negativeY = Objects.requireNonNull(negativeY, "negativeY");
        this.positiveZ = Objects.requireNonNull(positiveZ, "positiveZ");
        this.negativeZ = Objects.requireNonNull(negativeZ, "negativeZ");
        validateDimensions();
    }

    int size() {
        return positiveX.getWidth();
    }

    int sample(int face, double u, double v) {
        BufferedImage image;
        switch (face) {
        case 0:
            image = positiveX;
            break;
        case 1:
            image = negativeX;
            break;
        case 2:
            image = positiveY;
            break;
        case 3:
            image = negativeY;
            break;
        case 4:
            image = positiveZ;
            break;
        case 5:
            image = negativeZ;
            break;
        default:
            throw new IllegalArgumentException("Invalid cube face: " + face);
        }

        double x = clamp((u + 1.0) * 0.5 * (size() - 1), 0.0, size() - 1.0);
        double y = clamp((v + 1.0) * 0.5 * (size() - 1), 0.0, size() - 1.0);
        int x0 = (int) x;
        int y0 = (int) y;
        int x1 = Math.min(x0 + 1, size() - 1);
        int y1 = Math.min(y0 + 1, size() - 1);
        double fx = x - x0;
        double fy = y - y0;
        return bilinear(image.getRGB(x0, y0), image.getRGB(x1, y0), image.getRGB(x0, y1), image.getRGB(x1, y1), fx, fy);
    }

    private void validateDimensions() {
        BufferedImage[] faces = { positiveX, negativeX, positiveY, negativeY, positiveZ, negativeZ };
        int size = positiveX.getWidth();
        if (size <= 0 || positiveX.getHeight() != size) {
            throw new IllegalArgumentException("Cube faces must be non-empty squares");
        }
        for (BufferedImage face : faces) {
            if (face.getWidth() != size || face.getHeight() != size) {
                throw new IllegalArgumentException("All cube faces must have the same square dimensions");
            }
        }
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static int bilinear(int c00, int c10, int c01, int c11, double fx, double fy) {
        int a = interpolateChannel(c00 >>> 24, c10 >>> 24, c01 >>> 24, c11 >>> 24, fx, fy);
        int r = interpolateChannel((c00 >>> 16) & 255, (c10 >>> 16) & 255, (c01 >>> 16) & 255, (c11 >>> 16) & 255, fx,
                fy);
        int g = interpolateChannel((c00 >>> 8) & 255, (c10 >>> 8) & 255, (c01 >>> 8) & 255, (c11 >>> 8) & 255, fx, fy);
        int b = interpolateChannel(c00 & 255, c10 & 255, c01 & 255, c11 & 255, fx, fy);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int interpolateChannel(int c00, int c10, int c01, int c11, double fx, double fy) {
        double top = c00 + (c10 - c00) * fx;
        double bottom = c01 + (c11 - c01) * fx;
        return (int) Math.round(top + (bottom - top) * fy);
    }
}
