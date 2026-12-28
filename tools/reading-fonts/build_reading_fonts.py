"""Builds the bundled Merriweather and Open Sans from Google Fonts' full variable files (SIL OFL 1.1).

Usage:
    python -I tools/reading-fonts/build_reading_fonts.py <download-dir>

Missing sources are fetched into <download-dir> (keep it outside the repo). Each is cut to the
characters the other bundled reading fonts cover, then its width and optical size are fixed and its
weight limited to what the reader uses. Cut first: limiting the axes of the whole file fails.
"""

import os
import sys
import urllib.request
from concurrent.futures import ProcessPoolExecutor

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

BASE = "https://raw.githubusercontent.com/google/fonts/main/ofl"
FONTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets", "fonts")
WEIGHTS = (300, 700)
SOURCES = {
    "Merriweather-Regular": ("merriweather/Merriweather%5Bopsz,wdth,wght%5D.ttf", {"opsz": 18, "wdth": 100, "wght": WEIGHTS}),
    "Merriweather-Italic": ("merriweather/Merriweather-Italic%5Bopsz,wdth,wght%5D.ttf", {"opsz": 18, "wdth": 100, "wght": WEIGHTS}),
    "OpenSans-Regular": ("opensans/OpenSans%5Bwdth,wght%5D.ttf", {"wdth": 100, "wght": WEIGHTS}),
    "OpenSans-Italic": ("opensans/OpenSans-Italic%5Bwdth,wght%5D.ttf", {"wdth": 100, "wght": WEIGHTS}),
}


# The subsetter's own list (kerning, ligatures, marks, local forms) and figure styles. Small capitals
# are left to the browser, as in the other fonts: Merriweather's kerning of them alone is 1 MB.
FEATURES = Options().layout_features + ["onum", "lnum", "pnum", "tnum"]


def build(name, path, limits, covered, downloads):
    source = os.path.join(downloads, name + ".full.ttf")
    if not os.path.exists(source):
        urllib.request.urlretrieve(f"{BASE}/{path}", source)
    font = TTFont(source)
    options = Options(layout_features=FEATURES, name_IDs=["*"], hinting=False, notdef_outline=True)
    subsetter = Subsetter(options)
    subsetter.populate(unicodes=covered)
    subsetter.subset(font)
    font = instancer.instantiateVariableFont(font, limits)
    out = os.path.join(FONTS, name + ".ttf")
    font.save(out)
    return f"{name} {os.path.getsize(source)} -> {os.path.getsize(out)}, {len(font.getBestCmap())} characters"


def main():
    downloads = sys.argv[1]
    covered = set()
    for file in os.listdir(FONTS):
        if file.endswith(".ttf") and file[:-4] not in SOURCES:
            covered |= set(TTFont(os.path.join(FONTS, file)).getBestCmap())
    with ProcessPoolExecutor() as pool:
        jobs = [pool.submit(build, name, *source, covered, downloads) for name, source in SOURCES.items()]
        for job in jobs:
            print(job.result())


if __name__ == "__main__":
    main()
