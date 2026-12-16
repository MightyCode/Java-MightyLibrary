#!/usr/bin/env python3
"""Install the engine in the local Maven repository, for the games built on its jar.

  python tools/install.py [--online]

Runs "mvn install -DskipTests" from the root of the engine: the poms (bom, base-parent, game-parent), the library and
the test kit land in the local Maven repository (~/.m2), where a game finds them (the parent of its pom has an empty
relativePath). Offline (the dependencies already on the machine) unless --online or the variable CI is set. Maven and
its JDK are those of tools/scenario.py (MIGHTY_MVN, MIGHTY_MAVEN_JDK).

Run it again after every change of the engine that a game must see, then reload Maven in the IDE of the game.
"""
import argparse
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenario  # noqa: E402 (after the path of tools/): the paths of Maven and of its JDK

ROOT = scenario.ROOT


def install_command(mvn, environ, online=False):
    """The command that installs the engine (its tests skipped): offline unless online or in the CI."""
    offline = [] if online or environ.get("CI") else ["-o"]
    return [mvn, "-B", "-q"] + offline + ["install", "-DskipTests"]


def maven_environment(environ, jdk):
    """A copy of environ in which Maven runs on the JDK jdk (JAVA_HOME), environ itself when jdk is empty."""
    environment = dict(environ)
    if jdk:
        environment["JAVA_HOME"] = jdk
    return environment


def install(online=False):
    """Installs the engine; False when Maven fails (its output is printed). Raises OSError when Maven cannot be run."""
    command = install_command(scenario.MVN, os.environ, online)
    print("install: %s" % " ".join(command[1:]), flush=True)
    result = subprocess.run(command, cwd=ROOT, env=maven_environment(os.environ, scenario.MAVEN_JDK))
    if result.returncode != 0:
        print("install: the engine is not installed (Maven, exit code %d)" % result.returncode, file=sys.stderr)
        return False
    print("install: the engine is installed in the local Maven repository")
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--online", action="store_true",
                        help="let Maven download what is missing (by default offline, except in the CI)")
    args = parser.parse_args()
    try:
        return 0 if install(args.online) else 1
    except OSError as e:
        print("install: cannot run Maven (%s, MIGHTY_MVN): %s" % (scenario.MVN, e), file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
