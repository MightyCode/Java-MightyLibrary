package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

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
        assertEquals(1f, type.constrain(3f));
        assertEquals(0f, type.constrain(-3f));
        assertEquals(0f, type.constrain(-0f));
        assertEquals(0.35f, type.constrain(0.36f));
        assertNull(type.constrain(Float.NaN));
        // Each step is exactly the number a person would write, and comes back from the file
        for (int i = 0; i <= 20; ++i) {
            float step = type.constrain(i / 20f + 0.01f);
            assertEquals(Float.parseFloat(String.format(java.util.Locale.ROOT, "%.2f", i / 20.0)), step);
            assertEquals(step, reread(option, step));
        }
        assertEquals(0.35f, type.read(0.36));
        assertThrows(IllegalArgumentException.class, () -> type.read(1.5));
        assertThrows(IllegalArgumentException.class, () -> type.read("0.5"));
        assertEquals(0.5f, type.parse("0.5"));
        assertThrows(IllegalArgumentException.class, () -> type.parse("loud"));

        // Without step, any number; a last step shorter than the others stops at the bound
        assertEquals(0.123f, Option.range("game:any", 0f, 0f, 1f, 0f).type().constrain(0.123f));
        assertEquals(1f, Option.range("game:short", 0f, 0f, 1f, 0.3f).type().constrain(1f));
        assertEquals(1f, Option.range("game:over", 0f, 0f, 1f, 0.4f).type().constrain(0.99f));
    }

    @Test
    void anIntegerRefusesFractionsAndBounds() {
        OptionType<Integer> type = Option.integer("game:lives", 3, 1, 9).type();
        assertEquals(9, type.constrain(12));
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
        assertEquals(List.of("easy", "normal", "very_hard"), option.type().completions());
        assertThrows(IllegalArgumentException.class, () -> option.type().read("extreme"));

        // A text that looks like a number stays a text
        Option<String> frames = Option.choice("game:frames", "60", List.of("30", "60"));
        assertEquals("30", frames.type().parse("30"));
        assertNull(frames.type().constrain("31"));
        assertThrows(IllegalArgumentException.class, () -> frames.type().read(30));
        assertThrows(IllegalArgumentException.class, () -> Option.choice("game:twice", "a", List.of("a", "a")));
    }

    // The list of now, at each call; an absent text is read and tells it is absent
    @Test
    void aChoiceOfTheMachineFollowsItsFunction() {
        List<String> machine = new ArrayList<>(List.of("first"));
        ChoiceType<String> type = (ChoiceType<String>) Option.choice("game:screen", "auto", () -> machine).type();
        assertTrue(type.isDynamic());
        assertEquals("second", type.read("second"));
        assertNull(type.constrain("second"));
        machine.add("second");
        assertEquals("second", type.constrain("second"));
        assertEquals(List.of("first", "second"), type.choices());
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

        Option<Boolean> described = plain.label("Subtitles").description("The text of the voices").page("Sound")
                .scope(EOptionScope.MACHINE).defaultValue(false);
        assertEquals("Subtitles", described.label());
        assertEquals("The text of the voices", described.description());
        assertEquals("Sound", described.page());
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
            public String read(Object json) { return constrain(json.toString()); }

            @Override
            public String constrain(String value) { return value.substring(0, Math.min(3, value.length())); }
        };
        Option<String> option = Option.of(Identifier.of("game", "initials"), initials, "AAA");
        assertEquals("BOB", option.type().parse("BOBBY"));
        assertEquals("BOB", option.type().format("BOB"));
        assertEquals("String", option.type().allowed());
        assertThrows(IllegalArgumentException.class, () -> Option.of(Identifier.of("game", "long"), initials, "AAAA"));
    }
}
