/**
 * The test kit of the games: MightyTest starts an engine as the game does (same plugins), without GL (headless) or in a
 * hidden window, driven frame by frame with a manual time. JUnit 5: @MightyEngineTest and @MightySceneTest.
 * Classpath only. Several engines run at once, on one thread or several: the headless tests may run in parallel, the
 * tests with a window run in series on the thread of GLFW.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.test;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
