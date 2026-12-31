package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * The type of the options that keep the inputs a player chose for an action, one option by action the plugins open
 * ({@code registry.inputs().remappable}). In a file: the inputs ({@link Bindings#format}) by scheme and for the gamepads,
 * {@code {"game:left": ["key:SPACE"], "gamepads": ["button:SOUTH"]}} ({@code "gamepads/0"} for that of the player 0
 * alone), positions that suit any keyboard and any gamepad.
 */
public final class ControlType implements OptionType<ActionInputs> {
    private static final ControlType INSTANCE = new ControlType();

    private ControlType() {}

    /**
     * The option of an action, to place it among the others ({@code registry.options().moveAfter}) or to read its value.
     * It exists once a plugin opened the action to the player, who sees it unless one hides it ({@code
     * registry.options().hide}).
     */
    public static Option<ActionInputs> option(InputAction action) {
        Identifier identifier = action.identifier();
        return Option.of(Identifier.of(identifier.namespace(), "controls/" + identifier.path()), INSTANCE,
                ActionInputs.NONE);
    }

    @Override
    public Class<ActionInputs> valueClass() { return ActionInputs.class; }

    @Override
    public Object write(ActionInputs value) {
        JSONObject json = new JSONObject();
        for (InputGroup group : value.groups()) {
            JSONArray entries = new JSONArray();
            for (IAction entry : value.entries(group))
                entries.put(Bindings.format(entry));
            json.put(group.toString(), entries);
        }
        return json;
    }

    @Override
    public ActionInputs read(Object json) {
        if (!(json instanceof JSONObject))
            throw new IllegalArgumentException("inputs by group expected, not ->" + json + "<-");

        JSONObject groups = (JSONObject) json;
        ActionInputs result = ActionInputs.NONE;
        for (String name : new TreeSet<>(groups.keySet()))
            result = result.with(readGroup(name), readEntries(name, groups.get(name)));
        return result;
    }

    // A scheme no plugin declares (a mod taken out) is kept for its return, and changes nothing
    private static InputGroup readGroup(String name) {
        InputGroup gamepads = InputGroup.ParseGamepads(name);
        if (gamepads != null)
            return gamepads;
        try {
            return InputGroup.of(InputScheme.of(name));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown group ->" + name + "<-, use " + InputGroup.GAMEPADS + ", "
                    + InputGroup.gamepad(0) + "... or the identifier of a scheme", e);
        }
    }

    private static List<IAction> readEntries(String name, Object json) {
        if (!(json instanceof JSONArray))
            throw new IllegalArgumentException("a list of inputs expected for " + name + ", not ->" + json + "<-");

        List<IAction> entries = new ArrayList<>();
        for (Object text : (JSONArray) json) {
            if (!(text instanceof String))
                throw new IllegalArgumentException("the text of an input expected in " + name + ", not ->" + text + "<-");
            IAction entry = Bindings.parse((String) text);
            if (!readGroup(name).accepts(entry))
                throw new IllegalArgumentException("the input ->" + text + "<- is not one of " + name);
            entries.add(entry);
        }
        return entries;
    }

    @Override
    public ActionInputs constrain(ActionInputs value, IOptionValues values) { return value; }

    @Override
    public ActionInputs parse(String text) {
        try {
            return read(new JSONObject(text));
        } catch (JSONException e) {
            throw new IllegalArgumentException(allowed(IOptionValues.DEFAULTS) + " expected, not ->" + text + "<-", e);
        }
    }

    @Override
    public String allowed(IOptionValues values) {
        return "the inputs by group, {\"" + InputScheme.KEYBOARD_MOUSE + "\": [\"key:SPACE\"], \"gamepads\": []}";
    }
}
