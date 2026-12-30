"""Tests of tools/board.py: python -m unittest discover -s tools/tests"""
import json
import os
import subprocess
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import board  # noqa: E402

LATER = """# Plus tard

Réserve.

- **Lire** : une règle, pas un point.

## Feuille de route : le jeu d'abord
- Une règle de l'ordre.

### Petites demandes
- Une demande.

## Sauvegardes (`architecture/sauvegardes.md`)
Constat.
- **Fichiers** : premier point
  suite de la ligne ;
  - sous-point, à décider.

- Second point.
- Limites liées (`limites.md`) : « Son ».

## Succès
Absent : un point écrit en un paragraphe.

## Rendu
Par groupe.

### Simples
1. Premier.
2. Second.
"""


def points(parsed):
    return {section["title"]: [point["text"] for point in section["points"]] for section in parsed["sections"]}


class ParseTest(unittest.TestCase):
    def test_a_point_is_a_bullet_of_the_first_level(self):
        parsed = board.parse(LATER, "later")
        self.assertEqual({"Feuille de route : le jeu d'abord": [], "Petites demandes": ["Une demande."],
                          "Sauvegardes": ["**Fichiers** : premier point\n  suite de la ligne ;\n"
                                          "  - sous-point, à décider.", "Second point."],
                          "Succès": ["Absent : un point écrit en un paragraphe."], "Rendu": [],
                          "Simples": ["Premier.", "Second."]}, points(parsed))
        self.assertEqual(6, board.count(parsed))
        self.assertIn("une règle, pas un point", parsed["intro"])
        saves = parsed["sections"][2]
        self.assertEqual("Constat.", saves["text"])
        self.assertEqual(["Limites liées (`limites.md`) : « Son »."], saves["references"])

    def test_only_a_point_to_do_can_be_a_paragraph(self):
        self.assertEqual(0, board.count(board.parse("# Manques\n\n## Manques en attente\n\nAucun.\n", "requests")))

    def test_the_first_bullets_of_the_point_in_progress_count_with_the_ones_of_its_sections(self):
        parsed = board.parse("# Gros point actuel — Son\n\n- **Un** : a\n\n## Suite\n- **Deux** : b\n", "current")
        self.assertEqual({"": ["**Un** : a"], "Suite": ["**Deux** : b"]}, points(parsed))

    def test_the_point_in_progress_has_no_section(self):
        parsed = board.parse("# Gros point actuel — Son\n\nRègles.\n\n- **Un** : (U) a\n  - b\n- **Deux** : c\n",
                             "current")
        self.assertEqual({"": ["**Un** : (U) a\n  - b", "**Deux** : c"]}, points(parsed))
        self.assertEqual(["urgent"], parsed["sections"][0]["points"][0]["tags"])
        self.assertEqual("Règles.", parsed["intro"])
        self.assertEqual([], board.parse("# Gros point actuel\n\nRègles.\n", "current")["sections"])

    def test_the_tags_of_a_point(self):
        self.assertEqual(["bug", "decide"], board.tags("Saut trop haut *(bug relevé)*. À décider : la cible."))

    def test_the_priority_which_opens_a_point_is_given_apart(self):
        parsed = board.parse("# Limites\n\n- **[1]** : une règle, pas un point.\n\n## Temps\n- **[2]** **Ralenti** : a\n"
                             "  - **[0]** b\n- Sans priorité.\n\n## Son\n- **[3]** c *(bug relevé)*\n- **[2]** d\n",
                             "limits")
        self.assertEqual({"Temps": ["**Ralenti** : a\n  - **[0]** b", "Sans priorité."], "Son": ["c *(bug relevé)*", "d"]},
                         points(parsed), "the sections and their points stay in the order of the file")
        self.assertEqual([[2, None], [3, 2]],
                         [[point["priority"] for point in section["points"]] for section in parsed["sections"]])
        self.assertEqual(["bug"], parsed["sections"][1]["points"][0]["tags"])
        self.assertEqual({2: 2, 3: 1}, board.priorities(parsed))
        self.assertEqual({}, board.priorities(board.parse(LATER, "later")))


class ProjectTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = os.path.join(folder.name, "group", "engine")
        self.game = os.path.join(folder.name, "game")
        self.write(self.root, "docs/later.md", "## A\n- un\n- deux\n")
        self.write(self.root, "CLAUDE.md", "Dernière revue : **2026-12-27**.")
        self.write(self.game, "docs/manques-moteur.md",
                   "Format :\n- modèle\n\n## Manques en attente\n- **Vitesse** : a\n")

    @staticmethod
    def write(root, name, text):
        path = os.path.join(root, *name.split("/"))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as file:
            file.write(text)

    def git(self, *arguments, date="2026-12-01T12:00:00"):
        subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false"]
                       + list(arguments), cwd=self.root, check=True, stdout=subprocess.DEVNULL,
                       stderr=subprocess.DEVNULL, env=dict(os.environ, GIT_AUTHOR_DATE=date, GIT_COMMITTER_DATE=date))

    def test_the_games_beside_the_engine_are_found_with_their_requests(self):
        engine, game = board.projects(self.root)
        self.assertEqual("game", game.name)
        lists = {one["key"]: one for one in engine.data()["lists"]}
        self.assertEqual(["later", "requests"], list(lists), "the lists without a file are left out")
        self.assertEqual({"game": ["**Vitesse** : a"]}, points(lists["requests"]))
        self.assertEqual("2026-12-27", engine.data()["review"])

    def test_the_counts_of_the_terminal_give_the_priorities_of_a_list_which_has_some(self):
        self.write(self.root, "docs/limites.md", "## Temps\n- **[1]** a\n- **[3]** b\n- **[3]** c\n")
        lines = board.text(board.projects(self.root)[:1]).splitlines()
        self.assertEqual(["     2  À faire", "     3  Limites  ([1] 1, [3] 2)"], lines[1:3])

    def test_the_history_keeps_the_last_count_of_each_day(self):
        self.git("init", "-b", "dev")
        self.git("add", ".")
        self.git("commit", "-m", "two")
        for text, date in (("## A\n- un\n", "2026-12-03T09:00:00"), ("## A\n- é\n- b\n- c\n", "2026-12-03T10:00:00")):
            self.write(self.root, "docs/later.md", text)
            self.git("commit", "-am", "change", date=date)
        data = board.projects(self.root)[0].data()
        self.assertEqual("dev", data["branch"])
        self.assertEqual([["2026-12-01", 2], ["2026-12-03", 3]], data["lists"][0]["history"])

    def test_the_page_gets_the_data_again_only_when_a_file_changes(self):
        shown = board.Board(board.projects(self.root))
        first = json.loads(shown.data(""))
        self.assertIsNone(shown.data(first["signature"]))
        self.write(self.root, "docs/later.md", "## A\n- un seul\n")
        self.assertEqual(1, json.loads(shown.data(first["signature"]))["projects"][0]["lists"][0]["count"])


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.server = board.Server(0, board.Board([]))
        self.addCleanup(self.server.server_close)
        self.thread = threading.Thread(target=self.server.serve_forever)
        self.thread.start()
        self.port = self.server.server_port

    def stop(self):
        self.server.shutdown()
        self.thread.join(10)

    def test_it_answers_to_this_machine_only(self):
        self.addCleanup(self.stop)
        self.assertTrue(board.running(self.port))
        with urllib.request.urlopen("http://127.0.0.1:%d/data" % self.port) as answer:
            self.assertEqual([], json.loads(answer.read())["projects"])
        request = urllib.request.Request("http://127.0.0.1:%d/data" % self.port, headers={"Host": "elsewhere.example"})
        with self.assertRaises(urllib.error.HTTPError) as refused:
            urllib.request.urlopen(request)
        self.assertEqual(403, refused.exception.code)
        refused.exception.close()

    def test_it_stops_once_unread(self):
        board.stop_when_unread(self.server, threading.Event(), minutes=2, minute=0.01)
        self.thread.join(10)
        self.assertFalse(self.thread.is_alive())


if __name__ == "__main__":
    unittest.main()
