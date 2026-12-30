package com.sputnikboi.slopmatica.dev;

import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.gui.MaterialListScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaKeyBindsScreen;
import com.sputnikboi.slopmatica.gui.PlacementsScreen;
import com.sputnikboi.slopmatica.placement.PlacementManager;
import com.sputnikboi.slopmatica.view.PlacementView;
import com.sputnikboi.slopmatica.gui.SchematicBrowserScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaMenuScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaOptionsScreen;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Scripted client for headless testing. Inert unless {@code -Dslopmatica.dev.script=<file>} is set.
 * One step per line, run once the player is in a world:
 * {@code wait <ticks>}, {@code /<command>} (client or server), {@code hud}, {@code shot <name>},
 * {@code screen <menu|browser|placements|options|keybinds|none>}, {@code type <text>},
 * {@code key <tab|down|enter>}, {@code click <x> <y>}, {@code scroll <amount>} (all go to the open screen), {@code press <mapping>} (one click of a
 * key mapping, e.g. {@code key.slopmatica.placement_view} or {@code key.attack}), {@code down <mapping>}
 * / {@code up <mapping>} (hold and release), {@code bind <mapping> <key.keyboard.o>}, {@code look <dx> <dy>} (mouse movement), {@code quit}.
 */
public final class DevHarness {
    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica/dev");

    private final List<String> steps;
    /** A {@code #title} line runs the script from the title screen instead of waiting for a world. */
    private final boolean title;
    private int next;
    private int waitTicks;

    private DevHarness(List<String> steps) {
        this.steps = steps;
        this.title = steps.stream().anyMatch(s -> s.trim().equals("#title"));
    }

    public static void install() {
        String script = System.getProperty("slopmatica.dev.script");
        if (script == null) {
            return;
        }
        try {
            DevHarness harness = new DevHarness(Files.readAllLines(Path.of(script)));
            ClientTickEvents.END_CLIENT_TICK.register(harness::tick);
            LOGGER.info("Dev harness running {}", script);
        } catch (IOException e) {
            LOGGER.error("Could not read dev script {}", script, e);
        }
    }

