#!/usr/bin/env python3
"""Keep the fork's own resources inside the app-wide ui design spec.

Rules: emoji, all-caps, wording (R17), term (R18), text-size (R07), font-size (R07),
colour-literal (R10), emoji-string (R11), upstream-res (R41).

Usage: fork_resource_check.py [--write-baseline] [--base <git-ref>] [--branch <name>]
Exits 0 when clean, 1 with one line per finding, 2 when the base ref cannot be read.

The string rules read the fork's strings_fork.xml files. Left to a reader: sentence case,
spelling, menu paths, "phone" against "device", a path without its root, and R18's terms
in Italian.

The count rules fail when a file's count is above its baseline, below it (lower the
baseline with --write-baseline) or the file is gone, and when it is above the count in
the base branch, so that a pull request cannot raise the baseline to let a new literal in
(a moved file counts as new). Colours may be written out only in res/values*/colors*.xml
and in the Kotlin theme packages. A drawable that is always tinted can take
@android:color/white. A size behind @dimen is not seen.

On sync/upstream-* branches only the string rules can fail: upstream's files change there
by design. The sync PR has to run --write-baseline and commit the result; until it does,
the check prints a warning, because main and every later PR would fail after the merge.
upstream-res compares with the base branch, so it does not report what main already holds.
"""
import argparse
import html
import io
import os
import re
import subprocess
import sys
import tarfile
import tempfile
import unicodedata
from pathlib import Path
from typing import NamedTuple

ROOT = Path(__file__).resolve().parents[2]
RES = "app/src/main/res"
BASELINE = ".github/fork-resource-baseline.txt"
COUNT_RULES = ("text-size", "font-size", "colour-literal", "emoji-string")


class Finding(NamedTuple):
    rule: str
    path: str
    line: int
    text: str


# --- string rules ---------------------------------------------------------

_STRING_RE = re.compile(r"<(string|item)(?=[\s>])[^>]*>(.*?)</\1>", re.DOTALL)
_COMMENT_RE = re.compile(r"<!--.*?-->", re.DOTALL)
_WORD_RE = re.compile(r"[^\W\d_]+")
# Acronyms that are written in capitals; add one here when a fork string needs it.
_ACRONYMS = frozenset(
    "API CPU GUI HTTP HTTPS LAN NAT NFC PEM PIN RAM SOCKS SSID SSL TCP TLS UDP URL USB VPN".split()
)
_WORDING_RE = re.compile(r"\b(?:click(?:s|ed|ing)?|tap(?:s|ped|ping)?)\b|\bplease\b|\bgo to settings\b|!", re.I)
# The same wording in Italian. "Non tocca" (does not touch) and "i premi" (prizes) are fine.
_WORDING_IT_RE = re.compile(
    r"(?<!\bnon )\btocca\b|\btocca(?:re|ndo)\b|\bclicc(?:a|are|ando)\b|\bfa(?:i|re) clic\b"
    r"|(?<!\bi )(?<!\bdei )(?<!\bai )\bpremi\b|\bprem(?:ere|endo)\b"
    r"|\bper (?:favore|piacere)\b|\bsi prega\b|\bvai (?:a|alle|in|nelle) impostazioni\b",
    re.I,
)
_TERM_RE = re.compile(  # "Wi-Fi" and "Web GUI" are right only as written here
    r"\b(?!Wi-Fi\b)(?i:wi[- ]?fi)\b|\b(?!Web GUI\b)(?i:web[- ]?g?ui)\b"
    r"|(?i:\bconfigs?\b|white-?list|\bspecified (?:wi-?fi|networks?)\b|\bsync conditions?\b"
    r"|\bremote devices?\b|syncthing for android|syncthing camera|sync\. camera)"
)


def _is_emoji_char(ch):
    cp = ord(ch)
    return (
        cp >= 0x1F000
        or cp == 0xFE0F
        or 0x2190 <= cp <= 0x21FF
        or unicodedata.category(ch) == "So"
    )


