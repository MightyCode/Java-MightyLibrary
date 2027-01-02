#!/usr/bin/env python3
"""User manual (MkDocs + Material for MkDocs): build, serve, lock its Python tools.

  python tools/manual.py build [--lang en|fr] [--no-api]   Javadoc, preprocess manual/, build target/manual/site/
  python tools/manual.py serve [--port 8000] [--no-api]    build, serve on localhost, build again when manual/ changes
  python tools/manual.py translations           pages of each translation: missing, out of date, up to date
  python tools/manual.py stamp <page>...         write the fingerprint of the English page into translated pages
  python tools/manual.py affected [--base dev] [--json]   pages to read again after the changes since the base
  python tools/manual.py getting-started [--require-gl] [--game-folder]   install the engine (tools/install.py), build
                                                and test the lesson's game (and make its folder, with its own Java)
  python tools/manual.py lock                   regenerate tools/manual-requirements.txt (uv, universal, sha256)
  python tools/manual.py clean                  delete target/manual/

The tools live in .venv-manual/ (created with the Python that runs this script, installed from the lock file with
--require-hashes, created again when the lock file changes). --no-venv uses the running Python instead (the CI
installs the lock file in it).

The project logic is a preprocessing in this script, MkDocs only sees Markdown and its configuration: per language,
the pages of manual/<lang>/ are copied into target/manual/build/<lang>/docs/ (the French site completed by the
English pages it lacks, with a notice), each page goes through TRANSFORMS, a mkdocs.yml of the language is written
(it inherits manual/mkdocs.yml, with the navigation of NAV), then `mkdocs build --strict` builds
target/manual/site/<VERSION>/<lang>/.

The Javadoc of the library and of the test kit (English only) is generated first by Maven (paths of tools/scenario.py,
offline unless the variable CI is set) and copied into reference/api/ and reference/test-api/ of every language; the
same call runs the tests DATA_TESTS, which write the data of the generated pages (GENERATED_PAGES, in English in
every language). --no-api writes waiting pages instead (no Java needed). serve generates them once, at its start.
Exit codes: 0 ok, 1 build failed, 2 error (message on one line).
"""
import argparse
import dataclasses
import functools
import hashlib
import http.server
import json
import os
import posixpath
import re
import shutil
import subprocess
import sys
import textwrap
import threading
import time
import unicodedata
import urllib.parse
from xml.etree import ElementTree

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenario  # noqa: E402 (after the path of tools/): the paths of Maven
import install  # noqa: E402: the installation of the engine in the local Maven repository

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANUAL_DIR = os.path.join(ROOT, "manual")
# The files included in the pages by [[example:...]], found under these roots (paths relative to manual/): the
# sources of the module manual/examples (main and test) and the game of the getting started lesson (a Maven project
# outside the reactor), without the folders example_skipped
EXAMPLES_DIR = os.path.join(MANUAL_DIR, "examples", "src")
LESSON_DIR = os.path.join(MANUAL_DIR, "getting-started")
EXAMPLE_ROOTS = (EXAMPLES_DIR, LESSON_DIR)
# Folders never included: written by Maven (at any depth), or by the game run from its folder (the folder of the
# player, directly under a root)
EXAMPLES_SKIPPED = ("target",)
EXAMPLES_ROOT_SKIPPED = ("data",)


def example_skipped(rel):
    """Whether a path relative to a root of examples (with /) is in a folder never included."""
    folders = rel.split("/")[:-1]
    return bool(set(folders).intersection(EXAMPLES_SKIPPED)) or (bool(folders) and folders[0] in EXAMPLES_ROOT_SKIPPED)


# The pom of the engine, whose version the parent of the lesson's pom follows
ENGINE_POM = os.path.join(ROOT, "pom.xml")
LESSON_POM = os.path.join(LESSON_DIR, "pom.xml")
GAME_PARENT = "mightylib-game-parent"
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
# Notice at the top of a translated page whose English page changed since its translation ({href}: the English page)
STALE_NOTICES = {"fr": 'La version anglaise de cette page a changé depuis sa traduction : '
                       '<a href="{href}">version anglaise</a>.'}

# The Javadoc published under reference/ of every language: {folder: what Maven generates there}
API_DOCS = {
    "api": os.path.join(ROOT, "mightylib", "target", "reports", "apidocs"),
    "test-api": os.path.join(ROOT, "mightylib-test", "target", "reports", "apidocs"),
}
# One call of Maven for the Javadoc and the data of the generated pages. The kit resolves the library from the
# reactor, and links its Javadoc (generated first); the other modules skip javadoc:javadoc (maven.javadoc.skip of
# their pom). The tests that write the data run alone, off without the property DATA_PROPERTY
DATA_TESTS = ("ManualCommandsTest", "ManualDemoScenesTest", "ManualLuaApiTest")
DATA_PROPERTY = "mightylib.manual.out"
API_MAVEN_GOALS = ["-pl", "mightylib,mightylib-test,manual/examples,demo", "-am", "test", "javadoc:javadoc",
                   "-Dtest=" + ",".join(DATA_TESTS), "-Dsurefire.failIfNoSpecifiedTests=false"]
# Where those tests write their JSON
DATA_DIR = os.path.join(OUT_DIR, "data")
# Lines of the output of Maven shown when it fails
MAVEN_TAIL = 40

MIN_PYTHON = (3, 11)
UV_VERSION = "0.13.10"


class ManualError(Exception):
    """An error of the manual, or several (one message each: the problems of the pages of a build, all listed)."""

    def __init__(self, *messages):
        super().__init__("\n".join(messages))
        self.messages = list(messages)


class BuildError(ManualError):
    """The pages are wrong (a missing example, a broken API link...): the build failed (exit code 1), unlike the
    other errors (the machine, the arguments: exit code 2)."""


@dataclasses.dataclass(frozen=True)
class Section:
    """An entry of the navigation that groups others: its first page names it (its title, so translated with it),
    then its other pages (paths, titled by their page), then its links, (title, path) each, to files of docs/ that
    are not pages (the Javadoc, titled in English)."""
    page: str
    links: tuple = ()
    pages: tuple = ()


# The navigation, the same in every language, paths relative to the pages of a language (manual/<lang>/). The titles
# come from each page (its title in the front matter, else its first title), so they are translated with it.
# Diátaxis: a tutorial (getting started), explanation (concepts), how-to guides (guides, extending, recipes), reference
NAV = (
    "index.md",
    # The lesson, its pages in the order they are followed
    Section("getting-started/index.md",
            pages=("getting-started/create-a-game.md", "getting-started/test-your-game.md",
                   "getting-started/debug-console.md", "getting-started/share-your-game.md")),
    Section("concepts/index.md", pages=("concepts/scene-life-cycle.md",)),
    Section("guides/index.md", pages=("guides/pixel-perfect-display.md", "guides/arcade-physics.md",
                                      "guides/follow-camera.md", "guides/tiled-maps.md",
                                      "guides/map-world.md",
                                      "guides/entities.md", "guides/entity-scripts.md", "guides/saves.md",
                                      "guides/lighting-2d.md", "guides/particles.md",
                                      "guides/scrolling-backgrounds.md", "guides/gauges.md",
                                      "guides/cutout-zones.md", "guides/screen-effects.md",
                                      "guides/combat.md", "guides/animations.md",
                                      "guides/sounds.md", "guides/music.md", "guides/game-time.md",
                                      "guides/scheduling.md", "guides/random.md", "guides/replays.md",
                                      "guides/player-options.md", "guides/player-controls.md", "guides/achievements.md",
                                      "guides/tweak-values.md", "guides/world-units.md",
                                      "guides/svg-drawings.md", "guides/svg-buttons.md",
                                      "guides/text-menus.md", "guides/gui-navigation.md", "guides/screens.md",
                                      "guides/discord-presence.md", "guides/gamepads.md",
                                      "guides/local-multiplayer.md", "guides/hold-and-idle.md",
                                      "guides/menu-to-result.md")),
    "extending/index.md",
    "recipes/index.md",
    Section("reference/index.md", (("API", "reference/api/index.html"),
                                   ("Test kit API", "reference/test-api/index.html")),
            pages=("reference/commands.md", "reference/lua-api.md", "reference/demo-scenes.md")),
)


