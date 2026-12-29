package io.github.mightycode.mightylib.resources.config;

import io.github.mightycode.mightylib.main.ESafeState;
import io.github.mightycode.mightylib.main.IContentCheck;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.SafeContent;
import io.github.mightycode.mightylib.main.SafeFile;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.source.SourceEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The configurations: every configs/**.json of the sources, named after their path in the folder without the
 * extension ("configs/game/balance.json" is "game/balance"). Each source that has the file is a layer.
 */
public final class ConfigDataLoader extends ResourceLoader {
    public static final String FOLDER = "configs";
    private static final String EXTENSION = ".json";

    // Writes the player's layers; its folder holds the source of the player (ResourceSources.PLAYER_OWNER)
    private final PlayerData playerData;

    // The player's layers are written in this data of the player (Engine.playerData())
    public ConfigDataLoader(PlayerData playerData) {
        this.playerData = Objects.requireNonNull(playerData, "playerData");
    }

    @Override
    public Class<? extends DataType> getType() {
        return ConfigData.class;
    }

    @Override
    public String getResourceNameType() {
        return "ConfigData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        explore(data, FOLDER);
    }

    private void explore(Map<String, DataType> data, String folder) {
        for (SourceEntry entry : resources().sources().list(folder)) {
            if (entry.isFolder()) {
                explore(data, entry.path());
                continue;
            }

            String path = entry.path();
            if (!path.endsWith(EXTENSION))
                continue;

            String name = path.substring(FOLDER.length() + 1, path.length() - EXTENSION.length());
            data.putIfAbsent(name, new ConfigData(name));
        }
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {}

    @Override
    public String filterFile(String path) {
        return null;
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof ConfigData))
            return;

        ConfigData config = (ConfigData) dataType;
        ResourceSources sources = resources().sources();
        String path = config.path();

        JSONObject defaults = new JSONObject();
        JSONObject player = new JSONObject();
        List<String> layers = new ArrayList<>();
        List<String> invalid = new ArrayList<>();

        IResourceSource playerSource = playerSource(sources);
        Path playerFile = playerSource == null ? null : playerSource.localFile(path).orElse(null);
        SafeFile writer = writer(config, playerFile);

        for (IResourceSource source : sources.layers(path)) {
            // Read below, with its copy
            if ((writer != null && source == playerSource) || source.size(path) < 0)
                continue;

            JSONObject layer;
            try {
                layer = read(source, path);
            } catch (ResourceException e) {
                // The other layers keep their values
                Logger.Warn(Logger.CATEGORY_CONFIG, "Config " + config.getDataName() + ": " + e.getMessage() + ", layer ignored");
                invalid.add(path + " (" + source.name() + ")");
                continue;
            }

            layers.add(source.name());
            if (source == playerSource)
                ConfigData.MergeInto(player, layer);
            else
                ConfigData.MergeInto(defaults, layer);
        }

        boolean refused = writer != null && !readPlayer(config, writer, playerSource.name(), player, layers, invalid);
        config.setRead(defaults, player, layers, invalid, refused, playerFile, writer);
    }

    // The layer of the player or, if it is damaged or missing, its copy. False if the system refuses to read it
    private static boolean readPlayer(ConfigData config, SafeFile file, String source, JSONObject player,
                                      List<String> layers, List<String> invalid) {
        String where = file.path() + " (" + source + ")";
        SafeContent content;
        try {
            content = file.read();
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "Config " + config.getDataName() + ": can't read the file " + where + ": "
                    + e.getMessage() + ", layer ignored and not written");
            invalid.add(where);
            return false;
        }

        if (content.state() == ESafeState.BACKUP) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "Config " + config.getDataName() + ": " + where + " is damaged or missing,"
                    + " the layer before its last change is used");
        } else if (content.state() == ESafeState.DAMAGED) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "Config " + config.getDataName() + ": " + where + " is damaged and has no"
                    + " valid copy, layer ignored");
            invalid.add(where);
        }
        // Checked: it is a JSON object
        content.text().ifPresent(text -> {
            layers.add(source);
            ConfigData.MergeInto(player, new JSONObject(text));
        });
        return true;
    }

    // The file of the data of the player, null if the layer is not in its folder (read, never written)
    private SafeFile writer(ConfigData config, Path playerFile) {
        if (playerFile == null)
            return null;

        Path written;
        try {
            written = playerData.resolve(config.path());
        } catch (IllegalArgumentException e) {
            written = null;
        }
        if (!playerFile.equals(written)) {
            Logger.Error(Logger.CATEGORY_CONFIG, "Config " + config.getDataName() + ": the layer of the player " + playerFile
                    + " is not in the folder of the player data " + playerData.folder() + ", it is never written");
            return null;
        }

        return playerData.safeFile(config.path(), IContentCheck.JSON);
    }

    private static JSONObject read(IResourceSource source, String path) {
        String where = path + " (" + source.name() + ")";
        try (InputStream input = source.open(path)) {
            return new JSONObject(FileMethods.readLines(input));
        } catch (JSONException e) {
            throw new ResourceException("invalid JSON in " + where + ": " + e.getMessage());
        } catch (IOException e) {
            throw new ResourceException("can't read the file " + where + ": " + e.getMessage());
        }
    }

    // Null without layer of the player
    private static IResourceSource playerSource(ResourceSources sources) {
        for (IResourceSource source : sources.sources()) {
            if (ResourceSources.PLAYER_OWNER.equals(sources.owner(source)))
                return source;
        }

        return null;
    }
}
