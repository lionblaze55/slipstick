#!/usr/bin/env python3
"""
Checks that the wiki still matches the project. Run it after changing docs/ or renaming something:

    python3 tools/check_docs.py

It looks at every page in docs/, README.md and CONTRIBUTING.md, and complains when
  - a link to another page, a heading or a file goes nowhere
  - a file is mentioned that doesn't exist, such as `Parser.kt`
  - a function is mentioned that doesn't exist, such as `command()`
  - a Kotlin file is missing from docs/Files.md
  - a page is missing from the menu (WIKI in site/build.py) or from docs/Home.md

GitHub runs it with the other checks. It needs nothing but Python.
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
problems = []

# Everything Git knows, plus new files that aren't ignored. Deleted ones are left out.
listed = subprocess.run(["git", "ls-files", "-co", "--exclude-standard"], cwd=ROOT, capture_output=True, text=True, check=True).stdout
files = [ROOT / name for name in listed.splitlines() if (ROOT / name).exists()]
names = {f.name for f in files}
kotlin = [f for f in files if f.suffix == ".kt"]
functions = set(re.findall(r"\bfun (?:<[^>]+> )?(?:\w+\.)?(\w+)\(", "\n".join(f.read_text() for f in kotlin)))

# Mentioned in the wiki, but not ours: made by you, by a build or by another program.
NOT_OURS = {"local.properties", "slipstick-signing.env", "app-release.apk"}


def without_code(text):
    return re.sub(r"```.*?```", "", text, flags=re.S)


def anchors(path):
    """The addresses of all headings on a page, made the same way as on the website and on GitHub."""
    out = set()
    for title in re.findall(r"^#+ (.+)$", without_code(path.read_text()), re.M):
        title = re.sub(r"\[([^]]+)]\([^)]+\)", r"\1", title)
        out.add(re.sub(r"\s+", "-", re.sub(r"[^\w\s-]", "", title).strip().lower()))
    return out


pages = sorted((ROOT / "docs").glob("*.md"))
for page in pages + [ROOT / "README.md", ROOT / "CONTRIBUTING.md"]:
    name = page.relative_to(ROOT)
    text = page.read_text()
    prose = without_code(text)

    for link in re.findall(r"]\(([^)\s]+)\)", re.sub(r"]\n\s*\(", "](", prose)):
        if re.match(r"[a-z]+:", link):
            continue
        path, _, anchor = link.partition("#")
        target = (page.parent / path).resolve() if path else page
        if not target.exists():
            problems.append(f"{name}: the link {link} goes nowhere")
        elif anchor and anchor not in anchors(target):
            problems.append(f"{name}: there is no heading for {link}")

    for code in re.findall(r"`([^`\n]+)`", prose):
        for file in re.findall(r"[\w.-]+\.(?:kts|kt|toml|properties|pro|yml|py|sh|xml|tsv|css|env|svg|md)\b", code):
            if file not in names and file not in NOT_OURS:
                problems.append(f"{name}: there is no file {file}")
        call = re.fullmatch(r"(?:\w+\.)?(\w+)\(\)", code)
        if call and call[1] not in functions:
            problems.append(f"{name}: there is no function {call[1]}()")

overview = (ROOT / "docs/Files.md").read_text()
for f in kotlin:
    if f"{f.name}`" not in overview:
        problems.append(f"docs/Files.md: {f.name} is missing")

menu = (ROOT / "site/build.py").read_text()
home = (ROOT / "docs/Home.md").read_text()
for page in pages:
    if f'("{page.stem}",' not in menu:
        problems.append(f"site/build.py: {page.name} is missing from WIKI")
    if page.stem != "Home" and f"({page.name})" not in home:
        problems.append(f"docs/Home.md: {page.name} is missing")

print("\n".join(problems) or f"{len(pages)} pages checked, no problems")
sys.exit(1 if problems else 0)
