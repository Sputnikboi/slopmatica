package com.sputnikboi.slopmatica.inventory;

import com.sputnikboi.slopmatica.mixin.AbstractContainerScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * In a marked storage container's screen: click its title to choose what goes in it. A column of groups opens beside
 * the panel (ticked: set here); clicking one puts it here or takes it out, all without leaving the container.
 */
final class StoragePicker {
    private static final int TITLE_X = 8, TITLE_Y = 6;
    private static final int W = 130, H = 16, GAP = 2;

    private final Minecraft mc;
    private final AbstractContainerScreen<?> screen;
    private final String key;
    private final Runnable changed;
    private final List<AbstractWidget> shown = new ArrayList<>();
    private boolean open;

    private StoragePicker(Minecraft mc, AbstractContainerScreen<?> screen, String key, Runnable changed) {
        this.mc = mc;
        this.screen = screen;
        this.key = key;
        this.changed = changed;
    }

    /** Hooks the title click and hint into the screen; {@code changed} runs after every pick (to retitle it). */
    static StoragePicker attach(Minecraft mc, AbstractContainerScreen<?> screen, String key, Runnable changed) {
        StoragePicker picker = new StoragePicker(mc, screen, key, changed);
        ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && picker.overTitle(event.x(), event.y())) {
                picker.setOpen(!picker.open);
                return false;
            }
            return true;
        });
        //#if MC >= 26.4
        //$ ScreenEvents.afterExtract(screen).register((s, g) -> picker.hint(g, g.mouseX(), g.mouseY()));
        //#else
        ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, a) -> picker.hint(g, mouseX, mouseY));
        //#endif
        return picker;
    }

    private boolean usable() {
        return StorageScan.INSTANCE.isStorage(key) && !StorageScan.INSTANCE.isExcluded(key);
    }

    private boolean overTitle(double x, double y) {
        if (!usable()) {
            return false;
        }
        var acc = (AbstractContainerScreenAccessor) screen;
        int left = acc.slopmatica$leftPos() + TITLE_X, top = acc.slopmatica$topPos() + TITLE_Y;
        int width = Math.max(40, mc.font.width(screen.getTitle()));
        return x >= left - 2 && x < left + width + 2 && y >= top - 2 && y < top + 11;
    }

    private void hint(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!open && overTitle(mouseX, mouseY)) {
            g.setTooltipForNextFrame(Component.translatable("slopmatica.storage.pick.hint"), mouseX, mouseY);
        }
    }

    void setOpen(boolean open) {
        this.open = open && usable();
        rebuild();
    }

    /** The group buttons, in columns to the left of the panel (to the right when there's no room on the left). */
    private void rebuild() {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        widgets.removeAll(shown);
        shown.clear();
        if (!open) {
            return;
        }
        StorageScan.Plan plan = StorageScan.INSTANCE.plan(mc);
        List<String> here = StorageScan.INSTANCE.groupsIn(key);
        var acc = (AbstractContainerScreenAccessor) screen;
        int perColumn = Math.max(1, (screen.height - 8) / (H + GAP));
        int count = plan.groups().size() + 1;
        int columns = (count + perColumn - 1) / perColumn;
        boolean left = acc.slopmatica$leftPos() >= columns * (W + 4) + 4;
        int top = Math.max(4, Math.min(acc.slopmatica$topPos(), screen.height - 4 - Math.min(count, perColumn) * (H + GAP)));
        for (int i = 0; i < count; i++) {
            int col = i / perColumn, row = i % perColumn;
            int x = left ? acc.slopmatica$leftPos() - (col + 1) * (W + 4) : acc.slopmatica$leftPos() + acc.slopmatica$imageWidth() + 4 + col * (W + 4);
            int y = top + row * (H + GAP);
            Button b;
            if (i == 0) {
                b = Button.builder(Component.translatable("slopmatica.storage.pick.clear").withColor(here.isEmpty() ? 0xFF909090 : 0xFFFF9080), x2 -> {
                    StorageScan.INSTANCE.clearManual(key);
                    changed.run();
                    rebuild();
                }).bounds(x, y, W, H).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.pick.clear.tooltip"))).build();
            } else {
                StorageGroups.Group group = plan.groups().get(i - 1);
                boolean set = here.contains(group.id());
                Component label = set ? Component.literal("✔ ").append(group.name()).withColor(0xFF60E070) : group.name().copy();
                b = Button.builder(label, x2 -> {
                    StorageScan.INSTANCE.toggleManual(mc, key, group);
                    changed.run();
                    rebuild();
                }).bounds(x, y, W, H).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.pick.tooltip"))).build();
            }
            shown.add(b);
            widgets.add(b);
        }
    }

    /** Dev harness: what a click on a group's button does. */
    void pick(String name) {
        for (StorageGroups.Group g : StorageScan.INSTANCE.plan(mc).groups()) {
            if (g.name().getString().equalsIgnoreCase(name)) {
                StorageScan.INSTANCE.toggleManual(mc, key, g);
                changed.run();
                rebuild();
                return;
            }
        }
    }
}
