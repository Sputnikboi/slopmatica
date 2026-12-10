package com.sputnikboi.slopmatica.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the storage scan show a marked chest's planned label as its title (only on this client). */
@Mixin(Screen.class)
public interface ScreenTitleAccessor {
    @Mutable
    @Accessor("title")
    void slopmatica$setTitle(Component title);
}
