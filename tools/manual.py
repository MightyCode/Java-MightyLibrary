#!/usr/bin/env python3
"""User manual (MkDocs + Material for MkDocs): build, serve, lock its Python tools.

  python tools/manual.py build [--lang en|fr]   preprocess manual/, then build target/manual/site/ (strict)
  python tools/manual.py serve [--port 8000]    build, serve on localhost, build again when manual/ changes
  python tools/manual.py lock                   regenerate tools/manual-requirements.txt (uv, universal, sha256)
  python tools/manual.py clean                  delete target/manual/

The tools live in .venv-manual/ (created with the Python that runs this script, installed from the lock file with
--require-hashes, created again when the lock file changes). --no-venv uses the running Python instead (the CI
installs the lock file in it).

The project logic is a preprocessing in this script, MkDocs only sees Markdown and its configuration: per language,
the pages of manual/<lang>/ are copied into target/manual/build/<lang>/docs/ (the French site completed by the
English pages it lacks, with a notice), each page goes through TRANSFORMS, a mkdocs.yml of the language is written
(it inherits manual/mkdocs.yml), then `mkdocs build --strict` builds target/manual/site/<VERSION>/<lang>/.
Exit codes: 0 ok, 1 build failed, 2 error (message on one line).
"""
import argparse
import dataclasses
import functools
import hashlib
import http.server
import json
import os
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANUAL_DIR = os.path.join(ROOT, "manual")
OUT_DIR = os.path.join(ROOT, "target", "manual")
BUILD_DIR = os.path.join(OUT_DIR, "build")
SITE_DIR = os.path.join(OUT_DIR, "site")
VENV_DIR = os.path.join(ROOT, ".venv-manual")
REQUIREMENTS_IN = "tools/manual-requirements.in"
REQUIREMENTS_TXT = "tools/manual-requirements.txt"
# The hash of the lock file the venv was installed from
VENV_STAMP = "manual-requirements.sha256"

# The only version of the manual before the first published version of the engine ("Distribution et versions")
VERSION = "dev"
SITE_URL = "https://mightycode.github.io/Java-MightyLibrary/"
REFERENCE_LANGUAGE = "en"
LANGUAGES = ("en", "fr")
LANGUAGE_NAMES = {"en": "English", "fr": "Français"}
# Notice at the top of a page shown in a language it is not translated to yet
FALLBACK_NOTICES = {"fr": "Cette page n'est pas encore traduite ; voici la version anglaise."}

MIN_PYTHON = (3, 11)
UV_VERSION = "0.13.10"


class ManualError(Exception):
    pass


@dataclasses.dataclass(frozen=True)
class Page:
    """A page being preprocessed: its language, its path relative to docs/ (with /), and whether it is the page of
    the reference language shown in place of a missing translation."""
    lang: str
    path: str
    fallback: bool = False


# ---------------------------------------------------------------------------------------------------------------------
# Transforms: pure functions (text, page) -> text, applied in order to every Markdown page of every language.
# The next objectives of the manual add theirs here (API links, included examples...).

def _front_matter_end(lines):
    """Index of the first line after the YAML front matter (0 without one)."""
    if lines and lines[0].rstrip() == "---":
        for i in range(1, len(lines)):
            if lines[i].rstrip() in ("---", "..."):
                return i + 1
    return 0


def fallback_notice(text, page):
    """The notice of an untranslated page, under its first title (the title stays first: it names the page)."""
    notice = FALLBACK_NOTICES.get(page.lang)
    if not page.fallback or notice is None:
        return text
    lines = text.split("\n")
    at = _front_matter_end(lines)
    while at < len(lines) and not lines[at].strip():
        at += 1
    if at < len(lines) and lines[at].startswith("# "):
        at += 1
    block = ["", '!!! note ""', "    " + notice]
    if at < len(lines) and lines[at].strip():
        block.append("")
    lines[at:at] = block
    return "\n".join(lines)


TRANSFORMS = [fallback_notice]


def apply_transforms(text, page, transforms=None):
    for transform in TRANSFORMS if transforms is None else transforms:
        text = transform(text, page)
    return text


# ---------------------------------------------------------------------------------------------------------------------
# Preprocessing

def _files(root):
    """Relative paths (with /) of the files under root."""
    found = []
    for directory, subdirs, names in os.walk(root):
        subdirs.sort()
        for name in sorted(names):
            found.append(os.path.relpath(os.path.join(directory, name), root).replace(os.sep, "/"))
    return found


def collect_files(manual_dir, lang):
    """{relative path: (source file, fallback)} of a language: its own files, completed by those of the reference
    language it lacks."""
    files = {}
    if lang != REFERENCE_LANGUAGE:
        reference = os.path.join(manual_dir, REFERENCE_LANGUAGE)
        for rel in _files(reference):
            files[rel] = (os.path.join(reference, *rel.split("/")), True)
    own = os.path.join(manual_dir, lang)
    if not os.path.isdir(own):
        raise ManualError("no pages for the language %s (%s)" % (lang, own))
    for rel in _files(own):
        files[rel] = (os.path.join(own, *rel.split("/")), False)
    return files