@dataclasses.dataclass(frozen=True)
class Page:
    """A page being preprocessed: its language, its path relative to docs/ (with /), and whether it is the page of
    the reference language shown in place of a missing translation."""
    lang: str
    path: str
    fallback: bool = False


# ---------------------------------------------------------------------------------------------------------------------
# Transforms: pure functions (text, page) -> text, applied in order to every Markdown page of every language. One
# that needs data (the examples, the index of the API) is made by a factory that takes it. A transform raises
# ManualError with one message per problem of the page; apply_transforms gathers them, the build lists all of them.

def _fence(line):
    """(character, length) of the fence of code a line opens or closes (``` or ~~~, any indentation), else None."""
    stripped = line.lstrip()
    for char in "`~":
        if stripped.startswith(char * 3):
            return char, len(stripped) - len(stripped.lstrip(char))
    return None


def outside_code(lines):
    """Yields (index, line) of the lines that are not in a fenced block of code (nor its fences)."""
    opened = None
    for i, line in enumerate(lines):
        fence = _fence(line)
        if opened is None:
            if fence is not None:
                opened = fence
            else:
                yield i, line
        elif fence is not None and fence[0] == opened[0] and fence[1] >= opened[1] \
                and not line.strip().lstrip(fence[0]):
            opened = None


def _front_matter_end(lines):
    """Index of the first line after the YAML front matter (0 without one)."""
    if lines and lines[0].rstrip() == "---":
        for i in range(1, len(lines)):
            if lines[i].rstrip() in ("---", "..."):
                return i + 1
    return 0


def _insert_notice(text, kind, notice):
    """An admonition without title under the first title of the page (the title stays first: it names the page)."""
    lines = text.split("\n")
    at = _front_matter_end(lines)
    while at < len(lines) and not lines[at].strip():
        at += 1
    if at < len(lines) and lines[at].startswith("# "):
        at += 1
    block = ["", '!!! %s ""' % kind, "    " + notice]
    if at < len(lines) and lines[at].strip():
        block.append("")
    lines[at:at] = block
    return "\n".join(lines)


def fallback_notice(text, page):
    """The notice of an untranslated page, under its first title."""
    notice = FALLBACK_NOTICES.get(page.lang)
    if not page.fallback or notice is None:
        return text
    return _insert_notice(text, "note", notice)


# The fingerprint of the English text a translation was made from, in the front matter of the translated page
TRANSLATION_KEY = "translation_of"
TRANSLATION_HASH_LENGTH = 12


def front_matter_value(text, key):
    """The value of a key of the front matter (a line "key: value"), None without it (or without front matter: a
    line "key: value" of the text is not one)."""
    lines = text.replace("\r\n", "\n").split("\n")
    end = _front_matter_end(lines)
    if end == 0:
        return None
    for line in lines[1:end - 1]:
        if line.startswith(key + ":"):
            return line[len(key) + 1:].strip().strip("\"'")
    return None


def translation_hash(text):
    """The fingerprint of a page of the reference language: the first characters of the sha256 of its text without
    its front matter, its line ends LF, the spaces at the end of its lines and its blank lines around removed (an
    edit that changes nothing visible keeps it)."""
    lines = text.replace("\r\n", "\n").split("\n")
    body = "\n".join(line.rstrip() for line in lines[_front_matter_end(lines):]).strip("\n")
    return hashlib.sha256(body.encode("utf-8")).hexdigest()[:TRANSLATION_HASH_LENGTH]


def _page_url(path):
    """The URL of a page relative to the root of its language (directory URLs of MkDocs)."""
    url = path[:-len(".md")]
    if url == "index" or url.endswith("/index"):
        return url[:-len("index")]
    return url + "/"


def translation_state(text, reference_text):
    """"missing" (no fingerprint), "stale" (the page of the reference language changed since) or "current"."""
    stamp = front_matter_value(text, TRANSLATION_KEY)
    if not stamp:
        return "missing"
    return "current" if stamp == translation_hash(reference_text) else "stale"


def translation_notices(manual_dir):
    """The transform that checks the fingerprint of each translated page against its page of the reference language
    in manual_dir: missing = a problem of the build; stale = the translation kept, with a notice under its title and a
    link to the English page."""

    def transform(text, page):
        if page.lang == REFERENCE_LANGUAGE or page.fallback:
            return text
        reference = os.path.join(manual_dir, REFERENCE_LANGUAGE, *page.path.split("/"))
        if not os.path.isfile(reference):
            return text
        with open(reference, encoding="utf-8") as f:
            state = translation_state(text, f.read())
        if state == "missing":
            raise ManualError("no %s in its front matter: python tools/manual.py stamp manual/%s/%s once translated"
                              % (TRANSLATION_KEY, page.lang, page.path))
        if state == "current":
            return text
        url = _page_url(page.path)
        href = "../" * (url.count("/") + 1) + REFERENCE_LANGUAGE + "/" + url
        return _insert_notice(text, "warning", STALE_NOTICES[page.lang].format(href=href))

    return transform


_HEADING = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
# A Markdown link to a page of the manual with an anchor: ](guides/page.md#anchor)
_PAGE_ANCHOR_LINK = re.compile(r"\]\(([^()\s#:]+\.md)#([^()\s]+)\)")


def heading_slug(title):
    """The anchor MkDocs gives a title (slugify of the toc extension of Python-Markdown, without its markup)."""
    text = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", title)
    text = re.sub(r"[`*_]", "", text)
    text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii")
    text = re.sub(r"[^\w\s-]", "", text).strip().lower()
    return re.sub(r"[-\s]+", "-", text)


def page_headings(text):
    """[(level, anchor)] of the titles of a page outside its blocks of code, an anchor met again suffixed _1, _2...
    as MkDocs does."""
    lines = text.split("\n")
    headings = []
    seen = set()
    for i, line in outside_code(lines[_front_matter_end(lines):]):
        match = _HEADING.match(line)
        if not match:
            continue
        slug = base = heading_slug(match.group(2))
        count = 0
        while slug in seen:
            count += 1
            slug = "%s_%d" % (base, count)
        seen.add(slug)
        headings.append((len(match.group(1)), slug))
    return headings


def fallback_anchors(manual_dir):
    """The transform of the links with an anchor of an untranslated page (the page of the reference language shown in
    another language) to a page translated in that language, whose titles, so anchors, are translated: the anchor of
    the title at the same place in the translation when both pages have the same titles (levels), else none (the link
    opens the page)."""

    def headings(lang, rel):
        path = os.path.join(manual_dir, lang, *rel.split("/"))
        if not os.path.isfile(path):
            return None
        with open(path, encoding="utf-8") as f:
            return page_headings(f.read())

    def transform(text, page):
        if not page.fallback:
            return text

        def replace(match):
            target, anchor = match.group(1), match.group(2)
            rel = posixpath.normpath(posixpath.join(posixpath.dirname(page.path), target))
            translated = headings(page.lang, rel)
            reference = headings(REFERENCE_LANGUAGE, rel)
            if translated is None or reference is None:
                return match.group(0)
            anchors = [slug for _, slug in reference]
            if anchor not in anchors or anchor in (slug for _, slug in translated):
                return match.group(0)
            if [level for level, _ in reference] == [level for level, _ in translated]:
                return "](%s#%s)" % (target, translated[anchors.index(anchor)][1])
            return "](%s)" % target

        lines = text.split("\n")
        for i, line in outside_code(lines):
            lines[i] = _PAGE_ANCHOR_LINK.sub(replace, line)
        return "\n".join(lines)

    return transform


