package io.github.mightycode.mightylib.resources;

import org.apiguardian.api.API;

import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Reads the files of one format into a data of one type (a tile map of the engine, of Tiled...). The loader of the
 * type finds the files of every extension that has a reader and gives each file to the reader of its extension.
 * Registered by a plugin (EngineRegistry.resources().reader), one reader per type and extension.
 *
 * @param <T> the type of data it fills
 */
@API(status = EXPERIMENTAL)
public interface IResourceReader<T extends DataType> {
    // The type of data it fills
    Class<T> type();

    // The extensions of the files it reads, with their dot (".tmj"); compared without case
    List<String> extensions();

    /**
     * Reads the file of the data (its path) and fills it, maybe on a worker (no GL). It reads the files in the
     * sources of the resources (resources.sources()) and finds the data it depends on there (getResource,
     * resolveResource), declared as dependencies of the data.
     * @throws ResourceException for a missing, unreadable or malformed file, naming the file
     */
    void read(T data, Resources resources);
}
