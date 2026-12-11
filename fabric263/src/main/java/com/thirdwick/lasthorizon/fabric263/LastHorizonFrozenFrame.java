package com.thirdwick.lasthorizon.fabric263;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;

import java.nio.ByteBuffer;

final class LastHorizonFrozenFrame extends AbstractTexture {
    private final NativeImage pixels;

    LastHorizonFrozenFrame(NativeImage pixels) {
        this.pixels = pixels;
        try {
            flipVertically(pixels);
            GpuDevice device = RenderSystem.getDevice();
            texture = device.createTexture(() -> "Last Horizon frozen frame",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING,
                    GpuFormat.RGBA8_UNORM, pixels.getWidth(), pixels.getHeight(), 1, 1);
            textureView = device.createTextureView(texture);
            sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
            device.createCommandEncoder().writeToTexture(texture, pixels);
        } catch (RuntimeException exception) {
            releaseTextures();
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

    @Override
    public void close() {
        try {
            super.close();
        } finally {
            if (!pixels.isClosed()) {
                pixels.close();
            }
        }
    }
}
