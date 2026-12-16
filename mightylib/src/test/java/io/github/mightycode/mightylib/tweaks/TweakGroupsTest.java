package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// The groups of instance tweaks: unique names, weak list, close, values of the object
@ExtendWith(BareEngineExtension.class)
class TweakGroupsTest {
    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    @Test
    void listedInTheOrderOfCreationUnderUniqueNames() {
        TweakGroup first = Tweaks.group("world");
        TweakGroup second = Tweaks.group("world");
        TweakGroup level = Tweaks.group("level");
        TweakGroup third = Tweaks.group("world");
        assertEquals("world", first.name());
        assertEquals("world#2", second.name());
        assertEquals("level", level.name());
        assertEquals("world#3", third.name());
        assertEquals(List.of(first, second, level, third), Tweaks.groups());
        assertTrue(first.isListed());

        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("World"));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("a..b"));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group(".a"));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("a#2"));
    }

    @Test
    void dottedNameOfAGroup() {
        TweakGroup entities = Tweaks.group("entities");
        TweakGroup player = Tweaks.group("entities.player");
        TweakGroup second = Tweaks.group("entities.player");
        assertEquals("entities.player#2", second.name());
        FloatTweak shared = entities.floatValue("player.speed", 1f);
        FloatTweak speed = player.floatValue("speed", 2f);
        FloatTweak otherSpeed = second.floatValue("speed", 3f);

        assertEquals("entities.player#2.speed", otherSpeed.id());
        assertEquals("speed", otherSpeed.name());
        assertSame(otherSpeed, Tweaks.find("entities.player#2.speed"));
        assertSame(speed, Tweaks.find("entities.player.speed"), "the longest name of a group first");
        assertNotSame(shared, Tweaks.find("entities.player.speed"));
        assertSame(shared, entities.find("player.speed"), "still found in its group");
    }

    @Test
    void entriesInTheirCommonOrderOfDeclaration() {
        TweakGroup group = Tweaks.group("mover");
        FloatTweak speed = group.floatValue("speed", 1f);
        TweakMonitor position = group.watchFloat("x", () -> 0);
        TweakButton respawn = group.button("respawn", () -> { });
        BoolTweak frozen = group.boolValue("frozen", false);
        assertEquals(List.of(speed, position, respawn, frozen), group.entries());
        assertEquals(List.of(speed, frozen), group.tweaks(), "the values only");
        assertEquals(ETweakEntryKind.VALUE, speed.kind());
        assertEquals("speed", speed.name());
        assertEquals("draw", Tweaks.boolValue("test:groups.debug.draw", false).name());
    }

    @Test
    void versionMovesWithTheSetOfTheEntries() {
        EngineTweaks state = EngineTweaks.of(Engine.current());
        int start = state.version();
        assertEquals(start, state.version(), "nothing changed");

        TweakGroup group = Tweaks.group("mover");
        int opened = state.version();
        assertNotEquals(start, opened, "a group listed");
        group.floatValue("speed", 1f);
        int declared = state.version();
        assertNotEquals(opened, declared, "a value declared");
        group.watchInt("bounces", () -> 0);
        int watched = state.version();
        assertNotEquals(declared, watched, "a monitor declared");
        group.button("respawn", () -> { });
        int button = state.version();
        assertNotEquals(watched, button, "a button declared");

        FloatTweak speed = (FloatTweak) group.find("speed");
        speed.set(3f);
        assertEquals(button, state.version(), "a value changed keeps the set");
        group.close();
        assertNotEquals(button, state.version(), "a group closed");

        int globals = TweakRegistry.Version();
        Tweaks.intValue("test:groups.version.count", 1);
        assertNotEquals(globals, TweakRegistry.Version(), "a global declared");
    }

    @Test
    void versionMovesWhenAGroupIsForgotten() throws InterruptedException {
        EngineTweaks state = EngineTweaks.of(Engine.current());
        WeakReference<TweakGroup> forgotten = new WeakReference<>(Tweaks.group("level"));
        int before = state.version();
        for (int i = 0; i < 50 && forgotten.get() != null; ++i) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(forgotten.get(), "the group was collected");
        int after = state.version();
        for (int i = 0; i < 50 && after == before; ++i) {
            Thread.sleep(10);
            after = state.version();
        }
        assertNotEquals(before, after);
    }

    @Test
    void valuesOfTheObjectFoundByTheirIdentifier() {
        TweakGroup first = Tweaks.group("world");
        TweakGroup second = Tweaks.group("world");
        FloatTweak gravity = first.floatValue("gravity", 60f).range(0f, 200f);
        FloatTweak otherGravity = second.floatValue("gravity", 60f);
        BoolTweak debug = second.boolValue("debug.draw", false);

        assertEquals("world.gravity", gravity.id());
        assertEquals("world#2.debug.draw", debug.id());
        assertSame(first, gravity.group());
        assertSame(gravity, Tweaks.find("world.gravity"));
        assertSame(debug, Tweaks.find("world#2.debug.draw"));
        assertNull(Tweaks.find("world#3.gravity"));
        assertNull(Tweaks.find("world.none"));
        assertSame(debug, second.find("debug.draw"));
        assertEquals(List.of(otherGravity, debug), second.tweaks());
        assertTrue(Tweaks.all().containsAll(List.of(gravity, otherGravity, debug)));

        gravity.setText("30");
        assertEquals(30f, gravity.get());
        assertEquals(60f, otherGravity.get(), "each object its own values");
        assertTrue(gravity.isChanged());
        gravity.reset();
        assertFalse(gravity.isChanged());

        assertThrows(IllegalStateException.class, () -> first.floatValue("gravity", 1f));
        assertThrows(IllegalArgumentException.class, () -> first.floatValue("Gravity", 1f));
        assertThrows(IllegalArgumentException.class, () -> first.floatValue("a..b", 1f));
    }

    @Test
    void valueOfAnObjectReadOnAnyThread() throws InterruptedException {
        TweakGroup group = Tweaks.group("player");
        IntTweak lives = group.intValue("lives", 3);
        lives.set(5);
        int[] seen = new int[1];
        assertNull(MainThreadTestAccess.onOtherEngine(() -> seen[0] = lives.get()));
        assertEquals(5, seen[0], "the value belongs to the object, not to an engine");
    }

    @Test
    void listenerOfAGroupCalled() {
        IntTweak lives = Tweaks.group("player").intValue("lives", 3);
        AtomicInteger calls = new AtomicInteger();
        lives.onChange(calls::incrementAndGet);
        lives.set(4);
        lives.reset();
        assertEquals(2, calls.get());
    }

    @Test
    void closedGroupLeavesTheListAndItsName() {
        TweakGroup kept = Tweaks.group("world");
        TweakGroup left = Tweaks.group("level");
        FloatTweak gravity = left.floatValue("gravity", 1f);
        left.close();
        assertFalse(left.isListed());
        assertEquals(List.of(kept), Tweaks.groups());
        assertNull(Tweaks.find("level.gravity"));
        assertEquals("level", Tweaks.group("level").name(), "its name is free again");
        assertEquals("level", left.name(), "it keeps its own name");

        gravity.set(2f);
        assertEquals(2f, gravity.get(), "its values still work");
        left.close();
        assertEquals(2, Tweaks.groups().size(), "closed twice: nothing");
    }

    @Test
    void forgottenGroupLeavesTheListAndItsName() throws InterruptedException {
        TweakGroup kept = Tweaks.group("world");
        WeakReference<TweakGroup> forgotten = new WeakReference<>(Tweaks.group("level"));
        for (int i = 0; i < 50 && forgotten.get() != null; ++i) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(forgotten.get(), "the group was collected");
        assertEquals(List.of(kept), Tweaks.groups());
        assertEquals("level", Tweaks.group("level").name(), "its name is free again");
    }

    @Test
    void notListedOutsideTheMainThread() throws InterruptedException {
        TweakGroup[] created = new TweakGroup[1];
        assertNull(MainThreadTestAccess.onOtherThreadOfTheEngine(() -> created[0] = Tweaks.group("world")));
        assertEquals("world", created[0].name());
        assertFalse(created[0].isListed());
        assertTrue(Tweaks.groups().isEmpty(), "the command reads the groups on the main thread only");

        Thread noEngine = new Thread(() -> created[0] = Tweaks.group("level"));
        noEngine.start();
        noEngine.join();
        assertFalse(created[0].isListed());
        IntTweak count = created[0].intValue("count", 1);
        count.set(2);
        assertEquals(2, count.get(), "a group not listed works");
    }

    @Test
    void defaultGivenByTheObject() {
        FloatTweak speed = Tweaks.group("camera").floatValue("speed", 1f);
        AtomicInteger calls = new AtomicInteger();
        speed.onChange(calls::incrementAndGet);

        String declared = speed.site();
        speed.setDefault(2f);
        assertEquals(declared, speed.site(), "release: the place of the declaration is kept, nothing looked for");

        // Debug mode: the place of the new default, the line of the game to change
        Engine.current().config().setMode(EEngineMode.DEBUG);
        int line;
        try {
            speed.setDefault(4f); line = new Throwable().getStackTrace()[0].getLineNumber();
        } finally {
            Engine.current().config().setMode(EEngineMode.RELEASE);
        }
        assertEquals(4f, speed.get(), "an untouched value follows its default");
        assertFalse(speed.isChanged());
        assertEquals(2, calls.get());
        assertEquals("TweakGroupsTest.java:" + line + " (" + TweakGroupsTest.class.getName() + ")", speed.site());

        speed.set(6f);
        speed.setDefault(5f);
        assertEquals(6f, speed.get(), "a tweaked value wins");
        speed.setDefault(6f);
        assertFalse(speed.isChanged(), "the tweaked value became the default");

        FloatTweak global = Tweaks.floatValue("test:groups.default.global", 1f);
        assertThrows(IllegalStateException.class, () -> global.setDefault(2f));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("bounded").floatValue("speed", 1f)
                .range(0f, 2f).setDefault(3f));
    }

    @Test
    void defaultGivenAtEachFrameAllocatesNothing() {
        // Not listed (as in release): the place of the new default is not looked for
        TweakGroup group = Tweaks.group("frame");
        Vector2Tweak gravity = group.vector2Value("gravity", 0f, 60f);
        FloatTweak speed = group.floatValue("speed", 1f);
        String site = gravity.site();
        group.close();

        Allocations.assertNoAllocationPerOperation(count -> {
            float sum = 0;
            for (int i = 0; i < count; ++i) {
                gravity.setDefault(0f, i % 2 == 0 ? 30f : 60f);
                speed.setDefault(i % 3);
                speed.setDefault(i % 3);
                sum += gravity.y() + speed.get();
            }
            assertTrue(sum > 0);
        }, 5_000);
        assertEquals(site, gravity.site(), "a group not listed keeps the place of its declaration");
    }

    @Test
    void placeOfTheDeclaration() {
        TweakGroup group = Tweaks.group("site");
        FloatTweak here = group.floatValue("here", 1f); int line = new Throwable().getStackTrace()[0].getLineNumber();
        assertEquals("TweakGroupsTest.java:" + line + " (" + TweakGroupsTest.class.getName() + ")", here.site());
    }
}
