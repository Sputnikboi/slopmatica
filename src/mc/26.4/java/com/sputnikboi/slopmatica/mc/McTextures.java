package com.sputnikboi.slopmatica.mc;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Textures made from an image in memory. Each Minecraft version has its own copy of this class. */
public final class McTextures {
    // 26.4's texture manager doesn't own textures registered this way: the caller frees them.
    private static final Map<Identifier, TextureResources> OWNED = new HashMap<>();

    private McTextures() {
    }

    /** Uploads the image as a texture under the id, replacing (and freeing) whatever was there. Takes over the image. */
    public static void register(Identifier id, Supplier<String> label, NativeImage image) {
        TextureResources texture;
        try (image) {
            texture = TextureResources.from2dImage(label, image);
        }
        release(id);
        OWNED.put(id, texture);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
    }

    public static void release(Identifier id) {
        TextureResources old = OWNED.remove(id);
        Minecraft.getInstance().getTextureManager().release(id);
        if (old != null) {
            old.close();
        }
    }
}
