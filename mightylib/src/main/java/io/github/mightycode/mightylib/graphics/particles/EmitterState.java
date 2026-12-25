package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.FrameData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector4i;

import java.util.ArrayList;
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

    // The images a particle can show: the regions of its texture, or the frames of its clip; their sizes in pixels
    int imageCount = 1;
    float[] imageWidths = {1};
    float[] imageHeights = {1};
    // Without clip, each particle keeps the image drawn at its birth
    boolean playsClip;
    boolean clipLoops;
    // The end of each step of a turn of the clip, in seconds, and the frame it shows
    float[] stepEnds;
    int[] stepFrames;
    float playDuration;
    // What the images were computed from: the versions of the texture and of the set of animations
    int imageVersion = -1;
    // Changes with its description and with its images: what the drawing computed from them is computed again
    int revision;
    // Its pools, those of the streams included: the last one that leaves gives back what the drawing took
    int poolCount;
    // What the drawing keeps: its material, its texture, the texture coordinates of the images
    Object drawData;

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
        return emitter.whenFull() == EWhenFull.REPLACE_OLDEST ? emitter.capacity() * 2 : emitter.capacity();
    }

    TextureData texture() {
        return effect.data.texture(index);
    }

    AnimationSetData animationSet() {
        return effect.data.animationSet(index);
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
        stepEnds = null;
        stepFrames = null;

        AnimationSetData set = animationSet();
        AnimationClip clip = set != null && set.isLoaded() ? set.clip(image.clip()) : null;
        if (set != null && set.isLoaded() && clip == null)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "The emitter " + name + " of the particle effect '"
                    + effect.data.getDataName() + "': no clip " + image.clip() + " in the set of animations "
                    + image.animation() + ", its particles are plain squares");
        if (clip != null && clip.frameCount() > 0) {
            sizes(clip.frameCount());
            for (int i = 0; i < imageCount; ++i) {
                FrameData frame = clip.frame(i);
                Vector4i rectangle = frame.getFramePositionReference();
                imageWidths[i] = Math.max(1, rectangle.z);
                imageHeights[i] = Math.max(1, rectangle.w);
            }
            playsClip = true;
            clipLoops = clip.isLooping();
            stepEnds = new float[clip.turnLength()];
            stepFrames = new int[stepEnds.length];
            float end = 0;
            for (int i = 0; i < stepEnds.length; ++i) {
                stepFrames[i] = clip.turnFrame(i);
                end += clip.frame(stepFrames[i]).duration();
                stepEnds[i] = end;
            }
            playDuration = clip.playDuration();
        } else if (image.regionCount() > 0) {
            sizes(image.regionCount());
            for (int i = 0; i < imageCount; ++i) {
                imageWidths[i] = image.regionWidth(i);
                imageHeights[i] = image.regionHeight(i);
            }
        } else {
            sizes(1);
            TextureData texture = texture();
            boolean sized = image.texture() != null && texture != null && texture.isLoaded();
            imageWidths[0] = sized ? Math.max(1, texture.getWidth()) : 1;
            imageHeights[0] = sized ? Math.max(1, texture.getHeight()) : 1;
        }
        return true;
    }

    private void sizes(int count) {
        imageCount = count;
        if (imageWidths.length != count) {
            imageWidths = new float[count];
            imageHeights = new float[count];
        }
    }

    // The frame of the clip a particle of this age shows
    int clipFrame(float age) {
        float[] ends = stepEnds;
        float turn = ends[ends.length - 1];
        if (!clipLoops && age >= playDuration)
            return stepFrames[ends.length - 1];
        float time = turn > 0 ? age % turn : 0;
        int step = 0;
        while (step < ends.length - 1 && time >= ends[step])
            ++step;
        return stepFrames[step];
    }
}
