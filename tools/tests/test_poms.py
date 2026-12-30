"""Tests of the poms a game inherits from (base-parent, game-parent): read as XML, or a part of them run by Maven in a
small project of its own.

  python -m unittest discover -s tools/tests
"""
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ElementTree

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(ROOT, "tools"))

import install  # noqa: E402 (after the path of tools/)
import scenario  # noqa: E402

POM = "{http://maven.apache.org/POM/4.0.0}"


def read_pom(module):
    return ElementTree.parse(os.path.join(ROOT, module, "pom.xml")).getroot()


def natives(dependencies):
    """The (artifact, classifier) pairs of the dependencies that carry a classifier."""
    pairs = []
    for dependency in dependencies.findall(POM + "dependency"):
        classifier = dependency.findtext(POM + "classifier")
        if classifier is not None:
            pairs.append((dependency.findtext(POM + "artifactId"), classifier))
    return pairs


class AllNativesProfileTest(unittest.TestCase):
    def test_every_native_module_on_every_platform(self):
        # The platforms are those the profiles of base-parent recognize
        platforms = sorted(profile.findtext(POM + "properties/" + POM + "lwjgl.natives")
                           for profile in read_pom("base-parent").find(POM + "profiles")
                           if profile.findtext(POM + "id").startswith("lwjgl-natives-"))
        self.assertEqual(6, len(platforms))

        game_parent = read_pom("game-parent")
        modules = sorted(artifact for artifact, classifier in natives(game_parent.find(POM + "dependencies"))
                         if classifier == "${lwjgl.natives}")
        self.assertIn("lwjgl-sdl", modules)

        profiles = [profile for profile in game_parent.find(POM + "profiles")
                    if profile.findtext(POM + "id") == "all-natives"]
        self.assertEqual(1, len(profiles))
        expected = sorted((module, platform) for module in modules for platform in platforms)
        self.assertEqual(expected, sorted(natives(profiles[0].find(POM + "dependencies"))))


def find_plugin(plugins, artifact):
    return next(plugin for plugin in plugins.findall(POM + "plugin")
                if plugin.findtext(POM + "artifactId") == artifact)


@unittest.skipUnless(shutil.which(scenario.MVN), "Maven not found")
class StaleAssetsTest(unittest.TestCase):
    """The execution stale-assets of game-parent, copied as it is in a project without any dependency."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        # With a space, as in the path of many projects
        self.project = os.path.join(folder.name, "my game")
        os.makedirs(self.project)

        plugin = find_plugin(read_pom("game-parent").find(POM + "build/" + POM + "plugins"), "maven-antrun-plugin")
        managed = find_plugin(read_pom("base-parent").find(POM + "build/" + POM + "pluginManagement/" + POM + "plugins"),
                              "maven-antrun-plugin")
        ElementTree.SubElement(plugin, POM + "version").text = managed.findtext(POM + "version")

        project = ElementTree.Element(POM + "project")
        for name, value in (("modelVersion", "4.0.0"), ("groupId", "test"), ("artifactId", "game"), ("version", "1"),
                            ("packaging", "pom")):
            ElementTree.SubElement(project, POM + name).text = value
        plugins = ElementTree.SubElement(ElementTree.SubElement(project, POM + "build"), POM + "plugins")
        plugins.append(plugin)
        ElementTree.register_namespace("", POM[1:-1])
        ElementTree.ElementTree(project).write(os.path.join(self.project, "pom.xml"), "utf-8", xml_declaration=True)

    def write(self, *paths):
        for path in paths:
            file = os.path.join(self.project, path)
            os.makedirs(os.path.dirname(file), exist_ok=True)
            with open(file, "w", encoding="utf-8") as stream:
                stream.write(path)

    def files(self, folder):
        """The files and the empty folders under folder, with / as separator."""
        root = os.path.join(self.project, folder)
        found = []
        for path, folders, names in os.walk(root):
            found += [os.path.join(path, name) for name in names]
            if not folders and not names:
                found.append(path)
        return sorted(os.path.relpath(path, root).replace(os.sep, "/") for path in found)

    def initialize(self):
        offline = [] if os.environ.get("CI") else ["-o"]
        result = subprocess.run([scenario.MVN, "-B", "-q"] + offline + ["initialize"], cwd=self.project,
                                env=install.maven_environment(os.environ, scenario.MAVEN_JDK),
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=300)
        self.assertEqual(0, result.returncode, result.stdout.decode("utf-8", "replace"))

    def test_only_the_files_without_source_are_deleted(self):
        sources, copies = "src/main/resources/assets/game/", "target/classes/assets/game/"
        self.write(sources + "hero.png", sources + "maps/first room.json", sources + "maps/caf\u00e9, bar.json",
                   sources + "sounds/jump.ogg")
        self.write(copies + "hero.png", copies + "maps/first room.json", copies + "maps/caf\u00e9, bar.json",
                   # Without source: a file, a whole folder, another case of a name that has one
                   copies + "maps/old room.json", copies + "old/deep/a.png", copies + "sounds/Jump.ogg",
                   "target/classes/Main.class", "target/classes/META-INF/game.properties")
        kept = os.path.join(self.project, copies, "hero.png")
        os.utime(kept, (1000000000, 1000000000))

        self.initialize()

        self.assertEqual(["META-INF/game.properties", "Main.class", "assets/game/hero.png",
                          "assets/game/maps/caf\u00e9, bar.json", "assets/game/maps/first room.json"],
                         self.files("target/classes"))
        # Not written again: a running game sees no change
        self.assertEqual(1000000000, os.path.getmtime(kept))

    def test_no_source_left(self):
        self.write("target/classes/assets/game/hero.png", "target/classes/Main.class")
        self.initialize()
        self.assertEqual(["Main.class"], self.files("target/classes"))

    def test_nothing_copied_yet(self):
        self.write("src/main/resources/assets/game/hero.png")
        self.initialize()
        self.assertFalse(os.path.exists(os.path.join(self.project, "target", "classes")))


if __name__ == "__main__":
    unittest.main()
