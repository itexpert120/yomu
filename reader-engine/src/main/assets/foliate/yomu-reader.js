// Open Reader's glue around foliate-js: the book is read file by file from the app (never as one
// big blob), styled from the app's reader settings, and every position is reported to Kotlin.
// Page turns are foliate's own (its finger-following swipe and slide).
//
// The page loads before the app knows which book (so it can be made ahead of a tap) and reports
// `shell-ready`; the app then calls yomuStart({ start, settings }). `start` is { cfi } | { href } |
// { index, fraction } | { index, progress } (see progressAnchor); `settings` is described at
// readerCSS. Later changes come through yomuApplySettings / yomuGoTo.
import './view.js'
import { EPUB } from './epub.js'
import { Overlayer } from './overlayer.js'
import { textWalker } from './text-walker.js'

const host = globalThis.YomuHost
const t0 = performance.now()
const report = (name, detail = {}) => {
    const payload = JSON.stringify({ ...detail, ms: Math.round(performance.now() - t0) })
    if (host) host.event(name, payload)
    else console.log(name, payload)
}

const params = new URLSearchParams(location.search)
let settings = {}

const bookUrl = name => '/book/' + name.split('/').map(encodeURIComponent).join('/')

const makeLoader = async () => {
    const sizes = await (await fetch('/book/.sizes')).json()
    // foliate decodes links with decodeURI, which leaves reserved characters escaped: a file named
    // "In short, my life.jpg" arrives as "In short%2C my life.jpg". Fall back to the fully decoded name.
    const entryName = name => {
        if (Object.hasOwn(sizes, name)) return name
        try {
            const decoded = decodeURIComponent(name)
            return Object.hasOwn(sizes, decoded) ? decoded : null
        } catch {
            return null
        }
    }
    const get = async name => {
        const entry = entryName(name)
        if (entry == null) return null
        const res = await fetch(bookUrl(entry))
        return res.ok ? res : null
    }
    return {
        loadText: async name => (await get(name))?.text() ?? null,
        loadBlob: async name => (await get(name))?.blob() ?? null,
        getSize: name => sizes[entryName(name) ?? name] ?? 0,
    }
}

const SYSTEM_COLORS = `
    html {
        color-scheme: light dark;
        --page: #FFFFFF;
        --ink: #16191C;
        --link: #2F5BB7;
    }
    @media (prefers-color-scheme: dark) {
        html {
            --page: #1A1E22;
            --ink: #EEF1F3;
            --link: #9DB8F0;
            background: var(--page) !important;
            color: var(--ink) !important;
        }
        body { background: none !important; color: inherit !important; }
        body * {
            color: inherit !important;
            background-color: transparent !important;
            border-color: currentColor !important;
        }
        a:any-link { color: var(--link) !important; }
    }
    html { background: var(--page); color: var(--ink); }
    a:any-link { color: var(--link); }
`

/**
 * A font file's absolute URL on this page's origin. The reading CSS goes into chapter documents,
 * which are blob: URLs: a path like "/assets/fonts/Lora-Regular.ttf" can't be resolved against
 * one, so the face failed to load and the text fell back to the default serif.
 */
const fontURL = src => new URL(src, location.href).href

/**
 * The page's CSS. foliate's rendering keeps the book's own layout; on top of it the reader's
 * settings force what the reader chose:
 *   colors { page, ink, link, dark } — forced over the book's (null: follow the system scheme)
 *   font { family, faces: [{ src, style }] } — forced family (null: the book's fonts)
 *   fontScale, lineHeight (null: fontLineHeight, the book may override), paragraphSpacing (em, null: book's)
 *   textWeight — the font's regular weight on this page. The book's CSS says "normal" for it, which
 *     epub.js turns into --yomu-weight as it loads, so bold text and headings stay as they are
 *   align: 'publisher' | 'start' | 'justify'
 */
// The reader's Left / Justify setting only swaps body text between left-aligned and justified:
// centred and right-aligned text (titles, "Chapter 1" labels, signatures) keeps the book's own
// alignment, and Auto leaves everything to the book. CSS can't do this — a rule on <p> beats the
// alignment it would inherit from a centred block — so it is applied per element after layout.
const ALIGNED = 'p, li, blockquote, dd'
const applyAlignment = doc => {
    if (!doc?.body) return
    for (const el of doc.querySelectorAll('[data-yomu-align]')) {
        el.style.removeProperty('text-align')
        el.removeAttribute('data-yomu-align')
    }
    const mode = settings.align
    if (mode !== 'start' && mode !== 'justify') return
    const view = doc.defaultView
    for (const el of doc.querySelectorAll(ALIGNED)) {
        const current = view.getComputedStyle(el).textAlign
        const swap = mode === 'start'
            ? current === 'justify'
            : current === 'start' || current === 'left'
        if (!swap) continue
        el.style.setProperty('text-align', mode === 'start' ? 'start' : 'justify', 'important')
        el.setAttribute('data-yomu-align', '')
    }
}
const applyAlignmentEverywhere = () => {
    for (const { doc } of view.renderer?.getContents() ?? []) applyAlignment(doc)
    for (const { doc } of previewContents()) applyAlignment(doc)
}

/**
 * Whether line art changes look on [s]'s page: always on a dark one (drawn light), and on a light
 * one that isn't white (a sepia page, where its white showed as a box: it's multiplied into the
 * page). On a white page it already looks as published, so nothing waits for it there.
 */
