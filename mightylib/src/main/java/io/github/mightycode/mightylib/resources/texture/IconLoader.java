package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.io.IOException;
import java.util.Map;

/**
 * Loads the icons of the resources ({@link Icon}): the {@code .png} files placed directly in a folder named
 * {@code icon}, and the {@code .ico} files of any folder. An icon has the name of its file without extension. The
 * format of Windows icons is not read: a {@code .ico} file must hold an image, a PNG for example.
 */
public final class IconLoader extends ResourceLoader {
    // The other PNG images are textures
    private static final String PNG_FOLDER = "icon";

    @Override
    public Class<? extends DataType> getType() {
        return Icon.class;
    }

    @Override
    public String getResourceNameType() {
        return "Icon";
    }

    @Override
    public void create(Map<String, DataType> data){
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new Icon(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        String ending = getFileExtension(path);

        if (ending != null && (ending.equals(".ico") || ending.equals(".png") && isInIconFolder(path)))
            return getFileName(path);

        return null;
    }

    private static boolean isInIconFolder(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 && path.substring(path.lastIndexOf('/', slash - 1) + 1, slash).equals(PNG_FOLDER);
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof Icon))
            return;

        Icon icon = (Icon) dataType;

        BufferedImage image;
        try (InputStream input = resources().sources().open(icon.path())) {
            image = ImageIO.read(input);
        } catch (NoSuchFileException e) {
            throw new ResourceException("icon file not found: " + icon.path());
        } catch (IOException e) {
            throw new ResourceException("can't read the icon " + icon.path(), e);
        }

        // No reader for this format
        if (image == null)
            throw new ResourceException("unsupported image format: " + icon.path() + (icon.path().endsWith(".ico")
                    ? " (the format of Windows icons is not read: give a PNG in a folder " + PNG_FOLDER + ")" : ""));

        icon.setBufferedImage(image);
    }
}
