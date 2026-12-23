package io.github.mightycode.mightylibdemo.scenes.sound;

import java.util.Random;

/**
 * The places of SoundMap2D, without GL: a world of six screens of 1280 x 720 (3 x 2, a unit per pixel), its crowd,
 * and the places of the sounds launched by the code, drawn from a seed, the same at each run: the first count of them
 * are used. One of them in seven is in the crowd, where more sounds than voices are in range.
 */
public final class SoundMapPlaces {
    public static final float WIDTH = 3840;
    public static final float HEIGHT = 1440;
    /** The most sounds of the scene: under the thousand an engine follows. */
    public static final int MAX_SOUNDS = 960;
    /** Of the sounds launched by the code, in units. */
    public static final float RANGE = 200;

    // The rectangles of the zones: {left, top, width, height}, in units of the world
    public static final float[] CROWD = {2900, 860, 480, 360};
    public static final float[] GROUP = {200, 900, 700, 420};
    public static final float[] CURVE = {1200, 920, 900, 300};

    private static final int IN_CROWD = 7;
    private static final long SEED = 7;

    private final float[] places = new float[MAX_SOUNDS * 2];

    public SoundMapPlaces() {
        Random random = new Random(SEED);
        for (int index = 0; index < MAX_SOUNDS; ++index) {
            float x;
            float y;
            if (index % IN_CROWD == 0) {
                x = CROWD[0] + random.nextFloat() * CROWD[2];
                y = CROWD[1] + random.nextFloat() * CROWD[3];
            } else {
                do {
                    x = random.nextFloat() * WIDTH;
                    y = random.nextFloat() * HEIGHT;
                } while (Reaches(GROUP, x, y) || Reaches(CURVE, x, y));
            }
            places[index * 2] = x;
            places[index * 2 + 1] = y;
        }
    }

    // A sound launched there would be heard in this zone, which has its own to listen to
    private static boolean Reaches(float[] rect, float x, float y) {
        return x > rect[0] - RANGE && x < rect[0] + rect[2] + RANGE
                && y > rect[1] - RANGE && y < rect[1] + rect[3] + RANGE;
    }

    /** The place of a sound launched by the code, in units of the world. */
    public float x(int index) {
        return places[index * 2];
    }

    public float y(int index) {
        return places[index * 2 + 1];
    }
}
