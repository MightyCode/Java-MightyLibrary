package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.WorldView;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The drawing of SoundMap2D: the ground, the rectangles of its zones, then each sound where it is, a square (or its box)
 * whose color says whether it has a voice, waits for one in range, or is out of range; the character. In the zones
 * group and curve, a bar per floor and per falloff shows the volume heard.
 */
public final class SoundMapView {
    // Half the side of the square of a sound, of the character
    private static final float SOUND = 6;
    private static final float CHARACTER = 9;
    // The bars of the volumes, and the names beside them
    private static final float MARGIN = 16;
    private static final float BAR_WIDTH = 200;
    private static final float BAR_HEIGHT = 12;
    private static final float FONT_SIZE = 18;
    private static final String[] FLOORS = {"bass", "pad", "arpeggio"};

    private final Material material;
    private final WorldView worldView = new WorldView();
    private final Vector2f position = new Vector2f();
    private final int ground = new Color4f(0.13f, 0.16f, 0.14f, 1f).toIntRGBA();
    private final int zone = new Color4f(0.18f, 0.22f, 0.2f, 1f).toIntRGBA();
    private final int heard = new Color4f(0.95f, 0.75f, 0.25f, 1f).toIntRGBA();
    private final int waiting = new Color4f(0.85f, 0.3f, 0.3f, 1f).toIntRGBA();
    private final int far = new Color4f(0.35f, 0.42f, 0.5f, 1f).toIntRGBA();
    private final int white = new Color4f(1f).toIntRGBA();

    private final List<Text> names = new ArrayList<>();

    /** @param camera the one of the world */
    public SoundMapView(Camera2D camera) {
        for (int floor = 0; floor < LayeredMachine.FLOORS; ++floor)
            names.add(name(camera, FLOORS[floor], SoundMapPlaces.GROUP[0] + MARGIN,
                    LayeredMachine.FloorTop(floor) + MARGIN));
        names.add(name(camera, "LINEAR", curveX(0), curveY()));
        names.add(name(camera, "falloff of the demo", curveX(1), curveY()));
        material = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        material.retain();
    }

    private static Text name(Camera2D camera, String name, float x, float y) {
        Text text = new Text();
        text.setFontSize(FONT_SIZE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(x, y)).setColor(new Color4f(1f)).setText(name);
        text.setReferenceCamera(camera);
        return text;
    }

    private static float curveX(int half) {
        return SoundMapPlaces.CURVE[0] + (half + 0.5f) * SoundMapPlaces.CURVE[2] / 2 - BAR_WIDTH / 2;
    }

    private static float curveY() {
        return SoundMapPlaces.CURVE[1] + MARGIN;
    }

    public void display(DrawBatch2D batch, Camera2D camera, List<ISound> sounds, SoundMapRoom room,
                        LayeredMachine machine) {
        int state = batch.state(material, camera);
        if (state < 0)
            return;
        worldView.read(camera);
        box(batch, state, 0, 0, SoundMapPlaces.WIDTH, SoundMapPlaces.HEIGHT, ground);
        zone(batch, state, SoundMapPlaces.CROWD);
        zone(batch, state, SoundMapPlaces.CURVE);
        for (int floor = 0; floor < LayeredMachine.FLOORS; ++floor) {
            float top = LayeredMachine.FloorTop(floor);
            box(batch, state, SoundMapPlaces.GROUP[0], top, SoundMapPlaces.GROUP[2],
                    LayeredMachine.FloorHeight() - 4, zone);
            bar(batch, state, SoundMapPlaces.GROUP[0] + MARGIN, top + MARGIN + 2 * FONT_SIZE, machine.volume(floor));
        }
        FalloffPair falloffs = room.falloffs();
        if (falloffs != null) {
            bar(batch, state, curveX(0), curveY() + 2 * FONT_SIZE, falloffs.linear().distanceVolume());
            bar(batch, state, curveX(1), curveY() + 2 * FONT_SIZE, falloffs.plateau().distanceVolume());
        }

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
        for (Text name : names)
            name.display();
    }

    private void zone(DrawBatch2D batch, int state, float[] rect) {
        box(batch, state, rect[0], rect[1], rect[2], rect[3], zone);
    }

    private void bar(DrawBatch2D batch, int state, float x, float y, float volume) {
        box(batch, state, x, y, BAR_WIDTH, BAR_HEIGHT, ground);
        box(batch, state, x, y, BAR_WIDTH * volume, BAR_HEIGHT, heard);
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
        for (Text name : names)
            name.unload();
    }
}
