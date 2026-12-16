/**
 * Scripts: files of a script language loaded as resources and run by the script service of the engine ({@link
 * io.github.mightycode.mightylib.scripting.IScriptService}, {@code Engine.scripting()}). Nothing here names the
 * language: the service of the engine runs Lua 5.4, a game may register another one. A script only reaches what the
 * engine and the game registered for it; every use of the service is on the main thread of its engine.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.scripting;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
