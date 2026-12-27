package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.main.PlayerDataTestAccess;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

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
