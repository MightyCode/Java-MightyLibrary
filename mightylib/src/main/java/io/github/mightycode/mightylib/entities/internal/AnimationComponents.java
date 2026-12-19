package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scripting.ScriptException;

// The animation components the engine makes for the scripts (the declarable animation, the effects): drawn by a
// renderer of the textures in an engine with windows, the animator alone without window (no GL there)
public final class AnimationComponents {
    private AnimationComponents() {}

    // Main thread; the clip to play is chosen after
    public static AnimationComponent Make(Animator animator) {
        // Without engine the choice can't be made: a mistake of the caller, not a component silently without drawing
        if (MainAccess.engine().isHeadless(Engine.current()))
            return new AnimationComponent(animator);

        // Its renderer reads the camera of the view: a view without one (the engine itself, out of the code of a
        // scene) is a mistake of the script or of its caller, said as such
        IView view = Views.current();
        try {
            view.camera2D();
        } catch (IllegalStateException e) {
            throw new ScriptException("animation: an animated entity needs the 2D camera of a view: make it in the "
                    + "code of a launched scene, not out of it (" + e.getMessage() + ")");
        }
        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.init(animator);
        return new AnimationComponent(renderer);
    }
}
