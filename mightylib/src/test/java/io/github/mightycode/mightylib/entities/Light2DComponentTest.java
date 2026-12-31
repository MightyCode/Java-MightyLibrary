package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.resources.animation.AnimationResources;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static io.github.mightycode.mightylib.resources.animation.AnimationResources.*;
import static org.junit.jupiter.api.Assertions.*;

// A light carried by an entity: placed where the entity is drawn between two updates (its carrier included), plus its
// offset; it waits without a lighting; its animated pattern (the frames of a clip of a set); without GL (the lighting itself: Lighting2DGLTest of the kit)
@ExtendWith(BareEngineExtension.class)
class Light2DComponentTest {
    @TempDir
    Path folder;

    private float fixed;
    private GameTime time;
    private final ManualClock clock = new ManualClock();
    private EntityWorld world;
    private final Vector2f placed = new Vector2f();
    private final Vector2f drawn = new Vector2f();

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        fixed = time.fixedDeltaTime();
        world = new EntityWorld().setClock(clock);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        world.clear();
    }

    private void tick() {
        clock.tick(fixed);
        world.update();
    }

    private void frame(float since) {
        clock.setSinceAdvance(since);
        MainUtilsAccess.time().beginFrame(time, true);
    }

    private static Vector2f anchorOf(Light2DComponent component, Vector2f out) {
        component.light().getAnchor().position(component.light(), out);
        return out;
    }

    @Test
    void theLightIsDrawnAtTheMiddleOfTheEntityBetweenTwoUpdates() {
        Walker walker = new Walker("walker", 4, 0);
        walker.setSize(2, 4);
        Light2DComponent component = walker.add(new Light2DComponent(new PointLight2D()));
        world.add(walker);
        tick();

        frame(fixed / 4);
        walker.drawPosition(drawn);
        assertEquals(1f, drawn.x, 1e-4f);
        anchorOf(component, placed);
        assertEquals(drawn.x + 1f, placed.x, 1e-4f, "the middle of the entity drawn, not of its update");
        assertEquals(drawn.y + 2f, placed.y, 1e-4f);

        component.setOffset(0.5f, -1f);
        anchorOf(component, placed);
        assertEquals(drawn.x + 0.5f, placed.x, 1e-4f, "its offset from the top left corner");
        assertEquals(drawn.y - 1f, placed.y, 1e-4f);
    }

    @Test
    void aLightOnACarriedEntityFollowsItsCarrier() {
        Walker platform = new Walker("platform", 3, 0);
        Entity lamp = new Entity("lamp").setSize(1, 1);
        Light2DComponent component = lamp.add(new Light2DComponent(new PointLight2D()));
        world.add(platform);
        world.add(lamp);
        lamp.attachTo(platform, 2, -1);
        tick();

        frame(fixed / 2);
        Vector2f carrier = platform.drawPosition(new Vector2f());
        anchorOf(component, placed);
        assertEquals(carrier.x + 2f + 0.5f, placed.x, 1e-4f);
        assertEquals(carrier.y - 1f + 0.5f, placed.y, 1e-4f);
        assertNotEquals(lamp.x() + 0.5f, placed.x, "between two updates");
    }

    @Test
    void withoutLightingTheLightWaits() {
        Entity lamp = new Entity("lamp");
        Light2DComponent component = lamp.add(new Light2DComponent(new PointLight2D()));
        world.add(lamp);
        assertNull(world.lighting2D());
        assertNull(component.light().getLighting());
        assertTrue(world.remove(lamp));
        assertThrows(IllegalArgumentException.class, () -> new Light2DComponent(null));
    }

    private Animator patternOf(String clip) throws IOException, InterruptedException {
        AnimationResources resources = AnimationResources.create(folder).load();
        Animator animator = new Animator(resources.resources(), resources.set());
        animator.play(clip);
        return animator;
    }

    // The region read of the light: u0, v0, u1, v1 of a frame of the sheet of 32 x 16 pixels
    private static void assertRegion(PointLight2D light, float u0, float v0, float u1, float v1, String message) {
        Vector4f region = light.getTextureRegion(new Vector4f());
        assertEquals(u0, region.x, 1e-6f, message);
        assertEquals(v0, region.y, 1e-6f, message);
        assertEquals(u1, region.z, 1e-6f, message);
        assertEquals(v1, region.w, 1e-6f, message);
    }

    @Test
    void thePatternFollowsTheFramesOfItsClipAtTheTimeOfTheWorld() throws IOException, InterruptedException {
        Entity torch = new Entity("torch").setSize(1, 1);
        PointLight2D light = new PointLight2D();
        Light2DComponent component = torch.add(new Light2DComponent(light));
        Animator animator = patternOf(WALK_LOOP);
        assertSame(component, component.setPattern(animator));
        assertSame(animator, component.pattern());
        world.add(torch);
        assertEquals("hero", light.getTexture(), "the texture of the set, from the start");
        assertRegion(light, 0f, 0f, 8f / SHEET_WIDTH, 8f / SHEET_HEIGHT, "its first frame");

        clock.tick(FIRST);
        world.update();
        assertRegion(light, 8f / SHEET_WIDTH, 0f, 16f / SHEET_WIDTH, 8f / SHEET_HEIGHT, "its second frame");

        clock.setPaused(true).tick(0f);
        world.update();
        world.update();
        assertRegion(light, 8f / SHEET_WIDTH, 0f, 16f / SHEET_WIDTH, 8f / SHEET_HEIGHT, "no move in a pause");

        clock.setPaused(false).tick(SECOND);
        world.update();
        assertRegion(light, 16f / SHEET_WIDTH, 0f, 24f / SHEET_WIDTH, 1f, "its third frame, 8 x 16 pixels");
    }

    @Test
    void aFrameShownBeforeAnyUpdateIsTheOneDrawn() throws IOException, InterruptedException {
        Entity lamp = new Entity("lamp").setSize(1, 1);
        PointLight2D light = new PointLight2D();
        Light2DComponent component = lamp.add(new Light2DComponent(light).setPattern(patternOf(WALK_LOOP)));
        world.add(lamp);

        component.pattern().show(WALK_LOOP, 2);
        anchorOf(component, placed);
        assertRegion(light, 16f / SHEET_WIDTH, 0f, 24f / SHEET_WIDTH, 1f, "read again when the light is placed");
    }

    @Test
    void withoutPatternTheLightHasNoTexture() throws IOException, InterruptedException {
        PointLight2D light = new PointLight2D();
        light.setTexture("halo");
        Light2DComponent component = new Light2DComponent(light);
        component.setPattern(null);
        assertEquals("halo", light.getTexture(), "no pattern before: its texture kept");

        component.setPattern(patternOf(RUN));
        assertEquals("hero", light.getTexture());
        assertRegion(light, 0f, 8f / SHEET_HEIGHT, 8f / SHEET_WIDTH, 1f, "the first frame of run");
        component.setPattern(null);
        assertNull(component.pattern());
        assertNull(light.getTexture(), "the pattern removed: no texture");
        assertRegion(light, 0f, 0f, 1f, 1f, "the whole texture");
    }

    @Test
    void onlyAPointLightHasAPattern() throws IOException, InterruptedException {
        Light2D other = new Light2D() {
            @Override
            protected boolean bounds(float x, float y, Vector4f out) {
                return false;
            }

            @Override
            protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                                float intensity) {
                // Nothing drawn
            }
        };
        Light2DComponent component = new Light2DComponent(other);
        Animator animator = patternOf(RUN);
        assertThrows(IllegalStateException.class, () -> component.setPattern(animator));
        assertNull(component.pattern());
        assertSame(component, component.setPattern(null), "no pattern: any light");
    }
}
