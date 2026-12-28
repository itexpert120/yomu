"""Generates StackIcons.kt from Material Symbols Rounded SVGs (Apache-2.0).

Usage:
    python -I tools/stack-icons/generate_stack_icons.py <svg-dir> [--fetch]

--fetch downloads any missing SVG from fonts.gstatic.com into <svg-dir> (keep it outside the repo).
Only the viewBox and each path's `d` attribute are read from the SVGs; everything else is ignored.
To add an icon, append it to ICONS and rerun.
"""

import os
import re
import sys
import urllib.request

BASE = "https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded"
OUT = os.path.join(
    os.path.dirname(os.path.abspath(__file__)),
    "..", "..", "app", "src", "main", "java", "com", "itexpert120", "yomu",
    "core", "designsystem", "icons", "StackIcons.kt",
)

OUTLINED = "default"  # FILL 0, weight 400, grade 0, optical size 24
FILLED = "fill1"  # FILL 1, weight 400: the active nav item and the play/resume button
THIN = "wght300"  # FILL 0, weight 300: the large 48dp symbol of an empty state

# (StackIcons property, Material Symbols name, variant, autoMirror)
ICONS = [
    ("Add", "add", OUTLINED, False),
    ("ArrowBack", "arrow_back", OUTLINED, True),
    ("AutoStories", "auto_stories", OUTLINED, False),
    ("Book", "book", OUTLINED, False),
    ("Bookmark", "bookmark", OUTLINED, False),
    ("BookmarkFilled", "bookmark", FILLED, False),
    ("Bookmarks", "bookmarks", OUTLINED, False),
    ("Bedtime", "bedtime", OUTLINED, False),
    ("BrightnessAuto", "brightness_auto", OUTLINED, False),
    ("CallToAction", "call_to_action", OUTLINED, False),
    ("Check", "check", OUTLINED, False),
    ("CheckCircle", "check_circle", OUTLINED, False),
    ("Close", "close", OUTLINED, False),
    ("CloudDone", "cloud_done", OUTLINED, False),
    ("CloudOff", "cloud_off", OUTLINED, False),
    ("CloudSync", "cloud_sync", OUTLINED, False),
    ("ContentCopy", "content_copy", OUTLINED, False),
    ("ContentPaste", "content_paste", OUTLINED, False),
    ("DarkMode", "dark_mode", OUTLINED, False),
    ("Delete", "delete", OUTLINED, False),
    ("Description", "description", OUTLINED, False),
    ("Dns", "dns", OUTLINED, False),
    ("DoNotDisturbOn", "do_not_disturb_on", OUTLINED, False),
    ("DoneAll", "done_all", OUTLINED, False),
    ("Download", "download", OUTLINED, False),
    ("DragIndicator", "drag_indicator", OUTLINED, False),
    ("Edit", "edit", OUTLINED, False),
    ("Error", "error", OUTLINED, False),
    ("FormatAlignLeft", "format_align_left", OUTLINED, True),
    ("FastForwardFilled", "fast_forward", FILLED, True),
    ("FastRewindFilled", "fast_rewind", FILLED, True),
    ("Headphones", "headphones", OUTLINED, False),
    ("History", "history", OUTLINED, False),
    ("Home", "home", OUTLINED, False),
    ("HomeFilled", "home", FILLED, False),
    ("Image", "image", OUTLINED, False),
    ("ImportContacts", "import_contacts", OUTLINED, False),
    ("Info", "info", OUTLINED, False),
    ("Key", "key", OUTLINED, False),
    ("KeyboardArrowDown", "keyboard_arrow_down", OUTLINED, False),
    ("KeyboardArrowLeft", "keyboard_arrow_left", OUTLINED, True),
    ("KeyboardArrowRight", "keyboard_arrow_right", OUTLINED, True),
    ("KeyboardArrowUp", "keyboard_arrow_up", OUTLINED, False),
    ("LibraryAdd", "library_add", OUTLINED, False),
    ("LibraryBooks", "library_books", OUTLINED, True),
    ("LibraryBooksFilled", "library_books", FILLED, True),
    ("LightMode", "light_mode", OUTLINED, False),
    ("Lock", "lock", OUTLINED, False),
    ("MenuBook", "menu_book", OUTLINED, True),
    ("Monitoring", "monitoring", OUTLINED, False),
    ("MonitoringFilled", "monitoring", FILLED, False),
    ("MoreHoriz", "more_horiz", OUTLINED, False),
    ("MoreVert", "more_vert", OUTLINED, False),
    ("Notes", "notes", OUTLINED, True),
    ("Palette", "palette", OUTLINED, False),
    ("PauseCircle", "pause_circle", OUTLINED, False),
    ("PauseFilled", "pause", FILLED, False),
    ("PlayArrow", "play_arrow", OUTLINED, False),
    ("PlayArrowFilled", "play_arrow", FILLED, False),
    ("PlaylistAddCheck", "playlist_add_check", OUTLINED, True),
    ("QrCodeScanner", "qr_code_scanner", OUTLINED, False),
    ("Remove", "remove", OUTLINED, False),
    ("RemoveDone", "remove_done", OUTLINED, False),
    ("RestartAlt", "restart_alt", OUTLINED, False),
    ("Schedule", "schedule", OUTLINED, False),
    ("Search", "search", OUTLINED, False),
    ("Settings", "settings", OUTLINED, False),
    ("Share", "share", OUTLINED, False),
    ("SkipNextFilled", "skip_next", FILLED, False),
    ("SkipPreviousFilled", "skip_previous", FILLED, False),
    ("SwipeVertical", "swipe_vertical", OUTLINED, False),
    ("Sync", "sync", OUTLINED, False),
    ("SyncDisabled", "sync_disabled", OUTLINED, False),
    ("SystemUpdate", "system_update", OUTLINED, False),
    ("TextFields", "text_fields", OUTLINED, False),
    ("Toc", "toc", OUTLINED, True),
    ("TravelExplore", "travel_explore", OUTLINED, False),
    ("Tune", "tune", OUTLINED, False),
    ("VerticalAlignBottom", "vertical_align_bottom", OUTLINED, False),
    ("VolumeUp", "volume_up", OUTLINED, True),
]

