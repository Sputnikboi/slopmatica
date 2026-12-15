package com.sputnikboi.slopmatica.mixin;

import com.sputnikboi.slopmatica.view.PlacementViewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Toasts ("Chat messages can't be verified", tutorial hints, advancements) wait while the build view's cursor
 * screen is open: they're drawn over every screen, and there they covered its top-right controls. Held, not
 * dropped: they show once you're flying again.
 */
@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
    private static boolean slopmatica$held() {
        return Minecraft.getInstance().gui.screen() instanceof PlacementViewScreen;
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void slopmatica$holdUpdate(CallbackInfo ci) {
        if (slopmatica$held()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void slopmatica$holdDraw(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (slopmatica$held()) {
            ci.cancel();
        }
    }
}
