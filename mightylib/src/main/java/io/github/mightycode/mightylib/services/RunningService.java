package io.github.mightycode.mightylib.services;

import java.util.List;

/**
 * A service created by the engine, with the declaration it comes from (Engine.services, command services).
 */
public final class RunningService {
    private final ServiceDeclaration<?> declaration;
    private final IEngineService created;
    private final IEngineService service;
    private final List<ServiceWrapping<?>> wrappings;
    private final boolean fallback;

    RunningService(ServiceDeclaration<?> declaration, IEngineService created, IEngineService service,
                   List<ServiceWrapping<?>> wrappings, boolean fallback) {
        this.declaration = declaration;
        this.created = created;
        this.service = service;
        this.wrappings = List.copyOf(wrappings);
        this.fallback = fallback;
    }

    public ServiceDeclaration<?> declaration() { return declaration; }

    public ServiceKey<?> key() { return declaration.key(); }

    // What the engine and the game use: the outermost wrapper, or the service created
    public IEngineService service() { return service; }

    // The service made by its factory, inside its wrappers
    public IEngineService created() { return created; }

    // The wrappers around it, from the innermost to the outermost; those that failed or changed nothing are left out
    public List<ServiceWrapping<?>> wrappings() { return wrappings; }

    // Created by the fallback of the key, its factory having failed
    public boolean isFallback() { return fallback; }
}
