package com.sputnikboi.slopmatica.gui;

import com.sputnikboi.slopmatica.build.Clipboard;
import com.sputnikboi.slopmatica.build.Selection;
import com.sputnikboi.slopmatica.placement.Placement;
import com.sputnikboi.slopmatica.spawn.SpawnCheck;
import com.sputnikboi.slopmatica.SlopmaticaVersion;
import com.sputnikboi.slopmatica.online.Online;
import java.net.URI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import com.sputnikboi.slopmatica.placement.PlacementManager;
import com.sputnikboi.slopmatica.render.HologramRenderer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The hub: load, manage placements, options. Opened with the menu key (M by default). */
public class SlopmaticaMenuScreen extends Screen {
    private static final int BUTTON_WIDTH = 200;

    private final @Nullable Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);

    public SlopmaticaMenuScreen(@Nullable Screen parent) {
        super(Component.translatable("slopmatica.menu.title"));
        this.parent = parent;
    }

    private static final Identifier ICON = Identifier.fromNamespaceAndPath("slopmatica", "icon.png");
    private static final int CREDITS_WIDTH = 90;
    private LinearLayout column;
    private @Nullable Button updateButton;
    /** Asks the server for a newer release right away. */
    private @Nullable Button checkButton;
    /** What the last check found, shown under the status for a few seconds. */
    private static @Nullable Component checkResult;
    private static long checkResultUntil;
    private static boolean checking;
    private Button creditsButton;
    private @Nullable Button reportButton;

    private boolean shownBefore;

    /** 26.3 keeps a screen's widgets when you come back to it: rebuild, so counts and labels are current. */
    @Override
    public void added() {
        super.added();
        if (shownBefore) {
            rebuildWidgets();
        }
        shownBefore = true;
    }

    @Override
    protected void init() {
        Online.checkUpdates();
        layout.addTitleHeader(title, font);
        boolean low = height < 300; // 1080p at the largest scale: 270.
        column = layout.addToContents(LinearLayout.vertical().spacing(low ? 4 : 8));
        column.defaultCellSetting().alignHorizontallyCenter();

        LinearLayout top = low ? column.addChild(LinearLayout.horizontal().spacing(4)) : column;
        int topWidth = low ? (BUTTON_WIDTH - 4) / 2 : BUTTON_WIDTH;
        top.addChild(Button.builder(Component.translatable("slopmatica.menu.load"), b -> minecraft.gui.setScreen(new SchematicBrowserScreen(this)))
            .width(topWidth).build());
        int loaded = PlacementManager.INSTANCE.placements().size();
        top.addChild(Button.builder(Component.translatable(low ? "slopmatica.menu.placements.short" : "slopmatica.menu.placements", loaded), b -> minecraft.gui.setScreen(new PlacementsScreen(this)))
            .width(topWidth).build());
        Placement active = PlacementManager.INSTANCE.selected().orElse(null);
        boolean planOn = com.sputnikboi.slopmatica.plan.InventoryPlanner.INSTANCE.plan() != null;
        int half = (BUTTON_WIDTH - 4 - (planOn ? 24 : 0)) / 2; // Room for the plan's ✖ when it's on.
        LinearLayout materialRow = column.addChild(LinearLayout.horizontal().spacing(4));
        Button materials = materialRow.addChild(Button.builder(
            active == null ? Component.translatable("slopmatica.menu.materials.none") : Component.translatable("slopmatica.menu.materials"),
            b -> minecraft.gui.setScreen(new MaterialListScreen(this, active))
        ).width(half).build());
        materials.active = active != null;
        Button plan = materialRow.addChild(Button.builder(Component.translatable(planOn ? "slopmatica.menu.plan.short" : "slopmatica.menu.plan"), b -> minecraft.gui.setScreen(new InventoryPlanScreen(this)))
            .width(BUTTON_WIDTH - 4 - (planOn ? 24 : 0) - half).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.plan.tooltip"))).build());
        plan.active = loaded > 0; // The planner uses every shown build, not just the selected one.
        if (planOn) {
            // One click: the plan off, ghost items and all.
            materialRow.addChild(Button.builder(Component.literal("✖"), b -> {
                com.sputnikboi.slopmatica.plan.InventoryPlanner.INSTANCE.turnOff();
                rebuildWidgets();
            }).width(20).tooltip(Tooltip.create(Component.translatable("slopmatica.plan.turn_off.tooltip"))).build());
        }
        // Opened from the title screen there's no world: what works on one is greyed out.
        boolean inWorld = minecraft.level != null;
        LinearLayout copyRow = column.addChild(LinearLayout.horizontal().spacing(4));
        copyRow.addChild(Button.builder(Component.translatable("slopmatica.menu.copy"), b -> {
            onClose();
            Clipboard.INSTANCE.copy(minecraft);
        }).width((BUTTON_WIDTH - 8) / 3).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.copy.tooltip"))).build()).active = inWorld;
        copyRow.addChild(Button.builder(Component.translatable("slopmatica.menu.paste"), b -> {
            onClose();
            Clipboard.INSTANCE.paste(minecraft);
        }).width((BUTTON_WIDTH - 8) / 3).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.paste.tooltip"))).build()).active = inWorld;
        copyRow.addChild(Button.builder(Component.translatable("slopmatica.menu.clear_selection"), b -> {
            com.sputnikboi.slopmatica.view.UndoStack.INSTANCE.saveSelection();
            Selection.INSTANCE.clear();
        })
            .width(BUTTON_WIDTH - 8 - 2 * ((BUTTON_WIDTH - 8) / 3)).build()).active = inWorld;
        column.addChild(Button.builder(Component.translatable(com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.on() ? "slopmatica.menu.storage.on" : "slopmatica.menu.storage"),
                b -> minecraft.gui.setScreen(new StorageScanScreen(this)))
            .width(BUTTON_WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.storage.tooltip"))).build()).active = inWorld;
        if (Online.available()) {
            LinearLayout cloudRow = column.addChild(LinearLayout.horizontal().spacing(4));
            cloudRow.addChild(Button.builder(Component.translatable("slopmatica.menu.cloud"), b -> minecraft.gui.setScreen(Online.cloudScreen(this)))
                .width((BUTTON_WIDTH - 4) / 2).build());
            cloudRow.addChild(Button.builder(Component.translatable("slopmatica.menu.board"), b -> minecraft.gui.setScreen(Online.boardBrowser(this)))
                .width((BUTTON_WIDTH - 4) / 2).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.board.tooltip"))).build());
            if (Online.fruitbowlPackOffered()) {
                column.addChild(Button.builder(Component.translatable("slopmatica.menu.fruitbowl_pack"), b -> minecraft.gui.setScreen(Online.fruitbowlPack(this)))
                    .width(BUTTON_WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.fruitbowl_pack.tooltip"))).build());
            }
        }
        LinearLayout optionsRow = column.addChild(LinearLayout.horizontal().spacing(4));
        optionsRow.addChild(Button.builder(Component.translatable("slopmatica.menu.options"), b -> minecraft.gui.setScreen(new SlopmaticaOptionsScreen(this)))
            .width((BUTTON_WIDTH - 4) / 2).build());
        optionsRow.addChild(Button.builder(Component.translatable("slopmatica.reload_outlines"), b -> com.sputnikboi.slopmatica.render.ReloadOutlines.run())
            .width((BUTTON_WIDTH - 4) / 2).tooltip(Tooltip.create(Component.translatable("slopmatica.reload_outlines.tooltip"))).build()).active = inWorld;
        LinearLayout toggleRow = column.addChild(LinearLayout.horizontal().spacing(4));
        toggleRow.addChild(Button.builder(hologramLabel(), b -> {
            HologramRenderer.INSTANCE.setHidden(!HologramRenderer.INSTANCE.hidden());
            b.setMessage(hologramLabel());
        }).width((BUTTON_WIDTH - 4) / 2).build());
        toggleRow.addChild(Button.builder(spawnLabel(), b -> {
            SpawnCheck.INSTANCE.toggle(minecraft);
            b.setMessage(spawnLabel());
        }).width((BUTTON_WIDTH - 4) / 2).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.spawn.tooltip"))).build()).active = inWorld;
        column.addChild(new StringWidget(Component.translatable("slopmatica.menu.keybinds_hint").withColor(0xFFA0A0A0), font));

        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(BUTTON_WIDTH).build());
        layout.visitWidgets(this::addRenderableWidget);

        // Bottom right: credits, linking to the website's feedback page.
        reportButton = Online.available() ? addRenderableWidget(Button.builder(Component.translatable("slopmatica.menu.report"), b -> minecraft.gui.setScreen(Online.bugReport(this)))
            .width(CREDITS_WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.menu.report.tooltip"))).build()) : null;
        // The local edition has no website to give feedback on: credits link to the source instead.
        String creditsUrl = !Online.available() ? Online.websiteUrl() : Online.websiteUrl() + "/feedback?mod="
            + java.net.URLEncoder.encode(SlopmaticaVersion.get(), java.nio.charset.StandardCharsets.UTF_8)
            + "&mc=" + java.net.URLEncoder.encode(net.minecraft.SharedConstants.getCurrentVersion().name(), java.nio.charset.StandardCharsets.UTF_8);
        creditsButton = addRenderableWidget(Button.builder(Component.translatable("slopmatica.menu.credits"),
            b -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(creditsUrl)))
            .tooltip(Tooltip.create(Component.translatable("slopmatica.menu.credits.tooltip"))).width(CREDITS_WIDTH).build());
        // Top right, beside the version: a download icon when a newer release exists.
        updateButton = Online.available() ? addRenderableWidget(Button.builder(Component.literal("⬇"), b -> Online.installUpdate()).width(20).build()) : null;
        checkButton = Online.available() ? addRenderableWidget(Button.builder(Component.literal("⟳"), b -> checkNow()).width(20)
            .tooltip(Tooltip.create(Component.translatable("slopmatica.menu.check_updates.tooltip"))).build()) : null;
        repositionElements();
    }

    /** A dark see-through panel behind the buttons, so they read well over any world. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        if (column != null) {
            int pad = height < 300 ? 3 : 10;
            graphics.fill(column.getX() - pad, column.getY() - pad, column.getX() + column.getWidth() + pad, column.getY() + column.getHeight() + pad, 0x90000000);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, width / 2 - font.width(title) / 2 - 22, 6, 0, 0, 18, 18, 128, 128, 128, 128);

        // Status, top right: version (+ update), server reachable, cloud account.
        int right = width - 6;
        String update = Online.updateVersion();
        if (updateButton != null) {
            com.sputnikboi.slopmatica.mc.Mc.setVisible(updateButton, update != null);
            updateButton.active = update != null && !Online.updatePending();
            updateButton.setTooltip(update == null ? null : Tooltip.create(Component.translatable(
                Online.updatePending() ? "slopmatica.menu.update_pending" : "slopmatica.menu.update", update)));
        }
        if (checkButton != null) {
            checkButton.active = !checking;
            checkButton.setPosition(width - (update != null ? 48 : 26), 2);
        }
        String version = "Slopmatica " + SlopmaticaVersion.get();
        int versionRight = right - (update != null ? 24 : 0) - (checkButton != null ? 24 : 0);
        graphics.text(font, version, versionRight - font.width(version), 8, 0xFFE0E0E0);

        Component status = switch (Online.connection()) {
            case "online" -> Component.translatable("slopmatica.menu.online").withColor(0xFF55DD55);
            case "offline" -> Component.translatable("slopmatica.menu.offline").withColor(0xFFFF6060);
            case "local" -> Component.translatable("slopmatica.menu.local").withColor(0xFFA0A0A0);
            default -> Component.translatable("slopmatica.menu.checking").withColor(0xFFA0A0A0);
        };
        graphics.text(font, status, right - font.width(status), 20, -1);
        if (Online.available()) {
            Component cloud = Online.loggedIn()
                ? Component.translatable("slopmatica.menu.linked", Online.accountName()).withColor(0xFF55CCFF)
                : Component.translatable("slopmatica.menu.not_linked").withColor(0xFFA0A0A0);
            graphics.text(font, cloud, right - font.width(cloud), 32, -1);
        }
        Component found = checking ? Component.translatable("slopmatica.menu.check_updates.checking").withColor(0xFFA0A0A0)
            : checkResult != null && net.minecraft.util.Util.getMillis() < checkResultUntil ? checkResult : null;
        if (found != null) {
            graphics.text(font, found, right - font.width(found), 44, -1);
        }
    }

    private static Component spawnLabel() {
        return Component.translatable(SpawnCheck.INSTANCE.active() ? "slopmatica.menu.spawn.on" : "slopmatica.menu.spawn.off");
    }

    private static Component hologramLabel() {
        return Component.translatable(HologramRenderer.INSTANCE.hidden() ? "slopmatica.menu.hologram_hidden" : "slopmatica.menu.hologram_shown");
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        if (creditsButton != null) {
            creditsButton.setPosition(width - CREDITS_WIDTH - 6, height - 26);
            if (reportButton != null) {
                reportButton.setPosition(width - CREDITS_WIDTH - 6, height - 50);
            }
        }
        if (updateButton != null) {
            updateButton.setPosition(width - 26, 2);
            updateButton.setHeight(16);
        }
        if (checkButton != null) {
            checkButton.setHeight(16);
        }
    }

    /** The ⟳ button: ask now, then say what came of it. */
    private void checkNow() {
        checking = true;
        Online.checkUpdatesNow(() -> {
            checking = false;
            String update = Online.updateVersion();
            checkResult = !"online".equals(Online.connection())
                ? Component.translatable("slopmatica.menu.check_updates.offline").withColor(0xFFFF6060)
                : update != null
                    ? Component.translatable("slopmatica.menu.check_updates.found", update).withColor(0xFF55DD55)
                    : Component.translatable("slopmatica.menu.check_updates.latest", SlopmaticaVersion.get()).withColor(0xFF55DD55);
            checkResultUntil = net.minecraft.util.Util.getMillis() + 8000;
        });
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** init() adds everything to the layout again, so empty it first (or every rebuild stacks another copy). */
    @Override
    protected void rebuildWidgets() {
        layout.removeChildren();
        super.rebuildWidgets();
    }
}
