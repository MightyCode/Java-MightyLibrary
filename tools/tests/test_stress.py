"""Tests of the combination of several launches of tools/stress.py, without the game.

  python -m unittest discover -s tools/tests
"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import stress  # noqa: E402 (after the path of tools/)


def run_row(render_ms, calls=3.0):
    row = stress.case_dict(("svg-1k", "svg", 0, False, False, 97.0, 3))
    row.update({"frameMs": render_ms + 1, "renderCpuMs": render_ms, "drawCallsPerFrame": calls,
                "batchFlushesPerFrame": 1.0, "samplesRenderCpuMs": [render_ms] * stress.SAMPLES})
    return row


class CombineRunsTest(unittest.TestCase):
    def test_median_of_the_medians_and_spread(self):
        row = stress.combine_runs([run_row(80.0), run_row(120.0), run_row(85.0)])
        self.assertEqual(85.0, row["renderCpuMs"])
        self.assertEqual(80.0, row["minRenderCpuMs"])
        self.assertEqual(120.0, row["maxRunRenderCpuMs"])
        self.assertEqual([80.0, 120.0, 85.0], row["runsRenderCpuMs"])
        self.assertTrue(row["pass"])

    def test_one_slow_launch_does_not_fail_the_case(self):
        self.assertTrue(stress.combine_runs([run_row(90.0), run_row(130.0), run_row(92.0)])["pass"])
        self.assertFalse(stress.combine_runs([run_row(130.0), run_row(130.0), run_row(92.0)])["pass"])

    def test_draw_calls_checked(self):
        self.assertFalse(stress.combine_runs([run_row(50.0, calls=4.0)])["pass"])

    def test_one_launch_keeps_its_samples(self):
        row = stress.combine_runs([run_row(50.0)])
        self.assertEqual([50.0] * stress.SAMPLES, row["samplesRenderCpuMs"])
        self.assertNotIn("samplesRenderCpuMs", stress.combine_runs([run_row(50.0), run_row(51.0)]))


if __name__ == "__main__":
    unittest.main()
