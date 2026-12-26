package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;
import org.joml.Vector2i;
import org.joml.Vector4f;
import org.joml.Vector4i;

import java.util.Objects;

/**
 * Plays a clip of a set of animations: steps through its frames in the direction of the clip, for its turns (or in a
 * loop), with the time, a speed and a time scale ({@link #playFor}), and gives the current frame; the events of the
 * frames entered and the end go to a listener ({@link IAnimationListener}), during {@link #update}. Shows the
 * fallback clip until its set is loaded (or when the set has no clip of that name); a hot reload of the set keeps the
 * clip by name and the current frame (bounded by the new count). No allocation while it plays.
 */
public final class Animation {
    private AnimationSetData set;
    // Null: the first clip of the set
    private String clipName;

    // Seconds of the clip spent in the current step; a little under 0 when the step was entered at the rounding of the
    // ticks before its start (Durations): the frame shown is always that of the time reached, plus this rounding. A
    // double: the sums of a float are out of this rounding after some thousands of ticks
    private double elapsedTime;
    private float speed;
    private float timeScale;

    // The turn (0 for a clip that loops) and the step in the turn of the frame shown
    private int turn;
    private int step;
    private int lastFrame;
    private int currentFrame;
    private boolean animationFinished;
    // Finished by going back: at the start of the first frame (a negative speed), otherwise at the end of the last one
    private boolean finishedAtStart;
    // The current frame is entered but its events are not sent yet: the next update sends them
    private boolean entryPending;
    // The frame shown once the set is loaded (show while it loads), NO_POSE if none, AT_END for a play backwards from
    // the end (startAtEnd while it loads)
    private static final int NO_POSE = -2;
    private static final int AT_END = -3;
    private int pendingPose = NO_POSE;

