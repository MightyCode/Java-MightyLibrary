package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.BareEngineExtension;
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
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("a.b"));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.group("a#2"));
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

        speed.setDefault(4f); int line = new Throwable().getStackTrace()[0].getLineNumber();
        assertEquals(4f, speed.get(), "an untouched value follows its default");
        assertFalse(speed.isChanged());
        assertEquals(1, calls.get());
        assertEquals("TweakGroupsTest.java:" + line + " (" + TweakGroupsTest.class.getName() + ")", speed.site(),
                "the place of the new default, the line of the game to change");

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
    void placeOfTheDeclaration() {
        TweakGroup group = Tweaks.group("site");
        FloatTweak here = group.floatValue("here", 1f); int line = new Throwable().getStackTrace()[0].getLineNumber();
        assertEquals("TweakGroupsTest.java:" + line + " (" + TweakGroupsTest.class.getName() + ")", here.site());
    }
}
