package io.github.mightycode.mightylib.inputs.internal;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the inputs (AccessSlot). */
public final class InputsAccess {
    private InputsAccess() {}

    /**
     * The layers of a window: its scene (null) and the screens open over it, any object. The one on top reads the
     * inputs, the others see nothing, as under a focus. The code that runs outside a layer reads as the scene.
     * Without effect on a manager of the game that is not the one of the engine: it has no layer.
     */
    public interface ILayers {
        // The layer that has the inputs from now on: the presses of the tick, those remembered and the times of the
        // actions held are forgotten when it is another one
        void setTop(IInputManager inputs, Object layer);

        // The layer whose code runs from now on; returns the previous one, to give back in a finally block
        Object setReader(IInputManager inputs, Object layer);

        // Whether the code that runs is that of the layer on top, whatever the focus: what reads the raw values of the
        // devices without holding the focus asks it first
        boolean isReaderOnTop(IInputManager inputs);

        // This owner of the focus, a field of the layer on top, gives it up when another layer comes on top. The other
        // owners (the console) keep it
        void endFocusWithLayer(IInputManager inputs, Object owner);

        // A layer closed, or the scene changes: what validates, goes back, pauses or clicks (MenuActions) and is still
        // held reads released until it is, and the presses remembered are forgotten
        void hideHeld(IInputManager inputs);

        // What holds this action reads released until it is, for every other reader, the keys typed included
        void hideHeld(IInputManager inputs, InputAction action);
    }

    private static final AccessSlot<ILayers> LAYERS = new AccessSlot<>(InputManager.class);

    public static ILayers layers() { return LAYERS.get(); }

    public static void setLayers(ILayers access) { LAYERS.set(access); }

    /** The names the texts of the actions give the inputs, for a tool that shows every entry of a binding. */
    public interface INames {
        // Both can be null: without window, the names of no model
        IInputNames of(KeyboardManager keyboard, Gamepad gamepad);
    }

    private static final AccessSlot<INames> NAMES = new AccessSlot<>(InputManager.class);

    public static INames names() { return NAMES.get(); }

    public static void setNames(INames access) { NAMES.set(access); }
}
