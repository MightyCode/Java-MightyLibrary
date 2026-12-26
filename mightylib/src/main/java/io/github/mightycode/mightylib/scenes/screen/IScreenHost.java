package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;

// What the stack asks of the scene that has it, of its window and of its engine (SceneHost; the tests have theirs)
interface IScreenHost {
    // The scene: the engine, the window and the color space of its screens
    IView view();

    IInputManager inputs();

    // The time of the game, common to all the contexts of the engine: the name of the pause carries the context
    Clock clock();

    Identifier pauseName();

    void loadBatch(String batch);

    void unloadBatch(String batch);

    // No resource is being loaded
    boolean areResourcesLoaded();

    // No GL element waits to be sent
    boolean areElementsLoaded();

    // The windows opened by the code of this screen
    void closeWindowsOf(Screen screen);
}
