package io.github.mightycode.mightylib.main.internal;

import org.apiguardian.api.API;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.apiguardian.api.API.Status.INTERNAL;

/**
 * What a scene found in the folder of the player, as it was before the scene, given back to its replay. The names are
 * the paths in the folder, separated by "/". Any thread.
 */
@API(status = INTERNAL)
public final class SeenFiles {
    // Past it, the contents are no longer kept: the replay reads the disk
    private static final long MAX_BYTES = 16 * 1024 * 1024;

    // The contents read, null for a file that did not exist
    private final Map<String, byte[]> contents = new HashMap<>();
    // The files asked or written without being read
    private final Map<String, Boolean> existing = new HashMap<>();
    // The files of the folders listed
    private final Map<String, Set<String>> folders = new HashMap<>();
    // The files written since: what is read of them is no longer what was there before. Not in the file of a replay
    private final Set<String> written = new HashSet<>();
    private long bytes;

    private static String FolderOf(String name) {
        return name.substring(0, Math.max(0, name.lastIndexOf('/')));
    }

    // ---- What was there ----

    /** Whether the file existed; null when the scene did not ask it. */
    public synchronized Boolean exists(String name) {
        if (contents.containsKey(name))
            return contents.get(name) != null;
        Boolean exists = existing.get(name);
        if (exists != null)
            return exists;
        Set<String> listed = folders.get(FolderOf(name));
        return listed == null ? null : (Boolean) listed.contains(name);
    }

    public synchronized boolean hasContent(String name) { return contents.containsKey(name); }

    /** A copy; null for a file that did not exist, or whose content is not known. */
    public synchronized byte[] content(String name) {
        byte[] content = contents.get(name);
        return content == null ? null : content.clone();
    }

    /** The files of the folder ("" for the one of the player); null when the scene did not list it. */
    public synchronized Collection<String> files(String folder) {
        Set<String> files = folders.get(folder);
        return files == null ? null : List.copyOf(files);
    }

    // ---- Noted during the scene ----

    /** Read by the scene; null for a file that does not exist. */
    public synchronized void noteContent(String name, byte[] content) {
        if (written.contains(name) || contents.containsKey(name))
            return;
        bytes += content == null ? 0 : content.length;
        if (bytes <= MAX_BYTES)
            contents.put(name, content == null ? null : content.clone());
        else
            existing.put(name, content != null);
    }

    public synchronized void noteExists(String name, boolean exists) {
        if (!written.contains(name))
            existing.putIfAbsent(name, exists);
    }

    public synchronized boolean isWritten(String name) { return written.contains(name); }

    /** About to be written or deleted by the scene for the first time, with its copies. */
    public synchronized void noteWrite(String name, boolean exists, String... copies) {
        if (exists(name) == null)
            existing.put(name, exists);
        written.add(name);
        written.addAll(List.of(copies));
    }

    /** The files that the scene finds in the folder, its own writes among them. */
    public synchronized void noteFolder(String folder, Collection<String> found) {
        if (folders.containsKey(folder))
            return;
        Set<String> before = new HashSet<>(found);
        before.removeAll(written);
        for (String name : written) {
            if (folder.equals(FolderOf(name)) && Boolean.TRUE.equals(exists(name)))
                before.add(name);
        }
        folders.put(folder, before);
    }

    // ---- File of the replay ----

    public synchronized JSONObject toJson() {
        JSONObject read = new JSONObject();
        for (Map.Entry<String, byte[]> file : contents.entrySet())
            read.put(file.getKey(), file.getValue() == null ? JSONObject.NULL
                    : Base64.getEncoder().encodeToString(file.getValue()));
        JSONObject listed = new JSONObject();
        for (Map.Entry<String, Set<String>> folder : folders.entrySet())
            listed.put(folder.getKey(), new JSONArray(folder.getValue()));
        return new JSONObject().put("contents", read).put("existing", new JSONObject(existing)).put("folders", listed);
    }

    /** Any RuntimeException: not what toJson wrote. */
    public static SeenFiles FromJson(JSONObject json) {
        SeenFiles files = new SeenFiles();
        JSONObject read = json.getJSONObject("contents");
        for (String name : read.keySet())
            files.contents.put(name, read.isNull(name) ? null : Base64.getDecoder().decode(read.getString(name)));
        JSONObject asked = json.getJSONObject("existing");
        for (String name : asked.keySet())
            files.existing.put(name, asked.getBoolean(name));
        JSONObject listed = json.getJSONObject("folders");
        for (String name : listed.keySet()) {
            Set<String> found = new HashSet<>();
            for (Object file : listed.getJSONArray(name))
                found.add(String.valueOf(file));
            files.folders.put(name, found);
        }
        return files;
    }
}
