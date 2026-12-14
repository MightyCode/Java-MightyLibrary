package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.entities.combat.EntityCombatTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The boxes of the combat drawn with those of the world, counted without GL: one rectangle per box present, an arrow
// while a knockback lasts
class CombatDebugDrawTest {
    private static DebugDraw2D draw() {
        return DebugAccess.debugDraw2D().create(new DebugDraws(true), new IView() {
            @Override
            public Engine engine() {
                return null;
            }

            @Override
            public WindowContext context() {
                return null;
            }

            @Override
            public Camera2D camera2D() {
                return null;
            }

            @Override
            public Camera3D camera3D() {
                return null;
            }
        }, "View");
    }

    @Test
    void theBoxesAreDrawnWithTheWorld() {
        EntityWorld world = new EntityWorld();
        Fighter attacker = new Fighter("attacker", null);
        attacker.setBox(0, 0, 8, 8);
        Hitbox hitbox = attacker.add(new Hitbox(8, 0, 8, 8)).setKnockback(10, 0, 1);
        Fighter target = new Fighter("target", null);
        target.setBox(10, 0, 8, 8);
        target.add(new Hurtbox());
        world.add(attacker);
        world.add(target);
        world.setDebugDrawEnabled(true);

        DebugDraw2D draw = draw();
        world.debugDraw(draw);
        // Two entities, a hurtbox, a hitbox
        assertEquals(4, draw.size());

        world.update(TICK);
        draw.clear();
        world.debugDraw(draw);
        assertEquals(5, draw.size(), "the arrow of the knockback");

        // An absent box is not drawn
        hitbox.setFrameBox("hit");
        draw.clear();
        world.debugDraw(draw);
        assertEquals(4, draw.size());

        world.setDebugDrawEnabled(false);
        draw.clear();
        world.debugDraw(draw);
        assertEquals(0, draw.size());
    }
}
