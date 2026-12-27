package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.scenes.screen.Screen;

/** The sounds of the screens of the demo, loaded by the batch of the scene that opens them (gui, greenhouse). */
public final class MenuSounds {
    private static final String MOVE = "menumove", VALIDATE = "menuvalidate";

    private MenuSounds() {}

    /** Gives the sounds of the menus to a screen, returned. */
    public static <S extends Screen> S On(S screen) {
        screen.setMoveSound(MOVE).setValidateSound(VALIDATE).setBackSound(VALIDATE);
        return screen;
    }
}
