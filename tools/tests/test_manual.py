"""Tests of the preprocessing of the user manual (tools/manual.py), without MkDocs.

  python -m unittest discover -s tools/tests
"""
import json
import os
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import manual  # noqa: E402 (after the path of tools/)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


class TempDirTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="manual-test-")
        self.manual_dir = os.path.join(self.tmp, "manual")
        self.build_dir = os.path.join(self.tmp, "build")
        self.site_dir = os.path.join(self.tmp, "site")

    def tearDown(self):
        shutil.rmtree(self.tmp)

    def source(self, lang, rel, text):
        write(os.path.join(self.manual_dir, lang, *rel.split("/")), text)

    def stage(self, lang, transforms=None):
        lang_dir = os.path.join(self.build_dir, lang)
        manual.stage_language(lang, self.manual_dir, lang_dir, transforms)
        return os.path.join(lang_dir, "docs")


class StageTest(TempDirTest):
    def setUp(self):
        super().setUp()
        self.source("en", "index.md", "# Home\n\nWelcome.\n")
        self.source("en", "concepts/scenes.md", "# Scenes\n\nA scene.\n")
        self.source("en", "concepts/image.png", "not really an image")
        self.source("fr", "index.md", "# Accueil\n\nBienvenue.\n")

    def test_tree_of_each_language(self):
        expected = ["concepts/image.png", "concepts/scenes.md", "index.md"]
        for lang in manual.LANGUAGES:
            self.assertEqual(expected, sorted(manual._files(self.stage(lang))), lang)

    def test_english_only_page_copied_in_french_with_the_notice_under_its_title(self):
        text = read(os.path.join(self.stage("fr"), "concepts", "scenes.md"))
        notice = manual.FALLBACK_NOTICES["fr"]
        self.assertEqual("# Scenes\n\n!!! note \"\"\n    %s\n\nA scene.\n" % notice, text)

    def test_translated_page_untouched(self):
        self.assertEqual("# Accueil\n\nBienvenue.\n", read(os.path.join(self.stage("fr"), "index.md")))

    def test_reference_language_has_no_notice(self):
        self.assertEqual("# Scenes\n\nA scene.\n", read(os.path.join(self.stage("en"), "concepts", "scenes.md")))

    def test_other_files_of_the_reference_language_copied(self):
        self.assertEqual("not really an image", read(os.path.join(self.stage("fr"), "concepts", "image.png")))

    def test_page_only_in_the_translation_kept(self):
        self.source("fr", "extra.md", "# En plus\n")
        self.assertIn("extra.md", manual._files(self.stage("fr")))
        self.assertNotIn("extra.md", manual._files(self.stage("en")))

    def test_stale_pages_removed(self):
        docs = self.stage("en")
        os.remove(os.path.join(self.manual_dir, "en", "concepts", "scenes.md"))
        self.stage("en")
        self.assertFalse(os.path.exists(os.path.join(docs, "concepts", "scenes.md")))

    def test_windows_line_ends_written_as_lf(self):
        with open(os.path.join(self.manual_dir, "en", "crlf.md"), "wb") as f:
            f.write(b"# Title\r\n\r\nText.\r\n")
        with open(os.path.join(self.stage("en"), "crlf.md"), "rb") as f:
            self.assertEqual(b"# Title\n\nText.\n", f.read())

    def test_missing_language_refused(self):
        shutil.rmtree(os.path.join(self.manual_dir, "fr"))
        with self.assertRaises(manual.ManualError):
            self.stage("fr")

    def test_transforms_applied_in_order_page_by_page(self):
        seen = []

        def first(text, page):
            seen.append(("first", page.path))
            return text + "1"

        def second(text, page):
            seen.append(("second", page.path))
            return text + "2" + page.lang + ("F" if page.fallback else "")

        docs = self.stage("fr", [first, second])
        self.assertEqual([("first", "concepts/scenes.md"), ("second", "concepts/scenes.md"),
                          ("first", "index.md"), ("second", "index.md")], seen)
        self.assertTrue(read(os.path.join(docs, "concepts", "scenes.md")).endswith("12frF"))
        self.assertTrue(read(os.path.join(docs, "index.md")).endswith("12fr"))


class FallbackNoticeTest(unittest.TestCase):
    NOTICE = '!!! note ""\n    ' + manual.FALLBACK_NOTICES["fr"]

    def notice(self, text, lang="fr", fallback=True):
        return manual.fallback_notice(text, manual.Page(lang, "page.md", fallback))

    def test_under_the_front_matter_and_the_title(self):
        text = "---\ntitle: Scenes\n---\n\n# Scenes\nText.\n"
        self.assertEqual("---\ntitle: Scenes\n---\n\n# Scenes\n\n%s\n\nText.\n" % self.NOTICE, self.notice(text))

    def test_at_the_top_without_title(self):
        self.assertEqual("\n%s\n\nText.\n" % self.NOTICE, self.notice("Text.\n"))

    def test_none_for_a_translated_page(self):
        self.assertEqual("# Title\n", self.notice("# Title\n", fallback=False))

    def test_none_for_a_language_without_notice(self):
        self.assertEqual("# Title\n", self.notice("# Title\n", lang="en"))


class FallbackAnchorsTest(TempDirTest):
    def anchors(self, text, fallback=True, path="guides/combat.md"):
        transform = manual.fallback_anchors(self.manual_dir)
        return transform(text, manual.Page("fr", path, fallback))

    def test_slugs_of_the_titles_as_mkdocs_makes_them(self):
        self.assertEqual("points-and-boxes-in-the-world", manual.heading_slug("Points and boxes in the world"))
        self.assertEqual("points-et-boites-dans-le-monde", manual.heading_slug("Points et boîtes dans le monde"))
        self.assertEqual("the-hitbox-class", manual.heading_slug("The `Hitbox` [class](x.md)"))
        self.assertEqual([(1, "page"), (2, "same"), (2, "same_1")],
                         manual.page_headings("# Page\n```\n# not a title\n```\n## Same\n## Same\n"))

    def test_the_anchor_of_the_title_at_the_same_place_in_the_translation(self):
        self.source("en", "guides/animations.md", "# Animations\n## Play\n## Points and boxes\n")
        self.source("fr", "guides/animations.md", "# Animations\n## Jouer\n## Points et boîtes\n")
        self.assertEqual("See [boxes](animations.md#points-et-boites) here.",
                         self.anchors("See [boxes](animations.md#points-and-boxes) here."))

    def test_no_anchor_when_the_titles_of_the_translation_differ(self):
        self.source("en", "guides/scripts.md", "# Scripts\n## Bodies\n## Boxes\n")
        self.source("fr", "guides/scripts.md", "# Scripts\n## Corps\n")
        self.assertEqual("[boxes](scripts.md)", self.anchors("[boxes](scripts.md#boxes)"))

    def test_links_left_as_they_are(self):
        self.source("en", "guides/animations.md", "# Animations\n## Play\n")
        self.source("fr", "guides/animations.md", "# Animations\n## Jouer\n")
        self.source("en", "guides/entities.md", "# Entities\n## Tick\n")
        cases = [
            "[a](entities.md#tick)",  # target untranslated: its English anchors are there
            "[a](animations.md#unknown)",  # an anchor the English page lacks: MkDocs reports it
            "[a](#play)",  # an anchor of the page itself
            "```\n[a](animations.md#play)\n```",  # code
        ]
        for text in cases:
            self.assertEqual(text, self.anchors(text), text)
        self.assertEqual("[a](animations.md#play)", self.anchors("[a](animations.md#play)", fallback=False),
                         "a translated page")

    def test_a_target_relative_to_the_page(self):
        self.source("en", "guides/animations.md", "# Animations\n## Play\n")
        self.source("fr", "guides/animations.md", "# Animations\n## Jouer\n")
        self.assertEqual("[a](../guides/animations.md#jouer)",
                         self.anchors("[a](../guides/animations.md#play)", path="concepts/index.md"))


