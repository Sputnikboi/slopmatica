package com.sputnikboi.slopmatica.mixin;

import com.sputnikboi.slopmatica.build.EasyPlace;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right click (and holding it) goes to Easy Place first when it is on. */
@Mixin(Minecraft.class)
abstract class MinecraftEasyPlaceMixin {
    @Shadow
    private int rightClickDelay;

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void slopmatica$easyPlace(CallbackInfo ci) {
        boolean fresh = !EasyPlace.INSTANCE.holding();
        if (EasyPlace.INSTANCE.tryUse((Minecraft) (Object) this)) {
            if (fresh) {
                rightClickDelay = 4; // As vanilla's own first click: one tap places one block, holding on keeps placing.
            }
            ci.cancel();
        }
    }
}
