"""Tests of the poms a game inherits from (base-parent, game-parent), read as XML, without Maven.

  python -m unittest discover -s tools/tests
"""
import os
import unittest
import xml.etree.ElementTree as ElementTree

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
POM = "{http://maven.apache.org/POM/4.0.0}"


def read_pom(module):
    return ElementTree.parse(os.path.join(ROOT, module, "pom.xml")).getroot()


def natives(dependencies):
    """The (artifact, classifier) pairs of the dependencies that carry a classifier."""
    pairs = []
    for dependency in dependencies.findall(POM + "dependency"):
        classifier = dependency.findtext(POM + "classifier")
        if classifier is not None:
            pairs.append((dependency.findtext(POM + "artifactId"), classifier))
    return pairs


class AllNativesProfileTest(unittest.TestCase):
    def test_every_native_module_on_every_platform(self):
        # The platforms are those the profiles of base-parent recognize
        platforms = sorted(profile.findtext(POM + "properties/" + POM + "lwjgl.natives")
                           for profile in read_pom("base-parent").find(POM + "profiles")
                           if profile.findtext(POM + "id").startswith("lwjgl-natives-"))
        self.assertEqual(6, len(platforms))

        game_parent = read_pom("game-parent")
        modules = sorted(artifact for artifact, classifier in natives(game_parent.find(POM + "dependencies"))
                         if classifier == "${lwjgl.natives}")
        self.assertIn("lwjgl-sdl", modules)

        profiles = [profile for profile in game_parent.find(POM + "profiles")
                    if profile.findtext(POM + "id") == "all-natives"]
        self.assertEqual(1, len(profiles))
        expected = sorted((module, platform) for module in modules for platform in platforms)
        self.assertEqual(expected, sorted(natives(profiles[0].find(POM + "dependencies"))))


if __name__ == "__main__":
    unittest.main()
