/**
 * Arcade 2D physics: axis-aligned boxes at integer positions in physics pixels, moved pixel by pixel against a grid
 * of tiles and against each other by a world that the game steps at a fixed time step, contacts read after each step.
 * The public API speaks in units of the game, converted to physics pixels by the pixels per unit of the world.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.physics.arcade;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
