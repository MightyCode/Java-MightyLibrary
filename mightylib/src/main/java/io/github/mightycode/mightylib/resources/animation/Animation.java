package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.joml.Vector4i;

import java.util.Objects;

/**
 * Plays a clip of a set of animations: steps through its frames with the time and a speed, and gives the current
 * frame. Shows the fallback clip until its set is loaded (or when the set has no clip of that name); a hot reload of
 * the set keeps the clip by name and the current frame (bounded by the new count).
 */
public final class Animation {
    private AnimationSetData set;
    // Null: the first clip of the set
    private String clipName;

    private float elapsedTime;
    private float speed;

    private int lastFrame;
    private int currentFrame;
    private boolean animationFinished;

    // The set and its version given by the last clip() call, and the clip played
    private AnimationSetData usedSet;
    private int usedVersion = -1;
    private AnimationClip clip;
    // The set of the clip played: the fallback one for a clip unknown to its set
    private AnimationSetData playedSet;

    // Where the set and its texture are read, and their fallbacks
    private final Resources resources;

    // Reads the resources of the engine of the current view (the usual case)
    public Animation(){
        this(Views.engine().resources());
    }

    // Reads the given resources: an animation outside of an engine (tests, tools)
    public Animation(Resources resources){
        this.resources = Objects.requireNonNull(resources, "resources");
        this.speed = 1f;

        restart();
    }

    /**
     * Plays the clip of this name of the set, from its start.
     * @param set       null (unknown name): the fallback clip
     * @param clipName  null: the first clip of the set
     */
    public void init(AnimationSetData set, String clipName){
        this.set = set;
        this.clipName = clipName;
        usedSet = null;
        usedVersion = -1;
        // The clip usable now: the first update does not restart it again (a frame change seen twice)
        clip();

        restart();
    }

    // The clip if its set is loaded, otherwise the fallback one (failed or still loading); restarted when the set
    // usable changes, kept by name with its frame when the same set is reloaded
    private AnimationClip clip() {
        AnimationSetData usable = resources.usable(AnimationSetData.class, set);
        if (usable == usedSet && usable.getVersion() == usedVersion)
            return clip;

        boolean reload = usable == usedSet && clip != null;
        usedSet = usable;
        usedVersion = usable.getVersion();
        AnimationClip found = clipName == null || resources.isFallback(usable) ? usable.clip(0)
                : usable.clip(clipName);
        playedSet = usable;
        if (found == null) {
            Logger.Error(Logger.CATEGORY_ENGINE, "No clip " + clipName + " in the set of animations "
                    + usable.getDataName() + ": the fallback is played");
            playedSet = resources.getFallback(AnimationSetData.class);
            found = playedSet.clip(0);
            reload = false;
        }

        AnimationClip previous = clip;
        clip = found;
        if (reload && previous != null && previous.name().equals(found.name())) {
            if (currentFrame >= found.frameCount())
                currentFrame = found.frameCount() - 1;
            if (elapsedTime >= found.frame(currentFrame).duration())
                elapsedTime = 0;
        } else {
            restart();
        }

        return clip;
    }

    private TextureData texture() {
        TextureData texture = resources.getResourceOrFallback(TextureData.class, set().textureName());
        return resources.usable(TextureData.class, texture);
    }


    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /**
     * Moves by this time in seconds (times the speed), over as many frames as it covers. The set that became usable
     * since the last call (loaded, or failed to the fallback) restarts the animation first.
     */
    public void update(float seconds){
        AnimationClip played = clip();
        if (!animationFinished)
            elapsedTime += seconds * speed;

        // The frame times are > 0 (refused at loading otherwise): the loop ends
        while (!animationFinished && elapsedTime >= played.frame(currentFrame).duration()) {
            elapsedTime -= played.frame(currentFrame).duration();

            if (currentFrame + 1 < played.frameCount()) {
                ++currentFrame;
            } else {
                // The time past the end goes on in the next loop
                if (played.isLooping())
                    currentFrame = 0;
                else
                    animationFinished = true;
            }
        }
    }

