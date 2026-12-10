package com.sputnikboi.slopmatica.gui;

import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig.StorageGrouping;
import com.sputnikboi.slopmatica.inventory.ColorKey;
import com.sputnikboi.slopmatica.inventory.ItemColors;
import com.sputnikboi.slopmatica.inventory.Materials;
import com.sputnikboi.slopmatica.inventory.StorageScan;
import com.sputnikboi.slopmatica.inventory.StorageScan.Box;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Everything the storage scan has seen, split into groups that would each make a sensible chest (or row of chests). */
public class StorageScanScreen extends Screen {
    private static final int DETAIL_COLOR = 0xFF909090;
    private static final int GROUP_COLOR = 0xFFFFD060;
    private static final int CHEST_SLOTS = 27;

    private final @Nullable Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 70, 33);
    private Rows list;
    private StringWidget summary;

    public StorageScanScreen(@Nullable Screen parent) {
        super(Component.translatable("slopmatica.storage.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        SlopmaticaConfig c = SlopmaticaConfig.get();
        LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font));
        summary = header.addChild(new StringWidget(Math.min(width - 20, 520), 9, Component.empty(), font));
        LinearLayout controls = header.addChild(LinearLayout.horizontal().spacing(8));
        controls.addChild(CycleButton.onOffBuilder(StorageScan.INSTANCE.on())
            .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.scanning.tooltip")))
            .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.scanning"), (b, v) -> StorageScan.INSTANCE.setOn(v)));
        controls.addChild(CycleButton.onOffBuilder(c.storageScanEnderChest)
            .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.ender.tooltip")))
            .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.ender"), (b, v) -> {
                c.storageScanEnderChest = v;
                c.save();
                refresh();
            }));
        controls.addChild(CycleButton.<StorageGrouping>builder(g -> Component.translatable("slopmatica.storage.group." + g.name().toLowerCase(Locale.ROOT)), c.storageGrouping)
            .withValues(StorageGrouping.values())
            .withTooltip(g -> Tooltip.create(Component.translatable("slopmatica.storage.group." + g.name().toLowerCase(Locale.ROOT) + ".tooltip")))
            .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.group"), (b, v) -> {
                c.storageGrouping = v;
                c.save();
                refresh();
            }));
        list = layout.addToContents(new Rows(minecraft));

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        footer.addChild(Button.builder(Component.translatable("slopmatica.storage.clear"), b -> minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                StorageScan.INSTANCE.clear(minecraft);
            }
            minecraft.gui.setScreen(this);
        }, Component.translatable("slopmatica.storage.clear.confirm"), Component.translatable("slopmatica.storage.clear.detail")))).width(100).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(100).build());

        header.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(list);
        footer.visitWidgets(this::addRenderableWidget);
        refresh();
        repositionElements();
    }

    /** One item across every scanned box. */
    private record Total(String id, Item item, int count, int stacks, List<Box> boxes) {
    }

    private record Group(Component name, int order, List<Total> items) {
        int stacks() {
            return items.stream().mapToInt(Total::stacks).sum();
        }

        long boxes() {
            return items.stream().flatMap(t -> t.boxes().stream()).distinct().count();
        }
    }

    private void refresh() {
        List<Box> boxes = StorageScan.INSTANCE.boxes(minecraft);
        List<Total> totals = new ArrayList<>();
        StorageScan.totals(boxes).forEach((id, count) -> {
            Identifier key = Identifier.tryParse(id);
            Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
            if (item != null) {
                int max = Math.max(1, new ItemStack(item).getMaxStackSize());
                totals.add(new Total(id, item, count, (count + max - 1) / max, StorageScan.holding(boxes, id)));
            }
        });
        int slots = boxes.stream().mapToInt(Box::slots).sum();
        int used = boxes.stream().mapToInt(b -> b.items().values().stream().mapToInt(Integer::intValue).sum() > 0 ? 1 : 0).sum();
        int stacks = totals.stream().mapToInt(Total::stacks).sum();
        summary.setMessage(boxes.isEmpty()
            ? Component.translatable(StorageScan.INSTANCE.on() ? "slopmatica.storage.empty_on" : "slopmatica.storage.empty_off").withColor(DETAIL_COLOR)
            : Component.translatable("slopmatica.storage.summary", boxes.size(), totals.size(), stacks, slots, boxes.size() - used).withColor(DETAIL_COLOR));

        List<Row> rows = new ArrayList<>();
        for (Group g : groups(totals)) {
            rows.add(new HeaderRow(g));
            g.items().forEach(t -> rows.add(new ItemRow(t)));
        }
        list.replaceEntries(rows);
        list.setScrollAmount(0);
        layout.arrangeElements();
    }

    private List<Group> groups(List<Total> totals) {
        StorageGrouping by = SlopmaticaConfig.get().storageGrouping;
        Map<Object, Group> out = new LinkedHashMap<>();
        Map<Item, CreativeModeTab> tabs = by == StorageGrouping.USE ? tabs() : Map.of();
        List<CreativeModeTab> tabOrder = new ArrayList<>(new LinkedHashMap<>(tabs).values().stream().distinct().toList());
        for (Total t : totals) {
            Object key;
            Component name;
            int order;
            switch (by) {
                case COLOR -> {
                    ColorKey.Name c = ColorKey.name(ItemColors.of(minecraft, t.item()));
                    key = c;
                    name = Component.translatable("slopmatica.storage.color." + c.name().toLowerCase(Locale.ROOT));
                    order = c.ordinal();
                }
                case MATERIAL -> {
                    Materials.Group m = Materials.of(Identifier.parse(t.id()).getPath());
                    key = m;
                    name = Component.translatable("slopmatica.storage.material." + m.name().toLowerCase(Locale.ROOT));
                    order = m.ordinal();
                }
                default -> {
                    CreativeModeTab tab = tabs.get(t.item());
                    key = tab == null ? "other" : tab;
                    name = tab == null ? Component.translatable("slopmatica.storage.material.other") : tab.getDisplayName();
                    order = tab == null ? Integer.MAX_VALUE : tabOrder.indexOf(tab);
                }
            }
            out.computeIfAbsent(key, k -> new Group(name, order, new ArrayList<>())).items().add(t);
        }
        Comparator<Total> within = by == StorageGrouping.COLOR
            ? Comparator.comparingLong((Total t) -> ColorKey.key(ItemColors.of(minecraft, t.item()))).thenComparingInt(t -> BuiltInRegistries.ITEM.getId(t.item()))
            : Comparator.comparingInt((Total t) -> BuiltInRegistries.ITEM.getId(t.item()));
        out.values().forEach(g -> g.items().sort(within));
        return out.values().stream().sorted(Comparator.comparingInt(Group::order)).toList();
    }

    /** Which creative tab each item belongs to. */
    private Map<Item, CreativeModeTab> tabs() {
        Map<Item, CreativeModeTab> out = new HashMap<>();
        if (minecraft.player == null || minecraft.level == null) {
            return out;
        }
        CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), false, minecraft.level.registryAccess());
        // The creative menu's own order: an item's first tab is its home (white wool is Colored Blocks,
        // though the Redstone tab lists it too for sculk sensors).
        List<CreativeModeTab> order = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabs.tabs()) {
            if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                order.add(tab);
            }
        }
        for (CreativeModeTab tab : order) {
            for (ItemStack s : tab.getDisplayItems()) {
                out.putIfAbsent(s.getItem(), tab);
            }
        }
        // Keep the tab order for sorting groups.
        Map<Item, CreativeModeTab> ordered = new LinkedHashMap<>();
        for (CreativeModeTab tab : order) {
            out.forEach((item, t) -> {
                if (t == tab) {
                    ordered.put(item, t);
                }
            });
        }
        return ordered;
    }

    private static String amount(int n) {
        if (n < 64) {
            return Integer.toString(n);
        }
        int stacks = n / 64, rest = n % 64;
        return String.format(Locale.ROOT, "%,d (%d×64%s)", n, stacks, rest == 0 ? "" : " + " + rest);
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        if (list != null) {
            list.updateSize(width, layout);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private class Rows extends ObjectSelectionList<Row> {
        Rows(Minecraft minecraft) {
            super(minecraft, StorageScanScreen.this.width, layout.getContentHeight(), layout.getHeaderHeight(), 20);
        }

        @Override
        public int getRowWidth() {
            return Math.min(480, StorageScanScreen.this.width - 40);
        }
    }

    private abstract static class Row extends ObjectSelectionList.Entry<Row> {
    }

    private class HeaderRow extends Row {
        private final Group group;
        private final String detail;

        HeaderRow(Group group) {
            this.group = group;
            int stacks = group.stacks();
            int chests = (stacks + CHEST_SLOTS - 1) / CHEST_SLOTS;
            this.detail = Component.translatable("slopmatica.storage.group_detail",
                Component.translatable(stacks == 1 ? "slopmatica.storage.stack" : "slopmatica.storage.stacks", stacks),
                Component.translatable(chests == 1 ? "slopmatica.storage.chest" : "slopmatica.storage.chests", chests),
                Component.translatable(group.boxes() == 1 ? "slopmatica.storage.box" : "slopmatica.storage.boxes", group.boxes())).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int y = getContentYMiddle() - 4;
            graphics.text(font, group.name(), getContentX() + 2, y, GROUP_COLOR);
            graphics.text(font, detail, getContentRight() - 4 - font.width(detail), y, DETAIL_COLOR);
        }

        @Override
        public Component getNarration() {
            return Component.literal(group.name().getString() + ", " + detail);
        }
    }

    private class ItemRow extends Row {
        private final Total total;
        private final ItemStack stack;
        private final String detail;

        ItemRow(Total total) {
            this.total = total;
            this.stack = new ItemStack(total.item());
            this.detail = amount(total.count()) + "   " + Component.translatable("slopmatica.storage.in_boxes", total.boxes().size()).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int x = getContentX() + 12;
            int y = getContentYMiddle();
            graphics.item(stack, x, y - 8);
            int right = getContentRight() - 4;
            graphics.text(font, detail, right - font.width(detail), y - 4, DETAIL_COLOR);
            int nameWidth = right - font.width(detail) - 12 - (x + 22);
            graphics.text(font, font.plainSubstrByWidth(stack.getHoverName().getString(), Math.max(nameWidth, 20)), x + 22, y - 4, -1);
            if (hovered) {
                List<Component> lines = new ArrayList<>();
                lines.add(stack.getHoverName());
                int shown = 0;
                for (Box b : total.boxes()) {
                    if (shown++ == 8) {
                        lines.add(Component.translatable("slopmatica.storage.more", total.boxes().size() - 8).withColor(DETAIL_COLOR));
                        break;
                    }
                    String where = b.pos() == null ? "" : b.pos().get(0) + " " + b.pos().get(1) + " " + b.pos().get(2) + "  ";
                    lines.add(Component.literal(where + b.label() + "  ×" + b.items().get(total.id())).withColor(DETAIL_COLOR));
                }
                graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            }
        }

        @Override
        public Component getNarration() {
            return Component.literal(stack.getHoverName().getString() + ", " + detail);
        }
    }
}
