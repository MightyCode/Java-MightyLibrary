/**
 * Entities: the things of a game (player, lever, door, enemy) in a flat list of an {@link
 * io.github.mightycode.mightylib.entities.EntityWorld}, updated in their order of addition, drawn by layer and depth,
 * extended by inheritance and by light components, one carrying another, created from the objects of a map by
 * factories registered by class name, linked by signals, with a persistent state kept by map and saved by the game.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.entities;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
