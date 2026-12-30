#!/usr/bin/env python3
"""The board of the project in the browser: the point in progress, what remains and the known limits, counted and
readable without an editor. It reads docs/ of the engine and of the games beside it, and never writes in them.

Usage:
    python tools/board.py               # opens the board; it follows the files, and stops after 30 minutes unread
    python tools/board.py --shortcut    # puts a shortcut to it on the desktop (Windows)
    python tools/board.py --text        # only the counts, in the terminal
"""
import argparse
import glob
import http.server
import json
import os
import re
import subprocess
import sys
import threading
import urllib.error
import urllib.parse
import urllib.request
import webbrowser

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PORT = 7790
NAME = "mightylib-board"
IDLE_MINUTES = 30
# git would flash a console window at each call when the board runs without one (pythonw)
NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)

# Key, label, file of docs/. The engine reads the requests of the games in their own folder (requests)
ENGINE_LISTS = (("current", "En cours", "current.md"), ("later", "À faire", "later.md"),
                ("limits", "Limites", "limites.md"), ("discussion", "À discuter", "futur-discussion.md"))
GAME_LISTS = (("current", "En cours", "current.md"), ("later", "À faire", "later.md"),
              ("limits", "Limites", "limites.md"), ("notes", "Notes du moteur", "notes-moteur.md"),
              ("requests", "Demandes au moteur", "manques-moteur.md"))
REQUESTS_FILE = "manques-moteur.md"

HEADING = re.compile(r"^(#{1,6}) +(.*)$")
BULLET = re.compile(r"^(?:[-*]|\d+\.) +(.*)$")
# Bullets that only point to another file: nothing to do or to know by themselves
REFERENCE = re.compile(r"^(Limites liées|Notes du moteur) \(`")
ROADMAP = "Feuille de route"
# The priority which opens a limit, from **[0]** (absolute urgency) to **[3]** (only if the need shows)
PRIORITY = re.compile(r"^\*\*\[([0-3])\]\*\* *")


def tags(text):
    found = []
    if "(U)" in text:
        found.append("urgent")
    if "bug relevé" in text:
        found.append("bug")
    if re.search(r"à (décider|discuter)", text, re.IGNORECASE):
        found.append("decide")
    return found


def point_of(text):
    """A point without the priority which opens it: this one is given apart, None for a point which has none."""
    priority = PRIORITY.match(text)
    if priority:
        text = text[priority.end():]
    return {"text": text, "tags": tags(text), "priority": int(priority.group(1)) if priority else None}


def parse(text, kind):
    """A file of docs/ as its title, its introduction and its sections, each with its points: the bullets of the first
    level. The bullets before the first section are the rules of the file, except in the point in progress, where they
    are the points, in a section without a title. Sections and points stay in the order of the file."""
    result = {"title": "", "intro": [], "sections": []}
    opening = section = {"title": "", "level": 2, "text": [], "points": [], "references": []}
    bullet = None
    for line in text.splitlines():
        heading = HEADING.match(line)
        if heading:
            bullet = None
            if len(heading.group(1)) == 1:
                result["title"] = heading.group(2).strip()
                continue
            # Without the files of the architecture which end it: Sauvegardes (`architecture/sauvegardes.md`)
            name = re.sub(r"\s*\(`architecture.*\)$", "", heading.group(2).strip()).replace("`", "")
            section = {"title": name, "level": len(heading.group(1)), "text": [], "points": [], "references": []}
            result["sections"].append(section)
            continue
        if not result["sections"] and kind != "current":
            result["intro"].append(line)
            continue
        start = BULLET.match(line)
        if start:
            bullet = [start.group(1)]
            rules = section["title"].startswith(ROADMAP)
            section["references" if rules or REFERENCE.match(start.group(1)) else "points"].append(bullet)
        elif bullet is not None and (line.startswith(" ") or not line.strip()):
            bullet.append(line)
        else:
            bullet = None
            (section["text"] if result["sections"] else result["intro"]).append(line)
    if opening["points"] or opening["references"]:
        result["sections"].insert(0, opening)
    for section in result["sections"]:
        section["text"] = "\n".join(section["text"]).strip()
        section["references"] = ["\n".join(lines).strip() for lines in section["references"]]
        points = ["\n".join(lines).strip() for lines in section["points"]]
        # A point still to do can be written as a paragraph alone, without any bullet
        if kind == "later" and section["level"] == 2 and not points and section["text"] \
                and not section["title"].startswith(ROADMAP) and not has_children(result["sections"], section):
            points, section["text"] = [section["text"]], ""
        section["points"] = [point_of(point) for point in points]
    result["intro"] = "\n".join(result["intro"]).strip()
    return result


