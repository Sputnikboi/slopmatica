package com.sputnikboi.slopmatica.mc;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Textures made from an image in memory. Each Minecraft version has its own copy of this class. */
public final class McTextures {
    private McTextures() {
    }

    /** Uploads the image as a texture under the id, replacing (and freeing) whatever was there. Takes over the image. */
    public static void register(Identifier id, Supplier<String> label, NativeImage image) {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(label, image));
    }

    public static void release(Identifier id) {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