class IncludeExamplesTest(TempDirTest):
    SCENE = ("package demo;\n"
             "\n"
             "// @start region=scene\n"
             "public class Scene {\n"
             "    // @start region=\"launch\"\n"
             "    public void launch() {\n"
             "        // @start region=body\n"
             "        draw();\n"
             "        // @end region=body\n"
             "    }\n"
             "    // @end region=launch\n"
             "}\n"
             "// @end\n")

    def setUp(self):
        super().setUp()
        self.examples = os.path.join(self.tmp, "examples")
        write(os.path.join(self.examples, "main", "java", "demo", "Scene.java"), self.SCENE)

    def example(self, rel, text):
        write(os.path.join(self.examples, *rel.split("/")), text)

    def include(self, text):
        return manual.include_examples((self.examples,), self.tmp)(text, manual.Page("en", "guide.md"))

    def errors(self, text):
        with self.assertRaises(manual.ManualError) as caught:
            self.include(text)
        return caught.exception.messages

    def test_whole_file_without_its_markers(self):
        self.assertEqual("# Page\n```java\npackage demo;\n\npublic class Scene {\n    public void launch() {\n"
                         "        draw();\n    }\n}\n```\nText.",
                         self.include("# Page\n[[example:Scene]]\nText."))

    def test_region_and_the_markers_of_its_nested_regions_removed(self):
        self.assertEqual("```java\npublic class Scene {\n    public void launch() {\n        draw();\n    }\n}\n```",
                         self.include("[[example:Scene#scene]]"))

    def test_quoted_region_dedented(self):
        self.assertEqual("```java\npublic void launch() {\n    draw();\n}\n```", self.include("[[example:Scene#launch]]"))

    def test_end_with_the_name_of_its_region(self):
        self.assertEqual("```java\ndraw();\n```", self.include("[[example:Scene#body]]"))

    def test_end_of_an_outer_region_by_its_name(self):
        self.example("main/Two.java", "// @start region=outer\na();\n// @start region=inner\nb();\n"
                                      "// @end region=outer\nc();\n// @end\n")
        self.assertEqual("```java\na();\nb();\n```", self.include("[[example:Two#outer]]"))
        self.assertEqual("```java\nb();\nc();\n```", self.include("[[example:Two#inner]]"))

    def test_marker_after_code_keeps_the_code(self):
        self.example("main/Inline.java", "before();\nfirst(); // @start region=r\nsecond(); // @end\nafter();\n")
        self.assertEqual("```java\nfirst();\nsecond();\n```", self.include("[[example:Inline#r]]"))

    def test_indentation_of_the_line_kept(self):
        self.assertEqual('!!! example\n    ```java\n    draw();\n    ```',
                         self.include('!!! example\n    [[example:Scene#body]]'))

    def test_other_files_by_their_extension(self):
        self.example("main/resources/config.json", '{"a": 1}\n')
        self.assertEqual('```json\n{"a": 1}\n```', self.include("[[example:config.json]]"))

    def test_file_of_the_test_sources_found(self):
        self.example("test/java/demo/SceneTest.java", "class SceneTest {}\n")
        self.assertEqual("```java\nclass SceneTest {}\n```", self.include("[[example:SceneTest]]"))

    def test_missing_file(self):
        self.assertIn("no file Missing.java", self.errors("[[example:Missing]]")[0])

    def test_ambiguous_file(self):
        self.example("test/java/other/Scene.java", "class Scene {}\n")
        message = self.errors("[[example:Scene]]")[0]
        self.assertIn("several files Scene.java", message)
        self.assertIn("main/java/demo/Scene.java", message)
        self.assertIn("test/java/other/Scene.java", message)

    def test_missing_region(self):
        message = self.errors("[[example:Scene#nothing]]")[0]
        self.assertIn("no region nothing", message)
        self.assertIn("body, launch, scene", message)

    def test_unsupported_tags_of_the_jep_refused(self):
        self.example("main/Tags.java", "a(); // @highlight substring=a\nb(); // @replace regex=b replacement=c\n"
                                       "// @link substring=a target=A\n")
        messages = self.errors("[[example:Tags]]")
        self.assertEqual(3, len(messages))
        for tag, message in zip(("highlight", "replace", "link"), messages):
            self.assertIn("@%s is not supported" % tag, message)

    def test_broken_regions_refused(self):
        self.example("main/Broken.java", "// @end\n// @start\n// @start region=a\n// @start region=a\n"
                                         "// @end region=z\n")
        messages = self.errors("[[example:Broken]]")
        self.assertEqual(5, len(messages), messages)

    def test_lines_in_a_block_of_code_ignored(self):
        text = "```markdown\n[[example:Missing]]\n```\n~~~~\n```\n[[example:Missing]]\n~~~~\nText."
        self.assertEqual(text, self.include(text))

    def test_inclusion_inside_a_line_refused(self):
        self.assertIn("alone on its line", self.errors("See [[example:Scene#body]] here.")[0])

    def test_fence_longer_than_the_code(self):
        self.example("main/Fence.java", "String s = \"```\";\n")
        self.assertEqual('````java\nString s = "```";\n````', self.include("[[example:Fence]]"))

    def test_problems_of_the_pages_gathered(self):
        self.source("en", "a.md", "# A\n[[example:Missing]]\n[[example:Scene#nothing]]\n")
        self.source("en", "b.md", "# B\n[[example:Other]]\n")
        self.source("en", "ok.md", "# Ok\n[[example:Scene#body]]\n")
        with self.assertRaises(manual.BuildError) as caught:
            self.stage("en", [manual.include_examples((self.examples,), self.tmp)])
        messages = caught.exception.messages
        self.assertEqual(3, len(messages), messages)
        self.assertTrue(messages[0].startswith("en/a.md: [[example:Missing]]"), messages[0])
        self.assertTrue(messages[2].startswith("en/b.md: "), messages[2])


