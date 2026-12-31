package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

import java.util.Map;

// What the stack asks of the scene that has it, of its window and of its engine (SceneHost; the tests have theirs)
interface IScreenHost {
    // The scene: the engine, the window and the color space of its screens
    IView view();

    IInputManager inputs();

    // The time of the game, common to all the contexts of the engine: the name of the pause carries the context
    Clock clock();

    // The real time of the last tick, whatever the pause
    float realSeconds();

    // Where the frame drawn now is between the two last ticks
    float tickFraction();

    Identifier pauseName();

    ScreenRegistry registry();

    // Another scene is asked: this one is left at the beginning of the next tick
    boolean isSceneChangePending();

    // The person is still in the windows of the scene
    boolean isFocused();

    void loadBatch(String batch);

    void unloadBatch(String batch);

    // Everything of this batch is read and on the card, whatever else is loading
    boolean isBatchReady(String batch);

    // The GL elements that wait to be sent, whoever asked for them, each with how many ask for it now
    Map<Object, Integer> waitingElements();

    // The sound of this name, null for none
    SoundData findSound(String name);

    void playSound(SoundData sound);

    // The cursor of the window is shown for the screens, or is as the game wants it
    void showCursor(boolean shown);

    // A camera of the window at the origin: in units of the game, or in pixels of the virtual screen
    Camera2D createCamera(boolean inUnits);

    // The windows opened by the code of this screen
    void closeWindowsOf(Screen screen);
}
