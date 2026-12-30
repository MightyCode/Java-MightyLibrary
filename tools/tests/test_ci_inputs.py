"""Tests of tools/ci_inputs.py: python -m unittest discover -s tools/tests"""
import os
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import ci_inputs  # noqa: E402


class PathsTest(unittest.TestCase):
    def test_the_docs_are_not_tested(self):
        for path in ("docs/tests.md", "CLAUDE.md", "manual/en/index.md", ".claude/skills/pr-ml/SKILL.md"):
            self.assertFalse(ci_inputs.is_tested(path), path)

    def test_everything_else_is(self):
        for path in ("mightylib/pom.xml", ".github/workflows/ci.yml", "manual/examples/pom.xml", "resources/a.md",
                     "manual/getting-started/pom.xml", "tools/scenario.py", "demo/docs/a.txt", "licence.md"):
            self.assertTrue(ci_inputs.is_tested(path), path)


class CommitsTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = folder.name
        self.git("init", "-q", "-b", "dev")

    def git(self, *arguments):
        identity = ["-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false", "-c",
                    "core.autocrlf=false"]
        return subprocess.run(["git", *identity, *arguments], cwd=self.root, check=True, capture_output=True,
                              text=True).stdout.strip()

    def commit(self, path, text):
        file = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(file), exist_ok=True)
        with open(file, "w", encoding="utf-8") as opened:
            opened.write(text)
        self.git("add", "-A")
        self.git("commit", "-q", "-m", path)
        return self.git("rev-parse", "HEAD")

    def test_a_commit_of_docs_has_the_code_of_the_one_before(self):
        self.commit("src/a.txt", "1")
        code = self.commit("src/a.txt", "2")
        docs = self.commit("docs/a.md", "1")
        self.assertEqual([docs, code], ci_inputs.same_inputs(self.root))

    def test_a_merge_has_the_code_of_its_branch_only_when_dev_did_not_move(self):
        self.commit("src/a.txt", "1")
        self.git("checkout", "-q", "-b", "topic")
        topic = self.commit("src/b.txt", "1")
        self.git("checkout", "-q", "dev")
        self.git("merge", "-q", "--no-ff", "topic", "-m", "merge")
        self.assertIn(topic, ci_inputs.same_inputs(self.root))

        self.git("checkout", "-q", "topic")
        self.commit("src/b.txt", "2")
        self.git("checkout", "-q", "dev")
        self.commit("src/c.txt", "1")
        self.git("merge", "-q", "--no-ff", "topic", "-m", "merge again")
        self.assertEqual([self.git("rev-parse", "HEAD")], ci_inputs.same_inputs(self.root))

    def test_only_a_green_commit_counts(self):
        self.assertEqual("b", ci_inputs.tested_commit(["a", "b", "c"], lambda commit: commit != "a"))
        self.assertEqual("", ci_inputs.tested_commit(["a", "b"], lambda commit: False))

    def test_the_key_of_the_caches_changes_with_a_pom_or_the_workflow_only(self):
        self.commit("pom.xml", "1")
        first = ci_inputs.cache_key(root=self.root)
        self.commit("src/a.txt", "1")
        self.commit("docs/pom.xml.md", "1")
        self.assertEqual(first, ci_inputs.cache_key(root=self.root))
        self.commit("demo/pom.xml", "1")
        second = ci_inputs.cache_key(root=self.root)
        self.assertNotEqual(first, second)
        self.commit(".github/workflows/ci.yml", "1")
        self.assertNotEqual(second, ci_inputs.cache_key(root=self.root))

    def test_a_cache_the_branch_does_not_hold_for_this_key_is_missing(self):
        held = ["maven-library-abc", "maven-kit-old", "maven-coverage-abc"]
        self.assertEqual(["kit"], ci_inputs.missing_caches("abc", ["library", "kit", "coverage"], held))
        self.assertEqual([], ci_inputs.missing_caches("abc", ["library", "coverage"], held))
        self.assertEqual(["library"], ci_inputs.missing_caches("abc", ["library"], None), "GitHub did not answer")


if __name__ == "__main__":
    unittest.main()
