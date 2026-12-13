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
    private String currentAnimationName;

    private boolean animationChanged;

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
    }


    public void clear(){
        animations.clear();
        currentAnimation = null;
        currentAnimationName = null;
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


    public void setCurrentAnimation(String name, boolean resetOldAnimation){
        Animation animation = animations.get(name);
        // A clip of the set of the animator, asked for the first time
        if (animation == null && set != null) {
            animation = newAnimation(set, name);
            animations.put(name, animation);
        }
        if (animation == null) {
            Logger.Error(Logger.CATEGORY_ENGINE, "No animation named " + name);
            return;
        }

        if (resetOldAnimation)
            currentAnimation.restart();

        currentAnimation = animation;
        currentAnimationName = name;
        animationChanged = true;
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
    public void setAllAnimationSpeed(float newSpeed){
        for (Animation animation : animations.values()){
            animation.setAnimationSpeed(newSpeed);
        }
        // The first clip of the set of the animator is not among them
        if (currentAnimation != null)
            currentAnimation.setAnimationSpeed(newSpeed);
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
