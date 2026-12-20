package io.github.mightycode.mightylib.graphics.renderer._2D.light.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;

/**
 * The lighting of a view as its draws see it: the light mode of a draw, and the values a lit program reads. Given to
 * the batch of the view (its runs are lit by the lighting of their view, whatever view is current when they are sent).
 * Main thread.
 */
public interface IViewLight {
    /**
     * The light mode (LightModes) of a draw of this reception through the camera of these matrices (compared by
     * identity with the camera of the lighting): NONE when the lighting is off or the surface of the view not bound.
     */
    int mode(ELightReception2D reception, ShaderValue projection, ShaderValue view);

    /** Before a lit draw (mode not NONE): the light image bound to its unit, its sampler and the ambient sent. */
    void send(Shader program);
}
