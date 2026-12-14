#!/usr/bin/env python3
"""Runs pull-play-translations.py in a throwaway repository, with a stand-in
for aapt2 that prints a dump written here.

    python3 tools/i18n/test_pull.py
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

TOOL = Path(__file__).with_name("pull-play-translations.py")
RES = "app/src/main/res"


def xml(**strings):
    rows = "".join(f'    <string name="{k}">{v}</string>\n' for k, v in strings.items())
    return f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{rows}</resources>\n'


def dumped(**strings):
    """name=(English, German) as `aapt2 dump resources` prints it."""
    out = ["Binary APK", "Package name=x id=7f", "  type string id=03 entryCount=9"]
    for key, (english, german) in strings.items():
        out.append(f"    resource 0x7f030000 string/{key}")
        out.append(f'      () "{english}"')
        if german is not None:
            out.append(f'      (de) "{german}"')
    return "\n".join(out) + "\n"


class PullTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        (self.root / "tools/i18n").mkdir(parents=True)
        shutil.copy(TOOL, self.root / "tools/i18n")
        self.aapt2 = self.root / "aapt2"
        self.aapt2.write_text('#!/bin/sh\ncat "$3"\n')
        self.aapt2.chmod(0o755)
        self.git("init", "-q")
        self.write("values/strings.xml", xml(a="Apple", b="Bee", c="Cat"))
        self.write("values-de/strings.xml", xml(a="Apfel", b="Biene", c="Katze"))
        (self.root / "tools/i18n/last-pull.txt").write_text("first\n")
        self.commit("the last pull")

    def git(self, *args):
        subprocess.run(["git", "-C", self.root, "-c", "user.name=t", "-c", "user.email=t@t",
                        "-c", "commit.gpgsign=false", *args], check=True, capture_output=True)

    def commit(self, message):
        self.git("add", RES, "tools")
        self.git("commit", "-q", "--allow-empty", "-m", message)

    def write(self, name, text):
        path = self.root / RES / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def strings(self, name):
        path = self.root / RES / name
        if not path.exists():
            return {}
        return dict(re.findall(r'<string name="(\w+)">(.*?)</string>', path.read_text(encoding="utf-8"), re.S))

    def run_tool(self, *args):
        return subprocess.run([sys.executable, "-B", self.root / "tools/i18n/pull-play-translations.py", *args],
                              capture_output=True, text=True, env={**os.environ, "AAPT2": str(self.aapt2)})

    def pull(self, **strings):
        apk = self.root / "build.apk"
        apk.write_text(dumped(**strings), encoding="utf-8")
        done = self.run_tool(apk)
        self.assertEqual(done.returncode, 0, done.stdout + done.stderr)
        return done.stdout

    PLAY = "values-de/strings.xml"
    HAND = "values-de/strings_by_hand.xml"

    def test_play_text_lands(self):
        self.pull(a=("Apple", "Der Apfel"), b=("Bee", "Die Biene"), c=("Cat", "Die Katze"))
        self.assertEqual(self.strings(self.PLAY), {"a": "Der Apfel", "b": "Die Biene", "c": "Die Katze"})

    def test_an_edit_of_strings_xml_survives(self):
        self.write(self.PLAY, xml(a="Apfel", b="Honigbiene", c="Katze"))
        self.commit("a pull request")
        self.pull(a=("Apple", "Der Apfel"), b=("Bee", "Die Biene"), c=("Cat", "Die Katze"))
        self.assertEqual(self.strings(self.HAND), {"b": "Honigbiene"})
        self.assertEqual(self.strings(self.PLAY), {"a": "Der Apfel", "c": "Die Katze"})
        # And the pull after that, when the last pull no longer holds the key.
        self.commit("the pull")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertEqual(self.strings(self.HAND), {"b": "Honigbiene"})
        self.assertNotIn("b", self.strings(self.PLAY))

    def test_a_new_language_by_hand_survives(self):
        self.write("values-ug/strings.xml", xml(a="ئالما"))
        self.commit("a pull request")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertEqual(self.strings("values-ug/strings_by_hand.xml"), {"a": "ئالما"})

    def test_layout_alone_is_not_an_edit(self):
        self.write(self.PLAY, xml(a="Apfel", b="Biene", c="Katze").replace("    <string", "  <string"))
        self.commit("reformatted")
        self.assertIn("0 hand edits", self.run_tool("--protect").stdout)

    def test_an_apk_with_other_english_is_not_believed(self):
        self.write("values/strings.xml", xml(a="Apple pie", b="Bee", c="Cat"))
        self.write(self.PLAY, xml(a="Apfelkuchen", b="Biene", c="Katze"))
        self.commit("the string says something else now")
        out = self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertIn("English in the APK is not the repo's", out)
        self.assertEqual({**self.strings(self.PLAY), **self.strings(self.HAND)}["a"], "Apfelkuchen")

    def test_a_translation_of_older_english_is_left_out_for_good(self):
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.commit("a pull")
        self.write("values/strings.xml", xml(a="Green apple", b="Bee", c="Cat"))
        self.commit("other words")
        for _ in range(2):
            self.pull(a=("Green apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
            self.assertEqual({"b": "Biene", "c": "Katze"}, self.strings("values-de/strings.xml"))
            self.commit("a pull")
        self.pull(a=("Green apple", "Grüner Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertEqual("Grüner Apfel", self.strings("values-de/strings.xml")["a"])

    def test_a_translation_seen_with_older_english_is_left_out_later(self):
        self.write("values/strings.xml", xml(a="Green apple", b="Bee", c="Cat"))
        self.write("values-de/strings.xml", xml(b="Biene", c="Katze"))
        self.commit("other words")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"))
        self.commit("a pull of an older build")
        self.pull(a=("Green apple", "Apfel"), b=("Bee", "Biene"))
        self.assertNotIn("a", self.strings("values-de/strings.xml"))

    def test_what_play_lacks_stays(self):
        self.pull(a=("Apple", "Apfel"), b=("Bee", None))
        self.assertEqual(self.strings(self.PLAY), {"a": "Apfel", "b": "Biene", "c": "Katze"})

    def test_a_string_the_app_dropped_goes(self):
        self.write("values/strings.xml", xml(a="Apple", b="Bee"))
        self.commit("no more cats")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"))
        self.assertEqual(self.strings(self.PLAY), {"a": "Apfel", "b": "Biene"})

    def test_a_deleted_translation_does_not_come_back(self):
        self.write(self.PLAY, xml(a="Apfel", c="Katze"))
        self.commit("wrong, so out")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertNotIn("b", self.strings(self.PLAY))
        self.commit("the pull")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Die Biene"), c=("Cat", "Katze"))
        self.assertEqual(self.strings(self.PLAY)["b"], "Die Biene")

    def test_a_value_over_several_lines_is_read(self):
        self.write("values/strings.xml", xml(a=r"One\n\n• Two", b="Bee", c="It\\'s a cat"))
        self.commit("lines")
        self.pull(a=("One\n\n• Two", "Eins\n\n• Zwei"), b=("Bee", "Biene"), c=("It's a cat", "Eine Katze"))
        self.assertEqual(self.strings(self.PLAY)["a"], r"Eins\n\n• Zwei")
        self.assertEqual(self.strings(self.PLAY)["c"], "Eine Katze")

    def test_a_backslash_of_the_english_survives(self):
        self.write("values/strings.xml", xml(a=r"Six digits: \\d{6}", b=r"For \\\\nas, type it", c="Cat"))
        self.commit("backslashes")
        self.pull(a=(r"Six digits: \d{6}", r"Sechs Ziffern: \d{6}"), b=(r"For \\nas, type it", r"Für \\nas"), c=("Cat", "Katze"))
        self.assertEqual(self.strings(self.PLAY)["a"], r"Sechs Ziffern: \\d{6}")
        self.assertEqual(self.strings(self.PLAY)["b"], r"Für \\\\nas")

    def test_an_apostrophe_play_escaped_is_escaped_once(self):
        self.pull(a=("Apple", "GIF\\'s"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertEqual(self.strings(self.PLAY)["a"], r"GIF\'s")

    def test_a_string_that_moved_module_keeps_its_translation(self):
        self.write("values/strings.xml", xml(a="Apple", b="Bee"))
        self.write(self.PLAY, xml(a="Apfel", b="Biene", c="Hauskatze"))
        core = self.root / "core/cats/src/main/res/values/strings.xml"
        core.parent.mkdir(parents=True)
        core.write_text(xml(c="Cat"))
        self.git("add", "core")
        self.commit("cats have a module, and a better German word")
        self.pull(a=("Apple", "Apfel"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertIn("Hauskatze", (core.parents[1] / self.HAND).read_text(encoding="utf-8"))
        self.assertEqual(self.strings(self.PLAY), {"a": "Apfel", "b": "Biene"})

    def test_a_per_cent_sign_keeps_its_mark(self):
        self.write("values/strings.xml", xml(a="Apple", b="Bee", c="Cat").replace('"a">Apple', '"a" formatted="false">100% of it'))
        self.commit("per cent")
        self.pull(a=("100% of it", "100% davon"), b=("Bee", "Biene"), c=("Cat", "Katze"))
        self.assertIn('<string name="a" formatted="false">100% davon</string>',
                      (self.root / RES / self.PLAY).read_text(encoding="utf-8"))

    def test_html_entities_become_characters(self):
        self.write("values/strings.xml", xml(a="Button", b="Type &amp;lt;b&amp;gt; here", c="Cat"))
        self.commit("other English")
        self.pull(a=("Button", "Schaltfl&auml;che &#252;ber &#x219; &e9; &#247b;"),
                  b=("Type &lt;b&gt; here", "Hier &lt;b&gt; f&uuml;r Fett"), c=("Cat", "Salz &amp; Pfeffer"))
        self.assertEqual(self.strings(self.PLAY)["a"], "Schaltfläche über ș é \u247b")
        self.assertEqual(self.strings(self.PLAY)["b"], "Hier &amp;lt;b&amp;gt; für Fett")
        self.assertEqual(self.strings(self.PLAY)["c"], "Salz &amp; Pfeffer")

    def test_a_moved_element_takes_its_namespace_along(self):
        space = 'xmlns:xliff="urn:oasis:names:tc:xliff:document:1.2"'
        self.write(self.PLAY, xml(a="Apfel", b='<xliff:g id="n">%1$s</xliff:g> Bienen', c="Katze")
                   .replace("<resources>", f"<resources {space}>"))
        self.commit("a pull request")
        self.assertEqual(self.run_tool("--protect").returncode, 0)
        ET.parse(self.root / RES / self.HAND)
        ET.parse(self.root / RES / self.PLAY)

    def test_filler_is_not_a_translation(self):
        english = {"a": "Automatic backups go to this location", "b": "Search key on the keyboard",
                   "c": "Draw the letters in capitals, or follow Shift"}
        self.write("values/strings.xml", xml(**english))
        self.write("values-de/strings.xml", xml(a="Sicherungen landen hier"))
        (self.root / "tools/i18n/last-pull.txt").write_text("second\n")
        self.commit("a pull with longer words")
        out = self.pull(a=(english["a"], "자동 백업은 이 위치로"), b=(english["b"], "555"), c=(english["c"], "Buchstaben groß zeichnen"))
        self.assertIn("HANGUL", out)
        self.assertEqual({**self.strings(self.PLAY), **self.strings(self.HAND)},
                         {"a": "Sicherungen landen hier", "c": "Buchstaben groß zeichnen"})

    def test_uncommitted_translations_stop_it(self):
        self.write(self.PLAY, xml(a="Apfel", b="Honigbiene", c="Katze"))
        self.assertNotEqual(self.run_tool("--protect").returncode, 0)
        self.assertEqual(self.strings(self.PLAY)["b"], "Honigbiene")

    def test_a_hand_translation_of_older_english_is_named(self):
        self.write(self.HAND, xml(d="Hund"))
        self.write("values/strings.xml", xml(a="Apple", b="Bee", c="Cat", d="Dog"))
        self.commit("a dog")
        self.write("values/strings.xml", xml(a="Apple", b="Bee", c="Cat", d="Big dog"))
        self.commit("a big dog")
        out = self.pull(a=("Apple", "Apfel"), d=("Big dog", "Großer Hund"))
        self.assertIn("de/d", out)
        self.assertEqual(self.strings(self.HAND), {"d": "Hund"})


if __name__ == "__main__":
    unittest.main()
