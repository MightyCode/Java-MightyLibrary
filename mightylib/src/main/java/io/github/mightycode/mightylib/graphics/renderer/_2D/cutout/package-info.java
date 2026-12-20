/**
 * The cutout image of a 2D view: the zones of a cutout set drawn once per frame at the pixels of the view, read by
 * the 2D shaders so that a draw is seen only outside the zones (a hollow wall) or only inside them (a bridge),
 * at the pixels the collisions and the shadows cut.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.graphics.renderer._2D.cutout;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
