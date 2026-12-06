#!/usr/bin/env python3
"""
Build QYN Keyboard's built-in English dictionary (app/src/main/res/raw/main.dict).

Sources (see dictionaries/README.md for licences and attribution):
  * AOSP LatinIME English word lists (Apache 2.0)        -> curated base vocabulary
  * wordfreq (data CC BY-SA 4.0)                          -> modern word frequencies + new words
  * Tatoeba English sentences (CC BY 2.0 FR)              -> next-word pairs (bigrams)
  * tools/dictionary/slang.txt (this repo)                -> curated modern lingo

Output format: the binary trie read by app/src/main/cpp/dictionary.cpp
(Android 2.3 LatinIME format, version 200, with bigrams).

Usage:
  pip install wordfreq
  python tools/dictionary/fetch_sources.py      # downloads into tools/dictionary/sources/
  python tools/dictionary/build_dict.py
"""

import bz2
import collections
import gzip
import math
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
SRC = os.path.join(HERE, "sources")
OUT_DICT = os.path.join(ROOT, "app", "src", "main", "res", "raw", "main.dict")
OUT_WORDLIST = os.path.join(ROOT, "dictionaries", "en_qyn_wordlist.combined.gz")

AOSP_FILES = ["en_US_wordlist.combined.gz", "en_wordlist.combined.gz"]
TATOEBA_FILE = "eng_sentences.tsv.bz2"

# --- Tunables -------------------------------------------------------------
MIN_ZIPF_NEW_WORD = 2.8        # wordfreq words not in AOSP need at least this zipf
MIN_LEN_NEW_WORD = 4           # ...and at least this many letters (slang list exempt)
TYPO_ZIPF_GAP = 1.5            # drop a new word if an edit-distance-1 known word is this much more common
OFFENSIVE_MAX_FREQ = 8         # keep possibly-offensive words valid but rarely suggested
BIGRAMS_PER_WORD = 8           # max next-word entries per word
BIGRAM_MIN_COUNT = 3           # min corpus count for a pair
MAX_DICT_BYTES = 0x3FFFFF      # 22-bit addresses in the native format

DICTIONARY_VERSION = 200
HEADER_SIZE = 2


def log(*a):
    print(*a, file=sys.stderr)


def read_list(name):
    path = os.path.join(HERE, name)
    out = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#"):
                out.append(line)
    return out


# --- Vocabulary -------------------------------------------------------------

def load_aosp():
    words = {}          # word -> aosp frequency (0..255)
    offensive = set()
    blocked = set()     # AOSP 'not_a_word' entries (known misspellings)
    pat = re.compile(r"^ word=([^,]+),f=(\d+)")
    for fn in AOSP_FILES:
        with gzip.open(os.path.join(SRC, fn), "rt", encoding="utf-8") as f:
            for line in f:
                m = pat.match(line)
                if not m:
                    continue
                w, fr = m.group(1), int(m.group(2))
                if "not_a_word=true" in line:
                    blocked.add(w.lower())
                    continue
                if fr <= 0:
                    continue
                words[w] = max(words.get(w, 0), fr)
                if "possibly_offensive=true" in line:
                    offensive.add(w)
    return words, offensive, blocked


def edits1(w):
    letters = "abcdefghijklmnopqrstuvwxyz'"
    splits = [(w[:i], w[i:]) for i in range(len(w) + 1)]
    out = set()
    for a, b in splits:
        if b:
            out.add(a + b[1:])
            for c in letters:
                out.add(a + c + b[1:])
        if len(b) > 1:
            out.add(a + b[1] + b[0] + b[2:])
        for c in letters:
            out.add(a + c + b)
    out.discard(w)
    return out


def valid_chars(w):
    # Native format: chars >= 0xFF need a 3-byte escape that the bigram search
    # cannot walk over, so keep the dictionary to Latin-1.
    return all(0x20 < ord(c) < 0xFF for c in w) and len(w) <= 40


