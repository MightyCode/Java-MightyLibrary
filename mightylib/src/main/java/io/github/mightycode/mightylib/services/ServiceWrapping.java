package io.github.mightycode.mightylib.services;

import io.github.mightycode.mightylib.main.Engine;

import java.util.Objects;

/** A wrapper of a service as a plugin registered it (EngineRegistry.services, wrap). */
public final class ServiceWrapping<T extends IEngineService> {
    private final ServiceKey<T> key;
    private final IServiceWrapper<T> wrapper;
    private final String plugin;

    // Created by the registry (ServicesSection)
    public ServiceWrapping(ServiceKey<T> key, IServiceWrapper<T> wrapper, String plugin) {
        this.key = Objects.requireNonNull(key, "key");
        this.wrapper = Objects.requireNonNull(wrapper, "wrapper");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    IEngineService apply(Engine engine, IEngineService service) {
        return wrapper.wrap(engine, key.type().cast(service));
    }

    public ServiceKey<T> key() { return key; }

    public IServiceWrapper<T> wrapper() { return wrapper; }

    // The namespace of the plugin that registered it
    public String plugin() { return plugin; }

    @Override
    public String toString() {
        return "wrapper of the service " + key + " (plugin " + plugin + ")";
    }
}
