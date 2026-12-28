#!/usr/bin/env python3
"""Run a scenario on the game in one call: compile, launch, send commands, summarize, exit.

Usage:
    python tools/scenario.py "scene Sprites2D" wait-loaded gl "input key T" stats
    python tools/scenario.py --attach "stats"          # use an already running game
    python tools/scenario.py --no-compile "scene" ...  # skip compilation
    python tools/scenario.py --modulepath "scene" ...  # run the game as a Java module (default: classpath)
    python tools/scenario.py --project ../my-game wait-loaded "?gl summary"
                                                       # run a game built on the engine instead of the demo
    python tools/scenario.py --packaged demo/target/game-folder/out/mightylib-demo wait-loaded
                                                       # run the executable of a game folder, as its player does
    python tools/scenario.py --jfr "scene Stress2D" wait-loaded "input key K" sleep:5
                                                       # record a Java Flight Recorder profile, summarized at the end

Steps are game commands (see `help` in the game) plus:
    wait-loaded                     wait until any scene change (command or game) is done and the scene is loaded
    sleep:SECONDS                   wait, for example sleep:0.5
    leakcheck SCENE [N] [VIA]       load SCENE, do one round trip through VIA (default Menu2D) to warm up,
                                    count, do N round trips (default 2), count again and
                                    print "no leak" or only the counters that changed (OpenGL objects,
                                    sounds across scenes) and change again over N more round trips; a scene
                                    with its words between quotes:
                                    leakcheck 'room prototype 0' 3 menu
                                    (the window of the tweaks is closed during the check, opened again after;
                                    each scene stays until its SVG geometries and images are made; the cursor is
                                    simulated out of the window, where it stays until the mouse moves)
    log PATTERN [N]                 last N lines (default 10) of the game log matching the regex PATTERN
                                    ("log level ..." and "log file" are the command log of the game)
    drag X1 Y1 X2 Y2 [--hold S]     press the left button at X1 Y1, move to X2 Y2 in steps during S seconds
                                    (default 0.5, "1s" accepted), release; the cursor stays at X2 Y2

Output is short: a successful step prints "ok" only (and the file of a screenshot); prefix a step with "?" to
see its whole answer, for example "?gl summary". Failures always print the whole answer.
Then the problems the engine received (command "problems": errors and warnings sent through its Logger), the
problems that came after the last "problems" (shutdown), read in the file the engine writes them to
(-Dmightylib.problems.file, next to the log), identical problems counted once, and the exit code of the game (a crash
before the engine, an exception of the main thread, an exit with error).
Without result after --timeout seconds (20 by default) the game is considered blocked: the scenario stops.
The game is killed after --max-duration seconds whatever it is doing.
Exit code: 0 if every step succeeded, the engine received no error and the game exited without error, 1 otherwise.

--project FOLDER launches the Maven project of FOLDER (a game on the jar of the engine, installed by tools/install.py)
instead of the demo: built offline in its folder (compile and its runtime classpath in FOLDER/target/classpath.txt,
computed again when its pom or the installed engine changes), started by the class of the property
mightylib.mainClass of its pom (the module of its module-info.java with --modulepath), FOLDER as working directory.
The steps, the summary and the problems are the same.

--packaged FOLDER launches the executable of a game folder (mvn -P game-folder package) with the Java it holds, from an
empty working directory and with an empty folder of the player (target/scenario-packaged-<pid>, deleted at the end).
Nothing is built. The game must be in debug mode (the steps go through its debug server). The options of the JVM go
through JAVA_TOOL_OPTIONS, the message box of a failure is off. On top of the usual checks, the log of the session must
be in the folder of the player, and nothing in the working directory.

Machine specific paths can be changed with the environment variables MIGHTY_JAVA (java used to run the game),
MIGHTY_MVN (maven executable), MIGHTY_MAVEN_JDK (JAVA_HOME used by maven) and MIGHTY_MAVEN_REPO (local Maven
repository, default ~/.m2/repository).
"""
import argparse
import dataclasses
import json
import math
import os
import re
import shlex
import shutil
import signal
import subprocess
import sys
import threading
import time
from xml.etree import ElementTree

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mighty  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if os.name == "nt":
    _DEFAULT_JAVA = "C:/Autres/## Librairies ##/javajdk/bin/java"
    _DEFAULT_MVN = "D:/Program Files/JetBrains/IntelliJ IDEA Community Edition 2024.2.3/plugins/maven-plugin/lib/maven3/bin/mvn.cmd"
    _DEFAULT_MAVEN_JDK = os.path.expanduser("~/.jdks/ms-21.0.9")
else:
    # Linux: java and mvn from the PATH, maven keeps the JAVA_HOME of the environment
    _DEFAULT_JAVA = "java"
    _DEFAULT_MVN = "mvn"
    _DEFAULT_MAVEN_JDK = os.environ.get("JAVA_HOME")
