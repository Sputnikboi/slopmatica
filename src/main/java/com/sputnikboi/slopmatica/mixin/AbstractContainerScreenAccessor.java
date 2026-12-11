package com.sputnikboi.slopmatica.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container screen's panel sits (for drawing the inventory plan over its slots) and the slot under the mouse. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int slopmatica$leftPos();

    @Accessor("topPos")
    int slopmatica$topPos();

    @Accessor("imageWidth")
    int slopmatica$imageWidth();

    //#if MC >= 26.4
    //$ @org.spongepowered.asm.mixin.gen.Invoker("getHoveredSlot")
    //$ net.minecraft.client.gui.components.inventory.@org.jspecify.annotations.Nullable SlotWidget slopmatica$hoveredSlotWidget();
    //#else
    @Accessor("hoveredSlot")
    net.minecraft.world.inventory.@org.jspecify.annotations.Nullable Slot slopmatica$hoveredSlot();
    //#endif
}
