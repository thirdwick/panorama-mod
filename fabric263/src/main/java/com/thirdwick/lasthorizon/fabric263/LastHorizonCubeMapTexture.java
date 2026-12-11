package com.thirdwick.lasthorizon.fabric263;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

final class LastHorizonCubeMapTexture extends CubeMapTexture {
    LastHorizonCubeMapTexture(Identifier location) {
        super(location);
    }

    void upload(NativeImage image) {
        apply(contents(image));
    }

    @Override
    public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
        NativeImage image = LastHorizonClient.loadCubeMapAtlas();
        if (image == null) {
            return super.loadContents(resourceManager);
        }
        return contents(image);
    }

    private TextureContents contents(NativeImage image) {
        return new TextureContents(image,
                new TextureMetadataSection(!LastHorizonClient.isCrispTextures(), false, MipmapStrategy.MEAN, 0.0F));
    }
}