def _is_all_caps(text):
    words = [w for w in _WORD_RE.findall(text) if w not in _ACRONYMS]
    if any(len(w) >= 3 and w.isupper() for w in words):
        return True
    letters = "".join(words)
    return len(letters) >= 5 and letters.isupper()


_CDATA_RE = re.compile(r"<!\[CDATA\[(.*?)\]\]>", re.DOTALL)
_UNICODE_ESCAPE_RE = re.compile(r"\\u([0-9a-fA-F]{4})")
_SPACE_ESCAPE_RE = re.compile(r"\\[nt]")


def _unescape(raw):
    text = _CDATA_RE.sub(r"\1", raw)
    text = html.unescape(re.sub(r"<[^>]+>", "", text))
    text = _SPACE_ESCAPE_RE.sub(" ", text)
    text = _UNICODE_ESCAPE_RE.sub(lambda m: chr(int(m.group(1), 16)), text)
    try:  # join surrogate pairs written as two \uXXXX escapes
        text = text.encode("utf-16", "surrogatepass").decode("utf-16")
    except UnicodeError:
        pass
    return text.replace("\\'", "'").replace('\\"', '"')


def check_strings(path):
    """Check one fork strings file for emoji, all caps, banned wording and terms."""
    path = Path(path)
    italian = path.parent.name == "values-it"
    source = path.read_text(encoding="utf-8")
    # blank comments out but keep newlines, so line numbers stay right
    source = _COMMENT_RE.sub(lambda m: re.sub(r"[^\n]", " ", m.group(0)), source)
    findings = []
    for m in _STRING_RE.finditer(source):
        text = _unescape(m.group(2))
        line = source.count("\n", 0, m.start(2)) + 1
        shown = str(path)
        if any(_is_emoji_char(c) for c in text):
            findings.append(Finding("emoji", shown, line, text))
        if _is_all_caps(text):
            findings.append(Finding("all-caps", shown, line, text))
        if _WORDING_RE.search(text) or (italian and _WORDING_IT_RE.search(text)):
            findings.append(Finding("wording", shown, line, text))
        if _TERM_RE.search(text):
            findings.append(Finding("term", shown, line, text))
    return findings


# --- count rules ----------------------------------------------------------

_HEX = r"#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"
_TEXT_SIZE_RE = re.compile(r'android:textSize="\s*[0-9.]+\s*(?:sp|dp|px)"')
_HEX_RE = re.compile(r"""["'>]\s*%s\s*["'<]""" % _HEX)
# In res/values*, only a style's or theme's <item> sets a size or colour; <color> names one.
_STYLE_TEXT_SIZE_RE = re.compile(r'<item\b[^>]*\bname="android:textSize"[^>]*>\s*[0-9.]+\s*(?:sp|dp|px)\s*</item>')
_STYLE_HEX_RE = re.compile(r"<item\b[^>]*>\s*%s\s*</item>" % _HEX)
_FONT_SIZE_RE = re.compile(r"\bfontSize\s*=(?!=)|(?<!val )(?<!var )\btextSize\s*=(?!=)|\bset(?:TextView)?TextSize\(")
# Transparent and Unspecified are no colour, and Color.red(c) only reads one, so they are not listed.
_COLOUR_NAMES = "Black White Red Green Blue Yellow Cyan Magenta Gray DarkGray LightGray"
_COLOR_CODE_RE = re.compile(
    r"\bColor\(\s*0x|\bset\w*Color\w*\(\s*0x|\bColor\.(?:parseColor|rgb|argb|hsv|HSVToColor)\(|\.toColorInt\(\)"
    r"|\bColor\.(?:%s|DKGRAY|LTGRAY)\b" % "|".join((_COLOUR_NAMES + " " + _COLOUR_NAMES.upper()).split())
)


def _read(path):
    return path.read_text(encoding="utf-8", errors="replace")


