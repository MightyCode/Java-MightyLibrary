package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.console.internal.ConsoleAccess;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.particles.internal.ParticlesAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.graphics.text.internal.TextAccess;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.scenes.screen.internal.ScreensAccess;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The access of the engine to the package-private members of its exported types: set once by the static block of the
// owner, which a reading initializes first
class AccessSlotTest {
    static final AccessSlot<Supplier<String>> SET_BY_OWNER = new AccessSlot<>(Owner.class);
    static final AccessSlot<Supplier<String>> NEVER_SET = new AccessSlot<>(Silent.class);

    static final class Owner {
        static {
            SET_BY_OWNER.set(() -> "owner");
        }

        private Owner() {}
    }

    static final class Silent {
        private Silent() {}
    }

    @Test
    void aReadingInitializesTheOwnerFirst() {
        assertEquals("owner", SET_BY_OWNER.get().get());
        assertSame(SET_BY_OWNER.get(), SET_BY_OWNER.get());
    }

    @Test
    void theAccessIsSetOnce() {
        SET_BY_OWNER.get();
        assertThrows(IllegalStateException.class, () -> SET_BY_OWNER.set(() -> "other"));
        assertEquals("owner", SET_BY_OWNER.get().get());
        assertThrows(IllegalArgumentException.class, () -> new AccessSlot<Runnable>(Owner.class).set(null));
    }

    @Test
    void anOwnerThatSetsNothingIsAnError() {
        IllegalStateException error = assertThrows(IllegalStateException.class, NEVER_SET::get);
        assertTrue(error.getMessage().contains(Silent.class.getName()), error.getMessage());
    }

    // Every access of the engine is set by its owner, without GL nor a started engine
    @Test
    void theAccessesOfTheEngineAreSet() {
        assertNotNull(MainAccess.engine());
        assertNotNull(MainAccess.window());
        assertNotNull(MainAccess.playerData());
        assertNotNull(MainUtilsAccess.time());
        assertNotNull(MainUtilsAccess.stats());
        assertNotNull(TextAccess.drawnTexts());
        assertNotNull(InputsAccess.layers());
        assertNotNull(ScreensAccess.stack());
        assertNotNull(ConsoleAccess.console());
        assertNotNull(GraphicsAccess.glResources());
        assertNotNull(RendererAccess.material());
        assertNotNull(ResourcesAccess.resources());
        assertNotNull(BatchAccess.drawBatch());
        assertNotNull(ParticlesAccess.particles());
        assertNotNull(BatchAccess.viewCullBounds());
        assertNotNull(DebugAccess.debugDraw2D());
        assertNotNull(PhysicsAccess.arcadeWorld());
        assertNotNull(LogAccess.createEngineLog());
    }
}