def has_children(sections, section):
    following = next(index for index, other in enumerate(sections) if other is section) + 1
    return following < len(sections) and sections[following]["level"] > section["level"]


def count(parsed):
    return sum(len(section["points"]) for section in parsed["sections"])


def priorities(parsed):
    """The number of points of each priority a list uses, by priority: nothing for a list without priorities."""
    found = [point["priority"] for section in parsed["sections"] for point in section["points"]
             if point["priority"] is not None]
    return {priority: found.count(priority) for priority in sorted(set(found))}


def read(path):
    try:
        with open(path, encoding="utf-8-sig") as file:
            return file.read()
    except FileNotFoundError:
        return None


def games(root=ROOT):
    """The games beside the engine: the folders which keep a list of requests to it."""
    found = []
    parent = os.path.dirname(root)
    for folder in (parent, os.path.dirname(parent)):
        for path in sorted(glob.glob(os.path.join(glob.escape(folder), "*", "docs", REQUESTS_FILE))):
            game = os.path.dirname(os.path.dirname(path))
            if game != root and game not in found:
                found.append(game)
    return found


def git(folder, *arguments, data=None):
    """The output of git as bytes, None when it fails (no git, no repository)."""
    try:
        done = subprocess.run(["git", "-C", folder] + list(arguments), input=data, stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL, creationflags=NO_WINDOW, check=False)
    except OSError:
        return None
    return done.stdout if done.returncode == 0 else None


def blobs(folder, names):
    """The content of blobs, read by one process."""
    output = git(folder, "cat-file", "--batch", data="\n".join(names).encode())
    contents, position = {}, 0
    for name in names if output else ():
        end = output.index(b"\n", position)
        size = int(output[position:end].split()[2])
        contents[name] = output[end + 1:end + 1 + size].decode("utf-8", "replace")
        position = end + size + 2
    return contents


def history(folder, lists):
    """For each list, its count at the end of each day it changed: {key: [[day, count], ...]}, the oldest first. The
    commits of the merged branches count, by their date: a branch merged late changes the days it was written,
    and a day with two branches at once can be a point or two away."""
    keys = {"docs/" + name: key for key, _, name in lists}
    log = git(folder, "log", "--date-order", "--reverse", "--raw", "--no-abbrev", "--no-renames",
              "--format=@%cs", "--", *keys)
    if not log:
        return {}
    changes, day = {}, ""
    for line in log.decode("utf-8", "replace").splitlines():
        if line.startswith("@"):
            day = line[1:]
        elif line.startswith(":"):
            before, path = line.split("\t", 1)
            _, _, _, blob, status = before.split()
            changes.setdefault(keys[path], {})[day] = None if status == "D" else blob
    names = sorted({blob for days in changes.values() for blob in days.values() if blob})
    contents = blobs(folder, names)
    return {key: [[day, count(parse(contents.get(blob, ""), key)) if blob else 0] for day, blob in sorted(days.items())]
            for key, days in changes.items()}


