package io.github.mightycode.mightylib.resources.particles;

import io.github.mightycode.mightylib.graphics.particles.EParticleCollision;
import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.EWhenFull;
import io.github.mightycode.mightylib.graphics.particles.EmissionShapes;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.FloatRange;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A particle effect as a resource: its file (.particles) gives the effect the code builds, what is refused and
 * where, the images of its emitters loaded along with it, its reload.
 */
@ExtendWith(BareEngineExtension.class)
class ParticleEffectDataTest {
    private static final String FILE = "particles/read.particles";

    @TempDir
    Path folder;

    private Resources resources;
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        Logger.AddListener(listener);
        Files.createDirectories(folder.resolve("textures"));
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png",
                folder.resolve("textures/effects.png").toFile());
        write("textures/textures.json",
                "{\"textures\": {\"effects\": {\"file\": \"effects.png\", \"qualityType\": \"pixelart\"}}}");
        write("animations/spark.anim", "{\"texture\": \"effects\", \"clips\": {\"burn\": {\"frames\": ["
                + "{\"rect\": [0, 0, 8, 8], \"duration\": 0.1}, {\"rect\": [8, 0, 8, 8], \"duration\": 0.1}]}}}");
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
    }

    private void open() {
        resources = new Resources(new Resources.BatchResourcesMethod("none"), 1, LoaderTestAccess.sources(folder),
                List.of(new TextureDataLoader(), new AnimationSetLoader(), new ParticleEffectLoader()));
        resources.init();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + 10_000;
        do {
            if (System.currentTimeMillis() > end)
                throw new AssertionError("Resources still loading");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        } while (!resources.finishedCurrentLoading());
        MainThreadTestAccess.processAll();
    }

    private List<String> problems() {
        return logs.stream().filter(entry -> entry.level().compareTo(ELogLevel.WARNING) >= 0).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    // The file alone, its images not looked for
    private ParticleEffect read(String json) throws IOException {
        if (resources == null)
            open();
        write(FILE, json);
        ParticleEffectData data = new ParticleEffectData("read", FILE);
        new ParticleEffectReader().read(data, resources);
        return data.effect();
    }

    private static String one(String fields) {
        return "{\"emitters\": {\"a\": {" + fields + "}}}";
    }

    private void refused(String place, String json) {
        String message = assertThrows(ResourceException.class, () -> read(json)).getMessage();
        assertTrue(message.startsWith(FILE + ": " + place + ": "), message);
    }

    @Test
    void theFileGivesTheEffectTheCodeBuilds() throws IOException {
        ParticleEffect read = read("{\"emitters\": {"
                + "\"drop\": {\"burst\": 1, \"lifetime\": 3, \"gravity\": {\"x\": 0, \"y\": 400}, \"size\": [1, 2],"
                + " \"color\": \"#8FB8E0\", \"collision\": \"die\", \"then\": \"splash\", \"capacity\": 64},"
                + "\"splash\": {\"burst\": [3, 5], \"lifetime\": [0.2, 0.4], \"speed\": [20, 60],"
                + " \"direction\": [-180, -90], \"alpha\": [[0, 1], [1, 0]], \"scale\": 2, \"drag\": 0.5,"
                + " \"rotation\": 90, \"spin\": [-180, 180], \"bounce\": 0.25, \"layer\": -1, \"space\": \"frame\","
                + " \"gravity\": {\"x\": [-5, 5], \"y\": [200, 400]},"
                + " \"whenFull\": \"replaceOldest\", \"animation\": \"spark\", \"clip\": \"burn\"},"
                + "\"ember\": {\"rate\": 12, \"regular\": true, "
                + "\"duration\": 2, \"warmUp\": 3, \"lifetime\": \"infinite\","
                + " \"shape\": {\"type\": \"rectangle\", \"width\": 480, \"height\": 10}, \"texture\": \"effects\","
                + " \"regions\": [[0, 0, 4, 4], [4, 0, 4, 4]], \"color\": [[0, \"#FF0000\"], [1, \"#0000FF80\"]],"
                + " \"blend\": \"additive\", \"light\": \"none\"}}}");

        float quarter = (float) Math.toRadians(90);
        ParticleEffect built = ParticleEffect.builder()
                .emitter("drop", ParticleEmitter.builder().burst(1).lifetime(3).gravity(0, 400).size(1, 2)
                        .color(new Vector4f(0x8F / 255f, 0xB8 / 255f, 0xE0 / 255f, 1))
                        .collision(EParticleCollision.DIE).then("splash").capacity(64))
                .emitter("ember", ParticleEmitter.builder().rate(12).regular().duration(2).warmUp(3).infiniteLifetime()
                        .shape(EmissionShapes.rectangle(480, 10)).texture("effects").region(0, 0, 4, 4)
                        .region(4, 0, 4, 4)
                        .color(ColorGradient.linear(new Vector4f(1, 0, 0, 1), new Vector4f(0, 0, 1, 0x80 / 255f)))
                        .blend(EBlendMode.ADDITIVE).light(ELightReception2D.NONE))
                .emitter("splash", ParticleEmitter.builder().burst(3, 5).lifetime(0.2f, 0.4f).speed(20, 60)
                        .direction(-2 * quarter, -quarter).alpha(FloatCurve.linear(1, 0)).scale(FloatCurve.constant(2))
                        .drag(0.5f).rotation(quarter, quarter).spin(-2 * quarter, 2 * quarter).bounce(0.25f).layer(-1)
                        .gravity(FloatRange.of(-5, 5), FloatRange.of(200, 400))
                        .space(EParticleSpace.FRAME).whenFull(EWhenFull.REPLACE_OLDEST).animation("spark", "burn"))
                .build();
        assertEquals(built.names(), read.names());
        for (String name : built.names())
            assertEquals(built.emitter(name), read.emitter(name), name);
        assertEquals(built, read);
        assertTrue(problems().isEmpty(), problems().toString());
    }

    @Test
    void theOtherShapesAreRead() throws IOException {
        assertEquals(EmissionShapes.circle(3),
                read(one("\"burst\": 1, \"shape\": {\"type\": \"circle\", \"radius\": 3}")).emitter(0).shape());
        assertEquals(EmissionShapes.line(-1, 0, 1, 2), read(one("\"burst\": 1, \"shape\": {\"type\": \"line\","
                + " \"from\": {\"x\": -1, \"y\": 0}, \"to\": {\"x\": 1, \"y\": 2}}")).emitter(0).shape());
        assertEquals(EmissionShapes.point(),
                read(one("\"burst\": 1, \"shape\": {\"type\": \"point\"}")).emitter(0).shape());
    }

    @Test
    void errorsNameTheFileAndThePlace() {
        refused("emitters", "{}");
        refused("emitters", "{\"emitters\": {}}");
        refused("emitters.a", "{\"emitters\": {\"a\": 3}}");
        refused("emitters.a", one(""));
        refused("emitters.a.burst", one("\"burst\": \"many\""));
        refused("emitters.a.burst", one("\"burst\": [1, 2, 3]"));
        refused("emitters.a.burst[1]", one("\"burst\": [1, \"x\"]"));
        refused("emitters.a.lifetime", one("\"burst\": 1, \"lifetime\": [2, 1]"));
        refused("emitters.a.lifetime", one("\"burst\": 1, \"lifetime\": 0"));
        refused("emitters.a.rate", one("\"rate\": -1"));
        refused("emitters.a.regular", one("\"rate\": 1, \"regular\": \"yes\""));
        refused("emitters.a.warmUp", one("\"rate\": 1, \"warmUp\": 60"));
        refused("emitters.a.gravity", one("\"burst\": 1, \"gravity\": [0, 1]"));
        refused("emitters.a.gravity.y", one("\"burst\": 1, \"gravity\": {\"x\": 0, \"y\": \"down\"}"));
        refused("emitters.a.gravity.x", one("\"burst\": 1, \"gravity\": {\"x\": [2, 1], \"y\": 0}"));
        refused("emitters.a.gravity.y[1]", one("\"burst\": 1, \"gravity\": {\"x\": 0, \"y\": [1, \"x\"]}"));
        refused("emitters.a.scale", one("\"burst\": 1, \"scale\": [1, 2]"));
        refused("emitters.a.scale", one("\"burst\": 1, \"scale\": 1e39"));
        refused("emitters.a.alpha[1]", one("\"burst\": 1, \"alpha\": [[0, 1], [1]]"));
        refused("emitters.a.alpha", one("\"burst\": 1, \"alpha\": [[1, 1], [0, 0]]"));
        refused("emitters.a.color", one("\"burst\": 1, \"color\": \"red\""));
        refused("emitters.a.color", one("\"burst\": 1, \"color\": \"#12345\""));
        refused("emitters.a.color", one("\"burst\": 1, \"color\": \"#-1+2+3\""));
        refused("emitters.a.color[0][1]", one("\"burst\": 1, \"color\": [[0, \"#GG0000\"]]"));
        refused("emitters.a.shape.type", one("\"burst\": 1, \"shape\": {\"type\": \"star\"}"));
        refused("emitters.a.shape.radius", one("\"burst\": 1, \"shape\": {\"type\": \"circle\"}"));
        refused("emitters.a.shape", one("\"burst\": 1, \"shape\": {\"type\": \"circle\", \"radius\": -1}"));
        refused("emitters.a.regions[0]", one("\"burst\": 1, \"texture\": \"effects\", \"regions\": [[0, 0, 4]]"));
        refused("emitters.a.regions[0][2]",
                one("\"burst\": 1, \"texture\": \"effects\", \"regions\": [[0, 0, 4.5, 4]]"));
        refused("emitters.a.regions[0]", one("\"burst\": 1, \"texture\": \"effects\", \"regions\": [[0, 0, 0, 4]]"));
        refused("emitters.a", one("\"burst\": 1, \"regions\": [[0, 0, 4, 4]]"));
        refused("emitters.a.clip", one("\"burst\": 1, \"animation\": \"spark\""));
        refused("emitters.a.blend", one("\"burst\": 1, \"blend\": \"multiply\""));
        refused("emitters.a.light", one("\"burst\": 1, \"light\": 1"));
        refused("emitters.a.space", one("\"burst\": 1, \"space\": \"screen\""));
        refused("emitters.a.whenFull", one("\"burst\": 1, \"whenFull\": \"replace\""));
        refused("emitters.a.collision", one("\"burst\": 1, \"collision\": true"));
        refused("emitters.a.capacity", one("\"burst\": 1, \"capacity\": 0"));
        refused("emitters.a.capacity", one("\"burst\": 1, \"capacity\": 1.5"));
        refused("emitters.a.bounce", one("\"burst\": 1, \"bounce\": 2"));
        refused("emitters", one("\"burst\": 1, \"then\": \"b\""));
        refused("emitters", "{\"emitters\": {\"a\": {\"burst\": 1, \"then\": \"b\"},"
                + " \"b\": {\"burst\": 1, \"then\": \"a\"}}}");
        String notJson = assertThrows(ResourceException.class, () -> read("not json")).getMessage();
        assertTrue(notJson.startsWith(FILE + ": not a JSON object"), notJson);
    }

    @Test
    void anUnknownFieldIsAWarning() throws IOException {
        read("{\"emitters\": {\"a\": {\"burst\": 1, \"colour\": \"#FFFFFF\","
                + " \"shape\": {\"type\": \"point\", \"radius\": 2}}}, \"version\": 2}");
        assertEquals(List.of(FILE + ": emitters.a.colour: unknown field, ignored",
                FILE + ": emitters.a.shape.radius: unknown field, ignored",
                FILE + ": version: unknown field, ignored"),
                problems().stream().sorted().collect(Collectors.toList()));
    }

    @Test
    void theImagesOfTheEmittersAreLoadedAlongWithTheEffect() throws IOException, InterruptedException {
        write("particles/fire.particles", "{\"emitters\": {"
                + "\"flame\": {\"rate\": 5, \"animation\": \"spark\", \"clip\": \"burn\"},"
                + "\"ash\": {\"rate\": 5, \"texture\": \"effects\"},"
                + "\"smoke\": {\"rate\": 5},"
                + "\"lost\": {\"rate\": 5, \"texture\": \"nothing\"}}}");
        open();
        resources.reference(ParticleEffectData.class, "fire", "test");
        pump();
        ParticleEffectData fire = resources.getResource(ParticleEffectData.class, "fire");
        assertTrue(fire.isLoaded());
        ParticleEffect effect = fire.effect();
        assertEquals(List.of("ash", "flame", "lost", "smoke"), effect.names());
        assertSame(resources.getResource(TextureData.class, "effects"), fire.texture(0));
        assertNull(fire.animationSet(0));
        assertNotNull(fire.animationSet(1));
        assertTrue(fire.animationSet(1).isLoaded(), "loaded along with the effect");
        assertTrue(fire.texture(0).isLoaded(), "loaded along with the effect");
        assertNull(fire.texture(2));
        assertNull(fire.texture(3));
        assertEquals(List.of("particles/fire.particles: emitters.lost.texture: no texture nothing, its particles "
                + "are plain squares"), problems());
    }

    @Test
    void aFollowUpTakesTheImageAndAnUnknownClipIsTold() throws IOException, InterruptedException {
        write("particles/fire.particles", "{\"emitters\": {"
                + "\"ash\": {\"burst\": 1, \"texture\": \"effects\", \"then\": \"mark\"},"
                + "\"mark\": {\"burst\": 1},"
                + "\"smoke\": {\"burst\": 1, \"animation\": \"spark\", \"clip\": \"brun\"}}}");
        open();
        resources.reference(ParticleEffectData.class, "fire", "test");
        pump();
        ParticleEffectData fire = resources.getResource(ParticleEffectData.class, "fire");
        assertSame(resources.getResource(TextureData.class, "effects"), fire.texture(1));

        Particles2D particles = new Particles2D();
        particles.burst(fire, 0, 0);
        particles.update(0.1f);
        particles.unload();
        assertEquals(List.of("The emitter smoke of the particle effect 'fire': no clip brun in the set of animations "
                + "spark, its particles are plain squares"), problems());
    }

    @Test
    void aReloadReadsTheFileAgain() throws IOException, InterruptedException {
        write("particles/fire.particles", one("\"rate\": 5"));
        open();
        resources.reference(ParticleEffectData.class, "fire", "test");
        pump();
        ParticleEffectData fire = resources.getResource(ParticleEffectData.class, "fire");
        int version = fire.getVersion();
        assertEquals(5, fire.effect().emitter("a").rate());

        write("particles/fire.particles", "{\"emitters\": {\"a\": {\"rate\": 9, \"texture\": \"effects\"},"
                + " \"b\": {\"burst\": 2}}}");
        resources.reload(fire);
        pump();
        assertTrue(fire.getVersion() > version);
        assertEquals(9, fire.effect().emitter("a").rate());
        assertEquals(2, fire.effect().emitterCount());
        assertNotNull(fire.texture(0));
        assertTrue(problems().isEmpty(), problems().toString());
    }

    @Test
    void anEffectMadeByTheCodeIsAResourceToo() throws InterruptedException {
        open();
        ParticleEffect effect = ParticleEffect.of(ParticleEmitter.builder().burst(4).texture("effects").build());
        ParticleEffectData alone = new ParticleEffectData("alone", effect);
        assertSame(effect, alone.effect());
        assertNull(alone.texture(0), "not in the resources: plain squares");

        ParticleEffectData made = new ParticleEffectData("made", effect);
        resources.addResourceAndSetUp(ParticleEffectData.class, made);
        resources.reference(ParticleEffectData.class, "made", "test");
        pump();
        assertTrue(made.isLoaded());
        assertSame(effect, made.effect());
        assertNotNull(made.texture(0));

        resources.release(ParticleEffectData.class, "made", "test");
        pump();
        assertSame(effect, made.effect(), "no file to read it again from");
    }
}