class LessonExamplesTest(TempDirTest):
    """Two roots of examples: the sources of the examples and the project of the lesson."""

    def setUp(self):
        super().setUp()
        self.examples = os.path.join(self.tmp, "examples", "src")
        self.lesson = os.path.join(self.tmp, "getting-started")
        write(os.path.join(self.examples, "main", "java", "module-info.java"), "module examples {}\n")
        write(os.path.join(self.examples, "main", "java", "demo", "Hello.java"), "class Hello {}\n")
        write(os.path.join(self.lesson, "pom.xml"), "<project/>\n")
        write(os.path.join(self.lesson, "src", "main", "java", "module-info.java"), "module game {}\n")
        write(os.path.join(self.lesson, "src", "main", "java", "game", "Coins.java"),
              "class Coins {\n    // @start region=move\n    move();\n    // @end\n}\n")
        write(os.path.join(self.lesson, "target", "classes", "game", "Built.java"), "class Built {}\n")
        write(os.path.join(self.lesson, "src", "target", "Deep.java"), "class Deep {}\n")
        write(os.path.join(self.lesson, "data", "saves", "Saved.java"), "class Saved {}\n")
        write(os.path.join(self.lesson, "src", "main", "java", "data", "Kept.java"), "class Kept {}\n")

    def include(self, text):
        return manual.include_examples((self.examples, self.lesson), self.tmp)(text, manual.Page("en", "lesson.md"))

    def errors(self, text):
        with self.assertRaises(manual.ManualError) as caught:
            self.include(text)
        return caught.exception.messages

    def test_files_of_both_roots(self):
        self.assertEqual("```java\nclass Hello {}\n```", self.include("[[example:Hello]]"))
        self.assertEqual("```java\nmove();\n```", self.include("[[example:Coins#move]]"))
        self.assertEqual("```xml\n<project/>\n```", self.include("[[example:pom.xml]]"))

    def test_ambiguous_name_lists_the_paths(self):
        message = self.errors("[[example:module-info.java]]")[0]
        self.assertIn("several files module-info.java", message)
        self.assertIn("examples/src/main/java/module-info.java", message)
        self.assertIn("getting-started/src/main/java/module-info.java", message)

    def test_end_of_a_path_lifts_the_ambiguity(self):
        self.assertEqual("```java\nmodule game {}\n```",
                         self.include("[[example:getting-started/src/main/java/module-info.java]]"))
        self.assertEqual("```java\nmodule examples {}\n```",
                         self.include("[[example:examples/src/main/java/module-info.java]]"))

    def test_end_of_a_path_still_ambiguous(self):
        self.assertIn("several files main/java/module-info.java",
                      self.errors("[[example:main/java/module-info.java]]")[0])

    def test_end_of_a_path_at_a_folder_only(self):
        self.assertIn("no file started/src/main/java/module-info.java",
                      self.errors("[[example:started/src/main/java/module-info.java]]")[0])

    def test_path_without_extension_is_java(self):
        self.assertEqual("```java\nmove();\n```", self.include("[[example:game/Coins#move]]"))

    def test_target_folders_ignored(self):
        self.assertIn("no file Built.java", self.errors("[[example:Built]]")[0])
        self.assertIn("no file Deep.java", self.errors("[[example:Deep]]")[0])

    def test_data_of_the_player_ignored_at_the_root_only(self):
        self.assertIn("no file Saved.java", self.errors("[[example:Saved]]")[0])
        self.assertEqual("```java\nclass Kept {}\n```", self.include("[[example:Kept]]"))


class LessonVersionTest(unittest.TestCase):
    ENGINE = ('<project xmlns="http://maven.apache.org/POM/4.0.0"><parent><artifactId>mightylib-base-parent'
              '</artifactId><version>2.0</version></parent><artifactId>mightylib-parent</artifactId></project>')

    @staticmethod
    def lesson(artifact, version):
        return ('<project xmlns="http://maven.apache.org/POM/4.0.0"><parent><artifactId>%s</artifactId>'
                '<version>%s</version><relativePath/></parent><artifactId>coin-collector</artifactId>'
                '<version>1.0</version></project>' % (artifact, version))

    def test_same_version(self):
        self.assertEqual([], manual.lesson_version_problems(self.lesson("mightylib-game-parent", "2.0"), self.ENGINE))

    def test_other_version(self):
        problems = manual.lesson_version_problems(self.lesson("mightylib-game-parent", "1.9"), self.ENGINE)
        self.assertEqual(1, len(problems))
        self.assertIn("1.9", problems[0])
        self.assertIn("the engine is 2.0", problems[0])

    def test_other_parent(self):
        problems = manual.lesson_version_problems(self.lesson("something-else", "2.0"), self.ENGINE)
        self.assertIn("not mightylib-game-parent", problems[0])

    def test_own_version_of_the_engine_first(self):
        engine = self.ENGINE.replace("<artifactId>mightylib-parent</artifactId>",
                                     "<artifactId>mightylib-parent</artifactId><version>3.0</version>")
        self.assertEqual("3.0", manual.pom_version(engine))

    def test_invalid_pom(self):
        with self.assertRaises(manual.ManualError):
            manual.lesson_version_problems("<project>", self.ENGINE)

    def test_maven_command(self):
        # The engine is installed by tools/install.py (test_install.py), then the game is verified
        self.assertEqual(["mvn", "-B", "-o", "-f", "manual/getting-started/pom.xml", "verify"],
                         manual.lesson_maven_command("mvn", {}, False))
        game = manual.lesson_maven_command("mvn", {"CI": "true"}, True)
        self.assertNotIn("-o", game)
        self.assertEqual("-Dmightylib.test.requireGL=true", game[-1])
        # Its folder, with its own Java, on top of the rest
        self.assertEqual(["mvn", "-B", "-o", "-f", "manual/getting-started/pom.xml", "verify", "-P", "game-folder"],
                         manual.lesson_maven_command("mvn", {}, False, True))


class TransformsTest(unittest.TestCase):
    def test_every_transform_runs_when_one_fails(self):
        def fails(text, page):
            raise manual.ManualError("first", "second")

        def other(text, page):
            raise manual.ManualError("third")

        with self.assertRaises(manual.ManualError) as caught:
            manual.apply_transforms("text", manual.Page("fr", "p.md"), [fails, other])
        self.assertEqual(["fr/p.md: first", "fr/p.md: second", "fr/p.md: third"], caught.exception.messages)


def write_index(folder, name, entries):
    write(os.path.join(folder, "%s-search-index.js" % name),
          "%sSearchIndex = %s;updateSearchResults();" % (name, json.dumps(entries)))


