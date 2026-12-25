package io.github.mightycode.mightylibdemo.scenes.throwing;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The texts of Throw2D over the game: whose turn it is, the wind, the throws, the distance and the ranking. All in the
 * pixel art font of the engine, at sizes and places where it is sharp; the record in its bold style, which the batch
 * of the scene loads. In virtual pixels of the screen.
 */
public final class ThrowHud {
    /** For {@link #update}: the turn is not about to pass. */
    public static final float NO_WARNING = -1;
    // The sizes where the font is sharp: once, twice and three times the one it is drawn at
    static final int SMALL = 16, MEDIUM = 32, LARGE = 48;
    private static final int MARGIN = 24;
    private static final Color4f GOLD = new Color4f(1f, 0.85f, 0.35f, 1f);

    private final List<Text> texts = new ArrayList<>();
    private final Text title;
    private final Text turn;
    private final Text throwsMade;
    private final Text wind;
    private final Text seed;
    private final Text distance;
    private final Text ranking;
    private final Text record;
    private final Text warning;

    /** For a screen of this size; the font {@link EngineResources#PIXEL_FONT_BOLD} is loaded. */
    public ThrowHud(Camera2D screen, int width, int height) {
        title = text(screen, EDirection.Up, ETextAlignment.Center, width / 2, 120, LARGE);
        turn = text(screen, EDirection.LeftUp, ETextAlignment.Left, MARGIN, MARGIN, MEDIUM);
        throwsMade = text(screen, EDirection.LeftUp, ETextAlignment.Left, MARGIN, 72, SMALL);
        wind = text(screen, EDirection.RightUp, ETextAlignment.Right, width - MARGIN, MARGIN, MEDIUM);
        seed = text(screen, EDirection.LeftDown, ETextAlignment.Left, MARGIN, height - 8, SMALL);
        distance = text(screen, EDirection.Up, ETextAlignment.Center, width / 2, 72, LARGE);
        ranking = text(screen, EDirection.Up, ETextAlignment.Center, width / 2, 200, MEDIUM);
        record = text(screen, EDirection.Up, ETextAlignment.Center, width / 2, MARGIN, MEDIUM);
        warning = text(screen, EDirection.Up, ETextAlignment.Center, width / 2, 440, MEDIUM);
        record.setFont(EngineResources.PIXEL_FONT_BOLD).setColor(GOLD);
    }

    /**
     * What this tick shows.
     *
     * @param windsOf the seed of the game
     * @param passes  the seconds before the turn passes without input, {@link #NO_WARNING} to say nothing
     */
    public void update(ThrowLevel level, long windsOf, float passes) {
        EThrowPhase phase = level.phase();
        boolean menu = phase == EThrowPhase.MENU, result = phase == EThrowPhase.RESULT;
        boolean playing = !menu && !result;

        title.setText(menu ? "Throwing contest" : result ? "Ranking" : "");
        turn.setText(playing ? "Player " + (level.player() + 1) + "  " + (level.round() + 1) + "/" + ThrowLevel.ROUNDS : "");
        throwsMade.setText(playing ? describeThrows(level) : "");
        wind.setText(playing ? describeWind(level.wind()) : "");
        seed.setText(menu ? "" : "Wind number " + windsOf);
        distance.setText(describeDistance(level));
        ranking.setText(result ? describeRanking(level) : "");
        warning.setText(passes < 0 ? "" : "Player " + (level.player() + 1) + ", it is your turn: passed in "
                + (int) Math.ceil(passes) + " s");
        record.setText(!menu && level.record() > 0 ? "Record " + format(level.record()) : "");
    }

    private static String describeThrows(ThrowLevel level) {
        StringBuilder text = new StringBuilder();
        for (int player = 0; player < level.playerCount(); ++player) {
            text.append(player == 0 ? "" : "\n").append("Player ").append(player + 1);
            for (float thrown : level.distances(player))
                text.append("  ").append(format(thrown));
        }
        return text.toString();
    }

    private static String describeWind(float wind) {
        String strength = "Wind " + format(Math.abs(wind));
        return wind < 0 ? "<< " + strength : strength + " >>";
    }

    private static String describeDistance(ThrowLevel level) {
        if (level.phase() == EThrowPhase.FLIGHT)
            return format(Math.max(0, level.x()));
        if (level.phase() != EThrowPhase.LANDED)
            return "";
        if (level.isPassed())
            return "Passed";
        List<Float> thrown = level.distances(level.player());
        return format(thrown.get(thrown.size() - 1));
    }

    private static String describeRanking(ThrowLevel level) {
        StringBuilder text = new StringBuilder();
        for (int player : level.ranking()) {
            text.append(text.length() == 0 ? "" : "\n").append(level.place(player)).append("   Player ")
                    .append(player + 1).append("   ").append(format(level.best(player)));
        }
        return text.toString();
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    public void display() {
        for (Text text : texts)
            text.display();
    }

    public void unload() {
        for (Text text : texts)
            text.unload();
    }

    private Text text(Camera2D screen, EDirection reference, ETextAlignment alignment, int x, int y, int size) {
        Text text = new Text();
        text.setReferenceCamera(screen);
        text.setFont(EngineResources.PIXEL_FONT).setFontSize(size).setReference(reference).setAlignment(alignment)
                .setColor(ColorList.White()).setPosition(new Vector2f(x, y));
        texts.add(text);
        return text;
    }
}
