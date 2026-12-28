package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.options.IOptionValues.DEFAULTS;
import static org.junit.jupiter.api.Assertions.*;

// The declaration of an option: its types (bounds, steps, choices, texts), its default, its description
class OptionTest {
    private enum EDifficulty { EASY, NORMAL, VERY_HARD }

    private static <T> T reread(Option<T> option, T value) {
        JSONObject json = new JSONObject().put("value", option.type().write(value));
        return option.type().read(new JSONObject(json.toString()).get("value"));
    }

    @Test
    void aToggleIsWrittenAsABoolean() {
        Option<Boolean> option = Option.toggle("game:subtitles", true);
        assertEquals(true, option.defaultValue());
        assertEquals(false, reread(option, false));
        assertEquals(true, option.type().parse("ON"));
        assertEquals(false, option.type().parse("false"));
        assertEquals("off", option.type().format(false));
        assertThrows(IllegalArgumentException.class, () -> option.type().read("true"));
        assertThrows(IllegalArgumentException.class, () -> option.type().parse("maybe"));
    }

    @Test
    void aRangeKeepsItsBoundsAndItsSteps() {
        Option<Float> option = Option.range("game:volume", 0.8f, 0f, 1f, 0.05f);
        OptionType<Float> type = option.type();
        assertEquals(1f, type.constrain(3f, DEFAULTS));
        assertEquals(0f, type.constrain(-3f, DEFAULTS));
        assertEquals(0f, type.constrain(-0f, DEFAULTS));
        assertEquals(0.35f, type.constrain(0.36f, DEFAULTS));
        assertNull(type.constrain(Float.NaN, DEFAULTS));
        // Each step is exactly the number a person would write, and comes back from the file
        for (int i = 0; i <= 20; ++i) {
            float step = type.constrain(i / 20f + 0.01f, DEFAULTS);
            assertEquals(Float.parseFloat(String.format(java.util.Locale.ROOT, "%.2f", i / 20.0)), step);
            assertEquals(step, reread(option, step));
        }
        assertEquals(0.35f, type.read(0.36));
        assertThrows(IllegalArgumentException.class, () -> type.read(1.5));
        assertThrows(IllegalArgumentException.class, () -> type.read("0.5"));
        assertEquals(0.5f, type.parse("0.5"));
        assertThrows(IllegalArgumentException.class, () -> type.parse("loud"));

        // Without step, any number; a last step shorter than the others stops at the bound
        assertEquals(0.123f, Option.range("game:any", 0f, 0f, 1f, 0f).type().constrain(0.123f, DEFAULTS));
        assertEquals(1f, Option.range("game:short", 0f, 0f, 1f, 0.3f).type().constrain(1f, DEFAULTS));
        assertEquals(1f, Option.range("game:over", 0f, 0f, 1f, 0.4f).type().constrain(0.99f, DEFAULTS));
    }

    @Test
    void anIntegerRefusesFractionsAndBounds() {
        OptionType<Integer> type = Option.integer("game:lives", 3, 1, 9).type();
        assertEquals(9, type.constrain(12, DEFAULTS));
        assertEquals(4, type.read(4));
        assertEquals(4, type.read(4.0));
        assertThrows(IllegalArgumentException.class, () -> type.read(4.5));
        assertThrows(IllegalArgumentException.class, () -> type.read(10));
        assertThrows(IllegalArgumentException.class, () -> type.read(1e30));
    }

    @Test
    void aChoiceIsWrittenByItsIdentifier() {
        Option<EDifficulty> option = Option.choice("game:difficulty", EDifficulty.NORMAL);
        assertEquals("very_hard", option.type().write(EDifficulty.VERY_HARD));
        assertEquals(EDifficulty.VERY_HARD, reread(option, EDifficulty.VERY_HARD));
        assertEquals(List.of("easy", "normal", "very_hard"), option.type().completions(DEFAULTS));
        assertThrows(IllegalArgumentException.class, () -> option.type().read("extreme"));

        // A text that looks like a number stays a text
        Option<String> frames = Option.choice("game:frames", "60", List.of("30", "60"));
        assertEquals("30", frames.type().parse("30"));
        assertNull(frames.type().constrain("31", DEFAULTS));
        assertThrows(IllegalArgumentException.class, () -> frames.type().read(30));
        assertThrows(IllegalArgumentException.class, () -> Option.choice("game:twice", "a", List.of("a", "a")));
    }

    // A list may depend on another option, read in the values given: those of the engine or of a player who chooses
    @Test
    void aChoiceFollowsTheOtherOptions() {
        Option<EDifficulty> difficulty = Option.choice("game:difficulty", EDifficulty.NORMAL);
        Option<String> companion = Option.choice("game:companion", "none", values ->
                values.get(difficulty) == EDifficulty.VERY_HARD ? List.of("none") : List.of("none", "cat", "owl"));
        assertEquals("cat", companion.type().constrain("cat", DEFAULTS));
        IOptionValues hard = with(difficulty, EDifficulty.VERY_HARD);
        assertNull(companion.type().constrain("cat", hard));
        assertEquals(List.of("none"), companion.type().completions(hard));
        assertEquals("none", companion.type().allowed(hard));
    }

