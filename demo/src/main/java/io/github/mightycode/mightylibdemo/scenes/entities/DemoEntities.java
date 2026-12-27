package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.EArcadeSide;

import java.util.ArrayList;
import java.util.List;

/**
 * The entities of the level of the demo, without GL: a player, a box to carry, a lever, a door (opened by a lever or by
 * a topic of the bus), a pressure plate, a walker, a gem, an exit. Each draws itself through the painter of its level.
 */
final class DemoEntities {
    private DemoEntities() {}

    abstract static class DemoEntity extends Entity {
        final EntitiesLevel level;

        DemoEntity(EntitiesLevel level, String name) {
            super(name);
            this.level = level;
        }

        abstract EntityKind kind();

        @Override
        protected void draw() {
            level.paint(this);
        }
    }

    static final class Player extends DemoEntity {
        private ArcadeBody body;
        private Box carried;
        private int facing = 1;
        private boolean wasInteracting;
        private final List<Entity> found = new ArrayList<>();

        Player(EntitiesLevel level) {
            super(level, "player");
            setSize(0.75f, 1.5f);
            // Its layer is the one of the object layer of the room (EntitiesLevel.enter)
            setDepth(1);
            add(new ArcadeBodyComponent(level.physics(), EArcadeRole.ACTOR));
        }

        @Override
        EntityKind kind() {
            return EntityKind.PLAYER;
        }

        @Override
        protected void onAwake() {
            body = component(ArcadeBodyComponent.class).body();
        }

        Box heldBox() {
            return carried;
        }

        // Stands with its feet at the point, the box let go
        void placeAt(float footX, float footY) {
            drop();
            float x = footX - width() / 2, y = footY - height();
            body.setPosition(x, y);
            body.setVelocity(0, 0);
            setPosition(x, y);
        }

        @Override
        protected void update(float seconds) {
            EntitiesInput input = level.input();
            float direction = (input.right() ? 1 : 0) - (input.left() ? 1 : 0);
            body.setVelocityX(direction * EntitiesLevel.RUN_SPEED);
            if (direction != 0)
                facing = (int) direction;
            if (input.jump() && body.isOnGround())
                body.setVelocityY(-EntitiesLevel.JUMP_SPEED);
            if (input.interact() && !wasInteracting)
                interact();
            wasInteracting = input.interact();
        }

        // Holding a box: let it go; else a lever near, else a box near
        private void interact() {
            if (carried != null) {
                drop();
                return;
            }
            List<Lever> levers = new ArrayList<>(1);
            world().findIn(Lever.class, x() - 0.5f, y() - 0.5f, width() + 1, height() + 1, levers);
            if (!levers.isEmpty()) {
                world().signals().send(levers.get(0), "toggle", null, this);
                return;
            }
            List<Box> boxes = new ArrayList<>(1);
            world().findIn(Box.class, x() - 0.5f, y() - 0.5f, width() + 1, height() + 1, boxes);
            if (!boxes.isEmpty()) {
                carried = boxes.get(0);
                carried.pickedUp(this);
            }
        }

        void drop() {
            if (carried == null)
                return;
            Box box = carried;
            carried = null;
            box.droppedAt(facing > 0 ? x() + width() : x() - box.width(), y() + height() - box.height());
        }

        // Touching a walker sends the player back to the start of the room
        boolean touchesHazard() {
            world().findIn(x(), y(), width(), height(), found);
            for (int i = 0; i < found.size(); ++i) {
                if (found.get(i) instanceof Walker)
                    return true;
            }
            return false;
        }
    }

    static final class Box extends DemoEntity {
        private final ArcadeBody body;

        Box(EntitiesLevel level, String name, float x, float y, float width, float height) {
            super(level, name);
            setBox(x, y, width, height);
            setLayer(1);
            body = level.physics().createActor(x, y, width, height).setPushable(true).setName(name);
            add(new ArcadeBodyComponent(body));
        }

        @Override
        EntityKind kind() {
            return EntityKind.BOX;
        }

        void pickedUp(Player player) {
            level.physics().remove(body);
            attachTo(player, (player.width() - width()) / 2, -height());
            setDepth(2);
        }

        void droppedAt(float x, float y) {
            detach();
            setDepth(0);
            body.setPosition(x, y);
            body.setVelocity(0, 0);
            level.physics().add(body);
            setPosition(x, y);
        }

        boolean isCarried() {
            return carrier() != null;
        }
    }

    static final class Lever extends DemoEntity {
        private boolean on;

        Lever(EntitiesLevel level, String name) {
            super(level, name);
            setLayer(1);
        }

