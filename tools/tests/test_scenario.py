"""Tests of what tools/scenario.py builds and launches (the demo or a project given by --project), without Maven nor
Java.

  python -m unittest discover -s tools/tests
"""
import os
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import scenario  # noqa: E402 (after the path of tools/)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


POM = """<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <modelVersion>4.0.0</modelVersion>
    <artifactId>my-game</artifactId>
    <properties>
        <!-- The class that starts the game -->
        <mightylib.mainClass>
            com.example.game.Main
        </mightylib.mainClass>
    </properties>
</project>
"""


class PomMainClassTest(unittest.TestCase):
    def test_property_of_the_pom(self):
        self.assertEqual("com.example.game.Main", scenario.pom_main_class(POM))

    def test_pom_without_namespace(self):
        self.assertEqual("a.B", scenario.pom_main_class(
            "<project><properties><mightylib.mainClass>a.B</mightylib.mainClass></properties></project>"))

    def test_missing_or_empty_property(self):
        self.assertIsNone(scenario.pom_main_class("<project><properties><x>a.B</x></properties></project>"))
        self.assertIsNone(scenario.pom_main_class("<project/>"))
        self.assertIsNone(scenario.pom_main_class(
            "<project><properties><mightylib.mainClass> </mightylib.mainClass></properties></project>"))

    def test_property_of_another_element_ignored(self):
        # Only the properties of the project, not those of a profile
        self.assertIsNone(scenario.pom_main_class(
            "<project><profiles><profile><properties><mightylib.mainClass>a.B</mightylib.mainClass>"
            "</properties></profile></profiles></project>"))


class ModuleNameTest(unittest.TestCase):
    def test_lesson(self):
        self.assertEqual("com.example.coins", scenario.module_name(
            "// The game as a Java module\nmodule com.example.coins {\n    requires io.github.mightycode.mightylib;\n}\n"))

    def test_comments_skipped(self):
        text = ("/* module fake.block { */\n"
                "// module fake.line {\n"
                "/**\n * The game: module fake.doc {\n */\n"
                "module /* inside */ real.name // after\n{\n}\n")
        self.assertEqual("real.name", scenario.module_name(text))

    def test_imports_annotations_and_open(self):
        text = ('import org.apiguardian.api.API;\n'
                '@API(status = API.Status.STABLE, since = "module fake { // not a comment")\n'
                'open module io.github.mightycode.historia {\n}\n')
        self.assertEqual("io.github.mightycode.historia", scenario.module_name(text))

    def test_spaces_in_the_name(self):
        self.assertEqual("a.b.c", scenario.module_name("module a . b\n.c{}"))

    def test_no_module(self):
        self.assertIsNone(scenario.module_name("// module a.b {\n"))
        self.assertIsNone(scenario.module_name(""))


class LaunchTest(unittest.TestCase):
    def test_classpath(self):
        demo = scenario.demo_game()
        classpath = scenario.game_classpath(demo, " a.jar" + os.pathsep + "b.jar\n")
        self.assertEqual(os.path.join(scenario.ROOT, "demo", "target", "classes") + os.pathsep + "a.jar"
                         + os.pathsep + "b.jar", classpath)
        self.assertEqual(["-cp", classpath, scenario.MAIN_CLASS], scenario.launch_target(demo, classpath, False))

    def test_module_path(self):
        demo = scenario.demo_game()
        self.assertEqual(["--module-path", "cp", "--add-modules", "ALL-MODULE-PATH",
                          "--module", scenario.MAIN_MODULE + "/" + scenario.MAIN_CLASS],
                         scenario.launch_target(demo, "cp", True))

    def test_demo_in_the_engine(self):
        demo = scenario.demo_game()
        self.assertEqual(scenario.ROOT, demo.folder)
        self.assertIn(os.path.join(scenario.ROOT, "demo", "pom.xml"), demo.poms)


class ProjectGameTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="scenario-test-")
        self.addCleanup(shutil.rmtree, self.tmp)
        self.folder = os.path.join(self.tmp, "my game")

    def test_project_as_a_module(self):
        write(os.path.join(self.folder, "pom.xml"), POM)
        write(os.path.join(self.folder, "src", "main", "java", "module-info.java"),
              "// The game\nmodule com.example.game {\n}\n")
        game = scenario.project_game(self.folder)
        # The working directory of the game and of its build: the folder of the project
        self.assertEqual(self.folder, game.folder)
        self.assertEqual("com.example.game.Main", game.main_class)
        self.assertEqual("com.example.game", game.main_module)
        self.assertEqual(os.path.join(self.folder, "target", "classes"), game.classes)
        self.assertEqual(os.path.join(self.folder, "target", "classpath.txt"), game.classpath_file)
        self.assertEqual((os.path.join(self.folder, "pom.xml"),), game.poms)
        self.assertEqual(["--module-path", "cp", "--add-modules", "ALL-MODULE-PATH",
                          "--module", "com.example.game/com.example.game.Main"],
                         scenario.launch_target(game, "cp", True))
        self.assertEqual(["-cp", "cp", "com.example.game.Main"], scenario.launch_target(game, "cp", False))

    def test_relative_folder_made_absolute(self):
        write(os.path.join(self.folder, "pom.xml"), POM)
        previous = os.getcwd()
        os.chdir(self.tmp)
        try:
            game = scenario.project_game("my game")
        finally:
            os.chdir(previous)
        self.assertEqual(os.path.realpath(self.folder), os.path.realpath(game.folder))
        self.assertTrue(os.path.isabs(game.folder))

    def test_project_on_the_classpath_only(self):
        write(os.path.join(self.folder, "pom.xml"), POM)
        self.assertIsNone(scenario.project_game(self.folder).main_module)

    def test_not_a_game(self):
        with self.assertRaisesRegex(ValueError, "no pom.xml"):
            scenario.project_game(self.folder)
        write(os.path.join(self.folder, "pom.xml"), "<project><artifactId>x</artifactId></project>")
        with self.assertRaisesRegex(ValueError, "mightylib.mainClass"):
            scenario.project_game(self.folder)
        write(os.path.join(self.folder, "pom.xml"), "<project>")
        with self.assertRaisesRegex(ValueError, "invalid pom"):
            scenario.project_game(self.folder)

    def test_lesson_of_the_manual(self):
        game = scenario.project_game(os.path.join(scenario.ROOT, "manual", "getting-started"))
        self.assertEqual("com.example.coins.Main", game.main_class)
        self.assertEqual("com.example.coins", game.main_module)


if __name__ == "__main__":
    unittest.main()
