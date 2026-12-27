package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The values chosen before they are applied together. The lists are those of a display: each screen has its
// resolutions, each resolution its rates
@ExtendWith(BareEngineExtension.class)
class OptionDraftTest {
    private static final Option<String> SCREEN = Option.choice("game:screen", "auto", List.of("auto", "large", "small"));
    private static final Option<String> RESOLUTION = Option.choice("game:resolution", "same",
            values -> values.get(SCREEN).equals("small") ? List.of("same", "720") : List.of("same", "720", "1080"));
    private static final Option<String> RATE = Option.choice("game:rate", "same",
            values -> values.get(RESOLUTION).equals("1080") ? List.of("same", "60", "144") : List.of("same", "60"));
    private static final Option<Float> VOLUME = Option.range("game:volume", 1f, 0f, 1f, 0.05f);

    @TempDir
    Path folder;

    private final List<String> effects = new ArrayList<>();
    private EngineOptions options;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        start(true, SCREEN, RESOLUTION, RATE, VOLUME);
    }

    // Each effect notes what it sees of every option
    private void start(boolean strict, Option<?>... declared) {
        List<OptionDeclaration<?>> declarations = new ArrayList<>();
        for (Option<?> option : declared)
            declarations.add(new OptionDeclaration<>(option, (engine, value) -> note(option), "game"));
        create(strict, declarations);
    }

    private void create(boolean strict, List<OptionDeclaration<?>> declarations) {
        options = OptionsAccess.options().create(Engine.current(), declarations,
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), strict);
        OptionsAccess.options().applyEffects(options);
        effects.clear();
    }

    private void note(Option<?> option) {
        effects.add(option.identifier().path() + ": " + options.get(SCREEN) + " " + options.get(RESOLUTION) + " "
                + options.get(RATE));
    }

    @Test
    void nothingChangesInTheEngineBeforeItIsApplied() {
        OptionDraft draft = options.draft();
        assertTrue(draft.isEmpty());
        int version = options.version();

        draft.set(SCREEN, "large");
        draft.set(VOLUME, 0.36f);
        assertEquals("large", draft.get(SCREEN));
        assertEquals(0.35f, draft.get(VOLUME), "the nearest step");
        assertEquals("same", draft.get(RATE), "the one of the engine");
        assertEquals("auto", options.get(SCREEN));
        assertEquals(version, options.version());
        assertEquals(List.of(), effects);
        assertEquals(List.of(SCREEN, VOLUME), draft.options());

        assertThrows(IllegalArgumentException.class, () -> draft.set(SCREEN, "none"));
        assertThrows(IllegalArgumentException.class, () -> draft.set(Option.toggle("game:other", true), false));
        assertThrows(IllegalArgumentException.class, () -> draft.get(Option.toggle("game:volume", true)));
    }

    // An effect that composes several options never sees a mix of the old values and of the new ones
    @Test
    void everyEffectSeesEveryValue() {
        OptionDraft draft = options.draft();
        draft.set(RESOLUTION, "1080");
        draft.set(RATE, "144");
        draft.set(SCREEN, "large");
        draft.apply();
        assertEquals(List.of("screen: large 1080 144", "resolution: large 1080 144", "rate: large 1080 144"), effects);
        assertTrue(draft.isEmpty());
        assertEquals("144", draft.get(RATE));

        effects.clear();
        draft.apply();
        assertEquals(List.of(), effects, "nothing left to apply");
    }

    @Test
    void aValueOfTheEngineIsNotToApply() {
        OptionDraft draft = options.draft();
        draft.set(SCREEN, "large");
        int version = draft.version();
        draft.set(SCREEN, "large");
        assertEquals(version, draft.version());
        draft.set(SCREEN, "auto");
        assertTrue(draft.isEmpty());
        assertNotEquals(version, draft.version());

        options.set(VOLUME, 0.5f);
        draft.reset(VOLUME);
        assertEquals(1f, draft.get(VOLUME));
        assertEquals(List.of(VOLUME), draft.options());
        draft.discard();
        assertEquals(0.5f, draft.get(VOLUME));
        assertTrue(draft.isEmpty());
    }

    // From the screen to its resolution, then to its rate
    @Test
    void aChoiceMadeImpossibleGoesBackToItsDefault() {
        OptionDraft draft = options.draft();
        draft.set(RATE, "60");
        draft.set(RESOLUTION, "1080");
        draft.set(RATE, "144");
        draft.set(SCREEN, "small");
        assertEquals("same", draft.get(RESOLUTION));
        assertEquals("same", draft.get(RATE));
        assertEquals(List.of(SCREEN), draft.options());

        assertThrows(IllegalArgumentException.class, () -> draft.set(RESOLUTION, "1080"));
        draft.set(SCREEN, "large");
        draft.set(RESOLUTION, "1080");
        assertEquals("1080", draft.get(RESOLUTION));
    }

    // What the player did not touch stays as the engine has it, even if the screen chosen has not this resolution
    @Test
    void anOptionNotChosenHereIsLeftAlone() {
        options.set(RESOLUTION, "1080");
        OptionDraft draft = options.draft();
        draft.set(SCREEN, "small");
        assertEquals("1080", draft.get(RESOLUTION));
        assertEquals(List.of(SCREEN), draft.options());
    }

    @Test
    void theEngineCanChangeMeanwhile() {
        OptionDraft draft = options.draft();
        draft.set(RESOLUTION, "1080");
        draft.set(VOLUME, 0.5f);
        int version = draft.version();

        // The same value by a command: nothing left to apply for this option
        options.set(VOLUME, 0.5f);
        assertNotEquals(version, draft.version());
        assertEquals(List.of(RESOLUTION), draft.options());

        // Another screen, which has not the resolution chosen
        options.set(SCREEN, "small");
        assertTrue(draft.isEmpty());
        assertEquals("same", draft.get(RESOLUTION));
    }

    // Alone, and what was only possible with it goes too
    @Test
    void oneOptionIsForgotten() {
        OptionDraft draft = options.draft();
        draft.set(VOLUME, 0.5f);
        draft.set(RESOLUTION, "1080");
        draft.set(RATE, "144");
        int version = draft.version();
        draft.discard(RESOLUTION);
        assertEquals(List.of(VOLUME), draft.options());
        assertEquals("same", draft.get(RATE));
        assertNotEquals(version, draft.version());

        int after = draft.version();
        draft.discard(RESOLUTION);
        assertEquals(after, draft.version(), "nothing to forget");
        assertThrows(IllegalArgumentException.class, () -> draft.discard(Option.toggle("game:other", true)));
    }

    @Test
    void whatIsToConfirmWaitsForItOnceApplied() {
        Option<String> screen = SCREEN.toConfirm();
        start(true, screen, RESOLUTION.toConfirm(), RATE, VOLUME);
        OptionDraft draft = options.draft();
        draft.set(screen, "large");
        draft.set(RESOLUTION, "1080");
        assertEquals(List.of(), options.unconfirmed());
        draft.apply();
        assertEquals(List.of(SCREEN, RESOLUTION), options.unconfirmed());
        assertTrue(options.confirmationTimeLeft() > 0);

        effects.clear();
        options.revert();
        assertEquals(List.of("screen: auto same same", "resolution: auto same same"), effects);
        assertEquals("auto", draft.get(SCREEN));
        assertTrue(draft.isEmpty());
    }

    @Test
    void aChoiceOfThePlayerIsAtOnceInTheEngine() {
        OptionDraft draft = options.draft();
        draft.set(VOLUME, 0.2f);
        assertTrue(draft.choose(VOLUME, 0.5f));
        assertEquals(0.5f, options.get(VOLUME));
        assertTrue(draft.isEmpty(), "it waited before");

        assertFalse(draft.choose(VOLUME, 0.51f), "the nearest step, the one it has: to show again");
        assertEquals(0.5f, options.get(VOLUME));
        assertThrows(IllegalArgumentException.class, () -> draft.choose(Option.toggle("game:other", true), false));
    }

    @Test
    void aChoiceToConfirmWaits() {
        Option<String> screen = SCREEN.toConfirm();
        start(true, screen, RESOLUTION, RATE, VOLUME);
        OptionDraft draft = options.draft();
        // The constant of the code does not say that a plugin made it to confirm
        assertTrue(draft.choose(SCREEN, "large"));
        assertEquals("auto", options.get(SCREEN));
        assertEquals(List.of(SCREEN), draft.options());
        assertTrue(draft.choose(screen, "auto"));
        assertTrue(draft.isEmpty(), "the one of the engine");
        assertEquals(List.of(), effects);
    }

    // The rate is one of the resolution that waits, not of the one of the engine
    @Test
    void aChoiceThatOnlyTheWaitingValuesAllowWaitsWithThem() {
        start(true, SCREEN, RESOLUTION.toConfirm(), RATE, VOLUME);
        OptionDraft draft = options.draft();
        assertTrue(draft.choose(RESOLUTION, "1080"));
        assertTrue(draft.choose(RATE, "144"));
        assertEquals("same", options.get(RATE));
        assertEquals(List.of(RESOLUTION, RATE), draft.options());

        // Possible now too: no longer waits
        assertTrue(draft.choose(RATE, "60"));
        assertEquals("60", options.get(RATE));
        assertEquals(List.of(RESOLUTION), draft.options());
    }

    // The list was shown, then a screen was unplugged
    @Test
    void aChoiceItsListNoLongerHasChangesNothing() {
        List<String> machine = new ArrayList<>(List.of("same", "720", "1080"));
        Option<String> resolution = Option.choice("game:resolution", "same", values -> machine);
        create(true, List.of(new OptionDeclaration<>(resolution, null, "game")));
        OptionDraft draft = options.draft();
        draft.choose(resolution, "720");
        int engine = options.version(), chosen = draft.version();
        machine.remove("1080");
        assertFalse(draft.choose(resolution, "1080"));
        assertEquals("720", draft.get(resolution));
        assertEquals(engine, options.version());
        assertEquals(chosen, draft.version());

        machine.remove("same");
        assertTrue(draft.choose(resolution, "same"), "the default always is allowed");
    }

    @Test
    void aChoiceWhoseEffectFailsIsMadeAndNoLongerWaits() {
        IOptionEffect<Object> failing = (engine, value) -> {
            if (!value.equals("auto"))
                throw new IllegalStateException("no such screen");
        };
        List<OptionDeclaration<?>> declarations = List.of(new OptionDeclaration<>(SCREEN, failing, "game"));
        create(false, declarations);
        assertTrue(options.draft().choose(SCREEN, "large"), "reported");
        options.reset(SCREEN);

        create(true, declarations);
        OptionDraft strict = options.draft();
        strict.set(SCREEN, "small");
        assertThrows(IllegalStateException.class, () -> strict.choose(SCREEN, "large"));
        assertEquals("large", strict.get(SCREEN));
        assertTrue(strict.isEmpty());
    }

    // From 1 to the value of another option
    private static final class BoundType implements OptionType<Integer> {
        private final Option<Integer> max;

        BoundType(Option<Integer> max) { this.max = max; }

        @Override
        public Class<Integer> valueClass() { return Integer.class; }

        @Override
        public Object write(Integer value) { return value; }

        @Override
        public Integer read(Object json) { return ((Number) json).intValue(); }

        @Override
        public Integer constrain(Integer value, IOptionValues values) {
            return Math.max(1, Math.min(values.get(max), value));
        }
    }

    // A type of a game that brings a value to its bound, where a list refuses it: the bound is the one that waits
    @Test
    void aBoundThatOnlyTheWaitingValuesGiveKeepsTheChoiceWithThem() {
        Option<Integer> slots = Option.integer("game:slots", 5, 1, 10).toConfirm();
        Option<Integer> players = Option.of(Identifier.parse("game:players"), new BoundType(slots), 1);
        start(true, SCREEN, RESOLUTION, RATE, slots, players);
        OptionDraft draft = options.draft();
        assertTrue(draft.choose(slots, 10));
        assertTrue(draft.choose(players, 8));
        assertEquals(8, draft.get(players));
        assertEquals(1, options.get(players), "the engine would bring it to 5");

        // The same in both: at once
        assertTrue(draft.choose(players, 4));
        assertEquals(4, options.get(players));
        assertEquals(List.of(slots), draft.options());
        assertFalse(draft.choose(players, 0), "brought to 1");
        assertEquals(1, options.get(players));
    }

    // From its own effect: refused, and what waits still does
    @Test
    void anEffectCannotChooseItsOwnOption() {
        List<OptionDraft> drafts = new ArrayList<>();
        create(true, List.of(new OptionDeclaration<>(SCREEN,
                (engine, value) -> drafts.forEach(draft -> draft.choose(SCREEN, "auto")), "game")));
        OptionDraft draft = options.draft();
        draft.set(SCREEN, "small");
        drafts.add(draft);
        assertThrows(IllegalStateException.class, () -> options.set(SCREEN, "large"));
        assertEquals("small", draft.get(SCREEN));
    }

    @Test
    void theDefaultsAreChosenAtOnceButThoseToConfirm() {
        Option<String> screen = SCREEN.toConfirm();
        start(true, screen, RESOLUTION, RATE, VOLUME);
        options.set(screen, "large");
        options.confirm();
        options.set(RESOLUTION, "720");
        options.set(VOLUME, 0.5f);
        OptionDraft draft = options.draft();
        draft.set(RATE, "60");
        effects.clear();

        draft.chooseDefaults(List.of(SCREEN, RESOLUTION, RATE));
        assertEquals("same", options.get(RESOLUTION));
        assertEquals(0.5f, options.get(VOLUME), "not one of them");
        assertEquals("large", options.get(SCREEN));
        assertEquals("auto", draft.get(SCREEN));
        assertEquals(List.of(SCREEN), draft.options());
        assertEquals(List.of("resolution: large same same"), effects);
        draft.apply();
        assertEquals(List.of(SCREEN), options.unconfirmed());
        assertThrows(IllegalArgumentException.class,
                () -> draft.chooseDefaults(List.of(Option.toggle("game:other", true))));
    }

    // Refused at the start, it stays in the file until the player chooses, even an option to confirm
    @Test
    void theDefaultsForgetAValueRefusedInTheFile() throws IOException {
        Path file = folder.resolve("options/player/game.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"screen\": \"none\", \"volume\": 0.5}");
        ManualExecutor writes = new ManualExecutor();
        options = OptionsAccess.options().create(Engine.current(),
                List.of(new OptionDeclaration<>(SCREEN.toConfirm(), null, "game"),
                        new OptionDeclaration<>(VOLUME, null, "game")),
                PlayerDataTestAccess.withExecutor(folder, writes), true);
        OptionsAccess.options().applyEffects(options);
        assertEquals("auto", options.get(SCREEN));

        OptionDraft draft = options.draft();
        draft.chooseDefaults(List.of(SCREEN));
        assertTrue(draft.isEmpty(), "nothing to confirm");
        writes.runAll();
        assertFalse(Files.readString(file).contains("none"));
        assertTrue(Files.readString(file).contains("0.5"));
    }

    @Test
    void anEffectThatFailsLeavesTheValuesApplied() {
        IOptionEffect<Object> failing = (engine, value) -> {
            if (!value.equals("auto"))
                throw new IllegalStateException("no such screen");
        };
        List<OptionDeclaration<?>> declarations = List.of(new OptionDeclaration<>(SCREEN, failing, "game"),
                new OptionDeclaration<>(RESOLUTION, (engine, value) -> note(RESOLUTION), "game"),
                new OptionDeclaration<>(RATE, null, "game"));
        create(false, declarations);
        OptionDraft draft = options.draft();
        draft.set(SCREEN, "large");
        draft.set(RESOLUTION, "1080");
        draft.apply();
        assertEquals(List.of("resolution: large 1080 same"), effects, "reported, the next ones called");
        assertTrue(draft.isEmpty());

        create(true, declarations);
        OptionDraft strict = options.draft();
        strict.set(SCREEN, "large");
        assertThrows(IllegalStateException.class, strict::apply);
        assertEquals("large", options.get(SCREEN));
        assertTrue(strict.isEmpty());
    }

    // Applied from the effect of one of its options: refused before anything changes
    @Test
    void anEffectCannotApplyItsOwnOption() {
        List<OptionDraft> drafts = new ArrayList<>();
        create(true, List.of(new OptionDeclaration<>(VOLUME, null, "game"),
                new OptionDeclaration<>(SCREEN, (engine, value) -> drafts.forEach(OptionDraft::apply), "game")));
        OptionDraft draft = options.draft();
        draft.set(VOLUME, 0.5f);
        draft.set(SCREEN, "small");
        drafts.add(draft);
        assertThrows(IllegalStateException.class, () -> options.set(SCREEN, "large"));
        assertEquals(1f, options.get(VOLUME));
    }
}
