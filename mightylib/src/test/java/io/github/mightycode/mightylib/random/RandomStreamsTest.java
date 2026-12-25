package io.github.mightycode.mightylib.random;

import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RandomStreamsTest {
    private static final Identifier LOOT = Identifier.parse("mygame:loot");

    // Computed by another program, from the description of the algorithm: never changed (saves, replays)
    @Test
    void theSeedOfAStreamNeverChanges() {
        RandomStreams zero = new RandomStreams(0);
        assertEquals(-6782603439492121593L, zero.game().seed());
        assertEquals(-6213977527130609939L, zero.effects().seed());
        assertEquals(4771212758167083437L, zero.sounds().seed());
        assertEquals(-3445576321813312611L, zero.stream(LOOT).seed());
        assertEquals(-4068791750037858825L, zero.game().nextLong());

        RandomStreams other = new RandomStreams(42);
        assertEquals(7269756469687093214L, other.game().seed());
        assertEquals(8703367607161464269L, other.stream(LOOT).seed());
        assertEquals(-5369661935327170412L, other.stream(LOOT).nextLong());
    }

    @Test
    void theStreamsOfTheEngineHaveTheirNames() {
        RandomStreams random = new RandomStreams(1);
        assertSame(random.game(), random.stream(Identifier.parse("mightylib:game")));
        assertSame(random.effects(), random.stream(Identifier.parse("mightylib:effects")));
        assertSame(random.sounds(), random.stream(Identifier.parse("mightylib:sounds")));
        assertSame(random.stream(LOOT), random.stream(Identifier.parse("mygame:loot")));
        assertEquals(List.of(RandomStreams.GAME, RandomStreams.EFFECTS, RandomStreams.SOUNDS, LOOT),
                List.copyOf(random.streams().keySet()));
        assertThrows(UnsupportedOperationException.class, () -> random.streams().clear());
    }

    @Test
    void aStreamDependsNeitherOnTheOthersNorOnTheirOrder() {
        RandomStreams first = new RandomStreams(7);
        long expected = first.stream(LOOT).nextLong();
        long game = first.game().nextLong();

        RandomStreams second = new RandomStreams(7);
        second.stream(Identifier.parse("mygame:weather")).nextLong();
        for (int i = 0; i < 10; ++i)
            second.effects().nextLong();
        assertEquals(expected, second.stream(LOOT).nextLong());
        assertEquals(game, second.game().nextLong());
    }

    @Test
    void setSeedRestartsTheSameObjects() {
        RandomStreams random = new RandomStreams(7);
        SeededRandom game = random.game();
        SeededRandom loot = random.stream(LOOT);
        long firstGame = game.nextLong();
        long firstLoot = loot.nextLong();

        random.setSeed(8);
        assertEquals(8, random.seed());
        assertSame(game, random.game());
        assertSame(loot, random.stream(LOOT));
        assertNotEquals(firstGame, game.nextLong());

        random.setSeed(7);
        assertEquals(firstGame, game.nextLong());
        assertEquals(firstLoot, loot.nextLong());
    }

    @Test
    void aStreamMadeAfterSetSeedDerivesFromTheNewSeed() {
        RandomStreams random = new RandomStreams(7);
        random.setSeed(42);
        assertEquals(new RandomStreams(42).stream(LOOT).nextLong(), random.stream(LOOT).nextLong());
    }
}
