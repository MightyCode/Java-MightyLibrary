"""Tests of what tools/scenario.py builds and launches (the demo or a project given by --project), without Maven nor
Java.

  python -m unittest discover -s tools/tests
"""
import os
import contextlib
import io
import json
import shutil
import socket
import sys
import tempfile
import threading
import unittest
from unittest import mock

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

    def test_module_path_keeps_the_lua_natives_on_the_class_path(self):
        demo = scenario.demo_game()
        natives = os.path.join("repo", "lua54-platform-4.2.0-natives-desktop.jar")
        loader = os.path.join("repo", "jnigen-loader-3.1.1.jar")
        commons = os.path.join("repo", "jnigen-commons-3.1.1.jar")
        classpath = os.pathsep.join(["classes", "luajava-4.2.0.jar", natives, "lua54-4.2.0.jar", loader, commons])
        self.assertEqual(["--module-path", os.pathsep.join(["classes", "luajava-4.2.0.jar", "lua54-4.2.0.jar"]),
                          "--add-modules", "ALL-MODULE-PATH",
                          "-cp", os.pathsep.join([natives, loader, commons]),
                          "--module", scenario.MAIN_MODULE + "/" + scenario.MAIN_CLASS],
                         scenario.launch_target(demo, classpath, True))

    def test_demo_in_the_engine(self):
        demo = scenario.demo_game()
        self.assertEqual(scenario.ROOT, demo.folder)
        self.assertIn(os.path.join(scenario.ROOT, "demo", "pom.xml"), demo.poms)


class LaunchFoldersTest(unittest.TestCase):
    """A fresh clone has no folder target: the game must still have where to write its port, its log and its problems."""

    def setUp(self):
        self.root = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.root, True)
        classpath = os.path.join(self.root, "game", "classpath.txt")
        write(classpath, "a.jar")
        self.game = scenario.Game(os.path.dirname(classpath), "a.Main", None, os.path.join(self.root, "classes"),
                                  classpath, (), (), ())

    def launch(self, log_path):
        port_file = os.path.join(self.root, "target", "scenario.port")
        with mock.patch.object(scenario, "PORT_FILE", port_file), \
                mock.patch.object(scenario.subprocess, "Popen") as popen:
            scenario.launch(self.game, log_path, scenario.java_options(log_path, None))
        popen.call_args.kwargs["stdout"].close()
        self.assertTrue(os.path.isdir(os.path.dirname(port_file)))

    def test_folders_of_the_port_and_of_the_log_made(self):
        log_path = os.path.join(self.root, "logs", "deep", "scenario.log")
        self.launch(log_path)
        self.assertTrue(os.path.isfile(log_path))

    def test_log_named_without_a_folder(self):
        previous = os.getcwd()
        os.chdir(self.root)
        try:
            self.launch("scenario.log")
            self.assertTrue(os.path.isfile("scenario.log"))
        finally:
            os.chdir(previous)


