"""Tests for fork_resource_check.py (stdlib unittest, fixtures in a temporary directory)."""
import contextlib
import io
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import fork_resource_check as frc


def strings_file(directory, *values):
    """Write a strings_fork.xml holding one <string> per value and return its path."""
    body = "\n".join(
        '    <string name="s%d">%s</string>' % (i, v) for i, v in enumerate(values)
    )
    path = Path(directory) / "strings_fork.xml"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n%s\n</resources>\n' % body,
        encoding="utf-8",
    )
    return path


class StringRuleTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.dir = self._tmp.name

    def rules(self, *values):
        return {f.rule for f in frc.check_strings(strings_file(self.dir, *values))}

    def test_emoji_flags_symbols_and_selector(self):
        for value in ("⚠ Careful", "✅ Done", "Next → step", "Heart️"):
            with self.subTest(value=value):
                self.assertIn("emoji", self.rules(value))

    def test_emoji_allows_dot_ellipsis_dashes(self):
        for value in ("Set · needed to restore", "Saving…", "5–10"):
            with self.subTest(value=value):
                self.assertNotIn("emoji", self.rules(value))

    def test_all_caps_flags_shouted_strings(self):
        for value in ("FOLLOW RUN CONDITIONS", "RESTART"):
            with self.subTest(value=value):
                self.assertIn("all-caps", self.rules(value))

    def test_all_caps_allows_acronyms(self):
        for value in ("Show QR code", "VPN over Wi-Fi", "VPN over USB", "Web GUI over HTTPS", "Android TV"):
            with self.subTest(value=value):
                self.assertNotIn("all-caps", self.rules(value))

    # SPEC:ui-design:R17
    def test_all_caps_flags_one_shouted_word(self):
        for value in ("STOP", "SAVE", "Do NOT close the app"):
            with self.subTest(value=value):
                self.assertIn("all-caps", self.rules(value))

    def test_terms_case_sensitive(self):
        cases = [
            ("web GUI", True), ("Web GUI", False),
            ("WiFi", True), ("Wi-Fi", False),
            ("config", True), ("configuration", False),
        ]
        for value, flagged in cases:
            with self.subTest(value=value):
                self.assertEqual("term" in self.rules(value), flagged)

    # SPEC:ui-design:R18, one line per row of its table that a pattern can read
    def test_terms_not_column(self):
        cases = [
            (("WiFi", "Wifi off", "wifi", "wi-fi", "WI-FI", "Wi Fi"), "Wi-Fi off"),
            (("web GUI", "web gui", "WebUI", "Web UI", "web UI", "WebGUI"), "Open the Web GUI"),
            (("Config file", "the config", "Old configs"), "Export configuration"),
            (("Whitelisted networks", "white-listed", "specified networks", "Specified Wi-Fi networks",
              "selected WiFi networks"), "selected Wi-Fi networks"),
            (("Sync conditions", "a sync condition"), "Run conditions"),
            (("Remote device", "remote devices"), "Another device"),
            (("Syncthing for Android", "Syncthing Camera", "Sync. Camera"), "Syncthing-Fork uses the camera"),
        ]
        for wrong, right in cases:
            for value in wrong:
                with self.subTest(value=value):
                    self.assertIn("term", self.rules(value))
            with self.subTest(value=right):
                self.assertNotIn("term", self.rules(right))
        # "specified" is out only for networks
        self.assertNotIn("term", self.rules("The specified folder is missing"))

    def test_cdata_is_checked(self):
        self.assertIn("wording", self.rules("<![CDATA[Tap here!]]>"))

    def test_unicode_escapes_are_decoded(self):
        self.assertIn("emoji", self.rules("Done \\u2705"))
        self.assertIn("emoji", self.rules("Party \\ud83c\\udf89"))

    def test_string_array_does_not_merge_with_next_string(self):
        path = Path(self.dir) / "strings_fork.xml"
        path.write_text(
            '<resources>\n'
            '<string-array name="a">\n'
            '  <item>Fine</item>\n'
            '</string-array>\n'
            '<string name="b">Tap to fix</string>\n'
            '</resources>\n',
            encoding="utf-8",
        )
        findings = frc.check_strings(path)
        self.assertEqual([(f.rule, f.line, f.text) for f in findings], [("wording", 5, "Tap to fix")])

    def test_wording_flags_tap_and_menu_paths(self):
        for value in ("Tap to fix", "Go to Settings-Troubleshooting"):
            with self.subTest(value=value):
                self.assertIn("wording", self.rules(value))

    # SPEC:ui-design:R17
    def test_wording_in_any_case_and_form(self):
        for value in ("click Save", "Then click the row", "Clicking it", "Tapping it", "Tapped twice",
                      "Go to settings", "PLEASE wait", "Saved.\\nTap here"):
            with self.subTest(value=value):
                self.assertIn("wording", self.rules(value))
        for value in ("Taped over", "Staple the pages", "Open settings", "Pleased to help", "Saved.\\nOpen log"):
            with self.subTest(value=value):
                self.assertNotIn("wording", self.rules(value))

    # SPEC:ui-design:R17
    def test_wording_in_italian(self):
        def rules(value):
            return {f.rule for f in frc.check_strings(strings_file(Path(self.dir) / "values-it", value))}

        for value in ("Tocca qui", "Toccando la riga", "Clicca qui", "Fai clic su Salva", "Premi Salva", "Premendo Salva",
                      "Per favore riprova", "Si prega di riprovare", "Vai alle impostazioni", "Tap qui"):
            with self.subTest(value=value):
                self.assertIn("wording", rules(value))
        for value in ("Non tocca i tuoi file", "Ritira i premi", "Apri le impostazioni", "Scegli una cartella"):
            with self.subTest(value=value):
                self.assertNotIn("wording", rules(value))


