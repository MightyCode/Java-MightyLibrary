package io.github.mightycode.mightylib.scenes;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The arguments a scene declares: required first, names, types of one word, immutable, kept by the registry
class SceneArgumentsTest {
    private abstract static class Room extends Scene {}

    private static SceneArguments room() {
        return SceneArguments.create()
                .required("room", Arguments.choice("sanctuary", "cave"), "The room")
                .optional("arrival", Arguments.integer(1, 9), "The arrival point");
    }

    @Test
    void theArgumentsKeepTheirOrderAndUsage() {
        SceneArguments arguments = room();
        assertEquals(2, arguments.size());
        assertEquals(1, arguments.requiredCount());
        assertEquals("<room> [arrival]", arguments.usage());
        assertEquals(List.of("room", "arrival"),
                arguments.list().stream().map(SceneArguments.Argument::name).collect(Collectors.toList()));
        assertTrue(arguments.list().get(0).isRequired());
        assertFalse(arguments.list().get(1).isRequired());
        assertEquals("The arrival point", arguments.list().get(1).description());

        assertEquals(0, SceneArguments.create().size());
        assertEquals("", SceneArguments.create().usage());
    }

    // Each addition gives a new list: a declaration kept by the registry never changes
    @Test
    void theArgumentsAreImmutable() {
        SceneArguments base = SceneArguments.create().required("room", Arguments.word(), "The room");
        SceneArguments longer = base.optional("arrival", Arguments.integer(), "The arrival");
        assertEquals(1, base.size());
        assertEquals(2, longer.size());
        assertThrows(UnsupportedOperationException.class, () -> longer.list().clear());
    }

    @Test
    void wrongDeclarationsAreRefused() {
        SceneArguments optional = SceneArguments.create().optional("arrival", Arguments.integer(), "The arrival");
        assertThrows(IllegalArgumentException.class, () -> optional.required("room", Arguments.word(), "The room"));
        assertThrows(IllegalArgumentException.class, () -> optional.optional("arrival", Arguments.word(), "Again"));
        assertThrows(IllegalArgumentException.class, () -> optional.optional("", Arguments.word(), "Empty"));
        assertThrows(IllegalArgumentException.class, () -> optional.optional("two words", Arguments.word(), "Space"));
        assertThrows(IllegalArgumentException.class, () -> optional.optional("name", Arguments.word(), ""));
        assertThrows(NullPointerException.class, () -> optional.optional("name", null, "No type"));
        // A scene argument is one word: the rest of the line can't be one
        assertThrows(IllegalArgumentException.class, () -> optional.optional("text", Arguments.text(), "Text"));
    }

    // Null without declaration (any words), the declaration otherwise
    @Test
    void theRegistryKeepsTheArgumentsOfAScene() {
        SceneArguments arguments = room();
        SceneRegistry registry = new SceneRegistry()
                .declare(Identifier.parse("game:room"), Room.class, () -> null, "A room", arguments)
                .declare(Identifier.parse("game:menu"), Room.class, () -> null, "The menu")
                .freeze();

        assertSame(arguments, registry.find("room").arguments());
        assertNull(registry.find("menu").arguments());
    }
}
