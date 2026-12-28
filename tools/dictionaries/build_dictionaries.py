"""Builds the offline dictionaries (<code>.ordict) from the English Wiktionary, as extracted by
wiktextract and published at kaikki.org (text under CC BY-SA 4.0).

    python -I tools/dictionaries/build_dictionaries.py <extracts> <out> [code ...]

<extracts> holds the files named in LANGUAGES, "French.jsonl.gz" and so on, each from
https://kaikki.org/dictionary/French/kaikki.org-dictionary-French.jsonl.gz

It prints the line each file needs in data/dictionary/DictionaryEditions.kt. The files are published
as a GitHub release; a published file never changes: a new edition is a new release.

The format, read by data/dictionary/DictionaryFile.kt (numbers are big-endian, 32-bit):

    "ORDICT1\n", block count, packed index size, unpacked index size
    index (zlib): for each block its packed size, unpacked size, first key's size in bytes, first key
    blocks (zlib), one after the other: "\n" key "\t" JSON, for each key, in UTF-16 order

A key is a word in lower case and NFC; its JSON is the list of entries of every word that folds to it.
"""
import gzip, hashlib, json, pathlib, struct, sys, unicodedata, zlib

LANGUAGES = {
    "en": "English", "fr": "French", "de": "German", "es": "Spanish",
    "it": "Italian", "pt": "Portuguese", "la": "Latin", "ru": "Russian",
}
BLOCK = 64 * 1024
# The names the online dictionary uses, which the look-up sheet shows.
PARTS = {
    "adj": "adjective", "adv": "adverb", "conj": "conjunction", "det": "determiner", "intj": "interjection",
    "num": "numeral", "prep": "preposition", "pron": "pronoun", "abbrev": "abbreviation", "punct": "punctuation",
    "prep_phrase": "prepositional phrase", "adv_phrase": "adverbial phrase", "postp": "postposition",
}
# Forms that aren't words, or are the word itself written with its accents.
NOT_FORMS = {"table-tags", "inflection-template", "class", "canonical", "romanization"}
MAX_FORMS, MAX_RELATED, MAX_SUBSENSES, MAX_EXAMPLE = 6, 8, 6, 200


def fold(word):
    return unicodedata.normalize("NFC", word).replace("’", "'").lower()


def reachable(key):
    """Only what a look-up can ask for: one word of letters, hyphens and apostrophes (LookupTerm)."""
    return key != "" and key[0] not in "-'" and key[-1] not in "-'" and all(c.isalpha() or c in "-'" for c in key)


def plain(word):
    """[word] as its page is named: dictionaries mark long vowels and stress that books don't."""
    bare = "".join(c for c in unicodedata.normalize("NFD", word) if c not in "\u0304\u0306\u0301")
    return unicodedata.normalize("NFC", bare)


def distinct(words, limit):
    return list(dict.fromkeys(words))[:limit]


def related(row, kind):
    lists = [row.get(kind, [])] + [s.get(kind, []) for s in row.get("senses", [])]
    return distinct((x["word"] for l in lists for x in l if x.get("word") and ":" not in x["word"] and x["word"] != row["word"]), MAX_RELATED)


def senses(row):
    out, parents = [], {}
    for sense in row.get("senses", []):
        glosses = sense.get("glosses") or []
        raw = sense.get("raw_glosses") or glosses
        if not glosses:
            continue
        if len(raw) != len(glosses):
            raw = glosses
        made = {"d": raw[-1]}
        tags = [t.replace("-", " ") for t in sense.get("tags", [])]
        if tags:
            made["t"] = tags
        examples = [e["text"] for e in sense.get("examples", []) if e.get("type") == "example" and e.get("text")]
        example = next((e for e in examples if len(e) <= MAX_EXAMPLE and "\n" not in e), None)
        if example:
            made["x"] = example
        base = next((f["word"] for f in sense.get("form_of", []) if f.get("word")), None)
        if base:
            made["o"] = base
        # A sense of a sense carries its parent's text before its own.
        if len(glosses) > 1:
            parent = parents.get(glosses[0])
            if parent is None:
                parent = parents[glosses[0]] = {"d": raw[0]}
                out.append(parent)
            under = parent.setdefault("s", [])
            if len(under) < MAX_SUBSENSES:
                under.append(made)
        else:
            parents[glosses[0]] = made
            out.append(made)
    for made in out:
        under = made.get("s", [])
        bases = [sub.pop("o", None) for sub in under]
        # "inflection of lieben:" over what it can be: the whole is a form of the word, as each part is.
        if under and "t" not in made and all("form of" in sub.get("t", []) for sub in under):
            made["t"] = ["form of"]
            if bases[0]:
                made["o"] = bases[0]
    return out