_NAMED_STRING_RE = re.compile(r'<(string|string-array|plurals)\s+name="([^"]+)"[^>]*>(.*?)</\1>', re.DOTALL)
_STRING_USE_RE = re.compile(r"(?:\bR\.(?:string|array|plurals)\.|@(?:string|array|plurals)/)(\w+)")


def emoji_strings(res):
    """Names of upstream's strings whose English text holds an emoji or symbol."""
    path = res / "values/strings.xml"
    source = _COMMENT_RE.sub("", _read(path)) if path.exists() else ""
    return {
        m.group(2) for m in _NAMED_STRING_RE.finditer(source)
        if any(_is_emoji_char(c) for c in _unescape(m.group(3)))
    }


def count_literals(root):
    """Count literals and uses of emoji strings per (rule, posix path relative to root)."""
    root = Path(root)
    counts = {}

    def add(rule, path, n):
        if n:
            counts[(rule, path.relative_to(root).as_posix())] = n

    res = root / RES
    for layout_dir in sorted(res.glob("layout*")):
        for path in sorted(layout_dir.rglob("*.xml")):
            text = _read(path)
            add("text-size", path, len(_TEXT_SIZE_RE.findall(text)))
            add("colour-literal", path, len(_HEX_RE.findall(text)))
    for path in sorted([*res.glob("drawable*/*.xml"), *res.glob("color*/*.xml")]):
        add("colour-literal", path, len(_HEX_RE.findall(_read(path))))
    for path in sorted(res.glob("values*/*.xml")):
        if path.name.startswith("colors"):
            continue
        text = _read(path)
        add("text-size", path, len(_STYLE_TEXT_SIZE_RE.findall(text)))
        add("colour-literal", path, len(_STYLE_HEX_RE.findall(text)))
    java = root / "app/src/main/java"
    code = sorted([*java.rglob("*.kt"), *java.rglob("*.java")])
    for path in code:
        if "theme" in path.relative_to(java).parts[:-1]:
            continue
        text = _read(path)
        add("font-size", path, len(_FONT_SIZE_RE.findall(text)))
        add("colour-literal", path, len(_COLOR_CODE_RE.findall(text)))
    emoji = emoji_strings(res)
    if emoji:
        manifest = root / "app/src/main/AndroidManifest.xml"
        for path in [*code, *sorted(res.rglob("*.xml")), *([manifest] if manifest.exists() else [])]:
            add("emoji-string", path, sum(name in emoji for name in _STRING_USE_RE.findall(_read(path))))
    return counts


LOWER_HINT = "lower the baseline with --write-baseline"


def is_sync_branch(branch):
    return (branch or "").startswith("sync/upstream-")


def compare(counts, baseline, branch=""):
    """Findings for counts above their baseline or missing from it, and for counts below it.

    A count below its baseline (or a baseline entry whose file is gone) also fails, so a
    lowered count cannot climb back. On sync/upstream-* branches nothing is compared: the
    baseline is rewritten in the same sync PR.
    """
    if is_sync_branch(branch):
        return []
    findings = []
    for (rule, path), n in sorted(counts.items()):
        allowed = baseline.get((rule, path), 0)
        if n > allowed:
            findings.append(Finding(rule, path, 0, "%d found, baseline allows %d" % (n, allowed)))
        elif n < allowed:
            findings.append(Finding(rule, path, 0, "%d found, baseline has %d: %s" % (n, allowed, LOWER_HINT)))
    for (rule, path), allowed in sorted(baseline.items()):
        if (rule, path) not in counts and allowed > 0:
            findings.append(Finding(rule, path, 0, "0 found, baseline has %d: %s" % (allowed, LOWER_HINT)))
    return findings


def grown(counts, base_counts, base):
    """Findings for counts above the base branch's, whatever this branch's baseline says."""
    return [
        Finding(rule, path, 0, "%d found, %s has %d: the count may only go down" % (n, base, base_counts.get((rule, path), 0)))
        for (rule, path), n in sorted(counts.items())
        if n > base_counts.get((rule, path), 0)
    ]