def stamp(path, manual_dir=None):
    """Writes the fingerprint of the current page of the reference language into the front matter of the translated
    page path (manual/<lang>/...): the rest of the page is left as it is. Returns the fingerprint."""
    manual_dir = MANUAL_DIR if manual_dir is None else manual_dir
    rel = os.path.relpath(os.path.abspath(path), manual_dir).replace(os.sep, "/")
    lang, _, page = rel.partition("/")
    if rel.startswith("..") or lang not in LANGUAGES or not page.endswith(".md"):
        raise ManualError("%s is not a page of manual/<language>/" % path)
    if lang == REFERENCE_LANGUAGE:
        raise ManualError("%s is a page of the reference language: only translations are stamped" % path)
    reference = os.path.join(manual_dir, REFERENCE_LANGUAGE, *page.split("/"))
    if not os.path.isfile(reference) or not os.path.isfile(path):
        raise ManualError("%s or its page of the reference language does not exist" % path)
    with open(reference, encoding="utf-8") as f:
        fingerprint = translation_hash(f.read())
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()
    newline = "\r\n" if "\r\n" in text else "\n"
    lines = text.split(newline)
    end = _front_matter_end(lines)
    entry = "%s: %s" % (TRANSLATION_KEY, fingerprint)
    if end == 0:
        lines[0:0] = ["---", entry, "---", ""] if lines and lines[0].strip() else ["---", entry, "---"]
    else:
        keys = [i for i in range(1, end - 1) if lines[i].startswith(TRANSLATION_KEY + ":")]
        if keys:
            lines[keys[0]] = entry
        else:
            lines.insert(end - 1, entry)
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(newline.join(lines))
    return fingerprint


def translations_report(manual_dir=None):
    """{language: {"missing": [...], "unstamped": [...], "stale": [...], "current": [...]}} of every translation:
    pages of the reference language it lacks, translated pages without fingerprint, out of date, up to date."""
    manual_dir = MANUAL_DIR if manual_dir is None else manual_dir
    reference_dir = os.path.join(manual_dir, REFERENCE_LANGUAGE)
    pages = [rel for rel in _files(reference_dir) if rel.endswith(".md")]
    report = {}
    for lang in LANGUAGES:
        if lang == REFERENCE_LANGUAGE:
            continue
        states = {"missing": [], "unstamped": [], "stale": [], "current": []}
        for rel in pages:
            translated = os.path.join(manual_dir, lang, *rel.split("/"))
            if not os.path.isfile(translated):
                states["missing"].append(rel)
                continue
            with open(translated, encoding="utf-8") as f:
                text = f.read()
            with open(os.path.join(reference_dir, *rel.split("/")), encoding="utf-8") as f:
                state = translation_state(text, f.read())
            states["unstamped" if state == "missing" else state].append(rel)
        report[lang] = states
    return report


# Included examples: [[example:File#region]] alone on its line. The regions are marked as in the JEP 413 (snippets
# of the Javadoc): // @start region=name ... // @end [region=name]
EXAMPLE_LINE = re.compile(r"^(?P<indent>\s*)\[\[example:(?P<file>[^#\]]+)(?:#(?P<region>[^\]]+))?\]\]\s*$")
EXAMPLE_ANYWHERE = re.compile(r"\[\[example:")
SNIPPET_TAG = re.compile(r"^(?P<code>.*?)//\s*@(?P<tag>start|end|highlight|replace|link)\b(?P<attributes>.*)$")
REGION_ATTRIBUTE = re.compile(r"\bregion\s*=\s*(?:\"(?P<quoted>[^\"]*)\"|(?P<plain>[^\s\"]+))")
# The language of the block of code, by the extension of the file
EXAMPLE_LANGUAGES = {".java": "java", ".xml": "xml", ".json": "json", ".properties": "properties", ".glsl": "glsl"}


def example_files(roots, base):
    """{file name: [paths relative to base (with /)]} of the files under the roots, without the folders
    example_skipped."""
    files = {}
    for root in roots:
        if not os.path.isdir(root):
            continue
        for rel in _files(root, EXAMPLES_SKIPPED, EXAMPLES_ROOT_SKIPPED):
            path = _relative(os.path.join(root, *rel.split("/")), base)
            files.setdefault(rel.rsplit("/", 1)[-1], []).append(path)
    return files


def example_file_name(name):
    """The file an inclusion names: .java added to a last part without extension."""
    return name if "." in name.rsplit("/", 1)[-1] else name + ".java"


def matches_example(path, name):
    """Whether path (with /) is the file of an inclusion: a name alone, or the end of a path (at a /) when the name
    has a folder."""
    return path == name or path.endswith("/" + name)


def _region_name(attributes):
    match = REGION_ATTRIBUTE.search(attributes)
    if match is None:
        return None
    return match.group("quoted") if match.group("quoted") is not None else match.group("plain")


def snippet_regions(text):
    """(lines without the markers, {region: (first, end) in those lines}) of a source with regions of the JEP 413.
    A marker after code keeps the code on its line; the other tags of the JEP are refused (shown as they are
    otherwise). Raises ManualError with every problem of the file."""
    lines, regions, opened, errors = [], {}, [], []
    for number, line in enumerate(text.replace("\r\n", "\n").split("\n"), 1):
        match = SNIPPET_TAG.match(line)
        if match is None:
            lines.append(line)
            continue
        tag, name = match.group("tag"), _region_name(match.group("attributes"))
        has_code = bool(match.group("code").strip())
        if has_code:
            lines.append(match.group("code").rstrip())
        # A marker after code: its region starts or ends with that line
        at_end = len(lines)
        if tag == "start":
            if name is None:
                errors.append("line %d: @start without region=name" % number)
            elif name in regions or any(name == other for other, _ in opened):
                errors.append("line %d: region %s already defined" % (number, name))
            else:
                opened.append((name, at_end - 1 if has_code else at_end))
        elif tag == "end":
            if not opened:
                errors.append("line %d: @end without an open region" % number)
                continue
            index = len(opened) - 1
            if name is not None:
                index = next((i for i in range(len(opened) - 1, -1, -1) if opened[i][0] == name), None)
                if index is None:
                    errors.append("line %d: @end of region %s, which is not open" % (number, name))
                    continue
            region, first = opened.pop(index)
            regions[region] = (first, at_end)
        else:
            errors.append("line %d: @%s is not supported by the manual (only @start and @end)" % (number, tag))
    for name, _ in opened:
        errors.append("region %s has no @end" % name)
    if errors:
        raise ManualError(*errors)
    return lines, regions


def example_block(text, region):
    """The lines of the block of code of an example: the file (or its region), dedented, its markers removed."""
    lines, regions = snippet_regions(text)
    if region is not None:
        if region not in regions:
            raise ManualError("no region %s (regions: %s)" % (region, ", ".join(sorted(regions)) or "none"))
        first, end = regions[region]
        lines = lines[first:end]
    return textwrap.dedent("\n".join(lines)).strip("\n").split("\n")