class PackagedTest(unittest.TestCase):
    """The folder of a game launched as its player does (--packaged)."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="scenario-test-")
        self.addCleanup(shutil.rmtree, self.tmp)

    def test_executable(self):
        write(os.path.join(self.tmp, "Tanks.exe"), "")
        write(os.path.join(self.tmp, "README.txt"), "")
        write(os.path.join(self.tmp, "app", "tool.exe"), "")
        write(os.path.join(self.tmp, "bin", "Tanks"), "")
        self.assertEqual(os.path.join(self.tmp, "Tanks.exe"), scenario.packaged_executable(self.tmp, windows=True))
        self.assertEqual(os.path.join(self.tmp, "bin", "Tanks"), scenario.packaged_executable(self.tmp, windows=False))

    def test_not_a_game_folder(self):
        with self.assertRaisesRegex(ValueError, "0 executables"):
            scenario.packaged_executable(self.tmp, windows=True)
        with self.assertRaisesRegex(ValueError, "0 executables"):
            scenario.packaged_executable(self.tmp, windows=False)

    def test_options_with_spaces_are_quoted(self):
        self.assertEqual('-Da=1 "-Db=C:\\my games\\port"', scenario.tool_options(["-Da=1", "-Db=C:\\my games\\port"]))
        # An apostrophe opens a quote too, outside double quotes
        self.assertEqual('"-Da=/home/o\'neil" -Db=1', scenario.tool_options(["-Da=/home/o'neil", "-Db=1"]))
        with self.assertRaises(ValueError):
            scenario.tool_options(['-Da="1"'])

    def test_folder_of_the_player_of_each_system(self):
        run = scenario.PackagedRun(os.path.join(self.tmp, "run"))
        environ = {"PATH": "p", "APPDATA": "mine"}
        self.assertEqual({"PATH": "p", "APPDATA": run.data, "JAVA_TOOL_OPTIONS": "-Da=1"},
                         run.environment(["-Da=1"], environ, windows=True))
        self.assertEqual({"PATH": "p", "APPDATA": "mine", "XDG_DATA_HOME": run.data, "JAVA_TOOL_OPTIONS": "-Da=1"},
                         run.environment(["-Da=1"], environ, windows=False))

    def test_relative_files_are_absolute_for_the_game(self):
        port_file = os.path.join(self.tmp, "scenario.port")
        with mock.patch.object(scenario, "PORT_FILE", port_file):
            options = scenario.java_options("game.log", None, jfr_path="missing-recording.jfr")
        prefix = f"-D{scenario.PROBLEMS_FILE_PROPERTY}="
        path = next(option for option in options if option.startswith(prefix))[len(prefix):]
        self.assertTrue(os.path.isabs(path), path)
        recording = os.path.abspath("missing-recording.jfr")
        self.assertTrue(any(f"filename={recording}," in option for option in options), options)

    def test_what_the_run_wrote(self):
        run = scenario.PackagedRun(os.path.join(self.tmp, "run"))
        self.assertEqual(["no log in the folder of the player"], run.problems())
        write(os.path.join(run.data, "Tanks", "logs", "latest.log"), "line")
        self.assertEqual([], run.problems())
        write(os.path.join(run.work, "data", "save.json"), "{}")
        self.assertEqual(["written in the working directory: data"], run.problems())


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


class ClasspathOutdatedTest(unittest.TestCase):
    """When scenario.py computes the classpath of a game again (scenario.classpath_outdated)."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="scenario-test-")
        self.addCleanup(shutil.rmtree, self.tmp)
        folder = os.path.join(self.tmp, "game")
        self.pom = os.path.join(folder, "pom.xml")
        write(self.pom, POM)
        self.engine = os.path.join(self.tmp, "repository", "io", "github", "mightycode")
        self.game = scenario.dataclasses.replace(scenario.project_game(folder), installed_engine=self.engine)
        self.metadata = os.path.join(self.engine, "mightylib-game-parent", "maven-metadata-local.xml")
        write(self.metadata, "<metadata/>")
        write(self.game.classpath_file, "a.jar")
        self.at(self.pom, 100)
        self.at(self.metadata, 100)
        self.at(self.game.classpath_file, 200)

    @staticmethod
    def at(path, mtime):
        os.utime(path, (mtime, mtime))

    def test_up_to_date(self):
        self.assertFalse(scenario.classpath_outdated(self.game))

    def test_missing_or_empty(self):
        write(self.game.classpath_file, "")
        self.assertTrue(scenario.classpath_outdated(self.game))
        os.remove(self.game.classpath_file)
        self.assertTrue(scenario.classpath_outdated(self.game))

    def test_pom_of_the_game_changed(self):
        self.at(self.pom, 300)
        self.assertTrue(scenario.classpath_outdated(self.game))

    def test_engine_installed_again(self):
        # An install keeps the date of the poms it copies (older than the classpath), but writes its metadata again:
        # the parent pom may have new dependencies (LuaJava)
        copied_pom = os.path.join(self.engine, "mightylib-game-parent", "1.1", "mightylib-game-parent-1.1.pom")
        write(copied_pom, POM)
        self.at(copied_pom, 50)
        self.assertFalse(scenario.classpath_outdated(self.game))
        self.at(self.metadata, 300)
        self.assertTrue(scenario.classpath_outdated(self.game))

    def test_file_removed_during_the_walk(self):
        # An install running at the same time removes a file between the listing and its date: skipped
        self.at(self.metadata, 300)
        real = os.path.getmtime

        def removed(path):
            if path == self.metadata:
                raise FileNotFoundError(path)
            return real(path)

        previous, os.path.getmtime = os.path.getmtime, removed
        try:
            self.assertFalse(scenario.classpath_outdated(self.game))
        finally:
            os.path.getmtime = previous

    def test_engine_not_installed(self):
        shutil.rmtree(self.engine)
        self.assertFalse(scenario.classpath_outdated(self.game))

    def test_demo_ignores_the_installed_engine(self):
        self.assertIsNone(scenario.demo_game().installed_engine)
        self.assertEqual(scenario.INSTALLED_ENGINE, scenario.project_game(os.path.dirname(self.pom)).installed_engine)


