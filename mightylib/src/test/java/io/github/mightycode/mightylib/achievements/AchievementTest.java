package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

// The constants of the achievements: what they say, what they refuse
class AchievementTest {
    private static final GameFact<String> DIED = GameFact.of("game:died", String.class);
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");

    @Test
    void anAchievementAloneHasTheNameOfItsIdentifier() {
        Achievement plain = Achievement.of("game:secret_room");
        assertEquals(Identifier.of("game", "secret_room"), plain.identifier());
        assertEquals("secret_room", plain.label());
        assertEquals("", plain.description());
        assertEquals("", plain.icon());
        assertFalse(plain.isHidden());
        assertEquals(Optional.empty(), plain.counter());
        assertEquals(Optional.empty(), plain.fact());
        assertEquals(0, plain.goal());
        assertEquals(List.of(), plain.formerIdentifiers());
    }

    @Test
    void eachDescriptionGivesACopy() {
        Achievement plain = Achievement.counted("game:ten_wins", WINS, 10);
        Achievement described = plain.label("Winner").description("Win ten games").icon("achievements/wins").hidden()
                .formerly("game:old", "game:older");
        assertEquals("ten_wins", plain.label());
        assertFalse(plain.isHidden());
        assertEquals("Winner", described.label());
        assertEquals("Win ten games", described.description());
        assertEquals("achievements/wins", described.icon());
        assertTrue(described.isHidden());
        assertEquals(List.of(Identifier.parse("game:old"), Identifier.parse("game:older")),
                described.formerIdentifiers());
        // What unlocks it stays
        assertEquals(Optional.of(WINS), described.counter());
        assertEquals(10, described.goal());
        assertEquals(plain, described);
        assertEquals(plain.hashCode(), described.hashCode());
        assertNotEquals(plain, Achievement.of("game:other"));
    }

    @Test
    void wrongDeclarationsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Achievement.counted("game:none", WINS, 0));
        assertThrows(IllegalArgumentException.class, () -> Achievement.of("secret_room"));
        Achievement plain = Achievement.of("game:secret_room");
        assertThrows(IllegalArgumentException.class, () -> plain.label(""));
        assertThrows(IllegalArgumentException.class, () -> plain.formerly("game:secret_room"));
        assertThrows(IllegalArgumentException.class, () -> plain.formerly("game:old", "game:old"));
        assertThrows(IllegalArgumentException.class, () -> WINS.formerly("game:wins"));
        assertThrows(IllegalArgumentException.class, () -> GameFact.of("game:score", int.class));
    }

    @Test
    void aCounterKeepsItsFactAndItsFormerNames() {
        PlayerCounter counter = PlayerCounter.of("game:deaths").counts(DIED).formerly("game:falls");
        assertEquals(Optional.of(DIED), counter.fact());
        assertEquals(List.of(Identifier.parse("game:falls")), counter.formerIdentifiers());
        assertEquals(PlayerCounter.of("game:deaths"), counter);
        assertEquals(Optional.empty(), WINS.fact());
        assertEquals(Optional.of(DIED), Achievement.when("game:first_death", DIED).fact());
    }
}
