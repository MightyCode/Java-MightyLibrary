"""Tests of tools/slowest_tests.py: python -m unittest discover -s tools/tests"""
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import slowest_tests  # noqa: E402


class ReadTest(unittest.TestCase):
    def test_the_slowest_come_first_whatever_the_module(self):
        with tempfile.TemporaryDirectory() as root:
            for module, name, time in (("a", "x.FastTest", "0.5"), ("b/c", "y.SlowTest", "1,234.5")):
                folder = os.path.join(root, module, "target", "surefire-reports")
                os.makedirs(folder)
                with open(os.path.join(folder, "TEST-" + name + ".xml"), "w", encoding="utf-8") as file:
                    file.write('<testsuite name="%s" time="%s"><testcase name="m" time="%s"/></testsuite>'
                               % (name, time, time))
            classes, methods = slowest_tests.read(root)
        self.assertEqual([(1234.5, "SlowTest"), (0.5, "FastTest")], classes)
        self.assertEqual([(1234.5, "SlowTest.m"), (0.5, "FastTest.m")], methods)


if __name__ == "__main__":
    unittest.main()
