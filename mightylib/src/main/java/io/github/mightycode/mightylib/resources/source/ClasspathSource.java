package io.github.mightycode.mightylib.resources.source;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The files under a prefix of the classpath (ex. "assets/mightylib/"): a folder (in the IDE, target/classes) or a jar,
 * opened as a zip file system to be listed. A prefix absent from the classpath is an empty source.
 *
 * <p>The prefix must be unique, held by one jar only: a classpath folder can't be listed across several jars. The
 * engine and the plugins use "assets/&lt;namespace&gt;/" (EngineRegistry.resources().classpath()), unique since a
 * namespace is. The jar must contain the entries of its folders (Maven and Gradle write them).
 *
 * <p>Each source opens the jar in a file system of its own, closed by its {@link #close()}: the sources of several
 * engines on the same jar (the engine's own resources, in a jar) never close one another's.
 */
public final class ClasspathSource implements IResourceSource {
    private static final String JAR_SCHEME = "jar:";

    private final String prefix;
    private final PathTree tree;
    // The file system of the jar, opened by this source and closed by close; null for a folder
    private final FileSystem ownedFileSystem;

    public ClasspathSource(ClassLoader classLoader, String prefix) {
        Objects.requireNonNull(classLoader, "classLoader");
        String logical = ResourceSources.normalize(Objects.requireNonNull(prefix, "prefix"));
        if (logical.isEmpty())
            throw new IllegalArgumentException("A classpath source needs a prefix (ex. assets/<namespace>/)");

        this.prefix = logical + "/";

        URL url = classLoader.getResource(logical);
        if (url == null)
            url = classLoader.getResource(this.prefix);

        FileSystem opened = null;
        Path root = null;
        if (url != null) {
            switch (url.getProtocol()) {
                case "file":
                    root = Paths.get(toUri(url));
                    break;
                case "jar":
                    String spec = url.toString();
                    int separator = spec.indexOf("!/");
                    if (separator < 0)
                        throw new IllegalStateException("Unreadable jar URL " + spec + " (" + name() + ")");

                    Path jar = jarFile(spec.substring(JAR_SCHEME.length(), separator));
                    try {
                        // Opened from the path, not the URI: not registered for the process, shared with nobody
                        opened = FileSystems.newFileSystem(jar, (ClassLoader) null);
                    } catch (IOException e) {
                        throw new UncheckedIOException("Can't open " + jar + " (" + name() + ")", e);
                    }
                    root = opened.getPath("/" + logical);
                    break;
                default:
                    throw new IllegalStateException("Classpath source " + name() + " in an unsupported location: "
                            + url);
            }
        }

        ownedFileSystem = opened;
        tree = new PathTree(this, root);
    }

    // The jar of a URL "jar:<jar>!/...", on the disk
    private Path jarFile(String jar) {
        try {
            return Paths.get(new URI(jar));
        } catch (URISyntaxException | IllegalArgumentException | FileSystemNotFoundException e) {
            throw new IllegalStateException("Classpath source " + name() + " in a jar that is not a file: " + jar, e);
        }
    }

    private URI toUri(URL url) {
        try {
            return url.toURI();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Unreadable URL " + url + " (" + name() + ")", e);
        }
    }

    // Normalized, ending with '/'
    public String prefix() {
        return prefix;
    }

    // The prefix was found on the classpath
    public boolean isPresent() {
        return !tree.isEmpty();
    }

    @Override
    public String name() {
        return "classpath:" + prefix;
    }

    @Override
    public boolean exists(String path) {
        return tree.exists(path);
    }

    @Override
    public boolean isFolder(String path) {
        return tree.isFolder(path);
    }

    @Override
    public InputStream open(String path) throws IOException {
        return tree.open(path);
    }

    @Override
    public long size(String path) {
        return tree.size(path);
    }

    @Override
    public List<SourceEntry> list(String folder) {
        return tree.list(folder);
    }

    // Empty in a jar
    @Override
    public Optional<Path> localFile(String path) {
        return tree.localFile(path);
    }

    @Override
    public void close() {
        if (ownedFileSystem == null)
            return;

        try {
            ownedFileSystem.close();
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Can't close " + name() + " : " + e.getMessage());
        }
    }

    @Override
    public String toString() {
        return name();
    }
}
