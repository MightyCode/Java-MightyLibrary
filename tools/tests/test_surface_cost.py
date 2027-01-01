"""Tests of the reading of the measures of tools/surface_cost.py, without the game.

  python -m unittest discover -s tools/tests
"""
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import surface_cost  # noqa: E402 (after the path of tools/)


def output(largest=5, fps=900):
    """The answers of a run whose samples take 1, 9 and 2 ms, in a screen that has no place above this factor."""
    lines = ["> log GL RENDERER  1 line(s)", "  --  GL RENDERER  : Some card/PCIe"]
    for _, factor, surface in surface_cost.cases():
        shown = min(factor, largest)
        window = {"scaleFactor": shown, "surfaceScale": shown if surface == "window" else 1}
        lines += ["> window", "  ok  Target window : 1 " + json.dumps(window, separators=(",", ":"))]
        for milliseconds in (1.0, 9.0, 2.0):
            stats = {"fps": fps, "frameGpuMs": milliseconds, "lights2D": {"imageGpuMs": 0.5},
                     "screenEffects2D": {"gpuMs": 0.25}}
            lines.append("  ok  Statistics " + json.dumps(stats, separators=(",", ":")))
    return "\n".join(lines)


class SurfaceCostTest(unittest.TestCase):
    def test_one_row_by_case_with_the_median(self):
        rows = surface_cost.rows(output())
        self.assertEqual(18, len(rows))
        self.assertEqual({"place": "open water", "factor": 2, "surface": "virtual", "frameGpuMs": 2.0,
                          "lightGpuMs": 0.5, "effectsGpuMs": 0.25}, rows[0])
        self.assertIn("2400x1350", surface_cost.table(rows))

    def test_a_window_cut_by_the_screen_has_no_row(self):
        self.assertEqual({2, 4}, {row["factor"] for row in surface_cost.rows(output(largest=4))})

    def test_a_hidden_window_has_no_row(self):
        self.assertEqual([], surface_cost.rows(output(fps=5)))

    def test_missing_samples_are_refused(self):
        with self.assertRaises(ValueError):
            surface_cost.rows("\n".join(output().splitlines()[:-1]))

    def test_the_card_is_named(self):
        self.assertEqual("Some card/PCIe", surface_cost.card(output()))
        self.assertEqual("unknown card", surface_cost.card(""))

    def test_as_many_steps_as_cases(self):
        steps = surface_cost.steps()
        self.assertEqual(18, steps.count("?window"))
        self.assertEqual(54, steps.count(surface_cost.STATS))


if __name__ == "__main__":
    unittest.main()
