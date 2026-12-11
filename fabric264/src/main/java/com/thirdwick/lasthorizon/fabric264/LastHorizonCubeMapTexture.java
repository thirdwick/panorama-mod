package com.thirdwick.lasthorizon.fabric264;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.CubemapTextureProvider;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

final class LastHorizonCubeMapTexture extends CubemapTextureProvider {
    @Override
    public TextureContents prepareState(ResourceManager resourceManager, Identifier location) throws IOException {
        NativeImage image = LastHorizonClient.loadCubeMapAtlas();
        if (image == null) {
            return super.prepareState(resourceManager, location);
        }
        return contents(image);
    }

    private TextureContents contents(NativeImage image) {
        return new TextureContents(image,
                new TextureMetadataSection(!LastHorizonClient.isCrispTextures(), false, MipmapStrategy.MEAN, 0.0F));
    }
}
