package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.Resources;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.HashMap;
import java.util.Objects;

/**
 * The named animations of an object, and the current one: the animation played is changed by name. Built empty (clips
 * added one by one, from one set or several, {@link #add}) or from a set: every clip of the set by its name, the first
 * one played at first.
 */
public final class Animator {
    private final HashMap<String, Animation> animations;
    // Given to the animations it creates; null: those of the engine of the current view
    private final Resources resources;
    // The set whose clips are found by their name when asked; null if none
    private final AnimationSetData set;
    private Animation currentAnimation;
    // The first clip of the set, played from the start before its name is known: the animation of that name once asked
    private Animation firstAnimation;
    private String currentAnimationName;

    private boolean animationChanged;
    private IAnimationListener listener;
    // The speed given to every animation, those made later included (setAllAnimationSpeed)
    private float allSpeed = 1f;

    // Its animations read the resources of the engine of the current view (the usual case)
    public Animator(){
        this.resources = null;
        this.set = null;
        animations = new HashMap<>();

        clear();
    }

    // Its animations read the given resources: outside of an engine (tests, tools)
    public Animator(Resources resources){
        this.resources = Objects.requireNonNull(resources, "resources");
        this.set = null;
        animations = new HashMap<>();

        clear();
    }

    /**
     * Every clip of this set by its name (found when asked: the set may still be loading), the first clip of the set
     * played at first. Reads the resources of the engine of the current view.
     * @param set null (unknown name): the fallback clip
     */
    public Animator(AnimationSetData set){
        this(null, set);
    }

    /** Every clip of this set by its name, read in the given resources (null: those of the current view). */
    public Animator(Resources resources, AnimationSetData set){
        this.resources = resources;
        this.set = set;
        animations = new HashMap<>();

        clear();
        // The first clip of the set, whatever its name: known once the set is loaded
        currentAnimation = newAnimation(set, null);
        firstAnimation = currentAnimation;
    }


    public void clear(){
        animations.clear();
        currentAnimation = null;
        currentAnimationName = null;
        firstAnimation = null;
    }


    /**
     * The current animation moves by the duration of the last tick of the engine of the current thread
     * ({@link GameTime#DeltaTime()}).
     */
    public void update(){
        update(GameTime.DeltaTime());
    }

    // The current animation moves by this time in seconds
    public void update(float seconds){
        if (currentAnimation == null)
            return;

        currentAnimation.update(seconds);
    }

    // After the use of the changes of the tick (animationChanged, isFrameChanged): they are seen once
    public void lateUpdate(){
        if (currentAnimation != null)
            currentAnimation.lateUpdate();
        animationChanged = false;
    }

    /**
     * Adds the clip of this name of a set under a name of the animator; the first animation added is the current one.
     * @param set  null (unknown name): the fallback clip
     * @param clip the name of the clip in the set (the fallback clip if the set has none of that name)
     */
    public void add(String name, AnimationSetData set, String clip){
        addAnimation(name, newAnimation(set, Objects.requireNonNull(clip, "clip")));
        animationChanged = true;
    }

    private Animation newAnimation(AnimationSetData set, String clip) {
        Animation animation = resources != null ? new Animation(resources) : new Animation();
        animation.init(set, clip);
        animation.setListener(listener);
        if (allSpeed != 1f)
            animation.setAnimationSpeed(allSpeed);
        return animation;
    }


    private void addAnimation(String name, Animation animation){
        if (animations.containsKey(name)){
            Logger.Error(Logger.CATEGORY_ENGINE, "Animator already contains an animation named " + name);
            return;
        }

        animations.put(name, animation);

        if (currentAnimation != null)
            return;


        currentAnimation = animation;
        currentAnimationName = name;
    }


    /**
     * Plays the animation of this name: one that is not the current one starts from its start, the current one goes
     * on. An animator of a set finds a clip of the set by its name the first time. An unknown name is an ERROR that
     * changes nothing.
     */
    public void play(String name){
        play(name, false);
    }

    /** {@link #play(String)}; restart: the current animation starts again too. */
    public void play(String name, boolean restart){
        Animation animation = find(name);
        if (animation == null)
            return;

        if (animation != currentAnimation || restart)
            animation.restart();
        if (animation != currentAnimation) {
            currentAnimation = animation;
            currentAnimationName = name;
            animationChanged = true;
        }
    }

    /**
     * Makes the animation of this name the current one, posed at a frame without its events nor its end
     * ({@link Animation#show}): a state restored without its animation. The play goes on from there. While the set
     * is loading, the pose is applied once it is loaded. An unknown name is an ERROR that changes nothing.
     * @param frame the index of the frame in the clip, -1 for the last one
     * @throws IndexOutOfBoundsException when the clip, loaded, has no such frame (nothing changed)
     */
    public void show(String name, int frame){
        Animation animation = find(name);
        if (animation == null)
            return;

        animation.show(frame);
        if (animation != currentAnimation) {
            currentAnimation = animation;
            currentAnimationName = name;
            animationChanged = true;
        }
    }

