package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.services.IEngineService;

/**
 * Tells the player that they got an achievement (service mightylib:achievement_notices): the engine calls it for each
 * one unlocked, never in a replay. {@link AchievementNotices} by default, over every scene.
 */
public interface IAchievementNotices extends IEngineService {
    /** Announces the achievement, after those announced before it; nothing when the notices are not shown. Main thread. */
    void show(Achievement achievement);

    /**
     * False to announce nothing, those that wait included: a platform that shows its own. The achievements are unlocked
     * all the same. True at first. Main thread.
     */
    void setShown(boolean shown);

    boolean isShown();
}