class Project:
    """A repository with its lists in docs/."""

    def __init__(self, folder, name, lists, requests=()):
        self.folder, self.name, self.lists, self.requests = folder, name, lists, requests
        directory = git(folder, "rev-parse", "--absolute-git-dir")
        self.git_directory = directory.decode("utf-8", "replace").strip() if directory else None
        self.past, self.past_of = {}, None

    def path(self, *names):
        return os.path.join(self.folder, *names)

    def head(self):
        """What changes with each commit and each change of branch, read without running git."""
        return [stamp(os.path.join(self.git_directory, *name)) for name in (("HEAD",), ("logs", "HEAD"))] \
            if self.git_directory else []

    def signature(self):
        files = [self.path("docs", name) for _, _, name in self.lists] + [self.path("CLAUDE.md"),
                                                                          self.path("docs", "plan")]
        files += [os.path.join(game, "docs", REQUESTS_FILE) for game in self.requests]
        return [stamp(path) for path in files] + self.head()

    def branch(self):
        text = read(os.path.join(self.git_directory, "HEAD")) if self.git_directory else None
        return (text or "").strip().replace("ref: refs/heads/", "")

    def data(self):
        head = self.head()
        if self.past_of != head:
            self.past, self.past_of = history(self.folder, self.lists), head
        lists = []
        for key, label, name in self.lists:
            text = read(self.path("docs", name))
            if text is not None:
                parsed = parse(text, key)
                lists.append(dict(parsed, key=key, label=label, file="docs/" + name, count=count(parsed),
                                  history=self.past.get(key, [])))
        if self.requests:
            lists.append(self.requests_of_games())
        review = re.search(r"Dernière revue : \*\*(\d{4}-\d\d-\d\d)\*\*", read(self.path("CLAUDE.md")) or "")
        plans = sorted(os.path.basename(path) for path in glob.glob(glob.escape(self.path("docs", "plan")) + "/*.md"))
        return {"name": self.name, "folder": self.folder, "branch": self.branch(), "lists": lists, "plans": plans,
                "review": review.group(1) if review else None}

    def requests_of_games(self):
        sections = []
        for game in self.requests:
            points = [point for section in parse(read(os.path.join(game, "docs", REQUESTS_FILE)) or "",
                                                 "requests")["sections"] for point in section["points"]]
            sections.append({"title": os.path.basename(game), "level": 2, "text": "", "points": points,
                             "references": []})
        result = {"title": "Demandes des jeux", "intro": "", "sections": sections}
        return dict(result, key="requests", label="Demandes des jeux", file="docs/" + REQUESTS_FILE + " de chaque jeu",
                    count=count(result), history=[])


def stamp(path):
    try:
        status = os.stat(path)
        return [status.st_mtime_ns, status.st_size]
    except OSError:
        return None


def projects(root=ROOT):
    found = games(root)
    return [Project(root, "Moteur", ENGINE_LISTS, found)] \
        + [Project(game, os.path.basename(game), GAME_LISTS) for game in found]


class Board:
    def __init__(self, listed):
        self.projects = listed
        self.lock = threading.Lock()
        self.signature, self.body = None, b""
        self.asked = True

    def data(self, known):
        """The projects as JSON with their signature, None when the page already has this state."""
        with self.lock:
            signature = "%08x" % (hash(json.dumps([p.signature() for p in self.projects])) & 0xffffffff)
            if signature == known:
                return None
            if signature != self.signature:
                self.body = json.dumps({"signature": signature, "projects": [p.data() for p in self.projects]},
                                       ensure_ascii=False).encode("utf-8")
                self.signature = signature
            return self.body


class Handler(http.server.BaseHTTPRequestHandler):
    server_version = NAME

    def do_GET(self):  # noqa: N802 (name of http.server)
        # A page of another site which would point its own name to this machine
        if self.headers.get("Host") not in ("127.0.0.1:%d" % self.server.server_port,
                                            "localhost:%d" % self.server.server_port):
            self.answer(403, "text/plain", b"")
            return
        self.server.board.asked = True
        url = urllib.parse.urlsplit(self.path)
        if url.path == "/":
            with open(os.path.join(ROOT, "tools", "board.html"), "rb") as file:
                self.answer(200, "text/html; charset=utf-8", file.read())
        elif url.path == "/data":
            body = self.server.board.data(urllib.parse.parse_qs(url.query).get("known", [""])[0])
            self.answer(204 if body is None else 200, "application/json; charset=utf-8", body or b"")
        else:
            self.answer(404, "text/plain", b"")

    def answer(self, status, kind, body):
        self.send_response(status)
        if status != 204:
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *arguments):
        """Nothing: without a console (pythonw) there is no error output to write to."""


