package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.OptionsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The values of the options: read from the files of the player, changed, kept, given back to their default
@ExtendWith(BareEngineExtension.class)
class EngineOptionsTest {
    private static final Option<Boolean> SUBTITLES = Option.toggle("game:subtitles", true).page("Sound");
    private static final Option<Float> VOLUME = Option.range("game:sound.volume", 1f, 0f, 1f, 0.05f).page("Sound");
    private static final Option<Integer> LIVES = Option.integer("game:lives", 3, 1, 9);
    private static final Option<Float> GAMMA = Option.range("game:gamma", 1f, 0.5f, 2f, 0f)
            .scope(EOptionScope.MACHINE).page("Picture");
    private static final Option<Boolean> OF_MOD = Option.toggle("mod:extra", false);
    private static final List<Option<?>> ALL = List.of(SUBTITLES, VOLUME, LIVES, GAMMA, OF_MOD);

    private static final Option<String> MODE = Option.choice("game:mode", "window",
            List.of("window", "borderless", "full")).toConfirm();
    private static final Option<Integer> RATE = Option.integer("game:rate", 60, 1, 500).toConfirm();
    private static final List<Option<?>> TO_CONFIRM = List.of(MODE, LIVES, RATE);

    private static final String PLAYER_FILE = "options/player/game.json";
    private static final String MACHINE_FILE = "options/machine/game.json";

    @TempDir
    Path folder;

