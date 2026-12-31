package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.AnimationDeclaration;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The components a script declares for its entities (scripts of declared/scripts/declare): a table or a function of
 * the properties, read before init; every kind of field; a key, a field or a value refused at the line of the
 * declaration, the script disabled, no component added; a component already added by Java; once per script.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptDeclarationsTest {
    // The component of the test a script declares as "marker", seen as the sub-object marker
    static final class Marker extends EntityComponent {
        final DeclaredFields fields;

        Marker(DeclaredFields fields) {
            this.fields = fields;
        }
    }

    static final class Other extends EntityComponent {}

    // What the maker of the test makes for a declared animation (the engine's needs GL)
    static final class DeclaredAnimation extends EntityComponent {
        final AnimationDeclaration declaration;

        DeclaredAnimation(AnimationDeclaration declaration) {
            this.declaration = declaration;
        }
    }

    private ScriptedWorldFixture fixture;
    private EntityWorld world;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> registry.scripting()
                .declarable("marker", ScriptFields.of("A marker of the test")
                                .field("count", EScriptFieldType.INTEGER, "A count")
                                .field("scale", EScriptFieldType.NUMBER, "A scale")
                                .field("on", EScriptFieldType.BOOLEAN, "On or off")
                                .field("label", EScriptFieldType.STRING, "A label")
                                .field("tags", EScriptFieldType.STRINGS, "Tags")
                                .field("box", EScriptFieldType.NUMBERS, "A box"),
                        (entity, fields) -> {
                            if ("refused".equals(fields.string("label", null)))
                                throw new ScriptException("the label refused is refused");
                            return new Marker(fields);
                        })
                .declarable("other", ScriptFields.of("Another component of the test")
                                .field("refuse", EScriptFieldType.BOOLEAN, "Refused"),
                        (entity, fields) -> {
                            if (fields.bool("refuse", false))
                                throw new ScriptException("refused");
                            return new Other();
                        })
                // The animation of the engine read by its fields, made without GL
                .replaceDeclarable("animation", AnimationDeclaration.FIELDS,
                        (entity, fields) -> new DeclaredAnimation(AnimationDeclaration.Read(fields)))
                .component(Marker.class, "marker")
                .function("count", ScriptSignature.of("The count").returns("count", EScriptType.INTEGER),
                        (marker, call) -> call.result(marker.fields.integer("count", -1))));
        world = fixture.world;
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private List<String> messages(ELogLevel level) {
        return fixture.messages(level);
    }

    private Entity scripted(String script, MapProperties properties, EntityComponent... components) {
        return fixture.scripted("declare/" + script, 0, 0, 8, 8, properties, components);
    }

    private Entity scripted(String script, EntityComponent... components) {
        return scripted(script, MapProperties.EMPTY, components);
    }

    // The script of the entity is disabled with a failure that starts so
    private void assertRefused(Entity entity, String failure) {
        fixture.assertDisabled(entity, failure);
        assertNull(entity.component(Marker.class), "no component added");
        assertNull(entity.component(Other.class), "no component added");
        assertNull(entity.component(DeclaredAnimation.class), "no component added");
    }

    @Test
    void aTableOfEveryKindReadBeforeInit() {
        Entity entity = scripted("table");
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        assertFalse(entity.component(ScriptComponent.class).isDisabled());
        DeclaredFields fields = marker.fields;
        assertEquals("marker", fields.name());
        assertEquals(3, fields.integer("count", 0));
        assertEquals(1.5, fields.number("scale", 0));
        assertTrue(fields.bool("on", false));
        assertEquals("hi", fields.string("label", null));
        assertEquals(List.of("a", "b"), fields.strings("tags"));
        assertArrayEquals(new double[]{1, 2.5, 3, 4}, fields.numbers("box"));
        assertTrue(fields.has("box"));
        assertThrows(IllegalArgumentException.class, () -> fields.string("count", null), "another type: a bug");
        assertThrows(IllegalArgumentException.class, () -> fields.has("colour"), "not declared: a bug");

        // The sub-object is there in init
        IScriptCall seen = EntityScriptsTest.CallOf(entity.component(ScriptComponent.class), "seenCount");
        assertTrue(seen.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals(3, seen.integer(0));
    }

    @Test
    void aFloatWithAWholeValueIsAnIntegerAndAHalfOneIsRefused() {
        Marker marker = scripted("wholefloat").component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        assertEquals(3, marker.fields.integer("count", 0));
        assertRefused(scripted("halffloat"), "scripts/declare/halffloat.lua:2: components.marker.count: an integer "
                + "expected");
    }

    @Test
    void aFunctionOfTheProperties() {
        Entity entity = scripted("function", MapProperties.builder().integer("Count", 41).build());
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        assertEquals(42, marker.fields.integer("count", 0));
        assertEquals(List.of(), marker.fields.strings("tags"), "an empty list");
        assertNull(marker.fields.numbers("box"), "not written");
        assertEquals(7, marker.fields.number("scale", 7), "the value by default");
    }

    @Test
    void theFieldsOfAnAnimation() {
        Entity entity = scripted("animation");
        DeclaredAnimation made = entity.component(DeclaredAnimation.class);
        assertNotNull(made, messages(ELogLevel.ERROR).toString());
        AnimationDeclaration declaration = made.declaration;
        assertEquals("lever", declaration.set);
        assertEquals("on", declaration.clip);
        assertEquals(-2f, declaration.offsetX);
        assertEquals(1.5f, declaration.offsetY);
        assertTrue(declaration.flipX);
        assertEquals(0.5f, declaration.speed);
        assertTrue(declaration.signalEvents);

        AnimationDeclaration plain = scripted("animationplain").component(DeclaredAnimation.class).declaration;
        assertNull(plain.clip, "the first clip of the set");
        assertEquals(0f, plain.offsetX);
        assertEquals(0f, plain.offsetY);
        assertFalse(plain.flipX);
        assertEquals(1f, plain.speed);
        assertFalse(plain.signalEvents);
    }

    @Test
    void theFieldsOfAnAnimationRefusedAtTheLineOfComponents() {
        assertRefused(scripted("animationnoset"), "scripts/declare/animationnoset.lua:2: components.animation: set: "
                + "the name of a set of animations is required");
        assertRefused(scripted("animationoffset"), "scripts/declare/animationoffset.lua:2: components.animation: "
                + "offset: 2 numbers {x, y}, got 3");
        assertRefused(scripted("animationspeed"), "scripts/declare/animationspeed.lua:2: components.animation: "
                + "speed: a finite number, got NaN");
    }

    @Test
    void anErrorInTheFunctionAtItsLine() {
        assertRefused(scripted("failing"), "scripts/declare/failing.lua:4: boom");
    }

    @Test
    void keysFieldsAndValuesRefusedAtTheLineOfComponents() {
        assertRefused(scripted("unknownkey"), "scripts/declare/unknownkey.lua:2: components.markr: no component of "
                + "this name can be declared (declarable: body, tiles, animation, occluder, ambientLight, cutout, "
                + "zone, route, light, flash, shake, particles, sound, hitbox, hurtbox, marker, other)");
        assertRefused(scripted("unknownfield"), "scripts/declare/unknownfield.lua:3: components.marker.cuont: "
                + "unknown field (fields: count, scale, on, label, tags, box)");
        assertRefused(scripted("wrongtype"), "scripts/declare/wrongtype.lua:2: components.marker.count: an integer "
                + "expected, got string");
        assertRefused(scripted("wronglist"), "scripts/declare/wronglist.lua:2: components.marker.tags[2]: a string "
                + "expected, got number");
        assertRefused(scripted("notalist"), "scripts/declare/notalist.lua:2: components.marker.box: a list of "
                + "numbers expected, with the keys 1, 2, 3...");
        assertRefused(scripted("notatable"), "scripts/declare/notatable.lua:2: components is a table of components "
                + "or a function that returns one, not a number");
    }

    @Test
    void aValueTheReaderRefusesAndAllOrNone() {
        assertRefused(scripted("refused"), "scripts/declare/refused.lua:2: components.marker: the label refused is "
                + "refused");
        assertRefused(scripted("two"), "scripts/declare/two.lua:3: components.other: refused");
    }

    @Test
    void aComponentJavaAlreadyAddedIsDeclaredTwice() {
        Marker byJava = new Marker(null);
        Entity entity = scripted("plain", byJava);
        ScriptComponent script = entity.component(ScriptComponent.class);
        assertTrue(script.isDisabled());
        assertTrue(script.failure().startsWith("scripts/declare/plain.lua:2: components.marker: the entity already "
                + "has the component"), script.failure());
        assertTrue(script.failure().contains("declared twice"), script.failure());
        assertSame(byJava, entity.component(Marker.class));
    }

    // Removed when the entity leaves (what it draws with is released then), made again when it comes back
    @Test
    void declaredAgainWhenTheEntityComesBack() {
        Entity entity = scripted("plain");
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        world.remove(entity);
        world.update(0);
        assertNull(entity.component(Marker.class), "removed with the exit");
        world.add(entity);
        world.update(0);
        assertNotNull(entity.component(Marker.class));
        assertNotSame(marker, entity.component(Marker.class), "made again");
        assertEquals(1, entity.components().stream().filter(component -> component instanceof Marker).count());
        assertFalse(entity.component(ScriptComponent.class).isDisabled(), entity.component(ScriptComponent.class)
                .failure());
        assertEquals(List.of(), messages(ELogLevel.ERROR));
    }
}
