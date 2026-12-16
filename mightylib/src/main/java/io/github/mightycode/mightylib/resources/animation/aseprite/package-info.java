/**
 * Reading of the JSON exports of the Aseprite editor ({@code *.aseprite.json}) into sets of animations: tags as clips,
 * slices as the origin, points and boxes of the frames, user data of a layer as events. Registered by the engine with
 * the readers of the library.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.resources.animation.aseprite;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
