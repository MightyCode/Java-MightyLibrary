#!/usr/bin/env python3
"""Says whether the CI already tested the same code, so that it skips its tests (job inputs of ci.yml).

Usage:
    python tools/ci_inputs.py            # tested=<commit> or tested=, in $GITHUB_OUTPUT too when it is set

The tests depend on every file but the ones of UNTESTED. A commit whose other files are those of an ancestor with a green
run of the CI has nothing new to test: a commit of docs, or the merge of a green branch into a dev that did not move. A
run that skipped its tests this way is green as well: the code it stands for passed them. Any doubt (gh fails, no
history) runs the tests.
"""
import hashlib
import json
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WORKFLOW = "ci.yml"
# Ancestors looked at, both sides of a merge
DEPTH = 60
# Read by no test of the CI (a folder ends with /). The manual and tools/tests/ are checked by their own job, always run
UNTESTED = ("docs/", ".claude/", ".idea/", "manual/en/", "manual/fr/", "manual/overrides/", "manual/mkdocs.yml",
            "tools/tests/", "CLAUDE.md", "README.md")


def is_tested(path):
    return not any(path.startswith(name) if name.endswith("/") else path == name for name in UNTESTED)


def git(*arguments, root=ROOT):
    return subprocess.run(["git", *arguments], cwd=root, capture_output=True, check=True).stdout.decode("utf-8")


def inputs(commit, root=ROOT):
    """The fingerprint of the files of a commit the tests depend on (their paths, modes and contents)."""
    digest = hashlib.sha256()
    for entry in git("ls-tree", "-r", "-z", commit, root=root).split("\0"):
        if entry and is_tested(entry.split("\t", 1)[1]):
            digest.update(entry.encode("utf-8") + b"\0")
    return digest.hexdigest()


def same_inputs(root=ROOT):
    """HEAD and its last ancestors with the same files to test, the nearest first."""
    commits = git("rev-list", "--max-count=%d" % DEPTH, "HEAD", root=root).split()
    head = inputs(commits[0], root)
    return [commit for commit in commits if inputs(commit, root) == head]


def is_green(commit):
    """Whether a whole run of the CI succeeded on this commit."""
    path = "repos/{owner}/{repo}/actions/workflows/%s/runs?head_sha=%s&status=success&per_page=1" % (WORKFLOW, commit)
    result = subprocess.run(["gh", "api", path], cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
    if result.returncode != 0:
        print("gh api: " + result.stderr.strip())
        return False
    return json.loads(result.stdout)["total_count"] > 0


def tested_commit(commits, green=is_green):
    return next((commit for commit in commits if green(commit)), "")


def main():
    try:
        commit = tested_commit(same_inputs())
    except subprocess.CalledProcessError as error:
        print("git: " + error.stderr.decode("utf-8", "replace").strip())
        commit = ""
    print("Same code already tested by the CI on " + commit if commit else "Code not tested yet: the tests run")
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as file:
            file.write("tested=" + commit + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