    public void lateUpdate(){
        lastFrame = currentFrame;
    }

    public void restart(){
        elapsedTime = 0;
        animationFinished = false;
        currentFrame = 0;
        lastFrame = -1;
    }


    public boolean isCurrentFrameChanged(){ return lastFrame != currentFrame; }


    public boolean isAnimationFinished(){
        return animationFinished;
    }


    public void setAnimationSpeed(float newSpeed){
        speed = newSpeed;
    }
    public float getAnimationSpeed(){
        return speed;
    }


    /** The set of the clip played: the fallback one while the set is not loaded or has no clip of the name. */
    public AnimationSetData set(){
        clip();
        return playedSet;
    }

    /** The clip played: the fallback one while the set is not loaded or has no clip of the name. */
    public AnimationClip clipPlayed(){
        return clip();
    }

    /** The name of the clip asked (null: the first of the set), whatever is played. */
    public String clipName(){
        return clipName;
    }

    /** The current frame of the clip played. */
    public FrameData currentFrameData(){
        return clip().frame(currentFrame);
    }


    public Vector4f currentTexturePosition() {
        return currentTexturePosition(new Vector4f());
    }

    // Texture coordinates of the current frame (left, right, top, bottom) written in out, without allocation
    public Vector4f currentTexturePosition(Vector4f out) {
        FrameData data = currentFrameData();
        TextureData texture = texture();

        return FrameTexturePosition(data.getFramePositionReference(), texture.getWidth(), texture.getHeight(), out);
    }

    /**
     * Texture coordinates of the edges of a frame (x, y, width, height in pixels) of a sheet of the given size: left,
     * right, top, bottom in out. The frames of a sheet touch each other: the renderer reads only inside them (its
     * region of the texture, utils/textureRegion.glsl), never a texel of a neighbor frame.
     */
    static Vector4f FrameTexturePosition(Vector4i frame, int sheetWidth, int sheetHeight, Vector4f out) {
        float width = sheetWidth, height = sheetHeight;

        return out.set(frame.x / width, (frame.x + frame.z) / width, frame.y / height, (frame.y + frame.w) / height);
    }


    public Vector2i currentOrigin() {
        return currentOrigin(false, false);
    }

    public Vector2i currentOrigin(boolean horizontalFlip, boolean verticalFlip){
        return currentOrigin(horizontalFlip, verticalFlip, new Vector2i());
    }

    // The origin of the current frame (pixels from its top left corner), mirrored inside the frame by the flips,
    // written in out
    public Vector2i currentOrigin(boolean horizontalFlip, boolean verticalFlip, Vector2i out){
        FrameData data = currentFrameData();
        Vector2i origin = data.getOriginReference();

        return out.set(horizontalFlip ? data.width() - origin.x : origin.x,
                verticalFlip ? data.height() - origin.y : origin.y);
    }


    public Vector2i getFrameSize(){
        return getFrameSize(new Vector2i());
    }

    // Width and height in pixels of the current frame, written in out
    public Vector2i getFrameSize(Vector2i out){
        FrameData data = currentFrameData();
        return out.set(data.width(), data.height());
    }

    public int getCurrentFrame() {
        return currentFrame;
    }

    /**
     * Makes this frame (from 0) the current one, from its start: seen as a frame change by the next update of the
     * renderer (isCurrentFrameChanged). The frame of the clip played: while the set is loading, that of the fallback,
     * and the animation restarts once loaded.
     * @throws IndexOutOfBoundsException when the clip has no such frame
     */
    public void setFrame(int frame) {
        int count = clip().frameCount();
        if (frame < 0 || frame >= count)
            throw new IndexOutOfBoundsException("Frame " + frame + " of an animation of " + count + " frames");

        currentFrame = frame;
        elapsedTime = 0;
        animationFinished = false;
    }
}
