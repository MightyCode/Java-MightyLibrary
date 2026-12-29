package io.github.mightycode.mightylib.main.internal;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * Where a system keeps the data an application writes for its user, and the names a folder can have there. The names
 * are checked against the rules of Windows on every system: the same game is released on all of them.
 */
public final class PlayerFolders {
    private static final String FORBIDDEN = "\\/:*?\"<>|";
    private static final char REPLACEMENT = '-';

    private PlayerFolders() {}

    /** The folder of this name for the user of this computer. */
    public static Path current(String name) {
        return of(System.getProperty("os.name", ""), System::getenv, System.getProperty("user.home", ""), name);
    }

    /**
     * The same for a given system.
     * @param environment the value of an environment variable, null when it is absent
     */
    public static Path of(String osName, UnaryOperator<String> environment, String home, String name) {
        String os = osName.toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            String appData = environment.apply("APPDATA");
            return appData == null || appData.isBlank() ? Path.of(home, "AppData", "Roaming", name)
                    : Path.of(appData, name);
        }
        if (os.startsWith("mac"))
            return Path.of(home, "Library", "Application Support", name);

        // The specification of the variable ignores a relative path; not Path.isAbsolute, whose answer depends on the
        // system of this program
        String dataHome = environment.apply("XDG_DATA_HOME");
        return dataHome == null || !dataHome.startsWith("/") ? Path.of(home, ".local", "share", name)
                : Path.of(dataHome, name);
    }

    /**
     * The name itself.
     * @throws IllegalArgumentException when a system refuses it as the name of a folder, or when it is not the name of
     * a folder of its own (".", "..")
     */
    public static String checked(String name) {
        String problem = problem(name);
        if (problem != null)
            throw new IllegalArgumentException("The name of the folder of the player ->" + name + "<- " + problem);
        return name;
    }

    /** A name every system accepts, as close as possible to this one; the fallback when it is null or blank. */
    public static String from(String name, String fallback) {
        if (name == null || name.isBlank())
            return fallback;

        StringBuilder folder = new StringBuilder(name);
        for (int i = 0; i < folder.length(); ++i) {
            if (isForbidden(folder.charAt(i)))
                folder.setCharAt(i, REPLACEMENT);
        }
        int last = folder.length() - 1;
        if (isForbiddenAtTheEnd(folder.charAt(last)))
            folder.setCharAt(last, REPLACEMENT);
        if (isReserved(folder.toString()))
            folder.insert(0, REPLACEMENT);
        return folder.toString();
    }

    // Null when none
    private static String problem(String name) {
        if (name.isBlank())
            return "is blank";
        for (int i = 0; i < name.length(); ++i) {
            if (isForbidden(name.charAt(i)))
                return "has a character that a system refuses: " + FORBIDDEN + " or a control character";
        }
        // "." and ".." included
        if (isForbiddenAtTheEnd(name.charAt(name.length() - 1)))
            return "ends with a dot or a space";
        return isReserved(name) ? "is reserved by Windows" : null;
    }

    private static boolean isForbidden(char character) {
        return FORBIDDEN.indexOf(character) >= 0 || Character.isISOControl(character);
    }

    private static boolean isForbiddenAtTheEnd(char character) {
        return character == '.' || character == ' ';
    }

    /** The name of a device of Windows, which can be neither a file nor a folder, whatever follows a dot (NUL.txt). */
    public static boolean isReserved(String name) {
        int dot = name.indexOf('.');
        String base = (dot < 0 ? name : name.substring(0, dot)).trim().toUpperCase(Locale.ROOT);
        return base.matches("CON|PRN|AUX|NUL|(COM|LPT)[0-9]");
    }
}
