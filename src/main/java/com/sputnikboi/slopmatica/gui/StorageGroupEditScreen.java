package com.sputnikboi.slopmatica.gui;

import com.sputnikboi.slopmatica.inventory.CustomGrouping;
import com.sputnikboi.slopmatica.inventory.StorageGroups;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Rename a storage group, or move an item to another (or a new) group. Either switches the storage scan to Custom grouping. */
public class StorageGroupEditScreen extends Screen {
    private final Screen parent;
    private final StorageGroups.@Nullable Group group;
    private final StorageGroups.@Nullable Total item;
    private final List<String> groupNames;
    private final HeaderAndFooterLayout layout;
    private EditBox name;

    private StorageGroupEditScreen(Screen parent, Component title, StorageGroups.@Nullable Group group, StorageGroups.@Nullable Total item, List<String> groupNames) {
        super(title);
        this.parent = parent;
        this.group = group;
        this.item = item;
        this.groupNames = groupNames;
        this.layout = new HeaderAndFooterLayout(this, item != null ? 64 : 80, 33);
    }

    public static StorageGroupEditScreen rename(Screen parent, StorageGroups.Group group) {
        return new StorageGroupEditScreen(parent, Component.translatable("slopmatica.storage.edit.rename", group.name()), group, null, List.of());
    }

    public static StorageGroupEditScreen move(Screen parent, StorageGroups.Total item, List<String> groupNames) {
        return new StorageGroupEditScreen(parent, Component.translatable("slopmatica.storage.edit.move",
            new net.minecraft.world.item.ItemStack(item.item()).getHoverName()), null, item, groupNames);
    }

    @Override
    protected void init() {
        LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(6));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font));
        name = new EditBox(font, 0, 0, 240, 20, Component.translatable("slopmatica.storage.edit.name"));
        name.setMaxLength(48);
        LinearLayout row = header.addChild(LinearLayout.horizontal().spacing(6));
        row.addChild(name);
        if (group != null) {
            name.setValue(group.name().getString());
            row.addChild(Button.builder(Component.translatable("slopmatica.storage.edit.rename_done"), b -> {
                CustomGrouping.rename(group, name.getValue());
                onClose();
            }).width(80).build());
            header.addChild(new StringWidget(Component.translatable("slopmatica.storage.edit.rename_hint").withColor(0xFF909090), font));
        } else {
            name.setHint(Component.translatable("slopmatica.storage.edit.new_group").withStyle(EditBox.SEARCH_HINT_STYLE));
            row.addChild(Button.builder(Component.translatable("slopmatica.storage.edit.move_done"), b -> {
                if (!name.getValue().isBlank()) {
                    CustomGrouping.move(item.id(), name.getValue());
                    onClose();
                }
            }).width(80).build());
        }
        Names list = null;
        if (item != null) {
            list = layout.addToContents(new Names());
            list.replaceEntries(groupNames.stream().map(NameEntry::new).toList());
        }
        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        if (item != null && CustomGrouping.moved(item.id())) {
            footer.addChild(Button.builder(Component.translatable("slopmatica.storage.edit.unmove"), b -> {
                CustomGrouping.move(item.id(), null);
                onClose();
            }).width(150).build());
        }
        footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).width(100).build());
        header.visitWidgets(this::addRenderableWidget);
        if (list != null) {
            addRenderableWidget(list);
        }
        footer.visitWidgets(this::addRenderableWidget);
        repositionElements();
        setInitialFocus(name);
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        for (var child : children()) {
            if (child instanceof Names n) {
                n.updateSize(width, layout);
            }
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
        if (parent instanceof StorageScanScreen scan) {
            scan.edited();
        }
    }

    private class Names extends ObjectSelectionList<NameEntry> {
        Names() {
            super(StorageGroupEditScreen.this.minecraft, StorageGroupEditScreen.this.width, layout.getContentHeight(), layout.getHeaderHeight(), 18);
        }

        @Override
        public int getRowWidth() {
            return 240;
        }
    }

    /** An existing group: click to move the item there. */
    private class NameEntry extends ObjectSelectionList.Entry<NameEntry> {
        private final String groupName;

        NameEntry(String groupName) {
            this.groupName = groupName;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            CustomGrouping.move(item.id(), groupName);
            onClose();
            return true;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            graphics.text(font, groupName, getContentX() + 4, getContentYMiddle() - 4, hovered ? 0xFFFFD060 : -1);
        }

        @Override
        public Component getNarration() {
            return Component.literal(groupName);
        }
    }
}