def include_examples(roots, base):
    """The transform that replaces each [[example:File#region]] alone on its line (outside code) by a block of code
    of that file under the roots, or of its region. The file is found by its name (.java when it has no extension),
    or by the end of its path relative to base when the name is ambiguous: [[example:lesson/src/module-info.java]]."""
    files = example_files(roots, base)
    where = ", ".join(_relative(root, ROOT) for root in roots)

    def transform(text, page):
        lines = text.split("\n")
        errors = []
        replaced = {}
        for i, line in outside_code(lines):
            match = EXAMPLE_LINE.match(line)
            if match is None:
                if EXAMPLE_ANYWHERE.search(line):
                    errors.append("an example is included alone on its line: %s" % line.strip())
                continue
            name, region, indent = match.group("file").strip(), match.group("region"), match.group("indent")
            reference = "[[example:%s%s]]" % (name, "" if region is None else "#" + region)
            file_name = example_file_name(name)
            found = [path for path in files.get(file_name.rsplit("/", 1)[-1], []) if matches_example(path, file_name)]
            if not found:
                errors.append("%s: no file %s in %s" % (reference, file_name, where))
                continue
            if len(found) > 1:
                errors.append("%s: several files %s (%s), name one by the end of its path"
                              % (reference, file_name, ", ".join(found)))
                continue
            with open(os.path.join(base, *found[0].split("/")), encoding="utf-8") as f:
                source = f.read()
            try:
                code = example_block(source, region)
            except ManualError as e:
                errors.extend("%s (%s): %s" % (reference, found[0], message) for message in e.messages)
                continue
            fence = "```"
            while any(fence in code_line for code_line in code):
                fence += "`"
            language = EXAMPLE_LANGUAGES.get(posixpath.splitext(file_name)[1], "")
            replaced[i] = [indent + fence + language] + [(indent + code_line).rstrip() for code_line in code] \
                + [indent + fence]
        if errors:
            raise ManualError(*errors)
        result = []
        for i, line in enumerate(lines):
            result.extend(replaced.get(i, [line]))
        return "\n".join(result)

    return transform


# Links to the API: [[api:Type]], [[api:Type#member]], [[api:Type#member(Signature)]], [[api:package.Type...]],
# with |text to change the text of the link. A signature may name an array (launch(String[])): [] in the target
API_LINK = re.compile(r"\[\[api:(?P<target>(?:[^\]|\[]|\[\])+)(?:\|(?P<text>[^\]]+))?\]\]")
API_ANYWHERE = "[[api:"
INLINE_CODE = re.compile(r"(`+).+?\1")


@dataclasses.dataclass(frozen=True)
class ApiType:
    """A type of the published API: the folder of its Javadoc (a key of API_DOCS), its module (None outside a
    module), its package and its name in it (Outer.Inner for a nested type), and its members (label, anchor) in
    the order of the index."""
    folder: str
    module: object
    package: str
    name: str
    members: tuple = ()

    @property
    def qualified(self):
        return self.package + "." + self.name

    def page(self):
        """Its page, relative to docs/."""
        parts = ["reference", self.folder] + ([self.module] if self.module else []) + self.package.split(".")
        return "/".join(parts + [self.name + ".html"])


def _search_index(path):
    """The entries of a search index of the Javadoc (name = [...];updateSearchResults();)."""
    try:
        with open(path, encoding="utf-8") as f:
            text = f.read()
        return json.loads(text[text.index("=") + 1:text.rindex("]") + 1])
    except (OSError, ValueError) as e:
        raise ManualError("cannot read the index of the Javadoc %s: %s" % (_relative(path, ROOT), e))


def load_api_index(api_docs=None):
    """The types of the published API, those of the library first, then those of the kit (order of API_DOCS)."""
    types = []
    for folder, source in (API_DOCS if api_docs is None else api_docs).items():
        modules = {entry["l"]: entry.get("m") for entry in _search_index(os.path.join(source, "package-search-index.js"))}
        members = {}
        for entry in _search_index(os.path.join(source, "member-search-index.js")):
            members.setdefault((entry["p"], entry["c"]), []).append((entry["l"], entry.get("u", entry["l"])))
        for entry in _search_index(os.path.join(source, "type-search-index.js")):
            if "p" in entry:
                package, name = entry["p"], entry["l"]
                types.append(ApiType(folder, modules.get(package), package, name,
                                     tuple(members.get((package, name), ()))))
    return types


def _member_name(label):
    return label.split("(", 1)[0]


class ApiLinks:
    """The transform that turns each [[api:...]] (outside code) into a link to the Javadoc. index: load_api_index,
    or None without the Javadoc (--no-api): the text of the link alone, not checked, counted in unchecked."""

    def __init__(self, index):
        self.index = index
        self.unchecked = 0

    def resolve(self, target):
        """(text, page relative to docs/ with its anchor) of a target. Raises ManualError."""
        type_name, _, member = target.strip().partition("#")
        type_name, member = type_name.strip(), member.strip()
        found = [api_type for api_type in self.index if type_name in (api_type.name, api_type.qualified)]
        if not found:
            raise ManualError("no type %s in the published API" % type_name)
        if len(found) > 1:
            raise ManualError("%s is ambiguous: %s" % (type_name, ", ".join(t.qualified for t in found)))
        api_type = found[0]
        if not member:
            return "`%s`" % api_type.name, api_type.page()
        if "(" in member:
            wanted = member.replace(" ", "")
            matches = [m for m in api_type.members if m[0].replace(" ", "") == wanted]
        else:
            matches = [m for m in api_type.members if _member_name(m[0]) == member]
        if not matches:
            overloads = [m[0] for m in api_type.members if _member_name(m[0]) == _member_name(member)]
            raise ManualError("no member %s in %s%s" % (member, api_type.qualified,
                                                         " (it has: %s)" % ", ".join(overloads) if overloads else ""))
        label, anchor = matches[0]
        name = _member_name(label)
        if anchor.startswith("%3Cinit%3E"):
            text = "`%s()`" % api_type.name
        elif "(" in label:
            text = "`%s.%s()`" % (api_type.name, name)
        else:
            text = "`%s.%s`" % (api_type.name, name)
        # Parentheses and brackets in the anchor: encoded, a Markdown destination ends at a parenthesis
        encoded = anchor.replace("(", "%28").replace(")", "%29").replace("[", "%5B").replace("]", "%5D")
        return text, api_type.page() + "#" + encoded

    @staticmethod
    def _default_text(target):
        type_name, _, member = target.strip().partition("#")
        type_name = type_name.strip().split(".")
        # A qualified name shows its type alone (the first part that starts with an uppercase letter)
        start = next((i for i, part in enumerate(type_name) if part[:1].isupper()), len(type_name) - 1)
        shown = ".".join(type_name[start:])
        member = member.strip()
        if not member:
            return "`%s`" % shown
        # A constructor (the name of the type) shows as the checked link does: Type()
        if _member_name(member).strip() == type_name[-1]:
            return "`%s()`" % shown
        if "(" in member:
            return "`%s.%s()`" % (shown, _member_name(member))
        return "`%s.%s`" % (shown, member)

    def __call__(self, text, page):
        lines = text.split("\n")
        errors = []

        def replace(match):
            target, given = match.group("target"), match.group("text")
            if self.index is None:
                self.unchecked += 1
                return given.strip() if given else self._default_text(target)
            try:
                shown, destination = self.resolve(target)
            except ManualError as e:
                errors.extend("%s: %s" % (match.group(0), message) for message in e.messages)
                return match.group(0)
            relative = posixpath.relpath(destination, posixpath.dirname(page.path) or ".")
            return "[%s](%s)" % (given.strip() if given else shown, relative)

        for i, line in outside_code(lines):
            if API_ANYWHERE not in line:
                continue
            # Inline code is left as it is (a page may show the syntax)
            parts, at = [], 0
            texts = []
            for code in INLINE_CODE.finditer(line):
                texts.append(line[at:code.start()])
                parts.append(API_LINK.sub(replace, texts[-1]))
                parts.append(code.group(0))
                at = code.end()
            texts.append(line[at:])
            parts.append(API_LINK.sub(replace, texts[-1]))
            # A [[api: that is not a link (not closed, a character a target cannot have) would stay as it is
            if any(API_ANYWHERE in API_LINK.sub("", part) for part in texts):
                errors.append("an API link is not well formed ([[api:Type#member(Signature)|text]]): %s"
                              % line.strip())
            lines[i] = "".join(parts)
        if errors:
            raise ManualError(*errors)
        return "\n".join(lines)


