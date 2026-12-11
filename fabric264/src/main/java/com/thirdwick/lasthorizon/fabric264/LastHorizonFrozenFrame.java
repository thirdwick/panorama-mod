package com.thirdwick.lasthorizon.fabric264;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureResources;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.nio.ByteBuffer;

final class LastHorizonFrozenFrame {
    private final NativeImage pixels;
    private final TextureResources resources;

    LastHorizonFrozenFrame(NativeImage pixels) {
        this.pixels = pixels;
        try {
            flipVertically(pixels);
            resources = TextureResources.from2dImage(() -> "Last Horizon frozen frame", pixels);
        } catch (RuntimeException exception) {
            throw exception;
        }
    }

    private static void flipVertically(NativeImage image) {
        ByteBuffer data = image.getPixelBytes();
        int rowBytes = data.capacity() / image.getHeight();
        byte[] firstRow = new byte[rowBytes];
        byte[] secondRow = new byte[rowBytes];
        for (int y = 0; y < image.getHeight() / 2; y++) {
            int firstOffset = y * rowBytes;
            int secondOffset = (image.getHeight() - y - 1) * rowBytes;
            data.get(firstOffset, firstRow, 0, rowBytes);
            data.get(secondOffset, secondRow, 0, rowBytes);
            data.put(firstOffset, secondRow, 0, rowBytes);
            data.put(secondOffset, firstRow, 0, rowBytes);
        }
    }

    public void close() {
        try {
            resources.close();
        } finally {
            if (!pixels.isClosed()) {
                pixels.close();
            }
        }
    }

    GpuTextureView getTextureView() {
        return resources.textureView();
    }
}