    private IAnimationListener listener;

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
        this.timeScale = 1f;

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
        clip = null;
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
            // The same place in the new version, bounded by its turns and steps
            if (step >= found.turnLength())
                step = found.turnLength() - 1;
            if (!found.isLooping() && turn >= found.repeat())
                turn = found.repeat() - 1;
            if (found.isLooping())
                turn = 0;
            currentFrame = found.turnFrame(step);
            if (elapsedTime >= found.frame(currentFrame).duration())
                elapsedTime = 0;
        } else {
            rewind();
            if (pendingPose != NO_POSE && !isSetLoading()) {
                int pose = pendingPose;
                pendingPose = NO_POSE;
                if (playedSet == set) {
                    if (pose == AT_END)
                        placeAtEnd(found);
                    else
                        applyPose(found, pose);
                }
            }
        }

        return clip;
    }

    /** The set is still read: its clips are not known, the fallback is played meanwhile, and not drawn. */
    public boolean isSetLoading() {
        return set != null && !set.isLoaded() && !set.hasFailed();
    }

    /**
     * Shows this frame of the clip, posed: no event, no end, the play goes on from there (a clip that does not loop
     * shown at its last frame is finished). While the set is loading, the pose waits for it (the fallback shown
     * meanwhile); a frame the loaded clip has not is then an ERROR, the clip started from its start.
     * @param frame the index of the frame in the clip, -1 for the last one of a turn (the end of a clip that ends)
     * @throws IndexOutOfBoundsException when the clip, loaded, has no such frame
     */
    public void show(int frame) {
        if (frame < -1)
            throw new IndexOutOfBoundsException("Frame " + frame + " of an animation (-1 for the last one)");
        if (isSetLoading()) {
            pendingPose = frame;
            entryPending = false;
            return;
        }

        pendingPose = NO_POSE;
        AnimationClip played = clip();
        if (frame >= played.frameCount())
            throw new IndexOutOfBoundsException("Frame " + frame + " of an animation of " + played.frameCount()
                    + " frames");
        applyPose(played, frame);
    }

    // Posed at the frame (in bounds, -1: the last one), no event; from a fresh play of the clip (its first turn, its
    // own speed): nothing kept of the play before (a turn already played, the time of a playFor)
    private void applyPose(AnimationClip played, int frame) {
        if (frame >= played.frameCount()) {
            Logger.Error(Logger.CATEGORY_ENGINE, "No frame " + frame + " in the clip " + played.name() + " of "
                    + played.frameCount() + " frames: shown from its start");
            return;
        }
        rewind();
        timeScale = 1f;
        if (frame == -1 && !played.isLooping()) {
            entryPending = false;
            moveTo(played, played.playDuration(), true);
        } else {
            setFrame(frame == -1 ? played.turnFrame(played.turnLength() - 1) : frame, false);
        }
    }

    private TextureData texture() {
        TextureData texture = resources.getResourceOrFallback(TextureData.class, set().textureName());
        return resources.usable(TextureData.class, texture);
    }

    /** Image pixels per world unit of the texture of the set (TextureData.getPixelsPerUnit), 0 when it declares none. */
    public float texturePixelsPerUnit() {
        return texture().getPixelsPerUnit();
    }


    /** Told of the events and the end of the clips played (null: nobody). */
    public void setListener(IAnimationListener listener){
        this.listener = listener;
    }

    public IAnimationListener getListener(){
        return listener;
    }


    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /**
     * Moves by this time in seconds (times the speed and the time scale), over as many frames as it covers: the
     * events of the first frame after a start, then of each frame entered, in order, then the end. A negative speed
     * goes back from the current point: a clip that loops from its first frame to its last one, a clip that ends
     * stops at the start of its first frame (the end then); a clip finished at one end goes on when the time goes the
     * other way. The set that became usable since the last call (loaded, or failed to the fallback) restarts the
     * animation first.
     */
    public void update(float seconds){
        AnimationClip played = clip();
        sendPendingEntry(played);
        float rate = speed * timeScale;
        float clipSeconds = seconds * rate;
        if (clipSeconds < 0) {
            if (!animationFinished || !finishedAtStart)
                retreat(played, -clipSeconds, Rounding(rate));
        } else if (clipSeconds > 0 && (!animationFinished || finishedAtStart)) {
            advance(played, clipSeconds, Rounding(rate));
        }
    }

    // The rounding of the ticks in seconds of the clip: a clip slowed down makes ticks as short
    private static float Rounding(float rate) {
        return (float) Durations.ROUNDING * Math.min(1f, Math.abs(rate));
    }

    private void sendPendingEntry(AnimationClip played) {
        if (entryPending) {
            entryPending = false;
            sendEvents(played);
        }
    }

    // Moves by this time of the clip, a frame being over when only the rounding is left of it; the frame times are > 0
    // (refused at loading otherwise): the loop ends
    private void advance(AnimationClip played, float clipSeconds, float rounding) {
        if (animationFinished && finishedAtStart)
            animationFinished = false;
        elapsedTime += clipSeconds;
        int stepCount = played.stepCount();
        int length = played.turnLength();
        while (!animationFinished && played.frame(currentFrame).duration() - elapsedTime <= rounding) {
            if (stepCount >= 0 && turn * length + step + 1 >= stepCount) {
                // The end: kept on the last frame, at its end
                elapsedTime = played.frame(currentFrame).duration();
                animationFinished = true;
                finishedAtStart = false;
                sendEnd();
                return;
            }

            // The time past the end of a frame goes on in the next one
            elapsedTime -= played.frame(currentFrame).duration();
            if (++step == length) {
                step = 0;
                if (stepCount >= 0)
                    ++turn;
            }
            currentFrame = played.turnFrame(step);
            sendEvents(played);
        }
    }

    // Moves back by this time of the clip (> 0): the frames entered going back send their events, in that order; a
    // clip that ends stops at the start of its first frame (reached, to the rounding: the end, as the end of the last
    // frame)
    private void retreat(AnimationClip played, float clipSeconds, float rounding) {
        animationFinished = false;
        elapsedTime -= clipSeconds;
        int length = played.turnLength();
        boolean looping = played.stepCount() < 0;
        while (elapsedTime <= rounding) {
            if (!looping && turn == 0 && step == 0) {
                // The start: the end of a play backwards
                elapsedTime = 0;
                animationFinished = true;
                finishedAtStart = true;
                sendEnd();
                return;
            }
            // At the start of a frame, that frame is still the one shown, as going forwards
            if (elapsedTime >= -rounding)
                return;

            // The time before the start of a frame goes on from the end of the previous one
            if (--step < 0) {
                step = length - 1;
                if (!looping)
                    --turn;
            }
            currentFrame = played.turnFrame(step);
            elapsedTime += played.frame(currentFrame).duration();
            sendEvents(played);
        }
    }

    private void sendEvents(AnimationClip played) {
        FrameData frame = played.frame(currentFrame);
        if (frame.eventCount() > 0 && Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_ENGINE)) {
            for (int i = 0; i < frame.eventCount(); ++i)
                Logger.Debug(Logger.CATEGORY_ENGINE, "Animation " + played.name() + " frame " + currentFrame
                        + ": event " + frame.event(i));
        }
        if (listener == null)
            return;

        for (int i = 0; i < frame.eventCount(); ++i) {
            try {
                listener.onAnimationEvent(this, frame.event(i), currentFrame);
            } catch (RuntimeException e) {
                Logger.Error(Logger.CATEGORY_ENGINE, "The listener of the animation " + played.name()
                        + " threw on the event " + frame.event(i) + ": the animation goes on", e);
            }
        }
    }

    private void sendEnd() {
        if (listener == null)
            return;

        try {
            listener.onAnimationEnd(this);
        } catch (RuntimeException e) {
            Logger.Error(Logger.CATEGORY_ENGINE, "The listener of the animation " + clip.name()
                    + " threw at its end: the animation goes on", e);
        }
    }

    public void lateUpdate(){
        lastFrame = currentFrame;
    }

    /**
     * Back to the start of the clip: its first frame, entered again (its events sent by the next update). A pose that
     * waits for the set ({@link #show}) is dropped.
     */
    public void restart(){
        pendingPose = NO_POSE;
        rewind();
    }

    // Back to the end of the clip, its last frame entered again (its events sent by the next update), not finished: a
    // play backwards from there (a state of negative speed); while the set is loading, again once it is loaded
    void startAtEnd(){
        AnimationClip played = clip();
        pendingPose = isSetLoading() ? AT_END : NO_POSE;
        placeAtEnd(played);
    }

    private void placeAtEnd(AnimationClip played) {
        rewind();
        if (played.isLooping()) {
            step = played.turnLength() - 1;
            currentFrame = played.turnFrame(step);
            elapsedTime = played.frame(currentFrame).duration();
        } else {
            moveTo(played, played.playDuration(), true);
            animationFinished = false;
        }
    }

    private void rewind(){
        elapsedTime = 0;
        animationFinished = false;
        finishedAtStart = false;
        turn = 0;
        step = 0;
        currentFrame = clip == null ? 0 : clip.turnFrame(0);
        lastFrame = -1;
        entryPending = true;
    }


    public boolean isCurrentFrameChanged(){ return lastFrame != currentFrame; }


    /**
     * True once the last turn of a clip that does not loop is over, or its start reached by a negative speed (never
     * for a clip that loops).
     */
    public boolean isAnimationFinished(){
        return animationFinished;
    }


    /**
     * Multiplies the time, apart from the time scale of {@link #playFor}; 1 by default. A negative speed plays
     * backwards from the current point ({@link #update(float)}).
     * @throws IllegalArgumentException if not a number or infinite
     */
    public void setAnimationSpeed(float newSpeed){
        CheckSpeed(newSpeed, "The speed of an animation");

        speed = newSpeed;
    }
    public float getAnimationSpeed(){
        return speed;
    }

    // A speed of an animation, a state or an animator: any finite number, negative ones backwards
    static void CheckSpeed(float speed, String what) {
        if (Float.isNaN(speed) || Float.isInfinite(speed))
            throw new IllegalArgumentException(what + " is a finite number, got " + speed);
    }

    /**
     * Restarts the clip with a time scale that makes its play last this time at speed 1: its turns, or one turn of a
     * clip that loops ({@link AnimationClip#playDuration()}). The scale stays until the next playFor or
     * {@link #setTimeScale}.
     * @throws IllegalArgumentException if the seconds are not &gt; 0
     */
    public void playFor(float seconds){
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("An animation plays for more than 0 s, got " + seconds);

        restart();
        timeScale = clip().playDuration() / seconds;
    }

    /**
     * Multiplies the time with the speed (set by {@link #playFor}); 1 by default.
     * @throws IllegalArgumentException if negative or not a number
     */
    public void setTimeScale(float scale){
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("The time scale of an animation is 0 or more, got " + scale);

        timeScale = scale;
    }

    public float getTimeScale(){
        return timeScale;
    }


    /**
     * Where the play is, from 0 (start) to 1 (end), by the durations of the frames: the turns of a clip that ends,
     * the current turn of a clip that loops.
     */
    public float progress(){
        AnimationClip played = clip();
        double time = (double) turn * played.turnDuration() + played.turnStart(step) + elapsedTime;
        return (float) Math.max(0.0, Math.min(1.0, time / played.playDuration()));
    }

    /** {@link #setProgress(float, boolean)} without events. */
    public void setProgress(float progress){
        setProgress(progress, false);
    }

    /**
     * Moves to this point of the play (0 to 1, bounded), by the durations of the frames: the turns of a clip that
     * ends, one turn of a clip that loops. With events, the frames entered from the current point to this one send
     * theirs (and the end), as by an update; never when going back. Seen as a frame change when the frame changes.
     */
    public void setProgress(float progress, boolean events){
        AnimationClip played = clip();
        float bounded = Math.max(0f, Math.min(1f, progress));
        if (events)
            sendPendingEntry(played);
        else
            entryPending = false;

        double target = (double) bounded * played.playDuration();
        double current = (double) turn * played.turnDuration() + played.turnStart(step) + elapsedTime;
        if (events && target > current && !animationFinished) {
            advance(played, (float) (target - current), (float) Durations.ROUNDING);
            return;
        }

        moveTo(played, target, bounded >= 1f);
    }

    // Directly to this time of the play, no event
    private void moveTo(AnimationClip played, double time, boolean end) {
        int length = played.turnLength();
        if (end && !played.isLooping()) {
            int last = played.stepCount() - 1;
            turn = last / length;
            step = last % length;
            currentFrame = played.turnFrame(step);
            elapsedTime = played.frame(currentFrame).duration();
            animationFinished = true;
            finishedAtStart = false;
            return;
        }

        double turnDuration = played.turnDuration();
        // To the rounding, as an update: the progress read on a frame shows that frame again
        double turnsBefore = Math.floor((time + Durations.ROUNDING) / turnDuration);
        int newTurn = (int) turnsBefore;
        if (played.isLooping())
            newTurn = 0;
        else
            newTurn = Math.max(0, Math.min(newTurn, (played.stepCount() - 1) / length));
        double inTurn = time - (played.isLooping() ? turnsBefore : newTurn) * turnDuration;
        int newStep = 0;
        while (newStep + 1 < length && played.turnStart(newStep + 1) <= inTurn + Durations.ROUNDING)
            ++newStep;

        turn = newTurn;
        step = newStep;
        currentFrame = played.turnFrame(step);
        elapsedTime = Math.max(0.0, inTurn - played.turnStart(step));
        animationFinished = false;
    }


    /** The set asked, loaded or not; null for an unknown name. */
    public AnimationSetData requestedSet() {
        return set;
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

    /** The turn being played, from 0 (always 0 for a clip that loops). */
    public int getTurn(){
        return turn;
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

    /** The index of the current frame in its clip. */
    public int getCurrentFrame() {
        return currentFrame;
    }

    /** {@link #setFrame(int, boolean)} without events. */
    public void setFrame(int frame) {
        setFrame(frame, false);
    }

    /**
     * Makes this frame (from 0) the current one, from its start, at its first step of the current turn: seen as a
     * frame change by the next update of the renderer (isCurrentFrameChanged). With events, the frame sends its own
     * (as entered). The frame of the clip played: while the set is loading, that of the fallback, and the animation
     * restarts once loaded.
     * @throws IndexOutOfBoundsException when the clip has no such frame
     */
    public void setFrame(int frame, boolean events) {
        AnimationClip played = clip();
        int count = played.frameCount();
        if (frame < 0 || frame >= count)
            throw new IndexOutOfBoundsException("Frame " + frame + " of an animation of " + count + " frames");

        entryPending = false;
        int newStep = 0;
        while (played.turnFrame(newStep) != frame)
            ++newStep;
        step = newStep;
        // Past the turns (the frame back to the start of a ping-pong): in the last turn
        if (played.stepCount() >= 0 && turn * played.turnLength() + step >= played.stepCount())
            turn = played.repeat() - 1;
        currentFrame = frame;
        elapsedTime = 0;
        animationFinished = false;
        if (events)
            sendEvents(played);
    }
}
