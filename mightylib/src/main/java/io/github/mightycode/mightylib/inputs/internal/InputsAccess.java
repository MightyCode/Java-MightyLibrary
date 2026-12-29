package io.github.mightycode.mightylib.inputs.internal;

import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Collection;
import java.util.function.Consumer;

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

        // These owners give it up now: the scene changes, which is no change of layer (null for every scene)
        void endLayerFocuses(IInputManager inputs);

        // A layer closed, or the scene changes: what validates, goes back, pauses or clicks (MenuActions) and is still
        // held reads released until it is, and the presses remembered are forgotten
        void hideHeld(IInputManager inputs);

        // What holds this action reads released until it is, for every other reader, the keys typed included
        void hideHeld(IInputManager inputs, InputAction action);

        // The same for one input, that no action may have
        void hideHeld(IInputManager inputs, IAction entry);
    }

    private static final AccessSlot<ILayers> LAYERS = new AccessSlot<>(InputManager.class);

    public static ILayers layers() { return LAYERS.get(); }

    public static void setLayers(ILayers access) { LAYERS.set(access); }

    /** The inputs the player chooses, for the engine that has them. */
    public interface IControlsAccess {
        // Those of the last run, settled at once against the actions of now. Before the windows
        Controls create(InputRegistry registry, EngineOptions options);

        // Who binds the actions again when their inputs change: every window
        void setWindows(Controls controls, Consumer<Collection<InputAction>> windows);

        // An option of an action changed (its effect): the windows follow, once for a change of several
        void apply(Controls controls);
    }

    private static final AccessSlot<IControlsAccess> CONTROLS = new AccessSlot<>(Controls.class);

    public static IControlsAccess controls() { return CONTROLS.get(); }

    public static void setControls(IControlsAccess access) { CONTROLS.set(access); }

    /** What the registration of the plugins gives the registry beside the actions, the axes and the schemes. */
    public interface IRegistryAccess {
        // Before the freeze, which checks them
        void setRules(InputRegistry registry, ControlRules rules);

        // One of EngineActions: the player never changes it
        boolean isOfEngine(InputAction action);
    }

    private static final AccessSlot<IRegistryAccess> REGISTRY = new AccessSlot<>(InputRegistry.class);

    public static IRegistryAccess registry() { return REGISTRY.get(); }

    public static void setRegistry(IRegistryAccess access) { REGISTRY.set(access); }

    /** What the devices gave to one tick (DeviceFrame), written as its differences from the previous one. */
    public interface IDeviceFrame {
        void write(DataOutput out, IDeviceFrame previous) throws IOException;

        // Over the frame of the previous tick
        // throws IOException for a content no tick can give (damaged file)
        void read(DataInput in) throws IOException;

        // The frame before a take: whole, with what is held since before the scene
        void writeStart(DataOutput out) throws IOException;

        // Over a new frame
        void readStart(DataInput in) throws IOException;
    }

    /** The devices of a window recorded, and replaced by those of a recording (replay). Main thread. */
    public interface IDevicesAccess {
        // False for a manager of the game that is not the one of the engine: its devices are not known
        boolean isRecordable(IInputManager inputs);

        // Nothing pressed, no gamepad
        IDeviceFrame newFrame();

        // The devices of the tick, once the inputs are updated; the simulations are part of them
        void capture(IInputManager inputs, boolean focused, IDeviceFrame into);

        // The start of a replay: as if this frame was the one of the previous tick. Read until the next replay call
        void start(IInputManager inputs, IDeviceFrame before);

        // The next updates of the inputs read this frame in place of the devices and of the simulations; null: the
        // devices again, what the replay held is released
        void replay(IInputManager inputs, IDeviceFrame frame);

        // Whether the window had the focus in this frame
        boolean isFocused(IDeviceFrame frame);

        // The key of the real keyboard now, a replay or not; false when the real devices are ignored
        boolean isRealKeyDown(IInputManager inputs, int key);
    }

    private static final AccessSlot<IDevicesAccess> DEVICES = new AccessSlot<>(InputManager.class);

    public static IDevicesAccess devices() { return DEVICES.get(); }

    public static void setDevices(IDevicesAccess access) { DEVICES.set(access); }
}