        @Override
        EntityKind kind() {
            return on ? EntityKind.LEVER_ON : EntityKind.LEVER_OFF;
        }

        @Override
        protected void onAwake() {
            on = state().getBool("on", false);
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            if (!"toggle".equals(signal))
                return;
            on = !on;
            state().setBool("on", on);
            emit(on ? "open" : "close", null);
        }
    }

    // A door that blocks the actors while closed: opened by the signals of a lever, or, with a topic, open while
    // the last value published on the topic is true (a pressure plate)
    static final class Door extends DemoEntity {
        private final String topic;
        private ArcadeBody body;
        private boolean open;

        Door(EntitiesLevel level, String name, String topic) {
            super(level, name);
            this.topic = topic;
            setLayer(1);
            add(new ArcadeBodyComponent(level.physics(), EArcadeRole.KINEMATIC));
        }

        @Override
        EntityKind kind() {
            return open ? EntityKind.DOOR_OPEN : EntityKind.DOOR_CLOSED;
        }

        @Override
        protected void onAwake() {
            body = component(ArcadeBodyComponent.class).body();
            if (topic.isEmpty())
                setOpen(state().getBool("open", false));
            else
                world().signals().subscribe(topic, this);
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            if (!topic.isEmpty()) {
                setOpen(Boolean.TRUE.equals(value));
            } else if ("open".equals(signal) || "close".equals(signal)) {
                setOpen("open".equals(signal));
                state().setBool("open", open);
            }
        }

        private void setOpen(boolean open) {
            this.open = open;
            if (open)
                level.physics().remove(body);
            else if (!body.isInWorld())
                level.physics().add(body);
        }
    }

    // Pressed by the player or a box on it: publishes true, then false when it goes up again
    static final class Plate extends DemoEntity {
        private final String topic;
        private final List<Entity> found = new ArrayList<>();
        private boolean pressed;

        Plate(EntitiesLevel level, String name, String topic) {
            super(level, name);
            this.topic = topic;
            setLayer(1);
        }

        @Override
        EntityKind kind() {
            return pressed ? EntityKind.PLATE_DOWN : EntityKind.PLATE_UP;
        }

        @Override
        protected void update(float seconds) {
            world().findIn(x(), y() - 0.5f, width(), height() + 0.5f, found);
            boolean now = false;
            for (int i = 0; i < found.size() && !now; ++i)
                now = found.get(i) instanceof Player || found.get(i) instanceof Box;
            if (now == pressed)
                return;
            pressed = now;
            if (!topic.isEmpty())
                world().signals().publish(topic, pressed, this);
        }
    }

    static final class Walker extends DemoEntity {
        private final float speed;
        private ArcadeBody body;
        private int direction = 1;

        Walker(EntitiesLevel level, String name, float speed) {
            super(level, name);
            this.speed = speed;
            setLayer(1);
            add(new ArcadeBodyComponent(level.physics(), EArcadeRole.ACTOR));
        }

        @Override
        EntityKind kind() {
            return EntityKind.WALKER;
        }

        @Override
        protected void onAwake() {
            body = component(ArcadeBodyComponent.class).body();
        }

        @Override
        protected void update(float seconds) {
            if (body.isOnWall(direction > 0 ? EArcadeSide.RIGHT : EArcadeSide.LEFT))
                direction = -direction;
            body.setVelocityX(direction * speed);
        }
    }

    static final class Gem extends DemoEntity {
        private final List<Entity> found = new ArrayList<>();

        Gem(EntitiesLevel level, String name) {
            super(level, name);
            setLayer(1);
        }

        @Override
        EntityKind kind() {
            return EntityKind.GEM;
        }

        @Override
        protected void update(float seconds) {
            world().findIn(x(), y(), width(), height(), found);
            for (int i = 0; i < found.size(); ++i) {
                if (found.get(i) instanceof Player) {
                    level.collectGem(this);
                    return;
                }
            }
        }
    }

    static final class Exit extends DemoEntity {
        private final String room;
        private final String spawn;
        private final List<Entity> found = new ArrayList<>();

        Exit(EntitiesLevel level, String name, String room, String spawn) {
            super(level, name);
            this.room = room;
            this.spawn = spawn;
            setLayer(1).setDepth(-1);
        }

        @Override
        EntityKind kind() {
            return EntityKind.EXIT;
        }

        @Override
        protected void update(float seconds) {
            world().findIn(x(), y(), width(), height(), found);
            for (int i = 0; i < found.size(); ++i) {
                if (found.get(i) instanceof Player) {
                    level.requestRoom(room, spawn);
                    return;
                }
            }
        }
    }
}
