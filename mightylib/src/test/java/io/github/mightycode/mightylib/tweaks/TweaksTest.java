package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// The global tweaks: declaration, value by engine, bounds, types, reads without allocation, place of the declaration,
// listeners. Each test declares its own identifiers: a declaration lasts for the whole process
@ExtendWith(BareEngineExtension.class)
class TweaksTest {
    enum EMode { WALK, RUN, FLY }

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    // The value read on a thread without engine
    private static <T> T withoutEngine(java.util.function.Supplier<T> read) throws InterruptedException {
        AtomicReference<T> value = new AtomicReference<>();
        Thread thread = new Thread(() -> value.set(read.get()), "TweaksTest-no-engine");
        thread.start();
        thread.join();
        return value.get();
    }

    @Test
    void defaultWithoutEngineAndAfterReset() throws InterruptedException {
        FloatTweak speed = Tweaks.floatValue("test:tweaks.default.speed", 15f);
        assertEquals(15f, speed.get());
        assertFalse(speed.isChanged());

        speed.set(20f);
        assertEquals(20f, speed.get());
        assertTrue(speed.isChanged());
        assertEquals(15f, withoutEngine(speed::get));
        assertEquals(15f, speed.defaultValue());

        speed.reset();
        assertEquals(15f, speed.get());
        assertFalse(speed.isChanged());
    }

    @Test
    void setWithoutEngineIsRefused() throws InterruptedException {
        IntTweak count = Tweaks.intValue("test:tweaks.noengine.count", 3);
        Throwable error = withoutEngine(() -> {
            try {
                count.set(4);
                return null;
            } catch (IllegalStateException e) {
                return e;
            }
        });
        assertNotNull(error);
        assertTrue(error.getMessage().contains("test:tweaks.noengine.count"), error.getMessage());
    }

    @Test
    void valueSeenByItsEngineOnly() throws InterruptedException {
        FloatTweak gravity = Tweaks.floatValue("test:tweaks.engines.gravity", 9.8f);
        gravity.set(20f);

        float[] seen = new float[3];
        Throwable error = MainThreadTestAccess.onOtherEngine(() -> {
            seen[0] = gravity.get();
            gravity.set(30f);
            seen[1] = gravity.get();
        });
        assertNull(error);
        assertEquals(9.8f, seen[0], "another engine starts from the code");
        assertEquals(30f, seen[1]);
        assertEquals(20f, gravity.get(), "the change of the other engine is its own");

        Throwable second = MainThreadTestAccess.onOtherEngine(() -> seen[2] = gravity.get());
        assertNull(second);
        assertEquals(9.8f, seen[2], "each new engine starts from the code");
    }

