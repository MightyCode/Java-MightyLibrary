package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylibdemo.main.ActionId;

import java.util.ArrayList;
import java.util.List;

/**
 * What the zone controls of Inputs2D says of the actions the player can change: their inputs by group, written as the
 * command input bind reads them, those that never change marked, and what the last change did to each. Without GL.
 */
final class ControlsText {
    private static final List<InputAction> ACTIONS = List.of(ActionId.JUMP, ActionId.STRIKE, ActionId.INTERACT);

    private final Controls controls;
    // By action, its line at the last call
    private final List<String> lines = new ArrayList<>();
    private String lastChange = "none";

    ControlsText(Controls controls) {
        this.controls = controls;
        for (InputAction action : ACTIONS)
            lines.add(line(action));
    }

    // "Interact: key:E, key:K (fixed) / button:NORTH"
    private String line(InputAction action) {
        List<String> groups = new ArrayList<>();
        for (InputGroup group : controls.groups(action)) {
            List<String> inputs = new ArrayList<>();
            for (IAction entry : controls.entries(action, group))
                inputs.add(Bindings.format(entry));
            for (IAction entry : controls.imposed(action, group))
                inputs.add(Bindings.format(entry) + " (fixed)");
            groups.add(inputs.isEmpty() ? "-" : String.join(", ", inputs));
        }
        return controls.label(action) + ": " + String.join(" / ", groups);
    }

    /** The text of the zone, after the changes made since the last call, by a command or by the scene. */
    String text() {
        List<String> changes = new ArrayList<>();
        for (int i = 0; i < ACTIONS.size(); ++i) {
            String line = line(ACTIONS.get(i));
            if (!line.equals(lines.get(i))) {
                lines.set(i, line);
                changes.add(line);
            }
        }
        if (!changes.isEmpty())
            lastChange = String.join("; ", changes);
        return "Inputs of the player: keyboard / gamepad\n" + String.join("\n", lines) + "\nLast change: " + lastChange;
    }
}
