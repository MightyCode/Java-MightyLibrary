package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import org.joml.Vector4i;

import java.util.Objects;

// What the drawing keeps of an emitter while it has particles: its material (program, texture, blend) and the
// texture coordinates of its images, computed once and again when what they are read from changes
final class ParticleDraw {
    private static final int WHOLE_LEFT = Float.floatToRawIntBits(0);
    private static final int WHOLE_RIGHT = Float.floatToRawIntBits(1);

    final Material material = new Material(EngineResources.PARTICLE_2D);
    // Left, right, top, bottom of each image, as the bits of floats
    int[] regions = new int[4];
    private String textureName;
    private int revision = -1;
    private int textureWidth = -1;
    private int textureHeight = -1;

    ParticleDraw() {
        // Released when the last particles of its emitter leave
        material.retain();
    }

    // Called before each draw: cheap when nothing changed
    void refresh(EmitterState state) {
        if (revision != state.revision) {
            ParticleEmitter emitter = state.emitter;
            material.setBlendMode(emitter.blend());
            AnimationSetData set = state.animationSet();
            String name = null;
            if (emitter.texture() != null && state.texture() != null)
                name = emitter.texture();
            else if (set != null && set.isLoaded())
                name = set.textureName();
            if (!Objects.equals(name, textureName)) {
                textureName = name;
                if (name != null)
                    material.setMainTexture(name);
                else
                    material.setMainTexture((IRenderTextureBindable) null);
            }
            textureWidth = -1;
        }
        IRenderTextureBindable texture = material.getMainTexture();
        int width = texture != null ? texture.getWidth() : 0;
        int height = texture != null ? texture.getHeight() : 0;
        // The size of the texture changes when it ends loading, or is read again
        if (revision == state.revision && width == textureWidth && height == textureHeight)
            return;
        revision = state.revision;
        textureWidth = width;
        textureHeight = height;

        int count = state.imageCount;
        if (regions.length != count * 4)
            regions = new int[count * 4];
        ParticleEmitter emitter = state.emitter;
        AnimationSetData set = state.animationSet();
        AnimationClip clip = state.playsClip && set != null && set.isLoaded() ? set.clip(emitter.clip()) : null;
        boolean cut = texture != null && width > 0 && height > 0
                && (clip != null ? clip.frameCount() == count : emitter.regionCount() == count);
        for (int i = 0; i < count; ++i) {
            int at = i * 4;
            if (!cut) {
                regions[at] = WHOLE_LEFT;
                regions[at + 1] = WHOLE_RIGHT;
                regions[at + 2] = WHOLE_LEFT;
                regions[at + 3] = WHOLE_RIGHT;
                continue;
            }
            int x;
            int y;
            int regionWidth;
            int regionHeight;
            if (clip != null) {
                Vector4i frame = clip.frame(i).getFramePositionReference();
                x = frame.x;
                y = frame.y;
                regionWidth = frame.z;
                regionHeight = frame.w;
            } else {
                x = emitter.regionX(i);
                y = emitter.regionY(i);
                regionWidth = emitter.regionWidth(i);
                regionHeight = emitter.regionHeight(i);
            }
            regions[at] = Float.floatToRawIntBits(x / (float) width);
            regions[at + 1] = Float.floatToRawIntBits((x + regionWidth) / (float) width);
            regions[at + 2] = Float.floatToRawIntBits(y / (float) height);
            regions[at + 3] = Float.floatToRawIntBits((y + regionHeight) / (float) height);
        }
    }
}
