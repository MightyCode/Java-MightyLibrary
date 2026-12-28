package io.github.mightycode.mightylib.main;

/**
 * Tells the player that the game failed, in place of the message box of the engine (EngineConfig.setFailureHandler).
 */
@FunctionalInterface
public interface IFailureHandler {
    /**
     * Called by {@link MainLoop#run} on its thread, once every engine of its loop is stopped: no window is left, nor
     * engine, resource or OpenGL. MainLoop.run returns after it.
     */
    void failed(EngineFailure failure);
}
