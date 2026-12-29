package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;

// What the particles keep of an effect they played: the version of its resource they read, a state per emitter
final class EffectState {
    final ParticleEffectData data;
    ParticleEffect effect;
    int version;
    EmitterState[] emitters;
    // Changes at each new version: the streams then look for their emitters again
    int generation;
    boolean hasFrameSpace;
    // The name of an emitter that emits without end, null when a burst can play the effect
    String endless;
    boolean hasTimedEmitter;
    // An area that needs more particles than a pool can hold was told, for this version
    boolean overflowTold;

    EffectState(ParticleEffectData data) {
        this.data = data;
    }
}
