package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Loads the musics of the resources (MusicData): every file whose extension has a reader of musics (.music, those the
 * plugins register), named by its file name without this extension, and those made by the code. Needs the loader of the
 * sounds (SoundLoader).
 */
public final class MusicLoader extends ResourceLoader {
    @Override
    public Class<? extends DataType> getType() {
        return MusicData.class;
    }

    @Override
    public String getResourceNameType() {
        return "MusicData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        DataType previous = data.put(name, new MusicData(name, currentPath));
        if (previous != null)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Music name " + name + " used by several files, " + currentPath
                    + " replaces the other");
    }

    @Override
    public String filterFile(String path) {
        String extension = resources().readers().extension(MusicData.class, path);
        return extension == null ? null
                : path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof MusicData))
            return;

        MusicData data = (MusicData) dataType;
        IResourceReader<MusicData> reader = resources().readers().find(MusicData.class, data.path());
        if (reader == null)
            throw new ResourceException(data.path() + ": no reader of musics for this extension (read: "
                    + String.join(", ", resources().readers().extensions(MusicData.class)) + ")");
        reader.read(data, resources());
        if (data.music() == null)
            throw new ResourceException(data.path() + ": its reader gave no music");
        registerLayers(data, data.path());
    }

    @Override
    protected void initWithoutFile(SingleSourceDataType dataType) {
        registerLayers((MusicData) dataType, dataType.getDataName());
    }

    // Every sound is looked for before one is registered: nothing to release when one is refused
    private void registerLayers(MusicData data, String place) {
        List<String> paths = new ArrayList<>();
        for (Music.Layer layer : data.music().layers())
            paths.add(layer.sound() == null ? null : path(layer, place + ": layers[" + paths.size() + "]: "));

        List<SoundData> sounds = new ArrayList<>();
        for (int i = 0; i < paths.size(); ++i) {
            Music.Layer layer = data.music().layers().get(i);
            sounds.add(register(data, layer, paths.get(i)));
        }
        data.setLayers(sounds);
    }

    // The file of the sound of this layer
    private String path(Music.Layer layer, String place) {
        String name = layer.sound();
        if (!resources().isExistingResource(SoundData.class, name))
            throw new ResourceException(place + "no sound " + name);
        SoundData sound = resources().getResource(SoundData.class, name);
        if (!sound.validPath())
            throw new ResourceException(place + "the sound " + name + " has no file (made by the code: give its stream "
                    + "to the layer)");
        if (resources().readers().extension(SoundData.class, sound.path()) != null)
            throw new ResourceException(place + name + " is a description (" + sound.path() + "), an audio file is "
                    + "expected (with its extension beside a description of the same name)");
        return sound.path();
    }

    // Shared by the layers of the same sound, and by the music and the copy that reads its new version
    private SoundData register(MusicData data, Music.Layer layer, String path) {
        Supplier<ISoundStreamSource> source = layer.source();
        String name = data.getDataName() + "/" + (path == null ? layer.name() : layer.sound());
        Resources resources = resources();
        String free = name;
        // Another file or stream under this name, still used: beside it
        for (int i = 2; resources.isExistingResource(SoundData.class, free)
                && !Reads(resources.getResource(SoundData.class, free), path, source); ++i)
            free = name + "#" + i;
        return resources.addOwnedResource(SoundData.class, new MusicLayerData(free, path, source), data.ownerName());
    }

    private static boolean Reads(SoundData existing, String path, Supplier<ISoundStreamSource> source) {
        return existing instanceof MusicLayerData && ((MusicLayerData) existing).reads(path, source);
    }
}