const pageTinted = s => !!s.colors && s.adaptPictures !== false
    && (s.colors.dark || !/^#?f{6}$/i.test(s.colors.page ?? ''))

/** What a page theme changes: colours, how pictures sit on them, and the text's weight. */
const colorCSS = s => {
    const c = s.colors
    const colors = c ? `
        html {
            color-scheme: ${c.dark ? 'dark' : 'light'};
            background: ${c.page} !important;
            color: ${c.ink} !important;
        }
        body { background: none !important; color: inherit !important; }
        body * {
            color: inherit !important;
            background-color: transparent !important;
            border-color: currentColor !important;
        }
        a:any-link { color: ${c.link} !important; }
    ` : SYSTEM_COLORS
    const weight = s.textWeight ?? 400
    return `
        ${colors}
        html { --yomu-weight: ${weight}; font-weight: ${weight}; }
        ${pageTinted(s) ? `
        img[data-yomu-pending], image[data-yomu-pending] { visibility: hidden !important; }` : `
        img[data-yomu-pending], image[data-yomu-pending] { visibility: visible !important; }`}
        ${c && s.adaptPictures !== false ? (c.dark ? `
        img[data-yomu-ink], image[data-yomu-ink] {
            filter: invert(1) hue-rotate(180deg) !important;
            mix-blend-mode: screen;
        }` : `
        img[data-yomu-ink], image[data-yomu-ink] { filter: none !important; mix-blend-mode: multiply; }`) : ''}
    `
}

// Letters the Latin reading fonts don't draw, each from a font made for them, whatever font is chosen:
// a bundled one here, or a downloaded one (Chinese, Japanese, Thai …: `font.scripts`), else the device's
// serif. The bundled are declared by the characters they are for, so a file is only fetched for a text
// that has some. A font the reader chose goes first. core/model/ScriptFont.kt is the app's side of this.
const ARABIC = 'U+0600-06FF, U+0750-077F, U+0870-08FF, U+200C-200E, U+FB50-FDFF, U+FE70-FEFF'
const SCRIPT_FONTS = [
    { family: 'Yomu Naskh', file: 'NotoNaskhArabic', weight: '400 700', size: '118%', range: ARABIC },
    { family: 'Yomu Hebrew', file: 'FrankRuhlLibre', weight: '300 700', size: '108%', range: 'U+0590-05FF, U+FB1D-FB4F' },
    { family: 'Yomu Devanagari', file: 'NotoSerifDevanagari', weight: '300 700', size: '100%', range: 'U+0900-097F, U+1CD0-1CFF, U+200C-200D, U+20B9, U+25CC, U+A8E0-A8FF' },
    { family: 'Yomu Greek', file: 'Literata', weight: '200 900', size: '100%', range: 'U+0370-03FF, U+1F00-1FFF', italic: true },
]
// The same letters as Arabic's, but written in Nastaliq.
const NASTALIQ = { family: 'Yomu Nastaliq', file: 'NotoNastaliqUrdu', weight: '400 700', size: '108%', range: ARABIC }
const NASTALIQ_LANGUAGES = 'ur, ks, pnb'
const CJK_LANGUAGES = 'zh, ja, ko'
const UPRIGHT_LANGUAGES = 'ur, ks, pnb, ar, fa, ps, sd, ug, ckb, he, yi, hi, mr, ne, sa, zh, ja, ko, th'
// Taller letters, and Nastaliq's lines that slope down, need more room between lines than Latin.
const SCRIPT_LINES = [
    [NASTALIQ_LANGUAGES, 1.55],
    ['ar, fa, ps, sd, ug, ckb', 1.16],
    ['hi, mr, ne, sa, bn, as, ta, te, kn, ml, gu, pa, si, th, lo, km, my', 1.12],
    [CJK_LANGUAGES, 1.14],
]

/** `:is(:lang(ur), :lang(ks))`; older WebViews take one language in a `:lang()`. */
const langs = list => `:is(${list.split(', ').map(l => `:lang(${l})`).join(', ')})`

const scriptFontCSS = s => {
    const downloaded = (s.font.scripts ?? []).map(f => ({ ...f, languages: f.languages.join(', ') }))
    const faces = [...SCRIPT_FONTS, NASTALIQ].flatMap(f => (f.italic ? ['Regular', 'Italic'] : ['Regular']).map(style => `
        @font-face { font-family: "${f.family}"; font-style: ${style === 'Italic' ? 'italic' : 'normal'}; font-weight: ${f.weight};
            src: url("${fontURL(`/assets/fonts/${f.file}-${style}.ttf`)}"); size-adjust: ${f.size}; unicode-range: ${f.range}; }`)).join('')
        + downloaded.map(f => `
        @font-face { font-family: "${f.family}"; src: url("${fontURL(f.src)}"); }`).join('')
    // Quotes, dashes and dots are drawn full width in Chinese and Japanese: there the reading font only sets Latin letters.
    const latin = s.font.faces.map(f => `
        @font-face { font-family: "Yomu Latin"; font-style: ${f.style ?? 'normal'}; font-weight: ${f.weight ?? 'normal'};
            src: url("${fontURL(f.src)}"); unicode-range: U+0020-024F; }`).join('')
    const own = `"${s.font.family}"`
    const scripts = SCRIPT_FONTS.map(f => `"${f.family}"`).join(', ')
    const text = (tag, families) => `
        body${tag}, body *${tag}:not(code):not(pre):not(kbd):not(samp):not(tt) { font-family: ${families}, serif !important; }`
    return faces + (s.font.installed ? '' : latin)
        + text('', `${own}, ${scripts}`)
        + text(langs(NASTALIQ_LANGUAGES), `${own}, "${NASTALIQ.family}", ${scripts}`)
        + (s.font.installed ? '' : text(langs(CJK_LANGUAGES), `"Yomu Latin", ${scripts}`))
        + downloaded.map(f => text(langs(f.languages),
            `${/^(zh|ja|ko)/.test(f.languages) && !s.font.installed ? '"Yomu Latin"' : own}, "${f.family}", ${scripts}`)).join('')
}

/** The font of the book's own language, fetched ahead as [preloadFonts] does the reading font. */
const preloadScriptFont = (s, language) => {
    const tag = language?.toLowerCase()
    if (!tag || !s.font) return null
    const bundled = [
        ['NotoNastaliqUrdu', NASTALIQ_LANGUAGES], ['NotoNaskhArabic', 'ar, fa, ps, sd, ug, ckb'],
        ['FrankRuhlLibre', 'he, yi'], ['NotoSerifDevanagari', 'hi, mr, ne, sa'],
    ].map(([file, languages]) => [`/assets/fonts/${file}-Regular.ttf`, languages.split(', ')])
    const src = [...bundled, ...(s.font.scripts ?? []).map(f => [f.src, f.languages])]
        .findLast(([, languages]) => languages.some(l => tag === l || tag.startsWith(l + '-')))?.[0]
    return src ? within(new FontFace('Yomu Script', `url("${fontURL(src)}")`).load().catch(() => null), 1500) : null
}

const readerCSS = s => {
    const faces = (s.font?.faces ?? []).map(f => `
        @font-face { font-family: "${s.font.family}"; font-style: ${f.style ?? 'normal'};
            font-weight: ${f.weight ?? 'normal'}; src: url("${fontURL(f.src)}"); }`).join('')
    const font = s.font ? scriptFontCSS(s) : ''
    const lineHeight = s.lineHeight ?? s.fontLineHeight ?? 1.5
    const lineImportant = s.lineHeight != null ? '!important' : ''
    const hyphens = s.align === 'start' ? 'manual' : 'auto'
    return `
        @namespace epub "http://www.idpf.org/2007/ops";
        ${faces}
        ${colorCSS(s)}
        html {
            font-size: ${16 * (s.fontScale ?? 1)}px !important;
            line-height: ${lineHeight} ${lineImportant};
            --yomu-bolder: 700;
            orphans: 2;
            widows: 2;
            hanging-punctuation: allow-end last;
        }
        /* A spread's first page left to the chapter before (see Paginator.lead). */
        html[data-yomu-lead]::before { content: '' !important; display: block !important; height: 1px; break-after: column; }
        ${font}
        /* The browser's own "bolder" only reaches 400 from a text weight under 350. */
        :where(b, strong) { font-weight: 700; }
        p, li, blockquote, dd {
            line-height: ${lineHeight} ${lineImportant};
            hyphens: ${hyphens};
        }
        ${SCRIPT_LINES.map(([languages, factor]) => `
        :is(html, p, li, blockquote, dd):where(${langs(languages)}) {
            line-height: ${(lineHeight * factor).toFixed(3)} ${lineImportant};
        }`).join('')}
        /* These scripts have no italic: the browser would only slant the letters. */
        :where(${langs(UPRIGHT_LANGUAGES)}) { font-synthesis-style: none; }
        ${s.paragraphSpacing != null ? `p { margin-top: 0 !important; margin-bottom: ${s.paragraphSpacing}em !important; }` : ''}
        [align="left"] { text-align: left; }
        [align="right"] { text-align: right; }
        [align="center"] { text-align: center; }
        [align="justify"] { text-align: justify; }
        h1, h2, h3, h4, h5, h6, hgroup { text-wrap: balance; }
        pre { white-space: pre-wrap !important; }
        img, svg image { -webkit-touch-callout: none; -webkit-user-drag: none; }
        aside[epub|type~="endnote"],
        aside[epub|type~="footnote"],
        aside[epub|type~="note"],
        aside[epub|type~="rearnote"] {
            display: none;
        }
    `
}

// foliate's space above and below the text. Paged, the app already keeps the page clear of its bars
// and the screen's safe area, so this is only breathing room (foliate's 48px default, on top of
// those insets, wasted a band at each end). Scrolled, it is the space before a chapter's first line
// and after its last.
const PAGED_MARGIN = '16px'
const SCROLLED_MARGIN = '48px'

// Two pages side by side (a spread, like an open book) when paged on a landscape page wide enough for
// two readable columns: at least 840 px and 44em of the reading size (two ~20em columns with their
// margins and gutter — 56em turned a tablet's spread off from about 140% type). Portrait, and phones
// held upright, read one page. `settings.spread` false turns it off.
const SPREAD_MIN_WIDTH = 840
const SPREAD_MIN_EMS = 44
// A spread's gutter and outer margins are wider than a single page's side margins.
const SPREAD_GAP_FACTOR = 1.8
const spreads = () => settings.flow !== 'scrolled' && settings.spread !== false
    && innerWidth > innerHeight
    && innerWidth >= Math.max(SPREAD_MIN_WIDTH, SPREAD_MIN_EMS * 16 * (settings.fontScale ?? 1))
const gapFor = spread => {
    const gap = settings.gap ?? '6%'
    return spread ? `${(parseFloat(gap) * SPREAD_GAP_FACTOR).toFixed(2)}%` : gap
}
// foliate caps a column at 720px. On a wide screen that cap, not the side gap, sets the margins, so
// the reader's Margins setting (1 = Auto) scales it too: wider margins, a narrower column.
const BASE_COLUMN_PX = 720
const MIN_COLUMN_PX = 280
const maxInlineSize = () => {
    const m = Math.max(0.25, settings.margins ?? 1)
    return `${Math.max(MIN_COLUMN_PX, Math.round(BASE_COLUMN_PX * Math.pow(m, -0.75)))}px`
}
// Set before foliate lays out: from a resize listener, which runs ahead of its resize observer.
// `max-inline-size` goes last: it is the one attribute that re-lays out the page (`gap` and
// `max-column-count` only set a variable), so it must see the new column count — set first, a spread
// turned on by a setting (no resize to lay it out again) stayed a single column.
const configureColumns = renderer => {
    const spread = spreads()
    // Laid out anew, a chapter begins on a spread's first page again.
    renderer.lead = 0
    renderer.setAttribute('gap', gapFor(spread))
    renderer.setAttribute('max-column-count', spread ? '2' : '1')
    renderer.setAttribute('max-inline-size', spreadInlineSize(spread))
}
// foliate shows as many columns as fit the text box at this width (capped by the count), so in a
// spread a column may be at most half the page: narrow margins (a wider column) otherwise left room
// for only one.
const spreadInlineSize = spread => {
    const size = maxInlineSize()
    return spread ? `${Math.min(parseFloat(size), Math.floor(innerWidth / 2))}px` : size
}
addEventListener('resize', () => {
    view.renderer?.holdPlace?.()
    if (view.renderer) configureColumns(view.renderer)
    dropPreviews()
})

const configure = renderer => {
    // A fixed-layout book (foliate's FixedLayout) has its pages as published: no flow, margins,
    // columns or reader styles to set.
    if (typeof renderer.setStyles !== 'function') {
        if (settings.animated === false) renderer.removeAttribute('animated')
        else renderer.setAttribute('animated', '')
        return
    }
    const scrolled = settings.flow === 'scrolled'
    renderer.setAttribute('flow', scrolled ? 'scrolled' : 'paginated')
    renderer.setAttribute('margin', scrolled ? SCROLLED_MARGIN : PAGED_MARGIN)
    configureColumns(renderer)
    applyTurnMode(renderer)
    renderer.setStyles(readerCSS(settings))
}

// --- Page curl ---
// With `pageTurn: "curl"` the app draws the turns (FoliatePageCurl.kt): it owns horizontal drags
// (foliate's swipe is off: `no-swipe`), taps in the outer thirds are reported to it (`tap`), and it
// has the page jump without any animation (yomuJump) under its curl, snapshotting the page before
// and after. Only horizontal, reflowable pages curl; anything else keeps foliate's slide.

// Set if the app finds it can't draw the curl here after all (yomuDisableCurl).
let curlUnavailable = false
const curlActive = () => !curlUnavailable && settings.pageTurn === 'curl' && settings.animated !== false && horizontalPages()
/** Whether turns slide here (foliate's own animation): not while the app curls them. */
const slides = () => settings.animated !== false && !curlActive()

let turnMode = null
const applyTurnMode = (renderer = view.renderer) => {
    if (!renderer) return
    const curl = !curlUnavailable && settings.pageTurn === 'curl' && settings.animated !== false && settings.flow !== 'scrolled' &&
        (renderer !== view.renderer || !view.renderer.getContents?.()?.length || horizontalPages())
    if (curl) {
        renderer.removeAttribute('animated')
        renderer.setAttribute('no-swipe', '')
    } else {
        renderer.removeAttribute('no-swipe')
        // foliate's slide, unless the system has animations off.
        if (settings.animated === false) renderer.removeAttribute('animated')
        else renderer.setAttribute('animated', '')
    }
    if (renderer !== view.renderer || !view.renderer.getContents?.()?.length) return
    const mode = {
        curl: curlActive(),
        columns: columns(),
        rtl: view.book?.dir === 'rtl',
        page: settings.colors?.page ?? '#ffffff',
        dark: settings.colors?.dark === true,
    }
    const key = JSON.stringify(mode)
    if (key === turnMode) return
    turnMode = key
    report('turn-mode', mode)
}

globalThis.yomuDisableCurl = () => {
    curlUnavailable = true
    applyTurnMode()
}

// foliate drops a turn asked for while one is still under way: a turn holds its lock until it is
// over and 100 ms more without animation (all of a section's load when it crosses), so a jump
// right after another (a drag let go back where it began, a swipe while the next section loads)
// silently did nothing, and the curl ended on the page it had left. Jumps wait their turn.
let lastJump = Promise.resolve()

/** Jumps one page [dir] (reading order) with no animation; reports `jumped` once it's on screen. */
globalThis.yomuJump = (dir, id) => {
    const run = lastJump.then(() => jumpOnce(dir, id))
    lastJump = run.catch(() => {})
    return run
}

const jumpOnce = async (dir, id) => {
    const r = view.renderer
    const edge = !r || !horizontalPages() ||
        (dir > 0 ? r.page >= r.pages - 2 && adjacentIndex(1) == null : r.page <= 1 && adjacentIndex(-1) == null)
    if (edge) return report('jumped', { id, moved: false })
    const moved = new Promise(resolve => {
        const on = () => {
            clearTimeout(timer)
            view.removeEventListener('relocate', on)
            resolve(true)
        }
        const timer = setTimeout(() => {
            view.removeEventListener('relocate', on)
            resolve(false)
        }, CROSSING_TIMEOUT_MS)
        view.addEventListener('relocate', on)
    })
    const turn = (dir > 0 ? view.next() : view.prev()).catch(() => {})
    const ok = await moved
    // At a section's end the first stop is foliate's blank padding page, which the preview already
    // covers (holdPreview); the app retakes its snapshot when the section itself settles. No frames
    // are waited for here: the app waits for the one that shows the page (postVisualStateCallback).
    report('jumped', { id, moved: ok })
    // The next jump goes once foliate takes turns again (a load that hangs doesn't hold it forever).
    await within(turn, CROSSING_TIMEOUT_MS)
}

/** How many pages show side by side: 2 in a spread, else 1. */
const columns = () => {
    const r = view.renderer
    return r && !r.scrolled ? Math.max(1, r.heads?.length ?? 1) : 1
}

const applyPageColor = () => {
    document.documentElement.style.background = settings.colors?.page ?? ''
}
applyPageColor()

const view = document.createElement('foliate-view')
document.body.append(view)

let firstPage = true
view.addEventListener('load', ({ detail: { doc, index } }) => {
    report('section-loaded', { index })
    if (params.has('csptest')) {
        // A book script, inline and from a blob: URL; the CSP must stop both.
        globalThis.__bookScripts = 0
        const inline = doc.createElement('script')
        inline.textContent = 'parent.__bookScripts++'
        doc.head.append(inline)
        const external = doc.createElement('script')
        external.src = URL.createObjectURL(new Blob(['parent.__bookScripts++'], { type: 'text/javascript' }))
        doc.head.append(external)
        setTimeout(() => report('csp-test', { bookScriptsRan: globalThis.__bookScripts }), 500)
    }
    listenForTaps(doc)
})

const listenForTaps = doc => {
    doc.addEventListener('click', e => {
        if (doc.getSelection()?.type === 'Range') return
        if (e.target.closest?.('a[href]')) return
        if (longPressed) {
            longPressed = false
            return
        }
        // A picture opens wherever it is: in a spread a right-hand page's pictures lie almost all in
        // the outer third, where a tap would otherwise turn the page and they could never be opened.
        // The chapter frame is wider than the screen and scrolled from outside, so use screen x.
        // Not on a fixed-layout page, which is often all picture: there a tap turns it.
        const image = view.isFixedLayout ? null : imageAt(e.target)
        if (image) openImage(image)
        else onPageTap(e.screenX)
    })
    listenForLongPresses(doc)
}

/**
 * A tap at [x] (CSS px from the page's left). Paged: the outer thirds turn the page (left and right
 * as the book reads, so a right-to-left book turns back on the right) and the middle is the app's
 * menu. Scrolled, or with tap turns off, any tap is the menu.
 */
// A fixed-layout book only pages, whatever the layout setting says.
const tapsTurn = () => (settings.flow !== 'scrolled' || view.isFixedLayout) && settings.tapTurns !== false
const onPageTap = x => {
    const paged = tapsTurn()
    // foliate's own click listener (which finds a tapped highlight) runs after the chapter's, so
    // decide once it has: a tap on a highlight is the highlight's.
    highlightTapped = false
    setTimeout(() => {
        if (highlightTapped) return
        const side = !paged ? 0 : x < innerWidth / 3 ? -1 : x > innerWidth * 2 / 3 ? 1 : 0
        if (side && curlActive()) {
            // The app curls it: left turns back in a left-to-right book, forward in a right-to-left one.
            report('tap', { dir: side * (view.book?.dir === 'rtl' ? -1 : 1) })
            return
        }
        if (paged && x < innerWidth / 3) view.goLeft()
        else if (paged && x > innerWidth * 2 / 3) view.goRight()
        else report('center-tap')
    })
}
// A tap beside the text (the page is wider than its column or spread) lands on this page, not the
// chapter's.
document.addEventListener('click', e => {
    if (!hasSelection()) onPageTap(e.clientX)
})

// Positions count only once the start position is on screen: before its chapter loads, foliate
// reports from its empty frame (one page, no progress).
let shown = false
let settledSeq = 0
view.addEventListener('relocate', ({ detail }) => {
    // A page only looked at under the progress bar isn't a position.
    if (!shown || scrub) return
    followCrossing(detail)
    reportLocation(detail)
    applyTurnMode()
    reportSettled()
})
/** Once painted, the app may snapshot the page (the one under a running curl). */
const reportSettled = () => {
    const seq = ++settledSeq
    requestAnimationFrame(() => requestAnimationFrame(() => {
        if (seq === settledSeq) report('settled', { seq })
    }))
}

// --- Paged: turning into the adjacent section ---
// foliate turns a page by sliding its columns; at a section's last (or first) page the turn slides
// on to the blank padding page past the text, then loads the next section in place. Loaded only
// then, it arrived a beat after the old page had gone, on a blank page.
//
// So the adjacent sections are laid out ahead in hidden paginators of their own (previews), with the
// reader's settings and the same box: the next one while the reader is on a section's last pages,
// the previous one (at its end) on its first pages. As the outgoing page slides away (foliate's
// slide, a tap's or the finger's) the preview follows it in from the same side, its place bound to
// the outgoing scroll position, so the two move as one turn. Once it covers the page, it stays there
// while foliate loads the same section underneath, and steps aside once that has laid out: being the
// same layout, nothing changes on screen. A turn that would cross before the preview is ready waits
// for it (up to PREVIEW_WAIT_MS), the outgoing page staying put; past that it falls back to sliding
// the section in once loaded. RTL books turn the other way; with animations off the turn is a cut
// straight to the preview.
//
// In a spread no page is left empty between two chapters: one that ends on a spread's first page has
// the next begin on the second. That next chapter is laid out with its first column empty (its
// `lead`), and whichever of the two foliate holds, the preview of the other lies over the empty half
// of the screen, clipped to it: the next one's first screen beside this one's last, or the previous
// one's last beside this one's first. A turn from there scrolls the preview along with the page
// until it covers the screen. A chapter that would fit on that one page keeps a spread of its own.

const TURN_MS = 300
// foliate's page-turn curve (easeOutQuad).
const EASE_TURN = 'cubic-bezier(0.25, 0.46, 0.45, 0.94)'
// A crossing that hasn't arrived by then (it failed, or went nowhere) puts the page back.
const CROSSING_TIMEOUT_MS = 2500
// How long a turn waits for the preview before crossing without it.
const PREVIEW_WAIT_MS = 1500
let crossing = null // { from, shift, timer }: the fallback crossing, without a preview
let lastSection = null

// The previews, by what they are for: the section after this one, the one before it, and `beyond`,
// the one before that, where the previous one is a single page already on screen beside this one.
//   { key, el, from, index, lead, facing, range, screen, ready, loading, holding, timer }
const previews = { next: null, prev: null, beyond: null }
const previewElements = {}
// Section index -> the lead it was last read with, so going back finds the same pages.
const leads = new Map()

const currentIndex = () => view.renderer?.getContents()?.[0]?.index
const horizontalPages = () => {
    const r = view.renderer
    return r && !r.scrolled && r.scrollProp === 'scrollLeft'
}

const livePreviews = () => Object.values(previews).filter(Boolean)
const heldPreview = () => livePreviews().find(p => p.holding)
const previewContents = () => livePreviews().flatMap(p => (p.ready && p.el.getContents()) || [])

/** Whether the section in [r] ends on a spread's first page, leaving the second to the next one. */
const endsOnFirstPage = r => columns() === 2 && r.lastFill > 0 && r.lastFill <= 0.5

/** Whether the section in [r] ends on the page this one leaves empty before its beginning. */
const endsBeside = r => view.renderer.lead === 1 && endsOnFirstPage(r)

/** The preview at rest beside this section's page: the next one's first page, or the previous one's last. */
const companion = () => {
    const r = view.renderer
    if (!horizontalPages() || !(r.pages > 2)) return null
    const p = r.page === r.pages - 2 && previews.next?.facing ? previews.next
        : r.page === 1 && previews.prev?.facing ? previews.prev : null
    return p?.ready && !p.holding && p.from === currentIndex() ? p : null
}
/** The sections on screen: foliate's own, and the one beside it. */
const shownContents = () => [...view.renderer?.getContents() ?? [], ...companion()?.el.getContents() ?? []]

const previewElement = key => {
    if (previewElements[key]) return previewElements[key]
    const el = document.createElement('foliate-paginator')
    el.className = 'yomu-preview'
    el.bookDir = view.book.dir
    el.sections = view.book.sections
    el.swipeTarget = view.renderer
    // As foliate's view does for its own renderer: the book's language and direction, unless set.
    el.addEventListener('load', ({ detail: { doc, index } }) => {
        doc.documentElement.lang ||= view.language?.canonical ?? ''
        if (!view.language?.isCJK) doc.documentElement.dir ||= view.language?.direction ?? ''
        applyAlignment(doc)
        for (const h of anchorTextHighlights(index, doc)) highlights.set(h.cfi, h)
        markPictures(doc, index)
        // Beside this chapter's last page it is read like any other.
        view.handleLinks(doc, index)
        listenForTaps(doc)
        doc.addEventListener('keydown', keepPagesStill)
    })
    // The section's highlights too, so none appears only once the reader's own page takes over.
    el.addEventListener('create-overlayer', ({ detail: { doc, index, attach } }) => {
        const overlayer = new Overlayer()
        attach(overlayer)
        for (const h of highlights.values()) if (h.index === index) drawOnPreview({ overlayer, doc }, h)
        drawSearchHits({ index, overlayer, doc })
        doc.addEventListener('click', e => {
            const [value] = overlayer.hitTest(e)
            if (value) onHighlightTap(value)
        })
    })
    el.addEventListener('relocate', ({ detail }) => {
        const p = previews[key]
        if (p?.el !== el) return
        p.range = detail.range
        // Laid out again (a font, a picture), foliate goes back to the page it opened at.
        if (p.ready && p.screen) el.scrubTo(p.screen * el.size)
    })
    // Above the reader's page, under the app's own overlays.
    view.after(el)
    configure(el)
    return previewElements[key] = el
}

const drawOnPreview = ({ overlayer, doc }, h) => {
    try {
        overlayer.add(h.cfi, view.resolveNavigation(h.cfi).anchor(doc), drawHighlight, { style: h.style, color: h.color, note: h.note })
    } catch {
        // One that doesn't resolve here is drawn once the page takes over.
    }
}

/** What preview [key] should hold for the page being read: { index, lead }, or null for nothing. */
const previewWanted = key => {
    const r = view.renderer
    if (key === 'next') {
        const index = adjacentIndex(1)
        return index == null ? null : { index, lead: endsOnFirstPage(r) ? 1 : 0 }
    }
    const { prev } = previews
    if (key === 'beyond' && !(prev?.ready && prev.facing && prev.el.pages <= 3)) return null
    const index = adjacentIndex(-1, key === 'beyond' ? prev.index : undefined)
    return index == null ? null : { index, lead: leads.get(index) ?? 0 }
}

/** Lays out the section preview [key] is for, if it isn't already. */
const preparePreview = key => {
    if (!horizontalPages() || heldPreview()) return null
    const from = currentIndex()
    const wanted = from == null ? null : previewWanted(key)
    if (!wanted) return null
    const old = previews[key]
    if (old && old.from === from && old.index === wanted.index && old.lead === wanted.lead) {
        // This chapter may have been come to again, by a turn that left its first page free.
        if (key === 'prev' && old.ready) old.facing = endsBeside(old.el)
        return old
    }
    const el = previewElement(key)
    const forward = key === 'next'
    const p = { key, el, from, forward, ...wanted, facing: false, ready: false, holding: false }
    if (old) hidePreview(old)
    previews[key] = p
    p.loading = (async () => {
        try {
            await old?.loading
            if (previews[key] !== p) return
            const anchor = forward ? 0 : 1
            await el.goTo({ index: p.index, anchor, lead: p.lead })
            const doc = el.getContents()?.[0]?.doc
            if (doc?.fonts) await within(doc.fonts.ready, 1500)
            // Its pictures marked before it can slide in (see markPictures).
            await within(picturesMarked(doc), PICTURES_BUDGET_MS * 3)
            await nextFrame()
            await nextFrame()
            if (previews[key] !== p) return
            if (forward && p.lead) {
                // On one page beside this one, a turn on would have nothing of it left to show.
                p.facing = el.pages - 2 >= 2
                if (!p.facing) {
                    await el.goTo({ index: p.index, anchor, lead: 0 })
                    await nextFrame()
                    if (previews[key] !== p) return
                }
            } else if (key === 'prev') {
                p.facing = endsBeside(el)
            }
            p.ready = true
            placePreviews()
            if (key === 'prev' && p.facing && view.renderer.page <= 2) preparePreview('beyond')
            if (companion() === p) {
                if (spoken) drawSpeech()
                if (shown && !scrub && view.lastLocation) reportLocation(view.lastLocation)
                reportSettled()
            }
        } catch (e) {
            report('error', { message: 'preview: ' + String(e?.stack ?? e) })
        }
    })()
    return p
}

/** Prepares what the next turn may cross into: near a section's end the next, near its start the previous. */
const prepareAdjacent = () => {
    const r = view.renderer
    if (!horizontalPages() || !(r.pages > 2)) return
    if (r.page >= r.pages - 3) preparePreview('next')
    if (r.page <= 2) {
        preparePreview('prev')
        preparePreview('beyond')
    }
}

const hidePreview = p => {
    p.el.style.visibility = 'hidden'
    p.el.style.transform = ''
    p.el.style.clipPath = ''
    p.el.classList.remove('facing')
}

/**
 * Shows [p] moved [x] px sideways, scrolled to [screen] (null: where it is), without the [clip] part
 * (0..1) of it that lies over the page's own text.
 */
const posePreview = (p, { x = 0, screen = null, clip = 0, side = 1, rest = false }) => {
    if (screen != null) {
        p.screen = screen
        p.el.scrubTo(screen * p.el.size)
    }
    const { style } = p.el
    style.transform = x ? `translateX(${x}px)` : ''
    style.clipPath = clip > 0 ? `inset(0 ${side > 0 ? 0 : clip * 100}% 0 ${side > 0 ? clip * 100 : 0}%)` : ''
    style.visibility = 'visible'
    p.el.classList.toggle('facing', rest)
}

/**
 * Keeps the previews in step with the page as it turns (a tap's slide, a swipe, a snap back): off
 * screen or beside the page while it is on text, over it once it is on the blank padding page.
 */
const placePreviews = () => {
    const r = view.renderer
    if (crossing || heldPreview()) return
    if (!horizontalPages()) return livePreviews().forEach(hidePreview)
    const size = r.size
    if (!(size > 0) || !(r.pages > 2)) return
    const from = currentIndex()
    const at = r.start / size
    for (const p of livePreviews()) {
        if (!p.ready) continue
        if (p.from !== from) {
            hidePreview(p)
            continue
        }
        // How far the turn past the section's last (or first) screen has gone, 0..1; negative before it.
        const past = p.forward ? at - (r.pages - 2) : 1 - at
        // The next page comes in from the right (from the left in a right-to-left book).
        const side = (p.forward ? 1 : -1) * (view.book?.dir === 'rtl' ? -1 : 1)
        if (!p.facing) {
            if (past <= 0.001) hidePreview(p)
            else if (past >= 0.999) return holdPreview(p, null)
            else posePreview(p, { x: side * (1 - past) * size })
            continue
        }
        const last = p.el.pages - 2
        const beside = p.forward ? 1 : last
        if (past <= -0.999) hidePreview(p)
        else if (past <= 0.001) {
            const rest = past > -0.001
            posePreview(p, { x: rest ? 0 : -side * past * size, screen: beside, clip: 0.5, side, rest })
        } else if (!p.forward && last <= 1) {
            // All of it is on screen already: it leaves with the page, and `beyond` comes in.
            if (past >= 0.999) hidePreview(p)
            else posePreview(p, { x: -side * past * size, screen: beside, clip: 0.5, side })
        } else if (past >= 0.999) return holdPreview(p, beside + (p.forward ? 1 : -1))
        else posePreview(p, { screen: beside + (p.forward ? past : -past), clip: Math.max(0, 0.5 - past), side })
    }
}

/** The turn has reached the padding page: the preview covers it until foliate has the section. */
const holdPreview = (p, screen) => {
    p.holding = true
    p.landing = screen == null ? null : { screen: p.forward ? screen : -2 }
    for (const other of livePreviews()) if (other !== p) hidePreview(other)
    posePreview(p, { screen })
    p.timer = setTimeout(() => {
        // The section never came: show the reader's page again.
        if (p.holding) releasePreview(p)
    }, CROSSING_TIMEOUT_MS)
}

const releasePreview = p => {
    clearTimeout(p.timer)
    p.holding = false
    hidePreview(p)
}

/** What foliate loads as a turn crosses (see Paginator.turnTarget): just what the preview shows. */
const turnTarget = dir => {
    const p = heldPreview()
    const anchor = dir < 0 ? 1 : 0
    if (p && p.forward === dir > 0) return { index: p.index, lead: p.forward && !p.facing ? 0 : p.lead, anchor: p.landing ?? anchor }
    const index = adjacentIndex(dir)
    return { index, lead: dir < 0 ? leads.get(index) ?? 0 : 0, anchor }
}

const followCrossing = detail => {
    const r = view.renderer
    const index = detail.section?.current
    if (horizontalPages()) leads.set(index, r.lead)
    placePreviews()
    const p = heldPreview()
    if (p) {
        // foliate has laid the section out where the preview shows it: swap once it has settled.
        if (index === p.index && r.page >= 1 && r.page <= r.pages - 2) {
            Promise.all([settled(), within(picturesOnPage(), PICTURES_BUDGET_MS)]).then(() => {
                if (!p.holding) return
                releasePreview(p)
                // Ready for a turn straight back.
                prepareAdjacent()
                placePreviews()
            })
        }
    } else if (crossing) {
        if (index !== crossing.from && r.page >= 1 && r.page <= r.pages - 2) finishCrossing(crossing)
    } else if (!r.scrolled && index === lastSection && r.pages > 2 && (r.page <= 0 || r.page >= r.pages - 1)) {
        beginCrossing(r.page > 0 ? 1 : -1, index)
    }
    lastSection = index
    if (!heldPreview() && !crossing) prepareAdjacent()
}

const beginCrossing = (dir, from) => {
    if (!slides()) return
    const shift = dir * (view.book?.dir === 'rtl' ? -1 : 1) * innerWidth
    const c = { from, shift }
    c.timer = setTimeout(() => {
        if (crossing !== c) return
        crossing = null
        view.style.transform = ''
    }, CROSSING_TIMEOUT_MS)
    crossing = c
    view.style.transform = `translateX(${shift}px)`
}

const finishCrossing = async c => {
    clearTimeout(c.timer)
    // Only the final layout slides in: fonts in, and foliate re-anchored.
    await settled()
    if (crossing !== c) return
    crossing = null
    view.style.transform = ''
    view.animate([{ transform: `translateX(${c.shift}px)` }, { transform: 'translateX(0)' }], { duration: TURN_MS, easing: EASE_TURN })
}

/** Waits (a while at most) for preview [key], which the turn from here would show. */
const awaitPreview = async key => {
    const p = preparePreview(key)
    if (!p || p.ready) return
    await within(p.loading, PREVIEW_WAIT_MS)
}

/**
 * Turns that would show an adjacent section wait for its preview first, so the incoming page can
 * follow the outgoing one: a tap or key at a section's last (or first) page or onto one that has the
 * other section beside it, and a swipe released past it.
 */
const guardTurns = renderer => {
    const forward = async () => {
        const { page, pages } = renderer
        if (page >= pages - 2 || (page === pages - 3 && endsOnFirstPage(renderer))) await awaitPreview('next')
    }
    const back = async () => {
        const { page, lead } = renderer
        if (page <= 1 || (page === 2 && lead)) await awaitPreview('prev')
        if (page <= 1 && lead) await awaitPreview('beyond')
    }
    const next = renderer.next.bind(renderer)
    const prev = renderer.prev.bind(renderer)
    const snap = renderer.snap.bind(renderer)
    renderer.next = async distance => {
        if (horizontalPages()) await forward()
        return next(distance)
    }
    renderer.prev = async distance => {
        if (horizontalPages()) await back()
        return prev(distance)
    }
    renderer.snap = async (vx, vy) => {
        if (horizontalPages() && renderer.pages > 2) {
            const size = renderer.size
            if (renderer.start > (renderer.pages - 2) * size + 1) await awaitPreview('next')
            else if (renderer.start < size - 1) await back()
        }
        return snap(vx, vy)
    }
}

const reportLocation = detail => {
    if (firstPage) {
        firstPage = false
        // Two frames: the first page has been laid out and painted.
        requestAnimationFrame(() => requestAnimationFrame(() => report('first-page')))
    }
    const r = view.renderer
    const scrolled = r.scrolled
    // Progress within the chapter, as foliate measures it: paged has a blank padding page (or
    // spread) at each end of a chapter, so text screens are 1 .. pages - 2.
    const textScreens = Math.max(1, r.pages - 2)
    const screen = Math.min(textScreens - 1, Math.max(0, r.page - 1))
    const fraction = scrolled
        ? (r.viewSize > 0 ? r.start / r.viewSize : 0)
        : (textScreens > 1 ? screen / (textScreens - 1) : 0)
    // How far through the scrollable range: 1 at the chapter's end (`fraction` measures the top of
    // the screen, so it never gets there).
    const scrollRange = r.viewSize - r.size
    const measured = scrolled ? (scrollRange > 1 ? r.start / scrollRange : 1) : fraction
    // Counted in pages, not screens: a spread shows two, and `page` is the last one in view, so
    // what's left is what's after this screen.
    const perScreen = columns()
    // The page left empty before the chapter isn't one of its own.
    const lead = scrolled ? 0 : r.lead ?? 0
    // The chapter on the spread's other page, when it isn't this one.
    const beside = scrolled ? null : companion()
    const neighbour = beside ? { index: beside.index, first: !beside.forward }
        : lead && screen === 0 ? { index: adjacentIndex(-1), first: true } : null
    report('relocate', {
        pageLabel: printedPages(detail, perScreen, beside),
        index: detail.section?.current,
        lastIndex: lastPageShown(detail.section?.current),
        fraction: Math.min(1, Math.max(0, fraction)),
        measured: Math.min(1, Math.max(0, measured)),
        total: detail.fraction,
        cfi: detail.cfi,
        page: screen * perScreen + perScreen - 1 - lead,
        pages: textScreens * perScreen - lead,
        columns: perScreen,
        // A chapter may end on a spread's first page, leaving the other one blank.
        neighbour,
        facing: perScreen > 1 && (screen < textScreens - 1 || r.lastFill > 0.5),
        scrolled,
        title: detail.tocItem?.label ?? null,
        // A section the contents don't list (a title page, the book's own contents page) by its
        // own heading, so it can still be named.
        heading: detail.tocItem?.label ? null : sectionHeading(detail.section?.current),
    })
}

/**
 * The printed page(s) on screen, from the book's page list: the page the screen starts on, and
 * across a spread the one it ends on too ("112–113"). Null when the book has no page list.
 */
/** Section [index], or the one beside it when a fixed-layout book shows both. */
const lastPageShown = index => {
    const r = view.renderer
    const next = view.book?.sections?.[index + 1]
    if (!r?.getSpreadOf || !next || innerWidth <= innerHeight) return index
    return r.getSpreadOf(next)?.index === r.getSpreadOf(view.book.sections[index])?.index ? index + 1 : index
}

/** Section [index]'s first heading, else its document title; null when it has neither. */
const sectionHeading = index => {
    const doc = view.renderer?.getContents()?.find(c => c.index === index)?.doc
    if (!doc) return null
    const text = el => el?.textContent?.replace(/\s+/g, ' ').trim()
    const heading = text(doc.querySelector('h1, h2, h3')) || text(doc.querySelector('title'))
    return heading ? heading.slice(0, 80) : null
}

const printedPages = (detail, perScreen, beside) => {
    const start = detail.pageItem?.label?.trim()
    if (!start) return null
    if (beside) {
        const other = beside.range && view.getProgressOf(beside.index, beside.range)?.pageItem?.label?.trim()
        if (!other || other === start) return start
        return beside.forward ? `${start}–${other}` : `${other}–${start}`
    }
    if (perScreen < 2 || !detail.range) return start
    try {
        const end = detail.range.cloneRange()
        end.collapse(false)
        const last = view.getProgressOf(detail.section?.current, end)?.pageItem?.label?.trim()
        return last && last !== start ? `${start}–${last}` : start
    } catch {
        return start
    }
}

/** The book's page list, flattened: [{ label, href }] (hrefs are paths inside the EPUB). */
const pageList = book => {
    const out = []
    const walk = items => {
        for (const item of items ?? []) {
            const label = item.label?.trim()
            if (label && item.href) out.push({ label, href: item.href })
            walk(item.subitems)
        }
    }
    walk(book.pageList)
    return out
}

// --- Selection and highlights ---

let highlightTapped = false
let highlights = new Map() // cfi -> { id, cfi, color, style, note }

const STYLES = new Set(['highlight', 'underline', 'squiggly', 'strikethrough'])
const SVG_NS = 'http://www.w3.org/2000/svg'
/**
 * Draws a highlight in its style (the Overlayer function of that name), with a small dot at the
 * end of its last line when it carries a note.
 */
const drawHighlight = (rects, { style, color, note }) => {
    const line = STYLES.has(style) && style !== 'highlight'
    const g = Overlayer[line ? style : 'highlight'](rects, line ? { color, width: 2.5 } : { color })
    const last = rects[rects.length - 1]
    if (!note || !last) return g
    const group = document.createElementNS(SVG_NS, 'g')
    const dot = document.createElementNS(SVG_NS, 'circle')
    dot.setAttribute('cx', last.right + 4)
    dot.setAttribute('cy', last.top + 3)
    dot.setAttribute('r', 3.5)
    dot.setAttribute('fill', color)
    dot.setAttribute('stroke', settings.colors?.ink ?? 'gray')
    dot.setAttribute('stroke-width', 1)
    group.append(g, dot)
    return group
}
const annotationOf = h => ({ value: h.cfi, color: h.color, style: h.style, note: !!h.note })
const sameLook = (a, b) => a.color === b.color && a.style === b.style && !!a.note === !!b.note

view.addEventListener('draw-annotation', ({ detail: { draw, annotation } }) => {
    draw(drawHighlight, { style: annotation.style, color: annotation.color, note: annotation.note })
})
view.addEventListener('show-annotation', ({ detail: { value } }) => onHighlightTap(value))
const onHighlightTap = value => {
    const highlight = highlights.get(value)
    if (!highlight) return
    highlightTapped = true
    report('highlight-tap', { id: highlight.id })
}
// A chapter's highlights are drawn when it loads (foliate draws only into loaded chapters).
view.addEventListener('create-overlay', ({ detail: { index } }) => {
    for (const h of highlights.values()) {
        if (h.index === index) view.addAnnotation(annotationOf(h)).catch(() => {})
    }
})

// Highlights made under the Readium engine carry their text instead of a CFI. Each is found by its
// text when its chapter loads, then drawn (and tapped) like any other, under the CFI found.
let textHighlights = [] // [{ id, index, text: { before, highlight, after }, color }]
const anchorTextHighlights = (index, doc) => textHighlights.flatMap(h => {
    if (h.index !== index) return []
    const range = findText(doc, h.text)
    return range ? [{ id: h.id, cfi: view.getCFI(index, range), color: h.color, style: h.style, note: h.note, index }] : []
})
// 'load' comes before the chapter's overlay is made (create-overlay), which then draws these.
view.addEventListener('load', ({ detail: { doc, index } }) => {
    for (const h of anchorTextHighlights(index, doc)) highlights.set(h.cfi, h)
    markPictures(doc, index)
})

// --- Pictures on dark pages ---
// Line art published black on white (ornaments, scene breaks, glyphs set in the text, a handwritten
// note) shows its white as a box on any page that isn't white: glaring on a dark theme, a pale
// rectangle on sepia. The app decides which pictures are line
// art (PictureTone.kt: colourless with light corners; a few lines small and marked or mostly
// two-tone, or bigger and nearly pure two-tone) from what the page measures of each one; line art
// is marked data-yomu-ink and the page's CSS takes it onto the page's own colour while "Adapt
// pictures to dark pages" is on: on a dark page inverted and screened (its black becomes the page),
// on a light one multiplied (its white becomes the page). Both blend against the page colour on
// `html`: everything between is transparent (readerCSS), so nothing isolates them. Illustrations, photos and anything in
// colour stay as published.
//
// Decisions are kept per picture file (its path in the EPUB, not the blob URL, which changes with
// every load), so a section's pictures are marked as it loads, before it's shown: a section seen
// before, or laid out ahead by the crossing preview, shows its ornaments inverted from its first
// frame. A picture not decided yet stays hidden until it is (it's measured at its own size, which
// for an ornament takes a moment), so it never shows un-inverted; the first page and a crossing
// wait PICTURES_BUDGET_MS for decisions before showing.

const SAMPLE_MAX = 256
const PENDING_MAX_MS = 3000
// Class or id words publishers use for decorations.
const DECORATION = /orn|sborn|scene|break|divider|decor|fleuron|dinkus|separator|music/i
const debugPictures = params.has('debug')
// Picture path in the EPUB -> whether it's line art (true / false), once decided.
const pathTones = new Map()
// Section index -> Promise of its pictures' paths, in document order.
const sectionPicturePaths = new Map()
// Section index -> those paths, once known (for marking synchronously).
const knownPicturePaths = new Map()

const adaptingPictures = () => pageTinted(settings)

/** The paths of section [index]'s pictures, in document order (from the section's own markup). */
const picturePathsOf = index => {
    let paths = sectionPicturePaths.get(index)
    if (!paths) {
        const section = view.book?.sections?.[index]
        paths = (async () => {
            const doc = await section.createDocument()
            return [...doc.querySelectorAll('img, image')].map(el => {
                const src = el.getAttribute('src') || el.getAttribute('href') || el.getAttributeNS(XLINK_NS, 'href')
                return src ? section.resolveHref(src) : null
            })
        })().catch(() => [])
        paths.then(list => knownPicturePaths.set(index, list))
        sectionPicturePaths.set(index, paths)
    }
    return paths
}

const markupHints = el => {
    let decoration = false, illustration = false
    for (let n = el, depth = 0; n?.nodeType === Node.ELEMENT_NODE && depth < 5; n = n.parentElement, depth++) {
        const names = `${n.getAttribute('class') ?? ''} ${n.id ?? ''}`
        const types = `${n.getAttributeNS(OPS, 'type') ?? ''} ${n.getAttribute('role') ?? ''}`
        if (/\b(cover|illustration|doc-cover)\b/i.test(types) || /cover/i.test(names)) illustration = true
        if (DECORATION.test(names) || /\b(presentation|decorative|separator)\b/i.test(types)) decoration = true
    }
    if (el.closest?.('figure')?.querySelector('figcaption')) illustration = true
    return {
        decorationHint: decoration,
        illustrationHint: illustration,
        emptyAlt: el.localName === 'img' && el.getAttribute('alt')?.trim() === '',
    }
}

const lineHeightAt = el => {
    const style = el.ownerDocument.defaultView.getComputedStyle(el.parentElement ?? el)
    return parseFloat(style.lineHeight) || (parseFloat(style.fontSize) || 16) * 1.5
}

/** Picture [el]'s pixels decoded, or null when they can't be (tried twice). */
const decodedPicture = async el => {
    const src = imageSource(el)
    if (!src) return null
    const img = el.localName === 'img' ? el : Object.assign(new Image(), { src })
    for (let attempt = 0; attempt < 2 && !(img.complete && img.naturalWidth); attempt++) {
        await img.decode().catch(() => nextFrame())
    }
    return img.naturalWidth && img.naturalHeight ? img : null
}

/** PictureTone's stats for picture [el] (see PictureTone.kt), or null when it can't be read. */
const pictureStats = async el => {
    const img = await decodedPicture(el)
    if (!img) return null
    const w = img.naturalWidth, h = img.naturalHeight
    // Small pictures at their own size: scaled down, their thin lines would blur into greys.
    const scale = Math.min(1, SAMPLE_MAX / Math.max(w, h))
    const cw = Math.max(1, Math.round(w * scale)), ch = Math.max(1, Math.round(h * scale))
    const canvas = document.createElement('canvas')
    canvas.width = cw
    canvas.height = ch
    const context = canvas.getContext('2d', { willReadFrequently: true })
    context.drawImage(img, 0, 0, cw, ch)
    const data = context.getImageData(0, 0, cw, ch).data
    const k = Math.max(2, Math.round(Math.min(cw, ch) * 0.12))
    let opaque = 0, chromaSum = 0, colorful = 0, dark = 0, light = 0, corner = 0, cornerLight = 0
    for (let y = 0, i = 0; y < ch; y++) {
        for (let x = 0; x < cw; x++, i += 4) {
            const r = data[i] / 255, g = data[i + 1] / 255, b = data[i + 2] / 255, a = data[i + 3] / 255
            const lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
            const chroma = Math.max(r, g, b) - Math.min(r, g, b)
            if ((x < k || x >= cw - k) && (y < k || y >= ch - k)) {
                corner++
                if (a < 0.5 || lum > 0.8) cornerLight++
            }
            if (a < 0.5) continue
            opaque++
            chromaSum += chroma
            if (chroma > 0.15) colorful++
            if (lum < 0.2) dark++
            else if (lum > 0.8) light++
        }
    }
    const rect = el.getBoundingClientRect()
    const line = lineHeightAt(el)
    return {
        opaque: opaque / (cw * ch),
        saturation: opaque ? chromaSum / opaque : 0,
        colorful: opaque ? colorful / opaque : 0,
        dark: opaque ? dark / opaque : 0,
        light: opaque ? light / opaque : 0,
        corners: corner ? cornerLight / corner : 0,
        naturalWidth: w,
        naturalHeight: h,
        renderedWidthLines: rect.width / line,
        renderedHeightLines: rect.height / line,
        ...markupHints(el),
    }
}

/** Decides picture [el] (at [path]); null when it couldn't be measured (try again next time). */
const decidePicture = async (el, path) => {
    const stats = await pictureStats(el)
    const ink = stats ? host?.pictureTone?.(JSON.stringify(stats)) === true : null
    if (debugPictures) console.debug('picture', path, ink, JSON.stringify(stats))
    if (ink != null && path) pathTones.set(path, ink)
    return ink
}

const showDecided = (el, ink) => {
    el.toggleAttribute('data-yomu-ink', ink === true)
    el.removeAttribute('data-yomu-pending')
}

// How long the first page, or a crossing, waits for pictures to be decided before showing anyway
// (what's still undecided then stays hidden until it is).
const PICTURES_BUDGET_MS = 100
// Document -> Promise, settled once its pictures are marked.
const docPictures = new WeakMap()
// Only a dark page waits: on a light one nothing is hidden or changed.
const picturesMarked = doc => (adaptingPictures() && doc && docPictures.get(doc)) || Promise.resolve()
const picturesOnPage = () => Promise.all((view.renderer?.getContents() ?? []).map(({ doc }) => picturesMarked(doc)))

/**
 * Marks section [index]'s pictures in [doc] (call it from the section's `load`, before it's shown):
 * the decided ones straight away; on a dark page the rest are hidden until measured and decided.
 * On a light page they're decided too, unhidden, so turning the page dark later is instant.
 */
const markPictures = (doc, index) => {
    if (settings.adaptPictures === false || !doc?.querySelectorAll) return Promise.resolve()
    const pictures = [...doc.querySelectorAll('img, svg image')]
    if (!pictures.length) return Promise.resolve()
    const hide = adaptingPictures()
    const paths = knownPicturePaths.get(index)
    const undecided = []
    pictures.forEach((el, i) => {
        const tone = paths ? pathTones.get(paths[i]) : undefined
        if (tone === undefined) {
            if (hide) el.setAttribute('data-yomu-pending', '')
            undecided.push([el, i])
        } else {
            showDecided(el, tone)
        }
    })
    if (!undecided.length) return Promise.resolve()
    // Never left hidden for good: what can't be decided shows as published.
    const timer = setTimeout(() => undecided.forEach(([el]) => el.removeAttribute('data-yomu-pending')), PENDING_MAX_MS)
    const work = picturePathsOf(index).then(async list => {
        // Measured once laid out (their size on the page counts).
        await nextFrame()
        await Promise.all(undecided.map(async ([el, i]) => {
            const path = list[i] ?? null
            const known = path ? pathTones.get(path) : undefined
            showDecided(el, known !== undefined ? known : await decidePicture(el, path))
        }))
        clearTimeout(timer)
    }).catch(() => {})
    docPictures.set(doc, work)
    return work
}

/**
 * Replaces the drawn highlights with [list]: [{ id, cfi, color, style, note }], or
 * [{ id, index, text, color, style, note }] for one positioned by its text. `style` names an
 * Overlayer drawing (highlight / underline / squiggly / strikethrough); `note` is true when it has one.
 */
globalThis.yomuSetHighlights = async list => {
    // Their chapters are resolved against the book, which may still be loading.
    await loadBook()
    textHighlights = list.filter(h => !h.cfi && h.text?.highlight)
    const next = new Map(list.filter(h => h.cfi).map(h => [h.cfi, h]))
    for (const { index, doc } of [...view.renderer?.getContents() ?? [], ...previewContents()]) {
        for (const h of anchorTextHighlights(index, doc)) next.set(h.cfi, h)
    }
    for (const cfi of highlights.keys()) {
        if (!next.has(cfi)) view.deleteAnnotation({ value: cfi }).catch(() => {})
    }
    for (const h of next.values()) {
        try {
            h.index = view.resolveNavigation(h.cfi)?.index
        } catch {
            h.index = null
        }
        const old = highlights.get(h.cfi)
        if (!old || !sameLook(old, h)) view.addAnnotation(annotationOf(h)).catch(() => {})
    }
    for (const content of previewContents()) {
        if (!content.overlayer) continue
        for (const cfi of highlights.keys()) content.overlayer.remove(cfi)
        for (const h of next.values()) if (h.index === content.index) drawOnPreview(content, h)
    }
    highlights = next
}

const textAround = (range, length = 40) => {
    const before = range.startContainer.nodeType === Node.TEXT_NODE
        ? range.startContainer.data.slice(Math.max(0, range.startOffset - length), range.startOffset) : ''
    const after = range.endContainer.nodeType === Node.TEXT_NODE
        ? range.endContainer.data.slice(range.endOffset, range.endOffset + length) : ''
    return { before, after }
}

const XML_NS = 'http://www.w3.org/XML/1998/namespace'
/**
 * The language of [node]: the nearest `lang` / `xml:lang` around it, else the book's, as a primary
 * subtag ("en" for "en-GB"). Null when neither says.
 */
const languageOf = node => {
    let tag = null
    for (let el = node?.nodeType === Node.ELEMENT_NODE ? node : node?.parentElement; el && !tag; el = el.parentElement) {
        tag = el.getAttribute('lang') || el.getAttributeNS(XML_NS, 'lang') || null
    }
    tag ??= view.language?.canonical ?? [view.book?.metadata?.language].flat()[0] ?? null
    if (!tag) return null
    try {
        return new Intl.Locale(tag).language
    } catch {
        return tag.split(/[-_]/)[0].toLowerCase() || null
    }
}

/** The current text selection: { index, cfi, text, before, after, language }, or null. */
globalThis.yomuSelection = () => {
    for (const { doc, index } of shownContents()) {
        const sel = doc.getSelection()
        if (!sel || sel.rangeCount === 0 || sel.isCollapsed) continue
        const range = sel.getRangeAt(0)
        return {
            index,
            cfi: view.getCFI(index, range),
            text: sel.toString(),
            language: languageOf(range.commonAncestorContainer),
            ...textAround(range),
        }
    }
    return null
}

/**
 * The position on screen in a form other layouts can find again: { index, cfi, before, highlight,
 * after } — the text at the top of the screen as it stands in the book (whitespace untouched), for
 * an engine that anchors on text rather than CFIs. Null before the book shows.
 */
globalThis.yomuPortable = () => {
    const location = view.lastLocation
    const range = location?.range
    if (!shown || !range || !location.cfi) return null
    const index = view.renderer?.getContents()?.[0]?.index
    const doc = range.startContainer.ownerDocument
    const visible = range.toString()
    const lead = visible.length - visible.trimStart().length
    const highlight = visible.slice(lead, lead + 80).trimEnd()
    if (!highlight || !doc?.body) return { index, cfi: location.cfi }
    const preceding = doc.createRange()
    preceding.setStart(doc.body, 0)
    preceding.setEnd(range.startContainer, range.startOffset)
    const before = (preceding.toString() + visible.slice(0, lead)).slice(-32)
    const after = visible.slice(lead + highlight.length, lead + highlight.length + 32)
    return { index, cfi: location.cfi, before, highlight, after }
}

/** Whether the page still shows a chapter: { shown, index, content }. */
globalThis.yomuAlive = () => {
    const contents = view.renderer?.getContents()?.[0]
    const body = contents?.doc?.body
    return {
        shown,
        index: contents?.index ?? -1,
        content: !!body && (!!body.textContent.trim() || !!body.querySelector('img, svg, image, video')),
    }
}

globalThis.yomuClearSelection = () => {
    for (const { doc } of shownContents()) doc.getSelection()?.removeAllRanges()
}

// --- Footnotes ---
// A tapped note reference shows the note (reported as `footnote` { html }) instead of jumping to
// it. Detection follows foliate's footnotes.js: marked up as a note reference, or a superscript
// link that isn't a back-link. When the note can't be extracted, the link is followed as usual.

const OPS = 'http://www.idpf.org/2007/ops'
const epubTypes = el => new Set(el?.getAttributeNS?.(OPS, 'type')?.split(/\s+/))
const roles = el => new Set(el?.getAttribute?.('role')?.split(/\s+/))
const isSuper = el => {
    if (!el?.matches) return false
    if (el.matches('sup')) return true
    const align = el.ownerDocument.defaultView?.getComputedStyle(el).verticalAlign ?? ''
    return align === 'super' || align === 'top' || align === 'text-top' || /^\d/.test(align)
}
const isNoteReference = a => {
    const types = epubTypes(a)
    const r = roles(a)
    if (['noteref', 'biblioref', 'glossref'].some(t => types.has(t))) return true
    if (['doc-noteref', 'doc-biblioref', 'doc-glossref'].some(t => r.has(t))) return true
    if (types.has('backlink') || r.has('doc-backlink')) return false
    return isSuper(a) || (a.children.length === 1 && isSuper(a.children[0])) || isSuper(a.parentElement)
}
const isBacklink = a => epubTypes(a).has('backlink') || roles(a).has('doc-backlink')
const INLINE = 'a, span, sup, sub, em, strong, i, b, small, big'
// Longer than this, the "note" is more likely a chapter than a footnote.
const MAX_NOTE_LENGTH = 4000

/** The HTML of the note [href] points at, or null. */
const noteContent = async href => {
    const book = await loadBook()
    const target = book.resolveHref(href)
    if (!target || target.index < 0 || !book.sections[target.index]?.createDocument) return null
    const doc = await book.sections[target.index].createDocument()
    let el = target.anchor(doc)
    if (el?.nodeType !== Node.ELEMENT_NODE) return null
    // The id is often on an inline label inside the note: take the block around it.
    while (el.matches(INLINE) && el.parentElement && el.parentElement !== doc.body) el = el.parentElement
    if (el === doc.body || el === doc.documentElement) return null
    const note = el.cloneNode(true)
    for (const link of note.querySelectorAll('a[href]')) if (isBacklink(link)) link.remove()
    const text = note.textContent.trim()
    if (!text || text.length > MAX_NOTE_LENGTH) return null
    return note.matches('li, aside, dd') ? note.innerHTML.trim() : note.outerHTML
}

const IMAGE_FILE = /\.(jpe?g|png|gif|webp|svg|avif|bmp)$/i
view.addEventListener('link', e => {
    const { a, href } = e.detail
    // A picture linked to its full-size file opens in the viewer, not as a page of its own.
    const image = a.querySelector?.('img, image')
    if (image && IMAGE_FILE.test(href?.split('#')[0] ?? '')) {
        e.preventDefault()
        openImage(image)
        return
    }
    if (!href?.includes('#') || !isNoteReference(a)) {
        // foliate follows it: the app keeps where the reader was, to offer the way back.
        report('link-jump')
        return
    }
    e.preventDefault()
    const follow = () => {
        report('link-jump')
        view.goTo(href)
    }
    noteContent(href)
        .then(html => html ? report('footnote', { html }) : follow())
        .catch(follow)
})

// --- Images ---
// A tap on a picture (where a tap isn't a page turn) or a long press on it anywhere opens it in the
// app's viewer: its bytes go over as `image` { data (base64), type, description }. Other formats
// (SVG, say) go as PNG, drawn at up to twice their size, so the viewer and the gallery get a bitmap.

const XLINK_NS = 'http://www.w3.org/1999/xlink'
const LONG_PRESS_MS = 450
const LONG_PRESS_SLOP = 10
const MAX_IMAGE_BYTES = 24 * 1024 * 1024
const MAX_RASTER = 4096

const imageAt = el => {
    const image = el?.closest?.('img, image')
    if (image) return image
    return el?.closest?.('svg')?.querySelector?.('image') ?? null
}
const imageSource = el => el.localName === 'img'
    ? (el.currentSrc || el.src)
    : (el.href?.baseVal || el.getAttribute('href') || el.getAttributeNS(XLINK_NS, 'href'))

const rasterize = async src => {
    const img = new Image()
    img.src = src
    await img.decode()
    const scale = Math.min(2, MAX_RASTER / Math.max(1, img.naturalWidth, img.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round((img.naturalWidth || 512) * scale))
    canvas.height = Math.max(1, Math.round((img.naturalHeight || 512) * scale))
    canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height)
    return new Promise(resolve => canvas.toBlob(resolve, 'image/png'))
}

const base64 = bytes => {
    let binary = ''
    for (let i = 0; i < bytes.length; i += 0x8000) {
        binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000))
    }
    return btoa(binary)
}