class ApiLinksTest(TempDirTest):
    CAMERA = "io.github.mightycode.mightylib.scenes.camera"

    def setUp(self):
        super().setUp()
        library, kit = os.path.join(self.tmp, "library"), os.path.join(self.tmp, "kit")
        write_index(library, "package", [{"l": "All Packages", "u": "allpackages-index.html"},
                                         {"m": "mightylib", "l": self.CAMERA},
                                         {"m": "mightylib", "l": "io.github.mightycode.mightylib.resources"},
                                         {"m": "mightylib", "l": "io.github.mightycode.mightylib.other"}])
        write_index(library, "type", [{"l": "All Classes and Interfaces", "u": "allclasses-index.html"},
                                      {"p": self.CAMERA, "l": "Camera2D"},
                                      {"p": "io.github.mightycode.mightylib.resources", "l": "Resources"},
                                      {"p": "io.github.mightycode.mightylib.resources",
                                       "l": "Resources.AllResourcesMethod"},
                                      {"p": "io.github.mightycode.mightylib.resources", "l": "Shared"}])
        write_index(library, "member", [
            {"p": self.CAMERA, "c": "Camera2D", "l": "Camera2D(WindowInfo, Vector2f)",
             "u": "%3Cinit%3E(io.github.mightycode.mightylib.main.WindowInfo,org.joml.Vector2f)"},
            {"p": self.CAMERA, "c": "Camera2D", "l": "setZoomLevel(float)"},
            {"p": self.CAMERA, "c": "Camera2D", "l": "setZoomLevel(Vector2f)", "u": "setZoomLevel(org.joml.Vector2f)"},
            {"p": self.CAMERA, "c": "Camera2D", "l": "ZOOM_MAX"},
            {"p": self.CAMERA, "c": "Camera2D", "l": "follow(float[], int...)", "u": "follow(float[],int...)"},
            {"p": "io.github.mightycode.mightylib.resources", "c": "Resources.AllResourcesMethod",
             "l": "AllResourcesMethod()", "u": "%3Cinit%3E()"}])
        write_index(kit, "package", [{"l": "All Packages", "u": "allpackages-index.html"},
                                     {"l": "io.github.mightycode.mightylib.test"}])
        write_index(kit, "type", [{"p": "io.github.mightycode.mightylib.test", "l": "SceneRunner"},
                                  {"p": "io.github.mightycode.mightylib.test", "l": "Shared"}])
        write_index(kit, "member", [{"p": "io.github.mightycode.mightylib.test", "c": "SceneRunner",
                                     "l": "frames(int)"}])
        self.index = manual.load_api_index({"api": library, "test-api": kit})

    def link(self, text, path="index.md"):
        return manual.api_links(self.index)(text, manual.Page("en", path))

    def errors(self, text):
        with self.assertRaises(manual.ManualError) as caught:
            self.link(text)
        return caught.exception.messages

    CAMERA_PAGE = "reference/api/mightylib/io/github/mightycode/mightylib/scenes/camera/Camera2D.html"

    def test_type(self):
        self.assertEqual("See [`Camera2D`](%s)." % self.CAMERA_PAGE, self.link("See [[api:Camera2D]]."))

    def test_member_by_its_name_is_its_first_overload(self):
        self.assertEqual("[`Camera2D.setZoomLevel()`](%s#setZoomLevel%%28float%%29)" % self.CAMERA_PAGE,
                         self.link("[[api:Camera2D#setZoomLevel]]"))

    def test_exact_signature(self):
        self.assertEqual("[`Camera2D.setZoomLevel()`](%s#setZoomLevel%%28org.joml.Vector2f%%29)" % self.CAMERA_PAGE,
                         self.link("[[api:Camera2D#setZoomLevel(Vector2f)]]"))
        self.assertEqual(self.link("[[api:Camera2D#setZoomLevel(Vector2f)]]"),
                         self.link("[[api:Camera2D#setZoomLevel( Vector2f )]]"))

    def test_field_and_constructor(self):
        self.assertEqual("[`Camera2D.ZOOM_MAX`](%s#ZOOM_MAX)" % self.CAMERA_PAGE, self.link("[[api:Camera2D#ZOOM_MAX]]"))
        self.assertIn("[`Camera2D()`](%s#%%3Cinit%%3E%%28io.github" % self.CAMERA_PAGE,
                      self.link("[[api:Camera2D#Camera2D]]"))

    def test_missing_overload_lists_the_others(self):
        message = self.errors("[[api:Camera2D#setZoomLevel(int)]]")[0]
        self.assertIn("no member setZoomLevel(int)", message)
        self.assertIn("setZoomLevel(float), setZoomLevel(Vector2f)", message)

    def test_missing_type_and_member(self):
        self.assertIn("no type Camera3D", self.errors("[[api:Camera3D]]")[0])
        self.assertIn("no member zoom in", self.errors("[[api:Camera2D#zoom]]")[0])

    def test_qualified_name(self):
        self.assertEqual("[`Camera2D`](%s)" % self.CAMERA_PAGE,
                         self.link("[[api:io.github.mightycode.mightylib.scenes.camera.Camera2D]]"))

    def test_simple_name_in_the_library_and_the_kit_is_ambiguous(self):
        message = self.errors("[[api:Shared]]")[0]
        self.assertIn("io.github.mightycode.mightylib.resources.Shared", message)
        self.assertIn("io.github.mightycode.mightylib.test.Shared", message)
        self.assertIn("reference/test-api/io/github/mightycode/mightylib/test/Shared.html",
                      self.link("[[api:io.github.mightycode.mightylib.test.Shared]]"))

    def test_type_of_the_kit_without_module(self):
        self.assertEqual("[`SceneRunner.frames()`](reference/test-api/io/github/mightycode/mightylib/test/"
                         "SceneRunner.html#frames%28int%29)", self.link("[[api:SceneRunner#frames]]"))

    def test_nested_type(self):
        self.assertEqual("[`Resources.AllResourcesMethod`](reference/api/mightylib/io/github/mightycode/mightylib/"
                         "resources/Resources.AllResourcesMethod.html)", self.link("[[api:Resources.AllResourcesMethod]]"))

    def test_text_of_the_link(self):
        self.assertEqual("[the zoom](%s#setZoomLevel%%28float%%29)" % self.CAMERA_PAGE,
                         self.link("[[api:Camera2D#setZoomLevel|the zoom]]"))

    def test_relative_from_a_deep_page(self):
        self.assertEqual("[`Camera2D`](../../%s)" % self.CAMERA_PAGE, self.link("[[api:Camera2D]]", "guides/a/b.md"))

    def test_code_ignored(self):
        text = "```\n[[api:Missing]]\n```\nThe syntax `[[api:Missing]]` and [[api:Camera2D]]."
        self.assertEqual("```\n[[api:Missing]]\n```\nThe syntax `[[api:Missing]]` and [`Camera2D`](%s)."
                         % self.CAMERA_PAGE, self.link(text))

    def test_signature_with_an_array(self):
        self.assertEqual("[`Camera2D.follow()`](%s#follow%%28float%%5B%%5D,int...%%29)" % self.CAMERA_PAGE,
                         self.link("[[api:Camera2D#follow(float[], int...)]]"))
        self.assertEqual("[the path](%s#follow%%28float%%5B%%5D,int...%%29)" % self.CAMERA_PAGE,
                         self.link("[[api:Camera2D#follow(float[],int...)|the path]]"))

    def test_link_not_well_formed_is_a_problem(self):
        self.assertIn("not well formed", self.errors("See [[api:Camera2D#follow(float[)]] here.")[0])
        self.assertIn("not well formed", self.errors("See [[api:Camera2D and more")[0])
        # Shown as syntax in inline code: not a problem
        self.assertEqual("The syntax `[[api:Camera2D`.", self.link("The syntax `[[api:Camera2D`."))

    def test_every_broken_link_of_a_page_listed(self):
        self.assertEqual(2, len(self.errors("[[api:A]] and [[api:B]]\n[[api:Camera2D]]")))

    def test_no_api_shows_the_text_without_link_and_counts(self):
        links = manual.api_links(None)
        page = manual.Page("en", "index.md")
        self.assertEqual("`Camera2D` `Camera2D.setZoomLevel()` zoom `Camera2D.ZOOM_MAX`",
                         links("[[api:Camera2D]] [[api:Camera2D#setZoomLevel(float)]] [[api:Camera2D#x|zoom]] "
                               "[[api:io.github.Camera2D#ZOOM_MAX]]", page))
        self.assertEqual(4, links.unchecked)
        links("[[api:Missing]]", page)
        self.assertEqual(5, links.unchecked)

    def test_no_api_text_of_a_constructor_is_the_checked_one(self):
        page = manual.Page("en", "index.md")
        for target in ("Camera2D#Camera2D", "Resources.AllResourcesMethod#AllResourcesMethod()"):
            checked = self.link("[[api:%s]]" % target)
            self.assertEqual(checked[1:checked.index("]")], manual.api_links(None)("[[api:%s]]" % target, page))

    def test_unreadable_index(self):
        with self.assertRaises(manual.ManualError):
            manual.load_api_index({"api": os.path.join(self.tmp, "nothing")})


