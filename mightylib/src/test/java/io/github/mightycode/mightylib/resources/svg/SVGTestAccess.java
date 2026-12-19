package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.resources.ResourceException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The reader of the SVG files, for the tests of other packages (the SVG renderer). */
public final class SVGTestAccess {
    private SVGTestAccess() {}

    // The tree of the content of a file
    public static SVGDocument read(String content) {
        try {
            return SVGReader.read(content);
        } catch (ResourceException e) {
            throw new AssertionError(e);
        }
    }

    // A data of this file holding the document, as once loaded (null: unloaded)
    public static SVGData data(String path, SVGDocument document) {
        SVGData data = new SVGData(path, path);
        data.setDocument(document);
        return data;
    }

    // The document of the data replaced, as by a reload (or removed, null)
    public static void setDocument(SVGData data, SVGDocument document) {
        data.setDocument(document);
    }

    // A document of viewBox 0 0 100 100 holding body
    public static SVGDocument readBody(String body) {
        return read("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">" + body + "</svg>");
    }

    public static SVGDocument readFile(Path file) {
        try {
            return read(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // The icons of the demo (its folder from the folder of a module)
    public static List<Path> demoIcons() {
        return svgFiles(Paths.get("../demo/src/main/resources/assets/demo/svg"));
    }

    // The real exports of the editors (src/test/resources/svg/exports)
    public static List<Path> exports() {
        return svgFiles(TestFiles.path("svg/exports"));
    }

    private static List<Path> svgFiles(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".svg")).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
