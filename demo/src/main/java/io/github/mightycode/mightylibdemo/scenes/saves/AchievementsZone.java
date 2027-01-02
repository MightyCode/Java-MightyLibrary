package io.github.mightycode.mightylibdemo.scenes.saves;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoAchievements;
import org.joml.Vector2f;

/**
 * The achievements of the demo ({@link DemoAchievements}), kept by the engine apart from the slots: a jump is counted, a
 * roll of the die is told as a fact, the cheat suspends them all, and the screen of the engine lists them.
 */
public final class AchievementsZone {
    private static final float MARGIN = 8;
    private static final int SIDES = 6;

    private final Scene scene;
    private final EngineAchievements achievements;
    private final float left, top;

    private Text text;
    private String shown = "";
    // 0 before the first roll
    private int side;
    private boolean suspendedBefore;

    // rect = {left, top, width, height} in virtual pixels
    public AchievementsZone(Scene scene, float[] rect) {
        this.scene = scene;
        achievements = scene.engine().achievements();
        left = rect[0] + MARGIN;
        top = rect[1] + MARGIN;
    }

    public void launch() {
        suspendedBefore = achievements.isSuspended();
        text = new Text();
        text.setReferenceCamera(scene.screenCamera2D());
        text.setFontSize(20).setReference(EDirection.LeftUp).setColor(new Color4f(1f))
                .setPosition(new Vector2f(left, top));
    }

    /** Unlocked at the first one, then counted. */
    public void jump() {
        achievements.unlock(DemoAchievements.FIRST_JUMP);
        achievements.add(DemoAchievements.JUMPS, 1);
    }

    /** The achievements that wait for this side find it by themselves. */
    public void roll() { tell(1 + scene.engine().random().game().nextInt(SIDES)); }

    public void tell(int side) {
        this.side = side;
        achievements.tell(DemoAchievements.ROLLED, side);
    }

    /** As a game whose player cheats: nothing is unlocked nor counted until the next call. */
    public void cheat() { achievements.setSuspended(!achievements.isSuspended()); }

    public void openList() { scene.screens().open(AchievementsScreen.IDENTIFIER); }

    public void update() {
        String state = state();
        if (!state.equals(shown)) {
            shown = state;
            text.setText(state);
        }
    }

    public String state() {
        int unlocked = 0;
        for (Achievement achievement : achievements.list()) {
            if (achievements.isUnlocked(achievement))
                ++unlocked;
        }
        return "Unlocked : " + unlocked + " of " + achievements.list().size()
                + (achievements.isSuspended() ? ", suspended" : "") + "\nJumps : "
                + achievements.value(DemoAchievements.JUMPS) + "\nDie : " + (side == 0 ? "not rolled" : side);
    }

    public void display() { text.display(); }

    public void unload() {
        // Not launched
        if (text == null)
            return;
        text.unload();
        // Those of the engine: the next scene finds them as they were
        achievements.setSuspended(suspendedBefore);
    }
}
