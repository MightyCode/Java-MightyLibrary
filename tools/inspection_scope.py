#!/usr/bin/env python3
"""The scope "Branche" of IntelliJ: the files this branch changes, to inspect them alone (Code > Inspect Code >
Custom scope). The scope "Code" (.idea/scopes/Code.xml, versioned) is all the sources of the modules.

Usage:
    python tools/inspection_scope.py               # the files changed since dev, those not committed included
    python tools/inspection_scope.py --base master # since another branch

Writes .idea/scopes/Branche.xml (not versioned): run it again when the branch changes.
"""
import argparse
import os
import re
import subprocess
import sys
from xml.sax.saxutils import quoteattr

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCOPE = os.path.join(ROOT, ".idea", "scopes", "Branche.xml")
# IntelliJ cuts a module compiled for two versions of Java into one module per source folder
SOURCE_FOLDER = re.compile(r"^src/(?:main|test)/(?:java\d*|resources)/")


def git(*arguments):
    result = subprocess.run(["git", *arguments], cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
    if result.returncode != 0:
        sys.exit(result.stderr.strip())
    return [line for line in result.stdout.split("\0") if line]


def changed_files(base):
    start = git("merge-base", base, "HEAD")[0].strip()
    changed = git("diff", "--name-only", "--diff-filter=d", "-z", start)
    created = git("ls-files", "--others", "--exclude-standard", "-z")
    return sorted(path for path in {*changed, *created} if not path.startswith(".idea/"))


def paths_in_module(path, modules):
    """The paths IntelliJ may give to this file: a scope compares the path from the content root of its module, which
    is the folder of the module or one of its source folders."""
    module = max((m for m in modules if path.startswith(m + "/")), key=len, default=None)
    if module is None:
        return [path]
    inside = path[len(module) + 1:]
    in_sources = SOURCE_FOLDER.sub("", inside)
    return [inside] if in_sources == inside else [inside, in_sources]


def scope_xml(paths, modules):
    pattern = "||".join("file:" + p for p in dict.fromkeys(q for path in paths for q in paths_in_module(path, modules)))
    return ('<component name="DependencyValidationManager">\n'
            f'  <scope name="Branche" pattern={quoteattr(pattern)} />\n'
            "</component>")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--base", default="dev", help="branch the changes are counted from (default: dev)")
    arguments = parser.parse_args()
    files = changed_files(arguments.base)
    if not files:
        sys.exit(f"No file changed since {arguments.base}")
    # The lesson game is no module of the project: its files keep their path from the root
    modules = [os.path.dirname(p) for p in git("ls-files", "-z", "*/pom.xml")
               if not p.startswith("manual/getting-started/")]
    os.makedirs(os.path.dirname(SCOPE), exist_ok=True)
    with open(SCOPE, "w", encoding="utf-8", newline="\n") as out:
        out.write(scope_xml(files, modules))
    print(f"Scope Branche: {len(files)} files changed since {arguments.base} ({os.path.relpath(SCOPE, ROOT)})")


if __name__ == "__main__":
    main()