class CommandsPageTest(unittest.TestCase):
    DATA = {"commands": [
        {"id": "mightylib:zoom", "level": "user", "description": "Zoom of the camera",
         "branches": [{"usage": "zoom <level>", "description": "Sets the zoom",
                       "arguments": [{"name": "level", "type": "decimal 0.25..4", "optional": False,
                                      "variadic": False, "description": "Zoom level"}],
                       "options": [{"name": "camera", "values": [{"name": "name", "type": "word"}],
                                    "repeatable": True, "description": "A camera | its name"}]},
                      {"usage": "zoom", "arguments": [], "options": []}]},
        {"id": "mightylib:as", "level": "dev",
         "branches": [{"usage": "as <user|cheat|dev> <line...>",
                       "arguments": [{"name": "level", "type": "choice", "values": ["user", "cheat", "dev"],
                                      "optional": False, "variadic": False},
                                     {"name": "line", "type": "command line", "optional": True, "variadic": True}],
                       "options": [{"name": "timeout", "values": [{"name": "seconds", "type": "integer >= 1"}],
                                    "repeatable": False, "default": 300, "description": "Seconds <max>"}]}]}]}

    def page(self):
        return manual.render_commands(self.DATA)

    def test_sorted_by_identifier_with_their_level(self):
        page = self.page()
        self.assertLess(page.index("## mightylib:as"), page.index("## mightylib:zoom"))
        self.assertIn("Level: `user`. Zoom of the camera", page)
        self.assertIn("Level: `dev`.\n", page)

    def test_usages(self):
        page = self.page()
        self.assertIn("| `zoom <level>` | Sets the zoom |", page)
        self.assertIn("| `zoom` |  |", page)
        self.assertIn("| `as <user|cheat|dev> <line...>` |  |", page)

    def test_arguments_with_their_values_and_notes(self):
        page = self.page()
        self.assertIn("| `level` | choice: `user`, `cheat`, `dev` |  |", page)
        self.assertIn("| `line` | command line | (optional, repeated) |", page)
        self.assertIn("| `level` | decimal 0.25..4 | Zoom level |", page)

    def test_options_repeatable_with_default(self):
        page = self.page()
        self.assertIn("| `--camera <name>` | `name` word | A camera \\| its name (repeatable) |", page)
        self.assertIn("| `--timeout <seconds>` | `seconds` integer &gt;= 1 | Seconds &lt;max&gt; (default `300`) |", page)

    def test_markdown_escaped(self):
        self.assertEqual("a \\| b \\*c\\* &lt;d&gt; \\_e\\_", manual.markdown_text("a | b *c* <d> _e_"))
        self.assertEqual("``a`b``", manual.markdown_code("a`b"))
        self.assertEqual("`` `a ``", manual.markdown_code("`a"))

    def test_generated_pages_or_waiting_pages(self):
        tmp = tempfile.mkdtemp(prefix="manual-test-")
        try:
            write(os.path.join(tmp, "commands.json"), json.dumps(self.DATA))
            write(os.path.join(tmp, "demo-scenes.json"), json.dumps(DemoScenesPageTest.DATA))
            write(os.path.join(tmp, "lua-api.json"), json.dumps(LuaApiPageTest.DATA))
            pages = manual.render_generated(tmp)
            self.assertEqual(self.page(), pages["reference/commands.md"])
            self.assertEqual(manual.render_demo_scenes(DemoScenesPageTest.DATA), pages["reference/demo-scenes.md"])
            os.remove(os.path.join(tmp, "commands.json"))
            with self.assertRaises(manual.ManualError):
                manual.render_generated(tmp)
        finally:
            shutil.rmtree(tmp)
        waiting = manual.render_generated(None)
        self.assertEqual(set(manual.GENERATED_PAGES), set(waiting))
        self.assertIn("--no-api", waiting["reference/commands.md"])
        self.assertTrue(waiting["reference/commands.md"].startswith("# Commands\n"))

    def test_generated_pages_in_the_navigation(self):
        reference = [entry for entry in manual.NAV
                     if isinstance(entry, manual.Section) and entry.page == "reference/index.md"][0]
        self.assertEqual(set(manual.GENERATED_PAGES), set(reference.pages))


class DemoScenesPageTest(unittest.TestCase):
    DATA = {"groups": ["Games", "2D rendering", "Empty <group>"], "scenes": [
        {"id": "demo:sprites2d", "source": "demo/src/main/java/demo/Sprites2D.java", "group": "2D rendering",
         "kind": "Testbed", "description": "Tiles | texts", "zones": []},
        {"id": "demo:materials2d", "source": "demo/src/main/java/demo/Materials2D.java", "group": "2D rendering",
         "kind": "Testbed", "description": "Materials", "zones": [
             {"name": "grid", "line": "Sprites on one material"},
             {"name": "blend", "line": "Blend modes: the five <modes>"}]},
        {"id": "demo:arcade2d", "source": "demo/src/main/java/demo/Arcade2D.java", "group": "Games",
         "kind": "Sample game", "description": "Physics <arcade>", "zones": []}]}

    def test_one_line_per_scene_sorted_with_its_source_on_github(self):
        page = manual.render_demo_scenes(self.DATA)
        self.assertTrue(page.startswith("# Demo scenes\n"))
        self.assertIn("These scenes belong to the demo of the repository, not to the engine.", page)
        self.assertLess(page.index("demo:materials2d"), page.index("demo:sprites2d"))
        self.assertIn("| `demo:sprites2d` | Testbed | Tiles \\| texts | [Sprites2D.java](https://github.com/MightyCode/"
                      "Java-MightyLibrary/blob/dev/demo/src/main/java/demo/Sprites2D.java) |", page)
        self.assertIn("| `demo:arcade2d` | Sample game | Physics &lt;arcade&gt; |", page)

    def test_one_section_per_group_in_the_order_of_the_groups(self):
        page = manual.render_demo_scenes(self.DATA)
        self.assertLess(page.index("## Games\n"), page.index("## 2D rendering\n"))
        self.assertLess(page.index("## Games\n"), page.index("demo:arcade2d"))
        self.assertLess(page.index("demo:arcade2d"), page.index("## 2D rendering\n"))
        # A group without scene has no section
        self.assertNotIn("Empty", page)

    def test_zones_listed_under_the_description(self):
        page = manual.render_demo_scenes(self.DATA)
        self.assertIn("| Materials<br>`grid`: Sprites on one material<br>`blend`: Blend modes: the five "
                      "&lt;modes&gt; |", page)

    def test_scene_of_an_unknown_group_refused(self):
        data = {"groups": ["Games"], "scenes": [dict(self.DATA["scenes"][0])]}
        with self.assertRaises(manual.ManualError) as error:
            manual.render_demo_scenes(data)
        self.assertIn("2D rendering", str(error.exception))


class LuaApiPageTest(unittest.TestCase):
    DATA = {
        "modules": [{"name": "log", "plugin": "mightylib", "functions": [
            {"name": "info", "plugin": "mightylib", "description": "A line | of the log",
             "signature": "(message: string)", "arguments": [], "results": []}]}],
        "methods": [
            {"name": "x", "kind": "method", "class": "Entity", "plugin": "mightylib", "glue": False,
             "description": "The left side", "signature": "() -> x: number", "arguments": [], "results": []},
            {"name": "props", "kind": "field", "class": "Entity", "plugin": "mightylib", "glue": True,
             "description": "The properties", "signature": "()", "arguments": [], "results": []}],
        "components": [{"name": "sprite", "class": "io.github.mightycode.mightylib.entities.SpriteComponent",
                        "plugin": "mightylib", "functions": [
                            {"name": "setVisible", "plugin": "mightylib", "description": "Draws it or not",
                             "signature": "(visible: boolean)", "arguments": [], "results": []}]}],
        "callbacks": [{"name": "update", "plugin": "mightylib", "description": "At each tick",
                       "signature": "(dt: number)", "arguments": [], "results": []}]}

    def test_modules_methods_fields_components_callbacks(self):
        page = manual.render_lua_api(self.DATA)
        self.assertTrue(page.startswith("# Lua API\n"))
        self.assertIn("| `log.info(message: string)` | A line \\| of the log | `mightylib` |", page)
        self.assertIn("| `self:x() -> x: number` | The left side | `Entity` | `mightylib` |", page)
        self.assertIn("| `self.props` | The properties | `mightylib` |", page)
        self.assertIn("### sprite\n\nThe component `SpriteComponent`.", page)
        self.assertIn("| `self.sprite:setVisible(visible: boolean)` | Draws it or not | `mightylib` |", page)
        self.assertIn("| `update(dt: number)` | At each tick | `mightylib` |", page)
        self.assertLess(page.index("## Modules"), page.index("## Callbacks"))