def api_links(index):
    """The transform of the links to the API (ApiLinks)."""
    return ApiLinks(index)


TRANSFORMS = [fallback_notice]


def page_transforms(links=None):
    """The transforms of the build: the examples included first (their blocks of code are not read by the next
    ones), the links to the API (an ApiLinks), the fingerprints of the translations, the anchors of the untranslated
    pages, then TRANSFORMS."""
    return [include_examples(EXAMPLE_ROOTS, MANUAL_DIR)] + ([links] if links is not None else []) \
        + [translation_notices(MANUAL_DIR), fallback_anchors(MANUAL_DIR)] + TRANSFORMS


def apply_transforms(text, page, transforms=None):
    """The text after every transform; a transform that fails leaves the text as it was for the next ones (their
    problems are listed too). Raises ManualError with every problem of the page, each prefixed by the page."""
    errors = []
    for transform in TRANSFORMS if transforms is None else transforms:
        try:
            text = transform(text, page)
        except ManualError as e:
            errors.extend("%s/%s: %s" % (page.lang, page.path, message) for message in e.messages)
    if errors:
        raise ManualError(*errors)
    return text


# ---------------------------------------------------------------------------------------------------------------------
# Preprocessing

def _files(root, skipped=(), skipped_at_root=()):
    """Relative paths (with /) of the files under root, without the folders named in skipped (at any depth) or in
    skipped_at_root (directly under root)."""
    found = []
    for directory, subdirs, names in os.walk(root):
        excluded = set(skipped) | (set(skipped_at_root) if directory == root else set())
        subdirs[:] = sorted(name for name in subdirs if name not in excluded)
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
    """Writes the preprocessed pages of a language into lang_dir/docs/ (emptied first). Raises BuildError with the
    problems of every page (all pages are preprocessed first)."""
    docs = os.path.join(lang_dir, "docs")
    if os.path.exists(docs):
        shutil.rmtree(docs)
    errors = []
    for rel, (source, fallback) in sorted(collect_files(manual_dir, lang).items()):
        destination = os.path.join(docs, *rel.split("/"))
        os.makedirs(os.path.dirname(destination), exist_ok=True)
        if rel.endswith(".md"):
            with open(source, encoding="utf-8") as f:
                text = f.read()
            try:
                text = apply_transforms(text, Page(lang, rel, fallback), transforms)
            except ManualError as e:
                errors.extend(e.messages)
            with open(destination, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        else:
            shutil.copyfile(source, destination)
    if errors:
        raise BuildError(*errors)


def _relative(path, start):
    return os.path.relpath(path, start).replace(os.sep, "/")


def page_title(path):
    """The title of a page: the title of its front matter, else its first title."""
    with open(path, encoding="utf-8") as f:
        text = f.read()
    title = front_matter_value(text, "title")
    if title:
        return title
    lines = text.replace("\r\n", "\n").split("\n")
    for line in lines[_front_matter_end(lines):]:
        if line.startswith("# "):
            return line[2:].strip()
    raise ManualError("%s has no title" % path)


def language_nav(docs, nav=NAV):
    """The navigation of a language (its pages already in docs/): the titles of its sections read from their page."""
    entries = []
    for entry in nav:
        if isinstance(entry, Section):
            title = page_title(os.path.join(docs, *entry.page.split("/")))
            entries.append({title: [entry.page] + list(entry.pages) + [{name: path} for name, path in entry.links]})
        else:
            entries.append(entry)
    return entries


def language_config(lang, manual_dir, lang_dir, site_dir, nav=NAV):
    """The mkdocs.yml of a language: inherits manual/mkdocs.yml (MkDocs merges the mappings, a list replaces the
    parent's). Relative paths are relative to this file, the parent's included: they are all here. Its pages must
    already be in lang_dir/docs/ (the titles of the sections)."""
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
        "nav": language_nav(os.path.join(lang_dir, "docs"), nav),
    }


def write_config(lang, manual_dir, lang_dir, site_dir, nav=NAV):
    """Writes lang_dir/mkdocs.yml (JSON, which YAML reads) and returns its path."""
    path = os.path.join(lang_dir, "mkdocs.yml")
    os.makedirs(lang_dir, exist_ok=True)
    config = language_config(lang, manual_dir, lang_dir, site_dir, nav)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Generated by tools/manual.py from manual/mkdocs.yml, do not edit\n")
        json.dump(config, f, indent=2, ensure_ascii=False)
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
# Javadoc

