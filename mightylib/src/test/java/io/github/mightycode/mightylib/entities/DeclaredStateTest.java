package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/*
 * What a reload keeps of the components a script declares when their declaration changes: all are made again, each one
 * with the state its reader kept (IDeclarationReader.keep), a value whose field changed taken from the new version. The
 * reader of a game, across the versions refused; then those of the engine (the route: RouteDeclarationTest, the sound:
 * SoundDeclarationTest, the zone: ScriptZoneTest).
 */
@ExtendWith(BareEngineExtension.class)
class DeclaredStateTest {
    private static final float TICK = 0.25f;
    private static final float EPSILON = 1e-5f;

    // The component of a game, declared as "lamp"
    private static final class Lamp extends EntityComponent {
        boolean lit;
        int power;
        boolean discarded;

        @Override
        protected void onDiscarded() {
            discarded = true;
        }
    }

    // Another class the same reader may make
    private static final class Candle extends EntityComponent {}

    private static final class LampReader implements IDeclarationReader {
        final List<Lamp> made = new ArrayList<>();
        int restored;

        @Override
        public EntityComponent read(Entity entity, DeclaredFields fields) {
            if (fields.bool("candle", false))
                return new Candle();
            Lamp lamp = new Lamp();
            lamp.lit = true;
            lamp.power = (int) fields.integer("power", 1);
            made.add(lamp);
            return lamp;
        }

        @Override
        public IDeclaredState keep(EntityComponent previous, DeclaredFields fields) {
            if (!(previous instanceof Lamp))
                return null;
            assertNotNull(previous.entity().world(), "still in the world");
            Lamp lamp = (Lamp) previous;
            return (component, now) -> {
                ++restored;
                ((Lamp) component).lit = lamp.lit;
                if (now.isSame(fields, "power"))
                    ((Lamp) component).power = lamp.power;
            };
        }
    }