class TranslationTest(TempDirTest):
    ENGLISH = "---\ntitle: Scenes\n---\n\n# Scenes\n\nA scene.\n"

    def setUp(self):
        super().setUp()
        self.source("en", "concepts/scenes.md", self.ENGLISH)
        self.fingerprint = manual.translation_hash(self.ENGLISH)

    def french(self, text):
        self.source("fr", "concepts/scenes.md", text)
        return os.path.join(self.manual_dir, "fr", "concepts", "scenes.md")

    def check(self, text):
        transform = manual.translation_notices(self.manual_dir)
        return transform(text, manual.Page("fr", "concepts/scenes.md"))

    def test_fingerprint_of_the_text_only(self):
        self.assertEqual(12, len(self.fingerprint))
        self.assertEqual(self.fingerprint, manual.translation_hash("# Scenes\r\n\r\nA scene.   \r\n\r\n"))
        self.assertEqual(self.fingerprint, manual.translation_hash("---\ntitle: Other\n---\n# Scenes\n\nA scene."))
        self.assertNotEqual(self.fingerprint, manual.translation_hash("# Scenes\n\nA scene!\n"))

    def test_current_translation_untouched(self):
        text = "---\ntranslation_of: %s\n---\n\n# Scènes\n\nUne scène.\n" % self.fingerprint
        self.assertEqual(text, self.check(text))

    def test_stale_translation_kept_with_a_notice_and_a_link_to_the_english_page(self):
        text = "---\ntranslation_of: 000000000000\n---\n\n# Scènes\n\nUne scène.\n"
        notice = manual.STALE_NOTICES["fr"].format(href="../../../en/concepts/scenes/")
        self.assertEqual("---\ntranslation_of: 000000000000\n---\n\n# Scènes\n\n!!! warning \"\"\n    %s\n\n"
                         "Une scène.\n" % notice, self.check(text))

    def test_link_to_the_english_home_page(self):
        self.source("en", "index.md", "# Home\n")
        transform = manual.translation_notices(self.manual_dir)
        text = transform("---\ntranslation_of: x\n---\n# Accueil\n", manual.Page("fr", "index.md"))
        self.assertIn('href="../en/"', text)
        self.source("en", "guides/index.md", "# Guides\n")
        text = transform("---\ntranslation_of: x\n---\n# Guides\n", manual.Page("fr", "guides/index.md"))
        self.assertIn('href="../../en/guides/"', text)

    def test_translation_without_fingerprint_refused(self):
        with self.assertRaises(manual.ManualError) as caught:
            self.check("# Scènes\n")
        self.assertIn("stamp manual/fr/concepts/scenes.md", caught.exception.messages[0])

    def test_key_in_the_text_without_front_matter_is_not_a_fingerprint(self):
        text = "# Scènes\n\n%s: %s\n\nFin.\n" % (manual.TRANSLATION_KEY, self.fingerprint)
        self.assertIsNone(manual.front_matter_value(text, manual.TRANSLATION_KEY))
        with self.assertRaises(manual.ManualError):
            self.check(text)

    def test_reference_language_and_fallback_pages_not_checked(self):
        transform = manual.translation_notices(self.manual_dir)
        self.assertEqual("# Scenes\n", transform("# Scenes\n", manual.Page("en", "concepts/scenes.md")))
        self.assertEqual("# Scenes\n", transform("# Scenes\n", manual.Page("fr", "concepts/scenes.md", True)))

    def test_stamp_only_changes_the_front_matter(self):
        path = self.french("---\ntitle: Scènes\ntranslation_of: 000000000000\n---\n\n# Scènes\n\nUne scène.  \n")
        self.assertEqual(self.fingerprint, manual.stamp(path, self.manual_dir))
        self.assertEqual("---\ntitle: Scènes\ntranslation_of: %s\n---\n\n# Scènes\n\nUne scène.  \n"
                         % self.fingerprint, read(path))
        self.assertEqual("current", manual.translation_state(read(path), self.ENGLISH))

    def test_stamp_adds_the_key_or_the_front_matter(self):
        path = self.french("---\ntitle: Scènes\n---\n# Scènes\n")
        manual.stamp(path, self.manual_dir)
        self.assertEqual("---\ntitle: Scènes\ntranslation_of: %s\n---\n# Scènes\n" % self.fingerprint, read(path))
        path = self.french("# Scènes\n")
        manual.stamp(path, self.manual_dir)
        self.assertEqual("---\ntranslation_of: %s\n---\n\n# Scènes\n" % self.fingerprint, read(path))

    def test_stamp_keeps_windows_line_ends(self):
        path = os.path.join(self.manual_dir, "fr", "concepts", "scenes.md")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(b"# Sc\r\n\r\nText.\r\n")
        manual.stamp(path, self.manual_dir)
        with open(path, "rb") as f:
            self.assertEqual(("---\r\ntranslation_of: %s\r\n---\r\n\r\n# Sc\r\n\r\nText.\r\n"
                              % self.fingerprint).encode(), f.read())

    def test_stamp_refuses_other_pages(self):
        self.french("# Scènes\n")
        for path in (os.path.join(self.manual_dir, "en", "concepts", "scenes.md"),
                     os.path.join(self.manual_dir, "fr", "missing.md"),
                     os.path.join(self.tmp, "elsewhere.md")):
            with self.assertRaises(manual.ManualError):
                manual.stamp(path, self.manual_dir)

    def test_report_of_each_translation(self):
        self.source("en", "a.md", "# A\n")
        self.source("en", "b.md", "# B\n")
        self.source("en", "c.md", "# C\n")
        self.source("fr", "a.md", "---\ntranslation_of: %s\n---\n# A\n" % manual.translation_hash("# A\n"))
        self.source("fr", "b.md", "---\ntranslation_of: 000000000000\n---\n# B\n")
        self.french("# Scènes\n")
        report = manual.translations_report(self.manual_dir)
        self.assertEqual({"fr": {"missing": ["c.md"], "unstamped": ["concepts/scenes.md"], "stale": ["b.md"],
                                 "current": ["a.md"]}}, report)


