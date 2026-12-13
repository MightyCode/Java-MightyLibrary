package io.github.mightycode.mightylib.integrations.discord.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Where the Discord client listens, in the order to try: on Windows the named pipes {@code \\.\pipe\discord-ipc-N};
 * elsewhere the Unix sockets {@code discord-ipc-N} in the first folder that exists among {@code $XDG_RUNTIME_DIR},
 * {@code $TMPDIR}, {@code $TMP}, {@code $TEMP} and {@code /tmp}, then in its folders of the Flatpak and Snap packages
 * of Discord. N goes from 0 to 9 (several clients of Discord, stable and canary, take the next ones).
 */
public final class DiscordPaths {
    public static final int MAX_INDEX = 10;
    static final String NAME = "discord-ipc-";
    static final String[] FOLDER_VARIABLES = {"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"};
    static final String DEFAULT_FOLDER = "/tmp";
    static final String[] PACKAGE_FOLDERS = {"", "app/com.discordapp.Discord", "snap.discord"};

    private DiscordPaths() {}

    /** The paths of this computer, read at each call (Discord may start later). */
    public static List<String> current() {
        return candidates(System.getProperty("os.name", ""), System::getenv,
                path -> Files.isDirectory(path));
    }

    public static boolean isWindows(String osName) {
        return osName.toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /**
     * The paths for this system.
     * @param environment the value of an environment variable, null when absent
     * @param isFolder    whether a folder exists
     */
    static List<String> candidates(String osName, Function<String, String> environment, Predicate<Path> isFolder) {
        List<String> paths = new ArrayList<>(MAX_INDEX * PACKAGE_FOLDERS.length);
        if (isWindows(osName)) {
            for (int i = 0; i < MAX_INDEX; ++i)
                paths.add("\\\\.\\pipe\\" + NAME + i);
            return paths;
        }

        Path folder = Paths.get(DEFAULT_FOLDER);
        for (String variable : FOLDER_VARIABLES) {
            String value = environment.apply(variable);
            if (value == null || value.isEmpty())
                continue;
            Path candidate = Paths.get(value);
            if (isFolder.test(candidate)) {
                folder = candidate;
                break;
            }
        }

        for (String packageFolder : PACKAGE_FOLDERS) {
            Path base = packageFolder.isEmpty() ? folder : folder.resolve(packageFolder);
            for (int i = 0; i < MAX_INDEX; ++i)
                paths.add(base.resolve(NAME + i).toString());
        }
        return paths;
    }
}