class CompareTest(unittest.TestCase):
    KEY = ("text-size", "app/src/main/res/layout/a.xml")

    def test_count_may_shrink_not_grow(self):
        baseline = {self.KEY: 3}
        self.assertEqual(frc.compare({self.KEY: 3}, baseline), [])
        # a lower count is progress, but the baseline must be lowered with it
        self.assertEqual(len(frc.compare({self.KEY: 2}, baseline)), 1)
        grown = frc.compare({self.KEY: 4}, baseline)
        self.assertEqual([f.rule for f in grown], ["text-size"])
        new_file = frc.compare({("text-size", "app/src/main/res/layout/new.xml"): 1}, baseline)
        self.assertIn("app/src/main/res/layout/new.xml", [f.path for f in new_file])


    def test_count_below_baseline_fails_with_hint(self):
        found = frc.compare({self.KEY: 2}, {self.KEY: 3})
        self.assertEqual(len(found), 1)
        self.assertIn("--write-baseline", found[0].text)

    def test_baseline_entry_for_missing_file_fails(self):
        found = frc.compare({}, {self.KEY: 3})
        self.assertEqual([(f.rule, f.path) for f in found], [self.KEY])
        self.assertIn("--write-baseline", found[0].text)

    def test_sync_branch_skips_count_comparison(self):
        counts, baseline = {self.KEY: 9}, {self.KEY: 3, ("font-size", "gone.kt"): 1}
        self.assertEqual(frc.compare(counts, baseline, "sync/upstream-2026-12-01"), [])
        self.assertNotEqual(frc.compare(counts, baseline, "feat/x"), [])

    def test_grown_reads_the_base_counts(self):
        found = frc.grown({self.KEY: 4}, {self.KEY: 3}, "main")
        self.assertEqual([(f.rule, f.path) for f in found], [self.KEY])
        self.assertEqual(len(frc.grown({self.KEY: 1}, {}, "main")), 1)
        self.assertEqual(frc.grown({self.KEY: 3}, {self.KEY: 3}, "main"), [])
        self.assertEqual(frc.grown({self.KEY: 2}, {self.KEY: 3}, "main"), [])


class MainTest(unittest.TestCase):
    def test_missing_base_ref_exits_2(self):
        self.assertEqual(frc.main(["--base", "no-such-ref-xyz", "--branch", "feat/x"]), 2)


