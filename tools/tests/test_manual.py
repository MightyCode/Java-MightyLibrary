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
        local = manual.maven_api_command("mvn", {})
        self.assertEqual(["mvn", "-B", "-q", "-o", "-pl", "mightylib,mightylib-test", "-am", "compile",
                          "javadoc:javadoc"], local)
        self.assertEqual([part for part in local if part != "-o"], manual.maven_api_command("mvn", {"CI": "true"}))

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
            page = entry.page if isinstance(entry, manual.Section) else entry
            self.assertTrue(os.path.isfile(os.path.join(reference, *page.split("/"))), page)

    def test_every_translated_page_exists_in_the_reference_language(self):
        reference = set(manual._files(os.path.join(manual.MANUAL_DIR, manual.REFERENCE_LANGUAGE)))
        for lang in manual.LANGUAGES:
            extra = set(manual._files(os.path.join(manual.MANUAL_DIR, lang))) - reference
            self.assertEqual(set(), extra, lang)


if __name__ == "__main__":
    unittest.main()
