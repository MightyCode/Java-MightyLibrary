"""Tests of the installation of the engine in the local Maven repository (tools/install.py), without Maven.

  python -m unittest discover -s tools/tests
"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import install  # noqa: E402 (after the path of tools/)


class InstallCommandTest(unittest.TestCase):
    def test_offline_outside_the_ci(self):
        self.assertEqual(["mvn", "-B", "-q", "-o", "install", "-DskipTests"], install.install_command("mvn", {}))

    def test_online_in_the_ci_or_when_asked(self):
        self.assertEqual(["mvn", "-B", "-q", "install", "-DskipTests"],
                         install.install_command("mvn", {"CI": "true"}))
        self.assertEqual(["mvn", "-B", "-q", "install", "-DskipTests"], install.install_command("mvn", {}, True))

    def test_maven_of_the_machine(self):
        self.assertEqual("/path/to/mvn.cmd", install.install_command("/path/to/mvn.cmd", {})[0])


class MavenEnvironmentTest(unittest.TestCase):
    def test_jdk_given_to_maven(self):
        environ = {"PATH": "/bin", "JAVA_HOME": "/old/jdk"}
        environment = install.maven_environment(environ, "/jdks/21")
        self.assertEqual({"PATH": "/bin", "JAVA_HOME": "/jdks/21"}, environment)
        # The environment of the process is not changed
        self.assertEqual("/old/jdk", environ["JAVA_HOME"])

    def test_no_jdk_keeps_the_environment(self):
        self.assertEqual({"JAVA_HOME": "/old/jdk"}, install.maven_environment({"JAVA_HOME": "/old/jdk"}, None))
        self.assertEqual({}, install.maven_environment({}, ""))


if __name__ == "__main__":
    unittest.main()
