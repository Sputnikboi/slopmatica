package com.sputnikboi.slopmatica.gui;

import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig.StorageGrouping;
import com.sputnikboi.slopmatica.inventory.StorageScan;
import com.sputnikboi.slopmatica.inventory.StorageScan.Box;
import com.sputnikboi.slopmatica.inventory.StorageGroups;
import com.sputnikboi.slopmatica.inventory.StorageHighlight;
import com.sputnikboi.slopmatica.inventory.StoragePlan;
import com.sputnikboi.slopmatica.inventory.StorageGroups.Group;
import com.sputnikboi.slopmatica.inventory.StorageGroups.Total;
import java.util.ArrayList;
import java.util.HashMap;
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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Everything the storage scan has seen, split into groups that would each make a sensible chest (or row of chests). */
public class StorageScanScreen extends Screen {
    private static final int DETAIL_COLOR = 0xFF909090;
    private static final int GROUP_COLOR = 0xFFFFD060;
    private static final int REMOVED_COLOR = 0xFF707070;
    private static final int CHEST_SLOTS = 27;

    private final @Nullable Screen parent;
    private HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 106, 33);
    /** Scroll position to come back to after a rename / move screen. */
    private double returnScroll = -1;
    private List<String> groupNames = List.of();
    private Rows list;
    private StringWidget summary;
    private StringWidget planLine;
    private boolean keepScroll;
    /** Which tab: the plan (groups and where they go) or Items (everything stored, to find one). Kept between visits. */
    private static boolean itemsTab;
    private static String search = "";

    public StorageScanScreen(@Nullable Screen parent) {
        super(Component.translatable("slopmatica.storage.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        SlopmaticaConfig c = SlopmaticaConfig.get();
        boolean custom = c.storageGrouping == StorageGrouping.CUSTOM;
        layout = new HeaderAndFooterLayout(this, itemsTab ? 104 : custom ? 154 : 130, 33);
        LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font));
        summary = header.addChild(new StringWidget(Math.min(width - 20, 520), 9, Component.empty(), font));
        planLine = header.addChild(new StringWidget(Math.min(width - 20, 520), 9, Component.empty(), font));
        LinearLayout tabs = header.addChild(LinearLayout.horizontal().spacing(4));
        Button planTab = tabs.addChild(Button.builder(Component.translatable("slopmatica.storage.tab.plan"), b -> {
            itemsTab = false;
            rebuildWidgets();
        }).width(120).build());
        Button itemTab = tabs.addChild(Button.builder(Component.translatable("slopmatica.storage.tab.items"), b -> {
            itemsTab = true;
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.tab.items.tooltip"))).width(120).build());
        (itemsTab ? itemTab : planTab).active = false; // The one you're on.
        if (StorageHighlight.INSTANCE.anyOn()) {
            tabs.addChild(Button.builder(Component.translatable(StorageHighlight.INSTANCE.puttingAway() ? "slopmatica.storage.stop_put_away" : "slopmatica.storage.stop_highlight"), b -> {
                StorageHighlight.INSTANCE.off();
                rebuildWidgets();
            }).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.stop_highlight.tooltip"))).width(120).build());
        }
        if (itemsTab) {
            net.minecraft.client.gui.components.EditBox box = header.addChild(new net.minecraft.client.gui.components.EditBox(font, 0, 0, 248, 20,
                Component.translatable("slopmatica.storage.search")));
            box.setHint(Component.translatable("slopmatica.storage.search").withColor(DETAIL_COLOR));
            box.setValue(search);
            box.setResponder(v -> {
                search = v;
                refresh();
            });
            setInitialFocus(box);
        }
        if (!itemsTab) {
            LinearLayout controls = header.addChild(LinearLayout.horizontal().spacing(8));
            controls.addChild(CycleButton.onOffBuilder(StorageScan.INSTANCE.on())
                .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.scanning.tooltip")))
                .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.scanning"), (b, v) -> StorageScan.INSTANCE.setOn(v)));
            controls.addChild(CycleButton.onOffBuilder(c.storageScanEnderChest)
                .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.ender.tooltip")))
                .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.ender"), (b, v) -> {
                    c.storageScanEnderChest = v;
                    c.save();
                    StorageScan.INSTANCE.changed();
                    refresh();
                }));
            controls.addChild(CycleButton.<StorageGrouping>builder(g -> Component.translatable("slopmatica.storage.group." + g.name().toLowerCase(Locale.ROOT)), c.storageGrouping)
                .withValues(StorageGrouping.values())
                .withTooltip(g -> Tooltip.create(Component.translatable("slopmatica.storage.group." + g.name().toLowerCase(Locale.ROOT) + ".tooltip")))
                .create(0, 0, 120, 20, Component.translatable("slopmatica.storage.group"), (b, v) -> {
                    c.storageGrouping = v;
                    c.save();
                    StorageScan.INSTANCE.changed();
                    rebuildWidgets(); // Custom has a row of its own.
                }));
            LinearLayout labels = header.addChild(LinearLayout.horizontal().spacing(8));
            labels.addChild(CycleButton.onOffBuilder(c.storageTitles)
                .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.titles.tooltip")))
                .create(0, 0, 150, 20, Component.translatable("slopmatica.storage.titles"), (b, v) -> {
                    c.storageTitles = v;
                    c.save();
                }));
            labels.addChild(CycleButton.onOffBuilder(c.storageFloatingLabels)
                .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.storage.floating.tooltip")))
                .create(0, 0, 150, 20, Component.translatable("slopmatica.storage.floating"), (b, v) -> {
                    c.storageFloatingLabels = v;
                    c.save();
                }));
            if (custom) {
                LinearLayout customRow = header.addChild(LinearLayout.horizontal().spacing(8));
                customRow.addChild(CycleButton.<StorageGrouping>builder(g -> Component.translatable("slopmatica.storage.group." + g.name().toLowerCase(Locale.ROOT)), c.storageCustomBase)
                    .withValues(StorageGrouping.USE, StorageGrouping.TYPE, StorageGrouping.MATERIAL, StorageGrouping.COLOR)
                    .withTooltip(g -> Tooltip.create(Component.translatable("slopmatica.storage.custom.base.tooltip")))
                    .create(0, 0, 150, 20, Component.translatable("slopmatica.storage.custom.base"), (b, v) -> {
                        com.sputnikboi.slopmatica.inventory.CustomGrouping.setBase(v);
                        refresh();
                    }));
                customRow.addChild(Button.builder(Component.translatable("slopmatica.storage.custom.reset"), b -> minecraft.gui.setScreen(new ConfirmScreen(yes -> {
                    if (yes) {
                        com.sputnikboi.slopmatica.inventory.CustomGrouping.reset();
                    }
                    minecraft.gui.setScreen(this);
                rebuildWidgets(); // Coming back only repositions: show what changed.
                }, Component.translatable("slopmatica.storage.custom.reset.confirm"), Component.translatable("slopmatica.storage.custom.reset.detail"))))
                    .tooltip(Tooltip.create(Component.translatable("slopmatica.storage.custom.reset.tooltip"))).width(150).build());
            }
        }
        list = layout.addToContents(new Rows(minecraft));

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        footer.addChild(Button.builder(Component.translatable("slopmatica.storage.clear"), b -> minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                StorageScan.INSTANCE.clear(minecraft);
            }
            minecraft.gui.setScreen(this);
            rebuildWidgets(); // Coming back only repositions: show what changed.
        }, Component.translatable("slopmatica.storage.clear.confirm"), Component.translatable("slopmatica.storage.clear.detail")))).width(130).build());
        if (!itemsTab) {
            footer.addChild(Button.builder(Component.translatable("slopmatica.storage.auto_assign"), b -> {
                StorageScan.INSTANCE.autoAssign(minecraft);
                keepScroll = true;
                refresh();
            }).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.auto_assign.tooltip"))).width(100).build());
        }
        boolean rescanning = !StorageScan.INSTANCE.rescanLeft().isEmpty();
        footer.addChild(Button.builder(Component.translatable(rescanning ? "slopmatica.storage.rescan.stop" : "slopmatica.storage.rescan"), b -> {
            if (rescanning) {
                StorageScan.INSTANCE.stopRescan();
            } else {
                StorageScan.INSTANCE.startRescan(minecraft);
            }
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.translatable("slopmatica.storage.rescan.tooltip"))).width(100).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(100).build());

        header.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(list);
        footer.visitWidgets(this::addRenderableWidget);
        refresh();
        repositionElements();
    }

    private void refresh() {
        List<Box> boxes = StorageScan.INSTANCE.boxes(minecraft);
        List<Total> all = StorageGroups.totals(boxes);
        List<Total> totals = all.stream().filter(t -> !StorageScan.INSTANCE.isRemoved(t.id())).toList();
        List<Total> removed = all.stream().filter(t -> StorageScan.INSTANCE.isRemoved(t.id())).toList();
        int slots = boxes.stream().mapToInt(Box::slots).sum();
        int used = boxes.stream().mapToInt(b -> b.items().values().stream().mapToInt(Integer::intValue).sum() > 0 ? 1 : 0).sum();
        int stacks = totals.stream().mapToInt(Total::stacks).sum();
        summary.setMessage(boxes.isEmpty()
            ? Component.translatable(StorageScan.INSTANCE.on() ? "slopmatica.storage.empty_on" : "slopmatica.storage.empty_off").withColor(DETAIL_COLOR)
            : Component.translatable("slopmatica.storage.summary", boxes.size(), totals.size(), stacks, slots, boxes.size() - used).withColor(DETAIL_COLOR));

        if (itemsTab) {
            String q = search.trim().toLowerCase(Locale.ROOT);
            List<Row> rows = new ArrayList<>();
            totals.stream()
                .filter(t -> q.isEmpty() || new ItemStack(t.item()).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q) || t.id().contains(q))
                .sorted(java.util.Comparator.comparing((Total t) -> new ItemStack(t.item()).getHoverName().getString().toLowerCase(Locale.ROOT)))
                .forEach(t -> rows.add(new FindRow(t)));
            planLine.setMessage(Component.translatable("slopmatica.storage.find.hint", rows.size()).withColor(DETAIL_COLOR));
            double scroll = list.scrollAmount();
            list.replaceEntries(rows);
            list.setScrollAmount(keepScroll ? scroll : returnScroll >= 0 ? returnScroll : 0);
            keepScroll = false;
            returnScroll = -1;
            layout.arrangeElements();
            return;
        }
        StorageScan.Plan plan = StorageScan.INSTANCE.plan(minecraft);
        // Where each group goes: the marked containers holding a piece of it.
        Map<Integer, List<String>> placed = new HashMap<>();
        Map<String, Box> byKey = new HashMap<>();
        plan.bins().forEach(b -> byKey.put(b.key(), b));
        plan.result().bins().forEach((key, pieces) -> pieces.forEach(p -> {
            Box b = byKey.get(key);
            String where = b == null || b.pos() == null ? key : b.pos().get(0) + " " + b.pos().get(1) + " " + b.pos().get(2);
            placed.computeIfAbsent(p.group(), k -> new ArrayList<>()).add(where + (p.parts() > 1 ? "  (" + p.part() + "/" + p.parts() + ")" : ""));
        }));
        int needMore = plan.result().unplaced().stream().mapToInt(g -> (StoragePlan.withRoom(plan.groups().get(g).stacks()) + CHEST_SLOTS - 1) / CHEST_SLOTS).sum();
        if (plan.bins().isEmpty()) {
            planLine.setMessage(Component.translatable("slopmatica.storage.plan.none").withColor(DETAIL_COLOR));
        } else if (!plan.result().unplaced().isEmpty() && !plan.result().spare().isEmpty()) {
            planLine.setMessage(Component.translatable("slopmatica.storage.plan.unassigned", plan.bins().size(), plan.result().unplaced().size()).withColor(0xFFFFC040));
        } else if (needMore > 0) {
            planLine.setMessage(Component.translatable("slopmatica.storage.plan.short", plan.bins().size(), needMore).withColor(0xFFFF8060));
        } else if (!plan.outgrown().isEmpty()) {
            planLine.setMessage(Component.translatable("slopmatica.storage.plan.outgrown", plan.bins().size(), plan.outgrown().size()).withColor(0xFFFF8060));
        } else {
            planLine.setMessage(Component.translatable("slopmatica.storage.plan.ok", plan.bins().size(), plan.result().spare().size()).withColor(0xFF60D070));
        }

        List<Row> rows = new ArrayList<>();
        List<Group> groups = plan.groups();
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            rows.add(new HeaderRow(g, plan.bins().isEmpty() ? null : placed.getOrDefault(i, List.of()), plan.outgrown().contains(i)));
            g.items().forEach(t -> rows.add(new ItemRow(t)));
        }
        if (!removed.isEmpty()) {
            rows.add(new RemovedHeader(removed.size()));
            removed.forEach(t -> rows.add(new ItemRow(t)));
        }
        groupNames = groups.stream().map(g -> g.name().getString()).toList();
        double scroll = list.scrollAmount();
        list.replaceEntries(rows);
        list.setScrollAmount(keepScroll ? scroll : returnScroll >= 0 ? returnScroll : 0);
        keepScroll = false;
        returnScroll = -1;
        layout.arrangeElements();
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

    /** Back from renaming a group or moving an item: show the new grouping, where the list was. */
    void edited() {
        rebuildWidgets();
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
        /** The marked containers it goes in (empty: no room), or null when nothing is marked. */
        private final @Nullable List<String> placed;
        /** Grown past the room the layout gave it. */
        private final boolean outgrown;

        HeaderRow(Group group, @Nullable List<String> placed, boolean outgrown) {
            this.group = group;
            this.placed = placed;
            this.outgrown = outgrown;
            int stacks = group.stacks();
            int chests = (StoragePlan.withRoom(stacks) + CHEST_SLOTS - 1) / CHEST_SLOTS; // With room to grow.
            this.detail = Component.translatable("slopmatica.storage.group_detail",
                Component.translatable(stacks == 1 ? "slopmatica.storage.stack" : "slopmatica.storage.stacks", stacks),
                Component.translatable(chests == 1 ? "slopmatica.storage.chest" : "slopmatica.storage.chests", chests),
                Component.translatable(group.boxes() == 1 ? "slopmatica.storage.box" : "slopmatica.storage.boxes", group.boxes())).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int y = getContentYMiddle() - 4;
            boolean lit = StorageHighlight.INSTANCE.isOn(group.id());
            boolean onButton = hovered && mouseX >= getContentRight() - 14;
            graphics.text(font, group.name(), getContentX() + 2, y, placed != null && placed.isEmpty() || outgrown ? 0xFFFF8060 : GROUP_COLOR);
            graphics.text(font, detail, getContentRight() - 18 - font.width(detail), y, DETAIL_COLOR);
            // Highlight toggle: lit while this group is picked out in the world.
            graphics.text(font, lit ? "◉" : "◎", getContentRight() - 11, y, lit ? StorageHighlight.SOURCE : onButton ? 0xFFFFFFFF : REMOVED_COLOR);
            if (onButton) {
                graphics.setTooltipForNextFrame(font, List.of(
                    Component.translatable(lit ? "slopmatica.storage.highlight.off" : "slopmatica.storage.highlight.on", group.name()),
                    Component.translatable("slopmatica.storage.highlight.tooltip").withColor(DETAIL_COLOR)), Optional.empty(), mouseX, mouseY);
            } else if (hovered) {
                List<Component> lines = new ArrayList<>();
                if (placed != null) {
                    lines.add(Component.translatable(placed.isEmpty() ? "slopmatica.storage.goes.none" : "slopmatica.storage.goes"));
                    placed.forEach(w -> lines.add(Component.literal(w).withColor(DETAIL_COLOR)));
                    if (outgrown) {
                        lines.add(Component.translatable("slopmatica.storage.goes.outgrown").withColor(0xFFFF8060));
                    }
                }
                lines.add(Component.translatable("slopmatica.storage.edit.rename_tip").withColor(0xFF70B0FF));
                graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            }
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && event.x() >= getContentRight() - 14) {
                StorageHighlight.INSTANCE.toggle(group.id());
                returnScroll = list.scrollAmount();
                minecraft.execute(StorageScanScreen.this::rebuildWidgets); // The Stop button comes and goes.
                return true;
            }
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                returnScroll = list.scrollAmount();
                minecraft.gui.setScreen(StorageGroupEditScreen.rename(StorageScanScreen.this, group));
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override
        public Component getNarration() {
            return Component.literal(group.name().getString() + ", " + detail);
        }
    }

    private class RemovedHeader extends Row {
        private final String text;

        RemovedHeader(int n) {
            this.text = Component.translatable("slopmatica.storage.removed", n).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            graphics.text(font, text, getContentX() + 2, getContentYMiddle() - 4, REMOVED_COLOR);
        }

        @Override
        public Component getNarration() {
            return Component.literal(text);
        }
    }

    private class ItemRow extends Row {
        private final Total total;
        private final ItemStack stack;
        private final String detail;
        private final boolean removed;

        ItemRow(Total total) {
            this.total = total;
            this.removed = StorageScan.INSTANCE.isRemoved(total.id());
            this.stack = new ItemStack(total.item());
            this.detail = amount(total.count()) + "   " + Component.translatable("slopmatica.storage.in_boxes", total.boxes().size()).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int x = getContentX() + 12;
            int y = getContentYMiddle();
            graphics.item(stack, x, y - 8);
            int right = getContentRight() - 18; // Room for the remove / put back button.
            graphics.text(font, detail, right - font.width(detail), y - 4, DETAIL_COLOR);
            int nameWidth = right - font.width(detail) - 12 - (x + 22);
            graphics.text(font, font.plainSubstrByWidth(stack.getHoverName().getString(), Math.max(nameWidth, 20)), x + 22, y - 4, removed ? REMOVED_COLOR : -1);
            boolean onButton = hovered && mouseX >= getContentRight() - 14;
            if (hovered || removed) {
                String mark = removed ? "↺" : "✖";
                graphics.text(font, mark, getContentRight() - 10, y - 4, onButton ? (removed ? 0xFF60D070 : 0xFFFF6060) : REMOVED_COLOR);
            }
            if (onButton) {
                graphics.setTooltipForNextFrame(Component.translatable(removed ? "slopmatica.storage.restore" : "slopmatica.storage.remove"), mouseX, mouseY);
            } else if (hovered) {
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
                if (!removed) {
                    lines.add(Component.translatable("slopmatica.storage.edit.move_tip").withColor(0xFF70B0FF));
                }
                graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            }
        }

        /** ✖ (or right click) takes the item out of the scan; ↺ (or right click) puts it back. */
        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT
                || event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && event.x() >= getContentRight() - 14) {
                StorageScan.INSTANCE.toggleRemoved(total.id());
                keepScroll = true;
                refresh();
                return true;
            }
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && !removed) {
                returnScroll = list.scrollAmount();
                minecraft.gui.setScreen(StorageGroupEditScreen.move(StorageScanScreen.this, total, groupNames));
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override
        public Component getNarration() {
            return Component.literal(stack.getHoverName().getString() + ", " + detail);
        }
    }

    /** Items tab: one stored item; click to outline the containers holding it (click again to stop). */
    private class FindRow extends Row {
        private final Total total;
        private final ItemStack stack;
        private final String detail;

        FindRow(Total total) {
            this.total = total;
            this.stack = new ItemStack(total.item());
            this.detail = amount(total.count()) + "   " + Component.translatable("slopmatica.storage.in_boxes", total.boxes().size()).getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int x = getContentX() + 4;
            int y = getContentYMiddle();
            boolean lit = StorageHighlight.INSTANCE.isItemOn(total.id());
            graphics.item(stack, x, y - 8);
            int right = getContentRight() - 18;
            graphics.text(font, detail, right - font.width(detail), y - 4, DETAIL_COLOR);
            int nameWidth = right - font.width(detail) - 12 - (x + 22);
            graphics.text(font, font.plainSubstrByWidth(stack.getHoverName().getString(), Math.max(nameWidth, 20)), x + 22, y - 4, lit ? StorageHighlight.SOURCE : -1);
            graphics.text(font, lit ? "◉" : "◎", getContentRight() - 11, y - 4, lit ? StorageHighlight.SOURCE : hovered ? 0xFFFFFFFF : REMOVED_COLOR);
            if (hovered) {
                List<Component> lines = new ArrayList<>();
                lines.add(stack.getHoverName());
                int shown = 0;
                for (Box b : total.boxes()) {
                    if (shown++ == 10) {
                        lines.add(Component.translatable("slopmatica.storage.more", total.boxes().size() - 10).withColor(DETAIL_COLOR));
                        break;
                    }
                    String where = b.pos() == null ? "" : b.pos().get(0) + " " + b.pos().get(1) + " " + b.pos().get(2) + "  ";
                    lines.add(Component.literal(where + b.label() + "  ×" + b.items().get(total.id())).withColor(DETAIL_COLOR));
                }
                lines.add(Component.translatable(lit ? "slopmatica.storage.find.off" : "slopmatica.storage.find.on").withColor(0xFF70B0FF));
                graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            }
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                StorageHighlight.INSTANCE.toggleItem(total.id());
                returnScroll = list.scrollAmount();
                minecraft.execute(StorageScanScreen.this::rebuildWidgets); // The Stop button comes and goes.
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override
        public Component getNarration() {
            return Component.literal(stack.getHoverName().getString() + ", " + detail);
        }
    }
}
