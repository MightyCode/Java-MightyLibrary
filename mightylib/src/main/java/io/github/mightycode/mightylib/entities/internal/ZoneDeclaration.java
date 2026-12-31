package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.ArcadeZoneComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.util.ArrayList;
import java.util.List;

/**
 * The zone a script declares for its entities ({@code components = { zone = { box = {0, 0, 32, 8} } }}): an
 * {@link ArcadeZoneComponent} in the physics world of the scene, its sub-object {@code self.zone} and its callbacks.
 */
final class ZoneDeclaration {
    private static final ScriptFields FIELDS = ScriptFields.of("A zone of the arcade physics that notices the entities "
                    + "whose body is in it, and blocks nothing: self.zone, onZoneEnter, onZoneExit")
            .field("box", EScriptFieldType.NUMBERS, "{x, y, width, height}: the offset from the top left corner of the "
                    + "entity and the size, units; the box of the entity by default")
            .field("detects", EScriptFieldType.STRINGS, "The categories of collision of the bodies it notices: "
                    + "{\"actor\"} by default")
            .field("enabled", EScriptFieldType.BOOLEAN, "Notices from the start, true by default");

    private ZoneDeclaration() {}

    static void Register(ScriptingSection scripting) {
        scripting.callback(ZoneCallbacks.ENTER, ScriptSignature.of("An entity is in the zone of the entity "
                                + "(self.zone) and was not before, during the update of the entity after the step")
                        .argument("other", EScriptType.ENTITY))
                .callback(ZoneCallbacks.EXIT, ScriptSignature.of("An entity told by onZoneEnter is no longer in the "
                                + "zone: once for each entry, other is nil for an entity gone from its world")
                        .optional("other", EScriptType.ENTITY));

        scripting.component(ArcadeZoneComponent.class, "zone")
                .function("entities", ScriptSignature.of("The entities in the zone, in the order they entered: those "
                                + "told by onZoneEnter and not by onZoneExit, without those gone from their world")
                                .returns("entities", EScriptType.ENTITIES),
                        (zone, call) -> ScriptComponent.results(call, zone.entities()))
                .function("count", ScriptSignature.of("The number of entities in the zone: one that has just "
                                + "disappeared counts until its onZoneExit")
                                .returns("count", EScriptType.INTEGER),
                        (zone, call) -> call.result(zone.entities().size()))
                .function("contains", ScriptSignature.of("Whether this entity is in the zone")
                                .argument("other", EScriptType.ENTITY).returns("inside", EScriptType.BOOLEAN),
                        (zone, call) -> call.result(zone.contains(ScriptComponent.entity(call, 0))))
                .function("setEnabled", ScriptSignature.of("Whether it notices the entities: disabled, those inside "
                                + "exit at the next update").argument("enabled", EScriptType.BOOLEAN),
                        (zone, call) -> zone.setEnabled(call.bool(0)))
                .function("isEnabled", ScriptSignature.of("It notices the entities")
                                .returns("enabled", EScriptType.BOOLEAN),
                        (zone, call) -> call.result(zone.isEnabled()))
                .function("setBox", ScriptSignature.of("Changes its box: the offset from the top left corner of the "
                                + "entity and the size, units; noticed from the next step")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER),
                        (zone, call) -> ScriptChecks.Check(() -> zone.setBox((float) call.number(0),
                                (float) call.number(1), (float) call.number(2), (float) call.number(3)),
                                "zone:setBox"));

        scripting.declarable("zone", FIELDS,
                new KeepingReader<>(ZoneDeclaration::Make, ArcadeZoneComponent.class, ZoneDeclaration::Keep));
    }

    // Those told in do not enter again
    private static IDeclaredState Keep(ArcadeZoneComponent previous, DeclaredFields before) {
        List<Entity> told = new ArrayList<>(previous.entities());
        return (component, fields) -> {
            ArcadeZoneComponent next = (ArcadeZoneComponent) component;
            if (fields.isSame(before, "box"))
                EntitiesAccess.componentStates().copyZoneBox(next, previous);
            if (fields.isSame(before, "enabled"))
                next.setEnabled(previous.isEnabled());
            EntitiesAccess.componentStates().resumeZone(next, told);
        };
    }

    // The component, its values checked: a value refused is an error at the line of the components of the script
    private static EntityComponent Make(Entity entity, DeclaredFields fields) {
        EntityWorld world = entity.world();
        ArcadeWorld2D physics = world == null ? null : world.physics();
        if (physics == null)
            throw new ScriptException("no physics world: the scene gives one to the world of the entities "
                    + "(EntityWorld.setPhysics)");

        ArcadeZoneComponent zone = new ArcadeZoneComponent();
        double[] box = fields.numbers("box");
        if (box != null && box.length != 4)
            throw new ScriptException("box: 4 numbers {x, y, width, height}, got " + box.length);
        float width = box == null ? entity.width() : (float) box[2];
        float height = box == null ? entity.height() : (float) box[3];
        // Refused here rather than when the zone enters the physics, without the line
        if (!(width * physics.pixelsPerUnit() >= 0.5f) || !(height * physics.pixelsPerUnit() >= 0.5f))
            throw new ScriptException("box: at least one pixel wide and high, got " + width + " x " + height
                    + " units" + (box == null ? " (the box of the entity)" : ""));
        if (box != null)
            ScriptChecks.Check(() -> zone.setBox((float) box[0], (float) box[1], width, height), "box");
        if (fields.has("detects"))
            zone.setDetects(EngineEntityScripting.Mask(physics.collisionCategories(), fields.strings("detects"),
                    "detects"));
        return zone.setEnabled(fields.bool("enabled", true));
    }
}