    @TempDir
    Path folder;

    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private final LampReader lamps = new LampReader();
    private ScriptedWorldFixture fixture;
    private Entity entity;
    // For the components drawn with a window (animation, tiles); null for the engine not started of the extension
    private Engine headless;
    private Runnable leaveHeadless;

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
        if (headless != null) {
            leaveHeadless.run();
            HeadlessEngineTestAccess.shutdown(headless);
        }
    }

    private void startHeadless() throws IOException {
        Path resources = Files.createDirectories(folder.resolve("engine"));
        headless = HeadlessEngineTestAccess.start(new EngineConfig(), resources, true);
        assertNotNull(headless);
        leaveHeadless = HeadlessEngineTestAccess.enter(headless);
    }

    private void write(String components) throws IOException {
        Path file = folder.resolve("scripts/thing.lua");
        Files.createDirectories(file.getParent());
        Files.write(file, ("local Thing = {}\nThing.components = {" + components + "}\nreturn Thing\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    // An entity of a script of these components, after a tick; the sets of animations of lights/ (torch)
    private void start(String components) throws Exception {
        Path sources = TestFiles.path("lights");
        List<Path> files;
        try (Stream<Path> found = Files.walk(sources)) {
            files = found.filter(Files::isRegularFile).filter(file -> !file.toString().endsWith(".lua"))
                    .collect(Collectors.toList());
        }
        for (Path file : files) {
            Path copy = folder.resolve(sources.relativize(file).toString());
            Files.createDirectories(copy.getParent());
            Files.copy(file, copy);
        }
        write(components);
        fixture = new ScriptedWorldFixture(folder, registry -> registry.scripting()
                .declarable("lamp", ScriptFields.of("A lamp of the game")
                        .field("power", EScriptFieldType.INTEGER, "Its power")
                        .field("candle", EScriptFieldType.BOOLEAN, "A candle instead"), lamps)
                .declarable("refused", ScriptFields.of("Refused by its reader"), (owner, fields) -> {
                    throw new ScriptException("refused");
                }), List.of(new TextureDataLoader(), new AnimationSetLoader()));
        physics.setCollisionCategories(fixture.registrations.collisionCategories());
        fixture.world.setPhysics(physics);
        entity = fixture.scripted("thing", 0, 0, 8, 8, MapProperties.EMPTY);
        fixture.world.update(TICK);
        assertEquals("[]", fixture.errors());
    }

    // Taken by the entity, no time spent
    private void reload(String components) throws Exception {
        write(components);
        fixture.reload("thing");
        fixture.world.update(0);
    }

    private <T extends EntityComponent> T the(Class<T> type) {
        T component = entity.component(type);
        assertNotNull(component, type.getSimpleName() + ": " + fixture.errors());
        return component;
    }

    // Of the component made again by a reload to these components
    private <T extends EntityComponent> T madeAgain(Class<T> type, String components) throws Exception {
        T previous = the(type);
        reload(components);
        T made = the(type);
        assertNotSame(previous, made);
        assertFalse(the(ScriptComponent.class).isDisabled(), fixture.errors());
        return made;
    }

    @Test
    void theReaderOfAGameKeepsWhatTheNewVersionDoesNotChange() throws Exception {
        start("lamp = { power = 2 }");
        the(Lamp.class).lit = false;
        the(Lamp.class).power = 7;

        // Another component changed
        Lamp made = madeAgain(Lamp.class, "lamp = { power = 2 }, shake = {}");
        assertFalse(made.lit);
        assertEquals(7, made.power);

        made = madeAgain(Lamp.class, "lamp = { power = 3 }, shake = {}");
        assertFalse(made.lit);
        assertEquals(3, made.power, "the value the author just wrote");
    }

    @Test
    void theStateGoesThroughTheVersionsRefused() throws Exception {
        start("lamp = {}");
        the(Lamp.class).lit = false;
        for (int i = 0; i < 2; ++i) {
            reload("lamp = { power = \"high\" }");
            assertNull(entity.component(Lamp.class));
            assertTrue(the(ScriptComponent.class).isDisabled());
        }
        reload("lamp = {}");
        assertFalse(the(Lamp.class).lit);
        assertEquals(1, lamps.restored);

        // Accepted without it: forgotten
        reload("shake = {}");
        reload("lamp = {}");
        assertTrue(the(Lamp.class).lit);
        assertEquals(1, lamps.restored);
    }

    @Test
    void anEntityThatLeftForgetsTheStateOfAVersionRefused() throws Exception {
        start("lamp = {}");
        the(Lamp.class).lit = false;
        reload("lamp = { power = \"high\" }");
        fixture.world.remove(entity);
        fixture.world.update(0);
        write("lamp = {}");
        fixture.reload("thing");
        fixture.world.add(entity);
        fixture.world.update(0);
        assertTrue(the(Lamp.class).lit);
        madeAgain(Lamp.class, "lamp = {}, shake = {}");
        assertEquals(1, lamps.restored, "that of its new life");
        assertTrue(the(Lamp.class).lit);
    }

    @Test
    void aComponentOfAnotherClassTakesNoState() throws Exception {
        start("lamp = {}");
        reload("lamp = { candle = true }");
        assertNotNull(the(Candle.class));
        reload("lamp = {}");
        assertTrue(the(Lamp.class).lit);
        assertEquals(0, lamps.restored);
        assertEquals("[]", fixture.errors());
    }

    // The components made before the one refused never enter: told so, those of a game too
    @Test
    void theComponentsOfADeclarationRefusedAreDiscarded() throws Exception {
        start("lamp = {}");
        reload("lamp = {}, refused = {}");
        assertTrue(the(ScriptComponent.class).isDisabled());
        for (int i = 1; i < lamps.made.size(); ++i)
            assertTrue(lamps.made.get(i).discarded);
        assertFalse(lamps.made.get(0).discarded, "removed, not discarded");
    }

    @Test
    void aBodyStaysOutOfThePhysicsInItsCategories() throws Exception {
        start("body = { gravity = 0 }");
        ArcadeBodyComponent previous = the(ArcadeBodyComponent.class);
        previous.body().setCategories(6).setMask(5).setVelocity(3, -2);
        previous.setSolid(false);

        ArcadeBody made = madeAgain(ArcadeBodyComponent.class, "body = { gravity = 0, stepHeight = 2 }").body();
        assertFalse(the(ArcadeBodyComponent.class).isSolid());
        assertFalse(made.isInWorld());
        assertEquals(6, made.categories());
        assertEquals(5, made.mask());
        assertEquals(3, made.velocityX(), EPSILON);
        assertEquals(2, made.stepHeight(), EPSILON);

        made = madeAgain(ArcadeBodyComponent.class, "body = { gravity = 0, categories = { \"actor\" } }").body();
        assertNotEquals(6, made.categories(), "written by the new version");
        assertEquals(5, made.mask());
    }

    @Test
    void theBoxesOfTheCombat() throws Exception {
        start("hurtbox = { invincibleTime = 5 }, hitbox = { damage = 2, active = false }");
        the(Hurtbox.class).setInvincible(4).setEnabled(false);
        the(Hitbox.class).setBox(1, 2, 3, 4).setDamage(9).setDirection(0, 1).setKnockback(5, 6, 7).setAttack("up")
                .activate();

        Hitbox hitbox = madeAgain(Hitbox.class, "hurtbox = { invincibleTime = 2 }, "
                + "hitbox = { damage = 3, active = false }");
        Hurtbox hurtbox = the(Hurtbox.class);
        assertEquals(4, hurtbox.invincibleRemaining(), EPSILON);
        assertEquals(2, hurtbox.invincibleTime(), EPSILON);
        assertFalse(hurtbox.isEnabled());
        assertTrue(hitbox.isActive());
        assertEquals(3, hitbox.damage(), EPSILON, "written by the new version");
        assertEquals(1, hitbox.directionY(), EPSILON);
        assertEquals(5, hitbox.knockback(), EPSILON);
        assertEquals("up", hitbox.attack());
        assertTrue(hitbox.toString().contains("box 1.0, 2.0, 3.0, 4.0"), hitbox.toString());
    }

    @Test
    void aLightAsTheScriptLeftIt() throws Exception {
        start("light = { radius = 2, intensity = 1 }");
        PointLight2D previous = (PointLight2D) the(Light2DComponent.class).light();
        previous.setEnabled(false).setColor(new Color4f(1, 0, 0, 1)).setIntensity(0.5f).setSize(6, 2);
        the(Light2DComponent.class).setOffset(1, 3);

        PointLight2D made = (PointLight2D) madeAgain(Light2DComponent.class,
                "light = { radius = 2, intensity = 3, shadows = true }").light();
        assertFalse(made.isEnabled());
        assertEquals(0, made.getColor().y, EPSILON);
        assertEquals(6, made.getWidth(), EPSILON);
        assertEquals(2, made.getHeight(), EPSILON);
        assertEquals(3, the(Light2DComponent.class).offsetY(), EPSILON);
        assertEquals(3, made.getIntensity(), EPSILON, "written by the new version");
        assertTrue(made.castsShadows());

        made = (PointLight2D) madeAgain(Light2DComponent.class, "light = { radius = 4, texture = \"torch\" }").light();
        assertEquals(8, made.getWidth(), EPSILON);
        assertEquals(0, made.getFalloff(), EPSILON, "that of a pattern by default");
        assertEquals("torch", made.getTexture());
    }

    @Test
    void theClipOfALightAndOfAnAnimationGoesOn() throws Exception {
        startHeadless();
        String both = "light = { radius = 2, set = \"torch\" }, animation = { set = \"torch\" }";
        start(both);
        the(AnimationComponent.class).setFlipX(true).setVisible(false);
        Animator drawn = the(AnimationComponent.class).animator();
        drawn.play("out");
        drawn.update(1.5f);
        the(Light2DComponent.class).pattern().play("out");
        the(Light2DComponent.class).pattern().setAllAnimationSpeed(2);

        AnimationComponent made = madeAgain(AnimationComponent.class, both + ", shake = {}");
        assertTrue(made.isFlipX());
        assertFalse(made.isVisible());
        assertEquals("out", made.animator().getCurrentName());
        assertEquals(1, made.animator().getCurrentAnimation().getCurrentFrame());
        assertEquals(0.75f, made.animator().getCurrentAnimation().progress(), EPSILON);
        Animator pattern = the(Light2DComponent.class).pattern();
        assertEquals("out", pattern.getCurrentName());
        assertEquals(2, pattern.getCurrentAnimationSpeed(), EPSILON);

        made = madeAgain(AnimationComponent.class, "animation = { set = \"torch\", clip = \"flicker\", flipX = false }");
        assertEquals("flicker", made.animator().getCurrentName(), "written by the new version");
        assertFalse(made.isFlipX());
    }

    @Test
    void theTilesStayCutAndHidden() throws Exception {
        startHeadless();
        String tiles = "tiles = { set = \"torch\", tiles = {0}";
        start(tiles + " }");
        the(TilesComponent.class).cutTo(1, 2, 3, 4).setVisible(false).setSize(5, 6);
        TilesComponent made = madeAgain(TilesComponent.class, tiles + ", offset = {1, 1} }");
        assertFalse(made.isVisible());
        assertEquals(5, made.width(), EPSILON);
        made = madeAgain(TilesComponent.class, tiles + ", size = {2, 2} }");
        assertEquals(2, made.width(), EPSILON, "written by the new version");
    }

    @Test
    void aFlashAndAShakeGoOn() throws Exception {
        start("flash = {}, shake = {}");
        the(FlashComponent.class).blink(new Color4f(1, 0, 0, 1), 1);
        the(ShakeComponent.class).shake(1, 2, 2);
        fixture.world.update(TICK);

        FlashComponent flash = madeAgain(FlashComponent.class, "flash = {}, shake = {}, lamp = {}");
        assertTrue(flash.isActive());
        assertEquals(0, flash.flash().color().y, EPSILON);
        assertTrue(the(ShakeComponent.class).isShaking());
        // Three quarters of a second: the normal half of the blink; the shake ends at a second in all
        fixture.world.update(2 * TICK);
        assertEquals(0, flash.flash().amount(), EPSILON);
        assertTrue(the(ShakeComponent.class).isShaking());
        fixture.world.update(TICK);
        assertFalse(the(ShakeComponent.class).isShaking());

        // None running
        flash.stop();
        madeAgain(ShakeComponent.class, "flash = {}, shake = {}");
        assertFalse(the(ShakeComponent.class).isShaking());
        assertFalse(the(FlashComponent.class).isActive());
    }

    @Test
    void theOccluderTheAmbientLightAndTheCutout() throws Exception {
        String all = "occluder = {}, ambientLight = {}, cutout = {}";
        start(all);
        the(Occluder2DComponent.class).setEnabled(false).setRotation(1);
        the(AmbientLightZone2DComponent.class).setEnabled(false).setOrder(3).setEdgeFade(1, 2, 3, 4)
                .setColor(new Color4f(1, 0, 0, 1)).setRotation(2);
        the(Cutout2DComponent.class).setEnabled(false).setRadius(3);

        Occluder2DComponent occluder = madeAgain(Occluder2DComponent.class, all + ", shake = {}");
        assertFalse(occluder.isEnabled());
        assertEquals(1, occluder.rotation(), EPSILON);
        AmbientLightZone2DComponent zone = the(AmbientLightZone2DComponent.class);
        assertFalse(zone.isEnabled());
        assertEquals(3, zone.zone().getOrder());
        assertEquals(4, zone.zone().getEdgeFadeBottom(), EPSILON);
        assertEquals(1, zone.zone().getColor().x, EPSILON);
        assertEquals(2, zone.rotation(), EPSILON);
        assertFalse(the(Cutout2DComponent.class).isEnabled());
        assertEquals(3, the(Cutout2DComponent.class).radius(), EPSILON);

        madeAgain(Cutout2DComponent.class, "cutout = { width = 2, height = 2 }, occluder = { enabled = true }");
        assertTrue(the(Cutout2DComponent.class).isRectangle(), "written by the new version");
        assertTrue(the(Occluder2DComponent.class).isEnabled());
    }

    @Test
    void theZoneAsTheScriptMovedIt() throws Exception {
        start("zone = {}");
        the(ArcadeZoneComponent.class).setBox(2, 0, 4, 4).setEnabled(false);
        ArcadeZoneComponent made = madeAgain(ArcadeZoneComponent.class, "zone = {}, shake = {}");
        assertFalse(made.isEnabled());
        assertEquals(4, made.zone().width(), EPSILON);
    }
}