def stage_language(lang, manual_dir, lang_dir, transforms=None):
    """Writes the preprocessed pages of a language into lang_dir/docs/ (emptied first)."""
    docs = os.path.join(lang_dir, "docs")
    if os.path.exists(docs):
        shutil.rmtree(docs)
    for rel, (source, fallback) in sorted(collect_files(manual_dir, lang).items()):
        destination = os.path.join(docs, *rel.split("/"))
        os.makedirs(os.path.dirname(destination), exist_ok=True)
        if rel.endswith(".md"):
            with open(source, encoding="utf-8") as f:
                text = f.read()
            text = apply_transforms(text, Page(lang, rel, fallback), transforms)
            with open(destination, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        else:
            shutil.copyfile(source, destination)


def _relative(path, start):
    return os.path.relpath(path, start).replace(os.sep, "/")


def language_config(lang, manual_dir, lang_dir, site_dir):
    """The mkdocs.yml of a language: inherits manual/mkdocs.yml (MkDocs merges the mappings, a list replaces the
    parent's). Relative paths are relative to this file, the parent's included: they are all here."""
    site_path = urllib.parse.urlsplit(SITE_URL).path
    alternate = [{"name": LANGUAGE_NAMES[other], "link": "%s%s/%s/" % (site_path, VERSION, other),
                  "lang": other} for other in LANGUAGES]
    return {
        "INHERIT": _relative(os.path.join(manual_dir, "mkdocs.yml"), lang_dir),
        "docs_dir": "docs",
        "site_dir": _relative(os.path.join(site_dir, VERSION, lang), lang_dir),
        "site_url": "%s%s/%s/" % (SITE_URL, VERSION, lang),
        "theme": {"language": lang, "custom_dir": _relative(os.path.join(manual_dir, "overrides"), lang_dir)},
        "plugins": [{"search": {"lang": [lang]}}],
        "extra": {"alternate": alternate},
    }


def write_config(lang, manual_dir, lang_dir, site_dir):
    """Writes lang_dir/mkdocs.yml (JSON, which YAML reads) and returns its path."""
    path = os.path.join(lang_dir, "mkdocs.yml")
    os.makedirs(lang_dir, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Generated by tools/manual.py from manual/mkdocs.yml, do not edit\n")
        json.dump(language_config(lang, manual_dir, lang_dir, site_dir), f, indent=2, ensure_ascii=False)
        f.write("\n")
    return path


REDIRECT_PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>MightyLibrary manual</title>
<meta http-equiv="refresh" content="0; url={target}">
<link rel="canonical" href="{target}">
</head>
<body>
<p>The manual is at <a href="{target}">{target}</a>.</p>
</body>
</html>
"""


def write_root_redirect(site_dir):
    """site_dir/index.html: redirects to the reference language of the current version."""
    os.makedirs(site_dir, exist_ok=True)
    with open(os.path.join(site_dir, "index.html"), "w", encoding="utf-8", newline="\n") as f:
        f.write(REDIRECT_PAGE.format(target="%s/%s/" % (VERSION, REFERENCE_LANGUAGE)))


def write_root_404(site_dir):
    """site_dir/404.html: the 404 page of the reference language, the only one GitHub Pages shows (at the root). Its
    links are absolute (from site_url): valid there. Nothing when that language was not built."""
    page = os.path.join(site_dir, VERSION, REFERENCE_LANGUAGE, "404.html")
    if os.path.isfile(page):
        shutil.copyfile(page, os.path.join(site_dir, "404.html"))


# ---------------------------------------------------------------------------------------------------------------------
# Python environment

def _sha256(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def venv_python():
    if os.name == "nt":
        return os.path.join(VENV_DIR, "Scripts", "python.exe")
    return os.path.join(VENV_DIR, "bin", "python")


def _run(command, failure):
    if subprocess.run(command, cwd=ROOT).returncode != 0:
        raise ManualError(failure)


def _check_python():
    if sys.version_info < MIN_PYTHON:
        raise ManualError("Python %d.%d or newer is required (Material for MkDocs)" % MIN_PYTHON)


def ensure_venv(install=True):
    """The Python of .venv-manual/: created if missing; with install, (re)created and installed from the lock file
    when the venv was installed from another one."""
    _check_python()
    python = venv_python()
    stamp = os.path.join(VENV_DIR, VENV_STAMP)
    lock_file = os.path.join(ROOT, REQUIREMENTS_TXT)
    wanted = None
    if install:
        if not os.path.isfile(lock_file):
            raise ManualError("%s is missing: python tools/manual.py lock" % REQUIREMENTS_TXT)
        wanted = _sha256(lock_file)
        installed = None
        if os.path.isfile(stamp):
            with open(stamp, encoding="utf-8") as f:
                installed = f.read().strip()
        if os.path.isfile(python) and installed == wanted:
            return python
        if os.path.exists(VENV_DIR):
            # Created again rather than upgraded: no package left from an older lock file
            print("manual: %s changed, creating %s again" % (REQUIREMENTS_TXT, os.path.basename(VENV_DIR)))
            shutil.rmtree(VENV_DIR)
    if not os.path.isfile(python):
        _run([sys.executable, "-m", "venv", VENV_DIR], "cannot create the virtual environment " + VENV_DIR)
    if install:
        _run([python, "-m", "pip", "install", "--quiet", "--disable-pip-version-check", "--require-hashes",
              "-r", lock_file], "cannot install " + REQUIREMENTS_TXT)
        with open(stamp, "w", encoding="utf-8") as f:
            f.write(wanted + "\n")
    return python


def tools_python(no_venv):
    if no_venv:
        _check_python()
        return sys.executable
    return ensure_venv()


# ---------------------------------------------------------------------------------------------------------------------
# Commands

def build(langs, python):
    """Builds the languages, then the redirection and the 404 page of the root. False when MkDocs fails."""
    # The notice of Material for MkDocs at each build (end of life, MkDocs 2.0): known, see docs/decisions.md
    env = dict(os.environ, NO_MKDOCS_2_WARNING="1")
    for lang in langs:
        lang_dir = os.path.join(BUILD_DIR, lang)
        stage_language(lang, MANUAL_DIR, lang_dir)
        config = write_config(lang, MANUAL_DIR, lang_dir, SITE_DIR)
        print("manual: building %s" % lang, flush=True)
        if subprocess.run([python, "-m", "mkdocs", "build", "--strict", "--config-file", config],
                          env=env).returncode != 0:
            print("manual: the build of %s failed" % lang, file=sys.stderr)
            return False
    write_root_redirect(SITE_DIR)
    write_root_404(SITE_DIR)
    print("manual: built in %s" % _relative(SITE_DIR, ROOT))
    return True


def _snapshot(root):
    state = {}
    for directory, _, names in os.walk(root):
        for name in names:
            path = os.path.join(directory, name)
            try:
                info = os.stat(path)
            except OSError:
                continue
            state[path] = (info.st_mtime_ns, info.st_size)
    return state


class _QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, format, *args):  # noqa: A002 (name of the overridden method's parameter)
        pass


def serve(port, python):
    build(LANGUAGES, python)
    os.makedirs(SITE_DIR, exist_ok=True)
    handler = functools.partial(_QuietHandler, directory=SITE_DIR)
    try:
        server = http.server.ThreadingHTTPServer(("127.0.0.1", port), handler)
    except OSError as e:
        raise ManualError("cannot listen on port %d: %s" % (port, e))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    print("manual: http://localhost:%d/%s/%s/ (built again when manual/ changes, reload the page; Ctrl+C stops)"
          % (port, VERSION, REFERENCE_LANGUAGE), flush=True)
    state = _snapshot(MANUAL_DIR)
    try:
        while True:
            time.sleep(1)
            current = _snapshot(MANUAL_DIR)
            if current != state:
                state = current
                build(LANGUAGES, python)
    except KeyboardInterrupt:
        pass
    finally:
        server.shutdown()


def lock():
    """tools/manual-requirements.txt from tools/manual-requirements.in: every package at its exact version with its
    sha256, one file for every platform (--universal: Windows and Linux markers included)."""
    python = ensure_venv(install=False)
    _run([python, "-m", "pip", "install", "--quiet", "--disable-pip-version-check", "uv==" + UV_VERSION],
         "cannot install uv")
    _run([python, "-m", "uv", "pip", "compile", "--quiet", REQUIREMENTS_IN, "--universal", "--generate-hashes",
          "--python-version", "%d.%d" % MIN_PYTHON, "--custom-compile-command", "python tools/manual.py lock",
          "--output-file", REQUIREMENTS_TXT], "uv cannot resolve " + REQUIREMENTS_IN)
    print("manual: %s written (the venv is installed again at the next build)" % REQUIREMENTS_TXT)


def clean():
    if os.path.exists(OUT_DIR):
        shutil.rmtree(OUT_DIR)
    print("manual: %s deleted" % _relative(OUT_DIR, ROOT))


def main():
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--no-venv", action="store_true", default=argparse.SUPPRESS,
                        help="use the running Python and its packages instead of .venv-manual/")
    parser = argparse.ArgumentParser(description="User manual (MkDocs + Material for MkDocs)", parents=[common])
    commands = parser.add_subparsers(dest="command", required=True)
    build_parser = commands.add_parser("build", parents=[common], help="build target/manual/site/ (strict)")
    build_parser.add_argument("--lang", choices=LANGUAGES, help="one language only (default: all)")
    serve_parser = commands.add_parser("serve", parents=[common], help="build, serve, build again on changes")
    serve_parser.add_argument("--port", type=int, default=8000)
    commands.add_parser("lock", help="regenerate " + REQUIREMENTS_TXT)
    commands.add_parser("clean", help="delete target/manual/")
    args = parser.parse_args()
    no_venv = getattr(args, "no_venv", False)
    try:
        if args.command == "build":
            return 0 if build([args.lang] if args.lang else list(LANGUAGES), tools_python(no_venv)) else 1
        if args.command == "serve":
            serve(args.port, tools_python(no_venv))
        elif args.command == "lock":
            lock()
        else:
            clean()
        return 0
    except ManualError as e:
        print("manual: error: %s" % e, file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
