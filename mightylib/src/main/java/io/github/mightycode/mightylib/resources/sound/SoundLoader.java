package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.sound.decoder.*;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.KeyTree;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;

/**
 * Loads the sounds of the resources (SoundData), named by their file without its extension: the descriptions of sounds
 * (.sound) with the reader of their extension, the audio files with its decoder; a game adds its own decoders. Beside a
 * description of the same name, an audio file keeps its extension in its name (jump.sound is jump, jump.wav is
 * jump.wav).
 */
public final class SoundLoader extends ResourceLoader {
    // The file formats supported (SoundDecoder), a decoder added later replaces the one of the same extension
    private final List<SoundDecoder> decoders = new ArrayList<>();

    public SoundLoader() {
        addDecoder(new OggDecoder());
        addDecoder(new WavDecoder());
        addDecoder(new Mp3Decoder());
        addDecoder(new FlacDecoder());
    }

    public void addDecoder(SoundDecoder decoder) {
        decoders.add(0, decoder);
    }

    private SoundDecoder findDecoder(String path) {
        String extension = getFileExtension(path);
        if (extension == null)
            return null;

        extension = extension.toLowerCase(Locale.ROOT);
        for (SoundDecoder decoder : decoders) {
            for (String supported : decoder.extensions()) {
                if (supported.equals(extension))
                    return decoder;
            }
        }

        return null;
    }

    @Override
    public Class<? extends DataType> getType() {
        return SoundData.class;
    }

    @Override
    public String getResourceNameType() {
        return "SoundData";
    }


    // Maybe on the thread of the resource watcher (discover): nothing is kept in the loader
    @Override
    public void create(Map<String, DataType> data){
        Map<String, DataType> files = new LinkedHashMap<>();
        exploreResourcesFile(files, "");

        Set<String> described = new HashSet<>();
        for (DataType file : files.values()) {
            String path = ((SoundData) file).path();
            String extension = descriptionExtension(path);
            if (extension == null)
                continue;
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
            described.add(name);
            register(data, new SoundData(name, path));
        }

        for (DataType file : files.values()) {
            String path = ((SoundData) file).path();
            if (descriptionExtension(path) == null)
                register(data, described.contains(file.getDataName()) ? new SoundData(FileName(path), path) : file);
        }
    }

