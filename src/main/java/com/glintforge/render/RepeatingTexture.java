package com.glintforge.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;

import java.util.function.Supplier;

public class RepeatingTexture extends NativeImageBackedTexture {
    public RepeatingTexture(Supplier<String> name, NativeImage image) {
        super(name, image);
        this.sampler = RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR);
    }
}
