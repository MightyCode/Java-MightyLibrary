package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.Animator;

// The animation components the engine makes for the scripts (the declarable animation, the effects): drawn by a
// renderer of the textures in an engine with windows, the animator alone without window (no GL there)
public final class AnimationComponents {
    private AnimationComponents() {}

    // Main thread; the clip to play is chosen after
    public static AnimationComponent Make(Animator animator) {
        Engine engine = Engine.currentOrNull();
        if (engine == null || MainAccess.engine().isHeadless(engine))
            return new AnimationComponent(animator);

        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.init(animator);
        return new AnimationComponent(renderer);
    }
}
