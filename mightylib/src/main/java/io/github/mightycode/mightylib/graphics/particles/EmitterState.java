package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.Durations;
import org.joml.Vector4i;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// What the particles keep of an emitter of an effect they played: its pools, its arrays to reuse, what is computed
// once from its description and from its images
final class EmitterState {
    final EffectState effect;
    String name;
    int index;
    ParticleEmitter emitter;
    // The emitter whose image it draws: itself, or the one it follows
    ParticleEmitter image;

    // The pools shared by every effect (those of a local stream are kept by it), and the last one found
    final List<ParticlePool> pools = new ArrayList<>();
    ParticlePool lastPool;
    // The arrays of the pools emptied, to reuse
    final List<ParticleBuffer> free = new ArrayList<>();

    boolean staticColor;
    boolean staticScale;
    // A behavior threw: no particle until the next version of the effect
    boolean failed;

    // The images a particle can show: the regions of its texture, or the frames of its clips one after the other;
    // their sizes in pixels, and their places in the texture (x, y, width, height), null for the whole of it
    int imageCount = 1;
    float[] imageWidths = {1};
    float[] imageHeights = {1};
    int[] imagePlaces;
    // Without clip, each particle keeps the image drawn at its birth
    boolean playsClip;
    // The clip of the emitter, then those the options of the effects played asked for: their order never changes, the
    // particles keep the index of theirs
    ClipSteps[] clips = {new ClipSteps(null)};
    // What the images were computed from: the versions of the texture and of the set of animations
    int imageVersion = -1;
    // Changes with its description and with its images: what the drawing computed from them is computed again
    int revision;
    // Its pools, those of the streams included: the last one that leaves gives back what the drawing took
    int poolCount;
    // What the drawing keeps: its material, its texture, the texture coordinates of the images
    Object drawData;

    // A clip as its particles read it
    static final class ClipSteps {
        // Null for the one of the emitter
        final String name;
        // Its first image among those of the emitter
        int firstImage;
        boolean loops;
        // The end of each step of a turn, in seconds, and the image it shows
        float[] stepEnds;
        int[] stepImages;
        float playDuration;

        ClipSteps(String name) {
            this.name = name;
        }

        void read(AnimationClip clip, int firstImage) {
            this.firstImage = firstImage;
            loops = clip.isLooping();
            stepEnds = new float[clip.turnLength()];
            stepImages = new int[stepEnds.length];
            float end = 0;
            for (int i = 0; i < stepEnds.length; ++i) {
                int frame = clip.turnFrame(i);
                stepImages[i] = firstImage + frame;
                end += clip.frame(frame).duration();
                stepEnds[i] = end;
            }
            playDuration = clip.playDuration();
        }

        // The image a particle of this age shows, to the rounding of the ticks (Durations)
        int image(float particleAge) {
            float age = particleAge + (float) Durations.ROUNDING;
            float[] ends = stepEnds;
            float turn = ends[ends.length - 1];
            if (!loops && age >= playDuration)
                return stepImages[ends.length - 1];
            float time = turn > 0 ? age % turn : 0;
            int step = 0;
            while (step < ends.length - 1 && time >= ends[step])
                ++step;
            return stepImages[step];
        }
    }

    EmitterState(EffectState effect) {
        this.effect = effect;
    }

    void describe(String name, int index, ParticleEmitter emitter, ParticleEmitter imageOf) {
        this.name = name;
        this.index = index;
        this.emitter = emitter;
        image = imageOf;
        staticColor = emitter.color().isConstant() && emitter.alpha().isConstant();
        staticScale = emitter.scale().isConstant();
        failed = false;
        imageVersion = -1;
        ++revision;
    }

    int places() {
        return places(emitter.capacity());
    }

    // The places of a pool of this capacity
    int places(int capacity) {
        return emitter.whenFull() == EWhenFull.REPLACE_OLDEST ? capacity * 2 : capacity;
    }

    TextureData texture() {
        return effect.data.texture(index);
    }

    AnimationSetData animationSet() {
        return effect.data.animationSet(index);
    }

    // Its set of animations is still read: neither its clips nor its texture are known, its particles are not drawn
    boolean isImageLoading() {
        AnimationSetData set = animationSet();
        return set != null && ResourcesAccess.resources().isAwaited(set);
    }

