#!/usr/bin/env python3
"""Reference images of the image tests (ReferenceImages of the test kit): the tests of the demo
(ReferenceImagesGLTest) and the GL tests of the kit (VectorShapeBatchGLTest...), one series per module.

Usage:
    python tools/references.py --key                    # the key of the series of this machine (runs GLContextTest)
    python tools/references.py --update                 # the captures of this machine become its series (both modules)
    python tools/references.py --update --module kit    # the same for one module: demo, kit or all (default)
    python tools/references.py --update --test Class    # the same for one test class (of the modules chosen)
    python tools/references.py --from-ci [RUN_ID]       # the series of the CI (linux-mesa-llvmpipe, any processor of
                                                        # its runner) from the artifacts "references-*" of the
                                                        # last failed run of the current branch (--module as well)
The test classes of a module are the ones whose source calls ReferenceImages.assertMatches (no list to keep; the
tests of ReferenceImages itself excluded).
A window opens hidden for the tests. Read the changed images (git diff) before committing them.
Machine specific paths: see tools/scenario.py.
"""
import argparse
import glob
import os
import re
import shutil
import subprocess
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenario  # noqa: E402

ROOT = scenario.ROOT
# The modules that have a series of references: name -> folder of the module (its series in
# src/test/resources/references, its failed comparisons in target/references)
MODULES = {
    "demo": "demo",
    "kit": "mightylib-test",
}
# The series of the CI: llvmpipe, one series for the Intel and AMD processors of the runners (RendererKey)
CI_KEY = "linux-mesa-llvmpipe"
# One artifact for each part of the tests of the CI that failed: references-engine, references-demo...
ARTIFACTS = "references-*"
ASSERT_CALL = "ReferenceImages.assertMatches"
# The name of the engine before the message while two engines or more run in the JVM: "--[name] Reference ..."
KEY_LINE = re.compile(r"^--(?:\[[^\]\n]*\] )?Reference key: (\S+)", re.MULTILINE)
REFERENCE_LINE = re.compile(r"^--(?:\[[^\]\n]*\] )?Reference (updated|unchanged) .*$", re.MULTILINE)


def series(module):
    return os.path.join(ROOT, MODULES[module], "src", "test", "resources", "references")


def test_classes(module):
    """The test classes of the module that compare images: their source calls ReferenceImages.assertMatches."""
    sources = os.path.join(ROOT, MODULES[module], "src", "test", "java")
    found = []
    for folder, _, names in os.walk(sources):
        for name in names:
            if not name.endswith(".java"):
                continue
            with open(os.path.join(folder, name), encoding="utf-8") as source:
                text = source.read()
                # Not the tests of ReferenceImages itself (they set its properties and use their own folder)
                if ASSERT_CALL in text and "ReferenceImages.UPDATE_PROPERTY" not in text:
                    found.append(name[:-len(".java")])
    return sorted(found)


def maven(*arguments):
    environment = dict(os.environ)
    if scenario.MAVEN_JDK:
        environment["JAVA_HOME"] = scenario.MAVEN_JDK
    result = subprocess.run([scenario.MVN, "-B", "-q", *arguments], cwd=ROOT, env=environment, capture_output=True,
                            text=True, encoding="utf-8", errors="replace")
    output = result.stdout + result.stderr
    if result.returncode != 0:
        print("Maven failed:\n" + output[-3000:])
        sys.exit(1)
    return output


def key():
    output = maven("test", "-pl", "mightylib-test", "-am", "-Dtest=GLContextTest",
                   "-Dsurefire.failIfNoSpecifiedTests=false")
    found = KEY_LINE.search(output)
    if not found:
        print("No key printed: GLContextTest skipped (no OpenGL here?)")
        sys.exit(1)
    print(found.group(1))


