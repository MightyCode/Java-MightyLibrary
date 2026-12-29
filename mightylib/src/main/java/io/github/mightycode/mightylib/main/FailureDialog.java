package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLMessageBox;

/*
 * The failure handler of a game that gives none: a message box of the system, which needs neither a window nor OpenGL.
 * It blocks until the player closes it. Without SDL, a line in the log only: never a second failure.
 */
final class FailureDialog implements IFailureHandler {
    // Shows the box; returns null, or why it can't. Replaced in the tests
    interface IMessageBox {
        String show(String title, String message);
    }

    private final IMessageBox box;

    FailureDialog() {
        this(FailureDialog::ShowBySDL);
    }

    FailureDialog(IMessageBox box) {
        this.box = box;
    }

    // SDL shows it before its start as well as after its end; 0: no parent window
    private static String ShowBySDL(String title, String message) {
        return SDLMessageBox.SDL_ShowSimpleMessageBox(SDLMessageBox.SDL_MESSAGEBOX_ERROR, title, message, 0) ? null
                : SDLError.SDL_GetError();
    }

    @Override
    public void failed(EngineFailure failure) {
        try {
            String problem = box.show(failure.projectName(), Message(failure));
            if (problem != null)
                Logger.Warn(Logger.CATEGORY_ENGINE, "The failure can't be shown to the player: " + problem);
        } catch (LinkageError e) {
            // lwjgl-sdl or its natives missing for this platform
            Logger.Warn(Logger.CATEGORY_ENGINE, "The failure can't be shown to the player, SDL is not available: " + e);
        }
    }

    static String Message(EngineFailure failure) {
        StringBuilder message = new StringBuilder(failure.projectName());
        // No screen, or no window with the OpenGL the engine asks for
        if (failure.status() == ListError.LIBRARIES_LOAD_FAIL || failure.status() == ListError.WINDOW_CREATION_FAIL)
            message.append(" could not start.\n\nIt needs a graphics card with OpenGL 3.3: update the driver of your "
                    + "graphics card, then try again.");
        else
            message.append(" has stopped because of an error.");
        if (failure.logFile() != null)
            message.append("\n\nThe details are in this file:\n").append(failure.logFile());
        if (failure.replay() != null)
            message.append("\n\nThe last run is in this one, to send with it:\n").append(failure.replay());
        return message.toString();
    }
}
