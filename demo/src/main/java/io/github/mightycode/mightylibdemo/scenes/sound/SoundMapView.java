package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.WorldView;
import org.joml.Vector2f;

import java.util.List;

/**
 * The drawing of SoundMap2D: the ground, the rectangles of its zones, then each sound where it is, a square (or its box)
 * whose color says whether it has a voice, waits for one in range, or is out of range; the character.
 */
public final class SoundMapView {
    // Half the side of the square of a sound, of the character
    private static final float SOUND = 6;
    private static final float CHARACTER = 9;

    private final Material material;
    private final WorldView worldView = new WorldView();
    private final Vector2f position = new Vector2f();
    private final int ground = new Color4f(0.13f, 0.16f, 0.14f, 1f).toIntRGBA();
    private final int zone = new Color4f(0.18f, 0.22f, 0.2f, 1f).toIntRGBA();
    private final int heard = new Color4f(0.95f, 0.75f, 0.25f, 1f).toIntRGBA();
    private final int waiting = new Color4f(0.85f, 0.3f, 0.3f, 1f).toIntRGBA();
    private final int far = new Color4f(0.35f, 0.42f, 0.5f, 1f).toIntRGBA();
    private final int white = new Color4f(1f).toIntRGBA();

    public SoundMapView() {
        material = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        material.retain();
    }

    public void display(DrawBatch2D batch, Camera2D camera, List<ISound> sounds, SoundMapRoom room) {
        int state = batch.state(material, camera);
        if (state < 0)
            return;
        worldView.read(camera);
        box(batch, state, 0, 0, SoundMapPlaces.WIDTH, SoundMapPlaces.HEIGHT, ground);
        float[] crowd = SoundMapPlaces.CROWD;
        box(batch, state, crowd[0], crowd[1], crowd[2], crowd[3], zone);

        for (int i = 0; i < sounds.size(); ++i) {
            ISound sound = sounds.get(i);
            if (!sound.isPlaced())
                continue;
            sound.position(position);
            int color = !sound.isVirtual() ? heard : sound.distanceVolume() > 0 ? waiting : far;
            if (sound.width() > 0)
                box(batch, state, position.x - sound.width() / 2, position.y - sound.height() / 2, sound.width(),
                        sound.height(), color);
            else
                square(batch, state, position.x, position.y, SOUND, color);
        }
        square(batch, state, room.characterX(), room.characterY(), CHARACTER, white);
    }

    private void square(DrawBatch2D batch, int state, float x, float y, float half, int color) {
        box(batch, state, x - half, y - half, 2 * half, 2 * half, color);
    }

    private void box(DrawBatch2D batch, int state, float x, float y, float width, float height, int color) {
        if (!worldView.touches(x, y, x + width, y + height))
            return;
        batch.quad(state, 0, 0f, x, y, 0f, 0f, x + width, y, 1f, 0f, x + width, y + height, 1f, 1f,
                x, y + height, 0f, 1f, color);
    }

    public void unload() {
        material.release();
    }
}