JAVA = os.environ.get("MIGHTY_JAVA", _DEFAULT_JAVA)
MVN = os.environ.get("MIGHTY_MVN", _DEFAULT_MVN)
MAVEN_JDK = os.environ.get("MIGHTY_MAVEN_JDK", _DEFAULT_MAVEN_JDK)
MAIN_CLASS = "io.github.mightycode.mightylibdemo.main.Main"
MAIN_MODULE = "io.github.mightycode.mightylibdemo"
# The engine installed by tools/install.py: its group in the local Maven repository (MIGHTY_MAVEN_REPO when it is
# not the default one, as -Dmaven.repo.local or the localRepository of settings.xml)
MAVEN_REPO = os.environ.get("MIGHTY_MAVEN_REPO", os.path.expanduser("~/.m2/repository"))
INSTALLED_ENGINE = os.path.join(MAVEN_REPO, "io", "github", "mightycode")
# The property of the pom of a game that names its main class (game-parent: mvn exec:java and the complete jar)
MAIN_CLASS_PROPERTY = "mightylib.mainClass"
# The launched game writes there the port of its debug server (the first free one from 7777):
# one file per scenario, so that several games and scenarios can run at the same time
PORT_FILE = os.path.join(ROOT, "target", f"scenario-{os.getpid()}.port")
PORT_FILE_PROPERTY = "mightylib.debugServer.portFile"
MONITOR_PROPERTY = "mightylib.window.monitor"
PLATFORM_PROPERTY = "mightylib.glfw.platform"
# Always off: the display the player chose in the game (a fullscreen, a screen) would change every check
PLAYER_DISPLAY_PROPERTY = "mightylib.window.player_display"
STRICT_RESOURCES_PROPERTY = "mightylib.resources.strict"
NO_CURSOR_CAPTURE_PROPERTY = "mightylib.input.noCursorCapture"
# The engine writes there every problem of its Logger channel, one JSON line each, up to the end of its shutdown
PROBLEMS_FILE_PROPERTY = "mightylib.problems.file"


@dataclasses.dataclass(frozen=True)
class Game:
    """What a scenario builds and launches: the demo of the engine, or a Maven project (--project)."""
    folder: str  # the working directory of the game and of its Maven build
    main_class: str
    main_module: str  # None: not a Java module, --modulepath refused
    classes: str  # the compiled classes, first on the classpath
    classpath_file: str  # the runtime classpath written by Maven
    poms: tuple  # the classpath is computed again when one of them is newer
    build_goals: tuple  # compile and write the classpath (into -Dmdep.outputFile)
    compile_goals: tuple  # compile only
    # The folder of the engine installed in the local Maven repository (None: the demo, built in the reactor): the
    # classpath is computed again when one of its files is newer (an install changes the dependencies of the game)
    installed_engine: str = None


def demo_game():
    """The demo, built in the reactor of the engine."""
    poms = tuple(os.path.join(ROOT, folder, "pom.xml")
                 for folder in ("", "bom", "base-parent", "game-parent", "mightylib", "mightylib-test", "demo"))
    # Built in the reactor with the compilation: the library is then its classes folder, not a jar of the local
    # repository (test-compile: the test kit mightylib-test, a test dependency of the demo, must be resolved too).
    # Every module of the reactor writes the file, the demo last: its runtime classpath, natives included.
    return Game(ROOT, MAIN_CLASS, MAIN_MODULE, os.path.join(ROOT, "demo", "target", "classes"),
                os.path.join(ROOT, "target", "classpath.txt"), poms,
                ("test-compile", "dependency:build-classpath", "-pl", "demo", "-am"), ("compile",))


def _local_name(tag):
    return tag.rsplit("}", 1)[-1]


def pom_main_class(pom_text):
    """The value of the property mightylib.mainClass of a pom (with or without the namespace of Maven), None when
    the pom does not define it. Raises ElementTree.ParseError on an invalid pom."""
    project = ElementTree.fromstring(pom_text)
    for child in project:
        if _local_name(child.tag) == "properties":
            for prop in child:
                if _local_name(prop.tag) == MAIN_CLASS_PROPERTY and prop.text and prop.text.strip():
                    return prop.text.strip()
    return None


