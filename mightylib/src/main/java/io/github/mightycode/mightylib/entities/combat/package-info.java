/**
 * Combat between entities: the {@link io.github.mightycode.mightylib.entities.combat.Hitbox} of an attacker hits the
 * {@link io.github.mightycode.mightylib.entities.combat.Hurtbox} of a target once per activation, filtered by the
 * categories of collision, with a knockback and an invincibility; the game gives the meaning of the damage. Resolved
 * by the {@link io.github.mightycode.mightylib.entities.combat.EntityCombat} of each world.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.entities.combat;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