class BranchTest(unittest.TestCase):
    """Runs the whole check in a small repository: main, and a branch cut from it."""

    LAYOUT = "app/src/main/res/layout/a.xml"

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        patcher = mock.patch.object(frc, "ROOT", self.root)
        patcher.start()
        self.addCleanup(patcher.stop)
        self.git("init", "-q", "-b", "main")
        self.write_layout(1)
        self.write_baseline()
        self.commit()
        self.git("checkout", "-q", "-b", "work")

    def git(self, *args):
        subprocess.run(
            ["git", "-c", "user.name=Test", "-c", "user.email=test@example.com", "-c", "commit.gpgsign=false", *args],
            cwd=self.root, check=True, capture_output=True,
        )

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "change")

    def write_layout(self, literals):
        path = self.root / self.LAYOUT
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('<TextView android:textSize="14sp"/>\n' * literals, encoding="utf-8")

    def write_baseline(self):
        (self.root / ".github").mkdir(exist_ok=True)
        self.run_main("--write-baseline")

    def run_main(self, *args):
        out = io.StringIO()
        with mock.patch.dict("os.environ"), contextlib.redirect_stdout(out):
            frc.os.environ.pop("GITHUB_ACTIONS", None)
            code = frc.main(list(args))
        return code, out.getvalue()

    def test_unchanged_branch_passes(self):
        self.assertEqual(self.run_main("--base", "main", "--branch", "feat/x"), (0, ""))

    def test_raising_the_baseline_does_not_let_a_literal_in(self):
        self.write_layout(2)
        self.write_baseline()
        self.commit()
        code, out = self.run_main("--base", "main", "--branch", "feat/x")
        self.assertEqual(code, 1)
        self.assertIn("%s: [text-size] 2 found, main has 1" % self.LAYOUT, out)

    def test_removing_a_literal_passes_once_the_baseline_is_lowered(self):
        self.write_layout(0)
        self.write_baseline()
        self.commit()
        self.assertEqual(self.run_main("--base", "main", "--branch", "feat/x")[0], 0)

    def test_out_of_date_baseline_on_main_can_be_repaired(self):
        self.git("checkout", "-q", "main")
        self.write_layout(3)  # what a sync leaves when its baseline was not rewritten
        self.commit()
        self.git("checkout", "-q", "-B", "work")
        self.assertEqual(self.run_main("--base", "main", "--branch", "fix/x")[0], 1)
        self.write_baseline()
        self.commit()
        self.assertEqual(self.run_main("--base", "main", "--branch", "fix/x")[0], 0)

    def test_sync_branch_warns_until_the_baseline_is_rewritten(self):
        self.write_layout(2)
        self.commit()
        code, out = self.run_main("--base", "main", "--branch", "sync/upstream-2026-12-25")
        self.assertEqual(code, 0)
        self.assertIn("warning: %s: [text-size] 2 found, baseline allows 1" % self.LAYOUT, out)
        self.assertIn("--write-baseline", out)
        self.write_baseline()
        self.commit()
        self.assertEqual(self.run_main("--base", "main", "--branch", "sync/upstream-2026-12-25"), (0, ""))

    def write_strings(self, file, text):
        path = self.root / file
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('<resources>\n<string name="a">%s</string>\n</resources>\n' % text, encoding="utf-8")

    def test_fork_strings_are_checked_in_both_languages(self):
        for folder, text in (("values", "Tap here"), ("values-it", "Tocca qui")):
            with self.subTest(folder):
                file = "app/src/main/res/%s/strings_fork.xml" % folder
                self.write_strings(file, text)
                self.commit()
                code, out = self.run_main("--base", "main", "--branch", "feat/x")
                self.assertEqual(code, 1)
                self.assertIn("%s:2: [wording]" % file, out)

    def test_change_to_an_upstream_file_fails_except_on_a_sync_branch(self):
        file = "app/src/main/res/values/strings.xml"
        self.write_strings(file, "Folders")
        self.commit()
        code, out = self.run_main("--base", "main", "--branch", "feat/x")
        self.assertEqual(code, 1)
        self.assertIn("%s: [upstream-res]" % file, out)
        self.assertEqual(self.run_main("--base", "main", "--branch", "sync/upstream-2026-12-25"), (0, ""))