    @Test
    void listenerCalledForItsEngineOnly() throws InterruptedException {
        FloatTweak size = Tweaks.floatValue("test:tweaks.engines.size", 1f);
        AtomicInteger mine = new AtomicInteger();
        AtomicInteger theirs = new AtomicInteger();
        size.onChange(mine::incrementAndGet);

        Throwable error = MainThreadTestAccess.onOtherEngine(() -> {
            size.onChange(theirs::incrementAndGet);
            size.set(2f);
        });
        assertNull(error);
        assertEquals(0, mine.get(), "a change of another engine never runs a listener of this one");
        assertEquals(1, theirs.get());

        size.set(3f);
        assertEquals(1, mine.get());
        assertEquals(1, theirs.get(), "the other engine's listener stays on its engine");

        AtomicInteger every = new AtomicInteger();
        AtomicReference<Throwable> withoutEngine = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                size.onChange(every::incrementAndGet);
            } catch (Throwable e) {
                withoutEngine.set(e);
            }
        });
        thread.start();
        thread.join();
        assertNull(withoutEngine.get());
        size.reset();
        assertEquals(1, every.get(), "a listener added without engine hears every engine");
    }

    @Test
    void boundsKeepTheValueInside() {
        FloatTweak speed = Tweaks.floatValue("test:tweaks.bounds.speed", 15f).range(0f, 40f).step(0.5f);
        speed.set(50f);
        assertEquals(40f, speed.get());
        speed.set(-1f);
        assertEquals(0f, speed.get());

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> speed.setText("41"));
        assertEquals("Expected a number between 0 and 40, got ->41<-", refused.getMessage());
        assertEquals(0f, speed.get(), "a refused text changes nothing");
        assertEquals("0..40 step 0.5", speed.constraints());

        assertThrows(IllegalArgumentException.class, () -> speed.setText("abc"));
        assertThrows(IllegalArgumentException.class, () -> speed.setText("NaN"));
        assertThrows(IllegalArgumentException.class, () -> speed.set(Float.NaN));

        IntTweak lives = Tweaks.intValue("test:tweaks.bounds.lives", 3).range(1, 9);
        lives.setText("9");
        assertEquals(9, lives.get());
        assertThrows(IllegalArgumentException.class, () -> lives.setText("10"));
        assertEquals("1..9", lives.constraints());

        assertThrows(IllegalArgumentException.class,
                () -> Tweaks.floatValue("test:tweaks.bounds.outside", 50f).range(0f, 40f));
        assertThrows(IllegalArgumentException.class,
                () -> Tweaks.intValue("test:tweaks.bounds.inverted", 0).range(5, 1));
    }

    @Test
    void identifierDeclaredOnce() {
        Tweaks.boolValue("test:tweaks.twice.flag", true);
        IllegalStateException twice = assertThrows(IllegalStateException.class,
                () -> Tweaks.intValue("test:tweaks.twice.flag", 1));
        assertTrue(twice.getMessage().contains("TweaksTest.java"), twice.getMessage());

        assertThrows(IllegalArgumentException.class, () -> Tweaks.boolValue("no_namespace", true));
        assertThrows(IllegalArgumentException.class, () -> Tweaks.boolValue("test:Upper", true));
        assertSame(Tweaks.find("test:tweaks.twice.flag"), Tweaks.globals().stream()
                .filter(tweak -> tweak.id().equals("test:tweaks.twice.flag")).findFirst().orElse(null));
        assertNull(Tweaks.find("test:tweaks.twice.none"));
    }

    @Test
    void eachTypeAsText() {
        BoolTweak flag = Tweaks.boolValue("test:tweaks.text.flag", false);
        flag.setText("TRUE");
        assertTrue(flag.get());
        assertEquals(List.of("true", "false"), flag.suggestions());
        assertThrows(IllegalArgumentException.class, () -> flag.setText("yes"));

        EnumTweak<EMode> mode = Tweaks.enumValue("test:tweaks.text.mode", EMode.WALK);
        mode.setText("fly");
        assertEquals(EMode.FLY, mode.get());
        assertEquals("FLY", mode.text());
        assertEquals(List.of("WALK", "RUN", "FLY"), mode.suggestions());
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class, () -> mode.setText("swim"));
        assertEquals("Expected one of WALK, RUN, FLY, got ->swim<-", unknown.getMessage());

        Vector2Tweak offset = Tweaks.vector2Value("test:tweaks.text.offset", 1f, 2f);
        offset.setText("1.5, -2");
        assertEquals(new Vector2f(1.5f, -2f), offset.get(new Vector2f()));
        assertEquals("1.5 -2", offset.text());
        assertEquals("1 2", offset.defaultText());
        assertThrows(IllegalArgumentException.class, () -> offset.setText("1"));

        ColorTweak tint = Tweaks.colorValue("test:tweaks.text.tint", 1f, 1f, 1f, 1f);
        tint.setText("#ff000080");
        assertEquals(1f, tint.r());
        assertEquals(0f, tint.g());
        assertEquals(128 / 255f, tint.a());
        tint.setText("0.5 0.25 0");
        assertEquals("0.5 0.25 0 1", tint.text());
        assertThrows(IllegalArgumentException.class, () -> tint.setText("#ff00"));

        StringTweak title = Tweaks.stringValue("test:tweaks.text.title", "Hello");
        title.setText("  two words ");
        assertEquals("  two words ", title.get());

        IntTweak count = Tweaks.intValue("test:tweaks.text.count", 3);
        count.setText(" 12 ");
        assertEquals(12, count.get());
        assertEquals(ETweakType.INT, count.type());

        FloatTweak small = Tweaks.floatValue("test:tweaks.text.small", 0.0001f);
        assertEquals("0.0001", small.text());
        small.setText("1e2");
        assertEquals("100", small.text());
    }

    @Test
    void aTextAmongChoices() {
        StringTweak mode = Tweaks.stringValue("test:tweaks.choices.mode", "once").oneOf("once", "toggle");

        mode.setText("toggle");
        assertEquals("toggle", mode.get());
        assertThrows(IllegalArgumentException.class, () -> mode.setText("twice"));
        assertEquals("toggle", mode.get(), "a text refused changes nothing");
        assertEquals(List.of("once", "toggle"), mode.valueSuggestions());
        assertEquals("once|toggle", mode.constraintsText());

        assertThrows(IllegalArgumentException.class,
                () -> Tweaks.stringValue("test:tweaks.choices.outside", "never").oneOf("once", "toggle"));
        assertThrows(IllegalArgumentException.class,
                () -> Tweaks.stringValue("test:tweaks.choices.none", "once").oneOf());
    }

    @Test
    void readsAllocateNothing() {
        FloatTweak speed = Tweaks.floatValue("test:tweaks.alloc.speed", 15f);
        EnumTweak<EMode> mode = Tweaks.enumValue("test:tweaks.alloc.mode", EMode.WALK);
        Vector2Tweak offset = Tweaks.vector2Value("test:tweaks.alloc.offset", 1f, 2f);
        ColorTweak tint = Tweaks.colorValue("test:tweaks.alloc.tint", 1f, 0f, 0f, 1f);
        speed.set(20f);
        mode.set(EMode.RUN);
        offset.set(3f, 4f);
        Vector2f vector = new Vector2f();
        Color4f color = new Color4f();

        Allocations.assertNoAllocationPerOperation(count -> {
            float sum = 0;
            for (int i = 0; i < count; ++i) {
                sum += speed.get() + mode.get().ordinal() + offset.get(vector).x + tint.get(color).w;
                // A change of a value already changed: in place
                speed.set(i % 2 == 0 ? 21f : 22f);
            }
            assertTrue(sum > 0);
        }, 5_000);
    }

    @Test
    void placeOfTheDeclaration() {
        FloatTweak here = Tweaks.floatValue("test:tweaks.site.here", 1f); int line = new Throwable().getStackTrace()[0].getLineNumber();
        assertEquals("TweaksTest.java:" + line + " (" + TweaksTest.class.getName() + ")", here.site());
    }

    @Test
    void aGlobalOfTheEngineIsPlacedInTheEngine() throws ClassNotFoundException {
        // Its static field, where its default changes; not the line of the game that loaded MainLoop
        Class.forName("io.github.mightycode.mightylib.main.MainLoop", true, TweaksTest.class.getClassLoader());
        Tweak<?> interpolation = Tweaks.find("mightylib:render.interpolation");
        assertNotNull(interpolation);
        assertTrue(interpolation.site().startsWith("MainLoop.java:"), interpolation.site());
        assertTrue(interpolation.site().endsWith("(io.github.mightycode.mightylib.main.MainLoop)"),
                interpolation.site());
    }

    @Test
    void listenersCalledOnEachChange() {
        IntTweak count = Tweaks.intValue("test:tweaks.listen.count", 1);
        AtomicInteger calls = new AtomicInteger();
        int[] seen = new int[1];
        Runnable listener = () -> {
            calls.incrementAndGet();
            seen[0] = count.get();
        };
        count.onChange(() -> {
            throw new IllegalStateException("A failing listener, reported");
        }).onChange(listener);

        count.set(2);
        assertEquals(1, calls.get());
        assertEquals(2, seen[0], "the new value is read by the listener");
        count.set(2);
        assertEquals(1, calls.get(), "the same value is no change");
        count.setText("5");
        assertEquals(2, calls.get());
        count.reset();
        assertEquals(3, calls.get());
        assertEquals(1, seen[0]);
        count.reset();
        assertEquals(3, calls.get(), "already the default");

        count.removeOnChange(listener);
        count.set(7);
        assertEquals(3, calls.get());
    }

    @Test
    void valueBackToTheDefaultIsNoChange() {
        StringTweak title = Tweaks.stringValue("test:tweaks.back.title", "Hello");
        title.set("Other");
        assertTrue(title.isChanged());
        title.set("Hello");
        assertFalse(title.isChanged());
        assertEquals("Hello", title.text());
        assertEquals("test:tweaks.back.title = Hello", title.toString());
    }
}
