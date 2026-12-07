#!/usr/bin/env python3
"""Builds the keyboard's word list from the English dictionary source of Android's own keyboard
(AOSP LatinIME, Apache License 2.0: dictionaries/en_wordlist.combined.gz).

    python3 tools/keyboard/build-wordlist.py en_wordlist.combined.gz

Writes app/src/main/assets/keyboard/en.txt (plain text: Android's packaging unpacks .gz assets and
renames them, and compresses plain ones itself): one entry per line.
    word<TAB>frequency            a word (frequency 1-255, higher is commoner)
    word<TAB>frequency<TAB>x      a word that is accepted but never suggested
    typo<TAB>=<TAB>correction     a known slip and what was meant ("im" -> "I'm")
"""
import gzip, pathlib, re, sys

MIN_FREQ = 35     # below this the list is mostly rare forms and names
src = gzip.open(sys.argv[1], "rt", encoding="utf-8")
out = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/keyboard/en.txt"

words, fixes, pending = {}, {}, None
for raw in src:
    line = raw.strip()
    if line.startswith("word="):
        pending = None
        m = re.match(r"word=(.*?),f=(\d+),(.*)$", line)
        if not m: continue
        word, freq, rest = m.group(1), int(m.group(2)), m.group(3)
        if "not_a_word=true" in rest: pending = word; continue
        if not re.fullmatch(r"[A-Za-z][A-Za-z'\-]*", word) or len(word) > 24: continue
        flags = re.match(r"flags=([^,]*)", rest)
        flags = flags.group(1) if flags else ""
        if "nonword" in flags or freq < MIN_FREQ: continue
        hidden = "offensive" in flags or "drugs" in flags
        key = word.lower()
        # One spelling per word: the commoner of "may" and "May".
        if key not in words or words[key][1] < freq: words[key] = (word, freq, hidden)
    elif line.startswith("shortcut=") and pending:
        m = re.match(r"shortcut=(.*?),f=(\w+)", line)
        if m and m.group(2) == "whitelist" and " " not in m.group(1): fixes[pending.lower()] = m.group(1)

with open(out, "w", encoding="utf-8") as f:
    for key in sorted(words):
        word, freq, hidden = words[key]
        f.write(f"{word}\t{freq}" + ("\tx" if hidden else "") + "\n")
    for typo in sorted(fixes):
        if typo not in words: f.write(f"{typo}\t=\t{fixes[typo]}\n")
print(f"{len(words)} words, {len(fixes)} known slips, {out.stat().st_size // 1024} KB")
