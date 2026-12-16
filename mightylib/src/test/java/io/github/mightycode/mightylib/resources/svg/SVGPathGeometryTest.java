package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillChecks;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathFlattener;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Stroker;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Every path of real files (the exports of the editors, the icons of the demo) flattened, filled by its rule and
// stroked without exception nor problem; each fill checked against the winding numbers of its polylines
class SVGPathGeometryTest {
    // A twentieth of a unit of the document: finer than the levels of detail of an icon drawn at its size
    private static final float TOLERANCE = 0.05f;

    private final PathFlattener flattener = new PathFlattener();
    private final PathTessellator tessellator = new PathTessellator();
    private final FillGeometry fill = new FillGeometry();
    private final StrokeGeometry.Builder stroke = new StrokeGeometry.Builder();

    @Test
    void exportsOfTheEditors() throws IOException {
        for (String editor : new String[]{"figma", "illustrator", "inkscape"})
            check("example-" + editor, TestFiles.path("svg/exports/example-" + editor + ".svg"));
    }

    @Test
    void iconsOfTheDemo() throws IOException {
        Path folder = Paths.get("../demo/src/main/resources/assets/demo/svg");
        assertTrue(Files.isDirectory(folder), folder.toAbsolutePath().toString());
        List<Path> icons;
        try (Stream<Path> files = Files.list(folder)) {
            icons = files.filter(file -> file.toString().endsWith(".svg")).sorted().collect(Collectors.toList());
        }
        assertFalse(icons.isEmpty());
        for (Path icon : icons)
            check(icon.getFileName().toString(), icon);
    }

    private void check(String name, Path file) throws IOException {
        SVGDocument document = readFile(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        List<SVGShape> shapes = new ArrayList<>();
        collect(document.root(), shapes);
        for (SVGClipPath clipPath : document.clipPaths())
            shapes.addAll(clipPath.shapes());
        assertFalse(shapes.isEmpty(), name);

        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            for (SVGShape shape : shapes)
                check(name, shape);
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems, name);
    }

    private void check(String name, SVGShape shape) {
        String where = name + ": " + shape;
        VectorPath path = shape.path();
        Polylines polylines = flattener.flatten(path, TOLERANCE);
        assertEquals(path.isEmpty(), polylines.pointCount() == 0, where);
        if (polylines.pointCount() == 0)
            return;
        SVGStyle style = shape.style();
        EFillRule rule = style.fillRule();
        tessellator.fill(polylines, rule, TOLERANCE, where, fill);
        try {
            FillChecks.assertConsistent(polylines, rule, TOLERANCE, fill);
        } catch (AssertionError error) {
            throw new AssertionError(where, error);
        }
        stroke.clear();
        Stroker.stroke(polylines, style.strokeLineJoin(), style.strokeLineCap(), style.strokeLineCap(),
                style.strokeMiterLimit(), stroke);
        assertFalse(stroke.isEmpty(), where);
    }

    private static void collect(SVGNode node, List<SVGShape> shapes) {
        if (node instanceof SVGShape)
            shapes.add((SVGShape) node);
        else if (node instanceof SVGGroup) {
            for (SVGNode child : ((SVGGroup) node).children())
                collect(child, shapes);
        }
    }
}