    private final ManualExecutor workers = new ManualExecutor();

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    // As a new run of the engine: only the files remain from the previous one
    private EngineOptions start(List<Option<?>> options) {
        workers.runAll();
        List<OptionDeclaration<?>> declarations = new ArrayList<>();
        for (Option<?> option : options)
            declarations.add(new OptionDeclaration<>(option, null, option.identifier().namespace()));
        EngineOptions created = OptionsAccess.options().create(Engine.current(), declarations,
                PlayerDataTestAccess.withExecutor(folder, workers), true);
        OptionsAccess.options().applyEffects(created);
        return created;
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private JSONObject read(String path) throws IOException {
        workers.runAll();
        return new JSONObject(Files.readString(folder.resolve(path)));
    }

    @Test
    void valuesComeBackAtTheNextRun() {
        EngineOptions options = start(ALL);
        assertEquals(true, options.get(SUBTITLES));
        assertTrue(options.isDefault(VOLUME));

        options.set(SUBTITLES, false);
        options.set(VOLUME, 0.35f);
        options.set(LIVES, 12);
        options.set(GAMMA, 1.234f);

        EngineOptions next = start(ALL);
        assertEquals(false, next.get(SUBTITLES));
        assertEquals(0.35f, next.get(VOLUME));
        assertFalse(next.isDefault(VOLUME));
        assertEquals(9, next.get(LIVES));
        assertEquals(1.234f, next.get(GAMMA));
        assertEquals(false, next.get(OF_MOD));
    }

    // A list that depends on another option: the value of the engine is the one read
    @Test
    void aListReadsTheValuesOfTheEngine() {
        Option<String> companion = Option.choice("game:companion", "none", values ->
                values.get(LIVES) > 5 ? List.of("none") : List.of("none", "cat"));
        EngineOptions options = start(List.of(LIVES, companion));
        options.set(companion, "cat");
        options.set(LIVES, 9);
        // Kept, as a resolution the new screen has not
        assertEquals("cat", options.get(companion));
        options.reset(companion);
        assertThrows(IllegalArgumentException.class, () -> options.set(companion, "cat"));
    }

    // One file by namespace and by scope, with what differs from the defaults only
    @Test
    void onlyTheChangedValuesAreWrittenInTheFileOfTheirScope() throws IOException {
        EngineOptions options = start(ALL);
        workers.runAll();
        assertFalse(Files.exists(folder.resolve("options")));

        options.set(VOLUME, 0.5f);
        options.set(GAMMA, 1.5f);
        assertTrue(new JSONObject("{\"sound.volume\": 0.5}").similar(read(PLAYER_FILE)));
        assertFalse(Files.exists(folder.resolve("options/player/mod.json")));
        assertTrue(new JSONObject("{\"gamma\": 1.5}").similar(read(MACHINE_FILE)));

        options.set(VOLUME, 1f);
        assertTrue(read(PLAYER_FILE).isEmpty());
    }

    // A plugin removed, an option of an older version: what the player chose is not lost
    @Test
    void anUnknownKeyStaysInTheFile() throws IOException {
        write(PLAYER_FILE, "{\"old\": [1, 2], \"lives\": 5}");
        write("options/player/removed.json", "{\"kept\": true}");
        EngineOptions options = start(ALL);
        assertEquals(5, options.get(LIVES));

        options.set(LIVES, 6);
        options.resetAll();
        assertTrue(new JSONObject("{\"old\": [1, 2]}").similar(read(PLAYER_FILE)));
        assertEquals("{\"kept\": true}", Files.readString(folder.resolve("options/player/removed.json")));
    }

    // ---- Renamed options ----

    private static final Option<Float> LOUDNESS = Option.range("game:loudness", 1f, 0f, 1f, 0.05f)
            .formerly("game:gain", "game:sound.volume");

    @Test
    void aRenamedOptionKeepsTheValueOfThePlayer() throws IOException {
        write(PLAYER_FILE, "{\"sound.volume\": 0.35, \"lives\": 5}");
        EngineOptions options = start(List.of(LOUDNESS, LIVES));
        assertEquals(0.35f, options.get(LOUDNESS));
        assertTrue(new JSONObject("{\"loudness\": 0.35, \"lives\": 5}").similar(read(PLAYER_FILE)));

        // The value of the former name does not come back
        options.reset(LOUDNESS);
        assertEquals(1f, start(List.of(LOUDNESS, LIVES)).get(LOUDNESS));
    }

    @Test
    void theLatestNameOfARenamedOptionWins() throws IOException {
        write(PLAYER_FILE, "{\"sound.volume\": 0.35, \"gain\": 0.5}");
        assertEquals(0.5f, start(List.of(LOUDNESS)).get(LOUDNESS));
        assertTrue(new JSONObject("{\"loudness\": 0.5}").similar(read(PLAYER_FILE)));

        write(PLAYER_FILE, "{\"sound.volume\": 0.35, \"loudness\": 0.75}");
        assertEquals(0.75f, start(List.of(LOUDNESS)).get(LOUDNESS));
        assertTrue(new JSONObject("{\"loudness\": 0.75}").similar(read(PLAYER_FILE)));
    }

    @Test
    void severalOptionsTakeTheValueOfTheOneTheyReplace() throws IOException {
        Option<Float> music = Option.range("game:music", 1f, 0f, 1f, 0.05f).formerly("game:sound.volume");
        write(PLAYER_FILE, "{\"sound.volume\": 0.35}");
        EngineOptions options = start(List.of(LOUDNESS, music));
        assertEquals(0.35f, options.get(LOUDNESS));
        assertEquals(0.35f, options.get(music));
        assertTrue(new JSONObject("{\"loudness\": 0.35, \"music\": 0.35}").similar(read(PLAYER_FILE)));
    }

    // Another plugin, so another file: what it held goes once the new one is written
    @Test
    void anOptionRenamedFromAnotherNamespace() throws IOException {
        Option<Boolean> extra = Option.toggle("game:extra", false).formerly("mod:extra");
        write("options/player/mod.json", "{\"extra\": true, \"kept\": 1}");
        EngineOptions options = start(List.of(extra));
        assertEquals(true, options.get(extra));
        MainThreadTestAccess.processAll();
        workers.runAll();
        assertTrue(new JSONObject("{\"extra\": true}").similar(read(PLAYER_FILE)));
        assertTrue(new JSONObject("{\"extra\": true, \"kept\": 1}").similar(read("options/player/mod.json")));

        MainThreadTestAccess.processAll();
        assertTrue(new JSONObject("{\"kept\": 1}").similar(read("options/player/mod.json")));
    }

    @Test
    void aNameStillUsedIsNotAFormerOne() throws IOException {
        write(PLAYER_FILE, "{\"sound.volume\": 0.35}");
        EngineOptions options = start(List.of(VOLUME, LOUDNESS));
        assertEquals(0.35f, options.get(VOLUME));
        assertEquals(1f, options.get(LOUDNESS));
        assertTrue(new JSONObject("{\"sound.volume\": 0.35}").similar(read(PLAYER_FILE)));
    }

    @Test
    void formerNamesThatMakeNoSenseAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> LIVES.formerly("game:lives"));
        assertThrows(IllegalArgumentException.class, () -> LIVES.formerly("game:a", "game:a"));
        assertEquals(List.of(), LIVES.formerIdentifiers());
    }

    // ---- Damaged files ----

    @Test
    void aRefusedValueGivesTheDefaultAndStaysUntilTheNextChange() throws IOException {
        write(PLAYER_FILE, "{\"subtitles\": \"yes\", \"lives\": 50, \"sound.volume\": null}");
        EngineOptions options = start(ALL);
        assertEquals(true, options.get(SUBTITLES));
        assertEquals(3, options.get(LIVES));
        assertEquals(1f, options.get(VOLUME));

        options.set(SUBTITLES, false);
        JSONObject file = read(PLAYER_FILE);
        assertEquals(50, file.getInt("lives"));
        assertFalse(file.getBoolean("subtitles"));

        // Set to the value already used: the refused one goes away
        options.set(LIVES, 3);
        assertFalse(read(PLAYER_FILE).has("lives"));
    }

    @Test
    void aFileOfInvalidJsonIsPutAsideAtTheNextChange() throws IOException {
        write(PLAYER_FILE, "{\"lives\": 5");
        EngineOptions options = start(ALL);
        assertEquals(3, options.get(LIVES));
        // Nothing is written by the reading
        workers.runAll();
        assertEquals("{\"lives\": 5", Files.readString(folder.resolve(PLAYER_FILE)));
        assertFalse(Files.exists(folder.resolve(PLAYER_FILE + ".invalid")));

        options.set(LIVES, 4);
        assertEquals(4, read(PLAYER_FILE).getInt("lives"));
        assertEquals("{\"lives\": 5", Files.readString(folder.resolve(PLAYER_FILE + ".invalid")));
        assertEquals(4, start(ALL).get(LIVES));
    }

    @Test
    void aDamagedFileGivesTheValuesBeforeTheLastChange() throws IOException {
        EngineOptions options = start(ALL);
        options.set(LIVES, 5);
        workers.runAll();
        options.set(SUBTITLES, false);
        workers.runAll();
        write(PLAYER_FILE, "{\"lives\": ");

        options = start(ALL);
        assertEquals(5, options.get(LIVES));
        assertEquals(true, options.get(SUBTITLES));
        // The next change starts from them, the copy stays until a valid file replaces it
        options.set(VOLUME, 0f);
        assertEquals(5, read(PLAYER_FILE).getInt("lives"));
        assertEquals(5, read(PLAYER_FILE + ".bak").getInt("lives"));
        options = start(ALL);
        assertEquals(5, options.get(LIVES));
        assertEquals(0f, options.get(VOLUME));
    }

    // A folder in the place of the file: the system refuses to read it, as without the rights
    @Test
    void aFileThatCanNotBeReadIsNeverWritten() throws IOException {
        Files.createDirectories(folder.resolve(PLAYER_FILE));
        EngineOptions options = start(ALL);
        assertEquals(3, options.get(LIVES));

        options.set(LIVES, 4);
        options.set(GAMMA, 2f);
        assertEquals(4, options.get(LIVES));
        // Only the other file is written
        assertEquals(1, workers.size());
        assertEquals(2f, read(MACHINE_FILE).getFloat("gamma"));
        assertTrue(Files.isDirectory(folder.resolve(PLAYER_FILE)));
        assertFalse(Files.exists(folder.resolve(PLAYER_FILE + ".invalid")));
    }

    @Test
    void anOptionGivenBackToItsDefaultFollowsTheNextVersion() {
        EngineOptions options = start(ALL);
        options.set(LIVES, 5);
        options.set(SUBTITLES, false);
        options.set(VOLUME, 0f);
        options.set(GAMMA, 2f);

        options.reset(LIVES);
        assertEquals(3, options.get(LIVES));
        assertEquals(false, options.get(SUBTITLES));
        options.resetPage("Sound");
        assertTrue(options.isDefault(SUBTITLES));
        assertTrue(options.isDefault(VOLUME));
        assertEquals(2f, options.get(GAMMA));
        assertThrows(IllegalArgumentException.class, () -> options.resetPage("Nowhere"));
        options.reset(List.of(LIVES, GAMMA));
        assertTrue(options.isDefault(GAMMA));

        assertEquals(7, start(List.of(LIVES.defaultValue(7))).get(LIVES));
    }

    // The default changed by a plugin: read through the constant of the game
    @Test
    void theOptionOfTheEngineHasTheDefaultOfThePlugins() {
        EngineOptions options = start(List.of(LIVES.defaultValue(7)));
        assertEquals(7, options.get(LIVES));
        assertTrue(options.isDefault(LIVES));
        assertEquals(7, options.registered(LIVES).defaultValue());
        options.set(LIVES, 3);
        assertEquals(3, start(List.of(LIVES.defaultValue(7))).get(LIVES));
    }

    // A screen unplugged: the default now, the choice of the player once it is back
    @Test
    void aChoiceAbsentFromTheMachineIsNotForgotten() throws IOException {
        List<String> screens = new ArrayList<>(List.of("one", "two"));
        Option<String> screen = Option.choice("game:screen", "auto", values -> screens).scope(EOptionScope.MACHINE);
        EngineOptions options = start(List.of(screen, GAMMA));
        options.set(screen, "two");
        assertThrows(IllegalArgumentException.class, () -> options.set(screen, "three"));

        screens.remove("two");
        EngineOptions without = start(List.of(screen, GAMMA));
        assertEquals("auto", without.get(screen));
        without.set(GAMMA, 2f);
        assertEquals("two", read(MACHINE_FILE).getString("screen"));

        screens.add("two");
        EngineOptions back = start(List.of(screen, GAMMA));
        assertEquals("two", back.get(screen));
        // The default is not in the list: allowed all the same
        back.set(screen, "auto");
        assertTrue(back.isDefault(screen));
    }

    // The values are read before the window, the screens are known after it: the list is asked for at the first effects
    @Test
    void theChoicesOfTheMachineAreAskedOnceTheWindowIsOpen() throws IOException {
        write(MACHINE_FILE, "{\"screen\": \"two\", \"device\": \"gone\"}");
        List<String> known = new ArrayList<>();
        Option<String> screen = Option.choice("game:screen", "auto", values -> {
            if (known.isEmpty())
                throw new IllegalStateException("No window yet");
            return known;
        }).scope(EOptionScope.MACHINE);
        Option<String> device = Option.choice("game:device", "auto", values -> known).scope(EOptionScope.MACHINE);
        List<String> seen = new ArrayList<>();
        EngineOptions options = OptionsAccess.options().create(Engine.current(), List.of(
                new OptionDeclaration<>(screen, (engine, value) -> seen.add(value), "game"),
                new OptionDeclaration<>(device, (engine, value) -> seen.add(value), "game")),
                PlayerDataTestAccess.withExecutor(folder, workers), true);
        assertEquals("two", options.get(screen));

        known.addAll(List.of("one", "two"));
        OptionsAccess.options().applyEffects(options);
        assertEquals(List.of("two", "auto"), seen);
        assertEquals("two", options.get(screen));
        assertTrue(options.isDefault(device));
        assertEquals("gone", read(MACHINE_FILE).getString("device"));
    }

    @Test
    void aListOfTheMachineThatFailsGivesTheDefault() throws IOException {
        write(MACHINE_FILE, "{\"screen\": \"two\"}");
        Option<String> screen = Option.choice("game:screen", "auto", values -> {
            throw new IllegalStateException("No list");
        }).scope(EOptionScope.MACHINE);
        assertEquals("auto", start(List.of(screen)).get(screen));
        assertEquals("two", read(MACHINE_FILE).getString("screen"));
    }

    @Test
    void theVersionMovesWithTheValues() {
        EngineOptions options = start(ALL);
        int version = options.version();
        options.set(LIVES, 3);
        assertEquals(version, options.version());
        options.set(LIVES, 4);
        assertNotEquals(version, options.version());
        version = options.version();
        options.reset(LIVES);
        assertNotEquals(version, options.version());
    }

    // ---- Changes to confirm ----

    // Read by the next run only, as after the end of a game that was closed by force
    @Test
    void aChangeToConfirmIsKeptOnceConfirmed() {
        EngineOptions options = start(TO_CONFIRM);
        options.set(MODE, "full");
        options.set(RATE, 144);
        options.set(LIVES, 5);
        assertEquals("full", options.get(MODE));
        assertEquals(List.of(MODE, RATE), options.unconfirmed());

        EngineOptions closed = start(TO_CONFIRM);
        assertEquals("window", closed.get(MODE));
        assertEquals(60, closed.get(RATE));
        assertEquals(5, closed.get(LIVES));

        options.confirm();
        assertEquals(List.of(), options.unconfirmed());
        assertEquals(0, options.confirmationTimeLeft());
        assertEquals("full", options.get(MODE));
        EngineOptions next = start(TO_CONFIRM);
        assertEquals("full", next.get(MODE));
        assertEquals(144, next.get(RATE));
    }

    @Test
    void anUndoneChangeGivesTheConfirmedValueBack() {
        EngineOptions options = start(TO_CONFIRM);
        options.set(MODE, "full");
        options.confirm();

        options.set(MODE, "borderless");
        options.reset(MODE);
        options.set(RATE, 144);
        int version = options.version();
        options.revert();
        assertEquals("full", options.get(MODE));
        assertEquals(60, options.get(RATE));
        assertEquals(List.of(), options.unconfirmed());
        assertNotEquals(version, options.version());
        assertEquals("full", start(TO_CONFIRM).get(MODE));

        // Nothing waits any more: neither changes anything
        version = options.version();
        options.revert();
        options.confirm();
        assertEquals(version, options.version());
    }

    @Test
    void anOptionBackToItsConfirmedValueWaitsNoMore() {
        EngineOptions options = start(TO_CONFIRM);
        options.set(MODE, "full");
        options.set(RATE, 144);
        options.set(MODE, "window");
        assertEquals(List.of(RATE), options.unconfirmed());
        assertEquals(EngineOptions.DEFAULT_CONFIRMATION_SECONDS, options.confirmationTimeLeft());
        options.resetAll();
        assertEquals(List.of(), options.unconfirmed());
        assertEquals(0, options.confirmationTimeLeft());
    }

    @Test
    void theDelayStartsAgainAtEachChangeThenUndoesThem() {
        EngineOptions options = start(TO_CONFIRM);
        tick(options, 100);
        options.setConfirmationSeconds(10);
        options.set(MODE, "full");
        assertEquals(10, options.confirmationTimeLeft());
        // The tick of the change lasts as long as the change
        tick(options, 30);
        assertEquals(10, options.confirmationTimeLeft());
        tick(options, 6);
        assertEquals(4, options.confirmationTimeLeft());

        // The same value and an ordinary option change nothing to the delay
        options.set(MODE, "full");
        options.set(LIVES, 5);
        assertEquals(4, options.confirmationTimeLeft());
        options.set(RATE, 144);
        assertEquals(10, options.confirmationTimeLeft());
        tick(options, 0.01f);
        tick(options, 9);
        assertEquals("full", options.get(MODE));

        tick(options, 1);
        assertEquals("window", options.get(MODE));
        assertEquals(60, options.get(RATE));
        assertEquals(5, options.get(LIVES));
        assertEquals(0, options.confirmationTimeLeft());
        assertThrows(IllegalArgumentException.class, () -> options.setConfirmationSeconds(0));
        assertThrows(IllegalArgumentException.class, () -> options.setConfirmationSeconds(Float.NaN));
    }

    // The value the machine does not have now stays in the file while another one is tried
    @Test
    void anUndoneChangeKeepsTheAbsentChoiceOfTheFile() throws IOException {
        write(MACHINE_FILE, "{\"screen\": \"gone\"}");
        Option<String> screen = Option.choice("game:screen", "auto", values -> List.of("one")).toConfirm()
                .scope(EOptionScope.MACHINE);
        EngineOptions options = start(List.of(screen));
        options.set(screen, "one");
        options.revert();
        assertEquals("auto", options.get(screen));
        assertEquals("gone", read(MACHINE_FILE).getString("screen"));

        // The default asked for: forgotten, there is nothing to confirm
        options.reset(screen);
        assertEquals(List.of(), options.unconfirmed());
        assertTrue(read(MACHINE_FILE).isEmpty());
    }

    private static void tick(EngineOptions options, float seconds) {
        OptionsAccess.options().tick(options, seconds);
    }

    @Test
    void optionsByPageAndByName() {
        EngineOptions options = start(ALL);
        assertEquals(ALL, options.list());
        assertEquals(List.of("Sound", Option.DEFAULT_PAGE, "Picture"), options.pages());
        assertEquals(List.of(SUBTITLES, VOLUME), options.page("Sound"));
        assertEquals(List.of(LIVES), options.match("lives"));
        assertEquals(List.of(OF_MOD), options.match("mod:extra"));
        assertEquals(List.of(), options.match("nothing"));
        assertTrue(options.completions().contains("sound.volume"));
    }

    private EngineOptions start(Registrations registrations) {
        return OptionsAccess.options().create(Engine.current(), registrations.options(), registrations.optionOrder(),
                registrations.optionPages(), PlayerDataTestAccess.withExecutor(folder, workers), true, List.of());
    }

    private static IPlugin plugin(String namespace, Consumer<OptionsSection> register) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { register.accept(registry.options()); }
        };
    }

    // The game orders its volumes and its pages; a mod slips in an option and a page, without knowing the rest
    @Test
    void threePluginsOrderTheOptionsTogether() {
        List<String> effects = new ArrayList<>();
        Option<Float> master = Option.range("mightylib:master", 1f, 0f, 1f, 0f).page("Sound");
        Option<Boolean> muted = Option.toggle("mightylib:muted", false).page("Sound");
        Option<Float> gamma = Option.range("mightylib:gamma", 1f, 0f, 2f, 0f).page("Picture");
        Option<Float> music = Option.range("game:music", 1f, 0f, 1f, 0f).page("Sound");
        Option<Float> sounds = Option.range("game:sounds", 1f, 0f, 1f, 0f).page("Sound");
        Option<Integer> lives = Option.integer("game:lives", 3, 1, 9).page("Game");
        Option<Float> voices = Option.range("mod:voices", 1f, 0f, 1f, 0f).page("Sound");
        Option<Boolean> cheats = Option.toggle("mod:cheats", false).page("Mod");
        IPlugin engine = plugin("mightylib", options -> options.register(gamma, (each, value) -> effects.add("gamma"))
                .register(master, (each, value) -> effects.add("master"))
                .register(muted, (each, value) -> effects.add("muted")));
        IPlugin game = plugin("game", options -> options.register(music, (each, value) -> effects.add("music"))
                .register(sounds, (each, value) -> effects.add("sounds")).register(lives)
                .moveAfter(master, music, sounds).pages("Game", "Sound"));
        IPlugin mod = plugin("mod", options -> options.register(voices, (each, value) -> effects.add("voices"))
                .register(cheats).moveAfter(music, voices).pages("Game", "Mod"));

        EngineOptions options = start(EngineRegistry.Collect(engine, List.of(game, mod)));
        assertEquals(List.of("Game", "Mod", "Sound", "Picture"), options.pages());
        assertEquals(List.of(master, music, voices, sounds, muted), options.page("Sound"));
        assertEquals(List.of(gamma, master, muted, music, sounds, lives, voices, cheats), options.list());

        OptionsAccess.options().applyEffects(options);
        assertEquals(List.of("gamma", "master", "muted", "music", "sounds", "voices"), effects);
        effects.clear();
        options.set(voices, 0f);
        options.set(sounds, 0f);
        options.set(muted, true);
        effects.clear();
        options.resetPage("Sound");
        assertEquals(List.of("muted", "sounds", "voices"), effects, "not in the order of the page");
    }

    // Those of a heading together where the first of them is, whatever the plugin; those without any before
    @Test
    void theOptionsOfAHeadingAreTogether() {
        Option<Boolean> music = Option.toggle("game:music", true).page("Sound").heading("Volumes");
        Option<Boolean> voices = Option.toggle("game:voices", true).page("Sound").heading("Speech");
        Option<Boolean> plain = Option.toggle("game:plain", true).page("Sound");
        Option<Boolean> steps = Option.toggle("game:steps", true).page("Sound").heading("Volumes");
        Option<Boolean> other = Option.toggle("game:other", true).page("Other").heading("Volumes");
        Option<Boolean> wind = Option.toggle("mod:wind", true).page("Sound").heading("Volumes");
        Option<Boolean> bare = Option.toggle("mod:bare", true).page("Sound");
        IPlugin engine = plugin("mightylib", section -> {});
        IPlugin game = plugin("game", section -> section.register(music).register(voices).register(plain)
                .register(steps).register(other));
        IPlugin mod = plugin("mod", section -> section.register(wind).register(bare).moveAfter(music, wind));

        EngineOptions options = start(EngineRegistry.Collect(engine, List.of(game, mod)));
        assertEquals(List.of(plain, bare, music, wind, steps, voices), options.page("Sound"));
        assertEquals(List.of(other), options.page("Other"));
        assertEquals(List.of(music, voices, plain, steps, other, wind, bare), options.list());

        // Moved before the first one of all, a heading comes first
        options = start(EngineRegistry.Collect(engine, List.of(game,
                plugin("mod", section -> section.moveBefore(music, voices)))));
        assertEquals(List.of(plain, voices, music, steps), options.page("Sound"));
    }

    @Test
    void aFirstPageWithoutAnyOptionIsReported() {
        List<LogEntry> logs = new CopyOnWriteArrayList<>();
        ILogListener listener = logs::add;
        Logger.AddListener(listener);
        try {
            IPlugin engine = plugin("mightylib", options -> {});
            // The page of a next plugin, and one whose options are all hidden
            EngineOptions options = start(EngineRegistry.Collect(engine, List.of(
                    plugin("game", section -> section.register(SUBTITLES).register(LIVES.page("Secret").hidden())
                            .pages("Extra", "Nowhere", "Secret")),
                    plugin("mod", section -> section.register(OF_MOD.page("Extra"))))));
            assertEquals(List.of("Extra", "Secret", "Sound"), options.pages());
        } finally {
            Logger.RemoveListener(listener);
        }
        List<String> warnings = new ArrayList<>();
        for (LogEntry entry : logs) {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry.message());
        }
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("Nowhere"), warnings.toString());
    }

    @Test
    void mistakesAreRefused() throws InterruptedException {
        EngineOptions options = start(List.of(LIVES));
        assertThrows(IllegalArgumentException.class, () -> options.get(SUBTITLES));
        assertThrows(IllegalArgumentException.class, () -> options.get(Option.toggle("game:lives", true)));
        assertThrows(NullPointerException.class, () -> options.set(LIVES, null));

        // Read from any thread, changed on the main thread only
        List<Object> seen = new ArrayList<>();
        Thread other = new Thread(() -> {
            seen.add(options.get(LIVES));
            seen.add(assertThrows(IllegalStateException.class, () -> options.set(LIVES, 4)));
        });
        other.start();
        other.join();
        assertEquals(2, seen.size());
        assertEquals(3, options.get(LIVES));
    }
}
