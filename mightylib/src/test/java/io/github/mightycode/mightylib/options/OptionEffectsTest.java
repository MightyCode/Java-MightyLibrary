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

// The effects of the options: their first call, the changes, a failure, a change made by an effect
@ExtendWith(BareEngineExtension.class)
class OptionEffectsTest {
    private static final Option<Integer> FIRST = Option.integer("game:first", 1, 0, 9);
    private static final Option<Integer> SECOND = Option.integer("game:second", 2, 0, 9);
    private static final Option<Integer> FIRST_TO_CONFIRM = FIRST.toConfirm();
    private static final Option<Integer> SECOND_TO_CONFIRM = SECOND.toConfirm();

    @TempDir
    Path folder;

    private final List<String> calls = new ArrayList<>();

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private EngineOptions create(boolean strict, IOptionEffect<Integer> first, IOptionEffect<Integer> second) {
        return create(strict, FIRST, first, SECOND, second);
    }

    private EngineOptions createToConfirm(boolean strict, IOptionEffect<Integer> first, IOptionEffect<Integer> second) {
        return create(strict, FIRST_TO_CONFIRM, first, SECOND_TO_CONFIRM, second);
    }

    private EngineOptions create(boolean strict, Option<Integer> firstOption, IOptionEffect<Integer> first,
                                 Option<Integer> secondOption, IOptionEffect<Integer> second) {
        return OptionsAccess.options().create(Engine.current(),
                List.of(new OptionDeclaration<>(firstOption, first, "game"),
                        new OptionDeclaration<>(secondOption, second, "game")),
                PlayerDataTestAccess.withExecutor(folder, new ManualExecutor()), strict);
    }

    private IOptionEffect<Integer> recorded(String name) {
        return (engine, value) -> {
            assertSame(Engine.current(), engine);
            calls.add(name + " " + value);
        };
    }

    @Test
    void calledOnceAtTheStartThenAtEachChange() {
        EngineOptions options = create(true, recorded("first"), recorded("second"));
        // A service changes an option while it is created: the first call reads the value
        options.set(SECOND, 5);
        assertEquals(List.of(), calls);

        OptionsAccess.options().applyEffects(options);
        assertEquals(List.of("first 1", "second 5"), calls);

        calls.clear();
        options.set(FIRST, 1);
        options.set(FIRST, 4);
        options.set(FIRST, 4);
        options.set(FIRST, 99);
        options.reset(SECOND);
        options.resetAll();
        assertEquals(List.of("first 4", "first 9", "second 2", "first 1"), calls);
    }

    @Test
    void aFailureIsReportedAndTheNextOnesAreCalled() {
        EngineOptions options = create(false, (engine, value) -> {
            throw new IllegalArgumentException("Failure of the test");
        }, recorded("second"));
        OptionsAccess.options().applyEffects(options);
        assertEquals(List.of("second 2"), calls);

        options.set(FIRST, 3);
        assertEquals(3, options.get(FIRST));
    }

    @Test
    void aFailureIsThrownInStrictMode() {
        EngineOptions options = create(true, (engine, value) -> {
            if (value > 1)
                throw new IllegalArgumentException("Failure of the test");
        }, recorded("second"));
        OptionsAccess.options().applyEffects(options);

        assertThrows(IllegalArgumentException.class, () -> options.set(FIRST, 3));
        assertEquals(3, options.get(FIRST));
        // The effect is over: the option can still change
        options.set(FIRST, 0);
        assertEquals(0, options.get(FIRST));
    }