let openingImage = false
const openImage = async el => {
    if (openingImage) return
    const src = imageSource(el)
    if (!src) return
    openingImage = true
    try {
        let blob = await (await fetch(src)).blob()
        if (!/^image\/(jpeg|png|gif|webp)$/.test(blob.type)) blob = await rasterize(src)
        if (!blob || blob.size > MAX_IMAGE_BYTES) return
        const description = (el.getAttribute('alt') || el.getAttribute('title')
            || el.closest('figure')?.querySelector('figcaption')?.textContent || '').trim()
        report('image', {
            data: base64(new Uint8Array(await blob.arrayBuffer())),
            type: blob.type,
            description: description || null,
        })
    } catch (e) {
        report('error', { message: 'image: ' + String(e?.stack ?? e) })
    } finally {
        openingImage = false
    }
}

// Set by a long press that opened a picture, so the click that follows it does nothing.
let longPressed = false
const listenForLongPresses = doc => {
    let timer = 0
    let start = null
    const cancel = () => {
        clearTimeout(timer)
        start = null
    }
    doc.addEventListener('touchstart', e => {
        cancel()
        longPressed = false
        const image = e.touches.length === 1 ? imageAt(e.target) : null
        if (!image) return
        start = { x: e.touches[0].screenX, y: e.touches[0].screenY }
        timer = setTimeout(() => {
            start = null
            longPressed = true
            openImage(image)
        }, LONG_PRESS_MS)
    }, { passive: true })
    doc.addEventListener('touchmove', e => {
        const t = e.touches[0]
        if (start && t && Math.hypot(t.screenX - start.x, t.screenY - start.y) > LONG_PRESS_SLOP) cancel()
    }, { passive: true })
    doc.addEventListener('touchend', cancel, { passive: true })
    doc.addEventListener('touchcancel', cancel, { passive: true })
    // No system menu (or drag) for a held picture: the viewer has Save and Share.
    doc.addEventListener('contextmenu', e => {
        if (imageAt(e.target)) e.preventDefault()
    })
}

