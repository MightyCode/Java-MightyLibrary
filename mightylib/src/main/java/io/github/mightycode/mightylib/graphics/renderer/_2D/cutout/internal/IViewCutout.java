package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.graphics.shader.Shader;

/**
 * The cutout image of a view as its draws see it. Given to the batch of the view, read when a run is sent. Main
 * thread.
 */
public interface IViewCutout {
    /** Whether the image is read now: alive and the surface of the view bound. */
    boolean isReadable();

    /** Before a cut draw (mode not NONE): the image bound to its unit and its sampler sent. */
    void send(Shader program);
}