class Server(http.server.ThreadingHTTPServer):
    # On Windows, the reuse of the address would let two boards listen to the same port
    allow_reuse_address = os.name != "nt"
    daemon_threads = True

    def __init__(self, port, board):
        super().__init__(("127.0.0.1", port), Handler)
        self.board = board


def stop_when_unread(server, stopped, minutes=IDLE_MINUTES, minute=60):
    """Stops the server once no page has asked for anything during these minutes. They are counted one by one, so the
    sleep of the computer does not count."""
    idle = 0
    while idle < minutes and not stopped.wait(minute):
        idle = 0 if server.board.asked else idle + 1
        server.board.asked = False
    server.shutdown()


def running(port):
    """True when a board already answers on this port."""
    try:
        with urllib.request.urlopen("http://127.0.0.1:%d/" % port, timeout=2) as answer:
            return answer.headers.get("Server", "").startswith(NAME)
    except (urllib.error.URLError, OSError):
        return False


def shortcut(folder=None):
    """Creates the shortcut, on the desktop without a folder. Returns its path."""
    python = os.path.join(os.path.dirname(sys.executable), "pythonw.exe")
    script = ("$f = $env:BOARD_FOLDER; if (-not $f) { $f = [Environment]::GetFolderPath('Desktop') }; "
              "$p = Join-Path $f 'MightyLibrary - Tableau.lnk'; "
              "$s = (New-Object -ComObject WScript.Shell).CreateShortcut($p); $s.TargetPath = $env:BOARD_PYTHON; "
              "$s.Arguments = '\"' + $env:BOARD_TOOL + '\"'; $s.WorkingDirectory = $env:BOARD_ROOT; "
              "$s.IconLocation = $env:BOARD_ICON; $s.Save(); "
              "[Console]::OutputEncoding = [Text.Encoding]::UTF8; [Console]::Write($p)")
    environment = dict(os.environ, BOARD_FOLDER=folder or "", BOARD_PYTHON=python, BOARD_ROOT=ROOT,
                       BOARD_TOOL=os.path.abspath(__file__), BOARD_ICON=os.path.join(ROOT, "logo", "logo.ico"))
    done = subprocess.run(["powershell", "-NoProfile", "-Command", script], env=environment, check=True,
                          stdout=subprocess.PIPE)
    return done.stdout.decode("utf-8")


def text(listed):
    lines = []
    for project in listed:
        data = project.data()
        lines.append("%s (%s)" % (data["name"], data["branch"]))
        for one in data["lists"]:
            by_priority = ", ".join("[%d] %d" % pair for pair in priorities(one).items())
            lines.append("  %4d  %s%s" % (one["count"], one["label"], "  (" + by_priority + ")" if by_priority else ""))
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description="The board of the project in the browser")
    parser.add_argument("--port", type=int, default=PORT)
    parser.add_argument("--no-open", action="store_true", help="serve without opening the browser")
    parser.add_argument("--shortcut", action="store_true", help="put a shortcut on the desktop (Windows), then stop")
    parser.add_argument("--text", action="store_true", help="print the counts, then stop")
    arguments = parser.parse_args()
    if arguments.shortcut:
        print(shortcut())
        return 0
    if arguments.text:
        print(text(projects()))
        return 0
    address = "http://127.0.0.1:%d/" % arguments.port
    # The port first: on Windows, a connection to a port nobody listens to takes two seconds to be refused
    try:
        server = Server(arguments.port, Board(projects()))
    except OSError as error:
        if not running(arguments.port):
            print("Port %d is taken (%s): choose another one with --port" % (arguments.port, error))
            return 1
        server = None
    if not arguments.no_open:
        webbrowser.open(address)
    if server:
        serve(server, address)
    return 0


def serve(server, address):
    stopped = threading.Event()
    threading.Thread(target=stop_when_unread, args=(server, stopped), daemon=True).start()
    print("Board on %s (Ctrl+C to stop)" % address, flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        stopped.set()
    server.server_close()


if __name__ == "__main__":
    sys.exit(main())