// --- In-book search ---
// foliate's own search opens every chapter with a locale-aware segmenter and is far too slow for a
// long book. The app scans the chapter files first (SearchText.kt) and passes only the chapters that
// can match; here they're matched with the same folding: no case, no diacritics, one space for any
// run of whitespace.

const foldChar = ch => ch.normalize('NFD').replace(/[\p{M}\p{Cf}]/gu, '').toLowerCase()

/** strs folded into one string, with each folded unit's source: string index, offset, length. */
const fold = strs => {
    const parts = []
    const node = [], offset = [], length = []
    let space = false
    const push = (text, n, i, len) => {
        parts.push(text)
        for (let k = 0; k < text.length; k++) {
            node.push(n)
            offset.push(i)
            length.push(len)
        }
    }
    strs.forEach((s, n) => {
        for (let i = 0; i < s.length;) {
            const code = s.codePointAt(i)
            const len = code > 0xFFFF ? 2 : 1
            if (code < 128) {
                if (code === 32 || (code >= 9 && code <= 13)) {
                    if (!space) push(' ', n, i, len)
                    space = true
                } else {
                    push(code >= 65 && code <= 90 ? String.fromCharCode(code + 32) : s[i], n, i, len)
                    space = false
                }
            } else {
                const ch = s.slice(i, i + len)
                if (/\s/u.test(ch)) {
                    if (!space) push(' ', n, i, len)
                    space = true
                } else {
                    const folded = foldChar(ch)
                    if (folded) {
                        push(folded, n, i, len)
                        space = false
                    }
                }
            }
            i += len
        }
    })
    return { text: parts.join(''), node, offset, length }
}

