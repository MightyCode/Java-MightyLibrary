package io.github.mightycode.mightylib.console.internal;

import io.github.mightycode.mightylib.console.Console;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the package console (AccessSlot). */
public final class ConsoleAccess {
    private ConsoleAccess() {}

    public interface IConsoleAccess {
        // The console of the engine, showing its log (created by the plugin of the engine)
        Console create(Engine engine, ConsoleLog log, Commands commands, String fontName);

        // The view of the console detached in its own window
        boolean isConsole(WindowView view);
    }

    private static final AccessSlot<IConsoleAccess> CONSOLE = new AccessSlot<>(Console.class);

    public static IConsoleAccess console() { return CONSOLE.get(); }

    public static void setConsole(IConsoleAccess access) { CONSOLE.set(access); }
}
