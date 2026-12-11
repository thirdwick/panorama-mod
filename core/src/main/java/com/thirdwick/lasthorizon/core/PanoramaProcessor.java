package com.thirdwick.lasthorizon.core;

import java.awt.image.BufferedImage;

public final class PanoramaProcessor {
    private PanoramaProcessor() {
    }

    public static BufferedImage toEquirectangular(CubeFaces faces, int width, int height) {
        if (faces == null) {
            throw new NullPointerException("faces");
        }
        if (width <= 0 || height <= 0 || width != height * 2) {
            throw new IllegalArgumentException("Panorama dimensions must be positive with a 2:1 aspect ratio");
        }

        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            double latitude = Math.PI * (0.5 - (y + 0.5) / height);
            double cosLatitude = Math.cos(latitude);
            for (int x = 0; x < width; x++) {
                double longitude = 2.0 * Math.PI * ((x + 0.5) / width - 0.5);
                double dx = cosLatitude * Math.sin(longitude);
                double dy = Math.sin(latitude);
                double dz = cosLatitude * Math.cos(longitude);
                result.setRGB(x, y, sampleDirection(faces, dx, dy, dz));
            }
        }
        return result;
    }

    public static BufferedImage blur(BufferedImage source, int radius) {
        if (source == null) {
            throw new NullPointerException("source");
        }
        if (radius < 0 || radius > 64) {
            throw new IllegalArgumentException("Blur radius must be between 0 and 64");
        }
        if (radius == 0) {
            return copy(source);
        }

        double[] kernel = gaussianKernel(radius);
        BufferedImage horizontal = convolve(source, kernel, true);
        return convolve(horizontal, kernel, false);
    }

    private static int sampleDirection(CubeFaces faces, double x, double y, double z) {
        double ax = Math.abs(x);
        double ay = Math.abs(y);
        double az = Math.abs(z);
        int face;
        double u;
        double v;

        if (ax >= ay && ax >= az) {
            if (x >= 0.0) {
                face = 0;
                u = -z / ax;
            } else {
                face = 1;
                u = z / ax;
            }
            v = -y / ax;
        } else if (ay >= az) {
            if (y >= 0.0) {
                face = 2;
                u = x / ay;
                v = z / ay;
            } else {
                face = 3;
                u = x / ay;
                v = -z / ay;
            }
        } else {
            if (z >= 0.0) {
                face = 4;
                u = x / az;
            } else {
                face = 5;
                u = -x / az;
            }
            v = -y / az;
        }
        return faces.sample(face, u, v);
    }

    private static double[] gaussianKernel(int radius) {
        double sigma = Math.max(radius / 2.0, 0.5);
        double[] kernel = new double[radius * 2 + 1];
        double sum = 0.0;
        for (int i = -radius; i <= radius; i++) {
            double weight = Math.exp(-(i * i) / (2.0 * sigma * sigma));
            kernel[i + radius] = weight;
            sum += weight;
        }
        for (int i = 0; i < kernel.length; i++) {
            kernel[i] /= sum;
        }
        return kernel;
    }

    private static BufferedImage convolve(BufferedImage source, double[] kernel, boolean horizontal) {
        int width = source.getWidth();
        int height = source.getHeight();
        int radius = kernel.length / 2;
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double a = 0.0;
                double r = 0.0;
                double g = 0.0;
                double b = 0.0;
                for (int offset = -radius; offset <= radius; offset++) {
                    int sx = horizontal ? wrap(x + offset, width) : x;
                    int sy = horizontal ? y : clamp(y + offset, height);
                    int color = source.getRGB(sx, sy);
                    double weight = kernel[offset + radius];
                    a += (color >>> 24) * weight;
                    r += ((color >>> 16) & 255) * weight;
                    g += ((color >>> 8) & 255) * weight;
                    b += (color & 255) * weight;
                }
                result.setRGB(x, y, channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b));
            }
        }
        return result;
    }

    private static BufferedImage copy(BufferedImage source) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        result.setData(source.getData());
        return result;
    }

    private static int wrap(int value, int size) {
        return (value % size + size) % size;
    }

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }

    private static int channel(double value) {
        return Math.max(0, Math.min(255, (int) Math.round(value)));
    }
}
