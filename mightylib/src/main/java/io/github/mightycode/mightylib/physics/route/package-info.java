/**
 * Routes: a path through points (straight segments or a smooth curve) and a follower that moves along it at a speed,
 * with pauses at the points, acceleration and braking at the stops, and a mode at its end (back and forth, loop, once).
 * Pure logic in units of the game, without map, entity, physics or drawing: the game advances a follower and places
 * what it moves at its position.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.physics.route;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
