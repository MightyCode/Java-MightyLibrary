package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.ActionInputs;
import io.github.mightycode.mightylib.inputs.ControlChange;
import io.github.mightycode.mightylib.inputs.ControlConflict;
import io.github.mightycode.mightylib.inputs.ControlUse;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPicker;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The inputs of the actions the player may change ({@code registry.inputs().remappable}), in every screen of options: a
 * line by action with a cell by input, for one group of devices at a time, the one used last at first. A cell validated
 * waits for the next input ({@link InputPicker}); {@link MenuActions#CLEAR} empties it. What a choice did to the other
 * actions, or why it is refused, is read in place of the description. The inputs the game imposes are dimmed.
 *
 * <p>A game changes its texts by its own block:
 * <pre>{@code
 * registry.options().replaceBlock(ControlType.class, (options, look, draft) -> new ControlsBlock(options, look, draft)
 *         .setEmptyText("(none)").setNoGamepadText("Plug a gamepad in"));
 * }</pre>
 * The setters are called before the first rows, and return this block. Main thread.
 */
public final class ControlsBlock implements IOptionBlock {
    // As the rows of the other options: of the width of a row, and of the height of a line of text
    private static final float LABEL_PART = 0.42f, INDENT = 0.4f, ROW = 0.4f;
    private static final float DIMMED = 0.4f;
    // Of the size of the font, between two cells
    private static final float BETWEEN = 0.5f;

    private final List<Option<ActionInputs>> options;
    private final OptionWidgetLook look;
    private final IInputManager inputs;
    private final Controls controls;
    private final EngineOptions values;
    // Those being chosen, for the options enabled by another one
    private final IOptionValues chosen;
    private final List<InputAction> actions = new ArrayList<>();

    private String deviceText = "Device", emptyText = "-", waitingText = "...";
    private String keyboardPrompt = "Press a key or a mouse button", gamepadPrompt = "Press a button";
    private String changeText = "change", clearText = "clear", cancelText = "cancel", sharedText = "also";
    private String noGamepadText = "No gamepad connected";
    private Function<InputGroup, String> groupNames = InputGroup::label;
    private BiFunction<ControlChange, IInputManager, String> messages = ControlChange::message;
    private Consumer<InputPicker> pickerSetup = picker -> { };

    // Measures the texts of the rows out of view, whose own ones are made once they are seen; null before the first rows
    private Text ruler;

    // The one shown, null before the first rows
    private InputGroup group;
    private int columns;
    private final List<ActionRow> rows = new ArrayList<>();
    // Other rows are needed: another group, a cell more, a text on more lines
    private boolean stale;
    private int shownTexts;

    // Null when nothing is waited for; the place of the input, by its cell
    private InputPicker picker;
    private InputAction pickedAction;
    private int pickedColumn;

    // What the last choice did, read in its cell until another one is selected; null for none
    private String message;
    // Null: of no cell, read until one is selected
    private InputAction messageAction;
    private int messageColumn;

    // The text of the cell described last, made again when something it says changed
    private GUI described;
    private int describedValues, describedTexts;
    private String description = "";

    /**
     * @param options those of the actions, all of the type ControlType
     * @param look    the look and the inputs of the screen
     * @param chosen  the values the player is choosing in the screen, its draft: they say which actions are enabled. The
     *                inputs are changed at once, never there
     */
    public ControlsBlock(List<Option<ActionInputs>> options, OptionWidgetLook look, IOptionValues chosen) {
        this.options = List.copyOf(options);
        this.look = Objects.requireNonNull(look, "look");
        this.chosen = Objects.requireNonNull(chosen, "chosen");
        inputs = look.context().getInputManager();
        controls = Views.engine().controls();
        values = Views.engine().options();
        Map<Option<?>, InputAction> ofOptions = new HashMap<>();
        for (InputAction action : controls.actions())
            ofOptions.put(controls.option(action), action);
        for (Option<ActionInputs> option : this.options) {
            InputAction action = ofOptions.get(option);
            if (action == null)
                throw new IllegalArgumentException("The option " + option + " is not the one of an action");
            actions.add(action);
        }
    }

    // ---- Texts ----

    /** Beside the choice of the devices whose inputs are shown, absent when there is only one group of them. */
    public ControlsBlock setDeviceText(String text) {
        deviceText = Objects.requireNonNull(text, "text");
        return this;
    }

    /** The name of each group of devices, its label by default. */
    public ControlsBlock setGroupNames(Function<InputGroup, String> names) {
        groupNames = Objects.requireNonNull(names, "names");
        return this;
    }

    /** A cell without input. */
    public ControlsBlock setEmptyText(String text) {
        emptyText = Objects.requireNonNull(text, "text");
        return this;
    }

    /** The cell that waits for an input. */
    public ControlsBlock setWaitingText(String text) {
        waitingText = Objects.requireNonNull(text, "text");
        return this;
    }

    /** What is asked meanwhile, for the keyboard and for the gamepads; the seconds left follow. */
    public ControlsBlock setPrompts(String keyboard, String gamepad) {
        keyboardPrompt = Objects.requireNonNull(keyboard, "keyboard");
        gamepadPrompt = Objects.requireNonNull(gamepad, "gamepad");
        return this;
    }

    /** What the player can do, each one written after its input as they know it ("Enter: change"); empty for none. */
    public ControlsBlock setHelp(String change, String clear, String cancel) {
        changeText = Objects.requireNonNull(change, "change");
        clearText = Objects.requireNonNull(clear, "clear");
        cancelText = Objects.requireNonNull(cancel, "cancel");
        return this;
    }

    /** Between an input several actions have though none shares it, and the names of the others ("Space: also Jump"). */
    public ControlsBlock setSharedText(String text) {
        sharedText = Objects.requireNonNull(text, "text");
        return this;
    }

    /** Read when a cell of the gamepads is validated and none is connected. */
    public ControlsBlock setNoGamepadText(String text) {
        noGamepadText = Objects.requireNonNull(text, "text");
        return this;
    }

    /** What a choice did, or why it is refused, for the inputs of the window; {@link ControlChange#message} by default. */
    public ControlsBlock setMessages(BiFunction<ControlChange, IInputManager, String> messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
        return this;
    }

    /** Told each picker before it waits: its delay, the action that cancels. */
    public ControlsBlock setupPicker(Consumer<InputPicker> setup) {
        pickerSetup = Objects.requireNonNull(setup, "setup");
        return this;
    }

    // ---- Rows ----

    @Override
    public List<IOptionRow> createRows() {
        stale = false;
        described = null;
        rows.clear();
        List<InputGroup> groups = groups();
        if (group == null)
            group = groupOfLastDevice(groups);
        columns = columns();
        // The cell just emptied may be the only one of its column: the selection goes to the one before
        messageColumn = Math.min(messageColumn, columns - 1);
        if (ruler == null)
            ruler = label("");
        if (look.fontSize() > 0)
            ruler.setFontSize(look.fontSize());

        List<IOptionRow> result = new ArrayList<>();
        if (groups.size() > 1)
            result.add(new GroupRow(groups));
        String heading = "";
        for (int i = 0; i < actions.size(); ++i) {
            if (!controls.groups(actions.get(i)).contains(group))
                continue;
            Option<ActionInputs> option = options.get(i);
            if (!option.heading().equals(heading) && !option.heading().isEmpty())
                result.add(look.heading(option.heading()));
            heading = option.heading();
            ActionRow row = new ActionRow(actions.get(i), option);
            rows.add(row);
            result.add(row);
        }
        return result;
    }

    // Those where an action of the page has an input, now or by default: a game without gamepad shows none
    private List<InputGroup> groups() {
        Set<InputGroup> found = new LinkedHashSet<>();
        for (InputAction action : actions) {
            for (InputGroup each : controls.groups(action)) {
                if (each.equals(group) || isUsed(action, each))
                    found.add(each);
            }
        }
        if (found.isEmpty())
            found.add(controls.groups(actions.get(0)).get(0));
        // The gamepads after the schemes of every action, in the order of their players
        List<InputGroup> groups = new ArrayList<>();
        for (InputGroup each : found) {
            if (each.scheme() != null)
                groups.add(each);
        }
        for (InputGroup each : inputs.registry().gamepadGroups()) {
            if (found.contains(each))
                groups.add(each);
        }
        return groups;
    }

    // Without input and not as the game gives it: the player emptied it
    private boolean isUsed(InputAction action, InputGroup each) {
        return !controls.entries(action, each).isEmpty() || !controls.imposed(action, each).isEmpty()
                || !controls.isDefault(action, each);
    }

    private InputGroup groupOfLastDevice(List<InputGroup> groups) {
        IInputDevice device = look.inputs().lastDevice();
        if (device instanceof InputScheme)
            return groups.get(Math.max(0, groups.indexOf(InputGroup.of((InputScheme) device))));
        if (!(device instanceof Gamepad))
            return groups.get(0);
        // That of its player, else the first of the gamepads
        InputGroup last = groups.get(0);
        for (InputGroup each : groups) {
            if (each.scheme() == null && each.player() == ((Gamepad) device).getPlayer())
                return each;
            if (each.scheme() == null && last.scheme() != null)
                last = each;
        }
        return last;
    }

    // Every input is shown, and one to change at least
    private int columns() {
        int most = controls.slots();
        for (InputAction action : actions) {
            if (controls.groups(action).contains(group))
                most = Math.max(most, controls.imposed(action, group).size()
                        + Math.max(1, controls.entries(action, group).size()));
        }
        return most;
    }

    private void chooseGroup(InputGroup chosen) {
        group = chosen;
        message = null;
        stale = true;
    }

    // ---- Values ----

    @Override
    public void show() {
        shownTexts = inputs.textsVersion();
        if (columns() != columns)
            stale = true;
        IInputNames names = inputs.names();
        for (ActionRow row : rows)
            row.show(names);
    }

    @Override
    public void setDefaults() {
        ControlChange change = controls.reset(actions);
        message = change.others().isEmpty() ? null : messages.apply(change, inputs);
        messageAction = null;
        described = null;
    }

    @Override
    public String description() { return message != null && messageAction == null ? message : ""; }

    // ---- Tick ----

    @Override
    public boolean update(float realSeconds) {
        // The names of the keys, or of the buttons of another gamepad
        if (shownTexts != inputs.textsVersion())
            show();
        if (picker != null) {
            picker.update(realSeconds);
            described = null;
            if (!picker.isWaiting())
                endPicking();
        } else {
            readCells();
        }
        return stale;
    }

    private void readCells() {
        boolean clears = look.inputs().inputPressed(MenuActions.CLEAR);
        for (ActionRow row : rows) {
            for (int column = 0; column < row.cells.size(); ++column) {
                Button cell = row.cells.get(column);
                if (cell.isActivated()) {
                    startPicking(row, column);
                    return;
                }
                if (clears && isSelected(cell)) {
                    clear(row, column);
                    return;
                }
            }
        }
    }

    private static boolean isSelected(GUI cell) {
        return cell.state() == EGUIState.HOVERED || cell.state() == EGUIState.PRESSED;
    }

    private void startPicking(ActionRow row, int column) {
        if (!InputPicker.isAvailable(inputs, row.own)) {
            tell(noDeviceText(row.own), row.action, column);
            return;
        }

        InputPicker started = new InputPicker(inputs, row.own);
        pickerSetup.accept(started);
        if (!started.start().isWaiting())
            return;
        picker = started;
        pickedAction = row.action;
        pickedColumn = column;
        message = null;
        described = null;
        row.show(inputs.names());
    }

    private String noDeviceText(InputGroup group) { return group.scheme() == null ? noGamepadText : ""; }

    private void endPicking() {
        InputPicker ended = picker;
        InputGroup group = ended.group();
        picker = null;
        if (ended.entry() != null) {
            int index = pickedColumn - controls.imposed(pickedAction, group).size();
            // Another change meanwhile, by a command: after the last one at most
            index = Math.min(index, controls.entries(pickedAction, group).size());
            tell(controls.choose(pickedAction, group, index, ended.entry()), pickedAction, pickedColumn);
        } else if (!InputPicker.isAvailable(inputs, group)) {
            tell(noDeviceText(group), pickedAction, pickedColumn);
        }
        show();
    }

    private void clear(ActionRow row, int column) {
        int index = column - controls.imposed(row.action, row.own).size();
        if (index >= 0 && index < controls.entries(row.action, row.own).size())
            tell(controls.remove(row.action, row.own, index), row.action, column);
    }

    private void tell(ControlChange change, InputAction action, int column) {
        tell(messages.apply(change, inputs), action, column);
    }

    private void tell(String text, InputAction action, int column) {
        message = text;
        messageAction = action;
        messageColumn = column;
        described = null;
    }

    @Override
    public void unload() {
        if (picker != null)
            picker.cancel();
        if (ruler != null)
            ruler.unload();
    }

    // ---- What the player reads ----

    private String describe(ActionRow row, GUI cell) {
        if (cell == described && describedValues == values.version() && describedTexts == inputs.textsVersion())
            return description;

        described = cell;
        describedValues = values.version();
        describedTexts = inputs.textsVersion();
        description = picker != null ? waitingDescription() : ofCell(row, row.cells.indexOf(cell));
        return description;
    }

    private String waitingDescription() {
        String prompt = picker.group().scheme() == null ? gamepadPrompt : keyboardPrompt;
        String text = prompt + " (" + (int) Math.ceil(picker.timeLeft()) + ")";
        return picker.cancelAction() == null ? text : Joined("\n", text, help(picker.cancelAction(), cancelText));
    }

    private String ofCell(ActionRow row, int column) {
        if (message != null) {
            if (row.action.equals(messageAction) && messageColumn == column)
                return message;
            // The player went elsewhere
            message = null;
        }

        IAction entry = row.entry(column);
        String shared = entry == null ? "" : shared(row, entry);
        boolean clearable = entry != null;
        String help = Joined(", ", help(MenuActions.VALIDATE, changeText),
                clearable ? help(MenuActions.CLEAR, clearText) : "");
        return Joined("\n", shared.isEmpty() ? row.option.description() : shared, help);
    }

    private String help(InputAction action, String word) {
        String input = look.inputs().text(action);
        return word.isEmpty() || input.isEmpty() ? "" : input + ": " + word;
    }

    // The other actions that have the input though none shares it
    private String shared(ActionRow row, IAction entry) {
        String key = Bindings.format(entry);
        for (ControlConflict conflict : controls.conflicts()) {
            if (!Bindings.format(conflict.entry()).equals(key))
                continue;
            boolean own = false;
            Set<String> others = new LinkedHashSet<>();
            for (ControlUse use : conflict.uses()) {
                if (row.action.equals(use.action()) && use.group().equals(row.own))
                    own = true;
                else
                    others.add(use.name());
            }
            if (own && !others.isEmpty())
                return Name(entry, inputs.names()) + ": " + sharedText + " " + String.join(", ", others);
        }
        return "";
    }

    private static String Joined(String between, String first, String second) {
        return first.isEmpty() || second.isEmpty() ? first + second : first + between + second;
    }

    private static String Name(IAction entry, IInputNames names) {
        String name = entry.text(names);
        return name.isEmpty() ? Bindings.format(entry) : name;
    }

    // ---- Drawing ----

    private Text label(String words) {
        Text label = new Text();
        label.setReferenceCamera(Views.current().screenCamera2D());
        if (look.fontName() != null)
            label.setFont(look.fontName());
        if (look.fontSize() > 0)
            label.setFontSize(look.fontSize());
        return label.setColor(look.textColor()).setAlignment(ETextAlignment.Left).setReference(EDirection.Left)
                .setText(words);
    }

    // Of a text on as many lines as this width needs
    private float heightOf(String words, float width) {
        if (words.indexOf('\n') < 0 && ruler.measureWidth(words) <= width)
            return ruler.lineHeight();
        return Math.max(ruler.lineHeight(), ruler.setMaxWidth(width).setText(words).size().y);
    }

    private float indent() { return ruler.lineHeight() * INDENT; }

    // Where the elements begin, beside a label
    private float besideLabel(float x, float width) { return x + width * LABEL_PART + 2 * indent(); }

    /** The choice of the group. */
    private final class GroupRow implements IOptionRow {
        private final Text label = label(deviceText);
        private final ValueSelector<InputGroup> selector;

        GroupRow(List<InputGroup> groups) {
            selector = new ValueSelector<>(look.context(), look.style(), look.style(), groups, groupNames);
            if (look.fontName() != null)
                selector.setFont(look.fontName());
            if (look.fontSize() > 0)
                selector.setFontSize(look.fontSize());
            selector.select(group);
            selector.onChange(ControlsBlock.this::chooseGroup);
        }

        @Override
        public List<GUI> elements() { return List.of(selector); }

        @Override
        public float height(float width) {
            label.setMaxWidth(width * LABEL_PART);
            return heightOf(deviceText, width * LABEL_PART) + ruler.lineHeight() * ROW;
        }

        @Override
        public void place(float x, float y, float width, float height) {
            label.setPosition(new Vector2f(x + indent(), y + height * 0.5f));
            float start = besideLabel(x, width);
            selector.setPosition(start, y).setSize(x + width - start, height);
            selector.setHoverArea(x, y, width, height);
        }

        @Override
        public void display() { label.display(); }

        @Override
        public Object key() { return ControlsBlock.this; }

        @Override
        public void unload() { label.unload(); }
    }

    /** An action: its name, then its inputs in the group, the imposed ones first. */
    private final class ActionRow implements IOptionRow {
        final InputAction action;
        // The one of the rows made last: the player may have chosen another one since
        final InputGroup own = group;
        final Option<ActionInputs> option;
        final List<Button> cells = new ArrayList<>();
        // Null until the row is seen, as the texts of the cells
        private Text label;
        private boolean enabled = true;
        private final Vector2f labelPlace = new Vector2f();
        private float labelWidth, cellWidth;
        // The one asked for, 0 before
        private float textHeight;

        ActionRow(InputAction action, Option<ActionInputs> option) {
            this.action = action;
            this.option = option;
            for (int i = 0; i < columns; ++i)
                cells.add(new Button(look.context(), look.style()));
        }

        // Null for an empty cell, and for one whose input is imposed
        IAction entry(int column) {
            int index = column - controls.imposed(action, own).size();
            List<IAction> entries = controls.entries(action, own);
            return index >= 0 && index < entries.size() ? entries.get(index) : null;
        }

        void show(IInputNames names) {
            List<IAction> imposed = controls.imposed(action, own), entries = controls.entries(action, own);
            enabled = option.isEnabled(chosen);
            for (int column = 0; column < cells.size(); ++column) {
                int index = column - imposed.size();
                Button cell = cells.get(column);
                if (index < 0)
                    cell.setText(Name(imposed.get(column), names));
                else if (picker != null && pickedColumn == column && pickedAction.equals(action))
                    cell.setText(waitingText);
                else
                    cell.setText(index < entries.size() ? Name(entries.get(index), names) : emptyText);
                // An input is added after the others: a single empty cell is of use
                boolean usable = enabled && index >= 0 && index <= entries.size();
                if (cell.isEnabled() != usable)
                    cell.setEnabled(usable);
            }
            colorLabel();
            if (textHeight > 0 && textHeight != textHeight())
                stale = true;
        }

        private void colorLabel() {
            if (label == null)
                return;
            Color4f color = look.textColor().copy();
            if (!enabled)
                color.setA(color.getA() * DIMMED);
            label.setColor(color);
        }

        private float textHeight() {
            float highest = 0;
            for (Button cell : cells)
                highest = Math.max(highest, heightOf(decorated(cell.label()), textWidth()));
            return highest;
        }

        // As it is once selected, for the row to keep its height
        private String decorated(String words) {
            ButtonStyle style = look.style();
            return words.isEmpty() ? words
                    : style.textPrefix(EGUIState.HOVERED) + words + style.textSuffix(EGUIState.HOVERED);
        }

        private float textWidth() {
            return Math.max(1, cellWidth - look.style().paddingLeft() - look.style().paddingRight());
        }

        @Override
        public List<? extends GUI> elements() { return cells; }

        @Override
        public float height(float width) {
            labelWidth = width * LABEL_PART;
            cellWidth = (width - labelWidth - 2 * indent()) / columns - between();
            show(inputs.names());
            textHeight = textHeight();
            return Math.max(heightOf(option.label(), labelWidth), textHeight) + ruler.lineHeight() * ROW;
        }

        private float between() { return ruler.lineHeight() * BETWEEN; }

        @Override
        public void place(float x, float y, float width, float height) {
            labelPlace.set(x + indent(), y + height * 0.5f);
            if (label != null)
                label.setPosition(labelPlace);
            float start = besideLabel(x, width);
            for (int column = 0; column < cells.size(); ++column)
                cells.get(column).setPosition(start + column * (cellWidth + between()), y).setSize(cellWidth, height);
            // From its name too, the first one the player can change
            int changeable = controls.imposed(action, own).size();
            if (changeable < cells.size())
                cells.get(changeable).setHoverArea(x, y, start - x, height);
        }

        @Override
        public void display() {
            if (label == null)
                makeTexts();
            label.display();
        }

        private void makeTexts() {
            label = label(option.label()).setMaxWidth(labelWidth);
            label.setPosition(labelPlace);
            colorLabel();
            for (Button cell : cells) {
                if (look.fontName() != null)
                    cell.text().setFont(look.fontName());
                if (look.fontSize() > 0)
                    cell.text().setFontSize(look.fontSize());
                cell.text().setMaxWidth(textWidth());
            }
        }

        @Override
        public String description(GUI element) { return describe(this, element); }

        @Override
        public Object key() { return option; }

        @Override
        public void unload() {
            if (label != null)
                label.unload();
        }
    }
}