    /** A screen's widgets, those inside lists included. */
    private static List<net.minecraft.client.gui.components.events.GuiEventListener> allChildren(net.minecraft.client.gui.components.events.ContainerEventHandler parent) {
        List<net.minecraft.client.gui.components.events.GuiEventListener> out = new java.util.ArrayList<>();
        for (var child : parent.children()) {
            out.add(child);
            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) {
                out.addAll(allChildren(c));
            }
        }
        return out;
    }

    private void tick(Minecraft mc) {
        if (!title && (mc.player == null || mc.level == null)) {
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        while (next < steps.size()) {
            String step = steps.get(next++).trim();
            if (step.isEmpty() || step.startsWith("#")) {
                continue;
            }
            LOGGER.info("dev> {}", step);
            if (step.startsWith("wait ")) {
                waitTicks = Integer.parseInt(step.substring(5).trim());
            } else if (step.startsWith("/") && mc.player != null) {
                mc.player.connection.sendCommand(step.substring(1));
            } else if (step.equals("hud")) {
                mc.gui.hud.toggle();
            } else if (step.startsWith("shot ")) {
                String name = step.substring(5).trim() + ".png";
                Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> LOGGER.info("dev shot {}: {}", name, msg.getString()));
            } else if (step.startsWith("screen ")) {
                mc.gui.setScreen(switch (step.substring(7).trim()) {
                    case "menu" -> new SlopmaticaMenuScreen(null);
                    case "browser" -> new SchematicBrowserScreen(null, false);
                    case "vanilla" -> SchematicBrowserScreen.vanilla(null);
                    case "cloud-browser" -> new SchematicBrowserScreen(null, true);
                    case "placements" -> new PlacementsScreen(null);
                    case "options" -> new SlopmaticaOptionsScreen(null);
                    case "cloud" -> com.sputnikboi.slopmatica.online.Online.cloudScreen(null);
                    case "slopkeys" -> new SlopmaticaKeyBindsScreen(null);
                    case "color" -> new com.sputnikboi.slopmatica.gui.ColorPickerScreen(null, com.sputnikboi.slopmatica.verify.BlockStatus.MISSING);
                    case "action-keys" -> new com.sputnikboi.slopmatica.gui.ActionKeysScreen(null);
                    case "seltools" -> new com.sputnikboi.slopmatica.gui.SelectionToolsScreen(null);
                    case "quickedit" -> new com.sputnikboi.slopmatica.gui.QuickMenuEditScreen(null, false);
                    case "pause" -> new net.minecraft.client.gui.screens.PauseScreen(true);
                    case "savesel" -> new com.sputnikboi.slopmatica.gui.SaveSelectionScreen(null);
                    case "info" -> new com.sputnikboi.slopmatica.gui.SchematicInfoScreen(null, PlacementManager.INSTANCE.selected().orElseThrow().schematic().source(), PlacementManager.INSTANCE.selected().orElseThrow());
                    case "controls-keys" -> new com.sputnikboi.slopmatica.gui.ControlsKeysScreen(null);
                    case "welcome" -> new com.sputnikboi.slopmatica.gui.WelcomeScreen(null);
                    case "import" -> new com.sputnikboi.slopmatica.gui.LitematicaImportScreen(null);
                    case "plan" -> new com.sputnikboi.slopmatica.gui.InventoryPlanScreen(null);
                    case "split" -> new com.sputnikboi.slopmatica.gui.SplitScreen(null, PlacementManager.INSTANCE.selected().orElseThrow());
                    case "profiles" -> com.sputnikboi.slopmatica.online.Online.profiles(null);
                    case "storage" -> new com.sputnikboi.slopmatica.gui.StorageScanScreen(null);
                    case "viewscreen" -> new com.sputnikboi.slopmatica.view.PlacementViewScreen();
                    case "fruitbowl" -> com.sputnikboi.slopmatica.online.Online.fruitbowlPack(null);
                    case "board" -> com.sputnikboi.slopmatica.online.Online.boardBrowser(null);
                    case "report" -> com.sputnikboi.slopmatica.online.Online.bugReport(null);
                    case "inventory" -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
                    case "materials" -> new MaterialListScreen(null, PlacementManager.INSTANCE.selected().orElseThrow());
                    case "keybinds" -> new KeyBindsScreen(null, mc.options);
                    default -> null;
                });
            } else if (step.startsWith("type ") && mc.gui.screen() != null) {
                step.substring(5).codePoints().forEach(cp -> mc.gui.screen().charTyped(new CharacterEvent(cp)));
            } else if (step.startsWith("key ") && mc.gui.screen() != null) {
                // 26.3 key events carry the SDL scancode and the SDL keycode; focus navigation reads the keycode.
                KeyEvent event = switch (step.substring(4).trim()) {
                    case "tab" -> com.sputnikboi.slopmatica.mc.Mc.keyEvent(InputConstants.KEY_TAB, 9, 0);
                    case "down" -> com.sputnikboi.slopmatica.mc.Mc.keyEvent(InputConstants.KEY_DOWN, 0x40000051, 0);
                    case "esc" -> com.sputnikboi.slopmatica.mc.Mc.keyEvent(InputConstants.KEY_ESCAPE, 27, 0);
                    case "1", "2", "3", "4", "5" -> com.sputnikboi.slopmatica.mc.Mc.keyEvent(InputConstants.KEY_1 + Integer.parseInt(step.substring(4).trim()) - 1, 0, 0);
                    default -> com.sputnikboi.slopmatica.mc.Mc.keyEvent(InputConstants.KEY_RETURN, 13, 0);
                };
                boolean handled = mc.gui.screen().keyPressed(event);
                LOGGER.info("dev key {} handled={} focus={}", step, handled, mc.gui.screen() == null ? null : mc.gui.screen().getFocused());
            } else if (step.equals("dumptypes")) {
                com.sputnikboi.slopmatica.inventory.StorageGroups.dumpTypes(mc).forEach((g, l) -> LOGGER.info("dev type {} ({}): {}", g, l.size(), String.join(" ", l)));
            } else if (step.startsWith("button ") && mc.gui.screen() != null) {
                // button <text>: left-click the first widget whose label contains the text.
                String want = step.substring(7);
                Screen screen = mc.gui.screen();
                for (var child : allChildren(screen)) {
                    if (child instanceof net.minecraft.client.gui.components.AbstractButton w && w.getMessage().getString().contains(want)) {
                        var event = new net.minecraft.client.input.MouseButtonEvent(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0,
                            new net.minecraft.client.input.MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
                        w.mouseClicked(event, false);
                        LOGGER.info("dev button '{}' -> {}", want, w.getMessage().getString());
                        break;
                    }
                }
            } else if (step.startsWith("click ") && mc.gui.screen() != null) {
                // click <x> <y> [right] in GUI coordinates, left button unless "right".
                String[] parts = step.split(" ");
                int button = parts.length > 3 && parts[3].equals("right") ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT;
                var event = new net.minecraft.client.input.MouseButtonEvent(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                    new net.minecraft.client.input.MouseButtonInfo(button, 0));
                Screen screen = mc.gui.screen();
                screen.mouseClicked(event, false);
                if (mc.gui.screen() == screen) {
                    screen.mouseReleased(event);
                }
                LOGGER.info("dev click {} on {} -> {}", step, screen.getClass().getSimpleName(), mc.gui.screen() == null ? null : mc.gui.screen().getClass().getSimpleName());
            } else if (step.startsWith("drag ") && mc.gui.screen() != null) {
                // drag <x1> <y1> <x2> <y2>: press, move in ten steps, release (left button).
                String[] parts = step.split(" ");
                double x1 = Double.parseDouble(parts[1]), y1 = Double.parseDouble(parts[2]), x2 = Double.parseDouble(parts[3]), y2 = Double.parseDouble(parts[4]);
                var info = new net.minecraft.client.input.MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                Screen screen = mc.gui.screen();
                screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x1, y1, info), false);
                for (int i = 1; i <= 10; i++) {
                    double x = x1 + (x2 - x1) * i / 10, y = y1 + (y2 - y1) * i / 10;
                    screen.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x, y, info), (x2 - x1) / 10, (y2 - y1) / 10);
                }
                screen.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x2, y2, info));
            } else if (step.startsWith("dragworld ") && mc.gui.screen() != null) {
                // dragworld <x1> <y1> <z1> <x2> <y2> <z2>: a drag between where two world points show on screen.
                String[] parts = step.split(" ");
                Screen screen = mc.gui.screen();
                var view = com.sputnikboi.slopmatica.view.PlacementView.INSTANCE;
                double[] a = view.project(mc, new net.minecraft.world.phys.Vec3(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3])), screen.width, screen.height);
                double[] b = view.project(mc, new net.minecraft.world.phys.Vec3(Double.parseDouble(parts[4]), Double.parseDouble(parts[5]), Double.parseDouble(parts[6])), screen.width, screen.height);
                LOGGER.info("dev dragworld {} -> {}", a == null ? null : java.util.Arrays.toString(a), b == null ? null : java.util.Arrays.toString(b));
                if (a != null && b != null) {
                    var info = new net.minecraft.client.input.MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                    screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(a[0], a[1], info), false);
                    for (int i = 1; i <= 10; i++) {
                        screen.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(a[0] + (b[0] - a[0]) * i / 10, a[1] + (b[1] - a[1]) * i / 10, info), 0, 0);
                    }
                    screen.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(b[0], b[1], info));
                }
            } else if (step.startsWith("wheelpoint ")) {
                String[] parts = step.split(" ");
                com.sputnikboi.slopmatica.quick.ActionWheel.INSTANCE.point(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
            } else if ((step.startsWith("break ") || step.startsWith("placeon ")) && mc.gameMode != null && mc.player != null) {
                // break <x> <y> <z> / placeon <x> <y> <z>: what a click on that block does (placeon: the held item on its top).
                String[] parts = step.split(" ");
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                Object result = step.startsWith("break ")
                    ? mc.gameMode.startDestroyBlock(pos, net.minecraft.core.Direction.UP)
                    : mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false));
                LOGGER.info("dev {} -> {}", step, result);
            } else if (step.startsWith("thumbs ")) {
                // thumbs <schematic dir> <png dir>: the preview icon of every schematic in a folder.
                String[] parts = step.split(" ");
                java.nio.file.Path src = java.nio.file.Path.of(parts[1]), out = java.nio.file.Path.of(parts[2]);
                Thread thread = new Thread(() -> renderThumbs(mc, src, out), "Slopmatica thumbs");
                thread.setDaemon(true);
                thread.start();
            } else if (step.startsWith("exportstructures ")) {
                String[] parts = step.split(" ");
                StructureExport.start(mc, java.nio.file.Path.of(parts[1]), parts.length > 2 ? java.util.Set.of(parts[2].split(",")) : java.util.Set.of());
            } else if (step.equals("tour")) {
                com.sputnikboi.slopmatica.tour.FeatureTour.INSTANCE.start(mc);
            } else if (step.equals("supply")) {
                com.sputnikboi.slopmatica.plan.SupplyChests.place(mc);
            } else if (step.startsWith("frames ")) {
                int n = Integer.parseInt(step.substring(7).trim());
                LOGGER.info("dev frames: slowest of the last {} = {} ms", n, String.format(java.util.Locale.ROOT, "%.1f", StressTest.INSTANCE.slowestRecentMillis(n)));
            } else if (step.startsWith("wheel ")) {
                // The mouse wheel in the world, through vanilla's handler (so mixins on it run).
                mc.mouseHandler.onScroll(mc.getWindow().handle(), 0, Double.parseDouble(step.substring(6).trim()));
            } else if (step.equals("slot") && mc.player != null) {
                var quick = com.sputnikboi.slopmatica.quick.QuickMenu.INSTANCE;
                LOGGER.info("dev slot: hotbar {} quick menu {} (open {})", mc.player.getInventory().getSelectedSlot(), quick.selected(), quick.isOpen());
            } else if (step.startsWith("scroll ") && mc.gui.screen() != null) {
                Screen screen = mc.gui.screen();
                screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, Double.parseDouble(step.substring(7).trim()));
            } else if (step.startsWith("scrollat ") && mc.gui.screen() != null) {
                // scrollat <x> <y> <amount>: the wheel over that spot, a notch at a time
                String[] parts = step.split(" ");
                double by = Double.parseDouble(parts[3]);
                for (int i = 0; i < Math.abs(by); i++) {
                    mc.gui.screen().mouseScrolled(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), 0, Math.signum(by));
                }
            } else if (step.startsWith("realkey ")) {
                // realkey <key code>: press and release through the game's own keyboard handler (other mods' hooks run)
                String k = step.substring(8).trim();
                int code = k.matches("-?\\d+") ? Integer.parseInt(k) : InputConstants.getKey("key.keyboard." + k).getValue();
                var event = com.sputnikboi.slopmatica.mc.Mc.keyEvent(code, 0, 0);
                long window = mc.getWindow().handle();
                mc.keyboardHandler.keyPress(window, 1, event);
                mc.keyboardHandler.keyPress(window, 0, event);
                LOGGER.info("dev realkey {} -> screen {}", code, mc.gui.screen() == null ? null : mc.gui.screen().getClass().getName());
            } else if (step.startsWith("press ")) {
                KeyMapping mapping = KeyMapping.get(step.substring(6).trim());
                KeyMapping.click(InputConstants.getKey(mapping.saveString()));
            } else if (step.startsWith("bind ")) {
                String[] parts = step.split(" ");
                KeyMapping.get(parts[1]).setKey(InputConstants.getKey(parts[2]));
                KeyMapping.resetMapping();
            } else if (step.startsWith("down ") || step.startsWith("up ")) {
                String[] parts = step.split(" ");
                KeyMapping.get(parts[1]).setDown(parts[0].equals("down"));
            } else if (step.startsWith("look ")) {
                String[] parts = step.split(" ");
                double dx = Double.parseDouble(parts[1]), dy = Double.parseDouble(parts[2]);
                // What the mouse mixin does with real mouse movement.
                if (com.sputnikboi.slopmatica.quick.ActionWheel.INSTANCE.isOpen()) {
                    com.sputnikboi.slopmatica.quick.ActionWheel.INSTANCE.move(dx, dy);
                } else if (PlacementView.INSTANCE.active()) {
                    PlacementView.INSTANCE.turn(dx, dy);
                } else {
                    mc.player.turn(dx, dy);
                }
            } else if (step.startsWith("cloud ")) {
                String[] parts = step.split(" ", 3);
                LOGGER.info("dev cloud status: {}", com.sputnikboi.slopmatica.online.Online.devCloud(parts[1],
                    parts.length > 2 ? SlopmaticaActions.schematicsDir().resolve(parts[2]) : null));
            } else if (step.equals("status")) {
                LOGGER.info("dev cloud status: {}", com.sputnikboi.slopmatica.online.Online.devCloud("status", null));
            } else if (step.startsWith("set ")) {
                // set <config field> <true|false>: flip an option without the options screen.
                String[] parts = step.split(" ");
                try {
                    var field = com.sputnikboi.slopmatica.config.SlopmaticaConfig.class.getField(parts[1]);
                    var config = com.sputnikboi.slopmatica.config.SlopmaticaConfig.get();
                    if (field.getType() == boolean.class) {
                        field.setBoolean(config, Boolean.parseBoolean(parts[2]));
                    } else if (field.getType() == int.class) {
                        field.setInt(config, Integer.parseInt(parts[2]));
                    } else if (field.getType().isEnum()) {
                        field.set(config, enumValue(field.getType(), parts[2]));
                    }
                } catch (ReflectiveOperationException | IllegalArgumentException e) {
                    LOGGER.warn("Can't set option {}", parts[1], e);
                }
            } else if (step.startsWith("useblock ") && mc.level != null && mc.gameMode != null && mc.player != null) {
                // useblock <x> <y> <z>: right click the block's top with an empty hand (opens a chest)
                String[] parts = step.split(" ");
                BlockPos pos = new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false));
            } else if (step.startsWith("use ") && mc.level != null) {
                // use <x> <y> <z> [shift]: the selection tool on that block, as a click would.
                String[] parts = step.split(" ");
                com.sputnikboi.slopmatica.build.Selection.INSTANCE.use(new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])),
                    mc.level.dimension().identifier().toString(), parts.length > 4 && parts[4].equals("shift"));
            } else if (step.startsWith("loadschem ")) {
                // loadschem <x> <y> <z> <file in schematics/>
                String[] parts = step.split(" ", 5);
                com.sputnikboi.slopmatica.SlopmaticaActions.load(mc.gameDirectory.toPath().resolve("schematics").resolve(parts[4]),
                    new net.minecraft.core.BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3])),
                    c -> LOGGER.info("dev load: {}", c.getString()));
            } else if (step.equals("placements")) {
                LOGGER.info("dev placements: {}", PlacementManager.INSTANCE.placements().stream().map(p -> p.name() + "@" + p.worldOriginPoint().toShortString()).toList());
            } else if (step.equals("layerhere")) {
                LOGGER.info("dev layerhere: player y {}, here {}", mc.player == null ? null : mc.player.getBlockY(), com.sputnikboi.slopmatica.placement.Layers.here(mc));
            } else if (step.equals("hands") && mc.player != null) {
                LOGGER.info("dev hands: main {} off {}", mc.player.getMainHandItem(), mc.player.getOffhandItem());
            } else if (step.startsWith("savesel ")) {
                // savesel <name>: the selection saved to schematics/<name>.litematic
                com.sputnikboi.slopmatica.build.Clipboard.INSTANCE.save(mc, step.substring(8).trim(),
                    com.sputnikboi.slopmatica.schematic.SchematicFormats.LITEMATIC, SlopmaticaActions.schematicsDir());
            } else if (step.startsWith("stateat ") && mc.level != null) {
                // stateat <x> <y> <z>: what each placement wants there (and whether it's shown)
                String[] parts = step.split(" ");
                int x = Integer.parseInt(parts[1]), y = Integer.parseInt(parts[2]), z = Integer.parseInt(parts[3]);
                for (var p : PlacementManager.INSTANCE.placements()) {
                    LOGGER.info("dev stateat {} {} {} {} (visible {}): want {} shown {}", x, y, z, p.name(), p.visible(), p.transform().stateAt(x, y, z), p.transform().shownStateAt(x, y, z));
                }
            } else if (step.startsWith("hide ")) {
                // hide <item id>: toggles hiding a material on the selected placement (as shift-clicking it in the list)
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(step.substring(5).trim()));
                PlacementManager.INSTANCE.selected().ifPresent(p -> p.toggleHidden(item));
                PlacementManager.INSTANCE.changed();
            } else if (step.equals("ignoreair")) {
                PlacementManager.INSTANCE.selected().ifPresent(p -> p.setIgnoreAir(!p.ignoreAir()));
                PlacementManager.INSTANCE.changed();
            } else if (step.startsWith("namesearch ") && mc.player != null) {
                // namesearch <text>: how many items the creative inventory's name search finds
                LOGGER.info("dev namesearch {} -> {}", step.substring(11).trim(),
                    mc.player.connection.searchTrees().creativeNameSearch().search(step.substring(11).trim()).size());
            } else if (step.equals("easyplace")) {
                // easyplace: a right click with Easy Place on (true: it handled it, so vanilla didn't place)
                var tf = com.sputnikboi.slopmatica.verify.SchematicRaycast.visibleTransforms(mc.level);
                LOGGER.info("dev easyplace ray {} enabled {} hit {}", com.sputnikboi.slopmatica.verify.SchematicRaycast.traceAll(mc.level, tf, mc.player.getEyePosition(),
                    mc.player.getViewVector(1.0F), mc.player.blockInteractionRange()), com.sputnikboi.slopmatica.build.EasyPlace.INSTANCE.enabled(),
                    mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bh ? bh.getType() + " " + bh.getBlockPos().toShortString() + " " + bh.getDirection() : mc.hitResult);
                LOGGER.info("dev easyplace -> {}", com.sputnikboi.slopmatica.build.EasyPlace.INSTANCE.tryUse(mc));
            } else if (step.equals("layers")) {
                var l = com.sputnikboi.slopmatica.placement.Layers.INSTANCE;
                LOGGER.info("dev layers: {} {} missing here {} above {}", l.mode(), l.layer(),
                    com.sputnikboi.slopmatica.verify.AutoLayer.devMissing(mc, l.layer(), true), com.sputnikboi.slopmatica.verify.AutoLayer.devMissing(mc, l.layer() + 1, false));
            } else if (step.startsWith("setlayer ")) {
                // setlayer <ALL|SINGLE|BELOW|ABOVE> <y>
                String[] parts = step.split(" ");
                var l = com.sputnikboi.slopmatica.placement.Layers.INSTANCE;
                l.setMode(com.sputnikboi.slopmatica.placement.Layers.Mode.valueOf(parts[1]), Integer.parseInt(parts[2]));
                l.setLayer(Integer.parseInt(parts[2]));
            } else if (step.equals("matchinfo") && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> ms) {
                // matchinfo: whether the open container is being matched, its groups, and what in it belongs
                var scan = com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE;
                String key = scan.openKey();
                StringBuilder b = new StringBuilder();
                for (var slot : ms.getMenu().slots) {
                    if (!(slot.container instanceof net.minecraft.world.entity.player.Inventory) && slot.hasItem()) {
                        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString();
                        b.append(slot.index).append('=').append(id).append(key != null && scan.belongsIn(mc, key, id) ? " fits " : " MISFIT ");
                    }
                }
                LOGGER.info("dev matchinfo {} matching {} storage {} groups {}: {}", key, scan.isMatching(key), scan.isStorage(key), key == null ? null : scan.groupsIn(key), b);
            } else if (step.startsWith("shiftslot ") && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> ss) {
                // shiftslot <menu slot>: the Shift tooltip line for that slot, then Shift + middle click on it
                var stack = ss.getMenu().slots.get(Integer.parseInt(step.substring(10).trim())).getItem();
                List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
                com.sputnikboi.slopmatica.inventory.StorageHighlight.tooltip(stack, lines, true);
                LOGGER.info("dev shiftslot {}: {}", stack, lines.stream().map(net.minecraft.network.chat.Component::getString).toList());
                com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.sendHome(mc, stack, false);
            } else if (step.equals("tosort")) {
                // tosort: the open container's To Sort button
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.devToSort();
            } else if (step.startsWith("sendhome ") && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> hs) {
                // sendhome <menu slot>: the sort key over that slot in a container to sort
                var stack = hs.getMenu().slots.get(Integer.parseInt(step.substring(9).trim())).getItem();
                com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.sendHome(mc, stack);
                LOGGER.info("dev sendhome {}", stack);
            } else if (step.startsWith("pick")) {
                // pick [group name]: the open storage container's title click, then that group's button
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.devPick(step.substring(4).trim());
            } else if (step.startsWith("find ")) {
                // find <item id>: what clicking that item in the storage screen's Items tab does
                com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.toggleItem(step.substring(5).trim());
            } else if (step.equals("autoassign")) {
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.autoAssign(mc);
            } else if (step.equals("storageclear")) {
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.clear(mc);
            } else if (step.equals("storageplan")) {
                // storageplan: each marked container's label, as the plan has it now
                var plan = com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.plan(mc);
                plan.labels().forEach((k, v) -> LOGGER.info("dev storageplan {} -> {}", k, v.stream().map(net.minecraft.network.chat.Component::getString).toList()));
                LOGGER.info("dev storageplan boxes {} outgrown {} unplaced {}", com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.boxes(mc).size(),
                    plan.outgrown(), plan.result().unplaced());
                plan.groups().forEach(g -> LOGGER.info("dev storageplan group {} ({} stacks) {} -> {}", g.name().getString(), g.stacks(),
                    g.items().stream().map(com.sputnikboi.slopmatica.inventory.StorageGroups.Total::id).toList(), plan.homes(g.id())));
            } else if (step.startsWith("renamegroup ")) {
                // renamegroup <name>=<new name, or nothing for the suggested one>
                String[] names = step.substring(12).split("=", 2);
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.plan(mc).groups().stream().filter(g -> g.name().getString().equals(names[0].trim()))
                    .findFirst().ifPresent(g -> com.sputnikboi.slopmatica.inventory.CustomGrouping.rename(g, names[1]));
            } else if (step.startsWith("highlight ")) {
                // highlight <group name>: what the group's highlight toggle in the Storage Scan screen does
                String name = step.substring(10).trim();
                com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.plan(mc).groups().stream()
                    .filter(g -> g.name().getString().equalsIgnoreCase(name)).findFirst()
                    .ifPresentOrElse(g -> com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.toggle(g.id()),
                        () -> LOGGER.info("dev highlight: no group {}", name));
            } else if (step.startsWith("sort ") && mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs) {
                // sort container|inventory: what the sort key does over that part of the screen
                LOGGER.info("dev sort: {}", com.sputnikboi.slopmatica.inventory.ContainerSort.sortPart(mc, cs, step.endsWith("inventory"), null));
            } else if (step.startsWith("slots") && mc.player != null) {
                StringBuilder b = new StringBuilder();
                for (var slot : mc.player.containerMenu.slots) {
                    b.append(slot.index).append('=').append(slot.getItem().isEmpty() ? "-" : slot.getItem().getCount() + "x" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).getPath()).append(' ');
                }
                LOGGER.info("dev slots: {}", b);
            } else if (step.equals("disconnect") && mc.level != null) {
                mc.disconnectWithProgressScreen();
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            } else if (step.equals("marks")) {
                LOGGER.info("dev marks: {}", com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.count());
            } else if (step.equals("selinfo")) {
                var sel = com.sputnikboi.slopmatica.build.Selection.INSTANCE;
                LOGGER.info("dev selection: box {} frame {} parts {}", sel.box(), sel.frame(), sel.parts());
            } else if (step.startsWith("run ")) {
                // run <quick action id>
                var action = com.sputnikboi.slopmatica.quick.QuickAction.get(step.substring(4).trim());
                if (action != null) {
                    action.run().accept(mc);
                }
            } else if (step.startsWith("block ") && mc.level != null) {
                // block <x> <y> <z>: log the real block there and the layer view.
                String[] parts = step.split(" ");
                BlockPos at = new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                LOGGER.info("dev block {} = {} (layers {} {})", at.toShortString(), mc.level.getBlockState(at),
                    com.sputnikboi.slopmatica.placement.Layers.INSTANCE.mode(), com.sputnikboi.slopmatica.placement.Layers.INSTANCE.layer());
            } else if (step.startsWith("int ")) {
                // int <config field> <value>
                String[] parts = step.split(" ");
                try {
                    com.sputnikboi.slopmatica.config.SlopmaticaConfig.class.getField(parts[1]).setInt(com.sputnikboi.slopmatica.config.SlopmaticaConfig.get(), Integer.parseInt(parts[2]));
                } catch (ReflectiveOperationException e) {
                    LOGGER.warn("No int option {}", parts[1]);
                }
            } else if (step.equals("plan")) {
                com.sputnikboi.slopmatica.plan.InventoryPlanner.INSTANCE.calculate(mc);
            } else if (step.startsWith("audit") && mc.level != null) {
                // audit [label]: how the world compares with the selected placement, block state by block state
                audit(mc, step.substring(5).trim());
            } else if (step.startsWith("ents ") && mc.level != null) {
                // ents <x1> <y1> <z1> <x2> <y2> <z2>: the entities in that box, with where they face
                double[] c = java.util.Arrays.stream(step.substring(5).trim().split(" ")).mapToDouble(Double::parseDouble).toArray();
                mc.level.getEntities(mc.player, new net.minecraft.world.phys.AABB(c[0], c[1], c[2], c[3], c[4], c[5])).forEach(e ->
                    LOGGER.info("dev entity {} at {} facing {} yaw {}", e.getType(), e.position(), e.getDirection(), e.getYRot()));
            } else if (step.equals("boxes")) {
                LOGGER.info("dev boxes: {}", com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.boxes(mc).size());
            } else if (step.startsWith("openworld ")) {
                mc.createWorldOpenFlows().openWorld(step.substring(10).trim(), () -> { });
            } else if (step.equals("quit")) {
                mc.stop();
            } else {
                LOGGER.warn("Unknown dev step: {}", step);
            }
            return;
        }
    }

    private static void audit(Minecraft mc, String label) {
        if (PlacementManager.INSTANCE.selected().isEmpty()) {
            LOGGER.info("dev audit {}: no placement", label);
            return;
        }
        var t = PlacementManager.INSTANCE.selected().orElseThrow().transform();
        var b = t.worldBounds();
        int same = 0, wrong = 0;
        for (BlockPos pos : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            var want = t.stateAt(pos.getX(), pos.getY(), pos.getZ());
            var have = mc.level.getBlockState(pos);
            if (want == null || want == have) {
                same += want == null || want.isAir() ? 0 : 1;
            } else if (++wrong <= 12) {
                LOGGER.info("dev audit {} differs at {}: want {} have {}", label, pos.toShortString(), want, have);
            }
        }
        LOGGER.info("dev audit {}: {} blocks as wanted, {} not", label, same, wrong);
    }

    private static void renderThumbs(Minecraft mc, java.nio.file.Path src, java.nio.file.Path out) {
        var thumbs = com.sputnikboi.slopmatica.render.SchematicThumbnails.INSTANCE;
        int done = 0, failed = 0;
        try (var walk = java.nio.file.Files.walk(src)) {
            for (java.nio.file.Path file : walk.filter(com.sputnikboi.slopmatica.schematic.SchematicFormats::isSchematic).sorted().toList()) {
                try {
                    if (com.sputnikboi.slopmatica.schematic.Schematic.load(file).blockCount() == 0) {
                        continue; // Nothing to draw (a vanilla mob marker, say): no icon will ever come.
                    }
                } catch (java.io.IOException | RuntimeException e) {
                    failed++;
                    continue;
                }
                mc.execute(() -> thumbs.get(file, com.sputnikboi.slopmatica.render.SchematicThumbnails.PREVIEW_SIZE));
                java.util.Optional<java.nio.file.Path> png = java.util.Optional.empty();
                // The PNG appears before it is fully written: wait for content that stops growing.
                long last = -1;
                for (int i = 0; i < 1200; i++) {
                    Thread.sleep(50);
                    png = thumbs.cachedPng(file);
                    long size = png.isPresent() ? java.nio.file.Files.size(png.get()) : -1;
                    if (size > 0 && size == last) {
                        break;
                    }
                    last = size;
                }
                if (png.isEmpty()) {
                    failed++;
                    continue;
                }
                java.nio.file.Path target = out.resolve(src.relativize(file).toString() + ".png");
                java.nio.file.Files.createDirectories(target.getParent());
                java.nio.file.Files.copy(png.get(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                done++;
            }
        } catch (java.io.IOException | InterruptedException e) {
            LOGGER.warn("thumbs failed", e);
        }
        LOGGER.info("thumbs done: {} rendered, {} failed", done, failed);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, String name) {
        return Enum.valueOf((Class) type, name.toUpperCase(java.util.Locale.ROOT));
    }
}
