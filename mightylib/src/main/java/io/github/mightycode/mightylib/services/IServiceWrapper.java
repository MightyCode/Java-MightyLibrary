package io.github.mightycode.mightylib.services;

import io.github.mightycode.mightylib.main.Engine;

/**
 * Puts an object of the game around a service (EngineRegistry.services, wrap): called once while the engine starts, on
 * the main thread, just after the service is created. The engine then only knows what it returns, and calls its phases
 * alone: the wrapper passes them on to the service (update, lateUpdate, displayOverlay, overlayLayer, unload,
 * terminate), as well as every call it does not change.
 */
@FunctionalInterface
public interface IServiceWrapper<T extends IEngineService> {
    /**
     * @param service the service created, or what a previous plugin put around it
     * @return what the engine uses, the service itself to leave it as it is; {@code null} or an exception is a failure:
     * an ERROR line, and the service stays as it was
     */
    T wrap(Engine engine, T service);
}