def build_vocabulary():
    import wordfreq

    def zipf(w):
        return wordfreq.zipf_frequency(w, "en", wordlist="large")

    aosp, offensive, blocked = load_aosp()
    blocked |= set(read_list("blocklist.txt"))
    stems = read_list("offensive_stems.txt")

    def looks_offensive(w):
        lw = w.lower()
        for s in stems:
            if len(s) >= 4 and s in lw:
                return True
            if len(s) < 4 and (lw.startswith(s) or lw.endswith(s)):
                return True
        return False
    log("AOSP words:", len(aosp), "offensive:", len(offensive), "blocked:", len(blocked))

    lower_known = {w.lower() for w in aosp}
    no_apostrophe = {w.replace("'", "").lower() for w in aosp if "'" in w}

    words = dict(aosp)   # word -> provisional aosp freq (None for additions)
    sources = {w: "aosp" for w in aosp}

    # Curated slang (always included).
    for w in read_list("slang.txt"):
        if w not in words and w.lower() not in lower_known:
            words[w] = None
            sources[w] = "slang"
            lower_known.add(w.lower())

    # Modern additions from wordfreq.
    added = 0
    for w in wordfreq.top_n_list("en", 500000, wordlist="large"):
        z = zipf(w)
        if z < MIN_ZIPF_NEW_WORD:
            break
        if w in lower_known or w in blocked or w in no_apostrophe:
            continue
        if len(w) < MIN_LEN_NEW_WORD or not re.fullmatch(r"[a-z][a-z']*[a-z]", w):
            continue
        # contraction fragments: "doesn" -> "doesn't"
        if any((w + s) in lower_known for s in ("'t", "'ll", "'re", "'ve", "'s", "'d")):
            continue
        # likely typo of a much more common word
        if any(zipf(e) - z >= TYPO_ZIPF_GAP for e in edits1(w) if e in lower_known):
            continue
        words[w] = None
        sources[w] = "wordfreq"
        lower_known.add(w)
        if looks_offensive(w):
            offensive.add(w)
        added += 1
    log("added from wordfreq:", added)

    # Final frequencies (0..255).
    final = {}
    for w, af in words.items():
        if not valid_chars(w):
            continue
        z = zipf(w)
        wf = None
        if z > 0:
            wf = int(round(1 + (min(z, 7.3) - 1.0) / 6.3 * 254))
            wf = max(1, min(255, wf))
        if af is not None:
            a = int(round(af * 255 / 222))
            f = a if wf is None else int(round(0.4 * a + 0.6 * wf))
        else:
            f = wf if wf is not None else 100
        f = max(1, min(255, f))
        if w in offensive:
            f = min(f, OFFENSIVE_MAX_FREQ)
        final[w] = f
    log("total words:", len(final))
    return final, sources


# --- Bigrams ----------------------------------------------------------------

TOKEN = re.compile(r"[A-Za-z]+(?:'[A-Za-z]+)?")
CLAUSE_SPLIT = re.compile(r"[.!?,;:()\[\]\"“”…]+|\s-\s|--")
I_FORMS = {"I", "I'm", "I'll", "I've", "I'd"}


