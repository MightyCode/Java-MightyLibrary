package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.IDeclaredState;
import io.github.mightycode.mightylib.entities.MapRoutes;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.entities.combat.internal.CombatAccess;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.EArcadeSide;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;

/**
 * What the engine declares for the scripts of the entities (its plugin), as a game would: the methods of every
 * entity, those its glue makes itself (declared for the documentation), the fields props and saved, the callbacks it
 * calls, its components seen as sub-objects (sprite, animation, body).
 */
public final class EngineEntityScripting {
    private EngineEntityScripting() {}

    public static void Register(ScriptingSection scripting) {
        scripting.entityMethod(Entity.class, "x", ScriptSignature.of("The left side, units")
                        .returns("x", EScriptType.NUMBER), (entity, call) -> call.result(entity.x()))
                .entityMethod(Entity.class, "y", ScriptSignature.of("The top side, units")
                        .returns("y", EScriptType.NUMBER), (entity, call) -> call.result(entity.y()))
                .entityMethod(Entity.class, "width", ScriptSignature.of("The width, units")
                                .returns("width", EScriptType.NUMBER),
                        (entity, call) -> call.result(entity.width()))
                .entityMethod(Entity.class, "height", ScriptSignature.of("The height, units")
                                .returns("height", EScriptType.NUMBER),
                        (entity, call) -> call.result(entity.height()))
                .entityMethod(Entity.class, "setPosition", ScriptSignature.of("Places the top left corner, units")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER),
                        (entity, call) -> entity.setPosition((float) call.number(0), (float) call.number(1)))
                .entityMethod(Entity.class, "moveBy", ScriptSignature.of("Moves the entity, units")
                                .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER),
                        (entity, call) -> entity.moveBy((float) call.number(0), (float) call.number(1)))
                .entityMethod(Entity.class, "isAlwaysActive", ScriptSignature.of("The entity is updated even out of the "
                                + "active area of its world").returns("always", EScriptType.BOOLEAN),
                        (entity, call) -> call.result(entity.isAlwaysActive()))
                .entityMethod(Entity.class, "setAlwaysActive", ScriptSignature.of("Updates the entity even out of the "
                                + "active area of its world, from the next update. An entity out of this area is no "
                                + "longer updated, but its body keeps its velocity")
                                .argument("always", EScriptType.BOOLEAN),
                        (entity, call) -> entity.setAlwaysActive(call.bool(0)))
                .entityMethod(Entity.class, "timeScale", ScriptSignature.of("The speed of the time given to this "
                                + "entity, 1: that of its world, or of the entity that carries it").returns("scale", EScriptType.NUMBER),
                        (entity, call) -> call.result(entity.timeScale()))
                .entityMethod(Entity.class, "setTimeScale", ScriptSignature.of("Slows down or speeds up this entity "
                                + "and those it carries, from the next update: the dt of its update, its waits (after), "
                                + "its animation, its body, its particles, its sounds. At 0 it stands still and is no longer updated: another entity or a signal "
                                + "wakes it up").argument("scale", EScriptType.NUMBER),
                        (entity, call) -> {
                            try {
                                entity.setTimeScale((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("self:setTimeScale: " + e.getMessage());
                            }
                        })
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
                        (entity, call) -> entity.detach())
                .entityMethod(Entity.class, "spawn", ScriptSignature.of("Creates an entity of a script at this "
                                + "offset from the top left corner of this one (units), in its world, its group, its "
                                + "layer and its depth (layer, depth, width and height of props instead): its table "
                                + "at once, its fields written before its init, its methods refused until it enters "
                                + "at the end of the update (of the next one when made in an init or an onRemoved); "
                                + "nil while its room is removed or its world cleared")
                                .argument("script", EScriptType.SYMBOL)
                                .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER)
                                .optional("props", EScriptType.TABLE).returnsOptional("entity", EScriptType.ENTITY),
                        (entity, call) -> EntitiesAccess.scriptSpawns().spawn(call, entity,
                                Name(call, 0), entity.x() + (float) call.number(1), entity.y() + (float) call.number(2),
                                call.table(3)))
                .entityMethod(Entity.class, "after", ScriptSignature.of("Calls a method of the script of the entity "
                                + "(self only) once this time has passed in its world (at least one update), before "
                                + "its update; one wait per method, a new one replaces the old; lost when the entity "
                                + "leaves its world, unless saved is true: it goes on then with the time it had left "
                                + "when the entity comes back, in a game loaded too (it waits again before init: "
                                + "waitLeft)").argument("seconds", EScriptType.NUMBER)
                                .argument("method", EScriptType.SYMBOL).optional("saved", EScriptType.BOOLEAN),
                        (entity, call) -> {
                            try {
                                Script(entity, "after").after(call.number(0), Name(call, 1), call.bool(2, false));
                            } catch (IllegalArgumentException | IllegalStateException e) {
                                throw new ScriptException("self:after: " + e.getMessage());
                            }
                        })
                .entityMethod(Entity.class, "every", ScriptSignature.of("Calls a method of the script of the entity "
                                + "(self only) each time this period has passed in its world, until cancel; replaces "
                                + "the wait (after) of the same method, lost or saved as it").argument("seconds",
                                EScriptType.NUMBER).argument("method", EScriptType.SYMBOL)
                                .optional("saved", EScriptType.BOOLEAN),
                        (entity, call) -> {
                            try {
                                Script(entity, "every").every(call.number(0), Name(call, 1), call.bool(2, false));
                            } catch (IllegalArgumentException | IllegalStateException e) {
                                throw new ScriptException("self:every: " + e.getMessage());
                            }
                        })
                .entityMethod(Entity.class, "waitLeft", ScriptSignature.of("The seconds left before the wait of a "
                                + "method (after, every) ends, nil when it does not wait")
                                .argument("method", EScriptType.SYMBOL)
                                .returnsOptional("seconds", EScriptType.NUMBER),
                        (entity, call) -> {
                            double left = Script(entity, "waitLeft").waitLeft(Name(call, 0));
                            if (left < 0)
                                call.resultNone();
                            else
                                call.result(left);
                        })
                .entityMethod(Entity.class, "cancel", ScriptSignature.of("Stops the wait of a method (after)")
                                .argument("method", EScriptType.SYMBOL).returns("waiting", EScriptType.BOOLEAN),
                        (entity, call) -> call.result(Script(entity, "cancel").cancel(Name(call, 0))))
                .entityMethod(Entity.class, "effect", ScriptSignature.of("Plays a clip of a set of animations once, "
                                + "the origin of its frames at this offset from the top left corner of this entity "
                                + "(units), in its world, its group, its layer and its depth: an entity without "
                                + "script, removed at the end of the clip; nothing while its room is removed or its "
                                + "world cleared; options: scale (or scaleX, scaleY), flipX, flipY, layer, depth, "
                                + "speed (of the clip), velocityX, velocityY (units per second) or attachTo (an "
                                + "entity followed from this point)").argument("set", EScriptType.SYMBOL)
                                .argument("clip", EScriptType.SYMBOL).argument("dx", EScriptType.NUMBER)
                                .argument("dy", EScriptType.NUMBER).optional("options", EScriptType.TABLE),
                        (entity, call) -> EntitiesAccess.scriptSpawns().effect(call, entity, Name(call, 0),
                                Name(call, 1), entity.x() + (float) call.number(2),
                                entity.y() + (float) call.number(3), call.table(4)))
                .entityMethod(Entity.class, "burst", ScriptSignature.of("Plays a particle effect once at this offset "
                                + "from the top left corner of this entity (units), in its world, at its layer and "
                                + "its depth; its particles stay when the entity leaves; nothing while its room is "
                                + "removed or its world cleared; options: layer, depth, rotation (degrees), scale "
                                + "(or scaleX, scaleY), tint (\"#rrggbb\"), clip (played instead of the one of the "
                                + "effect), region (index from 0), velocityX, velocityY (units per second, "
                                + "added to the particles)").argument("effect", EScriptType.SYMBOL)
                                .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER)
                                .optional("options", EScriptType.TABLE),
                        (entity, call) -> EntitiesAccess.scriptSpawns().burst(entity, Name(call, 0),
                                entity.x() + (float) call.number(1), entity.y() + (float) call.number(2),
                                call.table(3)));

        // Made by the glue of the entities (entity.lua): any value, or no call of Java
        scripting.docOnlyMethod(Entity.class, "isAlive", ScriptSignature.of("False once the entity left its world "
                        + "(every other method then fails)").returns("alive", EScriptType.BOOLEAN))
                .docOnlyMethod(Entity.class, "send", ScriptSignature.of("Sends a signal to the entity of a link of "
                                + "the map, or to each entity of a list of links (after this update); false when "
                                + "none is linked").argument("property", EScriptType.SYMBOL)
                        .argument("signal", EScriptType.SYMBOL).optional("value", EScriptType.VALUE)
                        .returns("sent", EScriptType.BOOLEAN))
                .docOnlyMethod(Entity.class, "emit", ScriptSignature.of("Sends a signal to the entity of every "
                                + "link of the map").argument("signal", EScriptType.SYMBOL)
                        .optional("value", EScriptType.VALUE).returns("count", EScriptType.INTEGER))
                .docOnlyMethod(Entity.class, "publish", ScriptSignature.of("Publishes a topic of the bus")
                        .argument("topic", EScriptType.SYMBOL).optional("value", EScriptType.VALUE))
                .docOnlyField(Entity.class, "props", "The properties of the object of the map, read-only (a link "
                        + "is the entity it links, a list of objects the table of the entities it links, read again "
                        + "at each access; another list a table from 1)")
                .docOnlyField(Entity.class, "saved", "The state of the entity kept with its map id, written at once "
                        + "(nil removes a value)")
                .docOnlyField(Entity.class, "object", "The object of the map of the entity, read-only, nil for an "
                        + "entity made by the code (also the second argument of the function components): id, name, "
                        + "class, shape (rectangle, ellipse, point, polygon, polyline, tile), tile (the tile of a "
                        + "tile object in its tile set, nil for another), x, y, width, height (units of the "
                        + "world, the box before its rotation), "
                        + "rotation (degrees), points (in the world) and localPoints (from its corner), lists of "
                        + "{x, y} from 1")
                .docOnlyMethod(Entity.class, "objectOf", ScriptSignature.of("The object a property of the object of "
                                + "the entity points at, entity or plain data of the map: the table of self.object "
                                + "with its props, read-only; nil when none (made at each call)")
                        .argument("property", EScriptType.SYMBOL).returnsOptional("object", EScriptType.VALUE))
                .docOnlyMethod(Entity.class, "objectsOf", ScriptSignature.of("The objects a list of objects of the "
                                + "object of the entity points at, in its order (see objectOf); an empty list when "
                                + "none").argument("property", EScriptType.SYMBOL)
                        .returns("objects", EScriptType.VALUE));

        scripting.callback("init", ScriptSignature.of("Once every entity of the map is in the world (no signal "
                        + "sent)"))
                .callback("update", ScriptSignature.of("At each tick while the entity is active")
                        .argument("dt", EScriptType.NUMBER))
                .callback("draw", ScriptSignature.of("When the entity is drawn"))
                .callback("onSignal", ScriptSignature.of("A signal, or a topic of the bus, delivered after the "
                                + "update").argument("name", EScriptType.STRING).optional("value", EScriptType.VALUE)
                        .optional("sender", EScriptType.ENTITY))
                .callback("onAnimationEvent", ScriptSignature.of("An event of a frame entered by the animation of "
                                + "the entity, during its update").argument("name", EScriptType.STRING)
                        .argument("frame", EScriptType.INTEGER))
                .callback("onAnimationEnd", ScriptSignature.of("A clip that does not loop is over")
                        .argument("clip", EScriptType.STRING))
                .callback("onHit", ScriptSignature.of("A hitbox hit a hurtbox of the entity (after the update of the "
                                + "entities, before the signals): its knockback is set, its invincibility started")
                        .argument("attacker", EScriptType.ENTITY).argument("damage", EScriptType.NUMBER)
                        .argument("attack", EScriptType.STRING).argument("dx", EScriptType.NUMBER)
                        .argument("dy", EScriptType.NUMBER))
                .callback("onHitLanded", ScriptSignature.of("The hitbox of the entity hit another entity, right after "
                                + "its onHit").argument("target", EScriptType.ENTITY)
                        .argument("damage", EScriptType.NUMBER).argument("attack", EScriptType.STRING)
                        .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER))
                .callback(RouteDeclaration.CALLBACK, ScriptSignature.of("The entity reached a point of its route "
                        + "(self.route), during its update").argument("point", EScriptType.INTEGER))
                .callback(BodyCallbacks.HIT, ScriptSignature.of("The body of the entity (an actor) ran into a "
                                + "tile or another body that it did not touch, during the update of the entity after "
                                + "the step (onHit is a blow of a hitbox)")
                        .argument("side", EScriptType.STRING).argument("speed", EScriptType.NUMBER)
                        .optional("other", EScriptType.ENTITY))
                .callback(BodyCallbacks.LAND, ScriptSignature.of("The body of the entity touches the ground and did "
                        + "not before, also at its first step"))
                .callback(BodyCallbacks.LEAVE_GROUND, ScriptSignature.of("The body of the entity no longer touches "
                        + "the ground: a jump, a fall, the ground gone"))
                .callback(BodyCallbacks.CRUSH, ScriptSignature.of("A kinematic solid crushed the body of the entity "
                                + "against what it cannot cross, and goes on through it")
                        .optional("solid", EScriptType.ENTITY))
                .callback(BodyCallbacks.EMBED, ScriptSignature.of("The body of the entity is caught in the solid "
                        + "tiles and was not before (self.body:isEmbedded)"))
                .callback("onRemoved", ScriptSignature.of("The entity leaves its world"))
                .callback("onReload", ScriptSignature.of("The script was reloaded: the entity keeps its fields and "
                        + "runs the new version from now on, before its next update (init is not run again)"));

        scripting.component(AnimationComponent.class, "animation")
                .function("play", ScriptSignature.of("Plays a clip: from its start unless it is the current one "
                                + "(restart: from its start anyway)").argument("clip", EScriptType.SYMBOL)
                                .optional("restart", EScriptType.BOOLEAN),
                        (animation, call) -> animation.animator().play(Clip(animation, call, "play"),
                                call.bool(1, false)))
                .function("show", ScriptSignature.of("Shows a clip posed at a frame, from 0 (its last one by "
                                + "default), without its events nor its end: a state restored without its animation")
                                .argument("clip", EScriptType.SYMBOL).optional("frame", EScriptType.INTEGER),
                        (animation, call) -> {
                            try {
                                animation.show(Clip(animation, call, "show"), call.intValue(1, -1));
                            } catch (IndexOutOfBoundsException e) {
                                throw new ScriptException("animation:show: " + e.getMessage());
                            }
                        })
                .function("has", ScriptSignature.of("Whether the animation has a clip of this name that can be "
                                + "played now: false while its set of animations is not loaded yet")
                                .argument("clip", EScriptType.SYMBOL).returns("has", EScriptType.BOOLEAN),
                        (animation, call) -> call.result(animation.animator().frameCount(Name(call, 0)) > 0))
                .function("frames", ScriptSignature.of("The number of frames of a clip, 0 when the animation has no "
                                + "clip of this name or its set of animations is not loaded yet")
                                .argument("clip", EScriptType.SYMBOL).returns("frames", EScriptType.INTEGER),
                        (animation, call) -> call.result(animation.animator().frameCount(Name(call, 0))))
                .function("clip", ScriptSignature.of("The name of the clip played")
                                .returnsOptional("clip", EScriptType.STRING),
                        (animation, call) -> call.result(animation.animator().getCurrentName()))
                .function("isFinished", ScriptSignature.of("The clip played does not loop and is over")
                                .returns("finished", EScriptType.BOOLEAN),
                        (animation, call) -> call.result(animation.animator().isCurrentAnimationFinished()))
                .function("setSpeed", ScriptSignature.of("Multiplies the time of the clip played, negative: backwards")
                                .argument("speed", EScriptType.NUMBER),
                        (animation, call) -> {
                            try {
                                animation.animator().setCurrentAnimationSpeed((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("animation:setSpeed: " + e.getMessage());
                            }
                        })
                .function("setFlipX", ScriptSignature.of("Mirrors the frames left to right, or back")
                                .argument("flipped", EScriptType.BOOLEAN),
                        (animation, call) -> animation.setFlipX(call.bool(0)))
                .function("setFlipY", ScriptSignature.of("Mirrors the frames top to bottom, or back")
                                .argument("flipped", EScriptType.BOOLEAN),
                        (animation, call) -> animation.setFlipY(call.bool(0)))
                .function("isVisible", ScriptSignature.of("Drawn or not").returns("visible", EScriptType.BOOLEAN),
                        (animation, call) -> call.result(animation.isVisible()))
                .function("setVisible", ScriptSignature.of("Draws the animation or not: the clip keeps playing")
                                .argument("visible", EScriptType.BOOLEAN),
                        (animation, call) -> animation.setVisible(call.bool(0)))
                .function("point", ScriptSignature.of("The point of this name of the current frame, units of the "
                                + "world; nil when the frame has not that point").argument("name", EScriptType.SYMBOL)
                                .returnsOptional("x", EScriptType.NUMBER).returnsOptional("y", EScriptType.NUMBER),
                        EngineEntityScripting::Point)
                .function("box", ScriptSignature.of("The box of this name of the current frame, units of the world: "
                                + "its top left corner and its size; nil when the frame has not that box")
                                .argument("name", EScriptType.SYMBOL).returnsOptional("x", EScriptType.NUMBER)
                                .returnsOptional("y", EScriptType.NUMBER).returnsOptional("width", EScriptType.NUMBER)
                                .returnsOptional("height", EScriptType.NUMBER),
                        EngineEntityScripting::Box);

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
                            call.result(arcade.velocityX());
                            call.result(arcade.velocityY());
                        })
                .function("setVelocity", ScriptSignature.of("Sets the velocity, units per second")
                                .argument("vx", EScriptType.NUMBER).argument("vy", EScriptType.NUMBER),
                        (body, call) -> Body(body).setVelocity((float) call.number(0), (float) call.number(1)))
                .function("impulse", ScriptSignature.of("Adds to the velocity, units per second")
                                .argument("vx", EScriptType.NUMBER).argument("vy", EScriptType.NUMBER),
                        (body, call) -> Body(body).impulse((float) call.number(0), (float) call.number(1)))
                .function("carrierVelocity", ScriptSignature.of("The velocity of what carried the actor during the last "
                                + "step (a moving platform), units per second; 0, 0 when nothing did")
                                .returns("vx", EScriptType.NUMBER).returns("vy", EScriptType.NUMBER),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            call.result(arcade.carrierVelocityX());
                            call.result(arcade.carrierVelocityY());
                        })
                .function("isOnGround", ScriptSignature.of("Standing on something since the last step")
                        .returns("grounded", EScriptType.BOOLEAN), (body, call) -> call.result(Body(body).isOnGround()))
                .function("isOnCeiling", ScriptSignature.of("Its top touches something since the last step")
                        .returns("touching", EScriptType.BOOLEAN), (body, call) -> call.result(Body(body).isOnCeiling()))
                .function("isOnWall", ScriptSignature.of("Its side, left or right (either one without it), touches "
                                + "something that blocks it since the last step (not a step it walks up)").optional("side", EScriptType.SYMBOL)
                        .returns("touching", EScriptType.BOOLEAN),
                        (body, call) -> call.result(call.has(0) ? Body(body).isOnWall(Side(call, "isOnWall"))
                                : Body(body).isOnWall()))
                .function("hasGroundAhead", ScriptSignature.of("Whether the ground an actor stands on goes on past its "
                                + "side, left or right: false at an edge, where a walker turns back (one-way cells and "
                                + "solid bodies are ground, a step up or down within its stepHeight too)")
                                .argument("side", EScriptType.SYMBOL).returns("ground", EScriptType.BOOLEAN),
                        (body, call) -> call.result(Body(body).hasGroundAhead(Side(call, "hasGroundAhead"))))
                .function("isEmbedded", ScriptSignature.of("Caught in the grid since the last step: overlapping a solid "
                                + "cell or a solid box of a cell (the grid changed under it, or it was placed there)")
                        .returns("embedded", EScriptType.BOOLEAN), (body, call) -> call.result(Body(body).isEmbedded()))
                .function("isInWorld", ScriptSignature.of("In the physics world: false once setSolid(false) took it "
                                + "out (an open door, an object carried)").returns("inWorld", EScriptType.BOOLEAN),
                        (body, call) -> call.result(Body(body).isInWorld()))
                .function("fits", ScriptSignature.of("Whether the body overlaps no solid cell of the grid nor a solid "
                                + "box of a cell (one-way cells and the bodies ignored): where it is, or out of the "
                                + "physics world where setSolid(true) would put it, at the entity (an object carried "
                                + "about to be put down); every box of the body")
                                .returns("fits", EScriptType.BOOLEAN),
                        (body, call) -> {
                            boolean fits = Fits(body, Body(body));
                            for (int i = 0; fits && i < body.parts().size(); ++i)
                                fits = Fits(body, body.parts().get(i));
                            call.result(fits);
                        })
                .function("box", ScriptSignature.of("The box around the body (around all its boxes with tile), units "
                                + "of the world: its top left corner and its size; out of the physics world, where "
                                + "setSolid(true) would put it (what stands in the way of a door that closes: "
                                + "physics.bodiesIn(self.body:box()))")
                                .returns("x", EScriptType.NUMBER).returns("y", EScriptType.NUMBER)
                                .returns("width", EScriptType.NUMBER).returns("height", EScriptType.NUMBER),
                        EngineEntityScripting::BodyBox)
                .function("setSolid", ScriptSignature.of("Out of the physics world (nothing hits it, the entity "
                                + "stays at its last place and no longer follows it) or back at the place of the "
                                + "entity")
                                .argument("solid", EScriptType.BOOLEAN),
                        (body, call) -> body.setSolid(call.bool(0)))
                .function("move", ScriptSignature.of("Moves now an actor, units, stopped by what it collides with "
                                + "(a kinematic solid moves at the next step, never blocked): the place of the entity "
                                + "after it (before the next step for a kinematic solid), and whether something stopped it")
                                .argument("dx", EScriptType.NUMBER).argument("dy", EScriptType.NUMBER)
                                .returns("x", EScriptType.NUMBER).returns("y", EScriptType.NUMBER)
                                .returns("blocked", EScriptType.BOOLEAN),
                        EngineEntityScripting::Move)
                .function("setCategory", ScriptSignature.of("Puts the body in a category of collision, or takes it "
                                + "out").argument("name", EScriptType.SYMBOL).argument("active", EScriptType.BOOLEAN),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            int bit = Bit(arcade, call, "setCategory");
                            SetCategory(arcade, bit, call.bool(1));
                            for (ArcadeBody part : body.parts())
                                SetCategory(part, bit, call.bool(1));
                        })
                .function("setMask", ScriptSignature.of("Whether the body collides with a category (blocked, carried "
                                + "and pushed by it)").argument("name", EScriptType.SYMBOL)
                                .argument("active", EScriptType.BOOLEAN),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            int bit = Bit(arcade, call, "setMask");
                            SetMask(arcade, bit, call.bool(1));
                            for (ArcadeBody part : body.parts())
                                SetMask(part, bit, call.bool(1));
                        })
                .function("inCategory", ScriptSignature.of("Whether the body is in a category of collision")
                                .argument("name", EScriptType.SYMBOL).returns("in", EScriptType.BOOLEAN),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            call.result((arcade.categories() & Bit(arcade, call, "inCategory")) != 0);
                        })
                .function("collidesWith", ScriptSignature.of("Whether the body collides with a category")
                                .argument("name", EScriptType.SYMBOL).returns("collides", EScriptType.BOOLEAN),
                        (body, call) -> {
                            ArcadeBody arcade = Body(body);
                            call.result((arcade.mask() & Bit(arcade, call, "collidesWith")) != 0);
                        });

        scripting.declarable("body", ScriptFields.of("A body of the arcade physics in the physics world of the scene: "
                                + "the entity follows it")
                        .field("role", EScriptFieldType.STRING, "actor (moved by the physics, the default) or "
                                + "kinematic (moved by the code, blocks the actors)")
                        .field("box", EScriptFieldType.NUMBERS, "{x, y, width, height}: the offset from the top left "
                                + "corner of the entity and the size, units; the box of the entity by default")
                        .field("tile", EScriptFieldType.INTEGER, "The collision boxes drawn in the editor on this "
                                + "tile of the tile set of the object (a tile object), instead of box: one box for "
                                + "an actor, any number for a kinematic body, which moves them together; the whole "
                                + "entity for a tile without box")
                        .field("gravity", EScriptFieldType.NUMBER, "The scale of the gravity of an actor, 1 by default")
                        .field("maxFallSpeed", EScriptFieldType.NUMBER, "Fastest speed of an actor downward, units "
                                + "per second; no limit by default")
                        .field("categories", EScriptFieldType.STRINGS, "The categories of collision of the body: "
                                + "{\"actor\"} for an actor, {\"solid\"} for a kinematic solid by default")
                        .field("collidesWith", EScriptFieldType.STRINGS, "The categories that block, carry and push "
                                + "the body: {\"solid\"} by default")
                        .field("pushable", EScriptFieldType.BOOLEAN, "The actors push it (a crate); adds solid to its "
                                + "categories unless categories is written")
                        .field("oneWay", EScriptFieldType.BOOLEAN, "Blocks from above only; adds solid to its "
                                + "categories unless categories is written")
                        .field("dropThrough", EScriptFieldType.BOOLEAN, "Always goes through the one-way cells of "
                                + "the map")
                        .field("stepHeight", EScriptFieldType.NUMBER, "Height of the steps an actor walks up and "
                                + "down without leaving the ground, units; 0 by default")
                        .field("cornerCorrection", EScriptFieldType.NUMBER, "How far an actor slides along x around "
                                + "a corner that stops its jump, units; 0 by default")
                        .field("keepsCarrierVelocity", EScriptFieldType.BOOLEAN, "An actor that jumps or falls off "
                                + "what carries it (a moving platform) goes on at its speed; false by default"),
                new KeepingReader<>(EngineEntityScripting::ReadBody, ArcadeBodyComponent.class,
                        EngineEntityScripting::KeepBody));

        // Before the animation: the tiles of an entity are drawn under its animation
        TilesDeclaration.Register(scripting);

        // A game or a test replaces it (replaceDeclarable) to make its own component of the same fields
        scripting.declarable("animation", AnimationDeclaration.FIELDS, new KeepingReader<>(AnimationDeclaration::Make,
                AnimationComponent.class, AnimationDeclaration::Keep));

        OccluderDeclaration.Register(scripting);
        AmbientLightDeclaration.Register(scripting);

        scripting.component(Cutout2DComponent.class, "cutout")
                .function("setEnabled", ScriptSignature.of("Whether it cuts the layers").argument("enabled",
                                EScriptType.BOOLEAN),
                        (cutout, call) -> cutout.setEnabled(call.bool(0)))
                .function("isEnabled", ScriptSignature.of("It cuts the layers").returns("enabled",
                                EScriptType.BOOLEAN),
                        (cutout, call) -> call.result(cutout.isEnabled()))
                .function("setRadius", ScriptSignature.of("A circle of this radius, units (more than 0)")
                                .argument("radius", EScriptType.NUMBER),
                        (cutout, call) -> {
                            try {
                                cutout.setRadius((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("cutout:setRadius: " + e.getMessage());
                            }
                        })
                .function("radius", ScriptSignature.of("The radius of its circle, units; 0 for a rectangle")
                                .returns("radius", EScriptType.NUMBER),
                        (cutout, call) -> call.result(cutout.radius()))
                .function("contains", ScriptSignature.of("Whether the point (units) is in the zone (false while "
                                + "it is disabled)").argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER).returns("inside", EScriptType.BOOLEAN),
                        (cutout, call) -> {
                            try {
                                call.result(cutout.contains((float) call.number(0), (float) call.number(1)));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("cutout:contains: " + e.getMessage());
                            }
                        })
                .function("overlaps", ScriptSignature.of("Whether a box (units) overlaps the zone, rounded to the "
                                + "pixels like body:fits").argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER).argument("width", EScriptType.NUMBER)
                                .argument("height", EScriptType.NUMBER).returns("overlaps", EScriptType.BOOLEAN),
                        (cutout, call) -> {
                            try {
                                call.result(cutout.overlaps((float) call.number(0), (float) call.number(1),
                                        (float) call.number(2), (float) call.number(3)));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("cutout:overlaps: " + e.getMessage());
                            }
                        });
        scripting.declarable("cutout", CutoutDeclaration.FIELDS, new KeepingReader<>(CutoutDeclaration::Make,
                Cutout2DComponent.class, CutoutDeclaration::Keep));

        ZoneDeclaration.Register(scripting);
        RegisterRoute(scripting);
        LightDeclaration.Register(scripting);
        FlashDeclaration.Register(scripting);
        ShakeDeclaration.Register(scripting);
        ParticlesDeclaration.Register(scripting);
        SoundDeclaration.Register(scripting);

        RegisterCombat(scripting);
    }

    // The hitbox and the hurtbox: sub-objects and declarations
    private static void RegisterCombat(ScriptingSection scripting) {
        scripting.component(Hitbox.class, "hitbox")
                .function("activate", ScriptSignature.of("Activates the box: when it was inactive, the entities it hit "
                        + "may be hit again"), (hitbox, call) -> hitbox.activate())
                .function("deactivate", ScriptSignature.of("Deactivates the box: it hits nothing"),
                        (hitbox, call) -> hitbox.deactivate())
                .function("isActive", ScriptSignature.of("The box hits").returns("active", EScriptType.BOOLEAN),
                        (hitbox, call) -> call.result(hitbox.isActive()))
                .function("setBox", ScriptSignature.of("Fixes the box relative to the top left corner of the "
                                + "entity, units (y down): it replaces a box of the entity or of the frames")
                                .argument("x", EScriptType.NUMBER).argument("y", EScriptType.NUMBER)
                                .argument("width", EScriptType.NUMBER).argument("height", EScriptType.NUMBER),
                        (hitbox, call) -> {
                            try {
                                hitbox.setBox((float) call.number(0), (float) call.number(1),
                                        (float) call.number(2), (float) call.number(3));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("hitbox:setBox: " + e.getMessage());
                            }
                        })
                .function("setDirection", ScriptSignature.of("The direction of the hits (y down), 0, 0 for none: away "
                                + "from the attacker").argument("x", EScriptType.NUMBER)
                                .argument("y", EScriptType.NUMBER),
                        (hitbox, call) -> {
                            try {
                                hitbox.setDirection((float) call.number(0), (float) call.number(1));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("hitbox:setDirection: " + e.getMessage());
                            }
                        })
                .function("setDamage", ScriptSignature.of("The damage of the hits").argument("damage",
                                EScriptType.NUMBER),
                        (hitbox, call) -> {
                            try {
                                hitbox.setDamage((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("hitbox:setDamage: " + e.getMessage());
                            }
                        })
                .function("setKnockback", ScriptSignature.of("The knockback of the hits, times the scale of the "
                                + "hurtbox hit, set once on the body of the target: speed along the direction of the "
                                + "hit and lift upward (units per second), time under it (seconds, at least 0)")
                                .argument("speed", EScriptType.NUMBER).argument("lift", EScriptType.NUMBER)
                                .argument("time", EScriptType.NUMBER),
                        (hitbox, call) -> {
                            try {
                                hitbox.setKnockback((float) call.number(0), (float) call.number(1),
                                        (float) call.number(2));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("hitbox:setKnockback: " + e.getMessage());
                            }
                        })
                .function("setAttack", ScriptSignature.of("The name of the attack of the hits")
                                .argument("attack", EScriptType.SYMBOL),
                        (hitbox, call) -> hitbox.setAttack(Name(call, 0)));

        scripting.component(Hurtbox.class, "hurtbox")
                .function("setInvincible", ScriptSignature.of("Invincible for this time from now, seconds (0 ends "
                        + "it)").argument("seconds", EScriptType.NUMBER),
                        (hurtbox, call) -> {
                            try {
                                hurtbox.setInvincible((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("hurtbox:setInvincible: " + e.getMessage());
                            }
                        })
                .function("isInvincible", ScriptSignature.of("No hit reaches it for now")
                                .returns("invincible", EScriptType.BOOLEAN),
                        (hurtbox, call) -> call.result(hurtbox.isInvincible()))
                .function("knockbackRemaining", ScriptSignature.of("The time left of the knockback received last, "
                                + "seconds: a script that sets the velocity waits for 0")
                                .returns("seconds", EScriptType.NUMBER),
                        (hurtbox, call) -> call.result(hurtbox.knockbackRemaining()))
                .function("setEnabled", ScriptSignature.of("Whether the box can be hit")
                                .argument("enabled", EScriptType.BOOLEAN),
                        (hurtbox, call) -> hurtbox.setEnabled(call.bool(0)));

        scripting.declarable("hitbox", ScriptFields.of("The box of an attack of the entity: it hits the hurtboxes "
                                + "it overlaps, each entity once per activation")
                        .field("box", EScriptFieldType.NUMBERS, "{x, y, width, height}: the offset from the top left "
                                + "corner of the entity and the size, units; the box of the entity by default")
                        .field("frame", EScriptFieldType.STRING, "The name of a box of the frames of the animation of "
                                + "the entity (hit), in place of box: present while the frame has it")
                        .field("mask", EScriptFieldType.STRINGS, "The categories of collision it hits: every one by "
                                + "default")
                        .field("damage", EScriptFieldType.NUMBER, "The damage of its hits, 1 by default")
                        .field("attack", EScriptFieldType.STRING, "The name of its attack, given to onHit")
                        .field("direction", EScriptFieldType.NUMBERS, "{x, y}: the direction of its hits (y down); "
                                + "away from the attacker by default")
                        .field("knockback", EScriptFieldType.NUMBER, "The speed of the knockback along the direction, "
                                + "units per second, 0 by default")
                        .field("lift", EScriptFieldType.NUMBER, "The speed of the knockback upward, units per second")
                        .field("knockbackTime", EScriptFieldType.NUMBER, "How long the target is under the knockback, "
                                + "seconds")
                        .field("repeats", EScriptFieldType.BOOLEAN, "Hits an entity again as soon as it can (damage "
                                + "on contact: its invincibility spaces the hits)")
                        .field("active", EScriptFieldType.BOOLEAN, "Hits from the start, true by default"),
                new KeepingReader<>(EngineEntityScripting::ReadHitbox, Hitbox.class,
                        EngineEntityScripting::KeepHitbox));

        scripting.declarable("hurtbox", ScriptFields.of("The box where the entity can be hit by a hitbox")
                        .field("box", EScriptFieldType.NUMBERS, "{x, y, width, height}: the offset from the top left "
                                + "corner of the entity and the size, units; the box of the entity by default")
                        .field("frame", EScriptFieldType.STRING, "The name of a box of the frames of the animation of "
                                + "the entity (hurt), in place of box")
                        .field("categories", EScriptFieldType.STRINGS, "Its categories of collision: {\"actor\"} by "
                                + "default")
                        .field("knockbackScale", EScriptFieldType.NUMBER, "The factor of the knockbacks it receives, 1 "
                                + "by default, 0: never moved")
                        .field("invincibleTime", EScriptFieldType.NUMBER, "The invincibility after each hit, seconds, "
                                + "0 by default")
                        .field("enabled", EScriptFieldType.BOOLEAN, "Can be hit, true by default"),
                new KeepingReader<>(EngineEntityScripting::ReadHurtbox, Hurtbox.class,
                        EngineEntityScripting::KeepHurtbox));
    }

    private static EntityComponent ReadHitbox(Entity entity, DeclaredFields fields) {
        Hitbox hitbox = new Hitbox();
        try {
            double[] box = Box(fields);
            if (box != null)
                hitbox.setBox((float) box[0], (float) box[1], (float) box[2], (float) box[3]);
            else if (fields.has("frame"))
                hitbox.setFrameBox(fields.string("frame", null));
            if (fields.has("mask"))
                hitbox.setMask(Mask(InWorld(entity).combat().categories(), fields.strings("mask"), "mask"));
            hitbox.setDamage((float) fields.number("damage", 1));
            hitbox.setAttack(fields.string("attack", ""));
            double[] direction = fields.numbers("direction");
            if (direction != null) {
                if (direction.length != 2)
                    throw new ScriptException("direction: 2 numbers {x, y}, got " + direction.length);
                hitbox.setDirection((float) direction[0], (float) direction[1]);
            }
            hitbox.setKnockback((float) fields.number("knockback", 0), (float) fields.number("lift", 0),
                    (float) fields.number("knockbackTime", 0));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
        hitbox.setRepeat(fields.bool("repeats", false));
        if (!fields.bool("active", true))
            hitbox.deactivate();
        return hitbox;
    }

    private static EntityComponent ReadHurtbox(Entity entity, DeclaredFields fields) {
        Hurtbox hurtbox = new Hurtbox();
        try {
            double[] box = Box(fields);
            if (box != null)
                hurtbox.setBox((float) box[0], (float) box[1], (float) box[2], (float) box[3]);
            else if (fields.has("frame"))
                hurtbox.setFrameBox(fields.string("frame", null));
            if (fields.has("categories"))
                hurtbox.setCategories(Mask(InWorld(entity).combat().categories(), fields.strings("categories"),
                        "categories"));
            hurtbox.setKnockbackScale((float) fields.number("knockbackScale", 1))
                    .setInvincibleTime((float) fields.number("invincibleTime", 0));
        } catch (IllegalArgumentException e) {
            throw new ScriptException(e.getMessage());
        }
        hurtbox.setEnabled(fields.bool("enabled", true));
        return hurtbox;
    }

    // An attack going on goes on, as aimed by the script; the entities it hit are forgotten
    private static IDeclaredState KeepHitbox(Hitbox previous, DeclaredFields before) {
        return (component, fields) -> {
            Hitbox next = (Hitbox) component;
            if (fields.isSame(before, "box", "frame"))
                CombatAccess.combat().copyBox(next, previous);
            if (fields.isSame(before, "damage"))
                next.setDamage(previous.damage());
            if (fields.isSame(before, "attack"))
                next.setAttack(previous.attack());
            if (fields.isSame(before, "direction"))
                next.setDirection(previous.directionX(), previous.directionY());
            if (fields.isSame(before, "knockback", "lift", "knockbackTime"))
                next.setKnockback(previous.knockback(), previous.lift(), previous.knockbackTime());
            if (!fields.isSame(before, "active"))
                return;
            if (previous.isActive())
                next.activate();
            else
                next.deactivate();
        };
    }

    private static IDeclaredState KeepHurtbox(Hurtbox previous, DeclaredFields before) {
        return (component, fields) -> {
            Hurtbox next = (Hurtbox) component;
            CombatAccess.combat().copyLastHit(next, previous);
            if (fields.isSame(before, "enabled"))
                next.setEnabled(previous.isEnabled());
        };
    }

    // The box {x, y, width, height} of a hitbox or a hurtbox, null for none; refused with a frame
    private static double[] Box(DeclaredFields fields) {
        double[] box = fields.numbers("box");
        if (box == null)
            return null;
        if (box.length != 4)
            throw new ScriptException("box: 4 numbers {x, y, width, height}, got " + box.length);
        if (fields.has("frame"))
            throw new ScriptException("box or frame, not both");
        return box;
    }

    // The body a script declares (components.body): made at once, out of the physics world until the component enters
    // the entity (a declaration refused later leaves nothing in the physics)
    private static EntityComponent ReadBody(Entity entity, DeclaredFields fields) {
        EntityWorld world = entity.world();
        ArcadeWorld2D physics = world == null ? null : world.physics();
        if (physics == null)
            throw new ScriptException("no physics world: the scene gives one to the world of the entities "
                    + "(EntityWorld.setPhysics)");
        String roleName = fields.string("role", "actor");
        EArcadeRole role;
        if ("actor".equals(roleName))
            role = EArcadeRole.ACTOR;
        else if ("kinematic".equals(roleName))
            role = EArcadeRole.KINEMATIC;
        else
            throw new ScriptException("role: actor or kinematic, not '" + roleName + "'");

        List<Vector4f> boxes = BodyBoxes(entity, fields, role);
        ArcadeBodyComponent component = null;
        for (Vector4f box : boxes) {
            ArcadeBody body = ReadBodyBox(entity, fields, physics, role, box);
            if (component == null)
                component = new ArcadeBodyComponent(body);
            else
                component.addPart(body);
        }
        if (fields.has("box") || fields.has("tile"))
            component.setOffset(boxes.get(0).x, boxes.get(0).y);
        return component;
    }

    // Its velocity, out of the physics world if it was taken out, and the categories the script changed
    private static IDeclaredState KeepBody(ArcadeBodyComponent previous, DeclaredFields before) {
        float velocityX = previous.body().velocityX();
        float velocityY = previous.body().velocityY();
        return (component, fields) -> {
            ArcadeBodyComponent next = (ArcadeBodyComponent) component;
            next.body().setVelocity(velocityX, velocityY);
            next.setSolid(previous.isSolid());
            boolean categories = fields.isSame(before, "role", "categories", "pushable", "oneWay");
            boolean mask = fields.isSame(before, "role", "collidesWith");
            KeepCategories(previous.body(), next.body(), categories, mask);
            // The script changes those of every box together
            for (ArcadeBody part : next.parts())
                KeepCategories(previous.body(), part, categories, mask);
        };
    }

    private static void KeepCategories(ArcadeBody from, ArcadeBody body, boolean categories, boolean mask) {
        if (categories)
            body.setCategories(from.categories());
        if (mask)
            body.setMask(from.mask());
    }

    // The boxes declared, from the top left corner of the entity, units: one, or those of a tile
    private static List<Vector4f> BodyBoxes(Entity entity, DeclaredFields fields, EArcadeRole role) {
        double[] box = fields.numbers("box");
        if (box != null && box.length != 4)
            throw new ScriptException("box: 4 numbers {x, y, width, height}, got " + box.length);
        if (!fields.has("tile"))
            return List.of(box == null ? new Vector4f(0, 0, entity.width(), entity.height())
                    : new Vector4f((float) box[0], (float) box[1], (float) box[2], (float) box[3]));
        if (box != null)
            throw new ScriptException("tile: the boxes of a tile or box, not both");
        List<Vector4f> boxes = TileBoxes.Declared(entity, fields.integer("tile", 0));
        if (boxes.size() > 1 && role == EArcadeRole.ACTOR)
            throw new ScriptException("tile: " + boxes.size() + " boxes on the tile " + fields.integer("tile", 0)
                    + ", an actor has one: role = \"kinematic\" for several");
        return boxes;
    }

    // A box of the body with the settings of the declaration, out of the physics world
    private static ArcadeBody ReadBodyBox(Entity entity, DeclaredFields fields, ArcadeWorld2D physics,
                                          EArcadeRole role, Vector4f box) {
        ArcadeBody body;
        try {
            body = PhysicsAccess.arcadeWorld().makeBody(physics, role, entity.x() + box.x, entity.y() + box.y, box.z,
                    box.w);
        } catch (IllegalArgumentException e) {
            throw new ScriptException((fields.has("tile") ? "tile: " : "box: ") + e.getMessage());
        }

        if (fields.has("gravity"))
            body.setGravityScale((float) fields.number("gravity", 1));
        if (fields.has("maxFallSpeed")) {
            try {
                body.setMaxFallSpeed((float) fields.number("maxFallSpeed", 0));
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new ScriptException("maxFallSpeed: " + e.getMessage());
            }
        }
        if (fields.has("stepHeight")) {
            try {
                body.setStepHeight((float) fields.number("stepHeight", 0));
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new ScriptException("stepHeight: " + e.getMessage());
            }
        }
        if (fields.has("cornerCorrection")) {
            try {
                body.setCornerCorrection((float) fields.number("cornerCorrection", 0));
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new ScriptException("cornerCorrection: " + e.getMessage());
            }
        }
        if (fields.has("keepsCarrierVelocity")) {
            try {
                body.setKeepsCarrierVelocity(fields.bool("keepsCarrierVelocity", false));
            } catch (IllegalStateException e) {
                throw new ScriptException("keepsCarrierVelocity: " + e.getMessage());
            }
        }
        body.setPushable(fields.bool("pushable", false))
                .setOneWay(fields.bool("oneWay", false))
                .setPassesOneWayCells(fields.bool("dropThrough", false));
        CollisionCategories categories = physics.collisionCategories();
        if (fields.has("categories"))
            body.setCategories(Mask(categories, fields.strings("categories"), "categories"));
        if (fields.has("collidesWith"))
            body.setMask(Mask(categories, fields.strings("collidesWith"), "collidesWith"));
        return body;
    }

    private static void SetCategory(ArcadeBody body, int bit, boolean active) {
        body.setCategories(active ? body.categories() | bit : body.categories() & ~bit);
    }

    private static void SetMask(ArcadeBody body, int bit, boolean active) {
        body.setMask(active ? body.mask() | bit : body.mask() & ~bit);
    }

    // The left side of a box of the body in the world, units: out of the physics world, where setSolid(true) puts it
    private static float BoxX(ArcadeBodyComponent component, ArcadeBody box) {
        ArcadeBody body = component.body();
        Entity entity = component.entity();
        if (body.isInWorld() || entity == null)
            return box.x();
        return entity.x() + component.offsetX() + (box.pixelX() - body.pixelX()) / body.world().pixelsPerUnit();
    }

    // Its top side
    private static float BoxY(ArcadeBodyComponent component, ArcadeBody box) {
        ArcadeBody body = component.body();
        Entity entity = component.entity();
        if (body.isInWorld() || entity == null)
            return box.y();
        return entity.y() + component.offsetY() + (box.pixelY() - body.pixelY()) / body.world().pixelsPerUnit();
    }

    // Whether a box of the body overlaps nothing solid of the grid, where it is or would be put back
    private static boolean Fits(ArcadeBodyComponent component, ArcadeBody box) {
        try {
            return box.isInWorld() || component.entity() == null ? box.world().fits(box)
                    : box.world().fits(BoxX(component, box), BoxY(component, box), box.width(), box.height());
        } catch (IllegalArgumentException e) {
            throw new ScriptException("body:fits: " + e.getMessage());
        }
    }

    // body:box
    private static void BodyBox(ArcadeBodyComponent component, IHostCall call) {
        ArcadeBody body = Body(component);
        float left = BoxX(component, body);
        float top = BoxY(component, body);
        float right = left + body.width();
        float bottom = top + body.height();
        for (ArcadeBody part : component.parts()) {
            float x = BoxX(component, part);
            float y = BoxY(component, part);
            left = Math.min(left, x);
            top = Math.min(top, y);
            right = Math.max(right, x + part.width());
            bottom = Math.max(bottom, y + part.height());
        }
        call.result(left);
        call.result(top);
        call.result(right - left);
        call.result(bottom - top);
    }

    static int Mask(CollisionCategories categories, List<String> names, String field) {
        int mask = 0;
        for (String name : names) {
            if (!categories.has(name))
                throw new ScriptException(field + ": unknown collision category '" + name + "' (categories: "
                        + String.join(", ", categories.names()) + ")");
            mask |= categories.bit(name);
        }
        return mask;
    }

    // body:move: an actor now, a kinematic solid at the next step; the entity follows the body at once
    private static void Move(ArcadeBodyComponent body, IHostCall call) {
        ArcadeBody arcade = Body(body);
        float dx = (float) call.number(0);
        float dy = (float) call.number(1);
        boolean blocked = false;
        if (arcade.role() == EArcadeRole.KINEMATIC) {
            arcade.moveBy(dx, dy);
        } else {
            if (!arcade.isInWorld())
                throw new ScriptException("body:move: the body is out of the physics world (setSolid(false))");
            blocked = arcade.move(dx, dy);
            body.follow();
        }
        Entity entity = body.entity();
        call.result(entity.x());
        call.result(entity.y());
        call.result(blocked);
    }

    // The bit of the category named by the first argument, or an error of the script that lists them
    private static int Bit(ArcadeBody body, IHostCall call, String function) {
        CollisionCategories categories = body.world().collisionCategories();
        String name = call.service().symbolName(call.symbol(0));
        if (!categories.has(name))
            throw new ScriptException("body:" + function + ": unknown collision category '" + name
                    + "' (categories: " + String.join(", ", categories.names()) + ")");
        return categories.bit(name);
    }

    private static ArcadeBody Body(ArcadeBodyComponent component) {
        ArcadeBody body = component.body();
        if (body == null)
            throw new ScriptException("body: the entity has no body yet");
        return body;
    }

    // The side named by the first argument, or an error of the script
    private static EArcadeSide Side(IHostCall call, String function) {
        String name = call.service().symbolName(call.symbol(0));
        if ("left".equals(name))
            return EArcadeSide.LEFT;
        if ("right".equals(name))
            return EArcadeSide.RIGHT;
        throw new ScriptException("body:" + function + ": left or right, not '" + name + "'");
    }

    // The clip named by the first argument, or an error of the script
    private static String Clip(AnimationComponent animation, IHostCall call, String function) {
        String clip = Name(call, 0);
        if (!animation.animator().has(clip))
            throw new ScriptException("animation:" + function + ": no clip '" + clip + "'");
        return clip;
    }

    // One per main thread of an engine: no allocation per call
    private static final ThreadLocal<Vector2f> POINT = ThreadLocal.withInitial(Vector2f::new);
    private static final ThreadLocal<Vector4f> BOX = ThreadLocal.withInitial(Vector4f::new);

    private static void Point(AnimationComponent animation, IHostCall call) {
        Vector2f point = POINT.get();
        if (animation.point(Name(call, 0), point)) {
            call.result(point.x);
            call.result(point.y);
        } else {
            call.resultNone();
            call.resultNone();
        }
    }

    private static void Box(AnimationComponent animation, IHostCall call) {
        Vector4f box = BOX.get();
        if (animation.box(Name(call, 0), box)) {
            call.result(box.x);
            call.result(box.y);
            call.result(box.z);
            call.result(box.w);
        } else {
            for (int i = 0; i < 4; ++i)
                call.resultNone();
        }
    }

    // The script of the entity, or an error of the script
    private static ScriptComponent Script(Entity entity, String method) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null)
            throw new ScriptException("self:" + method + ": the entity has no script");
        return script;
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

    // self.route: a RouteComponent, its state read and restored in four values (self.saved keeps plain values)
    private static void RegisterRoute(ScriptingSection scripting) {
        scripting.component(RouteComponent.class, "route")
                .function("start", ScriptSignature.of("Starts or goes on (at the end of a route done once: back the "
                        + "other way)"), (route, call) -> route.start())
                .function("stop", ScriptSignature.of("Stops, after braking with an acceleration"),
                        (route, call) -> route.stop())
                .function("isRunning", ScriptSignature.of("It moves or pauses at a point").returns("running",
                                EScriptType.BOOLEAN),
                        (route, call) -> call.result(route.isRunning()))
                .function("setSpeed", ScriptSignature.of("Units per second where a point gives none")
                                .argument("speed", EScriptType.NUMBER),
                        (route, call) -> {
                            try {
                                route.setSpeed((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("route:setSpeed: " + e.getMessage());
                            }
                        })
                .function("speed", ScriptSignature.of("Units per second where a point gives none (drawn from the "
                                + "duration when one is given)").returns("speed", EScriptType.NUMBER),
                        (route, call) -> call.result(route.follower().speed()))
                .function("setDuration", ScriptSignature.of("Seconds of a whole way, pauses not counted: gives the "
                                + "speed").argument("seconds", EScriptType.NUMBER),
                        (route, call) -> {
                            try {
                                route.setDuration((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("route:setDuration: " + e.getMessage());
                            }
                        })
                .function("setWait", ScriptSignature.of("The pause at each point that gives none, seconds")
                                .argument("seconds", EScriptType.NUMBER),
                        (route, call) -> {
                            try {
                                route.setWait((float) call.number(0));
                            } catch (IllegalArgumentException e) {
                                throw new ScriptException("route:setWait: " + e.getMessage());
                            }
                        })
                .function("setMode", ScriptSignature.of("pingpong, loop or once").argument("mode",
                                EScriptType.STRING),
                        (route, call) -> {
                            ERouteMode mode = MapRoutes.modeOf(call.string(0));
                            if (mode == null)
                                throw new ScriptException("route:setMode: pingpong, loop or once, not "
                                        + call.string(0));
                            route.setMode(mode);
                        })
                .function("direction", ScriptSignature.of("+1 forward along the route, -1 backward (to turn the "
                                + "image)").returns("direction", EScriptType.INTEGER),
                        (route, call) -> call.result(route.direction()))
                .function("progress", ScriptSignature.of("The distance from the first point along the route, "
                                + "units").returns("progress", EScriptType.NUMBER),
                        (route, call) -> call.result(route.progress()))
                .function("point", ScriptSignature.of("The last point reached or passed, from 1").returns("point",
                                EScriptType.INTEGER),
                        (route, call) -> call.result((long) route.lastPoint() + 1))
                .function("state", ScriptSignature.of("The state to save: running, direction, progress and "
                                + "the seconds left of the pause going on (0 without)")
                                .returns("running", EScriptType.BOOLEAN).returns("direction", EScriptType.INTEGER)
                                .returns("progress", EScriptType.NUMBER).returns("wait", EScriptType.NUMBER),
                        (route, call) -> {
                            call.result(route.isRunning());
                            call.result(route.direction());
                            call.result(route.progress());
                            call.result(route.waitLeft());
                        })
                .function("restore", ScriptSignature.of("Puts back a state saved, each value left out (nil) kept, "
                                + "no pause without wait; the entity is put there at once")
                                .optional("running", EScriptType.BOOLEAN).optional("direction", EScriptType.INTEGER)
                                .optional("progress", EScriptType.NUMBER).optional("wait", EScriptType.NUMBER),
                        (route, call) -> {
                            double progress = !call.has(2) ? route.progress() : call.number(2);
                            if (Double.isNaN(progress) || Double.isInfinite(progress))
                                throw new ScriptException("route:restore: a finite progress, got " + progress);
                            route.restore(!call.has(0) ? route.isRunning() : call.bool(0),
                                    !call.has(1) ? route.direction() : (int) call.integer(1), (float) progress,
                                    !call.has(3) ? 0 : (float) call.number(3));
                        });
        scripting.declarable("route", RouteDeclaration.FIELDS, new KeepingReader<>(RouteDeclaration::Make,
                RouteComponent.class, RouteDeclaration::Keep));
    }
}