API_PLACEHOLDER = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>API not built</title>
</head>
<body>
<p>API not built: run python tools/manual.py build without --no-api.</p>
</body>
</html>
"""


def maven_api_command(mvn, environ, data_dir):
    """The command that generates the Javadoc and the data of the generated pages (into data_dir): offline (the
    dependencies of the machine) unless in the CI."""
    return [mvn, "-B", "-q"] + ([] if environ.get("CI") else ["-o"]) + API_MAVEN_GOALS \
        + ["-D%s=%s" % (DATA_PROPERTY, data_dir)]


def clear_api_docs(api_docs=None):
    """Removes the Javadoc of every folder of API_DOCS: Maven may succeed without writing it again (seen in the
    reactor), and an old one would be read as new."""
    for source in (API_DOCS if api_docs is None else api_docs).values():
        if os.path.exists(source):
            shutil.rmtree(source)


def missing_api_docs(api_docs=None):
    """The folders of API_DOCS (their keys) that have no Javadoc (no index.html), in order."""
    return [name for name, source in (API_DOCS if api_docs is None else api_docs).items()
            if not os.path.isfile(os.path.join(source, "index.html"))]


def generate_api():
    """Runs Maven; False when it fails (a doclint warning or a failed test included), after the end of its output,
    or when it did not write the Javadoc again. Raises when Maven cannot be run (an error of the machine, not of the
    build)."""
    environment = install.maven_environment(os.environ, scenario.MAVEN_JDK)
    print("manual: generating the Javadoc and the data of the generated pages (Maven)", flush=True)
    if os.path.exists(DATA_DIR):
        shutil.rmtree(DATA_DIR)
    clear_api_docs()
    try:
        result = subprocess.run(maven_api_command(scenario.MVN, os.environ, DATA_DIR), cwd=ROOT, env=environment,
                                capture_output=True, text=True, encoding="utf-8", errors="replace")
    except OSError as e:
        raise ManualError("cannot run Maven (%s, MIGHTY_MVN): %s" % (scenario.MVN, e))
    if result.returncode != 0:
        output = (result.stdout + result.stderr).strip().splitlines()
        print("\n".join(output[-MAVEN_TAIL:]), file=sys.stderr)
        print("manual: the Javadoc or the data of the generated pages failed (Maven, exit code %d); --no-api "
              "builds without them" % result.returncode, file=sys.stderr)
        return False
    missing = missing_api_docs()
    if missing:
        print("manual: Maven succeeded without writing the Javadoc of %s (%s); run it again, or "
              "mvn -o javadoc:javadoc -pl mightylib,mightylib-test" % (", ".join(missing),
                                                                        ", ".join(API_DOCS[m] for m in missing)),
              file=sys.stderr)
        return False
    return True


def _javadoc_file(source, destination):
    """Copies a file of the Javadoc; its Markdown files (legal/, the notices of jQuery) become .md.txt: static files,
    as the rest of the Javadoc, not pages of MkDocs. Nothing links them."""
    if destination.endswith(".md"):
        destination += ".txt"
    return shutil.copy2(source, destination)


def stage_api(docs, placeholder, api_docs=None):
    """Writes the Javadoc into docs/reference/<folder>/ for every folder of API_DOCS, or the waiting page."""
    for name, source in (API_DOCS if api_docs is None else api_docs).items():
        destination = os.path.join(docs, "reference", name)
        if os.path.exists(destination):
            shutil.rmtree(destination)
        if placeholder:
            os.makedirs(destination)
            with open(os.path.join(destination, "index.html"), "w", encoding="utf-8", newline="\n") as f:
                f.write(API_PLACEHOLDER)
        elif not os.path.isfile(os.path.join(source, "index.html")):
            raise ManualError("no Javadoc in %s: build without --no-api" % _relative(source, ROOT))
        else:
            shutil.copytree(source, destination, copy_function=_javadoc_file)


# ---------------------------------------------------------------------------------------------------------------------
# Generated pages: written at each build into docs/ of every language, in English (as the Javadoc), from the JSON
# the tests DATA_TESTS write into DATA_DIR. Never written by hand, never committed.

GENERATED_WARNING = "<!-- Generated by tools/manual.py from %s, do not edit -->"
WAITING_PAGE = "# {title}\n\nNot generated: build without --no-api.\n"


def markdown_text(text):
    """Plain text in Markdown (a cell of a table included): no HTML, no emphasis, no column."""
    for char in "\\`*_[]|":
        text = text.replace(char, "\\" + char)
    return text.replace("<", "&lt;").replace(">", "&gt;").replace("\n", " ")


def markdown_code(text):
    """Inline code (the tables of Python-Markdown leave the | of code alone)."""
    fence = "`"
    while fence in text:
        fence += "`"
    padding = " " if text.startswith("`") or text.endswith("`") else ""
    return "%s%s%s%s%s" % (fence, padding, text, padding, fence)


def _type_text(value):
    """The type of an argument or a value of an option, with its choices."""
    text = markdown_text(value.get("type", ""))
    if value.get("values"):
        text += ": " + ", ".join(markdown_code(str(choice)) for choice in value["values"])
    return text


def _table(header, rows):
    if not rows:
        return []
    lines = ["| " + " | ".join(header) + " |", "|" + "|".join("---" for _ in header) + "|"]
    lines += ["| " + " | ".join(row) + " |" for row in rows]
    return lines + [""]


def _unique(items):
    seen, result = set(), []
    for item in items:
        key = json.dumps(item, sort_keys=True)
        if key not in seen:
            seen.add(key)
            result.append(item)
    return result


def render_commands(data):
    """reference/commands.md from commands.json ({"commands": [help in JSON of each command]})."""
    lines = ["# Commands", "", GENERATED_WARNING % "the help of the commands", "",
             "Every command of the engine, as a developer sees it in the console: a game adds its own, and a player "
             "only sees those of their level (`user`, then `cheat`, then `dev`). Each command gives the same help "
             "with `help <command>` or `<command> --help`.", ""]
    for command in sorted(data["commands"], key=lambda c: c["id"]):
        lines += ["## %s" % markdown_text(command["id"]), "",
                  "Level: %s." % markdown_code(command["level"]) +
                  (" " + markdown_text(command["description"]) if command.get("description") else ""), ""]
        branches = command.get("branches", [])
        lines += _table(["Usage", "Description"],
                        [[markdown_code(b["usage"]), markdown_text(b.get("description", ""))] for b in branches])
        arguments = _unique(a for b in branches for a in b.get("arguments", []))
        rows = []
        for argument in arguments:
            notes = [note for note, on in (("optional", argument.get("optional")),
                                           ("repeated", argument.get("variadic"))) if on]
            description = markdown_text(argument.get("description", ""))
            if notes:
                description = ("%s (%s)" % (description, ", ".join(notes))).strip()
            rows.append([markdown_code(argument["name"]), _type_text(argument), description])
        lines += _table(["Argument", "Type", "Description"], rows)
        rows = []
        for option in _unique(o for b in branches for o in b.get("options", [])):
            words = " ".join(["--" + option["name"]] + ["<%s>" % v["name"] for v in option.get("values", [])])
            values = "; ".join("%s %s" % (markdown_code(v["name"]), _type_text(v)) for v in option.get("values", []))
            notes = []
            if "default" in option:
                notes.append("default %s" % markdown_code(json.dumps(option["default"])))
            if option.get("repeatable"):
                notes.append("repeatable")
            description = markdown_text(option.get("description", ""))
            if notes:
                description = ("%s (%s)" % (description, ", ".join(notes))).strip()
            rows.append([markdown_code(words), values, description])
        lines += _table(["Option", "Values", "Description"], rows)
    return "\n".join(lines).rstrip("\n") + "\n"


# The sources of the demo on GitHub, branch dev (the manual of dev describes it)
DEMO_SOURCES_URL = "https://github.com/MightyCode/Java-MightyLibrary/blob/dev/"


def _demo_scene_summary(scene):
    """The cell of a scene: its description, then one line per zone (a scene made of several)."""
    summary = markdown_text(scene.get("description", ""))
    for zone in scene.get("zones", []):
        summary += "<br>%s: %s" % (markdown_code(zone["name"]), markdown_text(zone["line"]))
    return summary


def render_demo_scenes(data):
    """reference/demo-scenes.md from demo-scenes.json: {"groups": [label, in the order of the page], "scenes":
    [{id, source, group, kind, description, zones: [{name, line}]}]}, one section per group."""
    lines = ["# Demo scenes", "", GENERATED_WARNING % "the scenes of the demo", "",
             "These scenes belong to the demo of the repository, not to the engine. Each one tries a group of "
             "features of the engine and its source shows how to use them; run one with `scene <identifier>` in "
             "the console of the demo. A scene made of several zones lists them under its description: the "
             "command `zone <name>` of the scene frames one.", ""]
    unknown = sorted({scene["group"] for scene in data["scenes"]} - set(data["groups"]))
    if unknown:
        raise ManualError("demo-scenes.json: scenes of groups that are not listed: %s" % ", ".join(unknown))
    for group in data["groups"]:
        scenes = sorted((s for s in data["scenes"] if s["group"] == group), key=lambda s: s["id"])
        if not scenes:
            continue
        lines += ["## %s" % markdown_text(group), ""]
        rows = [[markdown_code(scene["id"]), markdown_text(scene["kind"]), _demo_scene_summary(scene),
                 "[%s](%s%s)" % (markdown_text(scene["source"].rsplit("/", 1)[-1]), DEMO_SOURCES_URL,
                                 scene["source"])]
                for scene in scenes]
        lines += _table(["Scene", "Kind", "Description", "Source"], rows)
    return "\n".join(lines).rstrip("\n") + "\n"


def _signature_rows(functions, usage):
    """Rows (usage, description, plugin) of functions of lua-api.json, usage(function) giving the first cell."""
    return [[markdown_code(usage(f)), markdown_text(f.get("description", "")), markdown_code(f["plugin"])]
            for f in functions]


def render_lua_api(data):
    """reference/lua-api.md from lua-api.json (the data of the command lua api --json)."""
    lines = ["# Lua API", "", GENERATED_WARNING % "the declarations of the registry", "",
             "Everything a script can call in the engine alone, as its plugin declares it in the registry: a game "
             "adds its own the same way (modules, methods of its classes of entities, components, callbacks), and "
             "the command `lua api` lists all of them in a running game; `lua api --luals` writes their definitions "
             "for the completion of an editor. A type `string` of a name (a sound, an action) is interned: pass the "
             "same text each time.", ""]
    header = ["Call", "Description", "Plugin"]
    lines += ["## Modules", "", "Global tables of the scripts: `module.function(...)`.", ""]
    for module in data["modules"]:
        lines += ["### %s" % markdown_text(module["name"]), ""]
        lines += _table(header, _signature_rows(
            module["functions"], lambda f, m=module: "%s.%s%s" % (m["name"], f["name"], f["signature"])))
    methods = [m for m in data["methods"] if m["kind"] == "method"]
    fields = [m for m in data["methods"] if m["kind"] == "field"]
    lines += ["## Methods of the entities", "",
              "Called on the table of an entity with `:` (`self:x()`), on the entities of the class given and of its "
              "subclasses (`Entity`: every entity).", ""]
    lines += _table(["Call", "Description", "Class", "Plugin"],
                    [[markdown_code("self:%s%s" % (m["name"], m["signature"])),
                      markdown_text(m.get("description", "")), markdown_code(m["class"]), markdown_code(m["plugin"])]
                     for m in methods])
    lines += ["## Fields of the entities", ""]
    lines += _table(["Field", "Description", "Plugin"],
                    [[markdown_code("self." + f["name"]), markdown_text(f.get("description", "")),
                      markdown_code(f["plugin"])] for f in fields])
    lines += ["## Components", "",
              "A component of a class declared is a sub-object of `self` (`self.sprite`), `nil` on an entity "
              "without one; its functions are called with `:`.", ""]
    for component in data["components"]:
        lines += ["### %s" % markdown_text(component["name"]), "",
                  "The component %s." % markdown_code(component["class"].rsplit(".", 1)[-1]), ""]
        lines += _table(header, _signature_rows(
            component["functions"], lambda f, c=component: "self.%s:%s%s" % (c["name"], f["name"], f["signature"])))
    lines += ["## Callbacks", "",
              "Functions a script of an entity may define (`function Lever.update(self, dt)`): `self` first, then "
              "the arguments shown. One it does not define costs nothing.", ""]
    lines += _table(header, _signature_rows(data["callbacks"], lambda f: f["name"] + f["signature"]))
    return "\n".join(lines).rstrip("\n") + "\n"


# {page relative to docs/: (its title, the file of DATA_DIR it comes from, the function that renders it)}
GENERATED_PAGES = {
    "reference/commands.md": ("Commands", "commands.json", render_commands),
    "reference/lua-api.md": ("Lua API", "lua-api.json", render_lua_api),
    "reference/demo-scenes.md": ("Demo scenes", "demo-scenes.json", render_demo_scenes),
}


def render_generated(data_dir):
    """{page: Markdown} of the generated pages: rendered from data_dir, or waiting pages when data_dir is None."""
    pages = {}
    for page, (title, name, render) in GENERATED_PAGES.items():
        if data_dir is None:
            pages[page] = WAITING_PAGE.format(title=title)
            continue
        path = os.path.join(data_dir, name)
        try:
            with open(path, encoding="utf-8") as f:
                data = json.load(f)
        except (OSError, ValueError) as e:
            raise ManualError("cannot read %s (written by Maven): %s" % (_relative(path, ROOT), e))
        pages[page] = render(data)
    return pages


def stage_generated(docs, pages):
    for page, text in pages.items():
        destination = os.path.join(docs, *page.split("/"))
        os.makedirs(os.path.dirname(destination), exist_ok=True)
        with open(destination, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)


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

POM_NAMESPACE = {"m": "http://maven.apache.org/POM/4.0.0"}


def _pom(text, name):
    try:
        return ElementTree.fromstring(text)
    except ElementTree.ParseError as e:
        raise ManualError("%s: not a valid pom (%s)" % (name, e))


def pom_version(text, name="pom.xml"):
    """The version of the project of a pom: its own, else the one of its parent (inherited)."""
    project = _pom(text, name)
    version = project.findtext("m:version", namespaces=POM_NAMESPACE) \
        or project.findtext("m:parent/m:version", namespaces=POM_NAMESPACE)
    if not version:
        raise ManualError("%s: no version" % name)
    return version.strip()


def lesson_version_problems(lesson_pom, engine_pom):
    """The problems of the pom of the lesson against the pom of the engine (texts): its parent is GAME_PARENT, at the
    version of the engine, so that a new version of the engine does not leave the lesson on the previous one."""
    project = _pom(lesson_pom, "manual/getting-started/pom.xml")
    artifact = project.findtext("m:parent/m:artifactId", namespaces=POM_NAMESPACE)
    if artifact is None or artifact.strip() != GAME_PARENT:
        return ["manual/getting-started/pom.xml: the parent is not %s" % GAME_PARENT]
    version = (project.findtext("m:parent/m:version", namespaces=POM_NAMESPACE) or "").strip()
    engine = pom_version(engine_pom)
    if version != engine:
        return ["manual/getting-started/pom.xml: parent %s %s, the engine is %s (pom.xml): write %s"
                % (GAME_PARENT, version or "without version", engine, engine)]
    return []


def check_lesson_version():
    """lesson_version_problems of the poms of the repository."""
    with open(LESSON_POM, encoding="utf-8") as f:
        lesson = f.read()
    with open(ENGINE_POM, encoding="utf-8") as f:
        engine = f.read()
    return lesson_version_problems(lesson, engine)


def lesson_maven_command(mvn, environ, require_gl, game_folder=False):
    """The command that builds the game of the lesson as its reader does, once the engine is installed
    (tools/install.py): the game verified (its tests, its complete jar, its folder when asked). Offline unless in the
    CI."""
    offline = [] if environ.get("CI") else ["-o"]
    return [mvn, "-B"] + offline + ["-f", _relative(LESSON_POM, ROOT), "verify"] \
        + (["-Dmightylib.test.requireGL=true"] if require_gl else []) + (["-P", "game-folder"] if game_folder else [])


def getting_started(require_gl, game_folder=False):
    """Installs the engine (tools/install.py), then builds the game of the lesson (lesson_maven_command); False when
    Maven fails, after its output."""
    problems = check_lesson_version()
    if problems:
        for message in problems:
            print("manual: %s" % message, file=sys.stderr)
        return False
    command = lesson_maven_command(scenario.MVN, os.environ, require_gl, game_folder)
    try:
        if not install.install():
            return False
        print("manual: %s" % " ".join(command[1:]), flush=True)
        result = subprocess.run(command, cwd=ROOT, env=install.maven_environment(os.environ, scenario.MAVEN_JDK))
    except OSError as e:
        raise ManualError("cannot run Maven (%s, MIGHTY_MVN): %s" % (scenario.MVN, e))
    if result.returncode != 0:
        print("manual: the game of the lesson failed (Maven, exit code %d)" % result.returncode, file=sys.stderr)
        return False
    print("manual: the game of the lesson builds and passes its tests")
    return True


def build(langs, python, api):
    """Builds the languages, then the redirection and the 404 page of the root. False when MkDocs fails. api:
    "generate" (Maven, then copied), "copy" (the Javadoc already generated) or "none" (the waiting page)."""
    if api == "generate" and not generate_api():
        return False
    # Every language preprocessed before MkDocs: the problems of all their pages listed at once
    errors = check_lesson_version()
    links = api_links(None if api == "none" else load_api_index())
    transforms = page_transforms(links)
    generated = render_generated(None if api == "none" else DATA_DIR)
    for lang in langs:
        lang_dir = os.path.join(BUILD_DIR, lang)
        try:
            stage_language(lang, MANUAL_DIR, lang_dir, transforms)
        except BuildError as e:
            errors.extend(e.messages)
        stage_api(os.path.join(lang_dir, "docs"), api == "none")
        stage_generated(os.path.join(lang_dir, "docs"), generated)
    if errors:
        for message in errors:
            print("manual: %s" % message, file=sys.stderr)
        print("manual: %d problem(s) in the pages, the build failed" % len(errors), file=sys.stderr)
        return False
    if links.unchecked:
        print("manual: %d API links not checked (--no-api)" % links.unchecked)
    # The notice of Material for MkDocs at each build (end of life, MkDocs 2.0): known, see docs/decisions.md
    env = dict(os.environ, NO_MKDOCS_2_WARNING="1")
    for lang in langs:
        lang_dir = os.path.join(BUILD_DIR, lang)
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
    """(time, size) of the files under root, outside the output of Maven (target/) and the folder of the player of the
    lesson's game (data/ of manual/getting-started)."""
    state = {}
    for directory, subdirs, names in os.walk(root):
        subdirs[:] = [name for name in subdirs if name != "target"
                      and not (directory == LESSON_DIR and name in EXAMPLES_ROOT_SKIPPED)]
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