VIEWBOX = "0 -960 960 960"
PATH_DATA = re.compile(r"^[MmLlHhVvCcSsQqTtAaZz0-9.,\-\s]+$")


def svg_file(svg_dir, name, variant):
    return os.path.join(svg_dir, f"{name}__{variant}.svg")


def fetch(svg_dir):
    os.makedirs(svg_dir, exist_ok=True)
    for _, name, variant, _ in ICONS:
        dest = svg_file(svg_dir, name, variant)
        if os.path.exists(dest):
            continue
        with urllib.request.urlopen(f"{BASE}/{name}/{variant}/24px.svg", timeout=30) as r:
            data = r.read()
        with open(dest, "wb") as f:
            f.write(data)


def read_paths(path):
    with open(path, encoding="utf-8") as f:
        svg = f.read()
    viewbox = re.search(r'viewBox="([^"]*)"', svg)
    if not viewbox or viewbox.group(1) != VIEWBOX:
        raise ValueError(f"{path}: unexpected viewBox")
    paths = re.findall(r'<path\b[^>]*\bd="([^"]*)"', svg)
    if not paths or any(not PATH_DATA.match(d) for d in paths):
        raise ValueError(f"{path}: missing or unexpected path data")
    return paths


def main():
    svg_dir = sys.argv[1]
    if "--fetch" in sys.argv[2:]:
        fetch(svg_dir)
    props = []
    for prop, name, variant, mirror in sorted(ICONS, key=lambda i: i[0]):
        args = ", ".join(f'"{d}"' for d in read_paths(svg_file(svg_dir, name, variant)))
        mirror_arg = ", autoMirror = true" if mirror else ""
        props.append(f'    val {prop}: ImageVector by lazy {{ symbol("{prop}", {args}{mirror_arg}) }}\n')
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write(HEADER)
        f.write("\n".join(props))
        f.write(FOOTER)


HEADER = """// Generated by tools/stack-icons/generate_stack_icons.py from Material Symbols (Apache-2.0). Do not edit.
package com.itexpert120.yomu.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/**
 * The app's icons: Material Symbols Rounded at weight 400 (optical size 24, grade 0), which sit with
 * the round buttons and medium-weight labels. `*Filled` are FILL 1, for the active navigation item
 * and a toggle's on-state. `*Thin` are weight 300, for the large symbol of an empty state.
 */
object StackIcons {
"""

FOOTER = """}

private fun symbol(name: String, vararg pathData: String, autoMirror: Boolean = false): ImageVector = ImageVector.Builder(
    name = "StackIcons.$name",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 960f,
    viewportHeight = 960f,
    autoMirror = autoMirror,
).apply {
    // Material Symbols draw in the viewBox 0 -960 960 960, so every y coordinate lies in -960..0.
    group(translationY = 960f) {
        pathData.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
    }
}.build()
"""

if __name__ == "__main__":
    main()
