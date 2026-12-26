"""Tests of the lines of the test kit read by tools/references.py: python -m unittest discover -s tools/tests"""

import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import references  # noqa: E402 (after the path of tools/)


class CiCapturesTest(unittest.TestCase):
    # One artifact for each part of the tests of the CI: a module can be in two of them, or in none
    def test_the_captures_of_a_module_are_found_in_every_artifact(self):
        with tempfile.TemporaryDirectory() as folder:
            found = [os.path.join(folder, artifact, "demo", "target", "references", references.CI_KEY)
                     for artifact in ("references-demo", "references-examples")]
            for source in found:
                os.makedirs(source)
            self.assertEqual(found, references.ci_captures(folder, "demo"))
            self.assertEqual([], references.ci_captures(folder, "kit"))


class ReferenceLinesTest(unittest.TestCase):
    # With one engine in the JVM, the line of the Logger has no engine name
    def test_lines_without_engine_name(self):
        output = "--Reference key: windows-nvidia\n--Reference updated Sprites2D.png (new)\n" \
                 "--Reference unchanged Text.png\nother line\n"
        self.assertEqual("windows-nvidia", references.KEY_LINE.search(output).group(1))
        self.assertEqual(["--Reference updated Sprites2D.png (new)", "--Reference unchanged Text.png"],
                         [line.group(0) for line in references.REFERENCE_LINE.finditer(output)])

    # From two engines in the JVM, the name of the engine comes first: "--[name] message" or "--[no engine] message"
    def test_lines_with_engine_name(self):
        output = "--[game#2] Reference key: linux-mesa-llvmpipe\n--[no engine] Reference unchanged Text.png\n" \
                 "--[game] Reference updated Sprites2D.png (2 pixels)\n"
        self.assertEqual("linux-mesa-llvmpipe", references.KEY_LINE.search(output).group(1))
        self.assertEqual(["unchanged", "updated"],
                         [line.group(1) for line in references.REFERENCE_LINE.finditer(output)])

    def test_other_lines_are_ignored(self):
        output = "--Loaded Reference key: x\n--[a] [b] Reference key: y\n"
        self.assertIsNone(references.KEY_LINE.search(output))


if __name__ == "__main__":
    unittest.main()
