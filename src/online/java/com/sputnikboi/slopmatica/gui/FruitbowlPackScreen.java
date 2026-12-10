package com.sputnikboi.slopmatica.gui;

import com.sputnikboi.slopmatica.cloud.CloudSync;
import com.sputnikboi.slopmatica.cloud.FruitbowlPack;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.pack.PackFiles;
import java.net.URI;
import java.util.Locale;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Fruitbowl resource pack for Fruitbowl members: what's installed, what's out, one button to get
 * or update it, and auto-update. See {@link FruitbowlPack}.
 */
public class FruitbowlPackScreen extends Screen {
    private static final int WIDTH = 260;
    private static final int DETAIL_COLOR = 0xFFA0A0A0;
    private final @Nullable Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    /** What the widgets were built for; rebuilt when it changes. */
    private String shownState = "";

    public FruitbowlPackScreen(@Nullable Screen parent) {
        super(Component.translatable("slopmatica.fruitbowl_pack.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        FruitbowlPack pack = FruitbowlPack.INSTANCE;
        if (shownState.isEmpty() && pack.access() != FruitbowlPack.Access.LOGGED_OUT && !pack.checking()) {
            pack.check(null); // Fresh news on every visit.
        }
        shownState = state();
        layout.addTitleHeader(title, font);
        LinearLayout column = layout.addToContents(LinearLayout.vertical().spacing(6));
        column.defaultCellSetting().alignHorizontallyCenter();

        FruitbowlPack.Access access = pack.access();
        if (access == FruitbowlPack.Access.LOGGED_OUT) {
            line(column, Component.translatable("slopmatica.fruitbowl_pack.login"), 0xFFFFFFFF);
            column.addChild(Button.builder(Component.translatable("slopmatica.menu.cloud"), b -> minecraft.gui.setScreen(new CloudScreen(this)))
                .width(WIDTH).build());
        } else if (access == FruitbowlPack.Access.NOT_MEMBER) {
            line(column, Component.translatable("slopmatica.fruitbowl_pack.members_only"), 0xFFFFFFFF);
            String apply = CloudSync.INSTANCE.applyUrl();
            if (apply != null) {
                column.addChild(Button.builder(Component.translatable("slopmatica.cloud.apply"), b -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(apply)))
                    .width(WIDTH).build());
            }
        } else if (access == FruitbowlPack.Access.UNKNOWN || (pack.latest() == null && pack.checking())) {
            line(column, Component.translatable("slopmatica.fruitbowl_pack.checking"), DETAIL_COLOR);
        } else {
            members(column, pack);
        }

        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(200).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
    }

    private void members(LinearLayout column, FruitbowlPack pack) {
        FruitbowlPack.Info latest = pack.latest();
        String installed = FruitbowlPack.installed();
        String enabled = FruitbowlPack.enabled();
        if (latest != null) {
            line(column, Component.translatable("slopmatica.fruitbowl_pack.latest", latest.version(), latest.models()), 0xFFFFFFFF);
        }
        line(column, installed == null ? Component.translatable("slopmatica.fruitbowl_pack.none")
            : enabled != null ? Component.translatable("slopmatica.fruitbowl_pack.on", enabled)
            : Component.translatable("slopmatica.fruitbowl_pack.off", installed), DETAIL_COLOR);
        if (pack.error() != null) {
            line(column, Component.literal(pack.error()), 0xFFFF7070);
        }

        Button main;
        if (pack.downloading()) {
            double p = pack.progress();
            main = Button.builder(Component.translatable("slopmatica.fruitbowl_pack.downloading",
                p < 0 ? "" : String.format(Locale.ROOT, " %d%%", Math.round(p * 100))), b -> { }).width(WIDTH).build();
            main.active = false;
        } else if (pack.waiting() != null) {
            String w = pack.waiting();
            main = Button.builder(Component.translatable("slopmatica.fruitbowl_pack.apply", w), b -> pack.apply(w, true))
                .width(WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.fruitbowl_pack.reload_tooltip"))).build();
        } else if (latest != null && pack.updateAvailable()) {
            main = Button.builder(Component.translatable(installed == null ? "slopmatica.fruitbowl_pack.get" : "slopmatica.fruitbowl_pack.update", latest.version()),
                b -> pack.download(latest, true)).width(WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.fruitbowl_pack.reload_tooltip"))).build();
        } else if (installed != null && (enabled == null || PackFiles.newer(installed, enabled))) {
            main = Button.builder(Component.translatable("slopmatica.fruitbowl_pack.enable", installed), b -> pack.apply(installed, true))
                .width(WIDTH).tooltip(Tooltip.create(Component.translatable("slopmatica.fruitbowl_pack.reload_tooltip"))).build();
        } else {
            main = Button.builder(Component.translatable("slopmatica.fruitbowl_pack.up_to_date"), b -> { }).width(WIDTH).build();
            main.active = false;
        }
        column.addChild(main);

        column.addChild(CycleButton.onOffBuilder(SlopmaticaConfig.get().fruitbowlPackAutoUpdate)
            .withTooltip(v -> Tooltip.create(Component.translatable("slopmatica.fruitbowl_pack.auto.tooltip")))
            .create(0, 0, WIDTH, 20, Component.translatable("slopmatica.fruitbowl_pack.auto"), (b, v) -> {
                SlopmaticaConfig.get().fruitbowlPackAutoUpdate = v;
                SlopmaticaConfig.get().save();
                if (v) {
                    pack.check(null); // Catch up now rather than in half an hour.
                }
            }));
        LinearLayout row = column.addChild(LinearLayout.horizontal().spacing(6));
        row.addChild(Button.builder(Component.translatable("slopmatica.fruitbowl_pack.page"),
            b -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(latest != null ? latest.page() : FruitbowlPack.site() + "/pack")))
            .width((WIDTH - 6) / 2).build());
        row.addChild(Button.builder(Component.translatable("slopmatica.fruitbowl_pack.check"), b -> pack.check(null))
            .width(WIDTH - 6 - (WIDTH - 6) / 2).build()).active = !pack.checking();
    }

    private void line(LinearLayout column, Component text, int color) {
        column.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(text.copy().withColor(color), font).setMaxWidth(WIDTH).setCentered(true));
    }

    /** Everything the screen shows, so it can rebuild when any of it changes. */
    private String state() {
        FruitbowlPack pack = FruitbowlPack.INSTANCE;
        FruitbowlPack.Info latest = pack.latest();
        double p = pack.progress();
        return pack.access() + "|" + (latest == null ? "" : latest.version()) + "|" + pack.checking()
            + "|" + pack.downloading() + "|" + (p < 0 ? -1 : Math.round(p * 100)) + "|" + pack.waiting() + "|" + pack.error()
            + "|" + FruitbowlPack.installed() + "|" + FruitbowlPack.enabled();
    }

    @Override
    public void tick() {
        if (!state().equals(shownState)) {
            rebuildWidgets();
        }
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
