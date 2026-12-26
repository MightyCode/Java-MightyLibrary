#!/usr/bin/env python3
"""Merges a pull request once the whole run of the CI of its last commit is green (/pr-ml, in the background).

Usage:
    python tools/merge_when_green.py 250

Waits for the run of ci.yml itself, not for the checks shown by the pull request: a job that needs others (coverage)
has no check before they end. Merges with a merge commit and deletes the remote branch; the local repository does not
change. Exit code 1, nothing merged: a red run, a commit pushed meanwhile, no run or no end in time.
"""
import argparse
import json
import os
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WORKFLOW = "ci.yml"
INTERVAL = 60
# The run is created some seconds after the push
START_TIMEOUT = 5 * 60
END_TIMEOUT = 90 * 60


def gh(*arguments):
    """The output of gh, None when it fails (its message printed): the network may come back at the next try."""
    result = subprocess.run(["gh", *arguments], capture_output=True, text=True, encoding="utf-8", cwd=ROOT)
    if result.returncode != 0:
        print("gh " + " ".join(arguments[:2]) + ": " + result.stderr.strip(), flush=True)
        return None
    return result.stdout


def query(*arguments):
    output = gh(*arguments)
    return None if output is None else json.loads(output)


def outcome(runs, waited):
    """What to do with the runs of the commit (the last one first): "merge", "wait" or the reason to stop."""
    if not runs:
        return "wait" if waited < START_TIMEOUT else "no run of the CI for this commit"
    run = runs[0]
    if run["status"] != "completed":
        return "wait" if waited < END_TIMEOUT else "the run %s does not end" % run["databaseId"]
    if run["conclusion"] == "success":
        return "merge"
    return "the run %s is red (%s)" % (run["databaseId"], run["conclusion"])


def main():
    parser = argparse.ArgumentParser(description="Merge a pull request once its CI is green")
    parser.add_argument("number", type=int)
    number = str(parser.parse_args().number)

    pull = query("pr", "view", number, "--json", "headRefOid,state,url")
    if pull is None:
        return 1
    if pull["state"] != "OPEN":
        print("%s is %s" % (pull["url"], pull["state"].lower()))
        return 0 if pull["state"] == "MERGED" else 1

    repository = pull["url"].split("/pull/")[0].split("/", 3)[3]
    commit = pull["headRefOid"]
    start = time.monotonic()
    while True:
        waited = time.monotonic() - start
        runs = query("run", "list", "--workflow", WORKFLOW, "--commit", commit, "--limit", "1",
                     "--json", "databaseId,status,conclusion")
        # gh failed: as a run that is not over yet
        action = outcome(runs, waited) if runs is not None else "wait" if waited < END_TIMEOUT else "gh fails"
        if action == "merge":
            break
        if action != "wait":
            print("Not merged: " + action)
            return 1
        time.sleep(INTERVAL)

    # -R: gh then leaves the local repository alone. Refused when the branch has another commit since: that one has its own run
    if gh("pr", "merge", number, "-R", repository, "--merge", "--delete-branch", "--match-head-commit", commit) is None:
        return 1
    print("Merged after %d min: %s" % ((time.monotonic() - start) / 60, pull["url"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