    // An effect that composes several options: never called between two values of the same reset or undoing
    @Test
    void theValuesOfABatchChangeBeforeTheEffects() {
        EngineOptions[] options = new EngineOptions[1];
        IOptionEffect<Integer> both = (engine, value) -> calls.add(options[0].get(FIRST) + " " + options[0].get(SECOND));
        options[0] = createToConfirm(true, both, both);
        OptionsAccess.options().applyEffects(options[0]);
        options[0].set(FIRST, 5);
        options[0].set(SECOND, 6);

        calls.clear();
        options[0].revert();
        assertEquals(List.of("1 2", "1 2"), calls);

        options[0].set(FIRST, 5);
        options[0].set(SECOND, 6);
        options[0].confirm();
        calls.clear();
        options[0].resetPage(Option.DEFAULT_PAGE);
        assertEquals(List.of("1 2", "1 2"), calls);
        options[0].revert();
        assertEquals(List.of("1 2", "1 2", "5 6", "5 6"), calls);
    }

    // A service or the effect of another option at the start: the player did not change anything
    @Test
    void aChangeOfTheStartAsksForNoConfirmation() {
        EngineOptions[] options = new EngineOptions[1];
        options[0] = createToConfirm(true, recorded("first"), (engine, value) -> options[0].set(FIRST, value));
        options[0].set(SECOND, 7);
        assertEquals(List.of(), options[0].unconfirmed());
        OptionsAccess.options().applyEffects(options[0]);
        assertEquals(List.of("first 1", "first 7"), calls);
        assertEquals(List.of(), options[0].unconfirmed());
        assertEquals(0, options[0].confirmationTimeLeft());
    }

    @Test
    void aFailureWhileUndoingLeavesTheConfirmedValues() {
        IOptionEffect<Integer> failing = (engine, value) -> {
            if (!calls.isEmpty())
                throw new IllegalArgumentException("Failure of the test");
        };
        for (boolean strict : new boolean[]{false, true}) {
            calls.clear();
            EngineOptions options = createToConfirm(strict, failing, recorded("second"));
            OptionsAccess.options().applyEffects(options);
            calls.clear();
            options.set(FIRST, 5);
            options.set(SECOND, 6);

            if (strict)
                assertThrows(IllegalArgumentException.class, options::revert);
            else
                options.revert();
            assertEquals(strict ? List.of("second 6") : List.of("second 6", "second 2"), calls);
            assertEquals(1, options.get(FIRST));
            assertEquals(2, options.get(SECOND));
            assertEquals(List.of(), options.unconfirmed());
        }
    }

    @Test
    void anEffectCanNotUndoItsOwnChange() {
        EngineOptions[] options = new EngineOptions[1];
        options[0] = createToConfirm(true, (engine, value) -> {
            if (value == 5)
                options[0].revert();
        }, recorded("second"));
        OptionsAccess.options().applyEffects(options[0]);
        assertThrows(IllegalStateException.class, () -> options[0].set(FIRST, 5));
        assertEquals(List.of(FIRST), options[0].unconfirmed());
        options[0].revert();
        assertEquals(1, options[0].get(FIRST));
    }

    // One option follows another; an option never changes itself, directly or by the effect of another one
    @Test
    void anEffectChangesTheOtherOptionsOnly() {
        EngineOptions[] options = new EngineOptions[1];
        options[0] = create(true, (engine, value) -> {
            calls.add("first " + value);
            options[0].set(SECOND, value);
        }, recorded("second"));
        OptionsAccess.options().applyEffects(options[0]);
        assertEquals(List.of("first 1", "second 1"), calls);
        options[0].set(FIRST, 6);
        assertEquals(6, options[0].get(SECOND));

        EngineOptions own = create(true, (engine, value) -> options[0].set(FIRST, value + 1), recorded("second"));
        options[0] = own;
        assertThrows(IllegalStateException.class, () -> OptionsAccess.options().applyEffects(own));

        EngineOptions loop = create(true, (engine, value) -> options[0].set(SECOND, value + 1),
                (engine, value) -> options[0].set(FIRST, value + 1));
        options[0] = loop;
        assertThrows(IllegalStateException.class, () -> {
            OptionsAccess.options().applyEffects(loop);
            loop.set(FIRST, 8);
        });
    }
}
