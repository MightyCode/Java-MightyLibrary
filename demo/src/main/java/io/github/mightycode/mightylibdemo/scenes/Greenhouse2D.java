package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedGrid;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.CatalogScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedAct;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EGreenhousePhase;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.ESeed;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseHud;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLook;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseOptionsScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.Order;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.OrdersScreen;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

/**
 * A greenhouse to plant and to harvest in time, the acceptance test of the menus: the game is played in them. Its ground
 * is a grid of six hundred elements in the group of the scene ({@link BedGrid}), over the rules of
 * {@link GreenhouseLevel}, without GL, and its panels let the time go by. A fixed interface: no free camera.
 * Check: python tools/scenario.py "scene Greenhouse2D" wait-loaded "input key ENTER" "greenhouse" "?gl text"
 */
public class Greenhouse2D extends Scene {
    // Of the column beside the grid
    private static final int SIDE = BedGrid.RIGHT + 16, SIDE_WIDTH = 1280 - SIDE - 16;
    private static final int BUTTON_HEIGHT = 40, BUTTONS_TOP = 400;

    private EngineOptions options;
    private GreenhouseLevel level;
    private GreenhouseLook look;
    private GreenhouseHud hud;
    private GUIGroup group;
    private BedGrid grid;
    private final List<Button> buttons = new ArrayList<>();
    private Button catalog, orders, pause;
    private DemoHelp demoHelp;
    // Those the grid was drawn with, and the orders already heard
    private int shownOptions, heardOrders, shownOrders;
    private boolean ended;

    @Override
    protected String[] getInvolvedBatch() { return new String[]{"greenhouse"}; }

    @Override
    public void launch(String[] args) {
        setClearColor(0.16f, 0.24f, 0.2f);
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("Arrows, left stick, DPAD or mouse: the bed; " + demoHelp.key(GLFW_KEY_PAGE_UP) + " "
                                + demoHelp.key(GLFW_KEY_PAGE_DOWN) + " or shoulders: a view at once",
                        demoHelp.key(GLFW_KEY_ENTER) + ", SOUTH or click: plants, harvests or clears",
                        demoHelp.key(GLFW_KEY_E) + ", WEST or right click: the sheet of the bed",
                        demoHelp.key(GLFW_KEY_C) + " or NORTH: the catalog; " + demoHelp.key(GLFW_KEY_O)
                                + " or BACK: the orders",
                        demoHelp.key(GLFW_KEY_ESCAPE) + " or EAST closes a panel, " + demoHelp.key(GLFW_KEY_ESCAPE)
                                + " or START pauses")
                .commands("greenhouse (the state of the game)", "option greenhouse:bed_size large",
                        "option greenhouse:marker cyan");

        options = engine().options();
        level = new GreenhouseLevel(engine().random().game());
        look = new GreenhouseLook();
        hud = new GreenhouseHud(level, screenCamera2D(), SIDE);
        group = new GUIGroup(context()).setMoveSound(resources().getResource(SoundData.class, "menumove"));
        grid = new BedGrid(group, level, screenCamera2D(), context().getMouseManager(), this::act);
        catalog = button("Catalog");
        orders = button("");
        shownOrders = -1;
        pause = button("Pause");
        followOptions();
        grid.select(0);

        screens().setPauseScreen(this::pauseScreen).setPausesOnFocusLost(true);
        engine().commands().register(new StateCommand(), CommandOwner.Of(this, "scene"));
        play();
    }

    private Button button(String label) {
        Button button = look.button(context(), label, SIDE, BUTTONS_TOP + buttons.size() * (BUTTON_HEIGHT + 12f),
                SIDE_WIDTH, BUTTON_HEIGHT);
        buttons.add(button);
        return group.add(button);
    }

    private void play() {
        level.start(options.get(GreenhouseOptions.SEASON));
        heardOrders = 0;
        ended = false;
    }

    // Also under the screen that changes them: the player sees what they choose before they confirm it
    private void followOptions() {
        shownOptions = options.version();
        grid.setPalette(options.get(GreenhouseOptions.PALETTE));
        grid.setMarker(options.get(GreenhouseOptions.MARKER).color());
        EBedSize size = options.get(GreenhouseOptions.BED_SIZE);
        if (size != grid.size())
            resizeBeds(size);
    }

    // Other elements, the same selection. The buttons go after the beds, for Tab
    private void resizeBeds(EBedSize size) {
        int bed = grid.selectedBed();
        GUI selected = group.selected();
        for (Button button : buttons)
            group.remove(button);
        grid.setSize(size);
        for (Button button : buttons)
            group.add(button);
        if (bed >= 0)
            grid.select(bed);
        else
            group.select(selected);
    }

    // ---- Tick ----

    @Override
    public void update() {
        super.update();
        if (shownOptions != options.version())
            followOptions();

        // The time of the game: it goes by under a panel, not in a pause
        float seconds = engine().time().game().delta();
        level.update(seconds);
        if (heardOrders != level.arrived()) {
            heardOrders = level.arrived();
            tell("greenhouseorder", "A new order");
        }
        if (level.phase() == EGreenhousePhase.RESULT && !ended)
            end();

        group.setActive(screens().isEmpty());
        group.update();
        // The validation may have asked for a screen: it has the inputs from the next tick
        if (group.isActive())
            readActions();
        hud.update(seconds);
        showOrders();
    }