const EXCERPT = 50
const squash = s => s.replace(/\s+/g, ' ')
// Whole words of the context around a match, at most EXCERPT characters.
const excerptBefore = s => {
    const text = squash(s).trimStart()
    return text.length <= EXCERPT ? text : '…' + text.slice(-EXCERPT).replace(/^\S*\s/, '')
}
const excerptAfter = s => {
    const text = squash(s).trimEnd()
    return text.length <= EXCERPT ? text : text.slice(0, EXCERPT).replace(/\s\S*$/, '') + '…'
}

const BLOCK = new Set(['p', 'div', 'li', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'td', 'th', 'tr', 'dt', 'dd',
    'blockquote', 'section', 'article', 'aside', 'header', 'footer', 'nav', 'pre', 'figcaption', 'body'])
const blockOf = node => {
    let el = node.parentElement
    while (el && !BLOCK.has(el.localName)) el = el.parentElement
    return el
}

/** Up to [max] matches of [needle] (folded) in [doc], section [index]. */
const searchDocument = (doc, index, needle, max) => {
    const hits = []
    const matches = textWalker(doc, function* (strs, makeRange) {
        const { text, node, offset, length } = fold(strs)
        const range = (a, b) => makeRange(node[a], offset[a], node[b], offset[b] + length[b])
        // The context shown with a hit breaks lines between blocks (matching doesn't: like the
        // app's scan, it reads the text nodes back to back).
        let context = null
        const starts = []
        const contextOf = () => {
            const parts = []
            let total = 0, lastBlock
            strs.forEach((s, n) => {
                const block = blockOf(makeRange(n, 0, n, 0).startContainer)
                if (n > 0 && block !== lastBlock) {
                    parts.push('\n')
                    total++
                }
                lastBlock = block
                starts.push(total)
                parts.push(s)
                total += s.length
            })
            return parts.join('')
        }
        for (let at = text.indexOf(needle); at > -1; at = text.indexOf(needle, at + needle.length)) {
            const last = at + needle.length - 1
            const hitRange = range(at, last)
            context ??= contextOf()
            const start = starts[node[at]] + offset[at]
            const end = starts[node[last]] + offset[last] + length[last]
            yield {
                range: hitRange,
                progression: text.length ? at / text.length : 0,
                before: excerptBefore(context.slice(Math.max(0, start - EXCERPT * 3), start)),
                match: context.slice(start, end),
                after: excerptAfter(context.slice(end, end + EXCERPT * 3)),
            }
        }
    })
    for (const { range, ...hit } of matches) {
        hits.push({
            ...hit,
            index,
            cfi: view.getCFI(index, range),
            title: view.getProgressOf(index, range)?.tocItem?.label ?? null,
        })
        if (hits.length >= max) break
    }
    return hits
}

