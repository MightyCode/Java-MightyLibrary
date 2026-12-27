"""Tests of tools/inspection_scope.py: python -m unittest discover -s tools/tests"""

import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import inspection_scope as scope  # noqa: E402 (after the path of tools/)

MODULES = ["mightylib", "mightylib-test", "manual/examples"]


class InspectionScopeTest(unittest.TestCase):
    def test_source_from_its_module_and_from_its_source_folder(self):
        self.assertEqual(["src/main/java/io/A.java", "io/A.java"],
                         scope.paths_in_module("mightylib/src/main/java/io/A.java", MODULES))
        self.assertEqual(["src/test/java16/io/A.java", "io/A.java"],
                         scope.paths_in_module("mightylib/src/test/java16/io/A.java", MODULES))

    def test_module_whose_name_starts_like_another(self):
        self.assertEqual(["pom.xml"], scope.paths_in_module("mightylib-test/pom.xml", MODULES))

    def test_file_out_of_the_modules_keeps_its_path(self):
        self.assertEqual(["docs/a-b.md"], scope.paths_in_module("docs/a-b.md", MODULES))
        self.assertEqual(["manual/getting-started/src/main/java/A.java"],
                         scope.paths_in_module("manual/getting-started/src/main/java/A.java", MODULES))

    def test_scope_without_duplicates(self):
        xml = scope.scope_xml(["mightylib/pom.xml", "mightylib-test/pom.xml", "CLAUDE.md"], MODULES)
        self.assertIn('name="Branche" pattern="file:pom.xml||file:CLAUDE.md"', xml)


if __name__ == "__main__":
    unittest.main()
