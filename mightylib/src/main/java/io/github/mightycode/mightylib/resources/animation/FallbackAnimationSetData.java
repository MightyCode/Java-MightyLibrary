package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.FallbackTextureData;
import io.github.mightycode.mightylib.resources.texture.TextureData;

import java.util.List;

/**
 * Fallback of the sets of animations, created by the code: one clip {@value #CLIP} of one frame showing the whole
 * fallback texture. Played in place of a set that failed, is still loading or has an unknown name, and of a clip
 * unknown to its set.
 */
public final class FallbackAnimationSetData extends AnimationSetData {
    /** The name of its clip. */
    public static final String CLIP = "fallback";

    public FallbackAnimationSetData(Resources resources) {
        super(Resources.FALLBACK_NAME, null);
        // The fallback texture: a dependency, so this set is loaded after it
        addDependency(resources.getFallback(TextureData.class));
    }

    @Override
    protected boolean internLoad() {
        AnimationClip clip = AnimationClip.builder(CLIP)
                .frame(0, 0, FallbackTextureData.SIZE, FallbackTextureData.SIZE, 1f)
                .build();
        setContent(Resources.FALLBACK_NAME, List.of(clip));

        return super.internLoad();
    }
}