let searchToken = 0

/**
 * Searches chapters [sections] (in order) for [query], reporting `search-hits` { id, hits } per
 * chapter with matches and `search-done` { id } at the end, after [limit] hits, or once cancelled.
 */
globalThis.yomuSearch = async ({ id, query, sections, limit }) => {
    const token = ++searchToken
    const needle = fold([query]).text.trim()
    let found = 0
    try {
        const book = await loadBook()
        for (const index of needle ? sections : []) {
            if (token !== searchToken || found >= limit) break
            const section = book.sections[index]
            if (!section?.createDocument) continue
            const doc = await section.createDocument()
            if (token !== searchToken) break
            const hits = searchDocument(doc, index, needle, limit - found)
            found += hits.length
            if (hits.length) report('search-hits', { id, hits })
        }
    } catch (e) {
        report('error', { message: 'search: ' + String(e?.stack ?? e) })
    }
    report('search-done', { id })
}

globalThis.yomuCancelSearch = () => {
    searchToken++
}

// Search hits are underlined in whichever chapter is on screen. Keyed with foliate's search prefix,
// so a tap on one isn't reported as a tap on an annotation.
const SEARCH_KEY = 'foliate-search:'
const SEARCH_COLOR = '#E7C75B'
let searchHits = new Map() // section index -> [cfi]

const drawSearchHits = ({ index, overlayer, doc }) => {
    if (!overlayer || !doc) return
    for (const cfi of searchHits.get(index) ?? []) {
        try {
            const range = view.resolveNavigation(cfi).anchor(doc)
            overlayer.add(SEARCH_KEY + cfi, range, Overlayer.underline, { color: SEARCH_COLOR, width: 3 })
        } catch {
            // A hit that no longer resolves is simply not drawn.
        }
    }
}

/** Underlines [cfis] (replacing the previous set; [] clears them). */
globalThis.yomuSetSearchHits = cfis => {
    for (const { index, overlayer } of [...view.renderer?.getContents() ?? [], ...previewContents()]) {
        for (const cfi of searchHits.get(index) ?? []) overlayer?.remove(SEARCH_KEY + cfi)
    }
    searchHits = new Map()
    for (const cfi of cfis) {
        let index
        try {
            index = view.resolveNavigation(cfi)?.index
        } catch {
            continue
        }
        if (index == null) continue
        if (!searchHits.has(index)) searchHits.set(index, [])
        searchHits.get(index).push(cfi)
    }
    for (const content of [...view.renderer?.getContents() ?? [], ...previewContents()]) drawSearchHits(content)
}

// The overlay is attached right after this event, so draw once it is.
view.addEventListener('create-overlay', ({ detail: { index } }) => Promise.resolve().then(() => {
    for (const content of view.renderer?.getContents() ?? []) {
        if (content.index === index) drawSearchHits(content)
    }
}))