def build_bigrams(words):
    def resolve(tok):
        if tok in words:
            return tok
        lo = tok.lower()
        if lo in words:
            return lo
        return None

    counts = collections.defaultdict(collections.Counter)
    with bz2.open(os.path.join(SRC, TATOEBA_FILE), "rt", encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3:
                continue
            text = parts[2].replace("’", "'")
            for clause in CLAUSE_SPLIT.split(text):
                toks = [resolve(t) for t in TOKEN.findall(clause)]
                for a, b in zip(toks, toks[1:]):
                    if a is None or b is None:
                        continue
                    # Target must be ASCII (native bigram search limitation) and not a
                    # proper noun (Tatoeba overuses "Tom" and "Mary").
                    if not b.isascii() or (b[0].isupper() and b not in I_FORMS):
                        continue
                    counts[a][b] += 1

    bigrams = {}
    total = 0
    for a, c in counts.items():
        top = [(b, n) for b, n in c.most_common(BIGRAMS_PER_WORD) if n >= BIGRAM_MIN_COUNT]
        if not top:
            continue
        maxn = top[0][1]
        bigrams[a] = [(b, max(1, min(127, int(round(127 * n / maxn))))) for b, n in top]
        total += len(top)
    log("bigram heads:", len(bigrams), "pairs:", total)
    return bigrams


# --- Binary trie writer -----------------------------------------------------

class Node:
    __slots__ = ("char", "children", "terminal", "freq", "bigrams", "pos", "group_pos")

    def __init__(self, char):
        self.char = char
        self.children = {}
        self.terminal = False
        self.freq = 0
        self.bigrams = []
        self.pos = 0          # address of this node's char byte
        self.group_pos = 0    # address of this node's children group (count byte)


def build_trie(words):
    root = Node("")
    for w, f in words.items():
        n = root
        for ch in w:
            n = n.children.setdefault(ch, Node(ch))
        n.terminal = True
        n.freq = f
    return root


def node_size(n):
    size = 1                                  # char (Latin-1 only)
    size += 3 if n.children else 1            # flags (+22-bit address)
    if n.terminal:
        size += 1                             # frequency
        size += 4 * len(n.bigrams) if n.bigrams else 1
    return size


def layout(root):
    """Pre-order DFS: a group is written, then each node's subtree in order.
    dictionary.cpp's searchForTerminalNode relies on this ordering."""
    pos = HEADER_SIZE

    def place(group_owner):
        nonlocal pos
        kids = [group_owner.children[c] for c in sorted(group_owner.children)]
        if len(kids) > 255:
            raise ValueError("too many children in one group")
        group_owner.group_pos = pos
        pos += 1
        for k in kids:
            k.pos = pos
            pos += node_size(k)
        for k in kids:
            if k.children:
                place(k)

    place(root)
    return pos


def serialize(root, total):
    buf = bytearray(total)
    buf[0] = DICTIONARY_VERSION
    buf[1] = 1  # has bigrams

    def write_group(owner):
        kids = [owner.children[c] for c in sorted(owner.children)]
        p = owner.group_pos
        buf[p] = len(kids)
        for k in kids:
            p = k.pos
            buf[p] = ord(k.char); p += 1
            flag = 0x80 if k.terminal else 0
            if k.children:
                a = k.group_pos
                buf[p] = flag | 0x40 | ((a >> 16) & 0x3F)
                buf[p + 1] = (a >> 8) & 0xFF
                buf[p + 2] = a & 0xFF
                p += 3
            else:
                buf[p] = flag; p += 1
            if k.terminal:
                buf[p] = k.freq; p += 1
                if k.bigrams:
                    for i, (target, bf) in enumerate(k.bigrams):
                        a = target.pos
                        buf[p] = 0x80 | ((a >> 16) & 0x3F)
                        buf[p + 1] = (a >> 8) & 0xFF
                        buf[p + 2] = a & 0xFF
                        more = 0x80 if i < len(k.bigrams) - 1 else 0
                        buf[p + 3] = more | (bf & 0x7F)
                        p += 4
                else:
                    buf[p] = 0; p += 1
        for k in kids:
            if k.children:
                write_group(k)

    write_group(root)
    return bytes(buf)


def find(root, w):
    n = root
    for ch in w:
        n = n.children.get(ch)
        if n is None:
            return None
    return n if n.terminal else None


# --- Verifier (mirrors dictionary.cpp) ---------------------------------------

def verify(data, words, bigrams):
    def is_valid_rec(pos, word, off):
        count = data[pos]; pos += 1
        for _ in range(count):
            c = data[pos]; pos += 1
            terminal = data[pos] & 0x80
            if data[pos] & 0x40:
                child = ((data[pos] & 0x3F) << 16) | (data[pos + 1] << 8) | data[pos + 2]
                pos += 3
            else:
                child = 0
                pos += 1
            if c == ord(word[off]):
                if off == len(word) - 1:
                    if terminal:
                        return pos + 1, data[pos]
                elif child:
                    r = is_valid_rec(child, word, off + 1)
                    if r:
                        return r
            if terminal:
                pos += 1
                if data[pos] & 0x80:
                    while True:
                        pos += 3
                        more = data[pos] & 0x80
                        pos += 1
                        if not more:
                            break
                else:
                    pos += 1
        return None

    def search_terminal(target):
        # Port of Dictionary::searchForTerminalNode
        word = []
        follow = HEADER_SIZE
        following_char = None
        found = False
        depth = -1
        while not found:
            stop = False
            first = True
            search_all = True
            if depth >= 0:
                word.append(following_char)
            pos = follow
            count = data[pos]; pos += 1
            for _ in range(count):
                pos += 1
                if not (data[pos] & 0x80):
                    if not stop:
                        addr = ((data[pos] & 0x3F) << 16) | (data[pos + 1] << 8) | data[pos + 2]
                        if addr > target:
                            stop = True
                            if first:
                                first = False; search_all = True
                            elif not search_all:
                                break
                        else:
                            follow = addr; following_char = chr(data[pos - 1])
                            if first:
                                first = False; search_all = False
                    pos += 3
                else:
                    if target == pos - 1:
                        word.append(chr(data[pos - 1]))
                        found = True
                        break
                    if data[pos] & 0x40:
                        if not stop:
                            addr = ((data[pos] & 0x3F) << 16) | (data[pos + 1] << 8) | data[pos + 2]
                            if addr > target:
                                stop = True
                                if first:
                                    first = False; search_all = True
                                elif not search_all:
                                    break
                            else:
                                follow = addr; following_char = chr(data[pos - 1])
                                if first:
                                    first = False; search_all = True
                        pos += 4
                    else:
                        pos += 2
                    if data[pos] & 0x80:
                        while True:
                            pos += 3
                            more = data[pos] & 0x80
                            pos += 1
                            if not more:
                                break
                    else:
                        pos += 1
            depth += 1
            if follow == 0:
                return None
        return "".join(word)

    bad = 0
    for w, f in words.items():
        r = is_valid_rec(HEADER_SIZE, w, 0)
        if not r or r[1] != f:
            bad += 1
            if bad < 10:
                log("VERIFY word failed:", w, r)
    checked = 0
    for a, lst in bigrams.items():
        r = is_valid_rec(HEADER_SIZE, a, 0)
        pos = r[0]
        got = []
        if data[pos] & 0x80:
            while True:
                addr = ((data[pos] & 0x3F) << 16) | (data[pos + 1] << 8) | data[pos + 2]
                pos += 3
                fr = data[pos] & 0x7F
                more = data[pos] & 0x80
                pos += 1
                got.append((search_terminal(addr), fr))
                if not more:
                    break
        if got != lst:
            bad += 1
            if bad < 20:
                log("VERIFY bigram failed:", a, got[:3], lst[:3])
        checked += 1
    log("verified words:", len(words), "bigram heads:", checked, "errors:", bad)
    return bad == 0


# --- Main ----------------------------------------------------------------

def main():
    words, sources = build_vocabulary()
    bigrams = build_bigrams(words)

    root = build_trie(words)
    for a, lst in bigrams.items():
        n = find(root, a)
        n.bigrams = [(find(root, b), f) for b, f in lst]
    total = layout(root)
    if total > MAX_DICT_BYTES:
        raise SystemExit("dictionary too large for 22-bit addresses: %d bytes" % total)
    data = serialize(root, total)
    if not verify(data, words, bigrams):
        raise SystemExit("verification failed")

    with open(OUT_DICT, "wb") as f:
        f.write(data)
    log("wrote", OUT_DICT, len(data), "bytes")

    # Human-readable word list (AOSP 'combined' style) for review and diffs.
    os.makedirs(os.path.dirname(OUT_WORDLIST), exist_ok=True)
    with gzip.open(OUT_WORDLIST, "wt", encoding="utf-8", compresslevel=9) as f:
        f.write("dictionary=main:en,locale=en,description=QYN English,version=1\n")
        for w in sorted(words, key=lambda x: (-words[x], x)):
            f.write(" word=%s,f=%d,source=%s\n" % (w, words[w], sources.get(w, "aosp")))
            for b, bf in bigrams.get(w, []):
                f.write("  bigram=%s,f=%d\n" % (b, bf))
    log("wrote", OUT_WORDLIST)


if __name__ == "__main__":
    main()
