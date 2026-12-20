/**
 * Cutout zones: shapes in whole physics pixels (a circle, a rectangle, or one of the game) that remove the same
 * pixels of a layer from the collisions of the arcade grid, from the 2D shadows and from the drawing, or keep only
 * those pixels. The three systems read the same rows of pixels of each zone.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.physics.cutout;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