def entry(row):
    meanings = senses(row)
    if not meanings:
        return None
    part = row.get("pos", "")
    made = {"w": unicodedata.normalize("NFC", row["word"]), "p": PARTS.get(part, part.replace("_", " ")), "s": meanings}
    sounds, heard = [], set()
    for sound in row.get("sounds", []):
        ipa = sound.get("ipa")
        if ipa and ipa not in heard and len(sounds) < 6:
            heard.add(ipa)
            tags = [t.replace("-", " ") for t in sound.get("tags", [])]
            sounds.append({"i": ipa, "t": tags} if tags else {"i": ipa})
    if sounds:
        made["i"] = sounds
    forms = distinct(
        (f["form"] for f in row.get("forms", [])
         if f.get("form") and f["form"] not in ("-", row["word"]) and not NOT_FORMS & set(f.get("tags", []))), MAX_FORMS)
    if forms:
        made["f"] = forms
    for kind, name in (("synonyms", "y"), ("antonyms", "a")):
        words = related(row, kind)
        if words:
            made[name] = words
    return made


def base_words(entries):
    """Points each inflection at a word that is in the dictionary, or at none."""
    for found in entries.values():
        for e in found:
            for sense in e["s"]:
                if "o" not in sense:
                    continue
                base = next((w for w in (sense["o"], plain(sense["o"])) if fold(w) in entries), None)
                if base is None:
                    del sense["o"]
                else:
                    sense["o"] = base


def build(source, target):
    entries, rows = {}, 0
    with gzip.open(source, "rt", encoding="utf-8") as lines:
        for line in lines:
            row = json.loads(line)
            key = fold(row.get("word", ""))
            if not reachable(key):
                continue
            made = entry(row)
            if made:
                entries.setdefault(key, []).append(made)
                rows += 1
    base_words(entries)

    index, blocks, block, size, first = [], [], [], 0, None

    def close():
        nonlocal block, size, first
        if block:
            text = b"".join(block)
            packed = zlib.compress(text, 9)
            name = first.encode("utf-8")
            index.append(struct.pack(">III", len(packed), len(text), len(name)) + name)
            blocks.append(packed)
        block, size, first = [], 0, None

    for key in sorted(entries, key=lambda k: k.encode("utf-16-be")):
        record = ("\n" + key + "\t" + json.dumps(entries[key], ensure_ascii=False, separators=(",", ":"))).encode("utf-8")
        if size and size + len(record) > BLOCK:
            close()
        if first is None:
            first = key
        block.append(record)
        size += len(record)
    close()

    raw = b"".join(index)
    packed = zlib.compress(raw, 9)
    data = b"ORDICT1\n" + struct.pack(">III", len(blocks), len(packed), len(raw)) + packed + b"".join(blocks)
    target.write_bytes(data)
    return len(entries), rows, len(data), hashlib.sha256(data).hexdigest()


def main():
    extracts, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    for code in sys.argv[3:] or LANGUAGES:
        words, rows, size, digest = build(extracts / f"{LANGUAGES[code]}.jsonl.gz", out / f"{code}.ordict")
        print(f'DictionaryEdition("{code}", {size:_}, "{digest}"),  // {words:,} words, {rows:,} entries', flush=True)


main()
