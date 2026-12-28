#!/usr/bin/env python3
"""Build app/src/main/assets/emoji.txt, the emoji list behind Qboard's emoji panel.

Sources (downloaded into tools/emoji/sources/ on first run, Unicode License v3):
  * emoji-test.txt        the emoji, their order, groups and versions
  * CLDR annotations      English names and search keywords

Output, one emoji per line under "=Group" headers, tab-separated:
  emoji <TAB> name <TAB> keywords <TAB> emoji version <TAB> skin-tone variants

Usage:  python tools/emoji/build_emoji.py
"""

import os
import re
import urllib.request
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "sources")
OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "emoji.txt")

SOURCES = {
    "emoji-test.txt": "https://unicode.org/Public/emoji/latest/emoji-test.txt",
    "annotations-en.xml":
        "https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotations/en.xml",
    "annotations-derived-en.xml":
        "https://raw.githubusercontent.com/unicode-org/cldr/main/common/annotationsDerived/en.xml",
}
TONES = {0x1F3FB, 0x1F3FC, 0x1F3FD, 0x1F3FE, 0x1F3FF}
VS16 = "\uFE0F"


def fetch():
    os.makedirs(SRC, exist_ok=True)
    for name, url in SOURCES.items():
        path = os.path.join(SRC, name)
        if not os.path.exists(path):
            print("downloading", name)
            req = urllib.request.Request(url, headers={"User-Agent": "emoji-builder"})
            with urllib.request.urlopen(req) as r, open(path, "wb") as f:
                f.write(r.read())


def annotations():
    """emoji (without variation selectors) -> (name, [keywords])"""
    names, words = {}, {}
    for name in ("annotations-en.xml", "annotations-derived-en.xml"):
        for a in ET.parse(os.path.join(SRC, name)).getroot().iter("annotation"):
            cp = a.get("cp").replace(VS16, "")
            if a.get("type") == "tts":
                names[cp] = a.text.strip()
            else:
                words[cp] = [w.strip() for w in a.text.split("|")]
    return names, words


def main():
    fetch()
    names, words = annotations()
    groups = []          # [name, [entry]]
    by_base = {}
    line_re = re.compile(r"^([0-9A-F ]+); fully-qualified\s+# \S+ E(\d+\.\d+) (.+)$")
    for line in open(os.path.join(SRC, "emoji-test.txt"), encoding="utf-8"):
        line = line.rstrip("\n")
        if line.startswith("# group:"):
            groups.append([line[8:].strip(), []])
            continue
        m = line_re.match(line)
        if not m or groups[-1][0] == "Component":
            continue
        cps = [int(c, 16) for c in m.group(1).split()]
        text = "".join(chr(c) for c in cps)
        tones = [c for c in cps if c in TONES]
        if tones:
            # Offer one variant per skin tone; skip the mixed-tone combinations.
            if len(set(tones)) == 1:
                base = "".join(chr(c) for c in cps if c not in TONES).replace(VS16, "")
                if base in by_base:
                    by_base[base]["tones"].append(text)
            continue
        key = text.replace(VS16, "")
        name = names.get(key, m.group(3))
        kw = [w for w in words.get(key, []) if w.lower() != name.lower()]
        entry = {"text": text, "name": name, "kw": kw, "v": m.group(2), "tones": []}
        groups[-1][1].append(entry)
        by_base[key] = entry
    count = 0
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        for name, entries in groups:
            if not entries:
                continue
            f.write("=%s\n" % name)
            for e in entries:
                tones = e["tones"] if len(e["tones"]) == 5 else []
                f.write("\t".join([e["text"], e["name"], " ".join(e["kw"]), e["v"],
                                   " ".join(tones)]).rstrip("\t") + "\n")
                count += 1
    print("wrote %d emoji in %d groups to %s (%d bytes)"
          % (count, len([g for g in groups if g[1]]), os.path.normpath(OUT), os.path.getsize(OUT)))


if __name__ == "__main__":
    main()
