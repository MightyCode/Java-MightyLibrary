#!/usr/bin/env python3
"""The slowest tests of the last run, read from the reports of Surefire (target/surefire-reports of each module).

Usage:
    python tools/slowest_tests.py                      # the 15 slowest classes and methods
    python tools/slowest_tests.py --count 30 --markdown   # as the summary of the CI
"""
import argparse
import glob
import os
import sys
import xml.etree.ElementTree as ElementTree

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def seconds(element):
    # Surefire groups the thousands: 1,234.5
    return float(element.get("time", "0").replace(",", ""))


def read(root=ROOT):
    """The classes and the methods of the reports: two lists of (seconds, name), the slowest first."""
    classes, methods = [], []
    for path in glob.glob(os.path.join(root, "**", "target", "surefire-reports", "TEST-*.xml"), recursive=True):
        suite = ElementTree.parse(path).getroot()
        name = suite.get("name").rsplit(".", 1)[-1]
        classes.append((seconds(suite), name))
        methods += [(seconds(case), name + "." + case.get("name")) for case in suite.iter("testcase")]
    return sorted(classes, reverse=True), sorted(methods, reverse=True)


def table(title, rows, markdown):
    if markdown:
        return ["", "| s | " + title + " |", "| ---: | --- |"] + ["| %.1f | `%s` |" % row for row in rows]
    return ["", "== " + title] + ["%7.1f s  %s" % row for row in rows]


def main():
    parser = argparse.ArgumentParser(description="The slowest tests of the last run")
    parser.add_argument("--count", type=int, default=15)
    parser.add_argument("--markdown", action="store_true")
    arguments = parser.parse_args()
    classes, methods = read()
    if not classes:
        print("No report in target/surefire-reports: run the tests first")
        return 1
    lines = table("Slowest classes (%d, %.0f s in all)" % (len(classes), sum(row[0] for row in classes)),
                  classes[:arguments.count], arguments.markdown)
    print("\n".join(lines + table("Slowest tests", methods[:arguments.count], arguments.markdown)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