// --- Read aloud ---
// The app's player asks for a section's sentences (`yomuReadAloudSection`), speaks them, and says
// which one and which word it is at (`yomuReadAloudMark`). Sentences come from the section's own
// document, not the one on screen, so reading runs on into chapters that aren't shown; a CFI takes
// a sentence or word from there to the page.
const SPEECH_MAX = 1000
const SPEECH_KEY = SEARCH_KEY + 'spoken-'
const SPEECH_SKIP = 'script, style, rt, rp, template, [hidden], [aria-hidden="true"]'
// A full stop after one of these doesn't end the sentence (the segmenter thinks it does).
const SPEECH_ABBREVIATION = /(?:^|[\s("'“‘])(?:Mr|Mrs|Ms|Dr|St|Prof|Rev|Hon|Capt|Col|Gen|Lt|Sgt|Sr|Jr|vs|M|Mme|Mlle|[A-HJ-Z])\.\s*$/u

/** Splits [text] into [from, to] sentences of at most SPEECH_MAX, without the space around them. */
const speechSentences = (text, lang) => {
    let segmenter
    try {
        segmenter = new Intl.Segmenter(lang || undefined, { granularity: 'sentence' })
    } catch {
        segmenter = new Intl.Segmenter(undefined, { granularity: 'sentence' })
    }
    const whole = []
    for (const { index, segment } of segmenter.segment(text)) {
        const last = whole.at(-1)
        if (last && SPEECH_ABBREVIATION.test(text.slice(last[0], last[1]))) last[1] = index + segment.length
        else whole.push([index, index + segment.length])
    }
    const parts = []
    for (let [from, to] of whole) {
        while (to - from > SPEECH_MAX) {
            const head = text.slice(from, from + SPEECH_MAX)
            const clause = Math.max(...[...head.matchAll(/[,;:，、；：—]\s?/gu)].map(m => m.index + m[0].length), 0)
            const cut = clause > SPEECH_MAX / 4 ? clause : head.lastIndexOf(' ') + 1 || SPEECH_MAX
            parts.push([from, from + cut])
            from += cut
        }
        parts.push([from, to])
    }
    return parts
        .map(([from, to]) => {
            while (from < to && text[from] === ' ') from++
            while (to > from && text[to - 1] === ' ') to--
            return [from, to]
        })
        .filter(([from, to]) => /[\p{L}\p{N}]/u.test(text.slice(from, to)))
}

/**
 * The sentences of [doc], in order: { text, lang, at, nodes, offsets, from }, where character i of
 * `text` stands at `offsets[from + i]` in `nodes[from + i]`, and `at` is how many characters of the
 * section come before it. Note references aren't read.
 */
const speechSegments = doc => {
    const segments = []
    let block = null, text = '', nodes = [], offsets = [], total = 0
    const flush = () => {
        if (text.trim()) {
            const el = nodes[0].parentElement
            const lang = (el.closest('[lang]')?.getAttribute('lang') || el.closest('*|*[*|lang]')?.getAttributeNS(XML_NS, 'lang') || '').trim() || null
            for (const [from, to] of speechSentences(text, lang ?? view.language?.canonical)) {
                segments.push({ text: text.slice(from, to), lang, at: total + from, nodes, offsets, from })
            }
            total += text.length
        }
        text = ''
        nodes = []
        offsets = []
    }
    const walker = doc.createTreeWalker(doc.body, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT | NodeFilter.SHOW_CDATA_SECTION, node =>
        node.nodeType === Node.ELEMENT_NODE && (node.matches(SPEECH_SKIP) || (node.localName === 'a' && isNoteReference(node)))
            ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT)
    const parts = []
    const push = (ch, node, offset) => {
        parts.push(ch)
        nodes.push(node)
        offsets.push(offset)
    }
    let space = true
    const end = () => {
        text = parts.join('')
        parts.length = 0
        space = true
        flush()
    }
    for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        if (node.nodeType === Node.ELEMENT_NODE) {
            // A line break without a space around it still parts two words.
            if (node.localName === 'br' && !space) {
                push(' ', nodes.at(-1), offsets.at(-1))
                space = true
            }
            continue
        }
        const own = blockOf(node)
        if (own !== block) {
            end()
            block = own
        }
        const s = node.data
        for (let i = 0; i < s.length; i++) {
            const ch = s[i]
            if (ch === '\u00AD') continue
            const blank = /\s/.test(ch)
            if (blank && space) continue
            push(blank ? ' ' : ch, node, i)
            space = blank
        }
    }
    end()
    return { segments, total }
}

/** Characters [a, b) of [segment], as a range in its own document. */
const speechRange = (segment, a = 0, b = segment.text.length) => {
    const { nodes, offsets, from } = segment
    const last = from + Math.max(a, b - 1)
    const range = nodes[from + a].ownerDocument.createRange()
    range.setStart(nodes[from + a], offsets[from + a])
    range.setEnd(nodes[last], offsets[last] + 1)
    return range
}

const speechSections = new Map() // section index -> Promise of { index, segments, total }
const speechSection = index => {
    let section = speechSections.get(index)
    if (!section) {
        section = loadBook()
            .then(book => book.sections[index].createDocument())
            .then(doc => ({ index, ...speechSegments(doc) }))
        section.then(done => section.done = done, () => speechSections.delete(index))
        speechSections.set(index, section)
        // The one being read, the next one and a step back.
        while (speechSections.size > 4) speechSections.delete(speechSections.keys().next().value)
    }
    return section
}

/** Where to start in [section]: at the sentence holding [cfi], or the first to begin on the page on screen. */
const speechStart = ({ segments, index }, cfi) => {
    const place = cfi ?? view.lastLocation?.cfi
    if (!segments.length || !place) return 0
    try {
        const doc = segments[0].nodes[0].ownerDocument
        const target = view.resolveNavigation(place)
        if (target?.index !== index) return 0
        const point = target.anchor(doc)
        const page = point instanceof Range ? point : doc.createRange()
        if (page !== point) page.selectNode(point)
        const found = segments.findIndex(s => speechRange(s).comparePoint(page.startContainer, page.startOffset) < 1)
        if (found < 0) return segments.length - 1
        const next = segments[found + 1]
        const begunBefore = speechRange(segments[found]).comparePoint(page.startContainer, page.startOffset) === 0 &&
            speechRange(segments[found]).compareBoundaryPoints(Range.START_TO_START, page) < 0
        const nextShows = next && speechRange(next).comparePoint(page.endContainer, page.endOffset) >= 0
        return !cfi && begunBefore && nextShows ? found + 1 : found
    } catch {
        return 0
    }
}

/**
 * Reports `read-aloud` { request, section } with a section's sentences: the one at [cfi] (or on
 * screen), or with [from], the one [dir] of it in reading order. `section` is null past the book's ends.
 */
globalThis.yomuReadAloudSection = async ({ request, cfi, from, dir }) => {
    try {
        const { sections } = await loadBook()
        let index = from
        if (dir) {
            do index += dir
            while (sections[index]?.linear === 'no')
        } else {
            index = (cfi ? view.resolveNavigation(cfi)?.index : null) ?? view.lastLocation?.section?.current ?? 0
        }
        if (!sections[index]) return report('read-aloud', { request, section: null })
        const section = await speechSection(index)
        const { segments, total } = section
        const start = dir ? 0 : speechStart(section, cfi)
        report('read-aloud', {
            request,
            section: {
                index,
                start,
                lang: view.language?.canonical ?? null,
                title: segments.length ? view.getProgressOf(index, speechRange(segments[start]))?.tocItem?.label?.trim() ?? null : null,
                segments: segments.map((s, n) => ({ id: `${index}:${n}`, text: s.text, lang: s.lang, fraction: total ? s.at / total : 0 })),
            },
        })
    } catch (e) {
        report('error', { message: 'read aloud: ' + String(e?.stack ?? e) })
        report('read-aloud', { request, failed: true })
    }
}

const speechSegment = id => {
    const [index, n] = id.split(':').map(Number)
    return { index, find: section => section?.segments[n] }
}

/** Where sentence [id] is, { index, cfi, fraction }, for a position kept while the page isn't shown. */
globalThis.yomuReadAloudPlace = id => {
    const { index, find } = speechSegment(id)
    const section = speechSections.get(index)?.done
    const segment = find(section)
    if (!segment) return null
    const start = speechRange(segment, 0, 1)
    start.collapse(true)
    return { index, cfi: view.getCFI(index, start), fraction: section.total ? segment.at / section.total : 0 }
}

// What is being spoken: { id, index, sentence, word, at } (CFIs), or null.
let spoken = null
// Off once the reader turns away to look at something else, until the words are on screen again.
let speechFollows = true
let speechMoving = 0

const drawSpeech = () => {
    for (const { index, overlayer, doc } of [...view.renderer?.getContents() ?? [], ...previewContents()]) {
        if (!overlayer) continue
        for (const [part, alpha] of [['sentence', '55'], ['word', '88']]) {
            const cfi = spoken?.index === index ? spoken[part] : null
            const key = SPEECH_KEY + part
            if (!cfi) {
                overlayer.remove(key)
                continue
            }
            try {
                overlayer.add(key, view.resolveNavigation(cfi).anchor(doc), Overlayer.highlight, { color: (settings.colors?.ink ?? '#808080') + alpha })
            } catch {
                overlayer.remove(key)
            }
        }
    }
}
view.addEventListener('create-overlay', () => Promise.resolve().then(() => spoken && drawSpeech()))

/** The word being spoken in the chapter on screen, and the text on screen; null when either isn't there. */
const speechOnPage = () => {
    const beside = companion()
    const content = shownContents().find(c => c.index === spoken?.index)
    const page = content && content.index === beside?.index ? beside.range : view.lastLocation?.range
    if (!content || !page) return null
    try {
        const word = view.resolveNavigation(spoken.at).anchor(content.doc)
        return page.startContainer.ownerDocument === content.doc ? { word, page } : null
    } catch {
        return null
    }
}
const speechShows = () => {
    // A fixed-layout page is a section of its own.
    if (view.book?.rendition?.layout === 'pre-paginated') {
        const at = view.lastLocation?.section?.current
        return spoken?.index >= at && spoken?.index <= lastPageShown(at)
    }
    const on = speechOnPage()
    return !!on && on.page.compareBoundaryPoints(Range.START_TO_START, on.word) <= 0 &&
        on.page.compareBoundaryPoints(Range.START_TO_END, on.word) > 0
}

/** Whether the words have only just run off the page's end, so turning it shows them. */
const speechIsNextPage = () => {
    if (isScrolled()) return false
    const on = speechOnPage()
    if (!on) {
        const r = view.renderer
        return spoken.index === adjacentIndex(1) && r.page >= r.pages - 2 && Number(spoken.id.split(':')[1]) === 0
    }
    if (on.page.compareBoundaryPoints(Range.START_TO_END, on.word) > 0) return false
    const between = on.page.cloneRange()
    between.collapse(false)
    between.setEnd(on.word.startContainer, on.word.startOffset)
    return between.toString().length < 200
}

const followSpeech = still => {
    if (!spoken || !shown || scrub || continuing || hasSelection()) return
    if (speechShows()) {
        speechFollows = true
        return
    }
    if (!speechFollows || performance.now() < speechMoving) return
    // Long enough for a chapter to load; the page's own report ends it sooner.
    speechMoving = performance.now() + 1500
    if (!still && speechIsNextPage()) globalThis.yomuTurn('next')
    else goTo({ cfi: spoken.at }).catch(() => {})
}

/** The page moved, by [reason]: a turn of the reader's own away from the words stops following them. */
const onSpeechRelocate = reason => {
    if (!spoken || scrub) return
    if (performance.now() < speechMoving) speechMoving = 0
    else if (['page', 'snap', 'scroll'].includes(reason)) speechFollows = speechShows()
}
const leaveSpeech = () => {
    speechMoving = 0
    speechFollows = false
}

let speechToken = 0
/**
 * Marks sentence [id] and its characters [start, end) (-1: no word) as being spoken, and keeps them
 * on screen: turned to as a page turn, or simply gone to when [still]. [follow] brings the page back
 * from wherever the reader went.
 */
globalThis.yomuReadAloudMark = async ({ id, start, end, follow, still }) => {
    const token = ++speechToken
    const { index, find } = speechSegment(id)
    const segment = find(await speechSection(index).catch(() => null))
    if (!segment || token !== speechToken) return
    const cfi = (a, b) => view.getCFI(index, speechRange(segment, a, b))
    segment.cfi ??= cfi()
    const word = start >= 0 && end > start ? cfi(start, Math.min(end, segment.text.length)) : null
    spoken = { id, index, sentence: segment.cfi, word, at: word ?? cfi(0, 1) }
    if (follow) speechFollows = true
    drawSpeech()
    followSpeech(still)
}

globalThis.yomuReadAloudClear = () => {
    speechToken++
    spoken = null
    speechFollows = true
    speechMoving = 0
    drawSpeech()
}

// --- Scrolled flow: continuing into the adjacent chapter, and the scrollbar ---
// Each chapter scrolls on its own. Pulling on past either end drags the chapter with the finger,
// against a growing resistance, and a badge with an arrow grows in the gap it leaves, filling once
// letting go will continue. Letting go short of that springs the chapter back. Letting go past it
// carries the chapter on out the way it was pulled, and the adjacent chapter arrives from the same
// side (rising into place going forward, settling down going back). The page navigates itself and
// reports `continue` { index, forward } first, so the app counts the chapter as read through.

// CSS px of finger travel past the edge; well beyond a scrolling flick's overshoot.
const PULL = 140
// The chapter follows the finger less and less, approaching this many px beyond the system bar (or
// cutout) at that edge: that much travel opens a gap there before any of it is clear of the bar.
const PULL_TRAVEL = 200
const pullOffset = (distance, inset) => PULL_TRAVEL * (1 - Math.exp(-distance / PULL_TRAVEL))
    + inset * Math.min(1, distance / PULL)
// The badge's size (CSS px) and the space it keeps from the text.
const BADGE = 48
const BADGE_MARGIN = 8
// Leaving: how much further the chapter goes; arriving: how far the next one travels into place
// (the reader's chapter reveal travels the same 40).
const EXIT_TRAVEL = 64
const ENTER_TRAVEL = 40
// The Material 3 motion curves: emphasized accelerate to leave, emphasized decelerate to arrive,
// and a decelerating spring-like curve to settle back.
const EASE_EXIT = 'cubic-bezier(0.3, 0, 0.8, 0.15)'
const EASE_ENTER = 'cubic-bezier(0.05, 0.7, 0.1, 1)'
const EASE_SETTLE = 'cubic-bezier(0.2, 0, 0, 1)'

// The part of the page under the system bars or a display cutout, in CSS px (set by the app;
// `env(safe-area-inset-*)` is 0 in an Android WebView).
let safeArea = { top: 0, bottom: 0 }
globalThis.yomuSetSafeArea = area => {
    safeArea = { top: Math.max(0, area?.top ?? 0), bottom: Math.max(0, area?.bottom ?? 0) }
}

const isScrolled = () => settings.flow === 'scrolled' && view.renderer?.scrolled
const adjacentIndex = (dir, current = currentIndex()) => {
    const sections = view.book?.sections ?? []
    if (current == null) return null
    for (let i = current + dir; i >= 0 && i < sections.length; i += dir) {
        if (sections[i]?.linear !== 'no') return i
    }
    return null
}
const atEdge = dir => {
    const r = view.renderer
    return dir > 0 ? r.viewSize - r.end <= 2 : r.start <= 1
}
const hasSelection = () => shownContents()
    .some(({ doc }) => doc.getSelection()?.type === 'Range')

const SVG = 'http://www.w3.org/2000/svg'
const pullHint = document.createElement('div')
pullHint.id = 'yomu-pull'
const pullArrow = document.createElementNS(SVG, 'svg')
pullArrow.setAttribute('viewBox', '0 0 24 24')
const pullArrowPath = document.createElementNS(SVG, 'path')
pullArrowPath.setAttribute('d', 'M12 19V5M5 12l7-7 7 7')
pullArrow.append(pullArrowPath)
pullHint.append(pullArrow)
document.body.append(pullHint)

const pull = { active: false, dir: 0, from: 0, last: 0, distance: 0 }
// True from letting go past the threshold until the next chapter has arrived.
let continuing = false

// Where the chapter is drawn: moved by a pull, and by the move into the next chapter.
const pose = { y: 0, opacity: 1 }
let poseMotion = null
const poseStyle = ({ y, opacity }) => ({ transform: `translateY(${y}px)`, opacity: String(opacity) })
const setPose = next => {
    poseMotion?.cancel()
    poseMotion = null
    Object.assign(pose, next)
    view.style.transform = pose.y ? `translateY(${pose.y}px)` : ''
    view.style.opacity = pose.opacity === 1 ? '' : String(pose.opacity)
}
/** Animates the chapter to [next] (and leaves it there); instant with animations off. */
const animatePose = async (next, duration, easing) => {
    const from = { ...pose }
    setPose(next)
    if (settings.animated === false) return
    const motion = poseMotion = view.animate([poseStyle(from), poseStyle(pose)], { duration, easing })
    try {
        await motion.finished
    } catch {
        // Replaced by a newer pose.
    }
}

const showPull = () => {
    const progress = Math.min(1, pull.distance / PULL)
    const armed = pull.distance >= PULL
    const ink = settings.colors?.ink ?? 'gray'
    const scale = 0.6 + 0.4 * progress
    // Placed in the gap the chapter leaves at the edge it's pulled from (measured from that edge):
    // centred in the part clear of the system bar and cutout once that is big enough, else as far
    // from the edge as the gap allows. Never over the text.
    const inset = pull.dir > 0 ? safeArea.bottom : safeArea.top
    const gap = Math.abs(pose.y)
    const half = BADGE / 2 * scale
    const center = gap - inset >= 2 * (half + BADGE_MARGIN)
        ? (inset + gap) / 2
        : Math.max(gap / 2, gap - half - BADGE_MARGIN)
    pullHint.className = pull.dir > 0 ? 'next' : 'prev'
    pullHint.style.top = pull.dir > 0 ? 'auto' : `${center - BADGE / 2}px`
    pullHint.style.bottom = pull.dir > 0 ? `${center - BADGE / 2}px` : 'auto'
    pullHint.style.transition = 'none'
    pullHint.style.opacity = String(progress)
    pullHint.style.scale = String(scale)
    pullHint.style.color = armed ? (settings.colors?.page ?? 'white') : ink
    pullHint.style.background = armed ? ink : `color-mix(in srgb, ${ink} 16%, transparent)`
}
const hidePull = () => {
    pullHint.style.transition = ''
    pullHint.style.opacity = '0'
}
const settleBack = () => {
    hidePull()
    if (pose.y) animatePose({ y: 0, opacity: 1 }, 350, EASE_SETTLE)
}

const onPullStart = e => {
    pull.active = !continuing && isScrolled() && e.touches.length === 1
    pull.dir = 0
    pull.distance = 0
    pull.last = e.touches[0]?.screenY ?? 0
}
const onPullMove = e => {
    if (!pull.active) return
    if (e.touches.length > 1) {
        pull.active = false
        pull.dir = 0
        settleBack()
        return
    }
    const y = e.touches[0].screenY
    const dy = y - pull.last
    pull.last = y
    if (!pull.dir) {
        // Finger moving up reads on (forward), down reads back.
        const dir = dy < 0 ? 1 : dy > 0 ? -1 : 0
        if (dir && atEdge(dir) && adjacentIndex(dir) != null && !hasSelection()) {
            pull.dir = dir
            pull.from = y
        }
        return
    }
    // The chapter is being dragged, not scrolled.
    if (e.cancelable) e.preventDefault()
    pull.distance = Math.max(0, (pull.from - y) * pull.dir)
    setPose({ y: -pull.dir * pullOffset(pull.distance, pull.dir > 0 ? safeArea.bottom : safeArea.top), opacity: 1 })
    if (pull.distance === 0) {
        // Pulled back to where it started: scrolling again, not continuing.
        pull.dir = 0
        hidePull()
        return
    }
    showPull()
}
const onPullEnd = () => {
    if (!pull.active) return
    pull.active = false
    const dir = pull.dir
    const index = dir && pull.distance >= PULL ? adjacentIndex(dir) : null
    pull.dir = 0
    if (index != null) continueInto(index, dir)
    else settleBack()
}
// The system took the gesture (say, a back swipe): never continue.
const onPullCancel = () => {
    if (!pull.active) return
    pull.active = false
    pull.dir = 0
    settleBack()
}

/** Carries on out of this chapter (the way it was pulled) and brings in section [index]. */
const continueInto = async (index, dir) => {
    continuing = true
    hidePull()
    report('continue', { index, forward: dir > 0 })
    try {
        await animatePose({ y: pose.y - dir * EXIT_TRAVEL, opacity: 0 }, 150, EASE_EXIT)
        await view.renderer.goTo({ index, anchor: dir > 0 ? 0 : 1 })
        await settled()
        setPose({ y: dir * ENTER_TRAVEL, opacity: 0 })
        await animatePose({ y: 0, opacity: 1 }, 450, EASE_ENTER)
    } catch (e) {
        report('error', { message: 'continue: ' + String(e?.stack ?? e) })
    } finally {
        setPose({ y: 0, opacity: 1 })
        continuing = false
    }
}

/**
 * A page turn by a hardware key: [where] is `next` / `prev` (reading order) or `left` / `right`,
 * which a right-to-left book swaps. Turns as a tap would; a scrolling page moves by just under a
 * screen, then on into the adjacent chapter as a pull past its end does.
 */
globalThis.yomuTurn = where => {
    const r = view.renderer
    if (!r || continuing || hasSelection()) return
    const rtl = view.book?.dir === 'rtl'
    const dir = where === 'next' || where === (rtl ? 'left' : 'right') ? 1 : -1
    if (isScrolled()) {
        if (atEdge(dir)) {
            const index = adjacentIndex(dir)
            if (index != null) continueInto(index, dir)
            return
        }
        // The last lines stay in view, clear of the bars and cutout, to read on from.
        const visible = r.size - safeArea.top - safeArea.bottom
        const step = Math.max(r.size / 2, visible - Math.max(48, visible * 0.08))
        if (dir > 0) r.next(Math.min(step, r.viewSize - r.end))
        else r.prev(Math.min(step, r.start))
        return
    }
    if (curlActive()) report('tap', { dir, key: true })
    else if (dir > 0) view.next()
    else view.prev()
}
// The app turns pages by key (yomuTurn). A key it leaves to the page mustn't scroll a paged
// chapter's columns natively.
const PAGE_KEYS = new Set([' ', 'PageUp', 'PageDown', 'ArrowLeft', 'ArrowRight'])
const keepPagesStill = e => {
    if (PAGE_KEYS.has(e.key) && horizontalPages() && !hasSelection() && !e.target.closest?.('input, textarea, select, audio, video')) e.preventDefault()
}
document.addEventListener('keydown', keepPagesStill)
view.addEventListener('load', ({ detail: { doc } }) => doc.addEventListener('keydown', keepPagesStill))

const listenForPulls = target => {
    target.addEventListener('touchstart', onPullStart, { passive: true })
    // Not passive: while the chapter is dragged, the page mustn't scroll as well.
    target.addEventListener('touchmove', onPullMove, { passive: false })
    target.addEventListener('touchend', onPullEnd, { passive: true })
    target.addEventListener('touchcancel', onPullCancel, { passive: true })
}
// Below a short chapter the touches land on this page rather than the chapter's.
listenForPulls(document)
view.addEventListener('load', ({ detail: { doc } }) => listenForPulls(doc))
view.addEventListener('load', ({ detail: { doc } }) => applyAlignment(doc))

// The chapter scrolls inside foliate's (closed) shadow root, out of reach of the WebView's own
// scrollbar, so the page draws one: shown while scrolling, faded out shortly after.
const scrollbar = document.createElement('div')
scrollbar.id = 'yomu-scrollbar'
document.body.append(scrollbar)
let scrollbarTimer = 0
const showScrollbar = () => {
    const r = view.renderer
    if (!isScrolled() || settings.showScrollbar === false || !(r.viewSize > r.size + 1)) {
        scrollbar.style.opacity = '0'
        return
    }
    const track = innerHeight
    const height = Math.max(32, track * r.size / r.viewSize)
    const top = (track - height) * Math.min(1, r.start / (r.viewSize - r.size))
    scrollbar.style.height = `${height}px`
    scrollbar.style.transform = `translateY(${top}px)`
    scrollbar.style.background = settings.colors?.ink ?? 'gray'
    scrollbar.style.opacity = '0.4'
    clearTimeout(scrollbarTimer)
    scrollbarTimer = setTimeout(() => scrollbar.style.opacity = '0', 900)
}

const COLOR_KEYS = new Set(['colors', 'textWeight'])
const onlyColorsDiffer = (a, b) => typeof view.renderer?.setColors === 'function' && !!b.colors
    && [...new Set([...Object.keys(a), ...Object.keys(b)])]
        .every(key => COLOR_KEYS.has(key) || JSON.stringify(a[key]) === JSON.stringify(b[key]))

// The room the app paints around the page fades for as long (PageColorFade).
const FADE_MS = 160
let lastColors = 0
/** A page theme: nothing is laid out again (but for a weight of its own), and the preview keeps up. */
const applyColors = next => {
    settings = next
    view.renderer.holdPlace?.()
    // A colour being picked arrives many times a second, and is followed as it is.
    const fades = performance.now() - lastColors > 300 && !matchMedia('(prefers-reduced-motion: reduce)').matches
    lastColors = performance.now()
    const over = property => fades ? `${property} ${FADE_MS}ms linear` : 'none'
    document.documentElement.style.transition = over('background-color')
    applyPageColor()
    const css = `${colorCSS(settings)}
        html { transition: ${fades ? `${over('background-color')}, ${over('color')}` : 'none'} !important; }
        a:any-link { transition: ${over('color')} !important; }`
    for (const renderer of [view.renderer, ...Object.values(previewElements)]) {
        if (typeof renderer?.setColors !== 'function') continue
        renderer.setColors(css, readerCSS(settings), settings.colors.page, over('background-color'))
        for (const { doc, index } of renderer.getContents?.() ?? []) markPictures(doc, index)
    }
}

globalThis.yomuApplySettings = async next => {
    if (onlyColorsDiffer(settings, next)) return applyColors(next)
    // A new reading font is loaded first, so the restyle lands with it; otherwise (an alignment, a
    // size) it all lands in this task, in one frame.
    const newFont = JSON.stringify(next.font) !== JSON.stringify(settings.font)
    if (newFont) await preloadFonts(next)
    const apply = () => {
        settings = next
        view.renderer?.holdPlace?.()
        applyPageColor()
        if (view.renderer) configure(view.renderer)
        applyAlignmentEverywhere()
        dropPreviews()
        prepareAdjacent()
        // Turned dark (or adapting turned on): mark what's already on the page.
        for (const { doc, index } of view.renderer?.getContents() ?? []) markPictures(doc, index)
    }
    if (newFont) crossfade(apply)
    else apply()
}

let fading = 0
/**
 * Makes [change] with the text out of sight, then fades it in over the page's colour. (A view
 * transition did this until Android's WebView was seen drawing its picture of the old page upside down.)
 */
const crossfade = async change => {
    const turn = ++fading
    view.style.transition = 'none'
    view.style.opacity = '0'
    change()
    // The chapter lays out again as its own copy of the font arrives.
    const doc = view.renderer?.getContents()?.[0]?.doc
    if (doc?.fonts) await within(doc.fonts.ready, 500)
    await nextFrame()
    if (turn !== fading) return
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches) view.style.transition = `opacity ${FADE_MS}ms linear`
    view.style.opacity = ''
    // A pull past the chapter's end sets the opacity frame by frame.
    setTimeout(() => { if (turn === fading) view.style.transition = '' }, FADE_MS + 40)
}

/** Forgets the laid-out previews (the settings or the page size changed); the next relocate makes others. */
const dropPreviews = () => {
    leads.clear()
    for (const [key, el] of Object.entries(previewElements)) {
        // One covering a turn goes once that turn is over.
        if (previews[key]?.holding) continue
        previews[key] = null
        delete previewElements[key]
        try {
            el.destroy()
        } catch {
            // It never loaded a section.
        }
        el.remove()
    }
}

const commonPrefix = (a, b) => {
    let n = 0
    while (n < a.length && n < b.length && a[n] === b[n]) n++
    return n
}
const commonSuffix = (a, b) => {
    let n = 0
    while (n < a.length && n < b.length && a[a.length - 1 - n] === b[b.length - 1 - n]) n++
    return n
}

/**
 * The range of [highlight] in [doc]'s text (as it stands, whitespace untouched, the way the Readium
 * engine quotes it); where it occurs more than once, the one whose surroundings best match
 * [before]/[after]. Null when it isn't there.
 */
const findText = (doc, { before = '', highlight, after = '' } = {}) => {
    const body = doc?.body
    if (!body || !highlight) return null
    const walker = doc.createTreeWalker(body, NodeFilter.SHOW_TEXT)
    const nodes = []
    const starts = []
    const parts = []
    let length = 0
    for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        nodes.push(node)
        starts.push(length)
        parts.push(node.nodeValue)
        length += node.nodeValue.length
    }
    const text = parts.join('')
    let best = -1
    let bestScore = -1
    for (let at = text.indexOf(highlight); at > -1; at = text.indexOf(highlight, at + 1)) {
        const end = at + highlight.length
        const score = commonSuffix(text.slice(Math.max(0, at - before.length), at), before)
            + commonPrefix(text.slice(end, end + after.length), after)
        if (score > bestScore) {
            best = at
            bestScore = score
        }
    }
    if (best < 0) return null
    // The text node holding offset [at]; [end] takes the node a range ending there ends in.
    const locate = (at, end) => {
        let i = nodes.length - 1
        while (i > 0 && (end ? starts[i] >= at : starts[i] > at)) i--
        return [nodes[i], at - starts[i]]
    }
    const range = doc.createRange()
    range.setStart(...locate(best, false))
    range.setEnd(...locate(best + highlight.length, true))
    return range
}

