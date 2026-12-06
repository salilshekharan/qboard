#!/usr/bin/env python3
"""Download the raw sources used by build_dict.py into tools/dictionary/sources/.

  * AOSP LatinIME English word lists (Apache 2.0)
  * Tatoeba English sentences (CC BY 2.0 FR)

wordfreq (CC BY-SA 4.0 data) is installed with:  pip install wordfreq
"""

import base64
import os
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "sources")

AOSP = ("https://android.googlesource.com/platform/packages/inputmethods/LatinIME/"
        "+/refs/heads/main/dictionaries/%s?format=TEXT")
AOSP_FILES = ["en_US_wordlist.combined.gz", "en_wordlist.combined.gz"]
TATOEBA = "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2"


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "dictionary-builder"})
    with urllib.request.urlopen(req) as r:
        return r.read()


def main():
    os.makedirs(SRC, exist_ok=True)
    for name in AOSP_FILES:
        print("fetching", name)
        data = base64.b64decode(fetch(AOSP % name))   # gitiles serves base64 for ?format=TEXT
        with open(os.path.join(SRC, name), "wb") as f:
            f.write(data)
    print("fetching eng_sentences.tsv.bz2")
    with open(os.path.join(SRC, "eng_sentences.tsv.bz2"), "wb") as f:
        f.write(fetch(TATOEBA))
    print("done:", SRC)


if __name__ == "__main__":
    main()