class AffectedTest(unittest.TestCase):
    CAMERA = "mightylib/src/main/java/io/github/mightycode/mightylib/scenes/camera/Camera2D.java"
    RESOURCES = "mightylib/src/main/java/io/github/mightycode/mightylib/resources/Resources.java"
    SOURCES = {
        CAMERA: "package x;\npublic class Camera2D {\n    public void setZoomLevel(float z) {}\n}\n",
        RESOURCES: "package x;\npublic final class Resources {\n    public static final class AllResourcesMethod {}\n"
                   "    private static class Hidden {}\n    public interface ILoader {}\n}\n",
    }

    def affected(self, changed, pages):
        return dict(manual.affected_pages(changed, self.SOURCES.get, pages))

    def test_link_to_the_type_or_one_of_its_members(self):
        pages = {"a.md": "See [[api:Camera2D]].", "b.md": "Zoom: [[api:Camera2D#setZoomLevel(float)|zoom]].",
                 "c.md": "[[api:io.github.mightycode.mightylib.scenes.camera.Camera2D]]", "d.md": "[[api:Scene]]"}
        self.assertEqual(["a.md", "b.md", "c.md"], sorted(self.affected([self.CAMERA], pages)))
        self.assertIn("links to Camera2D", self.affected([self.CAMERA], pages)["b.md"][0])

    def test_link_to_a_signature_with_an_array(self):
        pages = {"a.md": "Follow: [[api:Camera2D#follow(float[])]]."}
        self.assertEqual(["a.md"], sorted(self.affected([self.CAMERA], pages)))

    def test_included_example_that_changed(self):
        pages = {"a.md": "[[example:HelloScene2D#scene]]", "b.md": "[[example:config.json]]", "c.md": "[[example:X]]"}
        changed = ["manual/examples/src/main/java/m/HelloScene2D.java", "manual/examples/src/main/resources/config.json"]
        result = self.affected(changed, pages)
        self.assertEqual(["a.md", "b.md"], sorted(result))
        self.assertEqual(["includes HelloScene2D.java, changed"], result["a.md"])

    def test_included_file_of_the_lesson_that_changed(self):
        pages = {"a.md": "[[example:CoinScene#keyboard]]", "b.md": "[[example:pom.xml]]",
                 "c.md": "[[example:getting-started/src/main/java/module-info.java]]",
                 "d.md": "[[example:examples/src/main/java/module-info.java]]"}
        changed = ["manual/getting-started/src/main/java/com/example/coins/CoinScene.java",
                   "manual/getting-started/pom.xml", "manual/getting-started/src/main/java/module-info.java"]
        self.assertEqual(["a.md", "b.md", "c.md"], sorted(self.affected(changed, pages)))

    def test_target_and_data_of_the_lesson_ignored(self):
        changed = ["manual/getting-started/target/classes/CoinScene.java", "manual/examples/pom.xml",
                   "manual/getting-started/data/CoinScene.java"]
        self.assertEqual({}, self.affected(changed, {"a.md": "[[example:CoinScene]]\n[[example:pom.xml]]"}))
        changed = ["manual/getting-started/src/main/java/data/CoinScene.java"]
        self.assertEqual(["a.md"], list(self.affected(changed, {"a.md": "[[example:CoinScene]]"})))

    def test_type_named_in_code_without_link(self):
        pages = {"a.md": "Call `camera.Camera2D.setZoomLevel()`.", "b.md": "```java\nCamera2D c = scene.camera2D();\n```",
                 "c.md": "Camera2D in plain text is not code."}
        self.assertEqual(["a.md", "b.md"], sorted(self.affected([self.CAMERA], pages)))
        self.assertEqual(["names Camera2D in code"], self.affected([self.CAMERA], pages)["a.md"])

    def test_part_of_a_word_ignored(self):
        pages = {"a.md": "`Camera2DTest`, `MyCamera2D`, [[api:Camera2DTest]]"}
        self.assertEqual({}, self.affected([self.CAMERA], pages))

    def test_public_nested_types(self):
        pages = {"a.md": "[[api:Resources.AllResourcesMethod]]", "b.md": "`ILoader`", "c.md": "`Hidden`"}
        self.assertEqual(["a.md", "b.md"], sorted(self.affected([self.RESOURCES], pages)))

    def test_deleted_file_by_its_name(self):
        changed = ["mightylib-test/src/main/java/io/github/mightycode/mightylib/test/Gone.java"]
        self.assertEqual(["a.md"], list(self.affected(changed, {"a.md": "`Gone`"})))

    def test_files_outside_the_main_sources_ignored(self):
        changed = ["mightylib/src/test/java/x/Camera2D.java", "demo/src/main/java/x/Camera2D.java",
                   "docs/Camera2D.java", "manual/en/a.md"]
        self.assertEqual({}, self.affected(changed, {"a.md": "[[api:Camera2D]] `Camera2D`"}))

    def test_public_types_of_a_source(self):
        self.assertEqual({"Resources", "AllResourcesMethod", "ILoader"},
                         manual.changed_types(self.RESOURCES, self.SOURCES[self.RESOURCES]))
        self.assertEqual({"Camera2D"}, manual.changed_types(self.CAMERA, None))


class ConfigTest(TempDirTest):
    def config(self, lang):
        lang_dir = os.path.join(self.build_dir, lang)
        path = manual.write_config(lang, self.manual_dir, lang_dir, self.site_dir, nav=("index.md",))
        with open(path, encoding="utf-8") as f:
            self.assertTrue(f.readline().startswith("#"))
            return json.loads(f.read())

    def test_config_of_each_language(self):
        for lang in manual.LANGUAGES:
            config = self.config(lang)
            self.assertEqual("https://mightycode.github.io/Java-MightyLibrary/dev/%s/" % lang, config["site_url"])
            self.assertEqual(lang, config["theme"]["language"])
            self.assertEqual([{"search": {"lang": [lang]}}], config["plugins"])
            self.assertEqual("docs", config["docs_dir"])
            self.assertEqual("../../site/dev/" + lang, config["site_dir"])
            self.assertEqual("../../manual/mkdocs.yml", config["INHERIT"])
            self.assertEqual("../../manual/overrides", config["theme"]["custom_dir"])
            self.assertEqual(["index.md"], config["nav"])

    def test_alternate_lists_every_language(self):
        alternate = self.config("fr")["extra"]["alternate"]
        self.assertEqual(list(manual.LANGUAGES), [entry["lang"] for entry in alternate])
        self.assertEqual("/Java-MightyLibrary/dev/en/", alternate[0]["link"])
        self.assertEqual("Français", alternate[1]["name"])

    def test_root_redirects_to_the_reference_language(self):
        manual.write_root_redirect(self.site_dir)
        page = read(os.path.join(self.site_dir, "index.html"))
        self.assertIn('<meta http-equiv="refresh" content="0; url=dev/en/">', page)
        self.assertIn('<a href="dev/en/">', page)

    def test_root_404_is_the_one_of_the_reference_language(self):
        write(os.path.join(self.site_dir, "dev", "en", "404.html"), "en 404")
        write(os.path.join(self.site_dir, "dev", "fr", "404.html"), "fr 404")
        manual.write_root_404(self.site_dir)
        self.assertEqual("en 404", read(os.path.join(self.site_dir, "404.html")))

    def test_no_root_404_without_the_reference_language(self):
        write(os.path.join(self.site_dir, "dev", "fr", "404.html"), "fr 404")
        manual.write_root_404(self.site_dir)
        self.assertFalse(os.path.exists(os.path.join(self.site_dir, "404.html")))