def serve(port, python, api):
    """The Javadoc is generated once (not when the sources of the engine change): the builds copy it. Without it,
    nothing to serve: stops."""
    if api == "generate":
        if not generate_api():
            raise ManualError("the Javadoc failed (Maven); --no-api serves without it")
        api = "copy"
    build(LANGUAGES, python, api)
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
                build(LANGUAGES, python, api)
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


# ---------------------------------------------------------------------------------------------------------------------
# Pages to read again after a change of the code (affected)

# The sources whose public types the pages describe
API_SOURCES = ("mightylib/src/main/java/", "mightylib-test/src/main/java/")
# The files the pages include (EXAMPLE_ROOTS, relative to the root), without the folders example_skipped
EXAMPLES_SOURCES = ("manual/examples/src/", "manual/getting-started/")
PUBLIC_TYPE = re.compile(r"\bpublic\s+(?:(?:static|final|abstract|sealed|non-sealed|strictfp)\s+)*"
                         r"(?:class|interface|enum|@interface|record)\s+(?P<name>[A-Za-z_]\w*)")


def changed_types(path, text):
    """The public types of a changed source of the API: its top-level type (the name of the file) and the public
    types it declares (nested ones included). text: None for a deleted file."""
    names = {posixpath.basename(path)[:-len(".java")]}
    if text is not None:
        names.update(match.group("name") for match in PUBLIC_TYPE.finditer(text))
    return names