def update(modules, test):
    for module in modules:
        classes = test_classes(module)
        if test:
            classes = [name for name in classes if name == test]
        if not classes:
            print("--" + module + ": no test class compares images" + (" (" + test + ")" if test else ""))
            continue
        output = maven("test", "-pl", MODULES[module], "-am", "-Dtest=" + ",".join(classes),
                       "-Dsurefire.failIfNoSpecifiedTests=false", "-Dmightylib.test.updateReferences=true")
        lines = [line.group(0) for line in REFERENCE_LINE.finditer(output)]
        for line in lines:
            print(line)
        if not lines:
            print("--" + module + ": no reference written, no test of " + ", ".join(classes) + " compared an image")
    git_status(modules)


def git_status(modules):
    paths = [os.path.relpath(series(module), ROOT) for module in modules]
    status = subprocess.run(["git", "status", "--short", "--", *paths], cwd=ROOT, capture_output=True, text=True)
    print(status.stdout.strip() or "References unchanged in git")


def gh(*arguments):
    try:
        result = subprocess.run(["gh", *arguments], cwd=ROOT, capture_output=True, text=True)
    except FileNotFoundError:
        print("gh (GitHub CLI) not found")
        sys.exit(1)
    if result.returncode != 0:
        print("gh " + " ".join(arguments) + " failed:\n" + result.stderr.strip())
        sys.exit(1)
    return result.stdout.strip()


def last_failed_run():
    branch = subprocess.run(["git", "branch", "--show-current"], cwd=ROOT, capture_output=True,
                            text=True).stdout.strip()
    run = gh("run", "list", "--branch", branch, "--status", "failure", "--limit", "1", "--json", "databaseId",
             "--jq", ".[0].databaseId")
    if not run:
        print("No failed run of the CI on the branch " + branch)
        sys.exit(1)
    return run


def ci_captures(folder, module):
    """The folders of the captures of a module among the artifacts downloaded in folder, one folder each: an artifact
    holds <module>/target/references/<key>/<name>.actual.png (the workflow uploads */target/references/)."""
    return sorted(glob.glob(os.path.join(glob.escape(folder), "*", MODULES[module], "target", "references", CI_KEY)))


def from_ci(run, modules):
    run = run or last_failed_run()
    with tempfile.TemporaryDirectory(prefix="mightylib-references-") as folder:
        gh("run", "download", run, "--pattern", ARTIFACTS, "--dir", folder)
        copied = 0
        for module in modules:
            target = os.path.join(series(module), CI_KEY)
            for source in ci_captures(folder, module):
                for name in sorted(os.listdir(source)):
                    if not name.endswith(".actual.png"):
                        continue
                    os.makedirs(target, exist_ok=True)
                    reference = name[:-len(".actual.png")] + ".png"
                    shutil.copyfile(os.path.join(source, name), os.path.join(target, reference))
                    print("--Reference from the CI " + module + ": " + CI_KEY + "/" + reference)
                    copied += 1
    if not copied:
        print("No capture of the series " + CI_KEY + " for " + ", ".join(modules) + " in the artifacts " + ARTIFACTS
              + " of the run " + run)
        sys.exit(1)
    git_status(modules)


def main():
    parser = argparse.ArgumentParser(description="Reference images of the image tests")
    actions = parser.add_mutually_exclusive_group(required=True)
    actions.add_argument("--key", action="store_true", help="print the key of the series of this machine")
    actions.add_argument("--update", action="store_true", help="the captures of this machine become its series")
    actions.add_argument("--from-ci", nargs="?", const="", metavar="RUN_ID",
                         help="the series " + CI_KEY + " from the artifact of a failed run of the CI")
    parser.add_argument("--module", choices=[*MODULES, "all"], default="all",
                        help="the module whose series changes (--update, --from-ci): demo, kit or all (default)")
    parser.add_argument("--test", help="one test class for --update (default: every class of the module that "
                                       "compares images)")
    arguments = parser.parse_args()
    modules = list(MODULES) if arguments.module == "all" else [arguments.module]

    if arguments.key:
        key()
    elif arguments.update:
        update(modules, arguments.test)
    else:
        from_ci(arguments.from_ci, modules)


if __name__ == "__main__":
    main()