    // The versions of what the images are read from, -2 while nothing is loaded
    private int imagesVersion() {
        TextureData texture = texture();
        AnimationSetData set = animationSet();
        int version = 0;
        if (texture != null)
            version += texture.isLoaded() ? texture.getVersion() + 1 : 0;
        if (set != null)
            version += set.isLoaded() ? 31 * (set.getVersion() + 1) : 0;
        return version;
    }

    // Computes the images again when what they are read from changed; true when it did
    boolean readImages() {
        int version = imagesVersion();
        if (version == imageVersion)
            return false;
        imageVersion = version;
        ++revision;
        playsClip = false;
        imagePlaces = null;

        AnimationSetData set = animationSet();
        AnimationClip clip = set != null && set.isLoaded() ? set.clip(image.clip()) : null;
        if (set != null && set.isLoaded() && clip == null)
            warnNoClip(image.clip(), "its particles are plain squares");
        if (clip != null && clip.frameCount() > 0) {
            readClips(set, clip);
        } else if (image.regionCount() > 0) {
            sizes(image.regionCount());
            imagePlaces = new int[imageCount * 4];
            for (int i = 0; i < imageCount; ++i)
                place(i, image.regionX(i), image.regionY(i), image.regionWidth(i), image.regionHeight(i));
        } else {
            sizes(1);
            TextureData texture = texture();
            boolean sized = image.texture() != null && texture != null && texture.isLoaded();
            imageWidths[0] = sized ? Math.max(1, texture.getWidth()) : 1;
            imageHeights[0] = sized ? Math.max(1, texture.getHeight()) : 1;
        }
        return true;
    }

    // The frames of every clip its particles can play, one clip after the other
    private void readClips(AnimationSetData set, AnimationClip own) {
        AnimationClip[] read = new AnimationClip[clips.length];
        int count = 0;
        for (int i = 0; i < clips.length; ++i) {
            AnimationClip clip = clips[i].name == null ? own : set.clip(clips[i].name);
            // Left the set since it was asked for, or asked for before the set was loaded
            if (clip == null || clip.frameCount() == 0) {
                warnNoClip(clips[i].name, "its particles play the clip " + image.clip());
                clip = own;
            }
            read[i] = clip;
            clips[i].read(clip, count);
            count += clip.frameCount();
        }
        sizes(count);
        imagePlaces = new int[count * 4];
        int at = 0;
        for (AnimationClip clip : read) {
            for (int i = 0; i < clip.frameCount(); ++i) {
                Vector4i rectangle = clip.frame(i).getFramePositionReference();
                place(at++, rectangle.x, rectangle.y, rectangle.z, rectangle.w);
            }
        }
        playsClip = true;
    }

    private void warnNoClip(String clip, String instead) {
        Logger.Warn(Logger.CATEGORY_RESOURCES, "The emitter " + name + " of the particle effect '"
                + effect.data.getDataName() + "': no clip " + clip + " in the set of animations " + image.animation()
                + ", " + instead);
    }

    // The place of an image in the texture, in pixels
    private void place(int index, int x, int y, int width, int height) {
        imagePlaces[index * 4] = x;
        imagePlaces[index * 4 + 1] = y;
        imagePlaces[index * 4 + 2] = width;
        imagePlaces[index * 4 + 3] = height;
        imageWidths[index] = Math.max(1, width);
        imageHeights[index] = Math.max(1, height);
    }

    // Whether its particles can play the clip of the options of an effect; a set still loading is not known yet
    boolean canPlay(String clip) {
        if (image.animation() == null)
            return false;
        AnimationSetData set = animationSet();
        return set == null || !set.isLoaded() || set.clip(clip) != null;
    }

    // The index in clips of the clip of the options of an effect, added at its first use (its images are then computed
    // again); 0, its own, for null and for a clip its set has not
    int clipIndex(String clip) {
        if (clip == null || clip.equals(image.clip()))
            return 0;
        for (int i = 1; i < clips.length; ++i) {
            if (clip.equals(clips[i].name))
                return i;
        }
        if (!canPlay(clip))
            return 0;
        clips = Arrays.copyOf(clips, clips.length + 1);
        clips[clips.length - 1] = new ClipSteps(clip);
        imageVersion = -1;
        readImages();
        return clips.length - 1;
    }

    private void sizes(int count) {
        imageCount = count;
        if (imageWidths.length != count) {
            imageWidths = new float[count];
            imageHeights = new float[count];
        }
    }
}
