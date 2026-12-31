package io.github.mightycode.mightylib.integrations.links.internal;

import io.github.mightycode.mightylib.integrations.links.ILinkOpener;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLMisc;

import java.io.IOException;

/*
 * The browser of the player by SDL, which needs no SDL_Init for it: ShellExecute on Windows, xdg-open on Linux, the
 * workspace on macOS. Not java.awt.Desktop, which starts AWT beside GLFW and knows few Linux desktops.
 */
public final class SystemBrowser implements ILinkOpener {
    @Override
    public void open(String address) throws IOException {
        try {
            if (!SDLMisc.SDL_OpenURL(address))
                throw new IOException(SDLError.SDL_GetError());
        } catch (LinkageError e) {
            // lwjgl-sdl or its natives missing for this platform
            throw new IOException("SDL is not available: " + e, e);
        }
    }
}
