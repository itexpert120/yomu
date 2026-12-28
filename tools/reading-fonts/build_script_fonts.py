"""Builds the bundled fonts for scripts Lora doesn't draw (Arabic, Urdu, Hebrew, Devanagari) from
Google Fonts' variable files (SIL OFL 1.1).

Usage:
    python -I tools/reading-fonts/build_script_fonts.py <download-dir>

Missing sources are fetched into <download-dir> (keep it outside the repo). Latin is cut out, as the
reader's own font sets it, and only the weights the reader uses are kept. Nastaliq is taken whole: its
joining tables pack worse when written again.
"""

import os
import shutil
import sys
import urllib.request

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

BASE = "https://raw.githubusercontent.com/google/fonts/main/ofl"
FONTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets", "fonts")
SOURCES = {
    "NotoNaskhArabic": ("notonaskharabic/NotoNaskhArabic%5Bwght%5D.ttf", {}),
    "NotoNastaliqUrdu": ("notonastaliqurdu/NotoNastaliqUrdu%5Bwght%5D.ttf", None),
    "FrankRuhlLibre": ("frankruhllibre/FrankRuhlLibre%5Bwght%5D.ttf", {"wght": (300, 700)}),
    "NotoSerifDevanagari": ("notoserifdevanagari/NotoSerifDevanagari%5Bwdth,wght%5D.ttf", {"wdth": 100, "wght": (300, 700)}),
}


def main():
    downloads = sys.argv[1]
    for name, (path, limits) in SOURCES.items():
        source = os.path.join(downloads, name + ".full.ttf")
        if not os.path.exists(source):
            urllib.request.urlretrieve(f"{BASE}/{path}", source)
        out = os.path.join(FONTS, name + "-Regular.ttf")
        if limits is None:
            shutil.copyfile(source, out)
            continue
        font = TTFont(source)
        # Digits, spaces and marks stay: a script's own rules join and space them.
        kept = [c for c in font.getBestCmap() if c < 0x41 or c in (0xA0, 0xAB, 0xBB) or c >= 0x300]
        subsetter = Subsetter(Options(layout_features=["*"], name_IDs=["*"], hinting=False, notdef_outline=True))
        subsetter.populate(unicodes=kept)
        subsetter.subset(font)
        if limits:
            font = instancer.instantiateVariableFont(font, limits)
        font.save(out)
        axes = [(a.axisTag, a.minValue, a.maxValue) for a in font["fvar"].axes]
        print(name, os.path.getsize(source), "->", os.path.getsize(out), axes, font["name"].getDebugName(0))


if __name__ == "__main__":
    main()