class UpstreamResTest(unittest.TestCase):
    def test_upstream_res_change_fails_outside_sync_branch(self):
        changed = [
            "app/src/main/res/values/strings.xml",
            "app/src/main/res/values-de/themes.xml",
            "app/src/main/res/values/colors.xml",
            "app/src/main/res/values-night/styles.xml",
            "app/src/main/res/values/strings_fork.xml",
            "app/src/main/res/values/dimens_fork_widget.xml",
            "app/src/main/res/values-v23/colors_fork_upstream.xml",
            "app/src/main/res/layout/activity_main.xml",
        ]
        with mock.patch.object(frc, "changed_files", return_value=changed):
            on_feature = frc.upstream_res_changed("origin/main", "feat/x")
            on_sync = frc.upstream_res_changed("origin/main", "sync/upstream-2026-12-01")
        self.assertEqual(
            sorted(f.path for f in on_feature),
            [
                "app/src/main/res/values-de/themes.xml",
                "app/src/main/res/values-night/styles.xml",
                "app/src/main/res/values/colors.xml",
                "app/src/main/res/values/strings.xml",
            ],
        )
        self.assertTrue(all(f.rule == "upstream-res" for f in on_feature))
        self.assertEqual(on_sync, [])


class CountLiteralsTest(unittest.TestCase):
    def test_counts_layouts_and_kotlin_outside_theme(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            layout = root / "app/src/main/res/layout"
            layout.mkdir(parents=True)
            (layout / "a.xml").write_text(
                '<TextView android:textSize="14sp" android:textColor="#FF00ff00"/>\n'
                '<TextView android:textSize="12.5dp"/>\n',
                encoding="utf-8",
            )
            kt = root / "app/src/main/java/com/x"
            (kt / "theme").mkdir(parents=True)
            (kt / "A.kt").write_text("Text(fontSize = 12.sp, color = Color(0xFF112233))\n", encoding="utf-8")
            (kt / "theme" / "T.kt").write_text("val s = 1.sp; fontSize = 3; Color(0xFF000000)\n", encoding="utf-8")
            counts = frc.count_literals(root)
        self.assertEqual(counts[("text-size", "app/src/main/res/layout/a.xml")], 2)
        self.assertEqual(counts[("colour-literal", "app/src/main/res/layout/a.xml")], 1)
        self.assertEqual(counts[("font-size", "app/src/main/java/com/x/A.kt")], 1)
        self.assertEqual(counts[("colour-literal", "app/src/main/java/com/x/A.kt")], 1)
        self.assertFalse(any("theme" in path for _, path in counts))

    def counts(self, files):
        """count_literals() over the given files (path below app/src/main -> text)."""
        with tempfile.TemporaryDirectory() as tmp:
            for name, text in files.items():
                path = Path(tmp) / "app/src/main" / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding="utf-8")
            return {(rule, path[len("app/src/main/"):]): n for (rule, path), n in frc.count_literals(tmp).items()}

    # SPEC:ui-design:R07, SPEC:ui-design:R10
    def test_counts_styles_drawables_and_colour_lists(self):
        counts = self.counts({
            "res/values/styles.xml":
                '<style name="A"><item name="android:textSize">13sp</item>\n'
                '<item name="android:textColor">#FFF</item></style>',
            "res/drawable/a.xml": '<shape><solid android:color="#80000000"/></shape>',
            "res/drawable-night/b.xml": '<vector android:tint="#fff"/>',
            "res/color/c.xml": '<selector><item android:color="#1565C0"/></selector>',
        })
        self.assertEqual(counts, {
            ("text-size", "res/values/styles.xml"): 1,
            ("colour-literal", "res/values/styles.xml"): 1,
            ("colour-literal", "res/drawable/a.xml"): 1,
            ("colour-literal", "res/drawable-night/b.xml"): 1,
            ("colour-literal", "res/color/c.xml"): 1,
        })

    # SPEC:ui-design:R07, SPEC:ui-design:R10
    def test_does_not_count_resources_that_name_a_role(self):
        self.assertEqual(self.counts({
            "res/values/colors_fork.xml": '<color name="a">#0f8ecc</color>',
            "res/values/styles.xml":
                '<item name="android:textColor">?attr/colorOnSurface</item>\n'
                '<item name="android:textAppearance">?attr/textAppearanceBodyLarge</item>',
            "res/drawable/a.xml": '<!-- see #1234 -->\n<vector android:tint="?attr/colorPrimary">'
                                  '<path android:fillColor="@android:color/white"/></vector>',
            "res/color/c.xml": '<selector><item android:color="@color/a"/></selector>',
        }), {})

    # SPEC:ui-design:R07, SPEC:ui-design:R10
    def test_counts_colours_and_sizes_set_in_code(self):
        counts = self.counts({
            "java/com/x/A.java":
                'v.setTextColor(Color.parseColor("#ff0000"));\n'
                'v.setBackgroundColor(0xFF112233);\n'
                'v.setTextColor(Color.RED);\n'
                'v.setTextSize(13);\n',
            "java/com/x/B.kt": "Surface(color = Color.White) { view.textSize = 13f }\n",
            "java/com/x/C.kt": 'view.setTextColor("#ff0000".toColorInt())\nval c = Color(\n    0xFF112233,\n)\n',
        })
        self.assertEqual(counts, {
            ("colour-literal", "java/com/x/A.java"): 3,
            ("font-size", "java/com/x/A.java"): 1,
            ("colour-literal", "java/com/x/B.kt"): 1,
            ("font-size", "java/com/x/B.kt"): 1,
            ("colour-literal", "java/com/x/C.kt"): 2,
        })

    # SPEC:ui-design:R07, SPEC:ui-design:R10
    def test_does_not_count_roles_and_reads_in_code(self):
        self.assertEqual(self.counts({
            "java/com/x/A.java":
                "v.setTextColor(ContextCompat.getColor(c, R.color.text_red));\n"
                "int red = Color.red(colour);\n",
            "java/com/x/B.kt":
                "Surface(color = Color.Transparent) { Text(color = MaterialTheme.colorScheme.error) }\n"
                "val textSize = style.fontSize\n",
            "java/com/x/theme/mcu/C.java": "int c = Color.rgb(1, 2, 3);\n",
        }), {})

    # SPEC:ui-design:R11
    def test_counts_uses_of_upstream_strings_with_emoji(self):
        counts = self.counts({
            "res/values/strings.xml":
                '<resources><string name="warn">\u26a0 Careful</string><string name="warn_more">Careful</string>\n'
                '<string-array name="steps"><item>One \u2192 two</item></string-array></resources>',
            "java/com/x/A.kt": "Text(stringResource(R.string.warn)); Text(stringResource(R.string.warn_more))\n",
            "java/com/x/B.java": "getResources().getStringArray(R.array.steps);\n",
            "res/layout/a.xml": '<TextView android:text="@string/warn"/>',
            "res/layout/b.xml": '<TextView android:text="@string/warn_more"/>',
            "AndroidManifest.xml": '<activity android:label="@string/warn"/>',
        })
        self.assertEqual(counts, {
            ("emoji-string", "java/com/x/A.kt"): 1,
            ("emoji-string", "java/com/x/B.java"): 1,
            ("emoji-string", "res/layout/a.xml"): 1,
            ("emoji-string", "AndroidManifest.xml"): 1,
        })


class BuildStepsTest(unittest.TestCase):
    """`Build / Build Debug` is the only required check, and common-build.yaml is upstream's file."""

    def test_the_required_build_still_runs_lint_and_unit_tests(self):
        root = Path(__file__).resolve().parents[2]
        lines = (root / ".github/workflows/common-build.yaml").read_text(encoding="utf-8").splitlines()
        commands = [line for line in lines if "gradlew" in line and not line.lstrip().startswith("#")]
        for task in (" lint", " testDebugUnitTest ", " assemble"):
            self.assertTrue(any(task in line for line in commands), "no gradlew call runs" + task)


if __name__ == "__main__":
    unittest.main()
