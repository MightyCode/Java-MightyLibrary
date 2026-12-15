package io.github.mightycode.mightylibdemo.scenes;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The data of the page Demo scenes of the manual (reference/demo-scenes.md): every scene of DemoScenes, its
 * identifier, the path of its source from the root of the repository, its group, its kind, its description and
 * its zones, with the groups in the order of the page, written to
 * demo-scenes.json of the folder given by -Dmightylib.manual.out (tools/manual.py build). Off without it.
 */
@EnabledIfSystemProperty(named = ManualDemoScenesTest.OUT_PROPERTY, matches = ".+")
class ManualDemoScenesTest {
    static final String OUT_PROPERTY = "mightylib.manual.out";

    @Test
    void writeTheScenes() throws IOException {
        String scenesPackage = DemoScenes.class.getPackageName() + ".";
        String directory = SceneHistory.SCENES_DIRECTORY.endsWith("/") ? SceneHistory.SCENES_DIRECTORY
                : SceneHistory.SCENES_DIRECTORY + "/";
        JSONArray scenes = new JSONArray();
        for (DemoScenes.Entry<?> entry : DemoScenes.ALL) {
            String name = entry.type().getName();
            assertTrue(name.startsWith(scenesPackage), name);
            String source = directory + name.substring(scenesPackage.length()).replace('.', '/') + ".java";
            // The tests run from the folder of the module, the paths are from the root of the repository
            assertTrue(Files.isRegularFile(Paths.get("..", source)), source);
            JSONArray zones = new JSONArray();
            for (DemoScenes.Zone zone : entry.zones())
                zones.put(new JSONObject().put("name", zone.name()).put("line", zone.line()));
            scenes.put(new JSONObject()
                    .put("id", DemoScenes.IdOf(entry.type()).toString())
                    .put("source", source)
                    .put("group", entry.group().label())
                    .put("kind", entry.kind().label())
                    .put("description", entry.description())
                    .put("zones", zones));
        }

        JSONArray groups = new JSONArray();
        for (EDemoGroup group : EDemoGroup.values())
            groups.put(group.label());

        Path out = Paths.get(System.getProperty(OUT_PROPERTY));
        Files.createDirectories(out);
        Files.write(out.resolve("demo-scenes.json"),
                new JSONObject().put("groups", groups).put("scenes", scenes).toString(2).getBytes(StandardCharsets.UTF_8));
    }
}