# Strings first (a comment marker inside a string), then the comments of Java
_JAVA_SKIPPED = re.compile(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/', re.S)
_MODULE_DECLARATION = re.compile(r"\b(?:open\s+)?module\s+([A-Za-z_$][\w$]*(?:\s*\.\s*[A-Za-z_$][\w$]*)*)\s*\{")


def module_name(module_info_text):
    """The name of the module declared by a module-info.java (comments, annotations and imports skipped), None when
    the text declares none."""
    code = _JAVA_SKIPPED.sub(lambda match: '""' if match.group().startswith('"') else " ", module_info_text)
    match = _MODULE_DECLARATION.search(code)
    return re.sub(r"\s+", "", match.group(1)) if match else None


def _read(path):
    with open(path, encoding="utf-8") as file:
        return file.read()


def project_game(folder):
    """The Maven project of folder (a game on the jar of the engine): its main class read in its pom, its module in
    src/main/java/module-info.java (None without one). Raises ValueError when folder is not such a project."""
    folder = os.path.abspath(folder)
    pom = os.path.join(folder, "pom.xml")
    if not os.path.isfile(pom):
        raise ValueError(f"{folder}: no pom.xml")
    try:
        main_class = pom_main_class(_read(pom))
    except ElementTree.ParseError as error:
        raise ValueError(f"{pom}: invalid pom ({error})")
    if main_class is None:
        raise ValueError(f"{pom}: no property {MAIN_CLASS_PROPERTY} (the class that starts the game)")
    module_info = os.path.join(folder, "src", "main", "java", "module-info.java")
    main_module = module_name(_read(module_info)) if os.path.isfile(module_info) else None
    return Game(folder, main_class, main_module, os.path.join(folder, "target", "classes"),
                os.path.join(folder, "target", "classpath.txt"), (pom,),
                ("compile", "dependency:build-classpath"), ("compile",), INSTALLED_ENGINE)


def game_classpath(game, classpath_text):
    """The classpath of the game: its classes, then the runtime classpath written by Maven."""
    return game.classes + os.pathsep + classpath_text.strip()


# Jars that stay on the class path when the game runs as a module: the natives of Lua and the loader that extracts
# them. LuaJava reads the library as a resource through the class of that loader, which only sees its own module once
# it is a named one (docs/architecture/scripts.md).
CLASS_PATH_ONLY = ("lua54-platform-", "jnigen-loader-", "jnigen-commons-")


def launch_target(game, classpath, module_path):
    """The arguments of java that start the game, after its options: on the classpath, or as a module."""
    if module_path:
        # The same entries as a module path, but CLASS_PATH_ONLY. ALL-MODULE-PATH: the natives of LWJGL are modules
        # that nothing requires (org.lwjgl.natives...), they must be resolved to be found
        modules, classes = [], []
        for entry in classpath.split(os.pathsep):
            (classes if os.path.basename(entry).startswith(CLASS_PATH_ONLY) else modules).append(entry)
        target = ["--module-path", os.pathsep.join(modules), "--add-modules", "ALL-MODULE-PATH"]
        if classes:
            target += ["-cp", os.pathsep.join(classes)]
        return target + ["--module", game.main_module + "/" + game.main_class]
    return ["-cp", classpath, game.main_class]


def run_maven(folder, *goals):
    environment = dict(os.environ)
    if MAVEN_JDK:
        environment["JAVA_HOME"] = MAVEN_JDK
    result = subprocess.run([MVN, "-q", *goals], cwd=folder, env=environment, capture_output=True, text=True)
    if result.returncode != 0:
        print("Maven failed:\n" + (result.stdout + result.stderr)[-3000:])
        sys.exit(1)


def _newest_file(folder):
    """The last modification time of the newest file under folder, 0 when it has none (or does not exist). A file
    removed during the walk (an install running at the same time) is skipped."""
    newest = 0
    for directory, _, files in os.walk(folder):
        for name in files:
            try:
                newest = max(newest, os.path.getmtime(os.path.join(directory, name)))
            except OSError:
                pass
    return newest


def classpath_outdated(game):
    """Whether the runtime classpath of game must be computed again: missing or empty, older than one of its poms, or
    older than a file of the installed engine (every file: an install keeps the date of the poms it copies, but
    writes its maven-metadata-local.xml again)."""
    classpath_file = game.classpath_file
    if not os.path.exists(classpath_file) or os.path.getsize(classpath_file) == 0:
        return True
    newest = max(map(os.path.getmtime, game.poms))
    if game.installed_engine:
        newest = max(newest, _newest_file(game.installed_engine))
    return os.path.getmtime(classpath_file) < newest


def prepare(game, compile_sources):
    classpath_file = game.classpath_file
    if classpath_outdated(game):
        # Written to a temporary file, kept only when the whole build succeeded: a failed build would otherwise leave
        # the classpath of another module (empty for the poms), reused by the next scenarios
        temporary = classpath_file + ".tmp"
        if os.path.exists(temporary):
            os.remove(temporary)
        os.makedirs(os.path.dirname(classpath_file), exist_ok=True)
        run_maven(game.folder, "-o", *game.build_goals, "-DincludeScope=runtime", "-Dmdep.outputFile=" + temporary)
        os.replace(temporary, classpath_file)
    elif compile_sources:
        run_maven(game.folder, "-o", *game.compile_goals)


JFR_FILE = os.path.join(ROOT, "target", "jfr", "scenario.jfr")


def jfr_options(path):
    # Inlined frames kept (DebugNonSafepoints), the "profile" settings (20 ms method samples, allocation samples)
    return ["-XX:+UnlockDiagnosticVMOptions", "-XX:+DebugNonSafepoints",
            f"-XX:StartFlightRecording=filename={path},settings=profile,dumponexit=true"]


def java_options(log_path, monitor, strict=False, capture_mouse=False, platform=None, defines=(), jfr_path=None):
    """The options of the JVM of the game launched; the files of its previous run are deleted."""
    if os.path.exists(PORT_FILE):
        os.remove(PORT_FILE)
    # The game has a working directory of its own
    problems_path = os.path.abspath(problems_file(log_path))
    # The folder target does not exist in a fresh clone launched without compiling it
    for path in (PORT_FILE, log_path):
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    if os.path.exists(problems_path):
        os.remove(problems_path)

    options = [f"-D{PORT_FILE_PROPERTY}={PORT_FILE}", f"-D{PROBLEMS_FILE_PROPERTY}={problems_path}",
               f"-D{PLAYER_DISPLAY_PROPERTY}=off"]
    if monitor:
        options.append(f"-D{MONITOR_PROPERTY}={monitor}")
    if platform:
        options.append(f"-D{PLATFORM_PROPERTY}={platform}")
    if strict:
        options.append(f"-D{STRICT_RESOURCES_PROPERTY}=true")
    if not capture_mouse:
        # The mouse of the user stays free while the game runs (3D scenes would capture it)
        options.append(f"-D{NO_CURSOR_CAPTURE_PROPERTY}=true")
    options.extend(f"-D{define}" for define in defines)
    if jfr_path:
        jfr_path = os.path.abspath(jfr_path)
        os.makedirs(os.path.dirname(jfr_path), exist_ok=True)
        if os.path.exists(jfr_path):
            os.remove(jfr_path)
        options.extend(jfr_options(jfr_path))
    return options


def launch(game, log_path, options, module_path=False):
    target = launch_target(game, game_classpath(game, _read(game.classpath_file)), module_path)
    log = open(log_path, "w", encoding="utf-8")
    return subprocess.Popen([JAVA, *options, *target], cwd=game.folder,
                            stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT)


# ---- A game folder (--packaged) ----

ERROR_DIALOG_PROPERTY = "mightylib.errorDialog"


def packaged_executable(folder, windows=os.name == "nt"):
    """The executable of a game folder made by the profile game-folder: the only .exe of its root on Windows, the only
    file of its bin/ on Linux. Raises ValueError without it."""
    place = os.path.abspath(folder) if windows else os.path.join(os.path.abspath(folder), "bin")
    names = [name for name in (os.listdir(place) if os.path.isdir(place) else ())
             if os.path.isfile(os.path.join(place, name)) and (not windows or name.lower().endswith(".exe"))]
    if len(names) != 1:
        raise ValueError(f"{place}: {len(names)} executables, one expected (the folder made by mvn -P game-folder"
                         " package)")
    return os.path.join(place, names[0])


def tool_options(options):
    """The options as the variable JAVA_TOOL_OPTIONS, where a space separates two options outside quotes
    (double or single: an apostrophe opens one)."""
    for option in options:
        if '"' in option:
            raise ValueError(f"an option of the JVM with a quote can't be given to a packaged game: {option}")
    return " ".join(f'"{option}"' if re.search(r"[\s']", option) else option for option in options)


class PackagedRun:
    """The folders of one run of a packaged game: its working directory, and the one where the system keeps the data of
    the applications of its user."""

    def __init__(self, folder):
        self.folder = folder
        self.work = os.path.join(folder, "work")
        self.data = os.path.join(folder, "data")
        for path in (self.work, self.data):
            os.makedirs(path)

    def environment(self, options, environ, windows=os.name == "nt"):
        return dict(environ, JAVA_TOOL_OPTIONS=tool_options(options),
                    **{"APPDATA" if windows else "XDG_DATA_HOME": self.data})

    def problems(self):
        """What the run should not have done, or did not do (texts)."""
        found = []
        logs = [name for name in sorted(os.listdir(self.data))
                if os.path.isfile(os.path.join(self.data, name, "logs", "latest.log"))]
        if not logs:
            found.append("no log in the folder of the player")
        written = sorted(os.listdir(self.work))
        if written:
            found.append("written in the working directory: " + ", ".join(written))
        return found


def launch_packaged(executable, run, log_path, options):
    options = [*options, f"-D{ERROR_DIALOG_PROPERTY}=false"]
    log = open(log_path, "w", encoding="utf-8")
    # A group of its own: the launcher may run the game in a second process (kill)
    return subprocess.Popen([executable], cwd=run.work, env=run.environment(options, os.environ),
                            stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT,
                            start_new_session=os.name != "nt")


def kill(process):
    """Kills the game with the processes it started: the launcher of a packaged game waits for a second one."""
    if os.name == "nt":
        subprocess.run(["taskkill", "/T", "/F", "/PID", str(process.pid)], capture_output=True)
    elif os.getpgid(process.pid) == process.pid:
        os.killpg(process.pid, signal.SIGKILL)
    process.kill()


def wait_port(process, timeout):
    # Port chosen by the launched game, None if it exited or did not start its server in time
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline and process.poll() is None:
        try:
            with open(PORT_FILE, encoding="utf-8") as file:
                text = file.read().strip()
            if text:
                return int(text)
        except (OSError, ValueError):
            pass
        time.sleep(0.2)
    return None


def compact(answer):
    status = "ok " if answer.get("success") else "ERR"
    text = status + " " + answer.get("message", "").replace("\n", " | ")
    if "data" in answer:
        text += " " + json.dumps(answer["data"], separators=(",", ":"), ensure_ascii=False)
    return text


def wait_loaded(connection, reader, timeout):
    # The game decides: no scene change pending (asked by a command or by the game itself, menu, input) and the
    # current scene loaded. It answers an error at its own timeout, before the socket gives up
    seconds = max(1, math.ceil(timeout))
    answer = mighty.send(connection, reader, f"wait loaded --timeout {seconds}", seconds + 5)
    return answer, not answer.get("success", False)


def short(answer):
    # Successful answer reduced to what is needed to go on: the file of a screenshot
    data = answer.get("data", {})
    text = "ok"
    if "path" in data:
        text += " " + data["path"]
    return text


def gl_snapshot(connection, reader, timeout):
    # OpenGL counters once the waiting GL elements are loaded and the SVG geometries built (an SVG renderer takes its
    # batch program at its first draw, once its geometry is built on the workers: without that wait, a count taken
    # before and one after that draw differ by one); names lose their "#id" suffix (renderer ids change)
    deadline = time.monotonic() + timeout
    svg_built = False
    while True:
        svg = mighty.send(connection, reader, "svg cache")
        svg_building = svg.get("success") and svg.get("data", {}).get("pendingBuilds", 0) > 0
        if svg_building:
            svg_built = True
        else:
            if svg_built:
                # A few frames for the renderers to draw the geometry built
                time.sleep(0.25)
                svg_built = False
                continue
            data = mighty.send(connection, reader, "gl").get("data", {})
            shared = data.get("sharedElements", {})
            if shared.get("waitingToLoad", 0) == 0:
                break
        if time.monotonic() > deadline:
            data = mighty.send(connection, reader, "gl").get("data", {})
            shared = data.get("sharedElements", {})
            break
        time.sleep(0.25)

    counters = {}
    for name, count in data.get("glObjects", {}).items():
        counters["gl." + name] = count
    for name, count in data.get("retainedObjects", {}).items():
        counters["retained." + name] = count
    for kind, elements in shared.items():
        if isinstance(elements, dict):
            for name, references in elements.items():
                key = f"{kind}.{re.sub(r'#[0-9]+$', '', name)}"
                counters[key] = counters.get(key, 0) + references
    return counters


def leak_snapshot(connection, reader, timeout):
    # The OpenGL counters and the sounds across scenes (the others stop with their scene)
    counters = gl_snapshot(connection, reader, timeout)
    data = mighty.send(connection, reader, "sounds").get("data", {})
    counters["sound.acrossScenes"] = data.get("acrossScenes", 0)
    counters["sound.keptStreams"] = data.get("keptStreams", 0)
    counters["sound.openStreams"] = data.get("openStreams", 0)
    return counters


def change_scene(connection, reader, timeout, scene):
    answer = mighty.send(connection, reader, "scene " + scene)
    if not answer.get("success"):
        return answer, False
    answer, timed_out = wait_loaded(connection, reader, timeout)
    if not timed_out:
        wait_svg_made(connection, reader, timeout)
    return answer, not timed_out


# Polls of "svg cache" and "svg atlas" in a row with nothing left to build or make before a scene counts as drawn
SVG_STABLE_POLLS = 3
# The longest wait for them, in seconds: an image made again at each frame (a renderer in texture whose file plays or
# whose handles change at each frame) is always asked, the scene is then counted as it is after this time
SVG_WAIT_SECONDS = 5


def wait_svg_made(connection, reader, timeout):
    # The SVG geometries asked by the scene built and its texture images made (a few per frame, by a budget of
    # pixels): the objects their making creates and keeps while the atlas has images (work textures, the quad of the
    # layers) then exist from the same round trip on, whatever the speed of the machine. Nothing to wait for in a game
    # without SVG files (the commands answer nothing to wait for). True once made, False (a note printed) when still
    # asked at the end of the wait
    deadline = time.monotonic() + min(timeout, SVG_WAIT_SECONDS)
    stable = 0
    while True:
        cache = mighty.send(connection, reader, "svg cache").get("data", {})
        atlas = mighty.send(connection, reader, "svg atlas").get("data", {})
        busy = cache.get("pendingBuilds", 0) > 0 or atlas.get("pendingRequests", 0) > 0
        stable = 0 if busy else stable + 1
        if stable >= SVG_STABLE_POLLS:
            return True
        if time.monotonic() > deadline:
            print(f"  note: SVG images still asked after {min(timeout, SVG_WAIT_SECONDS):g} s (an image made again at"
                  " each frame?): counted as they are")
            return False
        time.sleep(0.1)


LEAK_CHECK_USAGE = "usage: leakcheck SCENE [N] [VIA] (a scene with its words between quotes: \"room prototype 0\")"


def leak_check_arguments(step):
    # (scene, trips, via) of a leakcheck step, None if it is invalid; the scene and VIA keep their words when
    # quoted ('...' or "..."), so that a scene with arguments is checked with them
    try:
        words = shlex.split(step)
    except ValueError:
        return None
    if len(words) < 2 or len(words) > 4 or not words[1].strip():
        return None
    trips = 2
    if len(words) > 2:
        # isdecimal, not isdigit: "²" is a digit that int() refuses
        if not words[2].isdecimal() or int(words[2]) < 1:
            return None
        trips = int(words[2])
    via = words[3] if len(words) > 3 else "Menu2D"
    if not via.strip():
        return None
    return " ".join(words[1].split()), trips, " ".join(via.split())


# Out of any window, in window pixels
CURSOR_AWAY = "input mouse -10000 -10000"


def change_scene_unhovered(connection, reader, timeout, scene):
    # The cursor away first: an element under it draws its hovered look, whose objects are made at its first draw (a
    # renderer for each look of an SVG button or row), so the mouse of the user would change the counts. Asked again
    # at each scene: a real move takes the cursor back
    mighty.send(connection, reader, CURSOR_AWAY)
    return change_scene(connection, reader, timeout, scene)


def round_trips(connection, reader, timeout, scene, via, trips):
    # trips round trips from scene to via and back; False, the error printed, when a scene does not load
    for _ in range(trips):
        for target in (via, scene):
            answer, loaded = change_scene_unhovered(connection, reader, timeout, target)
            if not loaded:
                print(f"> leakcheck {scene}\n  ERR loading {target}: {compact(answer)}")
                return False
    return True


# Title of the window of the tweaks (TweakWindowView.TITLE)
TWEAKS_WINDOW = "Tweaks"


def tweak_windows(windows):
    # The ids of the windows of the tweaks in the data of the command "windows"
    return [window["id"] for context in windows.get("contexts", []) for window in context.get("windows", [])
            if window.get("title") == TWEAKS_WINDOW]


def leak_check(connection, reader, timeout, step):
    arguments = leak_check_arguments(step)
    if arguments is None:
        print(f"> {step}\n  ERR {LEAK_CHECK_USAGE}")
        return False
    # The window of the tweaks makes the rows that fit it: the groups of the scene created in another order (its
    # scripts loaded again) fit other rows, so its objects change without a leak. Closed during the check (its
    # objects go with it), opened again after
    tweaks = tweak_windows(mighty.send(connection, reader, "windows").get("data", {}))
    for window in tweaks:
        mighty.send(connection, reader, f"window close {window}")
    try:
        return leak_check_counts(connection, reader, timeout, *arguments)
    finally:
        if tweaks:
            mighty.send(connection, reader, "tweak window")


def changed_counters(before, after):
    return [key for key in sorted(set(before) | set(after)) if before.get(key, 0) != after.get(key, 0)]


def leak_check_counts(connection, reader, timeout, scene, trips, via):
    answer, loaded = change_scene_unhovered(connection, reader, timeout, scene)
    if not loaded:
        print(f"> leakcheck {scene}\n  ERR {compact(answer)}")
        return False
    # One round trip before the first count: an object created or released late by the first load or the first
    # unload (a shared shader, for example) is settled, so it is not seen as a leak of one
    if not round_trips(connection, reader, timeout, scene, via, 1):
        return False
    before = leak_snapshot(connection, reader, timeout)

    if not round_trips(connection, reader, timeout, scene, via, trips):
        return False
    after = leak_snapshot(connection, reader, timeout)

    note = ""
    changed = changed_counters(before, after)
    if changed:
        # A leak grows at each round trip: counted again after as many. What changed once (the mouse moved by the user
        # over the scene during a count) is only noted
        if not round_trips(connection, reader, timeout, scene, via, trips):
            return False
        last = leak_snapshot(connection, reader, timeout)
        trips *= 2
        leaks = [key for key in changed_counters(after, last) if last.get(key, 0) != before.get(key, 0)]
        if leaks:
            print(f"> leakcheck {scene}\n  LEAK after {trips} round trip(s) via {via}: "
                  + ", ".join(f"{key} {before.get(key, 0)}->{last.get(key, 0)}" for key in leaks))
            return False
        note = "; changed once: " + ", ".join(f"{key} {before.get(key, 0)}->{after.get(key, 0)}" for key in changed)
    print(f"> leakcheck {scene}  no leak ({trips} round trip(s) via {via}{note})")
    return True


# Subcommands of the game command log, sent to the game instead of the step log PATTERN
GAME_LOG_SUBCOMMANDS = ("level", "file")


def log_lines(log_path, words):
    if log_path is None or len(words) < 2:
        print("> log\n  ERR usage: log PATTERN [N], not available with --attach")
        return False
    pattern = re.compile(words[1])
    count = int(words[2]) if len(words) > 2 else 10
    with open(log_path, encoding="utf-8", errors="replace") as file:
        lines = [line.rstrip() for line in file if pattern.search(line)]
    print(f"> log {words[1]}  {len(lines)} line(s)" + ("" if len(lines) <= count else f", last {count}"))
    for line in lines[-count:]:
        print("  " + line)
    return True


DRAG_STEPS = 5
# The game reads the input once per tick: two commands in the same tick would be merged
DRAG_PAUSE = 0.2


def drag(connection, reader, words):
    usage = "usage: drag X1 Y1 X2 Y2 [--hold SECONDS]"
    args = words[1:]
    hold = 0.5
    if "--hold" in args:
        index = args.index("--hold")
        try:
            hold = float(args[index + 1].rstrip("s"))
        except (IndexError, ValueError):
            print("> drag\n  ERR " + usage)
            return False
        del args[index:index + 2]
    try:
        x1, y1, x2, y2 = (float(value) for value in args)
    except ValueError:
        print("> drag\n  ERR " + usage)
        return False

    # (command, pause after it): the whole move lasts about the hold time
    commands = [(f"input mouse {x1:g} {y1:g}", DRAG_PAUSE), ("input mouse hold", DRAG_PAUSE)]
    for i in range(1, DRAG_STEPS + 1):
        commands.append((f"input mouse {x1 + (x2 - x1) * i / DRAG_STEPS:g} {y1 + (y2 - y1) * i / DRAG_STEPS:g}",
                         hold / DRAG_STEPS))
    commands.append(("input mouse release", 0))

    for command, pause in commands:
        answer = mighty.send(connection, reader, command)
        if not answer.get("success"):
            # Never leave the button held
            mighty.send(connection, reader, "input mouse release")
            print(f"> drag\n  ERR {command}: {compact(answer)}")
            return False
        time.sleep(pause)

    print(f"> drag {x1:g} {y1:g} {x2:g} {y2:g} --hold {hold:g}  ok")
    return True


def run_steps(port, steps, timeout, log_path=None):
    success = True
    # A step "exit" may close the game: after it, a closed connection is the end of the game, not an error
    exited = False
    connection = mighty.connect(port, timeout)
    with connection:
        reader = connection.makefile("r", encoding="utf-8")
        for step in steps:
            if step.startswith("sleep:"):
                time.sleep(float(step[len("sleep:"):]))
                continue

            verbose = step.startswith("?")
            if verbose:
                step = step[1:]

            words = step.split()
            if words and words[0] == "leakcheck":
                success = leak_check(connection, reader, timeout, step) and success
                continue
            # "log level ..." and "log file" are the command log of the game
            if words and words[0] == "log" and (len(words) < 2 or words[1] not in GAME_LOG_SUBCOMMANDS):
                success = log_lines(log_path, words) and success
                continue
            if words and words[0] == "drag":
                success = drag(connection, reader, words) and success
                continue

            if words and words[0] == "exit":
                exited = True
                try:
                    answer = mighty.send(connection, reader, step)
                except OSError:
                    print(f"> {step}  game closed")
                    break
            elif step == "wait-loaded":
                answer, timed_out = wait_loaded(connection, reader, timeout)
                if timed_out:
                    print(f"> {step}\n  BLOCKED: not loaded after {timeout:g}s, scenario stopped: {compact(answer)}")
                    print("  " + compact(mighty.send(connection, reader, "gl summary")))
                    return False
            else:
                answer = mighty.send(connection, reader, step)

            if answer.get("success") and not verbose:
                print(f"> {step}  {short(answer)}")
            else:
                print(f"> {step}\n  {compact(answer)}")
            success = success and answer.get("success", False)

        try:
            success = report_problems(connection, reader, log_path) and success
        except OSError:
            if not exited:
                raise
            # A launched game: its problems file is read at the end (report_end)
            print("problems: not read, the game was closed by the step exit")
    return success


# Number of problems of the problem file the last "problems" covers: the ones after it are reported by report_end
problems_checked_lines = 0


def problems_file(log_path):
    # Next to the log: several scenarios with their own log run at the same time
    return os.path.splitext(log_path)[0] + ".problems.jsonl"


def count_lines(path):
    if path is None or not os.path.exists(path):
        return 0
    with open(path, encoding="utf-8", errors="replace") as file:
        return sum(1 for _ in file)


def report_problems(connection, reader, log_path=None):
    # The errors and warnings the engine received through its Logger; an error fails the scenario
    global problems_checked_lines
    answer = mighty.send(connection, reader, "problems")
    # A problem is written in the file before the command can count it: every problem counted is there by now
    problems_checked_lines = count_lines(problems_file(log_path)) if log_path else 0
    if not answer.get("success"):
        print(f"problems: {compact(answer)}")
        return False
    print("problems: " + answer.get("message", "").replace("\n", "\n  "))
    return answer.get("data", {}).get("errors", 0) == 0


def stop(process, port):
    try:
        if port is None:
            raise ConnectionError("no port")
        connection = mighty.connect(port, 2)
        with connection:
            mighty.send(connection, connection.makefile("r", encoding="utf-8"), "exit --all")
    except (OSError, ConnectionError, ValueError):
        pass

    try:
        process.wait(15)
    except subprocess.TimeoutExpired:
        kill(process)
        print("Game killed: it did not exit after 15 seconds")


def report_end(log_path, returncode):
    # The problems after the last "problems" (shutdown: unload of the last scene, hooks, services), which no command
    # counted, then the exit code of the game
    entries = []
    path = problems_file(log_path)
    if os.path.exists(path):
        with open(path, encoding="utf-8", errors="replace") as file:
            for index, line in enumerate(file):
                if index < problems_checked_lines or not line.strip():
                    continue
                try:
                    entries.append(json.loads(line))
                except ValueError:
                    entries.append({"level": "ERROR", "category": "scenario", "message": "unreadable: " + line.strip()})

    errors = sum(1 for entry in entries if entry.get("level") == "ERROR")
    # A repeated problem is shown once with its number of occurrences
    counts = {}
    for entry in entries:
        text = f"{entry.get('level')} [{entry.get('category')}] {entry.get('message')}"
        if entry.get("error"):
            text += ": " + entry["error"]
        counts[text] = counts.get(text, 0) + 1
    print(f"shutdown: {errors} error(s), {len(entries) - errors} warning(s)")
    for text, count in list(counts.items())[:20]:
        print("  " + text + (f"  (x{count})" if count > 1 else ""))

    success = errors == 0
    if returncode is None:
        print("game: still running")
    elif returncode != 0:
        print(f"game: exit code {returncode} ({log_path})")
        success = False
    return success


def summarize_jfr(path):
    # The recording is written when the game exits
    if not os.path.exists(path):
        print(f"jfr: no recording at {path}")
        return
    import jfr_summary
    jfr_summary.summarize(path, JAVA)


def main():
    # The Windows console code page can't print every character of the game log
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(errors="replace")

    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--port", type=int, default=7777,
                        help="port of the game for --attach (a launched game gives its own port)")
    parser.add_argument("--timeout", type=float, default=20,
                        help="seconds without result (start, answer, loading) before the game is considered blocked")
    parser.add_argument("--max-duration", type=float, default=300,
                        help="seconds after which the game is killed, whatever it is doing")
    parser.add_argument("--monitor", default="secondary",
                        help="screen of the game window: secondary (default, falls back to the primary one), primary,"
                             " largest, an index or a part of a name; empty to keep the choice of the project")
    parser.add_argument("--platform", default=None,
                        help="GLFW platform: x11, wayland (Linux; Wayland can't place windows), win32, cocoa;"
                             " by default GLFW chooses")
    parser.add_argument("--no-compile", action="store_true", help="skip the compilation")
    parser.add_argument("--modulepath", action="store_true",
                        help="launch the game as a Java module (--module-path), not on the classpath")
    parser.add_argument("--project", metavar="FOLDER",
                        help="launch the Maven project of FOLDER (a game on the jar of the engine) instead of the demo")
    parser.add_argument("--packaged", metavar="FOLDER",
                        help="launch the executable of a game folder (mvn -P game-folder package), as its player does")
    parser.add_argument("--strict", action="store_true",
                        help="a resource that fails stops the game instead of using its fallback (debug mode only)")
    parser.add_argument("--capture-mouse", action="store_true",
                        help="let the game capture the mouse (3D scenes hide and lock it); by default it stays free")
    parser.add_argument("-D", dest="defines", action="append", default=[], metavar="KEY=VALUE",
                        help="system property given to the game, for example -D mightylib.commands.access=user"
                             " (repeatable)")
    parser.add_argument("--jfr", action="store_true",
                        help="record a Java Flight Recorder profile (target/jfr/scenario.jfr) and summarize it"
                             " at the end with tools/jfr_summary.py (run it again with --since to keep the steady state)")
    parser.add_argument("--jfr-file", default=JFR_FILE, help="file of --jfr")
    parser.add_argument("--attach", action="store_true", help="use an already running game, don't launch or close it")
    parser.add_argument("--keep-open", action="store_true", help="don't close the game at the end")
    parser.add_argument("--log", default=os.path.join(ROOT, "target", "scenario.log"),
                        help="game log, give another one to run several scenarios at the same time")
    parser.add_argument("steps", nargs="*")
    args = parser.parse_args()
    mighty.ANSWER_TIMEOUT = args.timeout

    if args.attach:
        return 0 if run_steps(args.port, args.steps, args.timeout) else 1

    def options():
        return java_options(args.log, args.monitor, args.strict, args.capture_mouse, args.platform, args.defines,
                            args.jfr_file if args.jfr else None)

    packaged_run = None
    if args.packaged:
        if args.project or args.modulepath:
            parser.error("--packaged launches a folder already made: without --project nor --modulepath")
        try:
            executable = packaged_executable(args.packaged)
            packaged_run = PackagedRun(os.path.join(ROOT, "target", f"scenario-packaged-{os.getpid()}"))
            process = launch_packaged(executable, packaged_run, args.log, options())
        except (OSError, ValueError) as error:
            print(f"--packaged: {error}")
            if packaged_run:
                shutil.rmtree(packaged_run.folder, ignore_errors=True)
            return 1
    else:
        try:
            game = project_game(args.project) if args.project else demo_game()
        except (OSError, ValueError) as error:
            print(f"--project: {error}")
            return 1
        if args.modulepath and game.main_module is None:
            print(f"--modulepath: {game.folder} has no src/main/java/module-info.java")
            return 1
        prepare(game, not args.no_compile)
        process = launch(game, args.log, options(), args.modulepath)

    # A blocked game (main thread stuck, no answer) must not block the caller forever
    def kill_blocked_game():
        if process.poll() is None:
            print(f"Game killed: scenario longer than {args.max_duration:g} seconds")
            kill(process)

    watchdog = threading.Timer(args.max_duration, kill_blocked_game)
    watchdog.daemon = True
    watchdog.start()
    port = None
    try:
        port = wait_port(process, args.timeout)
        if port is None:
            print(f"BLOCKED: the game gave no debug server port after {args.timeout:g}s")
            success = False
        else:
            print(f"game: debug server on port {port}")
            success = run_steps(port, args.steps, args.timeout, args.log)
    except OSError as error:
        print(f"Can't talk to the game: {error}")
        success = False
    finally:
        watchdog.cancel()
        if not args.keep_open:
            stop(process, port)

    if os.path.exists(PORT_FILE):
        os.remove(PORT_FILE)

    end_ok = report_end(args.log, process.poll())
    if args.jfr:
        summarize_jfr(args.jfr_file)
    # A game still open keeps its folders
    if packaged_run and not args.keep_open:
        packaged_problems = packaged_run.problems()
        for problem in packaged_problems:
            print("packaged: " + problem)
        end_ok = end_ok and not packaged_problems
        shutil.rmtree(packaged_run.folder, ignore_errors=True)
    return 0 if success and end_ok else 1


if __name__ == "__main__":
    sys.exit(main())