/**
 * The anchor for [progress] of a section in the terms `relocate` reports it: the last page in
 * view's (page + 1) / pages when paged (two pages to a spread), how far through the scrollable
 * range when scrolled. Decided once the section is laid out.
 */
const progressAnchor = progress => () => {
    const r = view.renderer
    const p = Math.min(1, Math.max(0, progress))
    if (r.scrolled) {
        const range = r.viewSize - r.size
        return range > 1 && r.viewSize > 0 ? p * range / r.viewSize : 0
    }
    const textScreens = Math.max(1, r.pages - 2)
    if (textScreens <= 1) return 0
    const perScreen = columns()
    const lead = r.lead ?? 0
    const pages = textScreens * perScreen - lead
    const page = Math.min(pages - 1, Math.max(0, Math.round(p * pages - 1)))
    return Math.floor((page + lead) / perScreen) / (textScreens - 1)
}

const goTo = target => {
    if (target?.progress != null) return view.renderer.goTo({ index: target.index ?? 0, anchor: progressAnchor(target.progress) })
    if (target?.cfi) return view.goTo(target.cfi)
    if (target?.href) return view.goTo(target.href)
    // A position quoted by its text (from the Readium engine): found once the chapter loads, else
    // its progression.
    if (target?.text?.highlight) {
        return view.renderer.goTo({
            index: target.index ?? 0,
            anchor: doc => findText(doc, target.text) ?? target.fraction ?? 0,
        })
    }
    return view.renderer.goTo({ index: target?.index ?? 0, anchor: target?.fraction ?? 0 })
}

// --- The progress bar's preview ---
// While a finger is on the bar the page glides after it: through the scroll, or from page to page.
// Another section of the same chapter is loaded one at a time, the latest place asked for winning.
const SCRUB_EASE_MS = 70
const SCRUB_SETTLE_MS = 250
let scrub = null

const scrubOffset = progress => {
    const r = view.renderer
    const anchor = progressAnchor(progress)()
    return r.scrolled ? anchor * r.viewSize : (Math.round(anchor * (r.pages - 3)) + 1) * r.size
}

const loadScrub = s => {
    const { index, progress } = s
    s.section = index
    view.renderer.holdsWhileLoading = true
    s.loading = view.renderer.goTo({ index, anchor: progressAnchor(progress) })
        .catch(e => report('error', { message: String(e?.stack ?? e) }))
        .finally(() => {
            s.loading = null
            view.renderer.holdsWhileLoading = false
            if (scrub === s) runScrub(s)
        })
}

const runScrub = s => {
    if (s.frame || s.loading) return
    if (s.section !== s.index) return loadScrub(s)
    const r = view.renderer
    // A fixed-layout page is a section of its own: there is nothing to glide through.
    if (!r.scrubTo || (!r.scrolled && r.pages <= 3)) return
    s.frame = requestAnimationFrame(now => {
        s.frame = 0
        if (scrub !== s) return
        if (s.section !== s.index) return loadScrub(s)
        const to = scrubOffset(s.progress)
        let from = r.start
        // Over many pages only the last stretch slides; the rest would be a blur.
        if (!r.scrolled) from = Math.max(to - r.size * 1.5, Math.min(to + r.size * 1.5, from))
        const passed = Math.min(50, now - (s.at ?? now - 16))
        s.at = now
        const there = settings.animated === false || Math.abs(to - from) < 2
        r.scrubTo(there ? to : from + (to - from) * (1 - Math.exp(-passed / SCRUB_EASE_MS)))
        if (there) s.at = null
        else runScrub(s)
    })
}

globalThis.yomuScrub = ({ index, progress }) => {
    scrub ??= { section: view.renderer.getContents?.()[0]?.index }
    Object.assign(scrub, { index, progress, ending: false })
    runScrub(scrub)
}

/** Lets the preview come to rest, then gives the page back; false when the finger is on the bar again. */
const endScrub = async () => {
    const s = scrub
    if (!s) return true
    s.ending = true
    const until = performance.now() + SCRUB_SETTLE_MS
    while (s.ending && s.frame && performance.now() < until) await new Promise(requestAnimationFrame)
    await s.loading
    if (scrub !== s) return true
    if (!s.ending) return false
    cancelAnimationFrame(s.frame)
    scrub = null
    return true
}

globalThis.yomuGoTo = async target => {
    leaveSpeech()
    try {
        if (scrub && !await endScrub()) return
        await goTo(target)
    } catch (e) {
        report('error', { message: String(e?.stack ?? e) })
    }
}

// Loading the book needs no page size, so it can run before the reader is on screen (even before
// the tap, for the book the app expects you to open).
let bookLoad = null
const loadBook = () => bookLoad ??= (async () => {
    report('script')
    const book = await new EPUB(await makeLoader()).init()
    report('book', { sections: book.sections.length, title: book.metadata?.title ?? null })
    if (params.has('trace')) for (const [i, sec] of book.sections.entries()) {
        const load = sec.load
        sec.load = async () => {
            const t = performance.now()
            const src = await load()
            report('section-src', { index: i, took: Math.round(performance.now() - t) })
            return src
        }
    }
    await view.open(book)
    view.renderer.addEventListener('scroll', showScrollbar)
    view.renderer.addEventListener('scroll', placePreviews)
    view.renderer.addEventListener('load', placePreviews)
    view.renderer.turnTarget = turnTarget
    view.renderer.addEventListener('relocate', e => onSpeechRelocate(e.detail.reason))
    if (typeof view.renderer.snap === 'function') guardTurns(view.renderer)
    report('view-open')
    const pages = pageList(book)
    if (pages.length) report('page-list', { pages })
    return book
})()

globalThis.yomuLoadBook = () => {
    loadBook().catch(e => report('error', { message: String(e?.stack ?? e) }))
}

const nextFrame = () => new Promise(resolve => requestAnimationFrame(resolve))
const within = (promise, ms) => Promise.race([promise, new Promise(resolve => setTimeout(resolve, ms))])

/**
 * Fetches the reading font's files into this page's cache, so a chapter's first layout already
 * has them. Otherwise the chapter lays out in a fallback face, then reflows when the font arrives
 * and foliate re-anchors: the page visibly shifts after it shows.
 */
const preloadFonts = s => within(Promise.all((s.font?.faces ?? []).map(f =>
    new FontFace(s.font.family, `url("${fontURL(f.src)}")`, { style: f.style ?? 'normal', weight: f.weight ?? 'normal' })
        .load().catch(() => null))), 1500)

/** Waits until the shown chapter's fonts are in and foliate has re-laid it out. */
const settled = async () => {
    const doc = view.renderer?.getContents()?.[0]?.doc
    if (doc?.fonts) await within(doc.fonts.ready, 1500)
    // foliate expands and re-anchors on fonts.ready; give that a frame to land.
    await nextFrame()
    await nextFrame()
}

const open = async ({ start, settings: initial }) => {
    settings = initial ?? {}
    applyPageColor()
    const [book] = await Promise.all([loadBook(), preloadFonts(settings)])
    await preloadScriptFont(settings, view.language?.canonical)
    configure(view.renderer)
    try {
        await goTo(start)
    } catch (e) {
        // A position that no longer resolves (say, a stale CFI) opens the chapter instead.
        report('error', { message: 'start: ' + String(e?.stack ?? e) })
        await view.renderer.goTo({ index: start?.index ?? 0, anchor: 0 })
    }
    // Reveal only the final layout: no reflow after the page shows, and pictures already as they'll
    // stay (decided within the budget; any still undecided stay hidden until they are).
    await settled()
    await within(picturesOnPage(), PICTURES_BUDGET_MS)
    // The next chapter too, where the book opens on a page that has it beside it.
    if (horizontalPages() && endsOnFirstPage(view.renderer) && view.renderer.page === view.renderer.pages - 2) {
        await within(preparePreview('next')?.loading, 600)
    }
    shown = true
    // Tell the app how pages turn here now: the first page's relocate came before `shown` and
    // reported nothing, and until the app hears it neither the curl nor foliate's swipe would turn.
    applyTurnMode()
    if (view.lastLocation) reportLocation(view.lastLocation)
}

let started = false
globalThis.yomuStart = config => {
    if (started) return
    started = true
    open(config).catch(e => report('error', { message: String(e?.stack ?? e) }))
}
report('shell-ready')