    private void showOrders() {
        if (shownOrders == level.orders().size())
            return;
        shownOrders = level.orders().size();
        orders.setText("Orders (" + shownOrders + ")");
    }

    private void readActions() {
        IInputs inputs = context().getInputManager();
        GUI activated = group.activated();
        if (activated == pause)
            screens().openPause();
        else if (activated == catalog || inputs.inputPressed(GreenhousePlugin.CATALOG))
            openCatalog();
        else if (activated == orders || inputs.inputPressed(GreenhousePlugin.ORDERS))
            screens().open(new OrdersScreen(level, look, this::deliver, this::sell));
        else if (inputs.inputPressed(GreenhousePlugin.DETAILS))
            openSheet();
        else if (inputs.inputPressed(MenuActions.NEXT_PAGE))
            grid.turnPage(1);
        else if (inputs.inputPressed(MenuActions.PREVIOUS_PAGE))
            grid.turnPage(-1);
    }

    private void openCatalog() { screens().open(new CatalogScreen(level, look)); }

    // A right click is for the bed under the mouse, not for the one the keys left selected
    private void openSheet() {
        boolean clicked = context().getMouseManager().buttonPressed(GLFW_MOUSE_BUTTON_RIGHT);
        int bed = grid.selectedBed();
        if (bed >= 0 && (!clicked || grid.isMouseOnSelection()))
            screens().open(new BedScreen(level, look, bed, this::act, this::openCatalog));
    }

    private void deliver(Order order) {
        if (level.deliver(order))
            tell("greenhousedeliver", "Delivered: +" + order.pays());
        else
            tell("greenhouserefuse", "Too late");
    }

    private void sell() { tell("greenhousedeliver", "Sold: +" + level.sellStock()); }

    private void act(int bed) {
        ESeed seed = level.planted(bed);
        EBedAct done = level.act(bed);
        switch (done) {
            case PLANTED:
                play("greenhouseplant");
                break;
            case HARVESTED:
                tell("greenhouseharvest", seed.label() + " harvested");
                break;
            case CLEARED:
                play("greenhouseclear");
                break;
            case TOO_POOR:
                tell("greenhouserefuse", "Not enough coins");
                break;
            default:
                break;
        }
    }

    private void play(String sound) { engine().sound().play(new SoundSettings(sound).node("sfx")); }

    private void tell(String sound, String words) {
        play(sound);
        hud.say(words);
    }

    // ---- Screens ----

    private Screen pauseScreen() {
        return MenuSounds.On(new MenuScreen().setTitle("Pause")
                .add("Resume")
                .addKeepingOpen("Options", () -> screens().open(GreenhouseOptionsScreen.IDENTIFIER))
                .addKeepingOpen("Engine options", () -> screens().open(OptionsScreen.IDENTIFIER))
                .add("Leave", this::leave));
    }

    private void leave() { DemoScenes.OpenMenu(sceneManager()); }

    // The panels close with the season
    private void end() {
        ended = true;
        screens().closeAll();
        MenuScreen result = new MenuScreen().setTitle(level.isGoalReached() ? "Goal reached" : "The season is over")
                .setMessage(level.coins() + " coins of " + GreenhouseLevel.GOAL + ", " + level.delivered() + " of "
                        + level.arrived() + " orders delivered")
                .add("Again", this::play)
                .add("Leave", this::leave);
        // To be answered
        result.setClosesOnBack(false);
        screens().open(MenuSounds.On(result));
    }

    // ---- Command ----

    private final class StateCommand extends BaseCommand {
        StateCommand() {
            super(Identifier.of(DemoPlugin.NAMESPACE, "greenhouse"), ECommandLevel.DEV,
                    "The state of the game of Greenhouse2D: the season, the coins, the beds, the stock, the orders");
        }

        @Override
        protected void syntax(CommandNode root) {
            root.requires(CommandCondition.launched(Greenhouse2D.this)).executes(context -> {
                JSONObject beds = new JSONObject();
                for (EBedState state : EBedState.values())
                    beds.put(state.name(), level.count(state));
                JSONObject stock = new JSONObject();
                for (ESeed seed : ESeed.values())
                    stock.put(seed.name(), level.stock(seed));
                List<String> orders = new ArrayList<>();
                level.orders().forEach(order -> orders.add(order.toString()));
                return CommandResult.ok(level.trace(), new JSONObject().put("phase", level.phase().name())
                        .put("secondsLeft", level.secondsLeft()).put("coins", level.coins())
                        .put("hand", level.hand().name()).put("beds", beds).put("stock", stock).put("orders", orders)
                        .put("selectedBed", grid.selectedBed()));
            });
        }
    }

    // ---- Drawing ----

    @Override
    public void display() {
        setVirtualScene();
        clear();
        group.display();
        grid.displaySelection(options.get(GreenhouseOptions.HINTS));
        hud.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        // Left before its launch, or in the middle of it: only what was made. The group unloads its elements first
        if (group != null)
            group.unload();
        if (grid != null)
            grid.unload();
        if (hud != null)
            hud.unload();
        if (look != null)
            look.unload();
    }

    GreenhouseLevel level() { return level; }

    GUIGroup group() { return group; }

    BedGrid grid() { return grid; }
}
