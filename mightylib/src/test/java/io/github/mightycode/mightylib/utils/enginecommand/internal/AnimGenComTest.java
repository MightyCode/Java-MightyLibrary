package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The command anim without GL: drawing switched by world, errors (the sets and an entity: AnimationPointsGLTest of
// the kit)
@ExtendWith(BareEngineExtension.class)
class AnimGenComTest {
    private Commands commands;
    private EntityWorld room;
    private EntityWorld menu;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.current();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new AnimGenCom(engine::resources, () -> EntityWorlds.of(engine)),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        room = new EntityWorld("room");
        room.add(new Entity("crate"));
        menu = new EntityWorld("menu");
    }

    @Test
    void theDrawingIsSwitchedForEveryWorldOrOne() {
        assertFalse(room.isAnimationDebugDrawEnabled(), "off by default");
        CommandResult on = commands.execute("anim draw on");
        assertTrue(on.isSuccess(), on.getMessage());
        assertTrue(room.isAnimationDebugDrawEnabled());
        assertTrue(menu.isAnimationDebugDrawEnabled());
        assertFalse(room.isDebugDrawEnabled(), "the drawing of the entities is apart");

        assertTrue(commands.execute("anim draw off menu").isSuccess());
        assertTrue(room.isAnimationDebugDrawEnabled());
        assertFalse(menu.isAnimationDebugDrawEnabled());
        assertEquals("menu", commands.execute("anim draw on menu").getData().getJSONArray("worlds").getString(0));
    }

    @Test
    void errors() {
        assertFalse(commands.execute("anim draw on nowhere").isSuccess(), "unknown world");
        assertFalse(commands.execute("anim entity nobody").isSuccess());
        CommandResult still = commands.execute("anim entity crate");
        assertFalse(still.isSuccess());
        assertTrue(still.getMessage().contains("has no animation"), still.getMessage());
        assertFalse(commands.execute("anim").isSuccess(), "a sub command needed");
    }
}