if __name__ == "__main__":
    unittest.main()


class FakeGame:
    """A debug server that answers each command with success, and closes the connection without answering when it
    receives close_on (the game ends); close_on None: it never closes (exit of a sub-window, the game goes on)."""

    def __init__(self, close_on="exit", answers=None):
        self.close_on = close_on
        # The data answered to a command, by its text ({} otherwise)
        self.answers = answers or {}
        self.commands = []
        self.server = socket.create_server(("127.0.0.1", 0))
        self.port = self.server.getsockname()[1]
        self.thread = threading.Thread(target=self.serve, daemon=True)
        self.thread.start()

    def serve(self):
        connection, _ = self.server.accept()
        with connection, connection.makefile("r", encoding="utf-8") as reader:
            for line in reader:
                command = line.strip()
                self.commands.append(command)
                if command.split()[0] == self.close_on:
                    return
                data = {"errors": 0} if command == "problems" else self.answers.get(command, {})
                # A list: its answers in turn, the last one kept
                if isinstance(data, list):
                    data = data.pop(0) if len(data) > 1 else data[0]
                connection.sendall((json.dumps({"success": True, "message": "", "data": data}) + "\n").encode())

    def close(self):
        self.server.close()
        self.thread.join(5)


class RunStepsTest(unittest.TestCase):
    def run_steps(self, game, steps):
        output = io.StringIO()
        try:
            with contextlib.redirect_stdout(output):
                success = scenario.run_steps(game.port, steps, 5)
        finally:
            game.close()
        return success, output.getvalue()

    def test_problems_read_after_the_steps(self):
        game = FakeGame()
        success, _ = self.run_steps(game, ["stats"])
        self.assertTrue(success)
        self.assertEqual(["stats", "problems"], game.commands)

    def test_game_closed_by_exit_is_not_an_error(self):
        game = FakeGame()
        success, output = self.run_steps(game, ["stats", "exit --all"])
        self.assertTrue(success)
        self.assertIn("> exit --all  game closed", output)
        self.assertIn("problems: not read", output)

    def test_exit_of_a_window_keeps_reading_the_problems(self):
        game = FakeGame(close_on=None)
        success, output = self.run_steps(game, ["exit"])
        self.assertTrue(success)
        self.assertEqual(["exit", "problems"], game.commands)
        self.assertNotIn("not read", output)

    def test_game_closed_without_exit_is_an_error(self):
        with self.assertRaises(OSError):
            self.run_steps(FakeGame(close_on="stats"), ["stats"])

    def test_leakcheck_of_a_scene_with_arguments(self):
        game = FakeGame()
        success, output = self.run_steps(game, ["leakcheck 'room prototype  0' 1 \"menu main\""])
        self.assertTrue(success)
        scenes = [command for command in game.commands if command.startswith("scene ")]
        self.assertEqual(["scene room prototype 0"] + ["scene menu main", "scene room prototype 0"] * 2, scenes)
        self.assertIn("> leakcheck room prototype 0  no leak (1 round trip(s) via menu main)", output)

    def test_leakcheck_counts_after_a_round_trip_to_warm_up(self):
        # A shader created or released late by the first load must not be counted as a leak of one
        game = FakeGame()
        success, _ = self.run_steps(game, ["leakcheck Sprites2D 1"])
        self.assertTrue(success)
        counts = [i for i, command in enumerate(game.commands) if command == "sounds"]
        scenes = [i for i, command in enumerate(game.commands) if command.startswith("scene ")]
        self.assertEqual(2, len(counts))
        self.assertEqual(3, len([i for i in scenes if i < counts[0]]))
        self.assertEqual(2, len([i for i in scenes if counts[0] < i < counts[1]]))

    def test_leakcheck_keeps_the_cursor_away_from_each_scene(self):
        # An element under the mouse of the user makes the objects of its hovered look: one more in the counts
        game = FakeGame()
        success, _ = self.run_steps(game, ["leakcheck GUIWidgets2D 1"])
        self.assertTrue(success)
        scenes = [i for i, command in enumerate(game.commands) if command.startswith("scene ")]
        self.assertEqual(5, len(scenes))
        self.assertEqual([scenario.CURSOR_AWAY] * 5, [game.commands[i - 1] for i in scenes])

    def leakcheck_counting(self, *counts):
        # A check of one round trip whose counts of a shader are these, in turn
        game = FakeGame(answers={"gl": [{"sharedElements": {"Shader": {"svg2D": count}}} for count in counts]})
        success, output = self.run_steps(game, ["leakcheck GUIWidgets2D 1"])
        return success, output, game.commands.count("sounds")

    def test_leakcheck_reports_what_changes_at_each_round_trip(self):
        success, output, counts = self.leakcheck_counting(9, 10, 11)
        self.assertFalse(success)
        self.assertIn("LEAK after 2 round trip(s) via Menu2D: Shader.svg2D 9->11", output)
        self.assertEqual(3, counts)

    def test_leakcheck_only_notes_what_changed_once(self):
        # The mouse over an element at the first count, then at the second one, and no longer after
        for taken in ((10, 9, 9), (9, 10, 9), (9, 10, 10)):
            success, output, counts = self.leakcheck_counting(*taken)
            self.assertTrue(success, taken)
            self.assertIn(f"no leak (2 round trip(s) via Menu2D; changed once: Shader.svg2D {taken[0]}->{taken[1]})",
                          output)
            self.assertEqual(3, counts)
        success, output, counts = self.leakcheck_counting(9, 9)
        self.assertTrue(success)
        self.assertIn("no leak (1 round trip(s) via Menu2D)", output)
        self.assertEqual(2, counts)

    def test_leakcheck_waits_for_the_svg_images_of_each_scene(self):
        # The images of a scene are made a few per frame: the objects of their making exist from the same round trip
        # on only if the scene stays until they are made
        game = FakeGame()
        success, _ = self.run_steps(game, ["leakcheck Vector2D 1"])
        self.assertTrue(success)
        scenes = [i for i, command in enumerate(game.commands) if command.startswith("scene ")]
        for first, after in zip(scenes, scenes[1:] + [len(game.commands)]):
            between = game.commands[first:after]
            self.assertEqual(scenario.SVG_STABLE_POLLS, between.count("svg atlas"), between)

    def test_svg_wait_ends_once_nothing_is_made_several_polls_in_a_row(self):
        game = FakeGame(answers={"svg atlas": {"pendingRequests": 0, "lastFrameRasterized": 0}})
        try:
            connection = socket.create_connection(("127.0.0.1", game.port), 5)
            with connection, connection.makefile("r", encoding="utf-8") as reader:
                scenario.wait_svg_made(connection, reader, 5)
        finally:
            game.close()
        self.assertEqual(["svg cache", "svg atlas"] * scenario.SVG_STABLE_POLLS, game.commands)

    def wait_svg(self, game, timeout):
        output = io.StringIO()
        try:
            connection = socket.create_connection(("127.0.0.1", game.port), 5)
            with connection, connection.makefile("r", encoding="utf-8") as reader, \
                    contextlib.redirect_stdout(output):
                made = scenario.wait_svg_made(connection, reader, timeout)
        finally:
            game.close()
        return made, output.getvalue()

    def test_svg_wait_goes_on_while_images_are_asked(self):
        busy = {"pendingRequests": 2}
        game = FakeGame(answers={"svg atlas": [busy, busy, {"pendingRequests": 0}]})
        made, output = self.wait_svg(game, 5)
        self.assertTrue(made)
        self.assertEqual("", output)
        self.assertEqual(2 + scenario.SVG_STABLE_POLLS, game.commands.count("svg atlas"))

    def test_svg_wait_ends_with_a_note_when_an_image_is_always_asked(self):
        # A renderer in texture whose image is made again at each frame: never stable
        game = FakeGame(answers={"svg atlas": {"pendingRequests": 1}})
        made, output = self.wait_svg(game, 0.3)
        self.assertFalse(made)
        self.assertIn("note: SVG images still asked after 0.3 s", output)

    def test_leakcheck_closes_the_window_of_the_tweaks_during_the_check(self):
        # Its rows change with the order of the groups of the scene: its objects are not counted
        windows = {"contexts": [{"windows": [{"id": 1, "title": "Game"}, {"id": 2, "title": "Tweaks"}]}]}
        game = FakeGame(answers={"windows": windows})
        success, _ = self.run_steps(game, ["leakcheck Sprites2D 1"])
        self.assertTrue(success)
        self.assertEqual(["windows", "window close 2"], game.commands[:2])
        counts = [i for i, command in enumerate(game.commands) if command == "sounds"]
        self.assertEqual("tweak window", game.commands[counts[-1] + 1])
        self.assertEqual(1, game.commands.count("tweak window"))

    def test_leakcheck_without_the_window_of_the_tweaks_opens_none(self):
        game = FakeGame()
        success, _ = self.run_steps(game, ["leakcheck Sprites2D 1"])
        self.assertTrue(success)
        self.assertNotIn("tweak window", game.commands)
        self.assertFalse([command for command in game.commands if command.startswith("window close")])

    def test_invalid_leakcheck_prints_the_usage(self):
        game = FakeGame()
        success, output = self.run_steps(game, ["leakcheck 'room prototype"])
        self.assertFalse(success)
        self.assertIn("ERR usage: leakcheck SCENE [N] [VIA]", output)
        self.assertEqual(["problems"], game.commands)


class LeakCheckArgumentsTest(unittest.TestCase):
    def test_defaults(self):
        self.assertEqual(("Sprites2D", 2, "Menu2D"), scenario.leak_check_arguments("leakcheck Sprites2D"))

    def test_scene_and_via_with_their_words(self):
        self.assertEqual(("room prototype 0", 3, "menu"),
                         scenario.leak_check_arguments('leakcheck "room prototype 0" 3 menu'))
        self.assertEqual(("DevTools2D 3", 1, "DevTools2D 12"),
                         scenario.leak_check_arguments("leakcheck 'DevTools2D 3' 1 'DevTools2D 12'"))

    def test_invalid(self):
        for step in ("leakcheck", "leakcheck ''", "leakcheck A two", "leakcheck A 0", "leakcheck A -1",
                     "leakcheck A ²", "leakcheck A 2 B C", "leakcheck 'A", "leakcheck A 2 ' '"):
            with self.subTest(step=step):
                self.assertIsNone(scenario.leak_check_arguments(step))