class NavTest(TempDirTest):
    NAV = ("index.md", manual.Section("reference/index.md", (("API", "reference/api/index.html"),)))

    def setUp(self):
        super().setUp()
        self.source("en", "index.md", "# Home\n")
        self.source("en", "reference/index.md", "# Reference\n\nText.\n")

    def nav(self, lang):
        return manual.language_nav(self.stage(lang), self.NAV)

    def test_section_named_by_its_page_then_its_links(self):
        self.assertEqual(["index.md", {"Reference": ["reference/index.md", {"API": "reference/api/index.html"}]}],
                         self.nav("en"))

    def test_section_title_translated_with_its_page(self):
        self.source("fr", "index.md", "# Accueil\n")
        self.source("fr", "reference/index.md", "# Référence\n")
        self.assertEqual(["Référence"], list(self.nav("fr")[1]))

    def test_section_of_an_untranslated_page_keeps_its_title(self):
        self.source("fr", "index.md", "# Accueil\n")
        self.assertEqual(["Reference"], list(self.nav("fr")[1]))

    def test_title_of_the_front_matter_first(self):
        self.source("en", "reference/index.md", "---\ntitle: \"Look up\"\n---\n\n# Reference\n")
        self.assertEqual(["Look up"], list(self.nav("en")[1]))

    def test_key_title_in_the_text_without_front_matter_is_not_the_title(self):
        self.source("en", "reference/index.md", "# Reference\n\ntitle: not a key\n\nEnd.\n")
        self.assertEqual(["Reference"], list(self.nav("en")[1]))

    def test_page_without_title_refused(self):
        self.source("en", "reference/index.md", "Text only.\n")
        with self.assertRaises(manual.ManualError):
            self.nav("en")


class ApiTest(TempDirTest):
    def setUp(self):
        super().setUp()
        self.api_docs = {"api": os.path.join(self.tmp, "apidocs"), "test-api": os.path.join(self.tmp, "kit")}
        write(os.path.join(self.api_docs["api"], "index.html"), "library")
        write(os.path.join(self.api_docs["api"], "pkg", "Type.html"), "type")
        write(os.path.join(self.api_docs["api"], "legal", "jquery.md"), "notice")
        write(os.path.join(self.api_docs["test-api"], "index.html"), "kit")
        self.source("en", "index.md", "# Home\n")
        self.source("fr", "index.md", "# Accueil\n")

    def stage_api(self, lang, placeholder=False):
        docs = self.stage(lang)
        manual.stage_api(docs, placeholder, self.api_docs)
        return docs

    def test_copied_into_every_language(self):
        for lang in manual.LANGUAGES:
            docs = self.stage_api(lang)
            self.assertEqual("library", read(os.path.join(docs, "reference", "api", "index.html")), lang)
            self.assertEqual("type", read(os.path.join(docs, "reference", "api", "pkg", "Type.html")), lang)
            self.assertEqual("kit", read(os.path.join(docs, "reference", "test-api", "index.html")), lang)

    def test_markdown_files_of_the_javadoc_are_not_pages(self):
        legal = os.path.join(self.stage_api("en"), "reference", "api", "legal")
        self.assertEqual(["jquery.md.txt"], os.listdir(legal))

    def test_waiting_page_with_no_api(self):
        docs = self.stage_api("fr", placeholder=True)
        for name in self.api_docs:
            self.assertEqual(["index.html"], os.listdir(os.path.join(docs, "reference", name)))
            self.assertIn("--no-api", read(os.path.join(docs, "reference", name, "index.html")))

    def test_missing_javadoc_refused(self):
        shutil.rmtree(self.api_docs["test-api"])
        with self.assertRaises(manual.ManualError):
            self.stage_api("en")

    def test_maven_offline_unless_in_the_ci(self):
        local = manual.maven_api_command("mvn", {}, "/data dir")
        self.assertEqual(["mvn", "-B", "-q", "-o", "-pl", "mightylib,mightylib-test,manual/examples,demo", "-am",
                          "test", "javadoc:javadoc", "-Dtest=ManualCommandsTest,ManualDemoScenesTest,ManualLuaApiTest",
                          "-Dsurefire.failIfNoSpecifiedTests=false", "-Dmightylib.manual.out=/data dir"], local)
        self.assertEqual([part for part in local if part != "-o"],
                         manual.maven_api_command("mvn", {"CI": "true"}, "/data dir"))

    def test_failed_javadoc_is_a_failed_build(self):
        # Exit code 1 (build failed), not 2 (error); nothing built after it
        def fail():
            return False

        def never(*args, **kwargs):
            raise AssertionError("built after a failed Javadoc")

        generate, stage = manual.generate_api, manual.stage_language
        manual.generate_api, manual.stage_language = fail, never
        try:
            self.assertFalse(manual.build(["en"], sys.executable, "generate"))
        finally:
            manual.generate_api, manual.stage_language = generate, stage

    def test_old_javadoc_is_cleared_and_a_missing_one_found(self):
        # Maven succeeded once without writing the Javadoc again: the old one was read as new
        api_docs = {"api": os.path.join(self.tmp, "api"), "test-api": os.path.join(self.tmp, "test-api")}
        write(os.path.join(api_docs["api"], "index.html"), "old")
        write(os.path.join(api_docs["test-api"], "index.html"), "old")
        self.assertEqual([], manual.missing_api_docs(api_docs))

        manual.clear_api_docs(api_docs)
        self.assertFalse(os.path.exists(api_docs["api"]))
        self.assertEqual(["api", "test-api"], manual.missing_api_docs(api_docs))

        write(os.path.join(api_docs["test-api"], "index.html"), "new")
        self.assertEqual(["api"], manual.missing_api_docs(api_docs))
        manual.clear_api_docs(api_docs)

    def test_folders_of_maven(self):
        self.assertEqual(os.path.join(manual.ROOT, "mightylib", "target", "reports", "apidocs"),
                         manual.API_DOCS["api"])
        self.assertEqual(os.path.join(manual.ROOT, "mightylib-test", "target", "reports", "apidocs"),
                         manual.API_DOCS["test-api"])


class RealManualTest(unittest.TestCase):
    """The sources of the repository: every language has its pages, the shared configuration exists."""

    def test_sources_exist(self):
        self.assertTrue(os.path.isfile(os.path.join(manual.MANUAL_DIR, "mkdocs.yml")))
        self.assertTrue(os.path.isfile(os.path.join(manual.MANUAL_DIR, "overrides", "partials", "alternate.html")))
        for lang in manual.LANGUAGES:
            self.assertTrue(os.path.isfile(os.path.join(manual.MANUAL_DIR, lang, "index.md")), lang)

    def test_every_page_of_the_navigation_exists_in_the_reference_language(self):
        reference = os.path.join(manual.MANUAL_DIR, manual.REFERENCE_LANGUAGE)
        for entry in manual.NAV:
            pages = [entry.page] + list(entry.pages) if isinstance(entry, manual.Section) else [entry]
            for page in pages:
                if page not in manual.GENERATED_PAGES:
                    self.assertTrue(os.path.isfile(os.path.join(reference, *page.split("/"))), page)

    def test_parent_of_the_lesson_at_the_version_of_the_engine(self):
        self.assertEqual([], manual.check_lesson_version())

    def test_every_translated_page_has_its_fingerprint(self):
        for lang, states in manual.translations_report().items():
            self.assertEqual([], states["unstamped"], lang)

    def test_no_source_page_where_a_page_is_generated(self):
        for lang in manual.LANGUAGES:
            for page in manual.GENERATED_PAGES:
                self.assertFalse(os.path.exists(os.path.join(manual.MANUAL_DIR, lang, *page.split("/"))), page)

    def test_every_translated_page_exists_in_the_reference_language(self):
        reference = set(manual._files(os.path.join(manual.MANUAL_DIR, manual.REFERENCE_LANGUAGE)))
        for lang in manual.LANGUAGES:
            extra = set(manual._files(os.path.join(manual.MANUAL_DIR, lang))) - reference
            self.assertEqual(set(), extra, lang)


if __name__ == "__main__":
    unittest.main()
