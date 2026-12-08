/**
 * Values of a game tuned while it runs, without compiling again (speeds, gravity, switches, counts...): a typed handle
 * declared in one line ({@code static final FloatTweak SPEED = Tweaks.floatValue("game:player.speed", 15f)}), read by
 * {@code get()}. The default stays in the code; a value changed is kept by each engine (the engine of the thread reads
 * its own, without engine the default is read), changed by the command {@code tweak} in debug mode or by the code.
 * An object alive declares its own values in a named group ({@link io.github.mightycode.mightylib.tweaks.TweakGroup}).
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.tweaks;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
