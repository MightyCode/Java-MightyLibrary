package io.github.mightycode.mightylib.main.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/**
 * The versions written by the build in a file of the classpath, where Maven replaces @project.version@: that of the
 * game (the filtering of mightylib-game-parent) and that of the engine. A file rather than the manifest, which only
 * exists in a jar. META-INF/mightylib is not a package: read as well when the program is made of modules.
 */
public final class BuildVersions {
    static final String GAME_FILE = "META-INF/mightylib/game.properties";
    static final String ENGINE_FILE = "META-INF/mightylib/engine.properties";
    private static final String KEY = "version";
    // Written at the start of a file by some editors (PowerShell, Notepad): not a part of the key
    private static final String UTF8_BOM = "\uFEFF";

    // The classpath does not change: read once, when they are first asked
    private static final class Holder {
        private static final Found GAME = Read(BuildVersions.class.getClassLoader(), GAME_FILE);
        private static final Found ENGINE = Read(BuildVersions.class.getClassLoader(), ENGINE_FILE);
    }

    private BuildVersions() {}

    /** What a file gives: its version, or the problem to report; neither without file. */
    public static final class Found {
        private final String version;
        private final String problem;

        private Found(String version, String problem) {
            this.version = version;
            this.problem = problem;
        }

        /** Null when unknown. */
        public String version() {
            return version;
        }

        /** Null when none; there may be a version all the same (several files). */
        public String problem() {
            return problem;
        }
    }

    public static Found Game() {
        return Holder.GAME;
    }

    public static Found Engine() {
        return Holder.ENGINE;
    }

    /** The version of the first of these files the loader finds; the others are only compared with it. */
    static Found Read(ClassLoader loader, String file) {
        List<URL> urls;
        try {
            urls = Collections.list(loader.getResources(file));
        } catch (IOException e) {
            return new Found(null, file + " can't be looked for (" + e + "): the version is unknown");
        }
        if (urls.isEmpty())
            return new Found(null, null);

        String version;
        try {
            version = ReadVersion(urls.get(0));
        } catch (IOException | IllegalArgumentException e) {
            return new Found(null, urls.get(0) + " can't be read (" + e + "): the version is unknown");
        }
        if (version.isEmpty())
            return new Found(null, urls.get(0) + " has no \"" + KEY + "\": the version is unknown, the file has the "
                    + "line " + KEY + "=@project.version@");
        if (!IsReplaced(version))
            return new Found(null, urls.get(0) + ": \"" + version + "\" was not replaced by the build, the version is "
                    + "unknown. Reload the Maven projects in the IDE, or check that the pom filters this file"
                    + (file.equals(GAME_FILE) ? " (the resources of mightylib-game-parent)" : ""));
        return new Found(version, Conflict(urls, version, file.equals(GAME_FILE)));
    }

    // The files of other versions, null when none: a library that has kept the file of a game, or two engines
    private static String Conflict(List<URL> urls, String version, boolean game) {
        List<String> others = new ArrayList<>();
        for (URL url : urls.subList(1, urls.size())) {
            String other;
            try {
                other = ReadVersion(url);
            } catch (IOException | IllegalArgumentException e) {
                other = "unreadable";
            }
            if (!other.equals(version))
                others.add(url + " (" + other + ")");
        }
        if (others.isEmpty())
            return null;
        return "Several versions of the " + (game ? "game" : "engine") + " in the classpath: " + version
                + " is used, from " + urls.get(0) + ", not " + String.join(", ", others)
                + (game ? ". EngineConfig.setProjectVersion chooses one" : ". Keep a single jar of mightylib");
    }

    private static boolean IsReplaced(String version) {
        return version.indexOf('@') < 0 && !version.contains("${");
    }

    // Empty without version
    private static String ReadVersion(URL url) throws IOException {
        URLConnection connection = url.openConnection();
        // The jar is not kept open by the cache of the connections
        connection.setUseCaches(false);
        String text;
        try (InputStream stream = connection.getInputStream()) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Properties properties = new Properties();
        properties.load(new StringReader(text.startsWith(UTF8_BOM) ? text.substring(UTF8_BOM.length()) : text));
        return properties.getProperty(KEY, "").strip();
    }
}