    // The defaults, but one
    private static <V> IOptionValues with(Option<V> changed, V value) {
        return new IOptionValues() {
            @Override
            @SuppressWarnings("unchecked") // The option is the one changed
            public <T> T get(Option<T> option) {
                return option.equals(changed) ? (T) value : option.defaultValue();
            }
        };
    }

    @Test
    void theTextOfAValueIsForThePlayer() {
        assertEquals("On", Option.toggle("game:subtitles", true).text(true));
        assertEquals("Off", Option.toggle("game:subtitles", true).text(false));
        assertEquals("Very hard", Option.choice("game:difficulty", EDifficulty.NORMAL).text(EDifficulty.VERY_HARD));
        assertEquals("4", Option.integer("game:lives", 3, 1, 9).text(4));

        Option<Float> volume = Option.range("game:volume", 0.8f, 0f, 1f, 0.05f);
        assertEquals("0.35", volume.text(0.35f));
        assertEquals("35 %", volume.valueText(RangeType::Percent).text(0.35f));
        // A text missing says of which option
        String message = assertThrows(NullPointerException.class,
                () -> volume.valueText(value -> null).text(1f)).getMessage();
        assertTrue(message.contains("game:volume"), message);
    }

    // Dimmed, not refused: the condition is only told
    @Test
    void theConditionReadsTheValuesGiven() {
        Option<Boolean> subtitles = Option.toggle("game:subtitles", true);
        Option<Float> size = Option.range("game:subtitles.size", 1f, 1f, 2f, 0f);
        assertTrue(size.isEnabled(DEFAULTS));
        Option<Float> conditional = size.enabledWhen(values -> values.get(subtitles));
        assertTrue(conditional.isEnabled(DEFAULTS));
        assertFalse(conditional.isEnabled(with(subtitles, false)));
    }

    // The list of now, at each call; an absent text is read and tells it is absent
    @Test
    void aChoiceOfTheMachineFollowsItsFunction() {
        List<String> machine = new ArrayList<>(List.of("first"));
        ChoiceType<String> type = (ChoiceType<String>) Option.choice("game:screen", "auto", values -> machine).type();
        assertTrue(type.isDynamic());
        assertEquals("second", type.read("second"));
        assertNull(type.constrain("second", DEFAULTS));
        machine.add("second");
        assertEquals("second", type.constrain("second", DEFAULTS));
        assertEquals(List.of("first", "second"), type.choices(DEFAULTS));
    }

    @Test
    void aDefaultNotAllowedIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Option.range("game:a", 2f, 0f, 1f, 0f));
        assertThrows(IllegalArgumentException.class, () -> Option.range("game:a", 0.33f, 0f, 1f, 0.05f));
        assertThrows(IllegalArgumentException.class, () -> Option.range("game:a", 0f, 1f, 0f, 0f));
        assertThrows(IllegalArgumentException.class, () -> Option.integer("game:a", 0, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> Option.choice("game:a", "c", List.of("a", "b")));
        assertThrows(IllegalArgumentException.class, () -> Option.toggle("no_namespace", true));
    }

    @Test
    void theDescriptionGivesAnotherOptionOfTheSameIdentifier() {
        Option<Boolean> plain = Option.toggle("game:subtitles", true);
        assertEquals("subtitles", plain.label());
        assertEquals(Option.DEFAULT_PAGE, plain.page());
        assertEquals(EOptionScope.PLAYER, plain.scope());
        assertEquals("", plain.heading());

        Option<Boolean> described = plain.label("Subtitles").description("The text of the voices").page("Sound").heading("Voices")
                .scope(EOptionScope.MACHINE).toConfirm().hidden().valueText(on -> on ? "Shown" : "Hidden")
                .enabledWhen(values -> false).defaultValue(false);
        assertTrue(described.needsConfirmation());
        assertTrue(described.isHidden());
        assertFalse(plain.isHidden());
        assertEquals("Shown", described.text(true));
        assertFalse(described.isEnabled(DEFAULTS));
        assertEquals("Subtitles", described.label());
        assertEquals("The text of the voices", described.description());
        assertEquals("Sound", described.page());
        assertEquals("Voices", described.heading());
        assertEquals("", described.heading("").heading());
        assertEquals(EOptionScope.MACHINE, described.scope());
        assertEquals(false, described.defaultValue());
        assertEquals(true, plain.defaultValue());
        assertEquals(plain, described);
        assertEquals(plain.hashCode(), described.hashCode());
        assertThrows(IllegalArgumentException.class, () -> plain.label(""));
    }

    // A type of a game: a text of at most three letters
    @Test
    void aGameGivesItsOwnType() {
        OptionType<String> initials = new OptionType<>() {
            @Override
            public Class<String> valueClass() { return String.class; }

            @Override
            public Object write(String value) { return value; }

            @Override
            public String read(Object json) { return constrain(json.toString(), DEFAULTS); }

            @Override
            public String constrain(String value, IOptionValues values) { return value.substring(0, Math.min(3, value.length())); }
        };
        Option<String> option = Option.of(Identifier.of("game", "initials"), initials, "AAA");
        assertEquals("BOB", option.type().parse("BOBBY"));
        assertEquals("BOB", option.type().format("BOB"));
        assertEquals("String", option.type().allowed(DEFAULTS));
        assertThrows(IllegalArgumentException.class, () -> Option.of(Identifier.of("game", "long"), initials, "AAAA"));
    }
}