def _code_texts(lines):
    """The code of a page: its fenced blocks and its inline code."""
    texts, opened = [], None
    for line in lines:
        fence = _fence(line)
        if opened is None and fence is not None:
            opened = fence
        elif opened is not None:
            if fence is not None and fence[0] == opened[0] and fence[1] >= opened[1] \
                    and not line.strip().lstrip(fence[0]):
                opened = None
            else:
                texts.append(line)
        else:
            texts.extend(match.group(0) for match in INLINE_CODE.finditer(line))
    return texts


def affected_pages(changed, read, pages):
    """[(page, [reasons])] of the pages to read again: a link [[api:...]] to a changed type or one of its members, an
    included example that changed, a changed type named in code (whole word). changed: paths of the changed files
    relative to the root (with /); read(path): the text of a changed file, None when deleted; pages: {page: text}."""
    types, examples = set(), []
    for path in changed:
        if path.endswith(".java") and path.startswith(API_SOURCES):
            types |= changed_types(path, read(path))
        elif any(path.startswith(source) and not example_skipped(path[len(source):]) for source in EXAMPLES_SOURCES):
            examples.append(path)
    result = []
    for page in sorted(pages):
        lines = pages[page].split("\n")
        reasons = []
        for _, line in outside_code(lines):
            for match in API_LINK.finditer(line):
                parts = match.group("target").partition("#")[0].strip().split(".")
                hit = sorted(types.intersection(parts))
                if hit:
                    reasons.append("links to %s (%s)" % (hit[-1], match.group(0)))
            example = EXAMPLE_LINE.match(line)
            if example is not None:
                name = example_file_name(example.group("file").strip())
                if any(matches_example(path, name) for path in examples):
                    reasons.append("includes %s, changed" % name)
        code = "\n".join(_code_texts(lines))
        for name in sorted(types):
            if re.search(r"(?<!\w)%s(?!\w)" % re.escape(name), code):
                reasons.append("names %s in code" % name)
        if reasons:
            result.append((page, _unique(reasons)))
    return result


def _git(*arguments):
    result = subprocess.run(["git"] + list(arguments), cwd=ROOT, capture_output=True, text=True, encoding="utf-8",
                            errors="replace")
    if result.returncode != 0:
        raise ManualError("git %s: %s" % (" ".join(arguments), result.stderr.strip()))
    return [line for line in result.stdout.splitlines() if line.strip()]


def affected(base):
    """affected_pages for the changes since the merge base with base, uncommitted and new files included, over the
    pages of the reference language."""
    merge_base = _git("merge-base", base, "HEAD")[0]
    changed = sorted(set(_git("diff", "--name-only", merge_base))
                     | set(_git("ls-files", "--others", "--exclude-standard")))

    def read(path):
        try:
            with open(os.path.join(ROOT, *path.split("/")), encoding="utf-8") as f:
                return f.read()
        except OSError:
            return None

    reference = os.path.join(MANUAL_DIR, REFERENCE_LANGUAGE)
    pages = {}
    for rel in _files(reference):
        if rel.endswith(".md"):
            with open(os.path.join(reference, *rel.split("/")), encoding="utf-8") as f:
                pages["manual/%s/%s" % (REFERENCE_LANGUAGE, rel)] = f.read()
    return affected_pages(changed, read, pages)


def print_translations(report):
    """The pages of each translation that need work, then the count of those up to date."""
    titles = (("missing", "not translated (the English page is shown)"),
              ("unstamped", "translated without fingerprint (the build fails): python tools/manual.py stamp"),
              ("stale", "out of date (the English page changed since)"))
    for lang, states in report.items():
        print("%s: %d up to date" % (lang, len(states["current"])))
        for state, title in titles:
            if states[state]:
                print("  %s:" % title)
                for page in states[state]:
                    print("    manual/%s/%s" % (lang, page))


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
    for command_parser in (build_parser, serve_parser):
        command_parser.add_argument("--no-api", action="store_true",
                                    help="no Javadoc (no Maven): a waiting page in its place")
    commands.add_parser("translations", help="pages of each translation: missing, out of date, up to date")
    stamp_parser = commands.add_parser("stamp", help="write the fingerprint of the English page into translated pages")
    stamp_parser.add_argument("pages", nargs="+", help="translated pages (manual/fr/...), once translated")
    affected_parser = commands.add_parser("affected", help="pages of manual/en/ to read again after the changes")
    affected_parser.add_argument("--base", default="dev", help="changes since the merge base with it (default: dev)")
    affected_parser.add_argument("--json", action="store_true", help="JSON: [{page, reasons}]")
    lesson_parser = commands.add_parser("getting-started",
                                        help="install the engine, then build and test the game of the lesson")
    lesson_parser.add_argument("--require-gl", action="store_true",
                               help="its tests fail without OpenGL instead of being skipped (the CI)")
    lesson_parser.add_argument("--game-folder", action="store_true",
                               help="make also the folder of the game (manual/getting-started/target/game-folder/out)")
    commands.add_parser("lock", help="regenerate " + REQUIREMENTS_TXT)
    commands.add_parser("clean", help="delete target/manual/")
    args = parser.parse_args()
    no_venv = getattr(args, "no_venv", False)
    try:
        if args.command in ("build", "serve"):
            python = tools_python(no_venv)
            api = "none" if args.no_api else "generate"
            if args.command == "serve":
                serve(args.port, python, api)
                return 0
            return 0 if build([args.lang] if args.lang else list(LANGUAGES), python, api) else 1
        if args.command == "getting-started":
            return 0 if getting_started(args.require_gl, args.game_folder) else 1
        if args.command == "translations":
            print_translations(translations_report())
        elif args.command == "stamp":
            for page in args.pages:
                print("manual: %s stamped %s" % (page, stamp(page)))
        elif args.command == "affected":
            pages = affected(args.base)
            if args.json:
                print(json.dumps([{"page": page, "reasons": reasons} for page, reasons in pages], indent=2))
            elif not pages:
                print("manual: no page to read again")
            else:
                for page, reasons in pages:
                    print("%s: %s" % (page, "; ".join(reasons)))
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
