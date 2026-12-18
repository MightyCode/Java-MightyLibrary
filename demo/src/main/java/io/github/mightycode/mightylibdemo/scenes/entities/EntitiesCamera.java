package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.ICameraTarget2D;
import org.joml.Vector2f;

/**
 * The camera of an {@link EntitiesLevel}: a {@link FollowCamera2DComponent} on the player, bounded to the room it is in
 * (a new room: the camera jumps into it). {@link #update} after the tick of the level, then the component follows.
 */
public final class EntitiesCamera {
    private final EntitiesLevel level;
    private final FollowCamera2DComponent follow;
    private String room = "";

    public EntitiesCamera(EntitiesLevel level, Camera2D camera) {
        this.level = level;
        follow = new FollowCamera2DComponent(camera).setSmoothing(0.15f).setDeadZone(0.1f, 0.2f).setOffset(0, -0.5f);
        follow.setTarget(new ICameraTarget2D() {
            @Override
            public void position(Vector2f out) {
                Entity player = EntitiesCamera.this.level.player();
                out.set(player.centerX(), player.centerY());
            }

            // The center of the player as the frame draws it: the camera follows what is seen
            @Override
            public void drawPosition(Vector2f out) {
                Entity player = EntitiesCamera.this.level.player();
                player.drawPosition(out).add(player.width() / 2, player.height() / 2);
            }
        });
        update();
    }

    public FollowCamera2DComponent follow() {
        return follow;
    }

    /** After the tick of the level, before the follow: the bounds of the room, the camera on the player at a change. */
    public void update() {
        if (level.room().equals(room))
            return;
        room = level.room();
        follow.setBounds(0, 0, level.map().mapWidth() * level.map().tileWidth() / level.map().pixelsPerUnit(),
                level.map().mapHeight() * level.map().tileHeight() / level.map().pixelsPerUnit()).snapToTarget();
    }

    /** Takes the camera follow out of the command {@code camera follow}. */
    public void unload() {
        follow.unload();
    }
}
