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

    /**
     * The mode the program of a draw of this mode reads: FULL for AMBIENT while the ambient light is an image (a zone
     * of ambient light in the view), the mode itself otherwise.
     */
    int shaderMode(int mode);

    /**
     * Before a lit draw of this mode (of {@link #mode}, not NONE): the light image, or the image of the ambient light
     * when its program reads it ({@link #shaderMode}), bound to its unit, its sampler and the ambient sent.
     */
    void send(Shader program, int mode);
}