def count_literals_at(base):
    """count_literals() for the commit this branch left the base ref at.

    The base branch is counted again rather than read from its baseline file, so that a
    change to the rules here compares like with like, and a main whose baseline is out of
    date can still be repaired by a pull request.
    """
    def git(*args):
        return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, check=True).stdout

    commit = git("merge-base", base, "HEAD").decode().strip()
    archive = git("archive", "--format=tar", commit, "app/src/main")
    with tempfile.TemporaryDirectory() as tmp:
        with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
            tar.extractall(tmp, filter="data")
        return count_literals(tmp)


def warn(text):
    print(("::warning::%s" if os.environ.get("GITHUB_ACTIONS") else "warning: %s") % text)


def read_baseline(path):
    baseline = {}
    p = Path(path)
    if not p.exists():
        return baseline
    for line in p.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        rule, file, count = line.split("\t")
        baseline[(rule, file)] = int(count)
    return baseline


def write_baseline(path, counts):
    lines = ["%s\t%s\t%d" % (r, f, n) for (r, f), n in sorted(counts.items())]
    Path(path).write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")


# --- upstream resources ---------------------------------------------------

# Every file in res/values* that does not carry _fork in its name.
_UPSTREAM_RES_RE = re.compile(r"(?:^|/)res/values[^/]*/(?![^/]*_fork[_.])[^/]+\.xml$")


def changed_files(base):
    out = subprocess.run(
        ["git", "diff", "--name-only", "--no-renames", "%s...HEAD" % base],
        cwd=ROOT, capture_output=True, text=True, check=True,
    ).stdout
    return [line.strip() for line in out.splitlines() if line.strip()]


def upstream_res_changed(base, branch):
    """Findings for edits to upstream's files in res/values*, except on sync branches."""
    if is_sync_branch(branch):
        return []
    return [
        Finding("upstream-res", f, 0, "upstream resource file changed outside a sync branch (a fork file has _fork in its name)")
        for f in changed_files(base)
        if _UPSTREAM_RES_RE.search(f)
    ]


# --- entry point ----------------------------------------------------------

def _current_branch():
    env = os.environ.get("GITHUB_HEAD_REF")
    if env:
        return env
    return subprocess.run(
        ["git", "rev-parse", "--abbrev-ref", "HEAD"],
        cwd=ROOT, capture_output=True, text=True, check=True,
    ).stdout.strip()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--write-baseline", action="store_true")
    parser.add_argument("--base", default="origin/main")
    parser.add_argument("--branch", default=None)
    args = parser.parse_args(argv)

    counts = count_literals(ROOT)
    baseline_path = ROOT / BASELINE
    if args.write_baseline:
        write_baseline(baseline_path, counts)
        print("wrote %d lines to %s" % (len(counts), BASELINE))
        return 0

    findings = []
    for path in sorted((ROOT / RES).glob("values*/strings_fork.xml")):
        for f in check_strings(path):
            findings.append(f._replace(path=path.relative_to(ROOT).as_posix()))
    branch = args.branch or _current_branch()
    baseline = read_baseline(baseline_path)
    findings += compare(counts, baseline, branch)
    try:
        findings += upstream_res_changed(args.base, branch)
        if not is_sync_branch(branch):
            findings += grown(counts, count_literals_at(args.base), args.base)
    except subprocess.CalledProcessError:
        print("error: cannot read base ref %r (is it fetched?)" % args.base)
        return 2
    if is_sync_branch(branch):
        stale = compare(counts, baseline)
        for f in stale:
            warn("%s: [%s] %s" % (f.path, f.rule, f.text))
        if stale:
            warn("the baseline is out of date: run --write-baseline in this sync PR, or main fails after the merge")

    for f in findings:
        where = "%s:%d" % (f.path, f.line) if f.line else f.path
        print("%s: [%s] %s" % (where, f.rule, f.text))
    return 1 if findings else 0


if __name__ == "__main__":
    sys.exit(main())
