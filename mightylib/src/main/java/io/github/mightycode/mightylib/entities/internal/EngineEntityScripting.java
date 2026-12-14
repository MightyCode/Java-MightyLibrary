package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

/**
 * What the engine declares for the scripts of the entities (its plugin), as a game would: the methods of every
 * entity, those its glue makes itself (declared for the documentation), the fields props and saved, the callbacks it
 * calls, its components seen as sub-objects (sprite, body).
 */
public final class EngineEntityScripting {
    private EngineEntityScripting() {}

    public static void Register(ScriptingSection scripting) {
        scripting.entityMethod(Entity.class, "x", ScriptSignature.of("The left side, units")
                        .returns("x", EScriptType.NUMBER), (entity, call) -> call.result((double) entity.x()))
                .entityMethod(Entity.class, "y", ScriptSignature.of("The top side, units")
                        .returns("y", EScriptType.NUMBER), (entity, call) -> call.result((double) entity.y()))
                .entityMethod(Entity.class, "width", ScriptSignature.of("The width, units")
                                .returns("width", EScriptType.NUMBER),
                        (entity, call) -> call.result((double) entity.width()))
                .entityMethod(Entity.class, "height", ScriptSignature.of("The height, units")
                                .returns("height", EScriptType.NUMBER),
                        (entity, call) -> call.result((double) entity.height()))
                .entityMethod(Entity.class, "setPosition", ScriptSignature.of("Places the top left corner, units")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER),
                        (entity, call) -> entity.setPosition((float) call.number(0), (float) call.number(1)))
                .entityMethod(Entity.class, "moveBy", ScriptSignature.of("Moves the entity, units")
                                .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER),
                        (entity, call) -> entity.moveBy((float) call.number(0), (float) call.number(1)))
                .entityMethod(Entity.class, "name", ScriptSignature.of("The name, nil for none")
                        .returnsOptional("name", EScriptType.STRING), (entity, call) -> call.result(entity.name()))
                .entityMethod(Entity.class, "id", ScriptSignature.of("The identifier map#object, nil for an "
                                + "entity made by the code").returnsOptional("id", EScriptType.STRING),
                        (entity, call) -> {
                            EntityId id = entity.id();
                            call.result(id == null ? null : id.toString());
                        })
                .entityMethod(Entity.class, "subscribe", ScriptSignature.of("Receives the topic of the bus in "
                                + "onSignal").argument("topic", EScriptType.SYMBOL),
                        (entity, call) -> InWorld(entity).signals().subscribe(Name(call, 0), entity))
                .entityMethod(Entity.class, "unsubscribe", ScriptSignature.of("No longer receives the topic")
                                .argument("topic", EScriptType.SYMBOL).returns("was", EScriptType.BOOLEAN),
                        (entity, call) -> call.result(InWorld(entity).signals().unsubscribe(Name(call, 0), entity)))
                .entityMethod(Entity.class, "destroy", ScriptSignature.of("Removes the entity from its world (it "
                                + "comes back with its map)").returns("removed", EScriptType.BOOLEAN),
                        (entity, call) -> call.result(entity.removeFromWorld()))
                .entityMethod(Entity.class, "removeForGood", ScriptSignature.of("Removes the entity for good: its "
                                + "map no longer makes it"),
                        (entity, call) -> {
                            if (entity.id() == null)
                                throw new ScriptException("removeForGood: the entity has no map id");
                            entity.removeForGood();
                        })
                .entityMethod(Entity.class, "attachTo", ScriptSignature.of("Carried by another entity, at this "
                                + "offset from its top left corner (units)").argument("carrier", EScriptType.ENTITY)
                                .optional("offsetX", EScriptType.NUMBER).optional("offsetY", EScriptType.NUMBER),
                        (entity, call) -> {
                            Entity carrier = ScriptComponent.entity(call, 0);
                            try {
                                entity.attachTo(carrier, (float) call.number(1, 0), (float) call.number(2, 0));
                            } catch (IllegalStateException | IllegalArgumentException e) {
                                throw new ScriptException("attachTo: " + e.getMessage());
                            }
                        })
                .entityMethod(Entity.class, "detach", ScriptSignature.of("No longer carried"),
                        (entity, call) -> entity.detach());

        // Made by the glue of the entities (entity.lua): any value, or no call of Java
        scripting.docOnlyMethod(Entity.class, "isAlive", ScriptSignature.of("False once the entity left its world "
                        + "(every other method then fails)").returns("alive", EScriptType.BOOLEAN))
                .docOnlyMethod(Entity.class, "send", ScriptSignature.of("Sends a signal to the entity of a link of "
                                + "the map (after this update)").argument("property", EScriptType.SYMBOL)
                        .argument("signal", EScriptType.SYMBOL).optional("value", EScriptType.VALUE)
                        .returns("sent", EScriptType.BOOLEAN))
                .docOnlyMethod(Entity.class, "emit", ScriptSignature.of("Sends a signal to the entity of every "
                                + "link of the map").argument("signal", EScriptType.SYMBOL)
                        .optional("value", EScriptType.VALUE).returns("count", EScriptType.INTEGER))
                .docOnlyMethod(Entity.class, "publish", ScriptSignature.of("Publishes a topic of the bus")
                        .argument("topic", EScriptType.SYMBOL).optional("value", EScriptType.VALUE))
                .docOnlyField(Entity.class, "props", "The properties of the object of the map, read-only (a link "
                        + "is the entity it links)")
                .docOnlyField(Entity.class, "saved", "The state of the entity kept with its map id, written at once "
                        + "(nil removes a value)");

        scripting.callback("init", ScriptSignature.of("Once every entity of the map is in the world (no signal "
                        + "sent)"))
                .callback("update", ScriptSignature.of("At each tick while the entity is active")
                        .argument("dt", EScriptType.NUMBER))
                .callback("draw", ScriptSignature.of("When the entity is drawn"))
                .callback("onSignal", ScriptSignature.of("A signal, or a topic of the bus, delivered after the "
                                + "update").argument("name", EScriptType.STRING).optional("value", EScriptType.VALUE)
                        .optional("sender", EScriptType.ENTITY))
                .callback("onRemoved", ScriptSignature.of("The entity leaves its world"));

        scripting.component(SpriteComponent.class, "sprite")
                .function("isVisible", ScriptSignature.of("Drawn or not").returns("visible", EScriptType.BOOLEAN),
                        (sprite, call) -> call.result(sprite.isVisible()))
                .function("setVisible", ScriptSignature.of("Draws the sprite or not")
                                .argument("visible", EScriptType.BOOLEAN),
                        (sprite, call) -> sprite.setVisible(call.bool(0)))
                .function("flipX", ScriptSignature.of("Mirrored left to right")
                        .returns("flipped", EScriptType.BOOLEAN), (sprite, call) -> call.result(sprite.isFlippedX()))
                .function("setFlipX", ScriptSignature.of("Mirrors the texture left to right, or back (a textured "
                                + "rectangle only)").argument("flipped", EScriptType.BOOLEAN),
                        (sprite, call) -> {
                            if (!sprite.canFlip())
                                throw new ScriptException("sprite:setFlipX: the renderer "
                                        + sprite.renderer().getClass().getSimpleName() + " cannot be mirrored");
                            sprite.setFlipX(call.bool(0));
                        })
                .function("setColor", ScriptSignature.of("The color, each component from 0 to 1, the texture kept")
                                .argument("red", EScriptType.NUMBER).argument("green", EScriptType.NUMBER)
                                .argument("blue", EScriptType.NUMBER).optional("alpha", EScriptType.NUMBER),
                        (sprite, call) -> sprite.setColor((float) call.number(0), (float) call.number(1),
                                (float) call.number(2), (float) call.number(3, 1)))
                .function("setOffset", ScriptSignature.of("Draws at the top left corner of the entity plus this "
                                + "offset, units").argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER),
                        (sprite, call) -> sprite.setOffset((float) call.number(0), (float) call.number(1)));

        scripting.component(ArcadeBodyComponent.class, "body")
                .function("velocity", ScriptSignature.of("The velocity, units per second")
                                .returns("vx", EScriptType.NUMBER).returns("vy", EScriptType.NUMBER),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            call.result((double) arcade.velocityX());
                            call.result((double) arcade.velocityY());
                        })
                .function("setVelocity", ScriptSignature.of("Sets the velocity, units per second")
                                .argument("vx", EScriptType.NUMBER).argument("vy", EScriptType.NUMBER),
                        (body, call) -> Body(body).setVelocity((float) call.number(0), (float) call.number(1)))
                .function("impulse", ScriptSignature.of("Adds to the velocity, units per second")
                                .argument("vx", EScriptType.NUMBER).argument("vy", EScriptType.NUMBER),
                        (body, call) -> Body(body).impulse((float) call.number(0), (float) call.number(1)))
                .function("isOnGround", ScriptSignature.of("Standing on something since the last step")
                        .returns("grounded", EScriptType.BOOLEAN), (body, call) -> call.result(Body(body).isOnGround()))
                .function("setSolid", ScriptSignature.of("Out of the physics world (nothing hits it, the entity no "
                                + "longer follows it) or back at the place of the entity")
                                .argument("solid", EScriptType.BOOLEAN),
                        (body, call) -> body.setSolid(call.bool(0)));
    }

    private static ArcadeBody Body(ArcadeBodyComponent component) {
        ArcadeBody body = component.body();
        if (body == null)
            throw new ScriptException("body: the entity has no body yet");
        return body;
    }

    private static EntityWorld InWorld(Entity entity) {
        EntityWorld world = entity.world();
        if (world == null)
            throw new ScriptException("the entity is in no world");
        return world;
    }

    private static String Name(IHostCall call, int index) {
        return call.service().symbolName(call.symbol(index));
    }
}
