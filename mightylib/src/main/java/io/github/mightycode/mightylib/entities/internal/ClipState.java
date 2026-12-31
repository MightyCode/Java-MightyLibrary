package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.DeclaredFields;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.Animator;

/**
 * Where an animator declared by a script (animation, light) is in its clip, given to the one that replaces it when its
 * script is reloaded: the same clip at the same point, without event; its speed.
 */
final class ClipState {
    // Null while the set is loading: its clip is not known
    private final String clip;
    private final float progress;
    private final boolean finished;
    private final float timeScale;
    private final float speed;

    ClipState(Animator animator) {
        Animation animation = animator.getCurrentAnimation();
        boolean known = animation != null && !animation.isSetLoading();
        clip = known ? animator.getCurrentName() : null;
        progress = known ? animation.progress() : 0;
        finished = known && animation.isAnimationFinished();
        timeScale = known ? animation.getTimeScale() : 1;
        speed = animator.getCurrentAnimationSpeed();
    }

    /** The clip unless the new version declares another one or its set has it no more, the speed unless it changes it. */
    void restore(Animator animator, DeclaredFields previous, DeclaredFields fields) {
        if (fields.isSame(previous, "speed"))
            animator.setAllAnimationSpeed(speed);
        if (clip == null || !fields.isSame(previous, "clip") || !animator.has(clip))
            return;
        animator.play(clip);
        Animation animation = animator.getCurrentAnimation();
        if (animation.isSetLoading())
            return;
        animation.setTimeScale(timeScale);
        // At the start of a clip just launched, the events of its first frame are still to send
        if (progress > 0 || finished)
            animation.setProgress(progress);
    }
}
