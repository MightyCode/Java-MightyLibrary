package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// A sound carried by an entity in an engine without sound service: nothing is played, without error
@ExtendWith(BareEngineExtension.class)
class SoundComponentAloneTest {
    @Test
    void nothingIsPlayedWithoutService() {
        EntityWorld world = new EntityWorld();
        Entity entity = new Entity("source");
        SoundComponent loop = entity.add(new SoundComponent(new SoundSettings("wind").loop()));
        world.add(entity);
        loop.play();
        loop.restart();
        assertFalse(loop.isPlaying());
        assertNull(loop.sound());
        loop.stop();
        world.clear();
        assertEquals(0, world.size());
    }
}
