"""Tests of tools/merge_when_green.py: python -m unittest discover -s tools/tests"""
import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import merge_when_green  # noqa: E402


def run(status, conclusion=""):
    return [{"databaseId": 7, "status": status, "conclusion": conclusion}]


class OutcomeTest(unittest.TestCase):
    def test_only_a_whole_green_run_merges(self):
        self.assertEqual("merge", merge_when_green.outcome(run("completed", "success"), 0))
        for conclusion in ("failure", "cancelled", "timed_out", "skipped"):
            self.assertIn("7 is red (" + conclusion, merge_when_green.outcome(run("completed", conclusion), 0))

    def test_a_run_not_over_is_waited_for(self):
        for status in ("queued", "in_progress", "waiting"):
            self.assertEqual("wait", merge_when_green.outcome(run(status), 600))
        self.assertIn("does not end", merge_when_green.outcome(run("in_progress"), merge_when_green.END_TIMEOUT))

    def test_a_run_not_created_yet_is_waited_for_a_while(self):
        self.assertEqual("wait", merge_when_green.outcome([], 0))
        self.assertIn("no run", merge_when_green.outcome([], merge_when_green.START_TIMEOUT))


if __name__ == "__main__":
    unittest.main()
