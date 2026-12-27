"""Fetches the bundled samples of the font page's "Good for books" fonts: just the letters of
FONT_SAMPLE (data/fonts/FontSamples.kt), as Google Fonts serves them. Run again after changing that
line or CURATED_GOOGLE_FONTS (core/model/Fonts.kt)."""
import pathlib, re, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

root = pathlib.Path(__file__).resolve().parents[2] / "app/src/main"
code = root / "java/com/itexpert120/yomu"
line = re.search(r'FONT_SAMPLE = "(.*)"', (code / "data/fonts/FontSamples.kt").read_text("utf8")).group(1)
families = re.findall(r'CuratedFont\("([^"]+)"', (code / "core/model/Fonts.kt").read_text("utf8"))
out = root / "assets/font-samples"
out.mkdir(exist_ok=True)


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "OpenReader (Android)"}), timeout=60).read()


query = "&".join("family=" + urllib.parse.quote_plus(f) for f in families) + "&text=" + urllib.parse.quote_plus(line)
css = get("https://fonts.googleapis.com/css2?" + query).decode()
faces = dict(re.findall(r"font-family: '([^']+)'.*?src: url\((https://[^)]+)\)", css, re.S))


def save(family):
    data = get(faces[family])
    (out / (re.sub(r"[^A-Za-z0-9]+", "_", family) + ".ttf")).write_bytes(data)
    return family, len(data)


with ThreadPoolExecutor(8) as pool:
    for family, size in pool.map(save, families):
        print(family, size)
