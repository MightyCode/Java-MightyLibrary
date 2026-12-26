/**
 * The options of the player (volumes, subtitles, difficulty...): a typed constant declared by a plugin
 * ({@link io.github.mightycode.mightylib.options.Option}, EngineRegistry.options), whose value belongs to each engine
 * ({@link io.github.mightycode.mightylib.options.EngineOptions}, Engine.options), kept in the folder of the player from
 * one run to the next, with an effect called at the start and at each change.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.options;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
