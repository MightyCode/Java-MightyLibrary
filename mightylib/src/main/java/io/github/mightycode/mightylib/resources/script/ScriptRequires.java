package io.github.mightycode.mightylib.resources.script;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The scripts a script file asks with a name written in the file ({@code require("common/effect")}), found without
 * running it: a reading of the text that skips the comments and the strings. A name that is computed
 * ({@code require(folder .. name)}) is not found here. The same reading finds what the script names to create
 * entities: the first argument of {@code spawn(} and {@code effect(} (a function or a method), and the
 * {@code set = "..."} inside its {@code components}; and the sounds it plays: the first argument of
 * {@code sound.play(}, {@code sound.playAt(} and {@code playSound(}, and the {@code name = "..."} of the {@code sound}
 * of its {@code components}; and its musics: the first argument of {@code music.play(}; and its particle effects: the
 * first argument of {@code burst(} (a function or a method), and the {@code effect = "..."} inside its
 * {@code components}. The components are a table, or all the tables of a function (its text up to its {@code end}).
 */
final class ScriptRequires {
    private static final String REQUIRE = "require";
    private static final String COMPONENTS = "components";
    private static final String SPAWN = "spawn";
    private static final String EFFECT = "effect";
    private static final String BURST = "burst";
    private static final String SET = "set";
    private static final String SOUND = "sound";
    private static final String MUSIC = "music";
    private static final String PLAY = "play";
    private static final String PLAY_AT = "playAt";
    private static final String PLAY_SOUND = "playSound";
    private static final String NAME = "name";
    private static final String FUNCTION = "function";

    private ScriptRequires() {}

    // One require of a file
    static final class Require {
        final String name;
        // From 1
        final int line;

        Require(String name, int line) {
            this.name = name;
            this.line = line;
        }

        @Override
        public String toString() {
            return name + ":" + line;
        }
    }

    /** What the text of a script says before it runs: its requires, the line of its components, what it creates. */
    static final class Parsed {
        final List<Require> requires;
        // The line of the first "components =" (Thief.components = {...}), 0 for none
        final int componentsLine;
        // The scripts named by spawn("..."), a name given once per call
        final List<Require> spawns;
        // The sets of animations named by effect("...") and by set = "..." in the components
        final List<Require> sets;
        // The sounds named by sound.play("..."), sound.playAt("..."), playSound("...") and by the sound of the components
        final List<Require> sounds;
        // The musics named by music.play("...")
        final List<Require> musics;
        // The particle effects named by burst("...") and by effect = "..." in the components
        final List<Require> particles;

        Parsed(List<Require> requires, int componentsLine, List<Require> spawns, List<Require> sets,
               List<Require> sounds, List<Require> musics, List<Require> particles) {
            this.requires = requires;
            this.componentsLine = componentsLine;
            this.spawns = spawns;
            this.sets = sets;
            this.sounds = sounds;
            this.musics = musics;
            this.particles = particles;
        }
    }

    // The requires of the text of a script, in their order, a name asked twice given twice
    static List<Require> Parse(byte[] source) {
        return Read(source).requires;
    }

    static Parsed Read(byte[] source) {
        Reading reading = new Reading(source);
        List<Require> requires = reading.parse();
        return new Parsed(requires, reading.componentsLine, reading.spawns, reading.sets, reading.sounds,
                reading.musics, reading.particles);
    }

    /**
     * Why this name cannot be the one of a script, with the way to write it; null for a name that can. A script is
     * named by its path under scripts/, with '/', without '.lua' nor '..'.
     */
    static String Refusal(String name) {
        if (name.isEmpty())
            return "an empty name names no script";
        boolean wrong = name.indexOf('.') >= 0 || name.indexOf('\\') >= 0 || name.startsWith("/")
                || name.endsWith("/") || name.contains("//");
        if (!wrong)
            return null;

        String rule = "a script is named by its path under " + ScriptData.FOLDER + "/, with '/' and without '"
                + ScriptData.EXTENSION + "'";
        if (name.contains(".."))
            return rule + ", '..' is refused";

        String fixed = name.replace('\\', '/');
        if (fixed.endsWith(ScriptData.EXTENSION))
            fixed = fixed.substring(0, fixed.length() - ScriptData.EXTENSION.length());
        fixed = fixed.replace('.', '/');
        while (fixed.contains("//"))
            fixed = fixed.replace("//", "/");
        if (fixed.startsWith(ScriptData.FOLDER + "/"))
            fixed = fixed.substring(ScriptData.FOLDER.length() + 1);
        while (fixed.startsWith("/"))
            fixed = fixed.substring(1);
        while (fixed.endsWith("/"))
            fixed = fixed.substring(0, fixed.length() - 1);
        return fixed.isEmpty() ? rule : rule + ": write require(\"" + fixed + "\")";
    }

    private static final class Reading {
        private final byte[] source;
        private int index;
        private int line = 1;
        private int componentsLine;
        private final List<Require> spawns = new ArrayList<>();
        private final List<Require> sets = new ArrayList<>();
        private final List<Require> sounds = new ArrayList<>();
        private final List<Require> musics = new ArrayList<>();
        private final List<Require> particles = new ArrayList<>();
        // The braces open, and those open when the components were assigned: inside them while deeper (-1: not
        // assigned yet, or closed)
        private int depth;
        private int componentsDepth = -1;
        private boolean componentsOpened;
        // The blocks open (function, if, do and repeat, to their end or until), and those open around the function that
        // makes the components: read to its end, whatever its tables; -1 for components that are a table
        private int blocks;
        private int componentsBlocks = -1;
        // The name read is the one of a function being declared (function Door.components)
        private boolean functionName;
        // The braces open when a table was assigned to the sound of the components, -1 outside of this table
        private int soundDepth = -1;
        // The last name read is the module sound, not a field of this name (self.sound)
        private boolean soundModule;
        // The same for the module music
        private boolean musicModule;
        // The start and the end of the text of the last string read
        private int textStart;
        private int textEnd;
        private boolean textEscaped;

        Reading(byte[] source) {
            this.source = source;
        }

        private int at(int position) {
            return position < source.length ? source[position] & 0xFF : -1;
        }

        List<Require> parse() {
            List<Require> requires = new ArrayList<>();
            // The two last characters that are not spaces, outside of the comments
            int previous = -1;
            int beforePrevious = -1;
            while (index < source.length) {
                int character = at(index);
                if (character == '\n') {
                    ++line;
                    ++index;
                } else if (character == ' ' || character == '\t' || character == '\r') {
                    ++index;
                } else if (character == '-' && at(index + 1) == '-') {
                    index += 2;
                    if (!longText()) {
                        while (index < source.length && at(index) != '\n')
                            ++index;
                    }
                } else if (character == '"' || character == '\'') {
                    shortText();
                    beforePrevious = previous;
                    previous = '"';
                } else if (character == '[' && longText()) {
                    beforePrevious = previous;
                    previous = '"';
                } else if (IsNameStart(character)) {
                    int start = index;
                    while (IsNamePart(at(index)))
                        ++index;
                    // table.require(...) and object:require(...) are other functions; "a" .. require(...) is not
                    boolean field = previous == ':' || (previous == '.' && beforePrevious != '.');
                    boolean ofSound = soundModule && previous == '.' && beforePrevious == 'a';
                    boolean ofMusic = musicModule && previous == '.' && beforePrevious == 'a';
                    soundModule = !field && is(start, SOUND);
                    musicModule = !field && is(start, MUSIC);
                    if (!field)
                        readBlock(start);
                    if (!field && index - start == REQUIRE.length() && matches(start, REQUIRE)) {
                        String name = argument(false);
                        if (name != null)
                            requires.add(new Require(name, line));
                    } else if (componentsLine == 0 && index - start == COMPONENTS.length()
                            && matches(start, COMPONENTS) && assigned()) {
                        componentsLine = line;
                        // components = Base.components: no table here, the next one is not the declaration
                        boolean function = assigned(FUNCTION);
                        componentsDepth = function || assignedTable() ? depth : -1;
                        componentsBlocks = function ? blocks : -1;
                        componentsOpened = false;
                    } else if (componentsLine == 0 && functionName && field && is(start, COMPONENTS)) {
                        // function Door.components(props): its own block is open already
                        componentsLine = line;
                        componentsDepth = depth;
                        componentsBlocks = blocks - 1;
                    } else if (index - start == SPAWN.length() && matches(start, SPAWN)) {
                        // entities.spawn(...) and self:spawn(...) alike
                        String name = argument(true);
                        if (name != null)
                            spawns.add(new Require(name, line));
                    } else if (is(start, BURST)) {
                        // entities.burst(...) and self:burst(...) alike
                        String name = argument(true);
                        if (name != null)
                            particles.add(new Require(name, line));
                    } else if (componentsOpened && depth > componentsDepth && is(start, EFFECT) && assigned()) {
                        String name = assignedText();
                        if (name != null)
                            particles.add(new Require(name, line));
                    } else if (index - start == EFFECT.length() && matches(start, EFFECT)) {
                        String name = argument(true);
                        if (name != null)
                            sets.add(new Require(name, line));
                    } else if (is(start, PLAY_SOUND) || (ofSound && (is(start, PLAY) || is(start, PLAY_AT)))) {
                        // Not self.animation:play("clip")
                        String name = argument(true);
                        if (name != null)
                            sounds.add(new Require(name, line));
                    } else if (ofMusic && is(start, PLAY)) {
                        String name = argument(true);
                        if (name != null)
                            musics.add(new Require(name, line));
                    } else if (componentsOpened && depth > componentsDepth && soundDepth < 0 && is(start, SOUND)
                            && assigned() && assignedTable()) {
                        soundDepth = depth;
                    } else if (soundDepth >= 0 && depth == soundDepth + 1 && is(start, NAME) && assigned()) {
                        String name = assignedText();
                        if (name != null)
                            sounds.add(new Require(name, line));
                    } else if (componentsOpened && depth > componentsDepth && index - start == SET.length()
                            && matches(start, SET) && assigned()) {
                        String name = assignedText();
                        if (name != null)
                            sets.add(new Require(name, line));
                    }
                    beforePrevious = previous;
                    previous = 'a';
                } else {
                    if (character == '{') {
                        if (componentsDepth == depth)
                            componentsOpened = true;
                        ++depth;
                    } else if (character == '}') {
                        --depth;
                        if (depth == soundDepth)
                            soundDepth = -1;
                        if (componentsOpened && depth == componentsDepth && componentsBlocks < 0)
                            closeComponents();
                    }
                    if (character != '.' && character != ':')
                        functionName = false;
                    beforePrevious = previous;
                    previous = character;
                    ++index;
                }
            }
            return requires;
        }

        // Counts the blocks by the word just read: the components made by a function end with it
        private void readBlock(int start) {
            if (is(start, FUNCTION)) {
                functionName = true;
                ++blocks;
            } else if (is(start, "if") || is(start, "do") || is(start, "repeat")) {
                ++blocks;
            } else if (is(start, "end") || is(start, "until")) {
                --blocks;
                if (blocks == componentsBlocks)
                    closeComponents();
            }
        }

        private void closeComponents() {
            componentsDepth = -1;
            componentsBlocks = -1;
            componentsOpened = false;
        }

        // The name read, from start to the index, is this word
        private boolean is(int start, String word) {
            return index - start == word.length() && matches(start, word);
        }

        private boolean matches(int start, String word) {
            for (int offset = 0; offset < word.length(); ++offset) {
                if (source[start + offset] != word.charAt(offset))
                    return false;
            }
            return true;
        }

        // Whether the name just read is assigned (=, not ==), on its line: the index stays after the name
        private boolean assigned() {
            int position = index;
            while (at(position) == ' ' || at(position) == '\t')
                ++position;
            return at(position) == '=' && at(position + 1) != '=';
        }

        // This word is assigned to the name just read; the reading goes on right after the name
        private boolean assigned(String word) {
            int savedIndex = index;
            int savedLine = line;
            try {
                skipSpaces();
                ++index;
                skipSpaces();
                return index + word.length() <= source.length && matches(index, word)
                        && !IsNamePart(at(index + word.length()));
            } finally {
                index = savedIndex;
                line = savedLine;
            }
        }

        // A table is assigned to the name just read; the reading goes on right after the name
        private boolean assignedTable() {
            int savedIndex = index;
            int savedLine = line;
            skipSpaces();
            ++index;
            skipSpaces();
            boolean table = at(index) == '{';
            index = savedIndex;
            line = savedLine;
            return table;
        }

        // The plain string assigned to the name just read (set = "lever"), null for anything else; the reading goes on
        // right after the name
        private String assignedText() {
            int savedIndex = index;
            int savedLine = line;
            try {
                skipSpaces();
                ++index;
                skipSpaces();
                int character = at(index);
                if (character == '"' || character == '\'')
                    shortText();
                else if (character != '[' || !longText())
                    return null;
                if (textEscaped)
                    return null;
                String name = new String(source, textStart, textEnd - textStart, StandardCharsets.UTF_8);
                // set = "a" .. b is computed
                skipSpaces();
                return at(index) == '.' ? null : name;
            } finally {
                index = savedIndex;
                line = savedLine;
            }
        }

        // The name after "require", when it is one plain string; first: the first of the arguments of a call with
        // parentheses instead (spawn("a", x, y)). The reading goes on right after the name of the function
        private String argument(boolean first) {
            int savedIndex = index;
            int savedLine = line;
            try {
                skipSpaces();
                boolean parenthesis = at(index) == '(';
                if (first && !parenthesis)
                    return null;
                if (parenthesis) {
                    ++index;
                    skipSpaces();
                }

                int character = at(index);
                if (character == '"' || character == '\'')
                    shortText();
                else if (character != '[' || !longText())
                    return null;
                // An escape is not worth reading: no name of a script needs one
                if (textEscaped)
                    return null;
                String name = new String(source, textStart, textEnd - textStart, StandardCharsets.UTF_8);

                if (parenthesis) {
                    // require("a" .. b) is computed
                    skipSpaces();
                    if (at(index) != ')' && !(first && at(index) == ','))
                        return null;
                }
                return name;
            } finally {
                index = savedIndex;
                line = savedLine;
            }
        }

        private void skipSpaces() {
            while (true) {
                int character = at(index);
                if (character == '\n')
                    ++line;
                else if (character != ' ' && character != '\t' && character != '\r')
                    return;
                ++index;
            }
        }

        // A string between quotes, from its first quote: to the same quote, or the end of the line
        private void shortText() {
            int quote = at(index++);
            textStart = index;
            textEscaped = false;
            while (index < source.length) {
                int character = at(index);
                if (character == quote || character == '\n')
                    break;
                if (character == '\\') {
                    textEscaped = true;
                    ++index;
                    if (at(index) == '\n')
                        ++line;
                }
                ++index;
            }
            textEnd = Math.min(index, source.length);
            if (at(index) == quote)
                ++index;
        }

        // A long bracket [[...]] or [==[...]==] at the index: skipped, true; false (nothing read) when there is none
        private boolean longText() {
            if (at(index) != '[')
                return false;
            int level = 0;
            int position = index + 1;
            while (at(position) == '=') {
                ++level;
                ++position;
            }
            if (at(position) != '[')
                return false;

            index = position + 1;
            // Lua drops a line break right after the opening bracket
            if (at(index) == '\r')
                ++index;
            if (at(index) == '\n') {
                ++line;
                ++index;
            }
            textStart = index;
            textEscaped = false;
            while (index < source.length) {
                int character = at(index);
                if (character == '\n') {
                    ++line;
                } else if (character == ']') {
                    int closing = index + 1;
                    int found = 0;
                    while (at(closing) == '=') {
                        ++found;
                        ++closing;
                    }
                    if (found == level && at(closing) == ']') {
                        textEnd = index;
                        index = closing + 1;
                        return true;
                    }
                }
                ++index;
            }
            textEnd = source.length;
            return true;
        }

        private static boolean IsNameStart(int character) {
            return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z')
                    || character == '_';
        }

        private static boolean IsNamePart(int character) {
            return IsNameStart(character) || (character >= '0' && character <= '9');
        }
    }
}