    /**
     * Plays the animation of this name from its start for this time at speed 1 ({@link Animation#playFor}).
     * @throws IllegalArgumentException if the seconds are not &gt; 0
     */
    public void playFor(String name, float seconds){
        Animation animation = find(name);
        if (animation == null)
            return;

        play(name, true);
        animation.playFor(seconds);
    }

    private Animation find(String name) {
        Animation animation = animations.get(name);
        // A clip of the set of the animator, asked for the first time
        if (animation == null && set != null && name != null) {
            AnimationSetData usable = usableSet();
            if (usable != null && firstAnimation != null && usable.clipCount() > 0
                    && name.equals(usable.clip(0).name())) {
                // The first clip, played since the start: the same animation, not a new one restarted
                animation = firstAnimation;
                firstAnimation = null;
                animations.put(name, animation);
                if (animation == currentAnimation)
                    currentAnimationName = name;
            } else if (usable == null || usable.clip(name) != null) {
                animation = newAnimation(set, name);
                animations.put(name, animation);
            }
        }
        if (animation == null)
            Logger.Error(Logger.CATEGORY_ENGINE, "No animation named " + name);

        return animation;
    }

    /**
     * True when {@link #play} knows this name: an animation added, or a clip of the set of the animator (any name
     * while the set is loading: its clips are not known yet).
     */
    public boolean has(String name){
        if (name == null)
            return false;
        if (animations.containsKey(name))
            return true;
        if (set == null)
            return false;
        AnimationSetData usable = usableSet();
        return usable == null || usable.clip(name) != null;
    }

    /**
     * The frames of the clip that {@link #play} plays under this name, 0 while none is known: no animation nor clip of
     * the set of that name, or its set not loaded yet (still loading or failed: the fallback clip is played). No
     * allocation.
     */
    public int frameCount(String name){
        if (name == null)
            return 0;
        Animation added = animations.get(name);
        if (added != null) {
            AnimationSetData played = added.set();
            return played == null || played instanceof FallbackAnimationSetData ? 0
                    : added.clipPlayed().frameCount();
        }
        if (set == null)
            return 0;
        AnimationSetData usable = usableSet();
        AnimationClip clip = usable == null || usable instanceof FallbackAnimationSetData ? null : usable.clip(name);
        return clip == null ? 0 : clip.frameCount();
    }

    // The set of the animator if loaded, null while it loads (its clips are not known yet)
    private AnimationSetData usableSet() {
        return set.isLoaded() ? set : null;
    }

    /** Told of the events and ends of every animation of the animator, those added later included (null: nobody). */
    public void setListener(IAnimationListener listener){
        this.listener = listener;
        for (Animation animation : animations.values())
            animation.setListener(listener);
        if (firstAnimation != null)
            firstAnimation.setListener(listener);
    }

    public IAnimationListener getListener(){
        return listener;
    }


    public Animation getCurrentAnimation(){
        return currentAnimation;
    }
    // The name of the current animation: that of its clip for the first clip of the set of the animator
    public String getCurrentName(){
        if (currentAnimationName == null && currentAnimation != null)
            return currentAnimation.clipPlayed().name();

        return currentAnimationName;
    }


    public boolean isCurrentAnimationFinished(){
        if (currentAnimation == null)
            return false;

        return currentAnimation.isAnimationFinished();
    }


    public void setCurrentAnimationSpeed(float newSpeed){
        if (currentAnimation == null) return;

        currentAnimation.setAnimationSpeed(newSpeed);
    }
    public float getCurrentAnimationSpeed(){
        if (currentAnimation == null) return 0.0f;

        return currentAnimation.getAnimationSpeed();
    }
    /**
     * The speed of every animation, those added or found in the set later included; negative: backwards
     * ({@link Animation#setAnimationSpeed}).
     * @throws IllegalArgumentException if not a number or infinite
     */
    public void setAllAnimationSpeed(float newSpeed){
        Animation.CheckSpeed(newSpeed, "The speed of an animation");
        allSpeed = newSpeed;
        for (Animation animation : animations.values()){
            animation.setAnimationSpeed(newSpeed);
        }
        // The first clip of the set of the animator is not among them until asked by its name
        if (firstAnimation != null)
            firstAnimation.setAnimationSpeed(newSpeed);
    }


    public boolean animationChanged(){
        return animationChanged;
    }

    public boolean isFrameChanged(){
        if (currentAnimation == null)
            return false;

        return currentAnimation.isCurrentFrameChanged();
    }
}