    private static void register(Map<String, DataType> data, DataType sound) {
        String name = sound.getDataName();
        if (data.put(name, sound) != null)
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Sound name " + name + " used by several files, "
                    + ((SoundData) sound).path() + " replaces the other");
    }

    // Null for the file of another sound, an audio one
    private String descriptionExtension(String path) {
        return path == null ? null : resources().readers().extension(SoundData.class, path);
    }

    private static String FileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    @Override
    public DataType createFallback() {
        return new FallbackSoundData();
    }

    // A description under the whole name of its file, so that it does not compete with an audio file of the same name:
    // create gives both their final names
    @Override
    public String filterFile(String path) {
        if (descriptionExtension(path) != null)
            return FileName(path);
        return findDecoder(path) != null ? getFileName(path) : null;
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        if (data.containsKey(name))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Sound name " + name + " used by several files, " + currentPath + " replaces the other");

        data.put(name, new SoundData(name, currentPath));
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof SoundData))
            return;

        SoundData sound = (SoundData) dataType;

        String path = sound.path();

        IResourceReader<SoundData> reader = resources().readers().find(SoundData.class, path);
        if (reader != null) {
            reader.read(sound, resources());
            try {
                findVariants(sound);
            } catch (ResourceException e) {
                sound.forgetDescription();
                throw e;
            }
            return;
        }

        // Failing here makes the preload fail: the fallback replaces the sound
        SoundDecoder decoder = findDecoder(path);
        if (decoder == null)
            throw new ResourceException("unsupported sound format: " + path);

        ISoundStreamSource stream = decoder.stream(resources().sources(), path, sound::checkCancelled);
        if (stream != null) {
            readStream(sound, stream, path);
            return;
        }

        SoundLoadInfo info = decoder.decode(resources().sources(), path, sound::checkCancelled);
        try {
            checkChannels(info.getChannels(), path);
        } catch (ResourceException e) {
            info.release();
            throw e;
        }
        if (sound.isAlwaysStreamed()) {
            sound.setStreamSource(new SamplesSource(info, path));
            return;
        }
        sound.setSoundLoadInfo(info);
        if (sound.duration() >= resources().soundStreamSeconds()
                && Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_RESOURCES))
            Logger.Debug(Logger.CATEGORY_RESOURCES, "The long sound " + path + " (" + sound.duration()
                    + " s) is decoded whole, its format can't be streamed: an Ogg file takes less memory");
    }

    @Override
    protected void initWithoutFile(SingleSourceDataType dataType) {
        if (dataType instanceof MusicLayerData)
            readStream((SoundData) dataType, ((MusicLayerData) dataType).openSource(), dataType.getDataName());
        else if (dataType instanceof SoundData && ((SoundData) dataType).isDescribedByCode())
            findVariants((SoundData) dataType);
    }

    // Kept compressed for a long one, one with loop points or a layer of a music; decoded now for a short one
    private void readStream(SoundData sound, ISoundStreamSource stream, String place) {
        boolean kept = false;
        try {
            checkChannels(stream.channels(), place);
            if (sound.isAlwaysStreamed() || stream.hasLoopPoints() || stream.frames() == ISoundStreamSource.ENDLESS
                    || (double) stream.frames() / stream.sampleRate() >= resources().soundStreamSeconds()) {
                sound.setStreamSource(stream);
                kept = true;
            } else {
                sound.setSoundLoadInfo(SoundLoadInfo.Read(stream, sound::checkCancelled));
            }
        } catch (ResourceException | CancellationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ResourceException("can't read the sound " + place, e);
        } finally {
            if (!kept)
                stream.release();
        }
    }

    private static void checkChannels(int channels, String path) {
        if (channels != 1 && channels != 2)
            throw new ResourceException("sound with " + channels + " channels (mono or stereo only): " + path);
    }

    // Loaded and released with the description. One of them that fails plays the beep alone
    private void findVariants(SoundData sound) {
        String path = sound.validPath() ? sound.path() : sound.getDataName();
        if (sound.description() == null)
            throw new ResourceException(path + ": its reader gave no description");

        List<SoundData> variants = new ArrayList<>();
        for (SoundDescription.Variant variant : sound.description().variants()) {
            String place = path + ": variants[" + variants.size() + "]: ";
            String name = variant.name();
            if (!resources().isExistingResource(SoundData.class, name))
                throw new ResourceException(place + "no sound " + name);
            SoundData file = resources().getResource(SoundData.class, name);
            if (file.isDescribedByCode() || descriptionExtension(file.path()) != null)
                throw new ResourceException(place + name + " is itself a description ("
                        + (file.validPath() ? file.path() : "made by the code")
                        + "), an audio file is expected (with its extension beside a description of the same name)");
            sound.addDependency(file);
            variants.add(file);
        }
        sound.setVariants(variants);
    }

    // The content of a gain tree file (EngineConfig.setGainTreePath)
    public static void loadGainTree(JSONObject obj, KeyTree<String, Float> gainTree){
        Iterator<String> arrayNodes = obj.keys();
        if (!arrayNodes.hasNext())
            return;

        do{
            String currentNode = arrayNodes.next();

            SoundLoader.loadGainNode(gainTree, obj.getJSONObject(currentNode), currentNode, null);
        } while(arrayNodes.hasNext());

    }

    private static void loadGainNode(KeyTree<String, Float> gainTree, JSONObject node,
                                     String name, KeyTreeNode<String, Float> predecessor){
        Iterator<String> arrayNodes = node.keys();

        if(!arrayNodes.hasNext()) return;

        KeyTreeNode<String, Float> current;
        if (predecessor == null)
            current = gainTree.addNewNode(gainTree.NoRoot, name, node.getFloat("value"));
        else {
            current = gainTree.addNewNode(predecessor.getKey(), name, node.getFloat("value"));
        }

        do {
            String currentNode = arrayNodes.next();

            if(node.get(currentNode) instanceof JSONObject){
                SoundLoader.loadGainNode(gainTree, node.getJSONObject(currentNode), currentNode, current);
            }
        } while(arrayNodes.hasNext());
    }
}
